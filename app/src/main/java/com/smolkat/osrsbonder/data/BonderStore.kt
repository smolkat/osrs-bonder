package com.smolkat.osrsbonder.data

import android.content.Context
import com.smolkat.osrsbonder.core.AccentPalette
import com.smolkat.osrsbonder.core.ActiveTimerSession
import com.smolkat.osrsbonder.core.BondProfile
import com.smolkat.osrsbonder.core.DailyStats
import com.smolkat.osrsbonder.core.DiaryTier
import com.smolkat.osrsbonder.core.EffortLevel
import com.smolkat.osrsbonder.core.ItemQuote
import com.smolkat.osrsbonder.core.LedgerEntry
import com.smolkat.osrsbonder.core.MembershipMode
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.PriceMode
import com.smolkat.osrsbonder.core.PricePoint
import com.smolkat.osrsbonder.core.Skill
import com.smolkat.osrsbonder.core.ThemeMode
import com.smolkat.osrsbonder.core.WellnessSettings
import org.json.JSONArray
import org.json.JSONObject

class BonderStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProfile(): BondProfile {
        val raw = prefs.getString(KEY_PROFILE, null) ?: return BondProfile()
        return try {
            val o = JSONObject(raw)
            val skillMap = BondProfile.defaultStarterLevels().toMutableMap()
            val skObj = o.optJSONObject("skills")
            if (skObj != null) {
                val keys = skObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val sk = Skill.entries.firstOrNull { it.name == k } ?: continue
                    skillMap[sk] = skObj.optInt(k, 1).coerceIn(1, 99)
                }
            }
            val cooldowns = HashMap<String, Long>()
            val cdObj = o.optJSONObject("cooldowns")
            if (cdObj != null) {
                val keys = cdObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    cooldowns[k] = cdObj.optLong(k, 0L)
                }
            }
            val limits = HashMap<Int, Long>()
            val lmObj = o.optJSONObject("limits")
            if (lmObj != null) {
                val keys = lmObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val id = k.toIntOrNull() ?: continue
                    limits[id] = lmObj.optLong(k, 0L)
                }
            }
            val favs = HashSet<String>()
            val favArr = o.optJSONArray("favs")
            if (favArr != null) {
                for (i in 0 until favArr.length()) favs.add(favArr.optString(i))
            } else {
                favs.addAll(BondProfile().favoriteRoutineIds)
            }
            val rates = HashMap<String, Double>()
            val rObj = o.optJSONObject("rates")
            if (rObj != null) {
                val keys = rObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = rObj.optDouble(k, 1.0)
                    if (v.isFinite() && v in 0.1..5.0) rates[k] = v
                }
            }
            val durations = HashMap<String, Double>()
            val dObj = o.optJSONObject("durations")
            if (dObj != null) {
                val keys = dObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = dObj.optDouble(k, 0.0)
                    if (v.isFinite() && v in 0.25..120.0) durations[k] = v
                }
            }
            val wObj = o.optJSONObject("wellness") ?: JSONObject()
            val wellness = WellnessSettings(
                dailyCapMinutes = wObj.optInt("dailyCapMinutes", 20).coerceIn(5, 120),
                restDaysPerWeek = wObj.optInt("restDaysPerWeek", 2).coerceIn(0, 4),
                wakeStartMinutes = wObj.optInt("wakeStartMinutes", 8 * 60),
                wakeEndMinutes = wObj.optInt("wakeEndMinutes", 22 * 60 + 30),
                focusBlockEnabled = wObj.optBoolean("focusBlockEnabled", false),
                focusStartMinutes = wObj.optInt("focusStartMinutes", 9 * 60),
                focusEndMinutes = wObj.optInt("focusEndMinutes", 17 * 60),
                quietNotifications = wObj.optBoolean("quietNotifications", true),
                eyeBreakTips = wObj.optBoolean("eyeBreakTips", true)
            )
            BondProfile(
                rsn = o.optString("rsn", ""),
                skillLevels = skillMap,
                varrockDiary = DiaryTier.entries.firstOrNull { it.name == o.optString("varrockDiary") } ?: DiaryTier.MEDIUM,
                herbPatches = o.optInt("herbPatches", 7).coerceIn(4, 10),
                miscellaniaUnlocked = o.optBoolean("miscellaniaUnlocked", true),
                nmzHerbBoxesUnlocked = o.optBoolean("nmzHerbBoxesUnlocked", false),
                vaultGp = o.optLong("vaultGp", 0L).coerceAtLeast(0L),
                membershipMode = MembershipMode.entries.firstOrNull { it.name == o.optString("membershipMode") } ?: MembershipMode.P2P_SUSTAIN,
                membershipDaysLeft = o.optInt("membershipDaysLeft", 10).coerceIn(0, 365),
                bondsFunded = o.optInt("bondsFunded", 0).coerceAtLeast(0),
                passiveFlipGpPerDay = o.optLong("passiveFlipGpPerDay", 200_000L).coerceAtLeast(0L),
                flipCapitalGp = o.optLong("flipCapitalGp", 5_000_000L).coerceAtLeast(100_000L),
                bondBuyAlertGp = o.optLong("bondBuyAlertGp", 0L).coerceAtLeast(0L),
                priceMode = PriceMode.entries.firstOrNull { it.name == o.optString("priceMode") } ?: PriceMode.INSTANT,
                themeMode = ThemeMode.entries.firstOrNull { it.name == o.optString("themeMode") } ?: ThemeMode.DARK,
                accentPalette = AccentPalette.entries.firstOrNull { it.name == o.optString("accentPalette") } ?: AccentPalette.EMERALD,
                syncIntervalMinutes = o.optInt("syncIntervalMinutes", 5),
                balancedStreakDays = o.optInt("balancedStreakDays", 0).coerceAtLeast(0),
                lastBalancedDateKey = o.optString("lastBalancedDateKey", ""),
                includeHourlyInPlan = o.optBoolean("includeHourlyInPlan", true),
                maxAutoPlanEffort = EffortLevel.entries.firstOrNull { it.name == o.optString("maxAutoPlanEffort") } ?: EffortLevel.MODERATE,
                wellness = wellness,
                routineCooldownEndsMs = cooldowns,
                limitResetsMs = limits,
                favoriteRoutineIds = favs,
                methodRateMultipliers = rates,
                methodDurationOverrides = durations
            )
        } catch (_: Exception) {
            BondProfile()
        }
    }

    fun saveProfile(profile: BondProfile) {
        val o = JSONObject()
        o.put("rsn", profile.rsn)
        val skObj = JSONObject()
        profile.skillLevels.forEach { (k, v) -> skObj.put(k.name, v) }
        o.put("skills", skObj)
        o.put("varrockDiary", profile.varrockDiary.name)
        o.put("herbPatches", profile.herbPatches)
        o.put("miscellaniaUnlocked", profile.miscellaniaUnlocked)
        o.put("nmzHerbBoxesUnlocked", profile.nmzHerbBoxesUnlocked)
        o.put("vaultGp", profile.vaultGp)
        o.put("membershipMode", profile.membershipMode.name)
        o.put("membershipDaysLeft", profile.membershipDaysLeft)
        o.put("bondsFunded", profile.bondsFunded)
        o.put("passiveFlipGpPerDay", profile.passiveFlipGpPerDay)
        o.put("flipCapitalGp", profile.flipCapitalGp)
        o.put("bondBuyAlertGp", profile.bondBuyAlertGp)
        o.put("priceMode", profile.priceMode.name)
        o.put("themeMode", profile.themeMode.name)
        o.put("accentPalette", profile.accentPalette.name)
        o.put("syncIntervalMinutes", profile.syncIntervalMinutes)
        o.put("balancedStreakDays", profile.balancedStreakDays)
        o.put("lastBalancedDateKey", profile.lastBalancedDateKey)
        o.put("includeHourlyInPlan", profile.includeHourlyInPlan)
        o.put("maxAutoPlanEffort", profile.maxAutoPlanEffort.name)
        val wObj = JSONObject()
        wObj.put("dailyCapMinutes", profile.wellness.dailyCapMinutes)
        wObj.put("restDaysPerWeek", profile.wellness.restDaysPerWeek)
        wObj.put("wakeStartMinutes", profile.wellness.wakeStartMinutes)
        wObj.put("wakeEndMinutes", profile.wellness.wakeEndMinutes)
        wObj.put("focusBlockEnabled", profile.wellness.focusBlockEnabled)
        wObj.put("focusStartMinutes", profile.wellness.focusStartMinutes)
        wObj.put("focusEndMinutes", profile.wellness.focusEndMinutes)
        wObj.put("quietNotifications", profile.wellness.quietNotifications)
        wObj.put("eyeBreakTips", profile.wellness.eyeBreakTips)
        o.put("wellness", wObj)
        val cdObj = JSONObject()
        profile.routineCooldownEndsMs.forEach { (k, v) -> cdObj.put(k, v) }
        o.put("cooldowns", cdObj)
        val lmObj = JSONObject()
        profile.limitResetsMs.forEach { (k, v) -> lmObj.put(k.toString(), v) }
        o.put("limits", lmObj)
        val favArr = JSONArray()
        profile.favoriteRoutineIds.forEach { favArr.put(it) }
        o.put("favs", favArr)
        val rObj = JSONObject()
        profile.methodRateMultipliers.forEach { (k, v) -> rObj.put(k, v) }
        o.put("rates", rObj)
        val dObj = JSONObject()
        profile.methodDurationOverrides.forEach { (k, v) -> dObj.put(k, v) }
        o.put("durations", dObj)
        prefs.edit().putString(KEY_PROFILE, o.toString()).apply()
    }

    fun loadDailyStats(dateKey: String = OsrsMath.currentDateKey()): DailyStats {
        val raw = prefs.getString(KEY_DAILY_STATS, null) ?: return DailyStats(dateKey)
        return try {
            val o = JSONObject(raw)
            if (o.optString("dateKey") != dateKey) {
                DailyStats(dateKey)
            } else {
                val arr = o.optJSONArray("completed") ?: JSONArray()
                val ids = (0 until arr.length()).map { arr.optString(it) }
                DailyStats(
                    dateKey = dateKey,
                    loggedGp = o.optLong("loggedGp", 0L),
                    loggedPassiveGp = o.optLong("loggedPassiveGp", 0L),
                    loggedMinutes = o.optDouble("loggedMinutes", 0.0),
                    completedRoutineIds = ids,
                    breaksTaken = o.optInt("breaksTaken", 0)
                )
            }
        } catch (_: Exception) {
            DailyStats(dateKey)
        }
    }

    fun saveDailyStats(stats: DailyStats) {
        val o = JSONObject()
        o.put("dateKey", stats.dateKey)
        o.put("loggedGp", stats.loggedGp)
        o.put("loggedPassiveGp", stats.loggedPassiveGp)
        o.put("loggedMinutes", stats.loggedMinutes)
        o.put("breaksTaken", stats.breaksTaken)
        val arr = JSONArray()
        stats.completedRoutineIds.forEach { arr.put(it) }
        o.put("completed", arr)
        prefs.edit().putString(KEY_DAILY_STATS, o.toString()).apply()
    }

    fun loadActiveSession(): ActiveTimerSession? {
        val raw = prefs.getString(KEY_ACTIVE_SESSION, null) ?: return null
        return try {
            val o = JSONObject(raw)
            ActiveTimerSession(
                routineId = o.optString("routineId"),
                title = o.optString("title"),
                startedAtWallMs = o.optLong("startedAtWallMs"),
                durationMs = o.optLong("durationMs"),
                estimatedGp = o.optLong("estimatedGp")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveActiveSession(session: ActiveTimerSession?) {
        if (session == null) {
            prefs.edit().remove(KEY_ACTIVE_SESSION).apply()
            return
        }
        val o = JSONObject()
        o.put("routineId", session.routineId)
        o.put("title", session.title)
        o.put("startedAtWallMs", session.startedAtWallMs)
        o.put("durationMs", session.durationMs)
        o.put("estimatedGp", session.estimatedGp)
        prefs.edit().putString(KEY_ACTIVE_SESSION, o.toString()).apply()
    }

    fun loadLedger(): List<LedgerEntry> {
        val raw = prefs.getString(KEY_LEDGER, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<LedgerEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    LedgerEntry(
                        id = o.optLong("id"),
                        timestampMs = o.optLong("ts"),
                        label = o.optString("label"),
                        gp = o.optLong("gp"),
                        minutes = o.optDouble("min"),
                        isPassive = o.optBoolean("passive")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveLedger(entries: List<LedgerEntry>) {
        val arr = JSONArray()
        for (e in entries.take(50)) {
            val o = JSONObject()
            o.put("id", e.id)
            o.put("ts", e.timestampMs)
            o.put("label", e.label)
            o.put("gp", e.gp)
            o.put("min", e.minutes)
            o.put("passive", e.isPassive)
            arr.put(o)
        }
        prefs.edit().putString(KEY_LEDGER, arr.toString()).apply()
    }

    fun loadQuotes(): Pair<Map<Int, ItemQuote>, Long> {
        val raw = prefs.getString(KEY_QUOTES, null) ?: return emptyMap<Int, ItemQuote>() to 0L
        val ts = prefs.getLong(KEY_QUOTES_TS, 0L)
        return try {
            val root = JSONObject(raw)
            val map = HashMap<Int, ItemQuote>(root.length())
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toIntOrNull() ?: continue
                val a = root.optJSONArray(k) ?: continue
                if (a.length() >= 14) {
                    map[id] = ItemQuote(
                        high = a.optLong(0), low = a.optLong(1),
                        highTimeSec = a.optLong(2), lowTimeSec = a.optLong(3),
                        avg1hHigh = a.optLong(4), avg1hLow = a.optLong(5),
                        avg6hHigh = a.optLong(6), avg6hLow = a.optLong(7),
                        avg24hHigh = a.optLong(8), avg24hLow = a.optLong(9),
                        vol1hHigh = a.optLong(10), vol1hLow = a.optLong(11),
                        vol24hHigh = a.optLong(12), vol24hLow = a.optLong(13)
                    )
                }
            }
            map to ts
        } catch (_: Exception) {
            emptyMap<Int, ItemQuote>() to 0L
        }
    }

    fun saveQuotes(quotes: Map<Int, ItemQuote>, fetchedAtMs: Long) {
        val root = JSONObject()
        for ((id, q) in quotes) {
            val a = JSONArray()
            a.put(q.high); a.put(q.low); a.put(q.highTimeSec); a.put(q.lowTimeSec)
            a.put(q.avg1hHigh); a.put(q.avg1hLow); a.put(q.avg6hHigh); a.put(q.avg6hLow)
            a.put(q.avg24hHigh); a.put(q.avg24hLow); a.put(q.vol1hHigh); a.put(q.vol1hLow)
            a.put(q.vol24hHigh); a.put(q.vol24hLow)
            root.put(id.toString(), a)
        }
        prefs.edit()
            .putString(KEY_QUOTES, root.toString())
            .putLong(KEY_QUOTES_TS, fetchedAtMs)
            .apply()
    }

    fun loadBondHistory(): List<PricePoint> {
        val raw = prefs.getString(KEY_BOND_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<PricePoint>(arr.length())
            for (i in 0 until arr.length()) {
                val a = arr.optJSONArray(i) ?: continue
                val ts = a.optLong(0)
                val lo = if (a.isNull(1)) null else a.optLong(1).takeIf { it > 0L }
                val hi = if (a.isNull(2)) null else a.optLong(2).takeIf { it > 0L }
                val vl = a.optLong(3)
                val vh = a.optLong(4)
                list.add(PricePoint(ts, lo, hi, vl, vh))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBondHistory(history: List<PricePoint>) {
        val arr = JSONArray()
        for (p in history.takeLast(140)) {
            val a = JSONArray()
            a.put(p.timestampSec)
            a.put(p.avgLow ?: JSONObject.NULL)
            a.put(p.avgHigh ?: JSONObject.NULL)
            a.put(p.lowVol)
            a.put(p.highVol)
            arr.put(a)
        }
        prefs.edit().putString(KEY_BOND_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "osrs_bonder_prefs"
        private const val KEY_PROFILE = "profile_json"
        private const val KEY_DAILY_STATS = "daily_stats_json"
        private const val KEY_ACTIVE_SESSION = "active_session_json"
        private const val KEY_LEDGER = "ledger_json"
        private const val KEY_QUOTES = "quotes_json"
        private const val KEY_QUOTES_TS = "quotes_ts"
        private const val KEY_BOND_HISTORY = "bond_history_json"
    }
}
