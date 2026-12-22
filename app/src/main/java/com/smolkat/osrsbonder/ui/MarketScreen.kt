package com.smolkat.osrsbonder.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrsbonder.core.FlipCandidateEval
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.data.BonderController
import java.util.Locale

class MarketScreen(
    private val context: Context,
    private val controller: BonderController,
    private val onRequestGpDialog: (title: String, hint: String, initial: String, onSave: (Long) -> Unit) -> Unit,
    private val onRequestRebuild: () -> Unit
) {
    private var showOnlySafe: Boolean = true
    private val limitLabels = ArrayList<Pair<Int, TextView>>()

    fun build(p: Palette): View {
        limitLabels.clear()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(context, 14f)
            setPadding(pad, UiTheme.dp(context, 6f), pad, UiTheme.dp(context, 24f))
        }

        val bond = controller.bondAnalysis()
        val profile = controller.profile

        // 1. Live Old School Bond Timing Advisor Card
        val bCard = UiTheme.card(context, p, radiusDp = 18f, padDp = 14f)
        val bTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bLeft = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        bLeft.addView(UiTheme.label(context, "OLD SCHOOL BOND · 0% TAX", 10.5f, p.accent, bold = true))
        bLeft.addView(UiTheme.label(context, OsrsMath.formatGpExact(bond.midPrice) + " gp", 21f, p.textPrimary, bold = true, tabular = true))
        bLeft.addView(
            UiTheme.label(
                context,
                "Buy ${OsrsMath.formatGp(bond.instantBuy)} · Sell ${OsrsMath.formatGp(bond.instantSell)} · 24h ${OsrsMath.formatGp(bond.avg24h)}",
                11.5f,
                p.textMuted,
                tabular = true
            )
        )
        bTop.addView(bLeft)
        val toneFg = when {
            bond.scoreTone > 0 -> p.positive
            bond.scoreTone < 0 -> p.warning
            else -> p.info
        }
        val toneBg = when {
            bond.scoreTone > 0 -> p.positiveSoft
            bond.scoreTone < 0 -> p.warningSoft
            else -> p.infoSoft
        }
        bTop.addView(UiTheme.badge(context, bond.verdict, toneFg, toneBg, 11f))
        bCard.addView(bTop)
        bCard.addView(UiTheme.vSpace(context, 10f))

        // Custom Canvas Bond Price Chart (with fair-value band & anomaly dots)
        val chart = BondPriceChartView(context).apply {
            points = bond.points
            anomalyIndices = bond.anomalyIndices
            fairLow = bond.fairLow.toDouble()
            fairHigh = bond.fairHigh.toDouble()
            lineColor = toneFg
            bandColor = UiTheme.withAlpha(p.accent, 0x20)
            gridColor = UiTheme.withAlpha(p.textMuted, 0x44)
            anomalyColor = p.negative
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 128f))
        }
        bCard.addView(chart)
        bCard.addView(UiTheme.vSpace(context, 8f))

        val taRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        taRow.addView(metricCell("Range", "${OsrsMath.formatGp(bond.rangeLow)}–${OsrsMath.formatGp(bond.rangeHigh)}", p.textPrimary, p))
        taRow.addView(metricCell("RSI-14", String.format(Locale.US, "%.0f", bond.rsi14), if (bond.rsi14 < 38) p.positive else if (bond.rsi14 > 65) p.warning else p.textPrimary, p))
        taRow.addView(metricCell("Z-Score", String.format(Locale.US, "%.1f", bond.modifiedZScore), if (bond.isAnomaly) p.negative else p.textPrimary, p))
        taRow.addView(metricCell("Trend", String.format(Locale.US, "%+.1f%%", bond.trendSlopePct), if (bond.trendSlopePct <= 0) p.positive else p.warning, p))
        bCard.addView(taRow)
        bCard.addView(UiTheme.vSpace(context, 8f))
        bCard.addView(UiTheme.label(context, bond.advice, 12.5f, p.textSecondary))
        bCard.addView(UiTheme.vSpace(context, 8f))

        val bBtns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val canRedeem = profile.vaultGp >= bond.midPrice
        bBtns.addView(
            UiTheme.pillButton(
                context,
                if (canRedeem) "Redeem Bond (+14d)" else "Need ${OsrsMath.formatGp(bond.midPrice - profile.vaultGp)}",
                if (canRedeem) p.onAccent else p.textMuted,
                if (canRedeem) p.positive else p.surfaceAlt,
                p.ripple,
                if (canRedeem) p.positive else p.border,
                sizeSp = 12f
            ) {
                controller.redeemBondFromVault()
            }
        )
        bBtns.addView(UiTheme.hSpace(context, 8f))
        val alertTxt = if (profile.bondBuyAlertGp > 0L) "Alert: ${OsrsMath.formatGp(profile.bondBuyAlertGp)}" else "Set Alert"
        bBtns.addView(
            UiTheme.pillButton(context, alertTxt, p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                onRequestGpDialog("Target Bond Buy Price", "e.g. 9.8m (0 to clear)", if (profile.bondBuyAlertGp > 0L) OsrsMath.formatGpExact(profile.bondBuyAlertGp) else "") { gp ->
                    controller.updateProfile { it.copy(bondBuyAlertGp = gp) }
                }
            }
        )
        bCard.addView(bBtns)
        root.addView(bCard)
        root.addView(UiTheme.vSpace(context, 14f))

        // 2. Low-Attention Passive Bond Flips Header + Capital selector
        val fHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fHeader.addView(
            UiTheme.label(context, "Passive Bond Flips", 15f, p.textPrimary, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        fHeader.addView(
            UiTheme.chip(context, if (showOnlySafe) "Safe Only" else "All Items", showOnlySafe, p, sizeSp = 11.5f) {
                showOnlySafe = !showOnlySafe
                onRequestRebuild()
            }
        )
        root.addView(fHeader)
        root.addView(UiTheme.vSpace(context, 6f))

        val capRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val caps = listOf(1_000_000L to "1M", 5_000_000L to "5M", 10_000_000L to "10M", 25_000_000L to "25M")
        caps.forEachIndexed { idx, (valGp, lbl) ->
            if (idx > 0) capRow.addView(UiTheme.hSpace(context, 6f))
            capRow.addView(
                UiTheme.chip(context, lbl, profile.flipCapitalGp == valGp, p, sizeSp = 12f) {
                    controller.updateProfile { it.copy(flipCapitalGp = valGp) }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
        }
        root.addView(capRow)
        root.addView(UiTheme.vSpace(context, 10f))

        val allFlips = controller.flipOpportunities()
        val shown = if (showOnlySafe) allFlips.filter { it.isSafe } else allFlips
        if (shown.isEmpty()) {
            val empty = UiTheme.card(context, p, radiusDp = 14f, padDp = 14f)
            empty.addView(UiTheme.label(context, "No ultra-safe flips right now under current prices. Try toggling 'Safe Only' off or syncing prices.", 13f, p.textSecondary))
            root.addView(empty)
        } else {
            for (ev in shown.take(20)) {
                root.addView(flipCard(ev, p))
                root.addView(UiTheme.vSpace(context, 8f))
            }
        }

        return root
    }

    fun tickLimits() {
        val now = System.currentTimeMillis()
        val limits = controller.profile.limitResetsMs
        for ((itemId, tv) in limitLabels) {
            val rem = ((limits[itemId] ?: 0L) - now).coerceAtLeast(0L)
            tv.text = if (rem <= 0L) "Limit Ready" else "4h Limit: ${OsrsMath.formatCooldown(rem)}"
        }
    }

    private fun flipCard(ev: FlipCandidateEval, p: Palette): View {
        val card = UiTheme.card(context, p, radiusDp = 14f, padDp = 12f)
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val l = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        l.addView(UiTheme.label(context, ev.def.name, 14f, p.textPrimary, bold = true))
        l.addView(
            UiTheme.label(
                context,
                "${ev.def.category} · Safety ${ev.safetyScore}/100 · Vol ${OsrsMath.formatGp(ev.vol24h)}",
                11f,
                p.textMuted,
                tabular = true
            )
        )
        top.addView(l)
        val vFg = if (ev.isSafe) p.positive else if (ev.netProfitPerUnit > 0L) p.warning else p.negative
        val vBg = if (ev.isSafe) p.positiveSoft else if (ev.netProfitPerUnit > 0L) p.warningSoft else p.negativeSoft
        top.addView(UiTheme.badge(context, ev.verdict, vFg, vBg, 11f))
        card.addView(top)
        card.addView(UiTheme.vSpace(context, 6f))

        val mid = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        mid.addView(metricCell("Buy", OsrsMath.formatGpExact(ev.buyPrice), p.textPrimary, p))
        mid.addView(metricCell("Sell", OsrsMath.formatGpExact(ev.sellPrice), p.textPrimary, p))
        mid.addView(metricCell("Qty", "${ev.suggestedQty}", p.textSecondary, p))
        mid.addView(metricCell("Est. Profit", OsrsMath.formatGp(ev.profitPerLimit, showSign = true), if (ev.profitPerLimit >= 0L) p.positive else p.negative, p))
        card.addView(mid)

        if (ev.reasons.isNotEmpty()) {
            card.addView(UiTheme.vSpace(context, 4f))
            val roiStr = String.format(Locale.US, "ROI %.1f%% · Tax %d/ea", ev.roiPct, ev.taxPerUnit)
            card.addView(UiTheme.label(context, "$roiStr · ${ev.reasons.joinToString(" · ")}", 11f, p.textMuted, tabular = true))
        }

        val now = System.currentTimeMillis()
        val limitEnd = controller.profile.limitResetsMs[ev.def.id] ?: 0L
        val limitRem = (limitEnd - now).coerceAtLeast(0L)

        card.addView(UiTheme.vSpace(context, 8f))
        val btns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        btns.addView(
            UiTheme.pillButton(context, "Log Flip", p.onAccent, p.accent, p.ripple, sizeSp = 12f) {
                val init = if (ev.profitPerLimit > 0L) OsrsMath.formatGpExact(ev.profitPerLimit) else ""
                onRequestGpDialog("Log Flip Profit (${ev.def.name})", "e.g. 85k", init) { gp ->
                    controller.logManualProfit("Flip: ${ev.def.name}", gp, 0.5, isPassive = true)
                }
            }
        )
        btns.addView(UiTheme.hSpace(context, 8f))
        if (limitRem > 0L) {
            val tv = UiTheme.badge(context, "4h Limit: ${OsrsMath.formatCooldown(limitRem)}", p.info, p.infoSoft, 11.5f)
            limitLabels.add(ev.def.id to tv)
            btns.addView(tv)
            btns.addView(UiTheme.hSpace(context, 6f))
            btns.addView(
                UiTheme.label(context, "Clear", 11.5f, p.textMuted, bold = true).apply {
                    setOnClickListener { controller.clearFlipLimit(ev.def.id) }
                }
            )
        } else {
            btns.addView(
                UiTheme.pillButton(context, "Start 4h Limit", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                    controller.markFlipLimitHit(ev.def.id, ev.def.name)
                }
            )
        }
        card.addView(btns)
        return card
    }

    private fun metricCell(label: String, value: String, color: Int, p: Palette): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(UiTheme.label(context, label, 10.5f, p.textMuted))
            addView(UiTheme.label(context, value, 12.5f, color, bold = true, tabular = true, maxLines = 1))
        }
    }
}
