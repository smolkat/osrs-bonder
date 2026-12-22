package com.smolkat.osrsbonder.core

enum class Skill(
    val displayName: String,
    val shortName: String,
    val colorHex: Int
) {
    ATTACK("Attack", "ATK", 0xFF9B2C2C.toInt()),
    STRENGTH("Strength", "STR", 0xFF2F855A.toInt()),
    DEFENCE("Defence", "DEF", 0xFF4A7BB7.toInt()),
    HITPOINTS("Hitpoints", "HP", 0xFFC53030.toInt()),
    RANGED("Ranged", "RNG", 0xFF5A8A3C.toInt()),
    PRAYER("Prayer", "PRY", 0xFFD6B94D.toInt()),
    MAGIC("Magic", "MAG", 0xFF3B6FD4.toInt()),
    COOKING("Cooking", "CKG", 0xFF7B4FA3.toInt()),
    WOODCUTTING("Woodcutting", "WC", 0xFF7A5633.toInt()),
    FLETCHING("Fletching", "FLT", 0xFF2D8A7B.toInt()),
    FISHING("Fishing", "FSH", 0xFF4C86A8.toInt()),
    FIREMAKING("Firemaking", "FM", 0xFFD96B27.toInt()),
    CRAFTING("Crafting", "CRF", 0xFF9C784E.toInt()),
    SMITHING("Smithing", "SMT", 0xFF6B7280.toInt()),
    MINING("Mining", "MIN", 0xFF64748B.toInt()),
    HERBLORE("Herblore", "HRB", 0xFF228B22.toInt()),
    AGILITY("Agility", "AGI", 0xFF355C9C.toInt()),
    THIEVING("Thieving", "THV", 0xFF8B4789.toInt()),
    SLAYER("Slayer", "SLY", 0xFF4A4A4A.toInt()),
    FARMING("Farming", "FRM", 0xFF4F9A3F.toInt()),
    RUNECRAFT("Runecraft", "RC", 0xFFB8A038.toInt()),
    HUNTER("Hunter", "HNT", 0xFF7A6848.toInt()),
    CONSTRUCTION("Construction", "CON", 0xFFA67C52.toInt()),
    SAILING("Sailing", "SAI", 0xFF1D8FA8.toInt());

    companion object {
        fun fromName(raw: String): Skill? {
            val norm = raw.trim().lowercase()
            return when (norm) {
                "runecrafting", "runecraft" -> RUNECRAFT
                "defence", "defense" -> DEFENCE
                "hitpoints", "hp", "constitution" -> HITPOINTS
                "range", "ranged" -> RANGED
                else -> entries.firstOrNull {
                    it.displayName.lowercase() == norm || it.shortName.lowercase() == norm
                }
            }
        }
    }
}

enum class DiaryTier(val label: String, val shortLabel: String, val rank: Int, val battlestaves: Int) {
    NONE("None", "None", 0, 0),
    EASY("Easy", "Easy", 1, 15),
    MEDIUM("Medium", "Med", 2, 30),
    HARD("Hard", "Hard", 3, 60),
    ELITE("Elite", "Elite", 4, 120);

    companion object {
        fun fromRank(rank: Int): DiaryTier = entries.firstOrNull { it.rank == rank } ?: NONE
    }
}

enum class MembershipMode(val label: String, val shortLabel: String) {
    P2P_SUSTAIN("P2P Sustain", "P2P"),
    F2P_LAUNCH("F2P First Bond", "F2P")
}

enum class EffortLevel(val label: String, val shortLabel: String, val rank: Int) {
    LOW("Low / AFK", "Low", 1),
    MODERATE("Moderate", "Mod", 2),
    HIGH("High / Active", "High", 3);

    companion object {
        fun fromString(raw: String): EffortLevel {
            val s = raw.trim().lowercase()
            return when {
                s.contains("low") || s.contains("afk") || s.contains("none") -> LOW
                s.contains("high") || s.contains("extreme") -> HIGH
                else -> MODERATE
            }
        }
    }
}

enum class PriceMode(val label: String, val shortLabel: String, val description: String) {
    INSTANT("Instant", "Inst", "Buy high, sell low (realistic right now)"),
    MID("Midpoint", "Mid", "Average of instant high & low"),
    AVG_1H("1h Avg", "1h", "1-hour volume-weighted GE average"),
    OPTIMISTIC("Patient", "Opt", "Buy low, sell high (patient offers)")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light")
}

enum class AccentPalette(val label: String, val hex: Int, val onAccentHex: Int) {
    EMERALD("Emerald", 0xFF10B981.toInt(), 0xFF042F2E.toInt()),
    GOLD("Gold", 0xFFF59E0B.toInt(), 0xFF1C1917.toInt()),
    RUNE("Rune", 0xFF38BDF8.toInt(), 0xFF082F49.toInt()),
    CRIMSON("Crimson", 0xFFF43F5E.toInt(), 0xFFFFFFFF.toInt())
}

enum class RoutineKind(val label: String) {
    HOURLY("Recurring"),
    DAILY("Daily"),
    MULTI_DAY("48h"),
    F2P_SESSION("F2P Low-Effort"),
    HOURLY_MMG("Money Maker")
}

enum class RoutineFilter(val label: String) {
    ALL("All"),
    READY("Ready"),
    RECURRING("Recurring"),
    HOURLY("Hourly"),
    BLAST_FURNACE("Blast Furn."),
    F2P("F2P"),
    CUSTOM("Custom Rate"),
    FAVORITES("Favs"),
    LOCKED("Locked")
}

data class ItemQuote(
    val high: Long = 0L,
    val low: Long = 0L,
    val highTimeSec: Long = 0L,
    val lowTimeSec: Long = 0L,
    val avg1hHigh: Long = 0L,
    val avg1hLow: Long = 0L,
    val avg6hHigh: Long = 0L,
    val avg6hLow: Long = 0L,
    val avg24hHigh: Long = 0L,
    val avg24hLow: Long = 0L,
    val vol1hHigh: Long = 0L,
    val vol1hLow: Long = 0L,
    val vol24hHigh: Long = 0L,
    val vol24hLow: Long = 0L
) {
    val mid: Long
        get() = when {
            high > 0L && low > 0L -> (high + low) / 2L
            high > 0L -> high
            low > 0L -> low
            avg1hHigh > 0L && avg1hLow > 0L -> (avg1hHigh + avg1hLow) / 2L
            avg24hHigh > 0L && avg24hLow > 0L -> (avg24hHigh + avg24hLow) / 2L
            else -> 0L
        }

    val totalVol24h: Long get() = vol24hHigh + vol24hLow
    val totalVol1h: Long get() = vol1hHigh + vol1hLow
}

data class PricePoint(
    val timestampSec: Long,
    val avgLow: Long?,
    val avgHigh: Long?,
    val lowVol: Long,
    val highVol: Long
) {
    val mid: Long?
        get() = when {
            avgLow != null && avgHigh != null -> (avgLow + avgHigh) / 2L
            avgLow != null -> avgLow
            avgHigh != null -> avgHigh
            else -> null
        }
}

data class RoutineItemFlow(
    val itemId: Int,
    val name: String,
    val qty: Double,
    val fallbackPrice: Long,
    val taxExempt: Boolean = false,
    val perKill: Boolean = false
)

data class RoutineDef(
    val id: String,
    val title: String,
    val shortTitle: String,
    val kind: RoutineKind,
    val activeMinutes: Double,
    val cooldownHours: Double,
    val membersOnly: Boolean,
    val category: String,
    val reqSkills: Map<Skill, Int> = emptyMap(),
    val reqDiary: DiaryTier = DiaryTier.NONE,
    val note: String = "",
    val tip: String = "",
    val inputs: List<RoutineItemFlow> = emptyList(),
    val outputs: List<RoutineItemFlow> = emptyList(),
    val effort: EffortLevel = EffortLevel.LOW,
    val baseRate: Double = 0.0,
    val rateUnit: String = "",
    val wikiProfitPerHr: Long = 0L,
    val risky: Boolean = false,
    val herbTier: Boolean = false,
    val birdHouseTier: Boolean = false,
    val scalesWithHerbPatches: Boolean = false,
    val scalesWithVarrockDiary: Boolean = false,
    val basePatchYield: Double = 8.8
)

data class RoutineEval(
    val def: RoutineDef,
    val grossOutGp: Long,
    val inputCostGp: Long,
    val geTaxGp: Long,
    val netProfitGp: Long,
    val gpPerActiveMin: Long,
    val gpPerHour: Long,
    val unlocked: Boolean,
    val missingReqs: String,
    val cooldownEndMs: Long,
    val cooldownRemainingMs: Long,
    val isReady: Boolean,
    val variantLabel: String = "",
    val rateMultiplier: Double = 1.0,
    val effectiveActiveMinutes: Double = def.activeMinutes,
    val effectiveRate: Double = def.baseRate,
    val hasCustomRate: Boolean = false,
    val usesWikiFallback: Boolean = false
)

data class HerbRankEntry(
    val id: String,
    val herbName: String,
    val farmingReq: Int,
    val netProfitGp: Long,
    val gpPerMin: Long,
    val unlocked: Boolean,
    val rateMultiplier: Double = 1.0
)

data class FlipCandidateDef(
    val id: Int,
    val name: String,
    val category: String,
    val buyLimit: Int,
    val members: Boolean,
    val fallbackBuy: Long,
    val fallbackSell: Long,
    val fallbackVol24h: Long
)

data class FlipCandidateEval(
    val def: FlipCandidateDef,
    val buyPrice: Long,
    val sellPrice: Long,
    val taxPerUnit: Long,
    val netProfitPerUnit: Long,
    val maxQtyByCapital: Int,
    val suggestedQty: Int,
    val profitPerLimit: Long,
    val roiPct: Double,
    val vol24h: Long,
    val safetyScore: Int,
    val isSafe: Boolean,
    val isTaxExempt: Boolean,
    val verdict: String,
    val reasons: List<String>
)

data class BondTimingAnalysis(
    val instantBuy: Long,
    val instantSell: Long,
    val midPrice: Long,
    val avg24h: Long,
    val rangeLow: Long,
    val rangeHigh: Long,
    val percentile: Double,
    val rsi14: Double,
    val modifiedZScore: Double,
    val trendSlopePct: Double,
    val fairLow: Long,
    val fairHigh: Long,
    val isAnomaly: Boolean,
    val verdict: String,
    val advice: String,
    val scoreTone: Int,
    val points: List<Double>,
    val anomalyIndices: Set<Int>
)

data class WellnessSettings(
    val dailyCapMinutes: Int = 20,
    val restDaysPerWeek: Int = 2,
    val wakeStartMinutes: Int = 8 * 60,
    val wakeEndMinutes: Int = 22 * 60 + 30,
    val focusBlockEnabled: Boolean = false,
    val focusStartMinutes: Int = 9 * 60,
    val focusEndMinutes: Int = 17 * 60,
    val quietNotifications: Boolean = true,
    val eyeBreakTips: Boolean = true
)

data class ActiveTimerSession(
    val routineId: String,
    val title: String,
    val startedAtWallMs: Long,
    val durationMs: Long,
    val estimatedGp: Long
) {
    fun remainingMs(nowMs: Long): Long = (startedAtWallMs + durationMs - nowMs).coerceAtLeast(0L)
    fun elapsedMinutes(nowMs: Long): Double = ((nowMs - startedAtWallMs).coerceAtLeast(0L)) / 60_000.0
    fun progress(nowMs: Long): Float {
        if (durationMs <= 0L) return 1f
        return ((nowMs - startedAtWallMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}

data class LedgerEntry(
    val id: Long,
    val timestampMs: Long,
    val label: String,
    val gp: Long,
    val minutes: Double,
    val isPassive: Boolean
)

data class DailyStats(
    val dateKey: String,
    val loggedGp: Long = 0L,
    val loggedPassiveGp: Long = 0L,
    val loggedMinutes: Double = 0.0,
    val completedRoutineIds: List<String> = emptyList(),
    val breaksTaken: Int = 0
)

data class BondProfile(
    val rsn: String = "",
    val skillLevels: Map<Skill, Int> = defaultStarterLevels(),
    val varrockDiary: DiaryTier = DiaryTier.MEDIUM,
    val herbPatches: Int = 7,
    val miscellaniaUnlocked: Boolean = true,
    val nmzHerbBoxesUnlocked: Boolean = false,
    val vaultGp: Long = 0L,
    val membershipMode: MembershipMode = MembershipMode.P2P_SUSTAIN,
    val membershipDaysLeft: Int = 10,
    val bondsFunded: Int = 0,
    val passiveFlipGpPerDay: Long = 200_000L,
    val flipCapitalGp: Long = 5_000_000L,
    val bondBuyAlertGp: Long = 0L,
    val priceMode: PriceMode = PriceMode.INSTANT,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.EMERALD,
    val syncIntervalMinutes: Int = 5,
    val balancedStreakDays: Int = 0,
    val lastBalancedDateKey: String = "",
    val includeHourlyInPlan: Boolean = true,
    val maxAutoPlanEffort: EffortLevel = EffortLevel.MODERATE,
    val wellness: WellnessSettings = WellnessSettings(),
    val routineCooldownEndsMs: Map<String, Long> = emptyMap(),
    val limitResetsMs: Map<Int, Long> = emptyMap(),
    val favoriteRoutineIds: Set<String> = setOf("best_herb_run", "best_birdhouse", "zaff_battlestaves"),
    val methodRateMultipliers: Map<String, Double> = emptyMap(),
    val methodDurationOverrides: Map<String, Double> = emptyMap()
) {
    fun levelOf(skill: Skill): Int = (skillLevels[skill] ?: 1).coerceIn(1, 99)

    companion object {
        fun defaultStarterLevels(): Map<Skill, Int> = Skill.entries.associateWith {
            when (it) {
                Skill.FARMING -> 50
                Skill.HUNTER -> 55
                Skill.CRAFTING -> 40
                Skill.CONSTRUCTION -> 30
                Skill.MAGIC -> 55
                Skill.COOKING -> 54
                Skill.WOODCUTTING -> 45
                Skill.HERBLORE -> 35
                Skill.SMITHING -> 50
                Skill.MINING -> 40
                else -> 30
            }
        }

        fun presetLevels(preset: String): Map<Skill, Int> = when (preset) {
            "f2p" -> Skill.entries.associateWith {
                when (it) {
                    Skill.MAGIC -> 55
                    Skill.CRAFTING -> 40
                    Skill.SMITHING -> 35
                    Skill.COOKING -> 35
                    Skill.MINING -> 40
                    else -> 1
                }
            }
            "early" -> Skill.entries.associateWith {
                when (it) {
                    Skill.FARMING -> 38
                    Skill.HUNTER -> 35
                    Skill.CRAFTING -> 30
                    Skill.MAGIC -> 55
                    Skill.CONSTRUCTION -> 25
                    else -> 25
                }
            }
            "mid" -> Skill.entries.associateWith { 60 }
            "late" -> Skill.entries.associateWith { 80 }
            "max" -> Skill.entries.associateWith { 99 }
            else -> defaultStarterLevels()
        }
    }
}

data class DailyPlan(
    val bondPrice: Long,
    val rawDailyTargetGp: Long,
    val adjustedDailyTargetGp: Long,
    val activeDaysPerBond: Int,
    val passiveContributionGp: Long,
    val activeNeededGp: Long,
    val remainingTodayGp: Long,
    val loggedTodayGp: Long,
    val loggedTodayMinutes: Double,
    val dailyCapMinutes: Int,
    val remainingMinutes: Double,
    val suggestedRuns: List<RoutineEval>,
    val suggestedMinutes: Double,
    val suggestedGp: Long,
    val isTargetMet: Boolean,
    val isTimeCapReached: Boolean,
    val runwayDays: Double,
    val surplusOrDeficitGp: Long,
    val headline: String,
    val guidance: String
)

data class UnlockHint(
    val routineTitle: String,
    val skill: Skill,
    val levelsNeeded: Int,
    val targetLevel: Int,
    val estimatedGpPerRun: Long
)
