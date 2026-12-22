package com.smolkat.osrsbonder.core

import kotlin.math.abs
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
        val idKey = overrideId ?: def.id
        val rawRateMult = profile.methodRateMultipliers[idKey]
            ?: profile.methodRateMultipliers[def.id]
            ?: 1.0
        val rateMult = rawRateMult.coerceIn(0.1, 5.0)

        val customDur = profile.methodDurationOverrides[idKey]
            ?: profile.methodDurationOverrides[def.id]
        val effectiveMinutes = (customDur ?: def.activeMinutes).coerceIn(0.25, 120.0)

        // For hourly Wiki money makers, flows are stored per 15m base session; changing session duration
        // scales how much work/profit you do in that session. For recurring/daily runs, duration only
        // affects GP/min & GP/hr while yield stays per-run (scaled by rateMult).
        val sessionScale = if (def.kind == RoutineKind.HOURLY_MMG || def.kind == RoutineKind.F2P_SESSION) {
            if (def.activeMinutes > 0.0) effectiveMinutes / def.activeMinutes else 1.0
        } else {
            1.0
        }

        val patchMult = if (def.scalesWithHerbPatches) profile.herbPatches.coerceIn(4, 10).toDouble() else 1.0
        val diaryMult = if (def.scalesWithVarrockDiary) profile.varrockDiary.battlestaves.coerceAtLeast(15).toDouble() else 1.0
        val baseRate = if (def.baseRate > 0.0) def.baseRate else 1.0
        val isHourlyMethod = def.kind == RoutineKind.HOURLY_MMG
        val hasFlows = def.inputs.isNotEmpty() || def.outputs.isNotEmpty()

        // Accurate per-flow scaling matching OSRS Wiki & osrs-moneymaker-android:
        // - For HOURLY_MMG guides, raw flows are stored per hour (or per bar/kill if perKill=true).
        //   Variable flows (ores, bars, loot) scale with baseRate * rateMult * (effectiveMinutes / 60).
        //   Fixed hourly overhead (e.g. Blast Furnace 72k coffer fee, stamina pots) scales ONLY by (effectiveMinutes / 60).
        // - For recurring/daily/F2P starter routines, flows are per-run/per-15m and scale with patchMult * diaryMult * rateMult.
        fun flowQty(flow: RoutineItemFlow): Double {
            return if (isHourlyMethod) {
                val hours = effectiveMinutes / 60.0
                if (flow.perKill) {
                    flow.qty * baseRate * rateMult * hours
                } else {
                    flow.qty * hours
                }
            } else {
                flow.qty * patchMult * diaryMult * rateMult * sessionScale
            }
        }

        val grossGp: Long
        val inputGp: Long
        val taxGp: Long
        val netGp: Long
        val usesWikiFallback: Boolean

        if (hasFlows) {
            var inputCost = 0.0
            for (inp in def.inputs) {
                val unit = OsrsMath.resolveBuyPrice(quotes[inp.itemId], profile.priceMode, inp.fallbackPrice, inp.itemId)
                inputCost += unit.toDouble() * flowQty(inp)
            }

            var grossOut = 0.0
            var totalTax = 0.0
            for (out in def.outputs) {
                val unit = OsrsMath.resolveSellPrice(quotes[out.itemId], profile.priceMode, out.fallbackPrice, out.itemId)
                val tax = OsrsMath.geTaxPerUnit(unit, out.itemId, out.taxExempt)
                val qty = flowQty(out)
                grossOut += unit.toDouble() * qty
                totalTax += tax.toDouble() * qty
            }

            grossGp = grossOut.roundToLong()
            inputGp = inputCost.roundToLong()
            taxGp = totalTax.roundToLong()
            netGp = grossGp - inputGp - taxGp
            usesWikiFallback = false
        } else {
            // Zero-flow Wiki methods (e.g. unf potions, bow stringing, crushing nests):
            // scale baseline Wiki GP/hr by user rateMult and session duration!
            val hours = if (isHourlyMethod) effectiveMinutes / 60.0 else sessionScale
            val est = (def.wikiProfitPerHr.toDouble() * rateMult * hours).roundToLong()
            grossGp = est.coerceAtLeast(0L)
            inputGp = 0L
            taxGp = 0L
            netGp = est
            usesWikiFallback = true
        }

        val gpPerMin = if (effectiveMinutes > 0.0) (netGp / effectiveMinutes).roundToLong() else netGp
        val gpPerHr = gpPerMin * 60L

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

        val cooldownEnd = profile.routineCooldownEndsMs[idKey] ?: 0L
        val remaining = (cooldownEnd - nowMs).coerceAtLeast(0L)
        val unlocked = missingParts.isEmpty()
        val hasCustomRate = abs(rateMult - 1.0) > 0.005 || (customDur != null && abs(customDur - def.activeMinutes) > 0.05)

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
            gpPerHour = gpPerHr,
            unlocked = unlocked,
            missingReqs = missingParts.joinToString(", "),
            cooldownEndMs = cooldownEnd,
            cooldownRemainingMs = remaining,
            isReady = remaining <= 0L,
            variantLabel = variantLabel,
            rateMultiplier = rateMult,
            effectiveActiveMinutes = effectiveMinutes,
            effectiveRate = baseRate * rateMult,
            hasCustomRate = hasCustomRate,
            usesWikiFallback = usesWikiFallback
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
                unlocked = ev.unlocked,
                rateMultiplier = ev.rateMultiplier
            )
        }.sortedByDescending { it.netProfitGp }
    }

    /** Evaluates recurring runs + bundled Wiki hourly money makers (Blast Furnace, skilling, PvM, etc.). */
    fun evaluateAllRoutines(
        quotes: Map<Int, ItemQuote>,
        profile: BondProfile,
        nowMs: Long,
        extraHourlyMethods: List<RoutineDef> = emptyList()
    ): List<RoutineEval> {
        val list = ArrayList<RoutineEval>(extraHourlyMethods.size + 24)

        // 1. Best Herb Run (highest profit among unlocked herbs, or lowest-req locked herb if <32 FRM)
        val herbEvals = BondCatalog.HERB_RUNS.map { evaluateRoutine(it, quotes, profile, nowMs) }
        val unlockedHerbs = herbEvals.filter { it.unlocked }
        val chosenHerb = unlockedHerbs.maxByOrNull { it.netProfitGp }
            ?: herbEvals.minByOrNull { it.def.reqSkills[Skill.FARMING] ?: 99 }!!
        val bestHerbWrapped = evaluateRoutine(
            chosenHerb.def,
            quotes,
            profile,
            nowMs,
            overrideId = "best_herb_run",
            overrideTitle = "Best Herb Run (${chosenHerb.def.shortTitle})",
            variantLabel = "${profile.herbPatches} patches"
        )
        list.add(bestHerbWrapped)

        // 2. Best Bird House Run (highest unlocked Hunter tier)
        val bhEvals = BondCatalog.BIRDHOUSE_RUNS.map { evaluateRoutine(it, quotes, profile, nowMs) }
        val unlockedBh = bhEvals.filter { it.unlocked }
        val chosenBh = unlockedBh.maxByOrNull { it.netProfitGp }
            ?: bhEvals.minByOrNull { it.def.reqSkills[Skill.HUNTER] ?: 99 }!!
        val bestBhWrapped = evaluateRoutine(
            chosenBh.def,
            quotes,
            profile,
            nowMs,
            overrideId = "best_birdhouse",
            overrideTitle = chosenBh.def.title,
            variantLabel = "4 traps"
        )
        list.add(bestBhWrapped)

        // 3. Standalone recurring/daily/F2P starter routines
        for (def in BondCatalog.STANDALONE_ROUTINES) {
            val vLabel = if (def.scalesWithVarrockDiary) {
                "${profile.varrockDiary.battlestaves.coerceAtLeast(15)} staves"
            } else ""
            list.add(evaluateRoutine(def, quotes, profile, nowMs, variantLabel = vLabel))
        }

        // 4. All bundled Wiki hourly money makers (Blast Furnace, Processing, Skilling, Combat, etc.)
        for (def in extraHourlyMethods) {
            list.add(evaluateRoutine(def, quotes, profile, nowMs, variantLabel = def.category))
        }

        return list.sortedWith(
            compareByDescending<RoutineEval> { it.unlocked }
                .thenByDescending { it.def.id in profile.favoriteRoutineIds }
                .thenByDescending { it.def.kind != RoutineKind.HOURLY_MMG }
                .thenByDescending { it.isReady }
                .thenByDescending { it.gpPerActiveMin }
        )
    }

    /**
     * Generates the healthiest, shortest daily play plan:
     * 1. Prioritizes ready recurring/daily runs (highest GP/min, lowest burnout).
     * 2. Optionally tops up remaining time cap with unlocked low/moderate-effort (or favorited)
     *    hourly micro-sessions such as Blast Furnace or Processing.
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

        val recurringPool = routines.filter { ev ->
            ev.unlocked && ev.netProfitGp > 0L &&
                ev.def.kind != RoutineKind.HOURLY_MMG &&
                (if (isF2p) !ev.def.membersOnly else ev.def.kind != RoutineKind.F2P_SESSION)
        }.sortedWith(
            compareByDescending<RoutineEval> { it.isReady }
                .thenByDescending { it.gpPerActiveMin }
        )

        val hourlyPool = routines.filter { ev ->
            ev.unlocked && ev.netProfitGp > 0L &&
                ev.def.kind == RoutineKind.HOURLY_MMG &&
                !ev.def.risky &&
                (!isF2p || !ev.def.membersOnly) &&
                (ev.def.id in profile.favoriteRoutineIds ||
                    (profile.includeHourlyInPlan && ev.def.effort.rank <= profile.maxAutoPlanEffort.rank))
        }.sortedWith(
            compareByDescending<RoutineEval> { it.def.id in profile.favoriteRoutineIds }
                .thenByDescending { it.gpPerActiveMin }
        )

        val suggested = ArrayList<RoutineEval>()
        var planMin = 0.0
        var planGp = 0L

        if (!isTargetMet && !isCapReached) {
            // Pass 1: Quick recurring/daily runs first
            for (ev in recurringPool) {
                if (planGp >= remainingGp) break
                val dur = ev.effectiveActiveMinutes
                if (suggested.isNotEmpty() && planMin + dur > remainingMin + 0.5) continue
                if (ev.def.kind in listOf(RoutineKind.DAILY, RoutineKind.MULTI_DAY) && !ev.isReady) continue
                if (!ev.isReady) continue
                suggested.add(ev)
                planMin += dur
                planGp += ev.netProfitGp
                if (suggested.size >= 4) break
            }

            // Pass 2: Top up with 1 healthy hourly micro-session (favorite or best non-risky method)
            if (planGp < remainingGp && suggested.size < 5) {
                val leftMin = (remainingMin - planMin).coerceAtLeast(0.0)
                val bestHourly = hourlyPool.firstOrNull { it.effectiveActiveMinutes <= leftMin + 1.0 }
                    ?: if (suggested.isEmpty()) hourlyPool.firstOrNull() else null
                if (bestHourly != null) {
                    suggested.add(bestHourly)
                    planMin += bestHourly.effectiveActiveMinutes
                    planGp += bestHourly.netProfitGp
                }
            }
        }

        val headline = when {
            surplus >= 0L && isTargetMet -> "Bonded & Balanced!"
            isTargetMet -> "Done for Today — Log Off!"
            isCapReached -> "Time Cap Reached — Rest!"
            suggested.isEmpty() -> "Routines Growing — Live Life"
            else -> "${OsrsMath.formatGp(remainingGp)} left · ~${OsrsMath.formatMinutes(planMin)}"
        }

        val guidance = when {
            isTargetMet -> "You hit today's bond share (${OsrsMath.formatGp(adjustedDaily)}/active day with $restDaysPerWk rest days/wk). Enjoy your free time guilt-free!"
            isCapReached -> "You reached your ${capMin}m healthy daily limit. Stop here — passive flips & tomorrow's quick runs cover the rest."
            surplus >= 0L -> "Bond vault already covers a full bond (+${OsrsMath.formatGp(surplus)} buffer)! Do quick runs only if you genuinely enjoy them."
            suggested.isEmpty() -> "No ready runs fit your remaining time right now. Star a favorite hourly method (e.g. Blast Furnace) in Routines or check back later."
            else -> "Adjusted for $restDaysPerWk rest day${if (restDaysPerWk == 1) "" else "s"}/wk minus ${OsrsMath.formatGp(passiveGp)} passive flips/day."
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
