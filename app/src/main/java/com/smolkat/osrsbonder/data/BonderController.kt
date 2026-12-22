package com.smolkat.osrsbonder.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.smolkat.osrsbonder.core.ActiveTimerSession
import com.smolkat.osrsbonder.core.BondCatalog
import com.smolkat.osrsbonder.core.BondPlanner
import com.smolkat.osrsbonder.core.BondProfile
import com.smolkat.osrsbonder.core.BondTimingAnalysis
import com.smolkat.osrsbonder.core.DailyPlan
import com.smolkat.osrsbonder.core.DailyStats
import com.smolkat.osrsbonder.core.FlipCandidateEval
import com.smolkat.osrsbonder.core.HerbRankEntry
import com.smolkat.osrsbonder.core.ItemQuote
import com.smolkat.osrsbonder.core.LedgerEntry
import com.smolkat.osrsbonder.core.MarketAnalyzer
import com.smolkat.osrsbonder.core.MembershipMode
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.PricePoint
import com.smolkat.osrsbonder.core.RoutineDef
import com.smolkat.osrsbonder.core.RoutineEval
import com.smolkat.osrsbonder.core.UnlockHint
import com.smolkat.osrsbonder.receiver.RoutineReminderReceiver
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class BonderController(private val appContext: Context) {
    private val store = BonderStore(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    var profile: BondProfile = store.loadProfile()
        private set
    var dailyStats: DailyStats = store.loadDailyStats()
        private set
    var activeSession: ActiveTimerSession? = store.loadActiveSession()
        private set
    var ledger: List<LedgerEntry> = store.loadLedger()
        private set
    var quotes: Map<Int, ItemQuote> = emptyMap()
        private set
    var lastSyncMs: Long = 0L
        private set
    var bondHistory: List<PricePoint> = store.loadBondHistory()
        private set
    var isSyncing: Boolean = false
        private set
    var statusMessage: String = ""
        private set
    var errorMessage: String = ""
        private set
    var isHiscoresLoading: Boolean = false
        private set

    val hourlyMethods: List<RoutineDef> = MoneyMakerRepository.load(appContext)
    private val trackedIdsCache: Set<Int> by lazy { buildTrackedIds() }

    init {
        val cached = store.loadQuotes()
        quotes = cached.first
        lastSyncMs = cached.second
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        mainHandler.post { listeners.forEach { it() } }
    }

    fun clearMessages() {
        statusMessage = ""
        errorMessage = ""
    }

    private fun ensureTodayRollover() {
        val today = OsrsMath.currentDateKey()
        if (dailyStats.dateKey != today) {
            dailyStats = DailyStats(today)
            store.saveDailyStats(dailyStats)
        }
    }

    fun trackedItemIds(): Set<Int> = trackedIdsCache

    private fun buildTrackedIds(): Set<Int> {
        val ids = HashSet<Int>(1400)
        ids.add(OsrsMath.BOND_ITEM_ID)
        val allRoutines = BondCatalog.HERB_RUNS + BondCatalog.BIRDHOUSE_RUNS + BondCatalog.STANDALONE_ROUTINES + hourlyMethods
        for (r in allRoutines) {
            r.inputs.forEach { if (it.itemId > 0) ids.add(it.itemId) }
            r.outputs.forEach { if (it.itemId > 0) ids.add(it.itemId) }
        }
        BondCatalog.FLIP_CANDIDATES.forEach { ids.add(it.id) }
        return ids
    }

    fun bondAnalysis(): BondTimingAnalysis {
        return MarketAnalyzer.analyzeBondTiming(quotes[OsrsMath.BOND_ITEM_ID], bondHistory)
    }

    fun evaluatedRoutines(nowMs: Long = System.currentTimeMillis()): List<RoutineEval> {
        return BondPlanner.evaluateAllRoutines(quotes, profile, nowMs, extraHourlyMethods = hourlyMethods)
    }

    fun herbRankings(nowMs: Long = System.currentTimeMillis()): List<HerbRankEntry> {
        return BondPlanner.rankHerbs(quotes, profile, nowMs)
    }

    fun flipOpportunities(): List<FlipCandidateEval> {
        return MarketAnalyzer.evaluateFlipCandidates(
            candidates = BondCatalog.FLIP_CANDIDATES,
            quotes = quotes,
            capitalGp = profile.flipCapitalGp,
            membersOnlyAllowed = profile.membershipMode == MembershipMode.P2P_SUSTAIN,
            priceMode = profile.priceMode
        )
    }

    fun dailyPlan(nowMs: Long = System.currentTimeMillis()): DailyPlan {
        ensureTodayRollover()
        val bondPrice = bondAnalysis().midPrice
        val routines = evaluatedRoutines(nowMs)
        return BondPlanner.buildDailyPlan(bondPrice, routines, profile, dailyStats)
    }

    fun closestUnlocks(nowMs: Long = System.currentTimeMillis()): List<UnlockHint> {
        return BondPlanner.findClosestUnlocks(quotes, profile, nowMs)
    }

    fun updateProfile(transform: (BondProfile) -> BondProfile) {
        profile = transform(profile)
        store.saveProfile(profile)
        notifyListeners()
    }

    fun syncPrices(silent: Boolean = false) {
        if (isSyncing) return
        isSyncing = true
        if (!silent) {
            errorMessage = ""
            statusMessage = "Syncing live OSRS Wiki prices..."
        }
        notifyListeners()
        val ids = trackedItemIds()
        executor.execute {
            try {
                val snap = WikiPriceClient.fetchSnapshot(ids)
                mainHandler.post {
                    quotes = snap.quotes
                    lastSyncMs = snap.fetchedAtMs
                    if (snap.bondHistory6h.isNotEmpty()) {
                        bondHistory = snap.bondHistory6h
                        store.saveBondHistory(bondHistory)
                    }
                    store.saveQuotes(quotes, lastSyncMs)
                    isSyncing = false
                    if (!silent) {
                        statusMessage = "Synced ${snap.itemCount} live items · Bond ${OsrsMath.formatGp(bondAnalysis().midPrice)}"
                    }
                    notifyListeners()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isSyncing = false
                    if (!silent) {
                        errorMessage = "Sync failed: ${e.message ?: "network error"} (using cached/fallback prices)"
                    }
                    notifyListeners()
                }
            }
        }
    }

    fun importHiscores(rsn: String) {
        val clean = rsn.trim()
        if (clean.isEmpty()) {
            errorMessage = "Enter a RuneScape username first"
            notifyListeners()
            return
        }
        isHiscoresLoading = true
        errorMessage = ""
        statusMessage = "Looking up $clean..."
        notifyListeners()
        executor.execute {
            try {
                val levels = HiscoresClient.fetchPlayerLevels(clean)
                mainHandler.post {
                    profile = profile.copy(rsn = clean, skillLevels = levels)
                    store.saveProfile(profile)
                    isHiscoresLoading = false
                    statusMessage = "Imported ${levels.size} skills for $clean"
                    notifyListeners()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isHiscoresLoading = false
                    errorMessage = e.message ?: "Hiscores lookup failed"
                    notifyListeners()
                }
            }
        }
    }

    fun toggleFavoriteRoutine(routineId: String) {
        val updated = if (routineId in profile.favoriteRoutineIds) {
            profile.favoriteRoutineIds - routineId
        } else {
            profile.favoriteRoutineIds + routineId
        }
        updateProfile { it.copy(favoriteRoutineIds = updated) }
    }

    fun setMethodOverrides(routineId: String, rateMultiplier: Double?, durationMinutes: Double?) {
        val rates = profile.methodRateMultipliers.toMutableMap()
        if (rateMultiplier == null || kotlin.math.abs(rateMultiplier - 1.0) < 0.005) {
            rates.remove(routineId)
        } else {
            rates[routineId] = rateMultiplier.coerceIn(0.1, 5.0)
        }
        val durs = profile.methodDurationOverrides.toMutableMap()
        if (durationMinutes == null || durationMinutes <= 0.0) {
            durs.remove(routineId)
        } else {
            durs[routineId] = durationMinutes.coerceIn(0.25, 120.0)
        }
        statusMessage = "Updated custom rate & session length"
        updateProfile { it.copy(methodRateMultipliers = rates, methodDurationOverrides = durs) }
    }

    fun resetMethodOverrides(routineId: String) {
        val rates = profile.methodRateMultipliers - routineId
        val durs = profile.methodDurationOverrides - routineId
        statusMessage = "Reset method back to Wiki baseline rate"
        updateProfile { it.copy(methodRateMultipliers = rates, methodDurationOverrides = durs) }
    }

    fun startRoutineTimer(ev: RoutineEval) {
        val durationMs = (ev.effectiveActiveMinutes * 60_000.0).toLong().coerceAtLeast(30_000L)
        activeSession = ActiveTimerSession(
            routineId = ev.def.id,
            title = ev.def.shortTitle,
            startedAtWallMs = System.currentTimeMillis(),
            durationMs = durationMs,
            estimatedGp = ev.netProfitGp.coerceAtLeast(0L)
        )
        store.saveActiveSession(activeSession)
        notifyListeners()
    }

    fun cancelActiveSession() {
        activeSession = null
        store.saveActiveSession(null)
        notifyListeners()
    }

    fun completeActiveSession(customGp: Long? = null) {
        val s = activeSession ?: return
        val now = System.currentTimeMillis()
        val elapsedMin = s.elapsedMinutes(now).coerceIn(0.25, 120.0)
        val gp = (customGp ?: s.estimatedGp).coerceAtLeast(0L)
        val routineEv = evaluatedRoutines(now).firstOrNull { it.def.id == s.routineId }
        val cooldownH = routineEv?.def?.cooldownHours ?: 0.0
        logCompletion(s.routineId, s.title, gp, elapsedMin, cooldownH, isPassive = false)
        activeSession = null
        store.saveActiveSession(null)
        notifyListeners()
    }

    fun logRoutineNow(ev: RoutineEval, customGp: Long? = null) {
        val gp = (customGp ?: ev.netProfitGp).coerceAtLeast(0L)
        logCompletion(
            routineId = ev.def.id,
            label = ev.def.shortTitle,
            gp = gp,
            minutes = ev.effectiveActiveMinutes,
            cooldownHours = ev.def.cooldownHours,
            isPassive = false
        )
        notifyListeners()
    }

    fun logManualProfit(label: String, gp: Long, minutes: Double, isPassive: Boolean) {
        logCompletion(
            routineId = null,
            label = label,
            gp = gp.coerceAtLeast(0L),
            minutes = minutes.coerceAtLeast(0.0),
            cooldownHours = 0.0,
            isPassive = isPassive
        )
        notifyListeners()
    }

    fun logBreakTaken() {
        ensureTodayRollover()
        dailyStats = dailyStats.copy(breaksTaken = dailyStats.breaksTaken + 1)
        store.saveDailyStats(dailyStats)
        statusMessage = "Break logged! Nice job looking after yourself."
        notifyListeners()
    }

    fun markFlipLimitHit(itemId: Int, itemName: String) {
        val resetAt = System.currentTimeMillis() + OsrsMath.FOUR_HOURS_MS
        val map = profile.limitResetsMs.toMutableMap()
        map[itemId] = resetAt
        profile = profile.copy(limitResetsMs = map)
        store.saveProfile(profile)
        scheduleQuietAlarm(
            notifId = 1000 + (itemId % 900),
            targetWallMs = resetAt,
            title = "4h Buy Limit Reset",
            text = "$itemName is ready for a quick passive flip."
        )
        statusMessage = "4h limit timer started for $itemName"
        notifyListeners()
    }

    fun clearFlipLimit(itemId: Int) {
        val map = profile.limitResetsMs.toMutableMap()
        map.remove(itemId)
        profile = profile.copy(limitResetsMs = map)
        store.saveProfile(profile)
        cancelAlarm(1000 + (itemId % 900))
        notifyListeners()
    }

    fun redeemBondFromVault() {
        val price = bondAnalysis().midPrice
        if (profile.vaultGp < price) {
            errorMessage = "Need ${OsrsMath.formatGp(price - profile.vaultGp)} more in Bond Vault"
            notifyListeners()
            return
        }
        profile = profile.copy(
            vaultGp = profile.vaultGp - price,
            membershipMode = MembershipMode.P2P_SUSTAIN,
            membershipDaysLeft = (profile.membershipDaysLeft + OsrsMath.BOND_DURATION_DAYS).coerceAtMost(365),
            bondsFunded = profile.bondsFunded + 1
        )
        store.saveProfile(profile)
        appendLedger("Bond Redeemed (+14d)", -price, 0.0, true)
        statusMessage = "Bond funded! #${profile.bondsFunded} · ${profile.membershipDaysLeft}d membership."
        notifyListeners()
    }

    fun clearCooldown(routineId: String) {
        val cd = profile.routineCooldownEndsMs.toMutableMap()
        cd.remove(routineId)
        profile = profile.copy(routineCooldownEndsMs = cd)
        store.saveProfile(profile)
        cancelAlarm(routineId.hashCode() and 0x03FF)
        notifyListeners()
    }

    private fun logCompletion(
        routineId: String?,
        label: String,
        gp: Long,
        minutes: Double,
        cooldownHours: Double,
        isPassive: Boolean
    ) {
        ensureTodayRollover()
        val now = System.currentTimeMillis()
        val newStats = dailyStats.copy(
            loggedGp = dailyStats.loggedGp + if (isPassive) 0L else gp,
            loggedPassiveGp = dailyStats.loggedPassiveGp + if (isPassive) gp else 0L,
            loggedMinutes = dailyStats.loggedMinutes + minutes,
            completedRoutineIds = if (routineId != null) dailyStats.completedRoutineIds + routineId else dailyStats.completedRoutineIds
        )
        dailyStats = newStats
        store.saveDailyStats(dailyStats)

        val newCd = profile.routineCooldownEndsMs.toMutableMap()
        if (routineId != null && cooldownHours > 0.0) {
            val endMs = now + (cooldownHours * 3600.0 * 1000.0).toLong()
            newCd[routineId] = endMs
            scheduleQuietAlarm(
                notifId = routineId.hashCode() and 0x03FF,
                targetWallMs = endMs,
                title = "$label Ready",
                text = "Quick ~${OsrsMath.formatMinutes(minutes)} routine available whenever you're free."
            )
        }

        // Update balanced streak if today's active target is met while within daily cap (+2m grace)
        val bondPrice = bondAnalysis().midPrice
        val activeDays = (OsrsMath.BOND_DURATION_DAYS - profile.wellness.restDaysPerWeek.coerceIn(0, 4) * 2).coerceIn(6, 14)
        val adjustedDaily = Math.ceil(bondPrice.toDouble() / activeDays.toDouble()).toLong()
        val activeNeeded = (adjustedDaily - profile.passiveFlipGpPerDay).coerceAtLeast(0L)
        var streak = profile.balancedStreakDays
        var lastKey = profile.lastBalancedDateKey
        val today = newStats.dateKey
        if (newStats.loggedGp >= activeNeeded && newStats.loggedMinutes <= profile.wellness.dailyCapMinutes + 2.0 && lastKey != today) {
            streak += 1
            lastKey = today
        }

        profile = profile.copy(
            vaultGp = (profile.vaultGp + gp).coerceAtLeast(0L),
            routineCooldownEndsMs = newCd,
            balancedStreakDays = streak,
            lastBalancedDateKey = lastKey
        )
        store.saveProfile(profile)
        appendLedger(label, gp, minutes, isPassive)
        statusMessage = "Logged +${OsrsMath.formatGp(gp)} from $label"
    }

    private fun appendLedger(label: String, gp: Long, minutes: Double, isPassive: Boolean) {
        val entry = LedgerEntry(
            id = System.currentTimeMillis(),
            timestampMs = System.currentTimeMillis(),
            label = label,
            gp = gp,
            minutes = minutes,
            isPassive = isPassive
        )
        ledger = listOf(entry) + ledger.take(49)
        store.saveLedger(ledger)
    }

    private fun scheduleQuietAlarm(notifId: Int, targetWallMs: Long, title: String, text: String) {
        val alarmAt = OsrsMath.clampNotificationTime(targetWallMs, profile.wellness)
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appContext, RoutineReminderReceiver::class.java).apply {
            putExtra(RoutineReminderReceiver.EXTRA_NOTIF_ID, notifId)
            putExtra(RoutineReminderReceiver.EXTRA_TITLE, title)
            putExtra(RoutineReminderReceiver.EXTRA_TEXT, text)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmAt, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmAt, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmAt, pi)
        }
    }

    private fun cancelAlarm(notifId: Int) {
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appContext, RoutineReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            appContext,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}
