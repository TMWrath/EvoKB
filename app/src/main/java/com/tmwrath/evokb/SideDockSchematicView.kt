package com.tmwrath.evokb

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * Lightweight, self-contained schematic that illustrates how the landscape
 * Side Dock rearranges the on-screen keyboard relative to the app window.
 *
 * It is a pure drawing: it never instantiates or reconfigures the real
 * [com.tmwrath.evokb.keyboard.KeyboardView] preview and has no effect on Side
 * Dock runtime behavior. It is used only inside Layout > General, next to the
 * Side Dock controls, to demonstrate Standard bottom vs Right/Left side dock and
 * to reflect the chosen dock width.
 */
class SideDockSchematicView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { STANDARD, DOCK_RIGHT, DOCK_LEFT }

    private val deviceFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_surface)
    }
    private val deviceStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_divider)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.25f)
    }
    private val appPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_primary)
    }
    private val keyboardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_accent_dim)
    }
    private val keyboardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_accent)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.25f)
    }
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_accent)
        alpha = 130
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dk_text_secondary)
        textAlign = Paint.Align.CENTER
        textSize = dp(9.5f)
    }

    private val device = RectF()
    private val region = RectF()
    private val keyRect = RectF()

    var mode: Mode = Mode.STANDARD
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Side Dock width as a percentage of the screen width. Only affects the dock modes. */
    var widthPct: Int = KeyboardPrefs.DEFAULT_SIDE_DOCK_WIDTH_PCT
        set(value) {
            val clamped = value.coerceIn(
                KeyboardPrefs.MIN_SIDE_DOCK_WIDTH_PCT,
                KeyboardPrefs.MAX_SIDE_DOCK_WIDTH_PCT
            )
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = dp(6f)
        val labelH = dp(16f)
        // Landscape phone outline (wider than tall) with room for a caption underneath.
        val deviceH = (height - labelH - pad).coerceAtLeast(dp(24f))
        val deviceW = (deviceH * 1.7f).coerceAtMost(width - pad * 2)
        val left = (width - deviceW) / 2f
        val top = pad
        device.set(left, top, left + deviceW, top + deviceH)
        val radius = dp(7f)
        canvas.drawRoundRect(device, radius, radius, deviceFillPaint)

        val inset = dp(4f)
        val screenLeft = device.left + inset
        val screenTop = device.top + inset
        val screenRight = device.right - inset
        val screenBottom = device.bottom - inset
        val screenW = screenRight - screenLeft
        val screenH = screenBottom - screenTop

        val caption: String
        when (mode) {
            Mode.STANDARD -> {
                // App fills the screen; keyboard is a bottom strip spanning full width.
                val kbH = screenH * 0.4f
                region.set(screenLeft, screenTop, screenRight, screenBottom - kbH)
                canvas.drawRect(region, appPaint)
                region.set(screenLeft, screenBottom - kbH, screenRight, screenBottom)
                drawKeyboardRegion(canvas, region, columns = 6)
                caption = context.getString(R.string.side_dock_schematic_standard)
            }
            Mode.DOCK_RIGHT -> {
                val kbW = screenW * widthPct / 100f
                region.set(screenLeft, screenTop, screenRight - kbW, screenBottom)
                canvas.drawRect(region, appPaint)
                region.set(screenRight - kbW, screenTop, screenRight, screenBottom)
                drawKeyboardRegion(canvas, region, columns = 3)
                caption = context.getString(R.string.side_dock_schematic_dock, widthPct)
            }
            Mode.DOCK_LEFT -> {
                val kbW = screenW * widthPct / 100f
                region.set(screenLeft + kbW, screenTop, screenRight, screenBottom)
                canvas.drawRect(region, appPaint)
                region.set(screenLeft, screenTop, screenLeft + kbW, screenBottom)
                drawKeyboardRegion(canvas, region, columns = 3)
                caption = context.getString(R.string.side_dock_schematic_dock, widthPct)
            }
        }

        canvas.drawRoundRect(device, radius, radius, deviceStrokePaint)
        canvas.drawText(caption, width / 2f, device.bottom + labelH - dp(3f), labelPaint)
    }

    private fun drawKeyboardRegion(canvas: Canvas, bounds: RectF, columns: Int) {
        canvas.drawRect(bounds, keyboardFillPaint)
        canvas.drawRect(bounds, keyboardStrokePaint)

        // A few schematic key cells so the region reads as a keyboard, not just a block.
        val rows = 4
        val gap = dp(2f)
        val inset = dp(4f)
        val gridLeft = bounds.left + inset
        val gridTop = bounds.top + inset
        val gridW = bounds.width() - inset * 2
        val gridH = bounds.height() - inset * 2
        if (gridW <= gap || gridH <= gap) return
        val cellW = (gridW - gap * (columns - 1)) / columns
        val cellH = (gridH - gap * (rows - 1)) / rows
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                val x = gridLeft + c * (cellW + gap)
                val y = gridTop + r * (cellH + gap)
                keyRect.set(x, y, x + cellW, y + cellH)
                canvas.drawRoundRect(keyRect, dp(1.5f), dp(1.5f), keyPaint)
            }
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
