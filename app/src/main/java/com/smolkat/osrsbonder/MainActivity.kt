package com.smolkat.osrsbonder

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.RoutineEval
import com.smolkat.osrsbonder.data.BonderController
import com.smolkat.osrsbonder.ui.LifeScreen
import com.smolkat.osrsbonder.ui.MarketScreen
import com.smolkat.osrsbonder.ui.Palette
import com.smolkat.osrsbonder.ui.RoutinesScreen
import com.smolkat.osrsbonder.ui.TodayScreen
import com.smolkat.osrsbonder.ui.UiTheme
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var controller: BonderController
    private lateinit var rootFrame: FrameLayout
    private lateinit var mainColumn: LinearLayout
    private lateinit var headerContainer: LinearLayout
    private lateinit var bannerView: TextView
    private lateinit var scrollView: ScrollView
    private lateinit var contentHolder: FrameLayout
    private lateinit var navBar: LinearLayout

    private lateinit var todayScreen: TodayScreen
    private lateinit var routinesScreen: RoutinesScreen
    private lateinit var marketScreen: MarketScreen
    private lateinit var lifeScreen: LifeScreen

    private var currentTab = 0
    private val tickHandler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            when (currentTab) {
                0 -> todayScreen.tickSessionUi()
                1 -> routinesScreen.tickCooldowns()
                2 -> marketScreen.tickLimits()
            }
            tickHandler.postDelayed(this, 1000L)
        }
    }

    private val controllerListener: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = BonderController(applicationContext)

        todayScreen = TodayScreen(this, controller, ::showGpInputDialog, ::showRateEditorDialog) { tab ->
            currentTab = tab
            render()
        }
        routinesScreen = RoutinesScreen(this, controller, ::showRateEditorDialog) { render() }
        marketScreen = MarketScreen(this, controller, ::showGpInputDialog) { render() }
        lifeScreen = LifeScreen(this, controller, ::showGpInputDialog, ::showTimePickerDialog)

        buildShell()
        setContentView(rootFrame)
        requestNotificationsIfNeeded()

        controller.addListener(controllerListener)
        render()

        // Polite automatic live sync on launch if cache is older than 5 min
        if (System.currentTimeMillis() - controller.lastSyncMs > 5L * 60_000L) {
            controller.syncPrices(silent = true)
        }
    }

    override fun onResume() {
        super.onResume()
        tickHandler.removeCallbacks(tickRunnable)
        tickHandler.post(tickRunnable)
    }

    override fun onPause() {
        tickHandler.removeCallbacks(tickRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        controller.removeListener(controllerListener)
        tickHandler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    private fun buildShell() {
        rootFrame = FrameLayout(this)
        mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        headerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(this@MainActivity, 16f), UiTheme.dp(this@MainActivity, 10f), UiTheme.dp(this@MainActivity, 14f), UiTheme.dp(this@MainActivity, 8f))
        }

        bannerView = UiTheme.label(this, "", 12f, 0xFFFFFFFF.toInt(), bold = true).apply {
            visibility = View.GONE
            setPadding(UiTheme.dp(this@MainActivity, 14f), UiTheme.dp(this@MainActivity, 7f), UiTheme.dp(this@MainActivity, 14f), UiTheme.dp(this@MainActivity, 7f))
        }

        contentHolder = FrameLayout(this)
        scrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(contentHolder)
        }

        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(UiTheme.dp(this@MainActivity, 8f), UiTheme.dp(this@MainActivity, 6f), UiTheme.dp(this@MainActivity, 8f), UiTheme.dp(this@MainActivity, 8f))
        }

        mainColumn.addView(headerContainer)
        mainColumn.addView(bannerView)
        mainColumn.addView(scrollView)
        mainColumn.addView(navBar)
        rootFrame.addView(mainColumn)

        rootFrame.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars())
                top = sb.top
                bottom = sb.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }
    }

    private fun render() {
        val p = UiTheme.resolve(this, controller.profile.themeMode, controller.profile.accentPalette)
        applySystemBarAppearance(p)

        rootFrame.setBackgroundColor(p.bg)
        window.decorView.setBackgroundColor(p.bg)

        // Header
        headerContainer.removeAllViews()
        val titles = listOf("OSRS Bonder", "Routines", "Bond Market", "Life & Setup")
        val syncText = when {
            controller.isSyncing -> "Syncing live prices..."
            controller.lastSyncMs > 0L -> {
                val ageMin = ((System.currentTimeMillis() - controller.lastSyncMs) / 60_000L).coerceAtLeast(0L)
                if (ageMin == 0L) "Live GE just now" else "GE synced ${ageMin}m ago"
            }
            else -> "Using baseline snapshot"
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(this, titles[currentTab], 20f, p.textPrimary, bold = true))
        titleCol.addView(UiTheme.label(this, syncText, 11.5f, p.textMuted))
        headerContainer.addView(titleCol)
        headerContainer.addView(
            UiTheme.iconBtn(this, R.drawable.ic_refresh, p.accent, p.surface, p.ripple) {
                controller.syncPrices(silent = false)
            }
        )

        // Status / Error Banner
        val err = controller.errorMessage
        val msg = controller.statusMessage
        when {
            err.isNotEmpty() -> {
                bannerView.text = err
                bannerView.setTextColor(p.negative)
                bannerView.setBackgroundColor(p.negativeSoft)
                bannerView.visibility = View.VISIBLE
            }
            msg.isNotEmpty() -> {
                bannerView.text = msg
                bannerView.setTextColor(p.positive)
                bannerView.setBackgroundColor(p.positiveSoft)
                bannerView.visibility = View.VISIBLE
            }
            else -> bannerView.visibility = View.GONE
        }

        // Content
        contentHolder.removeAllViews()
        val body = when (currentTab) {
            0 -> todayScreen.build(p)
            1 -> routinesScreen.build(p)
            2 -> marketScreen.build(p)
            else -> lifeScreen.build(p)
        }
        contentHolder.addView(body)

        // Bottom Nav
        navBar.removeAllViews()
        navBar.setBackgroundColor(p.surface)
        val navItems = listOf(
            Triple(0, "Today", R.drawable.ic_tab_today),
            Triple(1, "Routines", R.drawable.ic_tab_routines),
            Triple(2, "Market", R.drawable.ic_tab_market),
            Triple(3, "Life", R.drawable.ic_tab_life)
        )
        for ((idx, labelText, iconRes) in navItems) {
            val active = idx == currentTab
            val tint = if (active) p.accent else p.textMuted
            val tabBtn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(0, UiTheme.dp(this@MainActivity, 5f), 0, UiTheme.dp(this@MainActivity, 3f))
                background = if (active) {
                    UiTheme.roundedBg(p.accentSoft, UiTheme.dp(this@MainActivity, 12f).toFloat())
                } else null
                isClickable = true
                setOnClickListener {
                    if (currentTab != idx) {
                        currentTab = idx
                        controller.clearMessages()
                        render()
                        scrollView.scrollTo(0, 0)
                    }
                }
            }
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(tint)
                val sz = UiTheme.dp(this@MainActivity, 21f)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
            tabBtn.addView(icon)
            tabBtn.addView(UiTheme.vSpace(this, 2f))
            tabBtn.addView(UiTheme.label(this, labelText, 11f, tint, bold = active, maxLines = 1))
            navBar.addView(tabBtn)
        }
    }

    private fun applySystemBarAppearance(p: Palette) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val flags = if (p.isLight) {
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            } else 0
            window.insetsController?.setSystemBarsAppearance(
                flags,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            val vis = if (p.isLight) {
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else 0
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = vis
        }
    }

    private fun showGpInputDialog(title: String, hintText: String, initial: String, onSave: (Long) -> Unit) {
        val input = EditText(this).apply {
            hint = hintText
            setText(initial)
            setSingleLine(true)
            setPadding(UiTheme.dp(this@MainActivity, 16f), UiTheme.dp(this@MainActivity, 12f), UiTheme.dp(this@MainActivity, 16f), UiTheme.dp(this@MainActivity, 12f))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val parsed = OsrsMath.parseGp(input.text.toString())
                if (parsed == null) {
                    Toast.makeText(this, "Enter GP like 500k, 2.5m, or 10500000", Toast.LENGTH_SHORT).show()
                } else {
                    onSave(parsed)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTimePickerDialog(title: String, initialMinuteOfDay: Int, onSave: (Int) -> Unit) {
        val h = ((initialMinuteOfDay / 60) % 24 + 24) % 24
        val m = ((initialMinuteOfDay % 60) + 60) % 60
        TimePickerDialog(this, { _, hourOfDay, minute ->
            onSave(hourOfDay * 60 + minute)
        }, h, m, true).apply {
            setTitle(title)
            show()
        }
    }

    private fun showRateEditorDialog(ev: RoutineEval) {
        val p = UiTheme.resolve(this, controller.profile.themeMode, controller.profile.accentPalette)
        val hasRealRate = ev.def.baseRate > 1.0 && ev.def.rateUnit.isNotEmpty()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiTheme.dp(this@MainActivity, 18f)
            setPadding(pad, UiTheme.dp(this@MainActivity, 10f), pad, UiTheme.dp(this@MainActivity, 6f))
        }

        val infoText = if (hasRealRate) {
            String.format(Locale.US, "Wiki baseline: %.0f %s (1.00×)", ev.def.baseRate, ev.def.rateUnit)
        } else {
            "Wiki baseline: 1.00× yield / profit"
        }
        container.addView(UiTheme.label(this, infoText, 12.5f, p.textSecondary))
        container.addView(UiTheme.vSpace(this, 8f))

        val rateInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setText(
                if (hasRealRate) String.format(Locale.US, "%.0f", ev.effectiveRate)
                else String.format(Locale.US, "%.2f", ev.rateMultiplier)
            )
            hint = if (hasRealRate) "Your ${ev.def.rateUnit}" else "Multiplier (e.g. 0.85)"
        }
        val rateLabel = if (hasRealRate) "Your rate (${ev.def.rateUnit})" else "Your rate multiplier (×)"
        container.addView(UiTheme.label(this, rateLabel, 12f, p.textPrimary, bold = true))
        container.addView(rateInput)

        // Quick adjustment chips (-20%, -10%, 1.0x, +10%, +20%)
        val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(-0.2 to "-20%", -0.1 to "-10%", 0.0 to "Reset", 0.1 to "+10%", 0.2 to "+20%").forEachIndexed { idx, (delta, lbl) ->
            if (idx > 0) quickRow.addView(UiTheme.hSpace(this, 4f))
            quickRow.addView(
                UiTheme.chip(this, lbl, false, p, sizeSp = 11f) {
                    val curMult = if (hasRealRate) {
                        val v = rateInput.text.toString().toDoubleOrNull() ?: ev.effectiveRate
                        (v / ev.def.baseRate).coerceIn(0.1, 5.0)
                    } else {
                        (rateInput.text.toString().toDoubleOrNull() ?: ev.rateMultiplier).coerceIn(0.1, 5.0)
                    }
                    val nextMult = if (delta == 0.0) 1.0 else (curMult + delta).coerceIn(0.1, 5.0)
                    rateInput.setText(
                        if (hasRealRate) String.format(Locale.US, "%.0f", ev.def.baseRate * nextMult)
                        else String.format(Locale.US, "%.2f", nextMult)
                    )
                }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            )
        }
        container.addView(UiTheme.vSpace(this, 6f))
        container.addView(quickRow)
        container.addView(UiTheme.vSpace(this, 10f))

        val durInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setText(String.format(Locale.US, "%.1f", ev.effectiveActiveMinutes))
            hint = "Minutes (e.g. 15 or 60)"
        }
        container.addView(UiTheme.label(this, "Session / Run duration (minutes)", 12f, p.textPrimary, bold = true))
        container.addView(durInput)
        container.addView(UiTheme.vSpace(this, 6f))
        container.addView(
            UiTheme.label(
                this,
                "Default: ${OsrsMath.formatMinutes(ev.def.activeMinutes)} · Changing duration scales hourly money makers proportionally.",
                11f,
                p.textMuted
            )
        )

        val dlgTheme = if (p.isLight) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert
        AlertDialog.Builder(this, dlgTheme)
            .setTitle("Customize: ${ev.def.shortTitle}")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val rawRate = rateInput.text.toString().toDoubleOrNull()
                val rawDur = durInput.text.toString().toDoubleOrNull()
                val mult = when {
                    rawRate == null || rawRate <= 0.0 -> null
                    hasRealRate -> (rawRate / ev.def.baseRate).coerceIn(0.1, 5.0)
                    else -> rawRate.coerceIn(0.1, 5.0)
                }
                val dur = when {
                    rawDur == null || rawDur <= 0.0 -> null
                    kotlin.math.abs(rawDur - ev.def.activeMinutes) < 0.05 -> null
                    else -> rawDur.coerceIn(0.25, 120.0)
                }
                controller.setMethodOverrides(ev.def.id, mult, dur)
            }
            .setNeutralButton("Reset Wiki") { _, _ ->
                controller.resetMethodOverrides(ev.def.id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }
}
