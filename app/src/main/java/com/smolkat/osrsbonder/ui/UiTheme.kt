package com.smolkat.osrsbonder.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrsbonder.core.AccentPalette
import com.smolkat.osrsbonder.core.ThemeMode

data class Palette(
    val isLight: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val onAccent: Int,
    val accentSoft: Int,
    val positive: Int,
    val positiveSoft: Int,
    val negative: Int,
    val negativeSoft: Int,
    val warning: Int,
    val warningSoft: Int,
    val info: Int,
    val infoSoft: Int,
    val ripple: Int
)

object UiTheme {
    fun resolve(context: Context, mode: ThemeMode, accent: AccentPalette): Palette {
        val sysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val effective = if (mode == ThemeMode.SYSTEM) {
            if (sysDark) ThemeMode.DARK else ThemeMode.LIGHT
        } else mode

        val ac = accent.hex
        val onAc = accent.onAccentHex

        return when (effective) {
            ThemeMode.LIGHT -> Palette(
                isLight = true,
                bg = 0xFFF1F5F9.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                surfaceAlt = 0xFFE2E8F0.toInt(),
                border = 0xFFCBD5E1.toInt(),
                textPrimary = 0xFF0F172A.toInt(),
                textSecondary = 0xFF334155.toInt(),
                textMuted = 0xFF64748B.toInt(),
                accent = ac,
                onAccent = onAc,
                accentSoft = withAlpha(ac, 0x24),
                positive = 0xFF059669.toInt(),
                positiveSoft = 0xFFD1FAE5.toInt(),
                negative = 0xFFDC2626.toInt(),
                negativeSoft = 0xFFFEE2E2.toInt(),
                warning = 0xFFD97706.toInt(),
                warningSoft = 0xFFFEF3C7.toInt(),
                info = 0xFF0284C7.toInt(),
                infoSoft = 0xFFE0F2FE.toInt(),
                ripple = 0x1A0F172A
            )
            ThemeMode.AMOLED -> Palette(
                isLight = false,
                bg = 0xFF000000.toInt(),
                surface = 0xFF0C1016.toInt(),
                surfaceAlt = 0xFF151B23.toInt(),
                border = 0xFF222933.toInt(),
                textPrimary = 0xFFF1F5F9.toInt(),
                textSecondary = 0xFFCBD5E1.toInt(),
                textMuted = 0xFF8B949E.toInt(),
                accent = ac,
                onAccent = onAc,
                accentSoft = withAlpha(ac, 0x2E),
                positive = 0xFF34D399.toInt(),
                positiveSoft = 0xFF063226.toInt(),
                negative = 0xFFF87171.toInt(),
                negativeSoft = 0xFF3B1218.toInt(),
                warning = 0xFFFBBF24.toInt(),
                warningSoft = 0xFF3B2806.toInt(),
                info = 0xFF38BDF8.toInt(),
                infoSoft = 0xFF0B2942.toInt(),
                ripple = 0x26FFFFFF
            )
            else -> Palette(
                isLight = false,
                bg = 0xFF0E141B.toInt(),
                surface = 0xFF17202A.toInt(),
                surfaceAlt = 0xFF111821.toInt(),
                border = 0xFF273445.toInt(),
                textPrimary = 0xFFF1F5F9.toInt(),
                textSecondary = 0xFFCBD5E1.toInt(),
                textMuted = 0xFF94A3B8.toInt(),
                accent = ac,
                onAccent = onAc,
                accentSoft = withAlpha(ac, 0x2E),
                positive = 0xFF34D399.toInt(),
                positiveSoft = 0xFF0A2E25.toInt(),
                negative = 0xFFF87171.toInt(),
                negativeSoft = 0xFF38161E.toInt(),
                warning = 0xFFFBBF24.toInt(),
                warningSoft = 0xFF35260A.toInt(),
                info = 0xFF38BDF8.toInt(),
                infoSoft = 0xFF0E293D.toInt(),
                ripple = 0x22FFFFFF
            )
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    fun roundedBg(fill: Int, radiusPx: Float, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokePx, strokeColor)
            }
        }
    }

    fun rippleBg(
        fill: Int,
        rippleColor: Int,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokePx: Int = 0
    ): RippleDrawable {
        val content = roundedBg(fill, radiusPx, strokeColor, strokePx)
        val mask = roundedBg(Color.WHITE, radiusPx)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun label(
        ctx: Context,
        text: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        tabular: Boolean = false,
        maxLines: Int = 0
    ): TextView {
        return TextView(ctx).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            if (tabular) fontFeatureSettings = "tnum"
            if (maxLines > 0) this.maxLines = maxLines
        }
    }

    fun badge(ctx: Context, text: String, fg: Int, bg: Int, sizeSp: Float = 11f): TextView {
        return label(ctx, text, sizeSp, fg, bold = true, tabular = true, maxLines = 1).apply {
            background = roundedBg(bg, dp(ctx, 8f).toFloat())
            setPadding(dp(ctx, 8f), dp(ctx, 3f), dp(ctx, 8f), dp(ctx, 3f))
            gravity = Gravity.CENTER
        }
    }

    fun card(ctx: Context, p: Palette, radiusDp: Float = 16f, padDp: Float = 14f, fill: Int = p.surface): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(fill, dp(ctx, radiusDp).toFloat(), p.border, dp(ctx, 1f).coerceAtLeast(1))
            val pad = dp(ctx, padDp)
            setPadding(pad, pad, pad, pad)
        }
    }

    fun divider(ctx: Context, p: Palette, vertMarginDp: Float = 8f): View {
        return View(ctx).apply {
            setBackgroundColor(p.border)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, 1f).coerceAtLeast(1)
            ).apply {
                val m = dp(ctx, vertMarginDp)
                setMargins(0, m, 0, m)
            }
        }
    }

    fun pillButton(
        ctx: Context,
        text: String,
        fg: Int,
        bg: Int,
        ripple: Int,
        strokeColor: Int = Color.TRANSPARENT,
        sizeSp: Float = 13f,
        onClick: () -> Unit
    ): TextView {
        return label(ctx, text, sizeSp, fg, bold = true, maxLines = 1).apply {
            gravity = Gravity.CENTER
            background = rippleBg(bg, ripple, dp(ctx, 12f).toFloat(), strokeColor, dp(ctx, 1f).coerceAtLeast(1))
            setPadding(dp(ctx, 14f), dp(ctx, 9f), dp(ctx, 14f), dp(ctx, 9f))
            isClickable = true
            isFocusable = true
            attachPressScale(this)
            setOnClickListener { onClick() }
        }
    }

    fun chip(
        ctx: Context,
        text: String,
        selected: Boolean,
        p: Palette,
        sizeSp: Float = 12f,
        onClick: () -> Unit
    ): TextView {
        val fg = if (selected) p.onAccent else p.textSecondary
        val bg = if (selected) p.accent else p.surfaceAlt
        val stroke = if (selected) p.accent else p.border
        return label(ctx, text, sizeSp, fg, bold = selected, maxLines = 1).apply {
            gravity = Gravity.CENTER
            background = rippleBg(bg, p.ripple, dp(ctx, 10f).toFloat(), stroke, dp(ctx, 1f).coerceAtLeast(1))
            setPadding(dp(ctx, 10f), dp(ctx, 7f), dp(ctx, 10f), dp(ctx, 7f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    fun iconBtn(ctx: Context, resId: Int, tint: Int, bg: Int, ripple: Int, sizeDp: Float = 38f, onClick: () -> Unit): ImageView {
        val sz = dp(ctx, sizeDp)
        val pad = dp(ctx, sizeDp * 0.24f)
        return ImageView(ctx).apply {
            setImageResource(resId)
            imageTintList = ColorStateList.valueOf(tint)
            setPadding(pad, pad, pad, pad)
            background = rippleBg(bg, ripple, sz / 2f)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            isClickable = true
            isFocusable = true
            attachPressScale(this)
            setOnClickListener { onClick() }
        }
    }

    fun hSpace(ctx: Context, dpVal: Float): View =
        View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(ctx, dpVal), 1) }

    fun vSpace(ctx: Context, dpVal: Float): View =
        View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(ctx, dpVal)) }

    fun attachPressScale(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
            }
            false
        }
    }
}
