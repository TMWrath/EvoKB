package com.tmwrath.evokb

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.max
import kotlin.math.sin

class AccuracyPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class PreviewMode { SpacebarReach, KeyHitbox, AdaptiveTouch }

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(36, 42, 57) }
    private val keyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.25f)
    }
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(74, 122, 162, 255) }
    private val strongZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(104, 255, 181, 92) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = dp(12f)
        isFakeBoldText = true
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 230, 235, 245)
        textAlign = Paint.Align.CENTER
        textSize = dp(10f)
    }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(130, 255, 255, 255) }

    private val rect = RectF()
    private var pulse = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            pulse = it.animatedValue as Float
            invalidate()
        }
    }

    var mode: PreviewMode = PreviewMode.KeyHitbox
        set(value) {
            field = value
            invalidate()
        }

    var value: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var enabledPreview: Boolean = true
        set(value) {
            field = value
            alpha = if (value) 1f else 0.48f
            invalidate()
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        when (mode) {
            PreviewMode.SpacebarReach -> drawSpacebarReach(canvas)
            PreviewMode.KeyHitbox -> drawKeyHitbox(canvas, adaptive = false)
            PreviewMode.AdaptiveTouch -> drawKeyHitbox(canvas, adaptive = true)
        }
    }

    private fun drawSpacebarReach(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val gap = dp(4f)
        val keyH = dp(22f)
        val keyTop = dp(30f)
        val labels = listOf("Z", "X", "C", "V", "B", "N", "M")
        val startX = dp(10f)
        val keyW = (w - dp(20f) - gap * (labels.size - 1)) / labels.size
        val spaceW = w * 0.54f
        val spaceH = dp(24f)
        val spaceLeft = (w - spaceW) / 2f
        val spaceTop = h - spaceH - dp(8f)
        val spaceRight = spaceLeft + spaceW
        val maxReach = (spaceTop - (keyTop + keyH) - dp(8f)).coerceAtLeast(dp(8f))
        val reach = dp(6f) + value * maxReach
        val sideReach = value * dp(16f)

        rect.set(spaceLeft - sideReach, spaceTop - reach, spaceRight + sideReach, spaceTop + spaceH)
        canvas.drawRoundRect(rect, dp(15f), dp(15f), if (value > 0.62f) strongZonePaint else zonePaint)

        val pulseY = spaceTop - reach + (reach * (1f - pulse))
        pulsePaint.alpha = (42 + 80 * (1f - pulse)).toInt()
        rect.set(spaceLeft + dp(10f), pulseY - dp(1.5f), spaceRight - dp(10f), pulseY + dp(1.5f))
        canvas.drawRoundRect(rect, dp(2f), dp(2f), pulsePaint)

        labels.forEachIndexed { i, label ->
            val left = startX + i * (keyW + gap)
            rect.set(left, keyTop, left + keyW, keyTop + keyH)
            canvas.drawRoundRect(rect, dp(7f), dp(7f), keyPaint)
            canvas.drawRoundRect(rect, dp(7f), dp(7f), keyStrokePaint)
            canvas.drawText(label, rect.centerX(), rect.centerY() + dp(4f), textPaint)
        }

        rect.set(spaceLeft, spaceTop, spaceRight, spaceTop + spaceH)
        canvas.drawRoundRect(rect, dp(10f), dp(10f), keyPaint)
        canvas.drawRoundRect(rect, dp(10f), dp(10f), keyStrokePaint)
        canvas.drawText("SPACE", rect.centerX(), rect.centerY() + dp(4f), textPaint)

        val caption = when {
            value < 0.2f -> "Gentle reach"
            value < 0.5f -> "Normal reach"
            value < 0.82f -> "Strong upward rescue"
            else -> "Wild upward rescue"
        }
        canvas.drawText(caption, w / 2f, dp(18f), smallTextPaint)
    }

    private fun drawKeyHitbox(canvas: Canvas, adaptive: Boolean) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f + dp(8f)
        val keyW = dp(68f)
        val keyH = dp(48f)
        val expansion = dp(5f) + value * dp(30f)
        val adaptivePulse = if (adaptive && enabledPreview) (sin(pulse * Math.PI * 2).toFloat() + 1f) / 2f * dp(12f) else 0f

        rect.set(
            cx - keyW / 2f - expansion - adaptivePulse,
            cy - keyH / 2f - expansion * 0.72f,
            cx + keyW / 2f + expansion + adaptivePulse,
            cy + keyH / 2f + expansion * 0.72f
        )
        canvas.drawRoundRect(rect, dp(16f), dp(16f), if (adaptive) strongZonePaint else zonePaint)

        if (adaptive && enabledPreview) {
            pulsePaint.alpha = (35 + 85 * pulse).toInt()
            val fingerX = cx + (pulse - 0.5f) * dp(78f)
            canvas.drawCircle(fingerX, cy - dp(42f), dp(6f), pulsePaint)
            canvas.drawLine(fingerX, cy - dp(34f), cx, cy - keyH / 2f, pulsePaint)
        }

        rect.set(cx - keyW / 2f, cy - keyH / 2f, cx + keyW / 2f, cy + keyH / 2f)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), keyPaint)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), keyStrokePaint)
        canvas.drawText(if (adaptive) "A" else "K", cx, cy + dp(5f), textPaint)

        val caption = if (adaptive) {
            if (enabledPreview) "Adaptive rescue zone" else "Adaptive is off"
        } else {
            "Invisible touch area: ${max(0, (value * 18f).toInt())}dp"
        }
        canvas.drawText(caption, w / 2f, dp(18f), smallTextPaint)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
