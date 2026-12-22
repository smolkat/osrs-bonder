package com.smolkat.osrsbonder.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

object MarketAnalyzer {

    fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }

    /** Median Absolute Deviation (MAD) Modified Z-Score (Iglewicz-Hoaglin). */
    fun modifiedZScore(value: Double, series: List<Double>): Double {
        if (series.size < 4) return 0.0
        val med = median(series)
        val deviations = series.map { abs(it - med) }
        val mad = median(deviations)
        if (mad <= 1e-9) return 0.0
        return 0.6745 * (value - med) / mad
    }

    /** Wilder RSI-14 (returns 50.0 when insufficient history). */
    fun rsi14(values: List<Double>): Double {
        val period = 14
        if (values.size <= period) return 50.0
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val delta = values[i] - values[i - 1]
            if (delta > 0) avgGain += delta else avgLoss -= delta
        }
        avgGain /= period
        avgLoss /= period
        for (i in (period + 1) until values.size) {
            val delta = values[i] - values[i - 1]
            val gain = if (delta > 0) delta else 0.0
            val loss = if (delta < 0) -delta else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
        }
        if (avgLoss <= 1e-9) return if (avgGain <= 1e-9) 50.0 else 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    /** Ordinary least squares slope normalized as total % change across the window. */
    fun trendSlopePct(values: List<Double>): Double {
        val n = values.size
        if (n < 3) return 0.0
        val meanX = (n - 1) / 2.0
        val meanY = values.average()
        if (meanY <= 1e-9) return 0.0
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val dx = i - meanX
            num += dx * (values[i] - meanY)
            den += dx * dx
        }
        if (den <= 1e-9) return 0.0
        val slopePerStep = num / den
        return (slopePerStep * (n - 1) / meanY) * 100.0
    }

    /** Analyzes Old School Bond (13190) timing from live quote + timeseries history. */
    fun analyzeBondTiming(
        bondQuote: ItemQuote?,
        history: List<PricePoint>,
        fallbackPrice: Long = BondCatalog.DEFAULT_BOND_PRICE
    ): BondTimingAnalysis {
        val instBuy = (bondQuote?.high ?: 0L).takeIf { it > 0L } ?: fallbackPrice
        val instSell = (bondQuote?.low ?: 0L).takeIf { it > 0L } ?: (fallbackPrice - 180_000L).coerceAtLeast(1L)
        val mid = when {
            bondQuote != null && bondQuote.high > 0L && bondQuote.low > 0L -> (bondQuote.high + bondQuote.low) / 2L
            bondQuote != null && bondQuote.mid > 0L -> bondQuote.mid
            else -> fallbackPrice
        }
        val avg24 = (bondQuote?.avg24hHigh ?: 0L).let { h ->
            val l = bondQuote?.avg24hLow ?: 0L
            when {
                h > 0L && l > 0L -> (h + l) / 2L
                h > 0L -> h
                l > 0L -> l
                else -> mid
            }
        }

        val series = history.mapNotNull { it.mid?.toDouble() }.filter { it > 0.0 }
        val points = if (series.size >= 4) series else listOf(
            mid * 0.96, mid * 0.97, mid * 0.98, mid * 0.975, mid * 0.99,
            mid * 1.01, mid * 1.00, mid * 0.995, mid * 1.005, mid.toDouble()
        )

        val rangeLow = (points.minOrNull() ?: mid.toDouble()).roundToLong()
        val rangeHigh = (points.maxOrNull() ?: mid.toDouble()).roundToLong()
        val span = max(1.0, (rangeHigh - rangeLow).toDouble())
        val percentile = ((mid.toDouble() - rangeLow.toDouble()) / span * 100.0).coerceIn(0.0, 100.0)

        val med = median(points)
        val devs = points.map { abs(it - med) }
        val mad = median(devs)
        val zScore = modifiedZScore(mid.toDouble(), points)
        val rsi = rsi14(points)
        val slopePct = trendSlopePct(points.takeLast(minOf(30, points.size)))

        val anomalyIndices = HashSet<Int>()
        if (mad > 1e-9 && points.size >= 6) {
            points.forEachIndexed { idx, v ->
                val z = 0.6745 * (v - med) / mad
                if (abs(z) >= 2.8) anomalyIndices.add(idx)
            }
        }
        val isAnomaly = abs(zScore) >= 2.5

        val sorted = points.sorted()
        val fairLow = sorted[((sorted.size - 1) * 0.30).toInt()].roundToLong()
        val fairHigh = sorted[((sorted.size - 1) * 0.70).toInt()].roundToLong()

        val (verdict, advice, tone) = when {
            zScore <= -1.4 || (percentile <= 25.0 && rsi <= 42.0) -> Triple(
                "Good Buy Window",
                "Bond is below its recent median (${OsrsMath.formatGp(med.roundToLong())}). Solid time to lock in 14 days early.",
                1
            )
            zScore >= 1.8 || (percentile >= 82.0 && rsi >= 66.0) -> Triple(
                "Price Spike — Wait",
                "Bond is trading high (${percentile.toInt()}th %ile). Wait for a pullback unless membership is expiring soon.",
                -1
            )
            isAnomaly -> Triple(
                "Unusual Move",
                "Current price is far from recent median (Z=${String.format(java.util.Locale.US, "%.1f", zScore)}). Double-check GE before buying.",
                -1
            )
            else -> Triple(
                "Fair Value",
                "Trading within normal range (${OsrsMath.formatGp(fairLow)}–${OsrsMath.formatGp(fairHigh)}). Buy whenever it fits your schedule.",
                0
            )
        }

        return BondTimingAnalysis(
            instantBuy = instBuy,
            instantSell = instSell,
            midPrice = mid,
            avg24h = avg24,
            rangeLow = rangeLow,
            rangeHigh = rangeHigh,
            percentile = percentile,
            rsi14 = rsi,
            modifiedZScore = zScore,
            trendSlopePct = slopePct,
            fairLow = fairLow,
            fairHigh = fairHigh,
            isAnomaly = isAnomaly,
            verdict = verdict,
            advice = advice,
            scoreTone = tone,
            points = points,
            anomalyIndices = anomalyIndices
        )
    }

    /**
     * Evaluates low-attention GE flips using live prices, exact 2% GE tax, buy-limit cap,
     * capital budget, and spike/liquidity safety guards (adapted from GEFlipper).
     */
    fun evaluateFlipCandidates(
        candidates: List<FlipCandidateDef>,
        quotes: Map<Int, ItemQuote>,
        capitalGp: Long,
        membersOnlyAllowed: Boolean,
        priceMode: PriceMode
    ): List<FlipCandidateEval> {
        val safeCapital = capitalGp.coerceAtLeast(100_000L)
        return candidates
            .filter { membersOnlyAllowed || !it.members }
            .map { def ->
                val q = quotes[def.id]
                val buyPrice = when (priceMode) {
                    PriceMode.AVG_1H -> firstPos(q?.avg1hLow, q?.low, def.fallbackBuy)
                    PriceMode.MID -> {
                        val spreadHalf = ((q?.high ?: def.fallbackSell) - (q?.low ?: def.fallbackBuy)).coerceAtLeast(0L) / 4L
                        val m = firstPos(q?.mid, (def.fallbackBuy + def.fallbackSell) / 2L)
                        (m - spreadHalf).coerceAtLeast(1L)
                    }
                    else -> firstPos(q?.low, q?.avg1hLow, q?.avg24hLow, def.fallbackBuy)
                }
                val sellPrice = when (priceMode) {
                    PriceMode.AVG_1H -> firstPos(q?.avg1hHigh, q?.high, def.fallbackSell)
                    PriceMode.MID -> {
                        val spreadHalf = ((q?.high ?: def.fallbackSell) - (q?.low ?: def.fallbackBuy)).coerceAtLeast(0L) / 4L
                        val m = firstPos(q?.mid, (def.fallbackBuy + def.fallbackSell) / 2L)
                        (m + spreadHalf).coerceAtLeast(buyPrice)
                    }
                    else -> firstPos(q?.high, q?.avg1hHigh, q?.avg24hHigh, def.fallbackSell)
                }

                val taxExempt = def.id in BondCatalog.TAX_EXEMPT_IDS || sellPrice < OsrsMath.GE_TAX_MIN_PRICE
                val taxPerUnit = OsrsMath.geTaxPerUnit(sellPrice, def.id, taxExempt)
                val netPerUnit = (sellPrice - taxPerUnit) - buyPrice
                val maxByCap = if (buyPrice > 0L) (safeCapital / buyPrice).toInt().coerceAtLeast(0) else 0
                val suggestedQty = maxByCap.coerceAtMost(def.buyLimit)
                val profitPerLimit = netPerUnit * suggestedQty.toLong()
                val roiPct = if (buyPrice > 0L) (netPerUnit.toDouble() / buyPrice.toDouble()) * 100.0 else 0.0
                val vol24h = (q?.totalVol24h ?: 0L).takeIf { it > 0L } ?: def.fallbackVol24h

                // Safety checks inspired by GEFlipper's anti-spike / dump pressure engine
                var safety = 100
                val reasons = ArrayList<String>(4)
                val spreadPct = if (buyPrice > 0L) ((sellPrice - buyPrice).toDouble() / buyPrice.toDouble()) * 100.0 else 0.0

                if (netPerUnit <= 0L) {
                    safety -= 60
                    reasons.add("No profit after 2% tax")
                }
                if (vol24h < def.buyLimit * 2L) {
                    safety -= 30
                    reasons.add("Low 24h volume")
                } else if (vol24h >= def.buyLimit * 20L) {
                    reasons.add("High liquidity")
                }
                if (spreadPct > 12.0) {
                    safety -= 28
                    reasons.add("Wide spread (possible spike)")
                } else if (spreadPct in 1.2..6.5 && netPerUnit > 0L) {
                    reasons.add("Healthy margin")
                }
                if (taxExempt) {
                    safety = (safety + 5).coerceAtMost(100)
                    reasons.add("0% GE tax")
                }

                // Intraday spike check against 6h/24h average
                val refAvg = firstPos(q?.avg24hHigh, q?.avg6hHigh, 0L)
                if (refAvg > 0L && sellPrice > refAvg * 1.12) {
                    safety -= 25
                    reasons.add("Above 24h avg (spike risk)")
                }
                val refLow = firstPos(q?.avg24hLow, q?.avg6hLow, 0L)
                if (refLow > 0L && buyPrice < refLow * 0.88) {
                    safety -= 20
                    reasons.add("Dump pressure below 24h low")
                }

                // Sell-heavy flow check (low vol >> high vol means sellers dumping)
                if (q != null && q.vol24hHigh > 0L && q.vol24hLow > q.vol24hHigh * 2.4) {
                    safety -= 15
                    reasons.add("Heavy sell flow")
                }

                val clampedSafety = safety.coerceIn(0, 100)
                val isSafe = clampedSafety >= 65 && netPerUnit > 0L && profitPerLimit >= 5_000L
                val verdict = when {
                    netPerUnit <= 0L -> "Skip (Tax)"
                    isSafe && profitPerLimit >= 40_000L -> "Top Bond Flip"
                    isSafe -> "Safe Passive"
                    clampedSafety >= 45 -> "Caution"
                    else -> "Volatile"
                }

                FlipCandidateEval(
                    def = def,
                    buyPrice = buyPrice,
                    sellPrice = sellPrice,
                    taxPerUnit = taxPerUnit,
                    netProfitPerUnit = netPerUnit,
                    maxQtyByCapital = maxByCap,
                    suggestedQty = suggestedQty,
                    profitPerLimit = profitPerLimit,
                    roiPct = roiPct,
                    vol24h = vol24h,
                    safetyScore = clampedSafety,
                    isSafe = isSafe,
                    isTaxExempt = taxExempt,
                    verdict = verdict,
                    reasons = reasons.take(3)
                )
            }
            .sortedWith(
                compareByDescending<FlipCandidateEval> { it.isSafe }
                    .thenByDescending { if (it.profitPerLimit > 0L) it.profitPerLimit else Long.MIN_VALUE }
                    .thenByDescending { it.safetyScore }
            )
    }

    private fun firstPos(vararg values: Long?): Long =
        values.firstOrNull { it != null && it > 0L } ?: 0L
}
