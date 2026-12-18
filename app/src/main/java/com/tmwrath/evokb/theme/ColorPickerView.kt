package com.tmwrath.evokb.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

class ColorPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val svRect = RectF()
    private val valueRect = RectF()
    private var svBitmap: Bitmap? = null

    private var hue = 0f
    private var saturation = 1f
    private var value = 1f
    private var activeZone = Zone.None

    var onColorChanged: ((Int) -> Unit)? = null

    val selectedColor: Int
        get() = Color.HSVToColor(floatArrayOf(hue, saturation, value))

    fun setColor(color: Int, notify: Boolean = false) {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hue = hsv[0].coerceIn(0f, 360f)
        saturation = hsv[1].coerceIn(0f, 1f)
        value = hsv[2].coerceIn(0f, 1f)
        invalidate()
        if (notify) onColorChanged?.invoke(selectedColor)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = dp(320)
        val desiredHeight = dp(250)
        val width = resolveSize(desiredWidth, widthMeasureSpec)
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        calculateRects()
        drawSaturationValue(canvas)
        drawValueSlider(canvas)
        drawMarkers(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeZone = zoneFor(event.x, event.y)
                if (activeZone == Zone.None) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromTouch(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (activeZone != Zone.None) {
                    updateFromTouch(event.x, event.y)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeZone = Zone.None
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return true
    }

    private fun calculateRects() {
        val pad = dp(8).toFloat()
        val gap = dp(18).toFloat()
        val sliderWidth = dp(44).toFloat()
        val availableWidth = width - paddingLeft - paddingRight - pad * 2
        val availableHeight = height - paddingTop - paddingBottom - pad * 2
        val squareSize = max(1f, minOf(availableWidth - sliderWidth - gap, availableHeight))
        val left = paddingLeft + pad
        val top = paddingTop + pad
        svRect.set(left, top, left + squareSize, top + squareSize)
        valueRect.set(svRect.right + gap, top, svRect.right + gap + sliderWidth, top + squareSize)
    }

    private fun drawSaturationValue(canvas: Canvas) {
        val bitmap = getSvBitmap(svRect.width().toInt().coerceAtLeast(1), svRect.height().toInt().coerceAtLeast(1))
        canvas.drawBitmap(bitmap, null, svRect, null)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1).toFloat()
        paint.color = Color.argb(90, 0, 0, 0)
        canvas.drawRoundRect(svRect, dp(4).toFloat(), dp(4).toFloat(), paint)
    }

    private fun getSvBitmap(w: Int, h: Int): Bitmap {
        val existing = svBitmap
        if (existing != null && existing.width == w && existing.height == h) return existing
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val s = 1f - y / (h - 1).toFloat().coerceAtLeast(1f)
            for (x in 0 until w) {
                val hValue = 360f * x / (w - 1).toFloat().coerceAtLeast(1f)
                // Keep the hue/saturation plane vivid at full brightness. The side
                // slider is the only control that darkens/deepens the selected color.
                pixels[y * w + x] = Color.HSVToColor(floatArrayOf(hValue, s, 1f))
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        svBitmap = bitmap
        return bitmap
    }

    private fun drawValueSlider(canvas: Canvas) {
        val bright = Color.HSVToColor(floatArrayOf(hue, saturation, 1f))
        // Paint is reused after drawing semi-transparent borders. Reset alpha/color
        // before shader fills or the value slider top renders muddy instead of
        // matching the selected full-bright color.
        paint.alpha = 255
        paint.color = Color.WHITE
        paint.shader = LinearGradient(0f, valueRect.top, 0f, valueRect.bottom, bright, Color.BLACK, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(valueRect, dp(4).toFloat(), dp(4).toFloat(), paint)
        paint.shader = null
        paint.alpha = 255
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1).toFloat()
        paint.color = Color.argb(90, 0, 0, 0)
        canvas.drawRoundRect(valueRect, dp(4).toFloat(), dp(4).toFloat(), paint)
    }

    private fun drawMarkers(canvas: Canvas) {
        markerPaint.style = Paint.Style.STROKE
        markerPaint.strokeWidth = dp(3).toFloat()
        markerPaint.color = Color.WHITE
        val sx = svRect.left + (hue / 360f) * svRect.width()
        val sy = svRect.top + (1f - saturation) * svRect.height()
        canvas.drawCircle(sx, sy, dp(10).toFloat(), markerPaint)
        markerPaint.strokeWidth = dp(1.5f).toFloat()
        markerPaint.color = Color.argb(180, 0, 0, 0)
        canvas.drawCircle(sx, sy, dp(12).toFloat(), markerPaint)

        val vy = valueRect.top + (1f - value) * valueRect.height()
        markerPaint.strokeWidth = dp(4).toFloat()
        markerPaint.color = Color.WHITE
        canvas.drawRoundRect(RectF(valueRect.left - dp(5), vy - dp(7), valueRect.right + dp(5), vy + dp(7)), dp(3).toFloat(), dp(3).toFloat(), markerPaint)
        markerPaint.strokeWidth = dp(1).toFloat()
        markerPaint.color = Color.argb(170, 0, 0, 0)
        canvas.drawRoundRect(RectF(valueRect.left - dp(6), vy - dp(8), valueRect.right + dp(6), vy + dp(8)), dp(3).toFloat(), dp(3).toFloat(), markerPaint)
    }

    private fun zoneFor(x: Float, y: Float): Zone = when {
        svRect.contains(x, y) -> Zone.SaturationValue
        valueRect.contains(x, y) -> Zone.Value
        else -> Zone.None
    }

    private fun updateFromTouch(x: Float, y: Float) {
        when (activeZone) {
            Zone.SaturationValue -> {
                hue = (360f * (x - svRect.left) / svRect.width()).coerceIn(0f, 360f)
                saturation = (1f - (y - svRect.top) / svRect.height()).coerceIn(0f, 1f)
            }
            Zone.Value -> value = (1f - (y - valueRect.top) / valueRect.height()).coerceIn(0f, 1f)
            Zone.None -> Unit
        }
        invalidate()
        onColorChanged?.invoke(selectedColor)
    }

    fun setHue(newHue: Float, notify: Boolean = true) {
        hue = newHue.coerceIn(0f, 360f)
        invalidate()
        if (notify) onColorChanged?.invoke(selectedColor)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private enum class Zone { None, SaturationValue, Value }
}
