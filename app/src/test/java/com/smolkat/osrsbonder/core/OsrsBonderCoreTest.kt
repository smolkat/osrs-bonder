package com.smolkat.osrsbonder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class OsrsBonderCoreTest {

    @Test
    fun geTax_handlesExemptMinCapAndBonds() {
        // Under 50 gp exempt
        assertEquals(0L, OsrsMath.geTaxPerUnit(49L, itemId = 99999))
        // Old School Bond (13190) is always tax-exempt
        assertEquals(0L, OsrsMath.geTaxPerUnit(12_000_000L, itemId = OsrsMath.BOND_ITEM_ID))
        // Normal item: 2% floored
        assertEquals(20L, OsrsMath.geTaxPerUnit(1_000L, itemId = 99999))
        assertEquals(2L, OsrsMath.geTaxPerUnit(149L, itemId = 99999))
        // Cap at 5,000,000 gp (sell >= 250M)
        assertEquals(5_000_000L, OsrsMath.geTaxPerUnit(300_000_000L, itemId = 99999))
        assertEquals(5_000_000L, OsrsMath.geTaxPerUnit(1_500_000_000L, itemId = 99999))
    }

    @Test
    fun breakEvenSell_neverLosesMoney() {
        val buy = 7_500L
        val be = OsrsMath.breakEvenSell(buy, itemId = 99999)
        assertTrue(OsrsMath.netSalePerUnit(be, itemId = 99999) >= buy)
        assertTrue(OsrsMath.netSalePerUnit(be - 1L, itemId = 99999) < buy)
        assertEquals(10_500_000L, OsrsMath.breakEvenSell(10_500_000L, itemId = OsrsMath.BOND_ITEM_ID))
    }

    @Test
    fun parseGp_supportsOsrsShorthand() {
        assertEquals(11_500_000L, OsrsMath.parseGp("11.5m"))
        assertEquals(750_000L, OsrsMath.parseGp("750k"))
        assertEquals(1_200_000_000L, OsrsMath.parseGp("1.2B"))
        assertEquals(10_500_000L, OsrsMath.parseGp("10,500,000 gp"))
        assertNull(OsrsMath.parseGp("abc"))
        assertNull(OsrsMath.parseGp("-5m"))
    }

    @Test
    fun quietHours_clampsNightNotificationsToMorning() {
        val settings = WellnessSettings(
            wakeStartMinutes = 8 * 60,
            wakeEndMinutes = 22 * 60 + 30,
            focusBlockEnabled = true,
            focusStartMinutes = 9 * 60,
            focusEndMinutes = 17 * 60,
            quietNotifications = true
        )
        assertTrue(OsrsMath.isMinuteQuiet(3 * 60, settings)) // 3 AM sleep
        assertTrue(OsrsMath.isMinuteQuiet(11 * 60, settings)) // 11 AM focus block
        assertFalse(OsrsMath.isMinuteQuiet(19 * 60, settings)) // 7 PM free evening

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val clamped = OsrsMath.clampNotificationTime(cal.timeInMillis, settings)
        val out = Calendar.getInstance().apply { timeInMillis = clamped }
        assertEquals(8, out.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, out.get(Calendar.MINUTE))
    }

    @Test
    fun marketAnalyzer_detectsSpikeAndGoodBuyWindow() {
        val stable = (1..25).map { i ->
            PricePoint(i * 3600L, 10_000_000L, 10_100_000L, 100L, 100L)
        }
        val dippedQuote = ItemQuote(high = 9_100_000L, low = 9_000_000L)
        val dipHistory = stable + PricePoint(26 * 3600L, 9_900_000L, 10_000_000L, 100L, 100L)
        val goodAnalysis = MarketAnalyzer.analyzeBondTiming(dippedQuote, dipHistory)
        assertEquals("Good Buy Window", goodAnalysis.verdict)
        assertTrue(goodAnalysis.scoreTone > 0)

        val spikedHistory = (1..20).map { i ->
            val base = 9_800_000L + (i % 3) * 80_000L
            PricePoint(i * 3600L, base, base + 100_000L, 100L, 100L)
        } + PricePoint(21 * 3600L, 12_500_000L, 12_700_000L, 100L, 100L)
        val highQuote = ItemQuote(high = 12_700_000L, low = 12_500_000L)
        val spikeAnalysis = MarketAnalyzer.analyzeBondTiming(highQuote, spikedHistory)
        assertTrue(spikeAnalysis.scoreTone < 0)
        assertTrue(spikeAnalysis.anomalyIndices.isNotEmpty())
    }

    @Test
    fun flipEvaluator_respectsCapitalAndTax() {
        val quotes = mapOf(
            560 to ItemQuote(high = 200L, low = 185L, vol24hHigh = 2_000_000L, vol24hLow = 2_000_000L),
            561 to ItemQuote(high = 100L, low = 100L, vol24hHigh = 2_000_000L, vol24hLow = 2_000_000L)
        )
        val res = MarketAnalyzer.evaluateFlipCandidates(
            candidates = listOf(
                FlipCandidateDef(560, "Death rune", "Runes", 18000, false, 185, 200, 4_000_000),
                FlipCandidateDef(561, "Nature rune", "Runes", 18000, false, 100, 100, 4_000_000)
            ),
            quotes = quotes,
            capitalGp = 1_000_000L,
            membersOnlyAllowed = false,
            priceMode = PriceMode.INSTANT
        )
        val death = res.first { it.def.id == 560 }
        val nature = res.first { it.def.id == 561 }
        assertTrue(death.suggestedQty <= (1_000_000L / 185L).toInt())
        assertTrue(death.profitPerLimit > 0L)
        assertTrue(death.isSafe)
        assertFalse(nature.isSafe)
        assertTrue(nature.netProfitPerUnit < 0L) // tax makes flat spread negative
    }

    @Test
    fun bondPlanner_adjustsForRestDaysAndMarksTargetMet() {
        val profile = BondProfile(
            skillLevels = BondProfile.presetLevels("mid"),
            varrockDiary = DiaryTier.HARD,
            herbPatches = 8,
            passiveFlipGpPerDay = 200_000L,
            wellness = WellnessSettings(dailyCapMinutes = 20, restDaysPerWeek = 2)
        )
        val routines = BondPlanner.evaluateAllRoutines(emptyMap(), profile, nowMs = 1_000_000L)
        assertNotNull(routines.firstOrNull { it.def.id == "best_herb_run" })
        assertNotNull(routines.firstOrNull { it.def.id == "best_birdhouse" })

        val bondPrice = 12_000_000L
        val planOpen = BondPlanner.buildDailyPlan(bondPrice, routines, profile, DailyStats("2026-12-23"))
        // 14 - (2 * 2) = 10 active days per bond -> 1.2M / active day
        assertEquals(10, planOpen.activeDaysPerBond)
        assertEquals(1_200_000L, planOpen.adjustedDailyTargetGp)
        assertEquals(1_000_000L, planOpen.activeNeededGp)
        assertFalse(planOpen.isTargetMet)
        assertTrue(planOpen.suggestedRuns.isNotEmpty())
        assertTrue(planOpen.suggestedMinutes <= profile.wellness.dailyCapMinutes + 1.0)

        val planDone = BondPlanner.buildDailyPlan(
            bondPrice,
            routines,
            profile,
            DailyStats("2026-12-23", loggedGp = 1_050_000L, loggedMinutes = 12.0)
        )
        assertTrue(planDone.isTargetMet)
        assertTrue(planDone.headline.contains("Done for Today"))
        assertTrue(planDone.suggestedRuns.isEmpty())
    }

    @Test
    fun bondPlanner_scalesZaffAndPatches() {
        val low = BondProfile(varrockDiary = DiaryTier.EASY, herbPatches = 5)
        val high = BondProfile(varrockDiary = DiaryTier.ELITE, herbPatches = 9)
        val zaffDef = BondCatalog.STANDALONE_ROUTINES.first { it.id == "zaff_battlestaves" }
        val zLow = BondPlanner.evaluateRoutine(zaffDef, emptyMap(), low, 0L)
        val zHigh = BondPlanner.evaluateRoutine(zaffDef, emptyMap(), high, 0L)
        assertTrue(zHigh.netProfitGp > zLow.netProfitGp * 6)

        val ranarrDef = BondCatalog.HERB_RUNS.first { it.id == "herb_ranarr" }
        val rLow = BondPlanner.evaluateRoutine(ranarrDef, emptyMap(), low, 0L)
        val rHigh = BondPlanner.evaluateRoutine(ranarrDef, emptyMap(), high, 0L)
        assertTrue(rHigh.netProfitGp > rLow.netProfitGp)
    }

    @Test
    fun customRatesAndSessionDuration_scaleAccurately() {
        val bfDef = RoutineDef(
            id = "mmg_blast_furnace_addy",
            title = "Smelting adamantite bars at Blast Furnace",
            shortTitle = "BF Adamantite",
            kind = RoutineKind.HOURLY_MMG,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = true,
            category = "Blast Furnace",
            reqSkills = mapOf(Skill.SMITHING to 70),
            inputs = listOf(RoutineItemFlow(449, "Adamantite ore", 675.0, 900)),
            outputs = listOf(RoutineItemFlow(2361, "Adamantite bar", 675.0, 1900)),
            effort = EffortLevel.HIGH,
            baseRate = 2700.0,
            rateUnit = "bars/hr"
        )
        val baseProfile = BondProfile(skillLevels = BondProfile.presetLevels("late"))
        val baseEval = BondPlanner.evaluateRoutine(bfDef, emptyMap(), baseProfile, 0L)

        // 0.8x user speed (2160 bars/hr instead of 2700)
        val slowerProfile = baseProfile.copy(methodRateMultipliers = mapOf(bfDef.id to 0.8))
        val slowerEval = BondPlanner.evaluateRoutine(bfDef, emptyMap(), slowerProfile, 0L)
        assertTrue(slowerEval.hasCustomRate)
        assertEquals(2160.0, slowerEval.effectiveRate, 1.0)
        assertEquals(baseEval.netProfitGp * 0.8, slowerEval.netProfitGp.toDouble(), 20.0)

        // Double session length (30m instead of 15m) doubles hourly money maker profit, same GP/hr
        val longerProfile = baseProfile.copy(methodDurationOverrides = mapOf(bfDef.id to 30.0))
        val longerEval = BondPlanner.evaluateRoutine(bfDef, emptyMap(), longerProfile, 0L)
        assertEquals(30.0, longerEval.effectiveActiveMinutes, 0.01)
        assertEquals((baseEval.netProfitGp * 2L).toDouble(), longerEval.netProfitGp.toDouble(), 20.0)
        assertEquals(baseEval.gpPerHour.toDouble(), longerEval.gpPerHour.toDouble(), 120.0)

        // Recurring run: changing duration updates GP/min without multiplying per-run yield
        val ranarrDef = BondCatalog.HERB_RUNS.first { it.id == "herb_ranarr" }
        val rBase = BondPlanner.evaluateRoutine(ranarrDef, emptyMap(), baseProfile, 0L)
        val rSlowDur = BondPlanner.evaluateRoutine(
            ranarrDef,
            emptyMap(),
            baseProfile.copy(methodDurationOverrides = mapOf(ranarrDef.id to 12.0)),
            0L
        )
        assertEquals(rBase.netProfitGp, rSlowDur.netProfitGp)
        assertTrue(rSlowDur.gpPerActiveMin < rBase.gpPerActiveMin)
    }

    @Test
    fun dailyPlan_includesOptedInHourlyMicroSessionWithinCap() {
        val bfDef = RoutineDef(
            id = "mmg_bf_test",
            title = "Smelting mithril bars at Blast Furnace",
            shortTitle = "BF Mithril",
            kind = RoutineKind.HOURLY_MMG,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = true,
            category = "Blast Furnace",
            reqSkills = mapOf(Skill.SMITHING to 50),
            inputs = listOf(RoutineItemFlow(447, "Mithril ore", 900.0, 200)),
            outputs = listOf(RoutineItemFlow(2359, "Mithril bar", 900.0, 650)),
            effort = EffortLevel.HIGH,
            baseRate = 3600.0,
            rateUnit = "bars/hr"
        )
        val profile = BondProfile(
            skillLevels = BondProfile.presetLevels("mid"),
            wellness = WellnessSettings(dailyCapMinutes = 25, restDaysPerWeek = 2),
            includeHourlyInPlan = true,
            maxAutoPlanEffort = EffortLevel.LOW,
            favoriteRoutineIds = setOf(bfDef.id) // starred explicitly
        )
        val routines = BondPlanner.evaluateAllRoutines(emptyMap(), profile, 0L, listOf(bfDef))
        val plan = BondPlanner.buildDailyPlan(14_000_000L, routines, profile, DailyStats("2026-12-23"))
        assertTrue(plan.suggestedRuns.any { it.def.id == bfDef.id })
    }

    @Test
    fun customQuietHours_handlesLateNightAndMorningWindows() {
        val custom = WellnessSettings(
            wakeStartMinutes = 10 * 60 + 15,
            wakeEndMinutes = 23 * 60 + 45,
            focusBlockEnabled = true,
            focusStartMinutes = 13 * 60,
            focusEndMinutes = 18 * 60,
            quietNotifications = true
        )
        assertTrue(OsrsMath.isMinuteQuiet(9 * 60 + 30, custom))
        assertFalse(OsrsMath.isMinuteQuiet(11 * 60, custom))
        assertTrue(OsrsMath.isMinuteQuiet(14 * 60, custom))
        assertFalse(OsrsMath.isMinuteQuiet(20 * 60, custom))
        assertTrue(OsrsMath.isMinuteQuiet(23 * 60 + 50, custom))
    }
}
