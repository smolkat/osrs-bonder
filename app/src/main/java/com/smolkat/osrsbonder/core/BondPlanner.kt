package com.smolkat.osrsbonder.core

import kotlin.math.ceil
import kotlin.math.roundToLong

object BondPlanner {

    fun evaluateRoutine(
        def: RoutineDef,
        quotes: Map<Int, ItemQuote>,
        profile: BondProfile,
        nowMs: Long,
        overrideId: String? = null,
        overrideTitle: String? = null,
        variantLabel: String = ""
    ): RoutineEval {
        val patchMult = if (def.scalesWithHerbPatches) profile.herbPatches.coerceIn(4, 10).toDouble() else 1.0
        val diaryMult = if (def.scalesWithVarrockDiary) profile.varrockDiary.battlestaves.coerceAtLeast(15).toDouble() else 1.0
        val scale = patchMult * diaryMult

        var inputCost = 0.0
        for (inp in def.inputs) {
            val unit = OsrsMath.resolveBuyPrice(quotes[inp.itemId], profile.priceMode, inp.fallbackPrice)
            inputCost += unit.toDouble() * inp.qty * scale
        }

        var grossOut = 0.0
        var totalTax = 0.0
        for (out in def.outputs) {
            val unit = OsrsMath.resolveSellPrice(quotes[out.itemId], profile.priceMode, out.fallbackPrice)
            val tax = OsrsMath.geTaxPerUnit(unit, out.itemId, out.taxExempt)
            val qty = out.qty * scale
            grossOut += unit.toDouble() * qty
            totalTax += tax.toDouble() * qty
        }

        val grossGp = grossOut.roundToLong()
        val inputGp = inputCost.roundToLong()
        val taxGp = totalTax.roundToLong()
        val netGp = grossGp - inputGp - taxGp
        val gpPerMin = if (def.activeMinutes > 0.0) (netGp / def.activeMinutes).roundToLong() else netGp

        val missingParts = ArrayList<String>()
        for ((skill, reqLvl) in def.reqSkills) {
            val cur = profile.levelOf(skill)
            if (cur < reqLvl) {
                missingParts.add("+${reqLvl - cur} ${skill.shortName}")
            }
        }
        if (def.reqDiary != DiaryTier.NONE && profile.varrockDiary.rank < def.reqDiary.rank) {
            missingParts.add("Varrock ${def.reqDiary.shortLabel}")
        }
        if (def.id == "miscellania" && !profile.miscellaniaUnlocked) {
            missingParts.add("Unlock in Life tab")
        }
        if (def.id == "nmz_herb_boxes" && !profile.nmzHerbBoxesUnlocked) {
            missingParts.add("Enable in Life tab")
        }

        val idKey = overrideId ?: def.id
        val cooldownEnd = profile.routineCooldownEndsMs[idKey] ?: 0L
        val remaining = (cooldownEnd - nowMs).coerceAtLeast(0L)
        val unlocked = missingParts.isEmpty()

        return RoutineEval(
            def = if (overrideId != null || overrideTitle != null) {
                def.copy(id = idKey, title = overrideTitle ?: def.title)
            } else {
                def
            },
            grossOutGp = grossGp,
            inputCostGp = inputGp,
            geTaxGp = taxGp,
            netProfitGp = netGp,
            gpPerActiveMin = gpPerMin,
            unlocked = unlocked,
            missingReqs = missingParts.joinToString(", "),
            cooldownEndMs = cooldownEnd,
            cooldownRemainingMs = remaining,
            isReady = remaining <= 0L,
            variantLabel = variantLabel
        )
    }

    fun rankHerbs(
        quotes: Map<Int, ItemQuote>,
        profile: BondProfile,
        nowMs: Long
    ): List<HerbRankEntry> {
        return BondCatalog.HERB_RUNS.map { def ->
            val ev = evaluateRoutine(def, quotes, profile, nowMs)
            HerbRankEntry(
                id = def.id,
                herbName = def.shortTitle,
                farmingReq = def.reqSkills[Skill.FARMING] ?: 1,
                netProfitGp = ev.netProfitGp,
                gpPerMin = ev.gpPerActiveMin,
                unlocked = ev.unlocked
            )
        }.sortedByDescending { it.netProfitGp }
    }

    /** Evaluates the smart catalog (auto-picking best Herb & Bird House tier + all other routines). */
    fun evaluateAllRoutines(
        quotes: Map<Int, ItemQuote>,
        profile: BondProfile,
        nowMs: Long
    ): List<RoutineEval> {
        val list = ArrayList<RoutineEval>(16)

        // 1. Best Herb Run (highest profit among unlocked herbs, or lowest-req locked herb if <32 FRM)
        val herbEvals = BondCatalog.HERB_RUNS.map { evaluateRoutine(it, quotes, profile, nowMs) }
        val unlockedHerbs = herbEvals.filter { it.unlocked }
        val chosenHerb = unlockedHerbs.maxByOrNull { it.netProfitGp }
            ?: herbEvals.minByOrNull { it.def.reqSkills[Skill.FARMING] ?: 99 }!!
        val bestHerbCooldown = profile.routineCooldownEndsMs["best_herb_run"] ?: 0L
        val bestHerbRem = (bestHerbCooldown - nowMs).coerceAtLeast(0L)
        list.add(
            chosenHerb.copy(
                def = chosenHerb.def.copy(
                    id = "best_herb_run",
                    title = "Best Herb Run (${chosenHerb.def.shortTitle})",
                    shortTitle = "${chosenHerb.def.shortTitle} (${profile.herbPatches}p)"
                ),
                cooldownEndMs = bestHerbCooldown,
                cooldownRemainingMs = bestHerbRem,
                isReady = bestHerbRem <= 0L,
                variantLabel = "${profile.herbPatches} patches"
            )
        )

        // 2. Best Bird House Run (highest unlocked Hunter tier)
        val bhEvals = BondCatalog.BIRDHOUSE_RUNS.map { evaluateRoutine(it, quotes, profile, nowMs) }
        val unlockedBh = bhEvals.filter { it.unlocked }
        val chosenBh = unlockedBh.maxByOrNull { it.netProfitGp }
            ?: bhEvals.minByOrNull { it.def.reqSkills[Skill.HUNTER] ?: 99 }!!
        val bestBhCooldown = profile.routineCooldownEndsMs["best_birdhouse"] ?: 0L
        val bestBhRem = (bestBhCooldown - nowMs).coerceAtLeast(0L)
        list.add(
            chosenBh.copy(
                def = chosenBh.def.copy(
                    id = "best_birdhouse",
                    title = chosenBh.def.title,
                    shortTitle = chosenBh.def.shortTitle
                ),
                cooldownEndMs = bestBhCooldown,
                cooldownRemainingMs = bestBhRem,
                isReady = bestBhRem <= 0L,
                variantLabel = "4 traps"
            )
        )

        // 3. Standalone P2P & F2P routines
        for (def in BondCatalog.STANDALONE_ROUTINES) {
            val ev = evaluateRoutine(def, quotes, profile, nowMs)
            val vLabel = if (def.scalesWithVarrockDiary) {
                "${profile.varrockDiary.battlestaves.coerceAtLeast(15)} staves"
            } else ""
            list.add(ev.copy(variantLabel = vLabel))
        }

        return list.sortedWith(
            compareByDescending<RoutineEval> { it.unlocked }
                .thenByDescending { it.isReady }
                .thenByDescending { it.gpPerActiveMin }
        )
    }

    /**
     * Generates the healthiest, shortest daily play plan that keeps the user bonded without grinding.
     */
    fun buildDailyPlan(
        bondPrice: Long,
        routines: List<RoutineEval>,
        profile: BondProfile,
        todayStats: DailyStats
    ): DailyPlan {
        val safeBond = bondPrice.coerceAtLeast(1_000_000L)
        val rawDaily = safeBond / OsrsMath.BOND_DURATION_DAYS.toLong()
        val restDaysPerWk = profile.wellness.restDaysPerWeek.coerceIn(0, 4)
        val activeDaysPerBond = (OsrsMath.BOND_DURATION_DAYS - restDaysPerWk * 2).coerceIn(6, 14)
        val adjustedDaily = ceil(safeBond.toDouble() / activeDaysPerBond.toDouble()).toLong()

        val isF2p = profile.membershipMode == MembershipMode.F2P_LAUNCH
        val passiveGp = if (isF2p) (profile.passiveFlipGpPerDay / 2L).coerceAtLeast(0L)
        else profile.passiveFlipGpPerDay.coerceAtLeast(0L)

        val activeNeeded = (adjustedDaily - passiveGp).coerceAtLeast(0L)
        val loggedGp = todayStats.loggedGp
        val loggedMin = todayStats.loggedMinutes
        val capMin = profile.wellness.dailyCapMinutes.coerceIn(5, 120)
        val remainingGp = (activeNeeded - loggedGp).coerceAtLeast(0L)
        val remainingMin = (capMin - loggedMin).coerceAtLeast(0.0)

        val isTargetMet = remainingGp <= 0L
        val isCapReached = loggedMin >= capMin.toDouble()

        val runwayDays = if (rawDaily > 0L) profile.vaultGp.toDouble() / rawDaily.toDouble() else 0.0
        val surplus = profile.vaultGp - safeBond

        // Pick best unlocked routines sorted by GP / active minute within remaining healthy cap.
        val eligible = routines.filter { ev ->
            ev.unlocked && ev.netProfitGp > 0L && (if (isF2p) !ev.def.membersOnly else ev.def.kind != RoutineKind.F2P_SESSION)
        }.sortedWith(
            compareByDescending<RoutineEval> { it.isReady }
                .thenByDescending { it.gpPerActiveMin }
        )

        val suggested = ArrayList<RoutineEval>()
        var planMin = 0.0
        var planGp = 0L

        if (!isTargetMet && !isCapReached) {
            for (ev in eligible) {
                if (planGp >= remainingGp) break
                val dur = ev.def.activeMinutes
                // Allow a single quick task to slightly overflow if nothing has been picked yet
                if (suggested.isNotEmpty() && planMin + dur > remainingMin + 0.5) continue
                // Skip items already completed today if they are daily/48h
                if (ev.def.kind in listOf(RoutineKind.DAILY, RoutineKind.MULTI_DAY) && !ev.isReady) continue
                suggested.add(ev)
                planMin += dur
                planGp += ev.netProfitGp
                if (suggested.size >= 5) break
            }
        }

        val headline = when {
            surplus >= 0L && isTargetMet -> "Bonded & Balanced!"
            isTargetMet -> "Done for Today — Log Off!"
            isCapReached -> "Time Cap Reached — Rest!"
            suggested.isEmpty() && eligible.all { !it.isReady } -> "Routines Growing — Live Life"
            else -> "${OsrsMath.formatGp(remainingGp)} left · ~${OsrsMath.formatMinutes(planMin)}"
        }

        val guidance = when {
            isTargetMet -> "You hit today's bond share (${OsrsMath.formatGp(adjustedDaily)}/active day with ${restDaysPerWk} rest days/wk). Enjoy your free time guilt-free!"
            isCapReached -> "You reached your ${capMin}m healthy daily limit. Stop here — passive flips & tomorrow's quick runs cover the rest."
            surplus >= 0L -> "Bond vault already covers a full bond (+${OsrsMath.formatGp(surplus)} buffer)! Do quick runs only if you genuinely enjoy them."
            suggested.isEmpty() -> "No ready runs fit your remaining time right now. Come back during your next comfortable break."
            else -> "Adjusted for ${restDaysPerWk} rest day${if (restDaysPerWk == 1) "" else "s"}/wk minus ${OsrsMath.formatGp(passiveGp)} passive flips/day."
        }

        return DailyPlan(
            bondPrice = safeBond,
            rawDailyTargetGp = rawDaily,
            adjustedDailyTargetGp = adjustedDaily,
            activeDaysPerBond = activeDaysPerBond,
            passiveContributionGp = passiveGp,
            activeNeededGp = activeNeeded,
            remainingTodayGp = remainingGp,
            loggedTodayGp = loggedGp,
            loggedTodayMinutes = loggedMin,
            dailyCapMinutes = capMin,
            remainingMinutes = remainingMin,
            suggestedRuns = suggested,
            suggestedMinutes = planMin,
            suggestedGp = planGp,
            isTargetMet = isTargetMet,
            isTimeCapReached = isCapReached,
            runwayDays = runwayDays,
            surplusOrDeficitGp = surplus,
            headline = headline,
            guidance = guidance
        )
    }

    /** Finds closest locked skill unlocks that meaningfully boost bond GP/run. */
    fun findClosestUnlocks(
        quotes: Map<Int, ItemQuote>,
        profile: BondProfile,
        nowMs: Long
    ): List<UnlockHint> {
        val candidates = BondCatalog.HERB_RUNS + BondCatalog.BIRDHOUSE_RUNS + BondCatalog.STANDALONE_ROUTINES
        val hints = ArrayList<UnlockHint>()
        for (def in candidates) {
            if (profile.membershipMode == MembershipMode.F2P_LAUNCH && def.membersOnly) continue
            val missingSkills = def.reqSkills.entries.filter { (sk, req) -> profile.levelOf(sk) < req }
            if (missingSkills.size == 1) {
                val (sk, req) = missingSkills.first()
                val gap = req - profile.levelOf(sk)
                if (gap in 1..10) {
                    val ev = evaluateRoutine(def, quotes, profile, nowMs)
                    if (ev.netProfitGp > 20_000L) {
                        hints.add(
                            UnlockHint(
                                routineTitle = def.shortTitle,
                                skill = sk,
                                levelsNeeded = gap,
                                targetLevel = req,
                                estimatedGpPerRun = ev.netProfitGp
                            )
                        )
                    }
                }
            }
        }
        return hints.sortedWith(compareBy<UnlockHint> { it.levelsNeeded }.thenByDescending { it.estimatedGpPerRun }).take(4)
    }
}
