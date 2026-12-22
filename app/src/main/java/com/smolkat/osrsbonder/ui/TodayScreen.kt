package com.smolkat.osrsbonder.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrsbonder.core.BondCatalog
import com.smolkat.osrsbonder.core.MembershipMode
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.RoutineEval
import com.smolkat.osrsbonder.data.BonderController
import java.util.Locale

class TodayScreen(
    private val context: Context,
    private val controller: BonderController,
    private val onRequestGpDialog: (title: String, hint: String, initial: String, onSave: (Long) -> Unit) -> Unit,
    private val onEditRate: (RoutineEval) -> Unit,
    private val onSwitchTab: (Int) -> Unit
) {
    private var timerTextView: TextView? = null
    private var timerBarView: BudgetBarView? = null

    fun build(p: Palette): View {
        timerTextView = null
        timerBarView = null

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(context, 14f)
            setPadding(pad, UiTheme.dp(context, 6f), pad, UiTheme.dp(context, 24f))
        }

        val now = System.currentTimeMillis()
        val profile = controller.profile
        val bond = controller.bondAnalysis()
        val plan = controller.dailyPlan(now)
        val stats = controller.dailyStats
        val session = controller.activeSession

        // 1. Hero Bond Runway Card
        val heroCard = UiTheme.card(context, p, radiusDp = 18f, padDp = 16f)
        val heroRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pct = if (plan.bondPrice > 0L) (profile.vaultGp.toFloat() / plan.bondPrice.toFloat()).coerceIn(0f, 1f) else 0f
        val ring = BondRingView(context).apply {
            progress = pct
            trackColor = p.surfaceAlt
            ringColor = if (pct >= 1f) p.positive else p.accent
            textColor = p.textPrimary
            subTextColor = p.textMuted
            centerText = "${(pct * 100f).toInt()}%"
            subText = if (pct >= 1f) "ready!" else "of bond"
            layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 92f), UiTheme.dp(context, 92f))
        }
        heroRow.addView(ring)
        heroRow.addView(UiTheme.hSpace(context, 14f))

        val heroInfo = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val modeLabel = if (profile.membershipMode == MembershipMode.F2P_LAUNCH) "FIRST BOND LAUNCH" else "BOND RUNWAY"
        heroInfo.addView(UiTheme.label(context, modeLabel, 11f, p.accent, bold = true))
        heroInfo.addView(
            UiTheme.label(
                context,
                "${OsrsMath.formatGp(profile.vaultGp)} / ${OsrsMath.formatGp(plan.bondPrice)}",
                20f,
                p.textPrimary,
                bold = true,
                tabular = true
            )
        )
        val runwayStr = String.format(Locale.US, "%.1f days covered", plan.runwayDays)
        val subLine = if (profile.membershipMode == MembershipMode.P2P_SUSTAIN) {
            "$runwayStr · ${profile.membershipDaysLeft}d left"
        } else {
            val need = (plan.bondPrice - profile.vaultGp).coerceAtLeast(0L)
            if (need == 0L) "Ready to redeem your first bond!" else "${OsrsMath.formatGp(need)} to first bond"
        }
        heroInfo.addView(UiTheme.label(context, subLine, 12.5f, p.textSecondary, tabular = true))
        heroInfo.addView(UiTheme.vSpace(context, 8f))

        val actionRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        if (profile.vaultGp >= plan.bondPrice) {
            actionRow.addView(
                UiTheme.pillButton(context, "Redeem Bond", p.onAccent, p.positive, p.ripple, sizeSp = 12f) {
                    controller.redeemBondFromVault()
                }
            )
        } else {
            actionRow.addView(
                UiTheme.pillButton(context, "+ Log GP", p.onAccent, p.accent, p.ripple, sizeSp = 12f) {
                    onRequestGpDialog("Log Earned GP", "e.g. 250k or 1.2m", "") { gp ->
                        controller.logManualProfit("Manual GP Log", gp, 0.0, isPassive = true)
                    }
                }
            )
        }
        actionRow.addView(UiTheme.hSpace(context, 8f))
        actionRow.addView(
            UiTheme.pillButton(context, "Set Vault", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                onRequestGpDialog("Bond Vault GP", "e.g. 4.5m", OsrsMath.formatGpExact(profile.vaultGp)) { gp ->
                    controller.updateProfile { it.copy(vaultGp = gp) }
                }
            }
        )
        heroInfo.addView(actionRow)
        heroRow.addView(heroInfo)
        heroCard.addView(heroRow)

        heroCard.addView(UiTheme.divider(context, p, 10f))
        val metricsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        metricsRow.addView(miniStat("Live Bond", OsrsMath.formatGp(bond.midPrice), p.textPrimary, p))
        metricsRow.addView(miniStat("Adj. Daily", OsrsMath.formatGp(plan.adjustedDailyTargetGp), p.accent, p))
        metricsRow.addView(
            miniStat(
                "Timing",
                if (bond.scoreTone > 0) "Buy" else if (bond.scoreTone < 0) "High" else "Fair",
                if (bond.scoreTone > 0) p.positive else if (bond.scoreTone < 0) p.warning else p.info,
                p
            )
        )
        heroCard.addView(metricsRow)
        root.addView(heroCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // 2. Active Run Timer Banner (if running)
        if (session != null) {
            val sCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f, fill = p.accentSoft)
            val sTop = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val sTitleCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            sTitleCol.addView(UiTheme.label(context, "ACTIVE SESSION", 10.5f, p.accent, bold = true))
            sTitleCol.addView(UiTheme.label(context, "${session.title} (~${OsrsMath.formatGp(session.estimatedGp)})", 15f, p.textPrimary, bold = true))
            sTop.addView(sTitleCol)
            val tView = UiTheme.label(
                context,
                OsrsMath.formatTimerMmSs(session.remainingMs(now)),
                22f,
                p.accent,
                bold = true,
                tabular = true
            )
            timerTextView = tView
            sTop.addView(tView)
            sCard.addView(sTop)
            sCard.addView(UiTheme.vSpace(context, 8f))
            val bView = BudgetBarView(context).apply {
                primaryRatio = session.progress(now)
                primaryColor = p.accent
                trackColor = p.surfaceAlt
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f))
            }
            timerBarView = bView
            sCard.addView(bView)
            if (profile.wellness.eyeBreakTips) {
                sCard.addView(UiTheme.vSpace(context, 6f))
                val tip = BondCatalog.WELLNESS_TIPS[(stats.breaksTaken + session.title.length) % BondCatalog.WELLNESS_TIPS.size]
                sCard.addView(UiTheme.label(context, tip, 12f, p.textSecondary))
            }
            sCard.addView(UiTheme.vSpace(context, 10f))
            val sBtns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            sBtns.addView(
                UiTheme.pillButton(context, "Complete + Log", p.onAccent, p.positive, p.ripple, sizeSp = 12.5f) {
                    controller.completeActiveSession()
                }
            )
            sBtns.addView(UiTheme.hSpace(context, 8f))
            sBtns.addView(
                UiTheme.pillButton(context, "Cancel", p.textSecondary, p.surface, p.ripple, p.border, sizeSp = 12.5f) {
                    controller.cancelActiveSession()
                }
            )
            sCard.addView(sBtns)
            root.addView(sCard)
            root.addView(UiTheme.vSpace(context, 12f))
        }

        // 3. Healthy Daily Status & Budget Card
        val statusBg = if (plan.isTargetMet) p.positiveSoft else if (plan.isTimeCapReached) p.warningSoft else p.surface
        val statusAccent = if (plan.isTargetMet) p.positive else if (plan.isTimeCapReached) p.warning else p.accent
        val statusCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f, fill = statusBg)
        val badgeTxt = when {
            plan.isTargetMet -> "BALANCED DAY COMPLETE"
            plan.isTimeCapReached -> "HEALTHY CAP HIT"
            else -> "TODAY'S PLAN · ${plan.activeDaysPerBond} ACTIVE DAYS/BOND"
        }
        statusCard.addView(UiTheme.label(context, badgeTxt, 10.5f, statusAccent, bold = true))
        statusCard.addView(UiTheme.vSpace(context, 2f))
        statusCard.addView(UiTheme.label(context, plan.headline, 18f, p.textPrimary, bold = true, tabular = true))
        statusCard.addView(UiTheme.vSpace(context, 4f))
        statusCard.addView(UiTheme.label(context, plan.guidance, 12.5f, p.textSecondary))
        statusCard.addView(UiTheme.vSpace(context, 10f))

        // Daily GP progress bar (active + passive)
        val gpTotalTarget = plan.adjustedDailyTargetGp.coerceAtLeast(1L).toFloat()
        val activeRatio = (plan.loggedTodayGp.toFloat() / gpTotalTarget).coerceIn(0f, 1f)
        val passiveRatio = (plan.passiveContributionGp.toFloat() / gpTotalTarget).coerceIn(0f, 1f)
        statusCard.addView(
            rowLabel(
                "Bond Share Today",
                "${OsrsMath.formatGp(plan.loggedTodayGp + plan.passiveContributionGp)} / ${OsrsMath.formatGp(plan.adjustedDailyTargetGp)}",
                p
            )
        )
        statusCard.addView(UiTheme.vSpace(context, 4f))
        statusCard.addView(
            BudgetBarView(context).apply {
                primaryRatio = activeRatio
                secondaryRatio = passiveRatio
                primaryColor = p.positive
                secondaryColor = p.info
                trackColor = UiTheme.withAlpha(p.border, 0x80)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f))
            }
        )
        statusCard.addView(UiTheme.vSpace(context, 8f))

        // Play time cap bar
        val capRatio = (plan.loggedTodayMinutes / plan.dailyCapMinutes.toDouble()).toFloat().coerceIn(0f, 1f)
        statusCard.addView(
            rowLabel(
                "Active Play Cap",
                "${OsrsMath.formatMinutes(plan.loggedTodayMinutes)} / ${plan.dailyCapMinutes}m",
                p
            )
        )
        statusCard.addView(UiTheme.vSpace(context, 4f))
        statusCard.addView(
            BudgetBarView(context).apply {
                primaryRatio = capRatio
                primaryColor = if (capRatio >= 1f) p.warning else p.accent
                trackColor = UiTheme.withAlpha(p.border, 0x80)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f))
            }
        )
        root.addView(statusCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // 4. Minimal Recommended Runs for Today
        val planHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        planHeader.addView(
            UiTheme.label(context, "Shortest Path Today", 15f, p.textPrimary, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        planHeader.addView(
            UiTheme.label(context, "All Routines ›", 12.5f, p.accent, bold = true).apply {
                setOnClickListener { onSwitchTab(1) }
            }
        )
        root.addView(planHeader)
        root.addView(UiTheme.vSpace(context, 8f))

        if (plan.suggestedRuns.isEmpty()) {
            val emptyCard = UiTheme.card(context, p, radiusDp = 14f, padDp = 14f)
            val msg = when {
                plan.isTargetMet -> "Nothing left to do today! Rest up, enjoy real life, and let your crops/birdhouses grow."
                plan.isTimeCapReached -> "Healthy daily time cap reached. Close OSRS and pick up tomorrow."
                else -> "Your unlocked routines are on cooldown. Check back during your next break — or explore passive flips in Market!"
            }
            emptyCard.addView(UiTheme.label(context, msg, 13f, p.textSecondary))
            root.addView(emptyCard)
        } else {
            for (ev in plan.suggestedRuns) {
                root.addView(quickPlanCard(ev, p))
                root.addView(UiTheme.vSpace(context, 8f))
            }
        }

        // 5. Gentle Wellness Strip
        root.addView(UiTheme.vSpace(context, 6f))
        val wCard = UiTheme.card(context, p, radiusDp = 14f, padDp = 14f)
        val wTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wInfo = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val quietNow = OsrsMath.isMinuteQuiet(OsrsMath.minuteOfDay(now), profile.wellness)
        wInfo.addView(
            UiTheme.label(
                context,
                "Balanced Streak: ${profile.balancedStreakDays}d · Breaks: ${stats.breaksTaken}",
                13f,
                p.textPrimary,
                bold = true,
                tabular = true
            )
        )
        wInfo.addView(
            UiTheme.label(
                context,
                if (quietNow) "Quiet hours active — reminders paused" else "Reminders allowed (${OsrsMath.formatMinuteOfDay(profile.wellness.wakeStartMinutes)}–${OsrsMath.formatMinuteOfDay(profile.wellness.wakeEndMinutes)})",
                11.5f,
                p.textMuted
            )
        )
        wTop.addView(wInfo)
        wTop.addView(
            UiTheme.pillButton(context, "+ Break", p.positive, p.positiveSoft, p.ripple, sizeSp = 12f) {
                controller.logBreakTaken()
            }
        )
        wCard.addView(wTop)
        root.addView(wCard)

        // 6. Recent Ledger
        val recent = controller.ledger.take(5)
        if (recent.isNotEmpty()) {
            root.addView(UiTheme.vSpace(context, 14f))
            root.addView(UiTheme.label(context, "Recent Activity", 14.5f, p.textPrimary, bold = true))
            root.addView(UiTheme.vSpace(context, 6f))
            val lCard = UiTheme.card(context, p, radiusDp = 14f, padDp = 12f)
            recent.forEachIndexed { idx, entry ->
                if (idx > 0) lCard.addView(UiTheme.divider(context, p, 6f))
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val left = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                left.addView(UiTheme.label(context, entry.label, 13f, p.textPrimary, bold = true))
                val meta = if (entry.isPassive) "Passive / Market" else "${OsrsMath.formatMinutes(entry.minutes)} active"
                left.addView(UiTheme.label(context, meta, 11f, p.textMuted))
                row.addView(left)
                row.addView(
                    UiTheme.label(
                        context,
                        OsrsMath.formatGp(entry.gp, showSign = true),
                        13.5f,
                        if (entry.gp >= 0L) p.positive else p.negative,
                        bold = true,
                        tabular = true
                    )
                )
                lCard.addView(row)
            }
            root.addView(lCard)
        }

        return root
    }

    fun tickSessionUi() {
        val s = controller.activeSession ?: return
        val now = System.currentTimeMillis()
        timerTextView?.text = OsrsMath.formatTimerMmSs(s.remainingMs(now))
        timerBarView?.primaryRatio = s.progress(now)
    }

    private fun quickPlanCard(ev: RoutineEval, p: Palette): View {
        val card = UiTheme.card(context, p, radiusDp = 14f, padDp = 12f)
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val info = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(UiTheme.label(context, ev.def.title, 14f, p.textPrimary, bold = true))
        info.addView(
            UiTheme.label(
                context,
                "~${OsrsMath.formatMinutes(ev.effectiveActiveMinutes)} · ${OsrsMath.formatGp(ev.gpPerActiveMin)}/m${if (ev.hasCustomRate) " · ${String.format(Locale.US, "%.2f×", ev.rateMultiplier)}" else if (ev.variantLabel.isNotEmpty()) " · ${ev.variantLabel}" else ""}",
                11.5f,
                p.textMuted,
                tabular = true
            )
        )
        top.addView(info)
        top.addView(
            UiTheme.badge(
                context,
                OsrsMath.formatGp(ev.netProfitGp, showSign = true),
                p.positive,
                p.positiveSoft,
                12f
            )
        )
        card.addView(top)
        card.addView(UiTheme.vSpace(context, 8f))
        val btns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(
            UiTheme.pillButton(context, "Start Timer", p.onAccent, p.accent, p.ripple, sizeSp = 12f) {
                controller.startRoutineTimer(ev)
            }
        )
        btns.addView(UiTheme.hSpace(context, 8f))
        btns.addView(
            UiTheme.pillButton(context, "Log Done", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                controller.logRoutineNow(ev)
            }
        )
        btns.addView(UiTheme.hSpace(context, 8f))
        btns.addView(
            UiTheme.pillButton(
                context,
                if (ev.hasCustomRate) "Rate *" else "Rate",
                if (ev.hasCustomRate) p.accent else p.textSecondary,
                if (ev.hasCustomRate) p.accentSoft else p.surfaceAlt,
                p.ripple,
                if (ev.hasCustomRate) p.accent else p.border,
                sizeSp = 12f
            ) {
                onEditRate(ev)
            }
        )
        card.addView(btns)
        return card
    }

    private fun miniStat(label: String, value: String, color: Int, p: Palette): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(UiTheme.label(context, label, 11f, p.textMuted))
            addView(UiTheme.label(context, value, 14.5f, color, bold = true, tabular = true))
        }
    }

    private fun rowLabel(left: String, right: String, p: Palette): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                UiTheme.label(context, left, 11.5f, p.textSecondary, bold = true).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(UiTheme.label(context, right, 11.5f, p.textPrimary, bold = true, tabular = true))
        }
    }
}
