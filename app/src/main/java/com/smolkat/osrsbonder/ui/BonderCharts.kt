package com.smolkat.osrsbonder.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.max
import kotlin.math.min

class BondRingView(context: Context) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var trackColor: Int = 0xFF273445.toInt()
    var ringColor: Int = 0xFF10B981.toInt()
    var textColor: Int = 0xFFF1F5F9.toInt()
    var subTextColor: Int = 0xFF94A3B8.toInt()
    var centerText: String = "0%"
        set(value) {
            field = value
            invalidate()
        }
    var subText: String = "of bond"
        set(value) {
            field = value
            invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val stroke = size * 0.10f
        val pad = stroke * 0.7f
        rect.set(
            (width - size) / 2f + pad,
            (height - size) / 2f + pad,
            (width + size) / 2f - pad,
            (height + size) / 2f - pad
        )
        trackPaint.color = trackColor
        trackPaint.strokeWidth = stroke
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        arcPaint.color = ringColor
        arcPaint.strokeWidth = stroke
        val sweep = (progress * 360f).coerceAtLeast(if (progress > 0f) 4f else 0f)
        canvas.drawArc(rect, -90f, sweep, false, arcPaint)

        val cx = width / 2f
        val cy = height / 2f
        textPaint.color = textColor
        textPaint.textSize = size * 0.21f
        canvas.drawText(centerText, cx, cy + textPaint.textSize * 0.12f, textPaint)

        subPaint.color = subTextColor
        subPaint.textSize = size * 0.115f
        canvas.drawText(subText, cx, cy + textPaint.textSize * 0.12f + subPaint.textSize * 1.35f, subPaint)
    }
}

class BudgetBarView(context: Context) : View(context) {
    var primaryRatio: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var secondaryRatio: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var trackColor: Int = 0xFF273445.toInt()
    var primaryColor: Int = 0xFF10B981.toInt()
    var secondaryColor: Int = 0xFF38BDF8.toInt()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h / 2f

        paint.color = trackColor
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, paint)

        val pW = w * primaryRatio
        val sW = w * secondaryRatio.coerceAtMost((1f - primaryRatio).coerceAtLeast(0f))

        if (pW + sW > 0f) {
            paint.color = secondaryColor
            rect.set(0f, 0f, (pW + sW).coerceAtLeast(h.coerceAtMost(w)), h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        if (pW > 0f) {
            paint.color = primaryColor
            rect.set(0f, 0f, pW.coerceAtLeast(h.coerceAtMost(w)), h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
    }
}

class BondPriceChartView(context: Context) : View(context) {
    var points: List<Double> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    var anomalyIndices: Set<Int> = emptySet()
        set(value) {
            field = value
            invalidate()
        }
    var fairLow: Double = 0.0
    var fairHigh: Double = 0.0
    var lineColor: Int = 0xFF10B981.toInt()
    var bandColor: Int = 0x2210B981
    var gridColor: Int = 0x3394A3B8
    var anomalyColor: Int = 0xFFF43F5E.toInt()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePath = Path()
    private val areaPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.size < 2) return
        val w = width.toFloat()
        val h = height.toFloat()
        val padTop = dp(8f)
        val padBottom = dp(8f)
        val padX = dp(4f)
        val usableW = max(1f, w - padX * 2f)
        val usableH = max(1f, h - padTop - padBottom)

        val rawMin = points.minOrNull() ?: 0.0
        val rawMax = points.maxOrNull() ?: 1.0
        val span = max(1.0, rawMax - rawMin)
        val yMin = rawMin - span * 0.08
        val yMax = rawMax + span * 0.08
        val ySpan = max(1.0, yMax - yMin)

        fun mapY(v: Double): Float {
            val norm = ((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
            return padTop + usableH * (1f - norm)
        }

        // Fair-value band (30th - 70th percentile)
        if (fairLow > 0.0 && fairHigh >= fairLow) {
            bandPaint.color = bandColor
            canvas.drawRect(padX, mapY(fairHigh), w - padX, mapY(fairLow), bandPaint)
        }

        // Dashed mid grid line
        gridPaint.color = gridColor
        gridPaint.strokeWidth = dp(1f)
        val midY = mapY((rawMin + rawMax) / 2.0)
        canvas.drawLine(padX, midY, w - padX, midY, gridPaint)

        linePath.reset()
        areaPath.reset()
        val stepX = usableW / (points.size - 1).toFloat()
        for (i in points.indices) {
            val x = padX + stepX * i
            val y = mapY(points[i])
            if (i == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, h - padBottom)
                areaPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
        }
        areaPath.lineTo(padX + stepX * (points.size - 1), h - padBottom)
        areaPath.close()

        areaPaint.shader = LinearGradient(
            0f, padTop, 0f, h - padBottom,
            UiTheme.withAlpha(lineColor, 0x48),
            UiTheme.withAlpha(lineColor, 0x03),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(areaPath, areaPaint)

        linePaint.color = lineColor
        linePaint.strokeWidth = dp(2.2f)
        canvas.drawPath(linePath, linePaint)

        // Anomaly spike dots
        dotPaint.color = anomalyColor
        for (idx in anomalyIndices) {
            if (idx in points.indices) {
                canvas.drawCircle(padX + stepX * idx, mapY(points[idx]), dp(3.5f), dotPaint)
            }
        }

        // Current latest point dot
        val lastX = padX + stepX * (points.size - 1)
        val lastY = mapY(points.last())
        dotPaint.color = lineColor
        canvas.drawCircle(lastX, lastY, dp(4f), dotPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
