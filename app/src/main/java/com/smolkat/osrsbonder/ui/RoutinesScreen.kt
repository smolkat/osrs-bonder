package com.smolkat.osrsbonder.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.RoutineEval
import com.smolkat.osrsbonder.core.RoutineFilter
import com.smolkat.osrsbonder.core.RoutineKind
import com.smolkat.osrsbonder.data.BonderController

class RoutinesScreen(
    private val context: Context,
    private val controller: BonderController,
    private val onRequestRebuild: () -> Unit
) {
    private var activeFilter: RoutineFilter = RoutineFilter.ALL
    private var showHerbTable: Boolean = false
    private val cooldownLabels = ArrayList<Pair<String, TextView>>()

    fun build(p: Palette): View {
        cooldownLabels.clear()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(context, 14f)
            setPadding(pad, UiTheme.dp(context, 6f), pad, UiTheme.dp(context, 24f))
        }

        val now = System.currentTimeMillis()
        val all = controller.evaluatedRoutines(now)

        // Filter chip row
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        RoutineFilter.entries.forEachIndexed { idx, filter ->
            if (idx > 0) chipRow.addView(UiTheme.hSpace(context, 6f))
            chipRow.addView(
                UiTheme.chip(context, filter.label, filter == activeFilter, p) {
                    activeFilter = filter
                    onRequestRebuild()
                }
            )
        }
        chipScroll.addView(chipRow)
        root.addView(chipScroll)
        root.addView(UiTheme.vSpace(context, 12f))

        // Live Best Herb Ranking expandable card
        val herbRanks = controller.herbRankings(now)
        val bestUnlocked = herbRanks.firstOrNull { it.unlocked }
        val herbCard = UiTheme.card(context, p, radiusDp = 14f, padDp = 12f)
        val herbHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener {
                showHerbTable = !showHerbTable
                onRequestRebuild()
            }
        }
        val hLeft = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        hLeft.addView(UiTheme.label(context, "Live Herb Profit Rank (${controller.profile.herbPatches} patches)", 13.5f, p.textPrimary, bold = true))
        val subHerb = if (bestUnlocked != null) {
            "Best now: ${bestUnlocked.herbName} (${OsrsMath.formatGp(bestUnlocked.netProfitGp, showSign = true)}/run)"
        } else {
            "Train to 32 Farming to unlock Ranarr runs"
        }
        hLeft.addView(UiTheme.label(context, subHerb, 11.5f, p.positive, tabular = true))
        herbHeader.addView(hLeft)
        herbHeader.addView(UiTheme.label(context, if (showHerbTable) "Hide ▲" else "Compare ▼", 12f, p.accent, bold = true))
        herbCard.addView(herbHeader)

        if (showHerbTable) {
            herbCard.addView(UiTheme.divider(context, p, 8f))
            herbRanks.forEachIndexed { idx, entry ->
                if (idx > 0) herbCard.addView(UiTheme.vSpace(context, 5f))
                val r = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val nameColor = if (entry.unlocked) p.textPrimary else p.textMuted
                r.addView(
                    UiTheme.label(context, "${entry.herbName} (FRM ${entry.farmingReq})", 12.5f, nameColor, bold = idx == 0 && entry.unlocked).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                )
                r.addView(
                    UiTheme.label(
                        context,
                        "${OsrsMath.formatGp(entry.netProfitGp, showSign = true)} · ${OsrsMath.formatGp(entry.gpPerMin)}/m",
                        12f,
                        if (entry.netProfitGp >= 0L) p.positive else p.negative,
                        bold = true,
                        tabular = true
                    )
                )
                herbCard.addView(r)
            }
        }
        root.addView(herbCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // Filtered Routine list
        val filtered = all.filter { ev ->
            when (activeFilter) {
                RoutineFilter.ALL -> true
                RoutineFilter.READY -> ev.unlocked && ev.isReady
                RoutineFilter.DAILY -> ev.def.kind == RoutineKind.DAILY || ev.def.kind == RoutineKind.MULTI_DAY
                RoutineFilter.HOURLY -> ev.def.kind == RoutineKind.HOURLY
                RoutineFilter.F2P -> !ev.def.membersOnly
                RoutineFilter.LOCKED -> !ev.unlocked
            }
        }

        if (filtered.isEmpty()) {
            val empty = UiTheme.card(context, p, radiusDp = 14f, padDp = 16f)
            empty.addView(UiTheme.label(context, "No routines match this filter right now.", 13f, p.textSecondary))
            root.addView(empty)
        } else {
            for (ev in filtered) {
                root.addView(routineCard(ev, p))
                root.addView(UiTheme.vSpace(context, 10f))
            }
        }

        // Closest unlocks to boost bond efficiency
        val hints = controller.closestUnlocks(now)
        if (hints.isNotEmpty()) {
            root.addView(UiTheme.vSpace(context, 6f))
            root.addView(UiTheme.label(context, "Closest Bond Upgrades", 14.5f, p.textPrimary, bold = true))
            root.addView(UiTheme.vSpace(context, 6f))
            val uCard = UiTheme.card(context, p, radiusDp = 14f, padDp = 12f)
            hints.forEachIndexed { idx, h ->
                if (idx > 0) uCard.addView(UiTheme.divider(context, p, 6f))
                val r = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val l = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                l.addView(UiTheme.label(context, h.routineTitle, 13f, p.textPrimary, bold = true))
                l.addView(UiTheme.label(context, "+${h.levelsNeeded} ${h.skill.displayName} (lvl ${h.targetLevel})", 11.5f, p.warning))
                r.addView(l)
                r.addView(UiTheme.badge(context, "${OsrsMath.formatGp(h.estimatedGpPerRun)}/run", p.info, p.infoSoft))
                uCard.addView(r)
            }
            root.addView(uCard)
        }

        return root
    }

    fun tickCooldowns() {
        val now = System.currentTimeMillis()
        val cdMap = controller.profile.routineCooldownEndsMs
        for ((id, tv) in cooldownLabels) {
            val rem = ((cdMap[id] ?: 0L) - now).coerceAtLeast(0L)
            tv.text = if (rem <= 0L) "Ready" else "Ready in ${OsrsMath.formatCooldown(rem)}"
        }
    }

    private fun routineCard(ev: RoutineEval, p: Palette): View {
        val card = UiTheme.card(context, p, radiusDp = 15f, padDp = 13f)
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, ev.def.title, 14.5f, p.textPrimary, bold = true))
        val meta = buildString {
            append(ev.def.kind.label)
            append(" · ~")
            append(OsrsMath.formatMinutes(ev.def.activeMinutes))
            if (ev.def.cooldownHours > 0.0) {
                append(" · every ")
                append(if (ev.def.cooldownHours >= 24.0) "${(ev.def.cooldownHours / 24.0).toInt()}d" else "${ev.def.cooldownHours}h")
            }
            if (ev.variantLabel.isNotEmpty()) {
                append(" · ")
                append(ev.variantLabel)
            }
        }
        titleCol.addView(UiTheme.label(context, meta, 11.5f, p.textMuted, tabular = true))
        top.addView(titleCol)

        val isFav = ev.def.id in controller.profile.favoriteRoutineIds
        val favColor = if (isFav) p.warning else p.textMuted
        top.addView(
            UiTheme.label(context, if (isFav) "★" else "☆", 18f, favColor).apply {
                setPadding(UiTheme.dp(context, 6f), UiTheme.dp(context, 2f), UiTheme.dp(context, 2f), UiTheme.dp(context, 2f))
                setOnClickListener { controller.toggleFavoriteRoutine(ev.def.id) }
            }
        )
        card.addView(top)
        card.addView(UiTheme.vSpace(context, 8f))

        // Metrics pills row
        val pills = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val profitColor = if (ev.netProfitGp >= 0L) p.positive else p.negative
        val profitSoft = if (ev.netProfitGp >= 0L) p.positiveSoft else p.negativeSoft
        pills.addView(UiTheme.badge(context, OsrsMath.formatGp(ev.netProfitGp, showSign = true), profitColor, profitSoft))
        pills.addView(UiTheme.hSpace(context, 6f))
        pills.addView(UiTheme.badge(context, "${OsrsMath.formatGp(ev.gpPerActiveMin)}/min", p.accent, p.accentSoft))
        pills.addView(UiTheme.hSpace(context, 6f))
        if (!ev.unlocked) {
            pills.addView(UiTheme.badge(context, ev.missingReqs, p.warning, p.warningSoft))
        } else if (!ev.isReady) {
            val cdView = UiTheme.badge(context, "Ready in ${OsrsMath.formatCooldown(ev.cooldownRemainingMs)}", p.info, p.infoSoft)
            cooldownLabels.add(ev.def.id to cdView)
            pills.addView(cdView)
        } else {
            pills.addView(UiTheme.badge(context, "Ready", p.positive, p.positiveSoft))
        }
        card.addView(pills)

        card.addView(UiTheme.vSpace(context, 6f))
        card.addView(UiTheme.label(context, "Tax: -${OsrsMath.formatGp(ev.geTaxGp)} · In: ${OsrsMath.formatGp(ev.inputCostGp)} · Out: ${OsrsMath.formatGp(ev.grossOutGp)}", 11f, p.textMuted, tabular = true))
        if (ev.def.tip.isNotEmpty()) {
            card.addView(UiTheme.vSpace(context, 3f))
            card.addView(UiTheme.label(context, ev.def.tip, 12f, p.textSecondary))
        }

        card.addView(UiTheme.vSpace(context, 8f))
        val btns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        if (ev.unlocked) {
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
            if (!ev.isReady) {
                btns.addView(UiTheme.hSpace(context, 8f))
                btns.addView(
                    UiTheme.pillButton(context, "Reset", p.textMuted, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                        controller.clearCooldown(ev.def.id)
                    }
                )
            }
        }
        card.addView(btns)
        return card
    }
}
