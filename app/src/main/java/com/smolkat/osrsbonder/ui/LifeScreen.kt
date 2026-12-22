package com.smolkat.osrsbonder.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import com.smolkat.osrsbonder.core.AccentPalette
import com.smolkat.osrsbonder.core.BondProfile
import com.smolkat.osrsbonder.core.DiaryTier
import com.smolkat.osrsbonder.core.MembershipMode
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.PriceMode
import com.smolkat.osrsbonder.core.Skill
import com.smolkat.osrsbonder.core.ThemeMode
import com.smolkat.osrsbonder.data.BonderController

class LifeScreen(
    private val context: Context,
    private val controller: BonderController,
    private val onRequestGpDialog: (title: String, hint: String, initial: String, onSave: (Long) -> Unit) -> Unit
) {
    fun build(p: Palette): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(context, 14f)
            setPadding(pad, UiTheme.dp(context, 6f), pad, UiTheme.dp(context, 24f))
        }
        val profile = controller.profile
        val w = profile.wellness

        // 1. Healthy Play Guardrails
        val hCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f)
        hCard.addView(UiTheme.label(context, "HEALTHY PLAY GUARDRAILS", 11f, p.accent, bold = true))
        hCard.addView(UiTheme.vSpace(context, 8f))

        hCard.addView(UiTheme.label(context, "Daily Active Play Cap", 13f, p.textPrimary, bold = true))
        hCard.addView(UiTheme.vSpace(context, 6f))
        val capRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(10, 15, 20, 30, 45).forEachIndexed { idx, mins ->
            if (idx > 0) capRow.addView(UiTheme.hSpace(context, 5f))
            capRow.addView(
                UiTheme.chip(context, "${mins}m", w.dailyCapMinutes == mins, p, sizeSp = 12f) {
                    controller.updateProfile { it.copy(wellness = it.wellness.copy(dailyCapMinutes = mins)) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        hCard.addView(capRow)
        hCard.addView(UiTheme.vSpace(context, 10f))

        hCard.addView(UiTheme.label(context, "Rest Days Per Week (no OSRS needed)", 13f, p.textPrimary, bold = true))
        hCard.addView(UiTheme.vSpace(context, 6f))
        val restRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0, 1, 2, 3).forEachIndexed { idx, days ->
            if (idx > 0) restRow.addView(UiTheme.hSpace(context, 6f))
            restRow.addView(
                UiTheme.chip(context, "$days d/wk", w.restDaysPerWeek == days, p, sizeSp = 12f) {
                    controller.updateProfile { it.copy(wellness = it.wellness.copy(restDaysPerWeek = days)) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        hCard.addView(restRow)
        hCard.addView(UiTheme.divider(context, p, 10f))

        hCard.addView(
            toggleRow(
                "Quiet Hours (${OsrsMath.formatMinuteOfDay(w.wakeEndMinutes)}–${OsrsMath.formatMinuteOfDay(w.wakeStartMinutes)})",
                "Delays alerts until morning so OSRS never interrupts sleep.",
                w.quietNotifications,
                p
            ) {
                controller.updateProfile { it.copy(wellness = it.wellness.copy(quietNotifications = !it.wellness.quietNotifications)) }
            }
        )
        hCard.addView(UiTheme.vSpace(context, 8f))
        hCard.addView(
            toggleRow(
                "Work/Study Focus Block (09:00–17:00)",
                "Holds routine pings until after your focus window.",
                w.focusBlockEnabled,
                p
            ) {
                controller.updateProfile { it.copy(wellness = it.wellness.copy(focusBlockEnabled = !it.wellness.focusBlockEnabled)) }
            }
        )
        hCard.addView(UiTheme.vSpace(context, 8f))
        hCard.addView(
            toggleRow(
                "Gentle Break & Eye Tips",
                "Shows 20-20-20 & hydration reminders during timers.",
                w.eyeBreakTips,
                p
            ) {
                controller.updateProfile { it.copy(wellness = it.wellness.copy(eyeBreakTips = !it.wellness.eyeBreakTips)) }
            }
        )
        root.addView(hCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // 2. Bond Goal & Vault
        val gCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f)
        gCard.addView(UiTheme.label(context, "BOND GOAL & MEMBERSHIP", 11f, p.accent, bold = true))
        gCard.addView(UiTheme.vSpace(context, 8f))
        val mRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        MembershipMode.entries.forEachIndexed { idx, mode ->
            if (idx > 0) mRow.addView(UiTheme.hSpace(context, 8f))
            mRow.addView(
                UiTheme.chip(context, mode.label, profile.membershipMode == mode, p, sizeSp = 12f) {
                    controller.updateProfile { it.copy(membershipMode = mode) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        gCard.addView(mRow)
        gCard.addView(UiTheme.vSpace(context, 10f))

        gCard.addView(
            valueActionRow("Bond Vault GP", OsrsMath.formatGpExact(profile.vaultGp), "Edit", p) {
                onRequestGpDialog("Bond Vault GP", "e.g. 6.5m", OsrsMath.formatGpExact(profile.vaultGp)) { gp ->
                    controller.updateProfile { it.copy(vaultGp = gp) }
                }
            }
        )
        gCard.addView(UiTheme.vSpace(context, 8f))
        gCard.addView(
            valueActionRow("Est. Passive Flips / Day", OsrsMath.formatGp(profile.passiveFlipGpPerDay), "Edit", p) {
                onRequestGpDialog("Passive Flip GP per Day", "e.g. 300k", OsrsMath.formatGpExact(profile.passiveFlipGpPerDay)) { gp ->
                    controller.updateProfile { it.copy(passiveFlipGpPerDay = gp) }
                }
            }
        )
        gCard.addView(UiTheme.vSpace(context, 8f))
        val dRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dRow.addView(
            UiTheme.label(context, "Membership Left: ${profile.membershipDaysLeft}d (Funded: ${profile.bondsFunded})", 13f, p.textPrimary, tabular = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        dRow.addView(
            UiTheme.pillButton(context, "-1d", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                controller.updateProfile { it.copy(membershipDaysLeft = (it.membershipDaysLeft - 1).coerceAtLeast(0)) }
            }
        )
        dRow.addView(UiTheme.hSpace(context, 6f))
        dRow.addView(
            UiTheme.pillButton(context, "+1d", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f) {
                controller.updateProfile { it.copy(membershipDaysLeft = (it.membershipDaysLeft + 1).coerceAtMost(365)) }
            }
        )
        gCard.addView(dRow)
        root.addView(gCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // 3. OSRS Character & Unlocks (Hiscores import)
        val cCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f)
        cCard.addView(UiTheme.label(context, "CHARACTER & UNLOCKS", 11f, p.accent, bold = true))
        cCard.addView(UiTheme.vSpace(context, 8f))
        val rsnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val rsnInput = EditText(context).apply {
            setText(profile.rsn)
            hint = "Enter OSRS RSN"
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            textSize = 13.5f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = UiTheme.roundedBg(p.surfaceAlt, UiTheme.dp(context, 10f).toFloat(), p.border, UiTheme.dp(context, 1f).coerceAtLeast(1))
            setPadding(UiTheme.dp(context, 12f), UiTheme.dp(context, 9f), UiTheme.dp(context, 12f), UiTheme.dp(context, 9f))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        rsnRow.addView(rsnInput)
        rsnRow.addView(UiTheme.hSpace(context, 8f))
        rsnRow.addView(
            UiTheme.pillButton(
                context,
                if (controller.isHiscoresLoading) "..." else "Import",
                p.onAccent,
                p.accent,
                p.ripple,
                sizeSp = 12.5f
            ) {
                controller.importHiscores(rsnInput.text.toString())
            }
        )
        cCard.addView(rsnRow)
        cCard.addView(UiTheme.vSpace(context, 6f))
        cCard.addView(
            UiTheme.label(
                context,
                "FRM ${profile.levelOf(Skill.FARMING)} · HNT ${profile.levelOf(Skill.HUNTER)} · CKG ${profile.levelOf(Skill.COOKING)} · MAG ${profile.levelOf(Skill.MAGIC)} · SAI ${profile.levelOf(Skill.SAILING)}",
                11.5f,
                p.textMuted,
                tabular = true
            )
        )
        cCard.addView(UiTheme.vSpace(context, 8f))

        val presetRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("f2p" to "F2P", "early" to "Early", "mid" to "Mid", "late" to "Late", "max" to "Max").forEachIndexed { idx, (key, lbl) ->
            if (idx > 0) presetRow.addView(UiTheme.hSpace(context, 5f))
            presetRow.addView(
                UiTheme.chip(context, lbl, false, p, sizeSp = 11.5f) {
                    controller.updateProfile { it.copy(skillLevels = BondProfile.presetLevels(key)) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        cCard.addView(presetRow)
        cCard.addView(UiTheme.divider(context, p, 10f))

        val pRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pRow.addView(
            UiTheme.label(context, "Herb Patches: ${profile.herbPatches}", 13f, p.textPrimary, bold = true, tabular = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        pRow.addView(
            UiTheme.pillButton(context, "-", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 13f) {
                controller.updateProfile { it.copy(herbPatches = (it.herbPatches - 1).coerceIn(4, 10)) }
            }
        )
        pRow.addView(UiTheme.hSpace(context, 6f))
        pRow.addView(
            UiTheme.pillButton(context, "+", p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 13f) {
                controller.updateProfile { it.copy(herbPatches = (it.herbPatches + 1).coerceIn(4, 10)) }
            }
        )
        cCard.addView(pRow)
        cCard.addView(UiTheme.vSpace(context, 8f))

        cCard.addView(UiTheme.label(context, "Varrock Diary (Zaff's Battlestaves)", 12.5f, p.textPrimary, bold = true))
        cCard.addView(UiTheme.vSpace(context, 6f))
        val diaryRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        DiaryTier.entries.forEachIndexed { idx, tier ->
            if (idx > 0) diaryRow.addView(UiTheme.hSpace(context, 4f))
            diaryRow.addView(
                UiTheme.chip(context, tier.shortLabel, profile.varrockDiary == tier, p, sizeSp = 11f) {
                    controller.updateProfile { it.copy(varrockDiary = tier) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        cCard.addView(diaryRow)
        cCard.addView(UiTheme.vSpace(context, 8f))
        cCard.addView(
            toggleRow("Miscellania Unlocked", "Includes daily kingdom check in optimal plans.", profile.miscellaniaUnlocked, p) {
                controller.updateProfile { it.copy(miscellaniaUnlocked = !it.miscellaniaUnlocked) }
            }
        )
        cCard.addView(UiTheme.vSpace(context, 6f))
        cCard.addView(
            toggleRow("NMZ Herb Boxes Unlocked", "Redeem 15 daily herb boxes (~100k+ GP/day).", profile.nmzHerbBoxesUnlocked, p) {
                controller.updateProfile { it.copy(nmzHerbBoxesUnlocked = !it.nmzHerbBoxesUnlocked) }
            }
        )
        root.addView(cCard)
        root.addView(UiTheme.vSpace(context, 12f))

        // 4. Pricing & Appearance
        val aCard = UiTheme.card(context, p, radiusDp = 16f, padDp = 14f)
        aCard.addView(UiTheme.label(context, "PRICING & APPEARANCE", 11f, p.accent, bold = true))
        aCard.addView(UiTheme.vSpace(context, 8f))

        aCard.addView(UiTheme.label(context, "Live GE Price Mode", 12.5f, p.textPrimary, bold = true))
        aCard.addView(UiTheme.vSpace(context, 6f))
        val pmRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        PriceMode.entries.forEachIndexed { idx, pm ->
            if (idx > 0) pmRow.addView(UiTheme.hSpace(context, 5f))
            pmRow.addView(
                UiTheme.chip(context, pm.shortLabel, profile.priceMode == pm, p, sizeSp = 12f) {
                    controller.updateProfile { it.copy(priceMode = pm) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        aCard.addView(pmRow)
        aCard.addView(UiTheme.vSpace(context, 10f))

        aCard.addView(UiTheme.label(context, "Theme", 12.5f, p.textPrimary, bold = true))
        aCard.addView(UiTheme.vSpace(context, 6f))
        val tRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        ThemeMode.entries.forEachIndexed { idx, tm ->
            if (idx > 0) tRow.addView(UiTheme.hSpace(context, 5f))
            tRow.addView(
                UiTheme.chip(context, tm.label, profile.themeMode == tm, p, sizeSp = 11.5f) {
                    controller.updateProfile { it.copy(themeMode = tm) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        aCard.addView(tRow)
        aCard.addView(UiTheme.vSpace(context, 10f))

        aCard.addView(UiTheme.label(context, "Accent", 12.5f, p.textPrimary, bold = true))
        aCard.addView(UiTheme.vSpace(context, 6f))
        val acRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        AccentPalette.entries.forEachIndexed { idx, ac ->
            if (idx > 0) acRow.addView(UiTheme.hSpace(context, 5f))
            acRow.addView(
                UiTheme.chip(context, ac.label, profile.accentPalette == ac, p, sizeSp = 11.5f) {
                    controller.updateProfile { it.copy(accentPalette = ac) }
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        aCard.addView(acRow)
        aCard.addView(UiTheme.vSpace(context, 10f))
        aCard.addView(
            UiTheme.pillButton(context, "Sync Live Wiki Prices Now", p.onAccent, p.accent, p.ripple, sizeSp = 12.5f) {
                controller.syncPrices(silent = false)
            }
        )
        root.addView(aCard)

        return root
    }

    private fun toggleRow(title: String, subtitle: String, checked: Boolean, p: Palette, onToggle: () -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { onToggle() }
        }
        val left = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(UiTheme.label(context, title, 13f, p.textPrimary, bold = true))
        left.addView(UiTheme.label(context, subtitle, 11f, p.textMuted))
        row.addView(left)
        row.addView(UiTheme.hSpace(context, 8f))
        row.addView(
            UiTheme.badge(
                context,
                if (checked) "ON" else "OFF",
                if (checked) p.onAccent else p.textMuted,
                if (checked) p.positive else p.surfaceAlt,
                11f
            )
        )
        return row
    }

    private fun valueActionRow(label: String, value: String, action: String, p: Palette, onClick: () -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val left = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(UiTheme.label(context, label, 11.5f, p.textMuted))
        left.addView(UiTheme.label(context, value, 14f, p.textPrimary, bold = true, tabular = true))
        row.addView(left)
        row.addView(UiTheme.pillButton(context, action, p.textSecondary, p.surfaceAlt, p.ripple, p.border, sizeSp = 12f, onClick = onClick))
        return row
    }
}
