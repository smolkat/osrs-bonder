package com.smolkat.osrsbonder.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrsbonder.core.EffortLevel
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.PriceMode
import com.smolkat.osrsbonder.core.RoutineEval
import com.smolkat.osrsbonder.core.RoutineFilter
import com.smolkat.osrsbonder.core.RoutineKind
import com.smolkat.osrsbonder.data.BonderController
import java.util.Locale

class RoutinesScreen(
    private val context: Context,
    private val controller: BonderController,
    private val onEditRate: (RoutineEval) -> Unit,
    private val onRequestRebuild: () -> Unit
) {
    private var activeFilter: RoutineFilter = RoutineFilter.ALL
    private var effortFilter: EffortLevel? = null
    private var searchQuery: String = ""
    private var showHerbTable: Boolean = false
    private var visibleLimit: Int = 35
    private val cooldownLabels = ArrayList<Pair<String, TextView>>()
    private var listContainer: LinearLayout? = null
    private var countLabel: TextView? = null
    private var cachedAll: List<RoutineEval> = emptyList()
    private var currentPalette: Palette? = null

    fun build(p: Palette): View {
        cooldownLabels.clear()
        currentPalette = p
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(context, 14f)
            setPadding(pad, UiTheme.dp(context, 6f), pad, UiTheme.dp(context, 24f))
        }

        val now = System.currentTimeMillis()
        cachedAll = controller.evaluatedRoutines(now)

        // Search box (filters all recurring + 508 Wiki money makers instantly)
        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val searchInput = EditText(context).apply {
            setText(searchQuery)
            setSelection(text.length)
            hint = "Search Blast Furnace, Vorkath, herb..."
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            textSize = 13.5f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = UiTheme.roundedBg(
                p.surface,
                UiTheme.dp(context, 12f).toFloat(),
                p.border,
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
            setPadding(UiTheme.dp(context, 12f), UiTheme.dp(context, 9f), UiTheme.dp(context, 12f), UiTheme.dp(context, 9f))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val next = s?.toString() ?: ""
                    if (next != searchQuery) {
                        searchQuery = next
                        visibleLimit = 35
                        renderListOnly()
                    }
                }
            })
        }
        searchRow.addView(searchInput)
        if (searchQuery.isNotEmpty()) {
            searchRow.addView(UiTheme.hSpace(context, 6f))
            searchRow.addView(
                UiTheme.pillButton(context, "Clear", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                    searchQuery = ""
                    visibleLimit = 35
                    onRequestRebuild()
                }
            )
        }
        root.addView(searchRow)
        root.addView(UiTheme.vSpace(context, 8f))

        // Filter chip row
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        RoutineFilter.entries.forEachIndexed { idx, filter ->
            if (idx > 0) chipRow.addView(UiTheme.hSpace(context, 6f))
            chipRow.addView(
                UiTheme.chip(context, filter.label, filter == activeFilter, p, sizeSp = 11.5f) {
                    activeFilter = filter
                    visibleLimit = 35
                    onRequestRebuild()
                }
            )
        }
        chipScroll.addView(chipRow)
        root.addView(chipScroll)
        root.addView(UiTheme.vSpace(context, 6f))

        // Effort filter row
        val effRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        effRow.addView(
            UiTheme.chip(context, "Any Effort", effortFilter == null, p, sizeSp = 11f) {
                effortFilter = null
                visibleLimit = 35
                onRequestRebuild()
            }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        )
        EffortLevel.entries.forEach { ef ->
            effRow.addView(UiTheme.hSpace(context, 5f))
            effRow.addView(
                UiTheme.chip(context, ef.shortLabel, effortFilter == ef, p, sizeSp = 11f) {
                    effortFilter = if (effortFilter == ef) null else ef
                    visibleLimit = 35
                    onRequestRebuild()
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        root.addView(effRow)
        root.addView(UiTheme.vSpace(context, 6f))

        // Quick GE Price Mode switcher (Inst / Mid / 1h / Opt) to inspect spread sensitivity
        val pmRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pmRow.addView(UiTheme.label(context, "Prices:", 11f, p.textMuted, bold = true))
        PriceMode.entries.forEach { pm ->
            pmRow.addView(UiTheme.hSpace(context, 5f))
            pmRow.addView(
                UiTheme.chip(context, pm.shortLabel, controller.profile.priceMode == pm, p, sizeSp = 11f) {
                    controller.updateProfile { it.copy(priceMode = pm) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        root.addView(pmRow)
        root.addView(UiTheme.vSpace(context, 10f))

        // Live Best Herb Ranking expandable card (only when not searching)
        if (searchQuery.isBlank() && activeFilter in listOf(RoutineFilter.ALL, RoutineFilter.READY, RoutineFilter.RECURRING)) {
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
                    val multTag = if (kotlin.math.abs(entry.rateMultiplier - 1.0) > 0.005) {
                        String.format(Locale.US, " [%.2f×]", entry.rateMultiplier)
                    } else ""
                    r.addView(
                        UiTheme.label(context, "${entry.herbName} (FRM ${entry.farmingReq})$multTag", 12.5f, nameColor, bold = idx == 0 && entry.unlocked).apply {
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
            root.addView(UiTheme.vSpace(context, 10f))
        }

        val cLbl = UiTheme.label(context, "", 11.5f, p.textMuted, tabular = true)
        countLabel = cLbl
        root.addView(cLbl)
        root.addView(UiTheme.vSpace(context, 6f))

        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listContainer = container
        root.addView(container)
        renderListOnly()

        // Closest unlocks to boost bond efficiency
        val hints = controller.closestUnlocks(now)
        if (hints.isNotEmpty() && searchQuery.isBlank()) {
            root.addView(UiTheme.vSpace(context, 8f))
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

    private fun renderListOnly() {
        val p = currentPalette ?: return
        val container = listContainer ?: return
        container.removeAllViews()
        cooldownLabels.clear()

        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = cachedAll.filter { ev ->
            val matchesFilter = when (activeFilter) {
                RoutineFilter.ALL -> true
                RoutineFilter.READY -> ev.unlocked && ev.isReady
                RoutineFilter.RECURRING -> ev.def.kind in listOf(RoutineKind.HOURLY, RoutineKind.DAILY, RoutineKind.MULTI_DAY)
                RoutineFilter.HOURLY -> ev.def.kind == RoutineKind.HOURLY_MMG || ev.def.kind == RoutineKind.F2P_SESSION
                RoutineFilter.BLAST_FURNACE -> ev.def.title.contains("blast furnace", ignoreCase = true)
                RoutineFilter.F2P -> !ev.def.membersOnly
                RoutineFilter.CUSTOM -> ev.hasCustomRate
                RoutineFilter.FAVORITES -> ev.def.id in controller.profile.favoriteRoutineIds
                RoutineFilter.LOCKED -> !ev.unlocked
            }
            val matchesEffort = effortFilter == null || ev.def.effort == effortFilter
            val matchesSearch = q.isEmpty() ||
                ev.def.title.lowercase(Locale.US).contains(q) ||
                ev.def.category.lowercase(Locale.US).contains(q) ||
                ev.def.outputs.any { it.name.lowercase(Locale.US).contains(q) }
            matchesFilter && matchesEffort && matchesSearch
        }

        val total = filtered.size
        val shown = filtered.take(visibleLimit)
        countLabel?.text = if (total == 0) {
            "0 methods found"
        } else if (total > shown.size) {
            "Showing ${shown.size} of $total methods (recurring + ${controller.hourlyMethods.size} Wiki money makers)"
        } else {
            "$total method${if (total == 1) "" else "s"}"
        }

        if (shown.isEmpty()) {
            val empty = UiTheme.card(context, p, radiusDp = 14f, padDp = 16f)
            empty.addView(UiTheme.label(context, "No methods match your filter or search right now.", 13f, p.textSecondary))
            container.addView(empty)
            return
        }

        for (ev in shown) {
            container.addView(routineCard(ev, p))
            container.addView(UiTheme.vSpace(context, 9f))
        }

        if (total > shown.size) {
            container.addView(
                UiTheme.pillButton(
                    context,
                    "Load More (${total - shown.size} remaining)",
                    p.textPrimary,
                    p.surfaceAlt,
                    p.ripple,
                    p.border,
                    sizeSp = 12.5f
                ) {
                    visibleLimit += 40
                    renderListOnly()
                }
            )
            container.addView(UiTheme.vSpace(context, 8f))
        }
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
        titleCol.addView(UiTheme.label(context, ev.def.title, 14f, p.textPrimary, bold = true))
        val meta = buildString {
            append(ev.def.kind.label)
            append(" · ~")
            append(OsrsMath.formatMinutes(ev.effectiveActiveMinutes))
            if (ev.def.cooldownHours > 0.0) {
                append(" · every ")
                append(if (ev.def.cooldownHours >= 24.0) "${(ev.def.cooldownHours / 24.0).toInt()}d" else "${ev.def.cooldownHours}h")
            }
            if (ev.variantLabel.isNotEmpty()) {
                append(" · ")
                append(ev.variantLabel)
            }
            if (ev.def.risky) append(" · Risky")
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
        card.addView(UiTheme.vSpace(context, 7f))

        // Metrics pills row
        val pills = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val profitColor = if (ev.netProfitGp >= 0L) p.positive else p.negative
        val profitSoft = if (ev.netProfitGp >= 0L) p.positiveSoft else p.negativeSoft
        pills.addView(UiTheme.badge(context, OsrsMath.formatGp(ev.netProfitGp, showSign = true), profitColor, profitSoft))
        pills.addView(UiTheme.hSpace(context, 5f))
        pills.addView(UiTheme.badge(context, "${OsrsMath.formatGp(ev.gpPerActiveMin)}/m", p.accent, p.accentSoft))
        pills.addView(UiTheme.hSpace(context, 5f))
        if (ev.def.kind == RoutineKind.HOURLY_MMG || ev.def.kind == RoutineKind.F2P_SESSION) {
            pills.addView(UiTheme.badge(context, "${OsrsMath.formatGp(ev.gpPerHour)}/hr", p.info, p.infoSoft))
            pills.addView(UiTheme.hSpace(context, 5f))
        }
        val effFg = when (ev.def.effort) {
            EffortLevel.LOW -> p.positive
            EffortLevel.HIGH -> p.negative
            else -> p.warning
        }
        val effBg = when (ev.def.effort) {
            EffortLevel.LOW -> p.positiveSoft
            EffortLevel.HIGH -> p.negativeSoft
            else -> p.warningSoft
        }
        pills.addView(UiTheme.badge(context, ev.def.effort.shortLabel, effFg, effBg))
        card.addView(pills)

        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(context, 5f), 0, 0)
        }
        if (!ev.unlocked) {
            statusRow.addView(UiTheme.badge(context, ev.missingReqs, p.warning, p.warningSoft))
            statusRow.addView(UiTheme.hSpace(context, 6f))
        } else if (!ev.isReady) {
            val cdView = UiTheme.badge(context, "Ready in ${OsrsMath.formatCooldown(ev.cooldownRemainingMs)}", p.info, p.infoSoft)
            cooldownLabels.add(ev.def.id to cdView)
            statusRow.addView(cdView)
            statusRow.addView(UiTheme.hSpace(context, 6f))
        }
        if (ev.usesWikiFallback) {
            statusRow.addView(UiTheme.badge(context, "Wiki Est.", p.info, p.infoSoft))
            statusRow.addView(UiTheme.hSpace(context, 6f))
        }
        if (ev.hasCustomRate) {
            val multTxt = String.format(Locale.US, "Custom %.2f× · %s", ev.rateMultiplier, OsrsMath.formatMinutes(ev.effectiveActiveMinutes))
            statusRow.addView(UiTheme.badge(context, multTxt, p.accent, p.accentSoft))
        } else if (ev.def.baseRate > 1.0 && ev.def.rateUnit.isNotEmpty()) {
            val baseStr = String.format(Locale.US, "Wiki %.0f %s", ev.def.baseRate, ev.def.rateUnit)
            statusRow.addView(UiTheme.label(context, baseStr, 11f, p.textMuted, tabular = true))
        }
        if (statusRow.childCount > 0) card.addView(statusRow)

        card.addView(UiTheme.vSpace(context, 5f))
        val breakdownLine = if (ev.usesWikiFallback) {
            "No structured GE flows · Wiki baseline scaled by your rate & duration"
        } else {
            "Tax: -${OsrsMath.formatGp(ev.geTaxGp)} · In: ${OsrsMath.formatGp(ev.inputCostGp)} · Out: ${OsrsMath.formatGp(ev.grossOutGp)}"
        }
        card.addView(
            UiTheme.label(
                context,
                breakdownLine,
                11f,
                p.textMuted,
                tabular = true
            )
        )
        if (ev.def.tip.isNotEmpty()) {
            card.addView(UiTheme.vSpace(context, 3f))
            card.addView(UiTheme.label(context, ev.def.tip, 11.5f, p.textSecondary))
        }

        card.addView(UiTheme.vSpace(context, 8f))
        val btns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        if (ev.unlocked) {
            btns.addView(
                UiTheme.pillButton(context, "Start", p.onAccent, p.accent, p.ripple, sizeSp = 12f) {
                    controller.startRoutineTimer(ev)
                }
            )
            btns.addView(UiTheme.hSpace(context, 6f))
            btns.addView(
                UiTheme.pillButton(context, "Log", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                    controller.logRoutineNow(ev)
                }
            )
            btns.addView(UiTheme.hSpace(context, 6f))
        }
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
        if (ev.unlocked && !ev.isReady) {
            btns.addView(UiTheme.hSpace(context, 6f))
            btns.addView(
                UiTheme.pillButton(context, "Reset", p.textMuted, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                    controller.clearCooldown(ev.def.id)
                }
            )
        }
        card.addView(btns)
        return card
    }
}
