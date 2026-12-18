package com.tmwrath.evokb.gesture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.tmwrath.evokb.ui.DkUi
import kotlin.math.hypot

class GestureLabView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    var onCapture: ((GestureTrainingCapture) -> Unit)? = null
    var targetWord: String? = null

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val keyRects = linkedMapOf<Char, RectF>()
    private val points = mutableListOf<GesturePoint>()
    private val rawKeyVisits = mutableListOf<MutableKeyVisit>()
    private var currentRawKey: MutableKeyVisit? = null
    private var startUptime = 0L

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.BACKGROUND }
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.KEY_NORMAL }
    private val keyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.DIVIDER; style = Paint.Style.STROKE; strokeWidth = 1.2f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.TEXT_PRIMARY; textAlign = Paint.Align.CENTER }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.ACCENT; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DkUi.ACCENT_SOFT }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desired = (250f * resources.displayMetrics.density).toInt()
        val h = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> minOf(desired, MeasureSpec.getSize(heightMeasureSpec))
            else -> desired
        }
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildKeys(w.toFloat(), h.toFloat())
    }

    private fun buildKeys(w: Float, h: Float) {
        keyRects.clear()
        val d = resources.displayMetrics.density
        val gap = 4f * d
        val top = 14f * d
        val rowH = ((h - top * 2f) / 3f).coerceAtLeast(48f * d)
        rows.forEachIndexed { rowIndex, row ->
            val keyW = (w - gap * 2f) / 10f
            val rowWidth = keyW * row.length
            val left = (w - rowWidth) / 2f
            val y = top + rowIndex * rowH
            row.forEachIndexed { i, ch ->
                keyRects[ch] = RectF(left + i * keyW + gap, y + gap, left + (i + 1) * keyW - gap, y + rowH - gap)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val d = resources.displayMetrics.density
        textPaint.textSize = 18f * d
        val textOffset = -(textPaint.descent() + textPaint.ascent()) / 2f
        keyRects.forEach { (ch, rect) ->
            canvas.drawRoundRect(rect, 10f * d, 10f * d, keyPaint)
            canvas.drawRoundRect(rect, 10f * d, 10f * d, keyBorderPaint)
            canvas.drawText(ch.toString(), rect.centerX(), rect.centerY() + textOffset, textPaint)
        }
        if (points.size >= 2) {
            trailPaint.strokeWidth = 5f * d
            val path = Path().apply { moveTo(points.first().x, points.first().y) }
            points.drop(1).forEach { path.lineTo(it.x, it.y) }
            canvas.drawPath(path, trailPaint)
            points.forEach { canvas.drawCircle(it.x, it.y, 2.5f * d, dotPaint) }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                points.clear(); rawKeyVisits.clear(); currentRawKey = null
                startUptime = SystemClock.uptimeMillis()
                addPoint(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) addPoint(event.getHistoricalX(i), event.getHistoricalY(i))
                addPoint(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                addPoint(event.x, event.y)
                emitCapture()
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                points.clear(); rawKeyVisits.clear(); currentRawKey = null; invalidate(); return true
            }
        }
        return true
    }

    private fun addPoint(x: Float, y: Float) {
        val ms = (SystemClock.uptimeMillis() - startUptime).coerceAtLeast(0L)
        points += GesturePoint(x, y, ms)
        updateRawKeyVisit(hitKey(x, y), ms)
    }

    private fun emitCapture() {
        if (points.size < 2) return
        val duration = points.last().ms
        currentRawKey?.endMs = duration
        var length = 0f
        for (i in 1 until points.size) length += hypot((points[i].x - points[i-1].x).toDouble(), (points[i].y - points[i-1].y).toDouble()).toFloat()

        val rawVisits = rawKeyVisits
            .filter { it.letter in 'a'..'z' }
            .map { visit -> LetterVisit(visit.letter, visit.startMs, (visit.endMs - visit.startMs).coerceAtLeast(0L)) }
        val rawDwells = linkedMapOf<Char, Long>()
        rawVisits.forEach { if (!rawDwells.containsKey(it.letter)) rawDwells[it.letter] = it.dwellMs }

        val word = targetWord
        val alignedVisits = if (word != null) alignToTarget(word, rawVisits) else rawVisits
        val alignedDwells = linkedMapOf<Char, Long>()
        alignedVisits.forEach { if (!alignedDwells.containsKey(it.letter)) alignedDwells[it.letter] = it.dwellMs }

        onCapture?.invoke(GestureTrainingCapture(
            points = points.toList(),
            lettersVisited = alignedVisits.map { it.letter },
            letterDwells = alignedDwells,
            durationMs = duration,
            trailLengthPx = length,
            letterVisits = alignedVisits,
            rawLetterVisits = rawVisits,
            rawLettersVisited = rawVisits.map { it.letter },
            rawLetterDwells = rawDwells,
            targetWord = word
        ))
    }

    private fun updateRawKeyVisit(ch: Char?, ms: Long) {
        val active = currentRawKey
        if (ch == null) {
            active?.endMs = ms
            currentRawKey = null
            return
        }
        if (active?.letter == ch) {
            active.endMs = ms
            return
        }
        active?.endMs = ms
        val next = MutableKeyVisit(ch, ms, ms)
        rawKeyVisits += next
        currentRawKey = next
    }

    private fun alignToTarget(target: String, rawVisits: List<LetterVisit>): List<LetterVisit> {
        val cleaned = target.lowercase().filter { it in 'a'..'z' }
        if (cleaned.isBlank()) return rawVisits
        var searchFrom = 0
        return cleaned.map { targetLetter ->
            val matchIndex = rawVisits.indexOfFirstFrom(searchFrom) { it.letter == targetLetter }
            if (matchIndex >= 0) {
                searchFrom = matchIndex + 1
                rawVisits[matchIndex]
            } else {
                LetterVisit(targetLetter, -1L, 0L, synthetic = true)
            }
        }
    }

    private inline fun <T> List<T>.indexOfFirstFrom(startIndex: Int, predicate: (T) -> Boolean): Int {
        for (i in startIndex.coerceAtLeast(0) until size) if (predicate(this[i])) return i
        return -1
    }

    private data class MutableKeyVisit(val letter: Char, val startMs: Long, var endMs: Long)


    private fun hitKey(x: Float, y: Float): Char? = keyRects.entries.firstOrNull { it.value.contains(x, y) }?.key
}
