package com.smolkat.osrsbonder.core

import java.text.DecimalFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

object OsrsMath {
    const val BOND_ITEM_ID = 13190
    const val COINS_ITEM_ID = 995
    const val BOND_DURATION_DAYS = 14
    const val FOUR_HOURS_MS = 4L * 3600L * 1000L
    const val GE_TAX_RATE = 0.02
    const val GE_TAX_MIN_PRICE = 50L
    const val GE_TAX_CAP = 5_000_000L

    /**
     * Exact OSRS Grand Exchange seller tax (updated May 2025):
     * - 2% floored per item sold
     * - Exempt if unit price < 50 gp
     * - Exempt for Bonds (13190) and Wiki tax-exempt starter/quest items
     * - Capped at 5,000,000 gp per item (sell >= 250M)
     */
    fun geTaxPerUnit(sellPrice: Long, itemId: Int = -1, taxExempt: Boolean = false): Long {
        if (taxExempt || sellPrice < GE_TAX_MIN_PRICE) return 0L
        if (itemId == COINS_ITEM_ID || itemId == BOND_ITEM_ID || itemId in BondCatalog.TAX_EXEMPT_IDS) return 0L
        val raw = floor(sellPrice * GE_TAX_RATE).toLong()
        return raw.coerceIn(0L, GE_TAX_CAP)
    }

    fun netSalePerUnit(sellPrice: Long, itemId: Int = -1, taxExempt: Boolean = false): Long {
        return (sellPrice - geTaxPerUnit(sellPrice, itemId, taxExempt)).coerceAtLeast(0L)
    }

    fun netFlipProfitPerUnit(
        buyPrice: Long,
        sellPrice: Long,
        itemId: Int = -1,
        taxExempt: Boolean = false
    ): Long = netSalePerUnit(sellPrice, itemId, taxExempt) - buyPrice

    fun breakEvenSell(buyPrice: Long, itemId: Int = -1, taxExempt: Boolean = false): Long {
        if (buyPrice <= 0L) return 0L
        if (taxExempt || itemId == BOND_ITEM_ID || itemId in BondCatalog.TAX_EXEMPT_IDS) return buyPrice
        if (buyPrice < GE_TAX_MIN_PRICE) return buyPrice
        var s = (buyPrice / (1.0 - GE_TAX_RATE)).toLong().coerceAtLeast(buyPrice)
        while (s > buyPrice && netSalePerUnit(s - 1L, itemId, false) >= buyPrice) s--
        while (netSalePerUnit(s, itemId, false) < buyPrice) s++
        return s
    }

    fun resolveBuyPrice(quote: ItemQuote?, mode: PriceMode, fallback: Long, itemId: Int = -1): Long {
        if (itemId == COINS_ITEM_ID) return 1L
        if (itemId <= 0 && itemId != -1) return fallback.coerceAtLeast(0L)
        if (quote == null) return fallback.coerceAtLeast(0L)
        val raw = when (mode) {
            PriceMode.INSTANT -> firstPositive(quote.high, quote.avg1hHigh, quote.avg24hHigh, quote.low, fallback)
            PriceMode.MID -> firstPositive(quote.mid, quote.avg1hHigh, quote.avg24hHigh, fallback)
            PriceMode.AVG_1H -> firstPositive(quote.avg1hHigh, quote.high, quote.avg1hLow, quote.avg24hHigh, fallback)
            PriceMode.OPTIMISTIC -> firstPositive(quote.low, quote.avg1hLow, quote.avg24hLow, quote.high, fallback)
        }
        return raw.coerceAtLeast(0L)
    }

    fun resolveSellPrice(quote: ItemQuote?, mode: PriceMode, fallback: Long, itemId: Int = -1): Long {
        if (itemId == COINS_ITEM_ID) return 1L
        if (itemId <= 0 && itemId != -1) return fallback.coerceAtLeast(0L)
        if (quote == null) return fallback.coerceAtLeast(0L)
        val raw = when (mode) {
            PriceMode.INSTANT -> firstPositive(quote.low, quote.avg1hLow, quote.avg24hLow, quote.high, fallback)
            PriceMode.MID -> firstPositive(quote.mid, quote.avg1hLow, quote.avg24hLow, fallback)
            PriceMode.AVG_1H -> firstPositive(quote.avg1hLow, quote.low, quote.avg1hHigh, quote.avg24hLow, fallback)
            PriceMode.OPTIMISTIC -> firstPositive(quote.high, quote.avg1hHigh, quote.avg24hHigh, quote.low, fallback)
        }
        return raw.coerceAtLeast(0L)
    }

    private fun firstPositive(vararg values: Long): Long = values.firstOrNull { it > 0L } ?: 0L

    /** Parses OSRS GP shorthand such as "11.5m", "750k", "1.2b", "10,500,000". */
    fun parseGp(raw: String): Long? {
        val cleaned = raw.trim().lowercase(Locale.US)
            .replace(",", "")
            .replace("gp", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val mult = when {
            cleaned.endsWith("b") -> 1_000_000_000.0
            cleaned.endsWith("m") -> 1_000_000.0
            cleaned.endsWith("k") -> 1_000.0
            else -> 1.0
        }
        val numPart = if (mult > 1.0) cleaned.dropLast(1) else cleaned
        val v = numPart.toDoubleOrNull() ?: return null
        if (!v.isFinite() || v < 0.0) return null
        return (v * mult).roundToLong()
    }

    fun formatGp(value: Long, showSign: Boolean = false): String {
        val sign = when {
            value < 0L -> "-"
            showSign && value > 0L -> "+"
            else -> ""
        }
        val a = abs(value)
        return when {
            a >= 1_000_000_000L -> String.format(Locale.US, "%s%.2fB", sign, a / 1_000_000_000.0)
            a >= 100_000_000L -> String.format(Locale.US, "%s%.1fM", sign, a / 1_000_000.0)
            a >= 1_000_000L -> String.format(Locale.US, "%s%.2fM", sign, a / 1_000_000.0)
            a >= 10_000L -> String.format(Locale.US, "%s%.0fk", sign, a / 1_000.0)
            a >= 1_000L -> String.format(Locale.US, "%s%.1fk", sign, a / 1_000.0)
            else -> "$sign$a"
        }
    }

    fun formatGpExact(value: Long): String = DecimalFormat("#,###").format(value)

    fun formatMinutes(minutes: Double): String {
        val m = minutes.coerceAtLeast(0.0)
        return when {
            m < 1.0 -> "${(m * 60.0).roundToLong().coerceAtLeast(15L)}s"
            m == floor(m) -> "${m.toInt()}m"
            else -> String.format(Locale.US, "%.1fm", m)
        }
    }

    fun formatCooldown(ms: Long): String {
        if (ms <= 0L) return "Ready"
        val totalSec = (ms + 999L) / 1000L
        val days = totalSec / 86_400L
        val hours = (totalSec % 86_400L) / 3_600L
        val mins = (totalSec % 3_600L) / 60L
        val secs = totalSec % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${mins}m"
            mins > 0L -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatTimerMmSs(ms: Long): String {
        val totalSec = ((ms.coerceAtLeast(0L)) + 999L) / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val wrapped = ((minuteOfDay % 1440) + 1440) % 1440
        val h = wrapped / 60
        val m = wrapped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun currentDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val c = Calendar.getInstance().apply { timeInMillis = nowMs }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun minuteOfDay(wallMs: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = wallMs }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /**
     * Checks whether a given minute-of-day falls inside quiet hours (sleep or optional work/study focus block).
     */
    fun isMinuteQuiet(minuteOfDay: Int, settings: WellnessSettings): Boolean {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        val awake = isInRange(m, settings.wakeStartMinutes, settings.wakeEndMinutes)
        if (!awake) return true
        if (settings.focusBlockEnabled && isInRange(m, settings.focusStartMinutes, settings.focusEndMinutes)) {
            return true
        }
        return false
    }

    fun isInRange(minute: Int, start: Int, end: Int): Boolean {
        val m = ((minute % 1440) + 1440) % 1440
        val s = ((start % 1440) + 1440) % 1440
        val e = ((end % 1440) + 1440) % 1440
        return if (s <= e) m in s until e else (m >= s || m < e)
    }

    /**
     * Delays a notification timestamp out of sleep or work/study focus hours so the app never
     * wakes the user up at 3 AM or interrupts real life for an OSRS farm run.
     */
    fun clampNotificationTime(targetWallMs: Long, settings: WellnessSettings): Long {
        if (!settings.quietNotifications) return targetWallMs
        var t = targetWallMs
        val cal = Calendar.getInstance()
        repeat(4) {
            cal.timeInMillis = t
            val mod = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            if (!isMinuteQuiet(mod, settings)) return t

            val awake = isInRange(mod, settings.wakeStartMinutes, settings.wakeEndMinutes)
            val nextTargetMod = if (!awake) {
                settings.wakeStartMinutes
            } else {
                settings.focusEndMinutes
            }
            val addMinutes = if (nextTargetMod > mod) {
                nextTargetMod - mod
            } else {
                (1440 - mod) + nextTargetMod
            }
            t += addMinutes.coerceAtLeast(1) * 60_000L
            // Snap cleanly to :00 seconds
            cal.timeInMillis = t
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            t = cal.timeInMillis
        }
        return t
    }
}
