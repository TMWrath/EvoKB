package com.tmwrath.evokb.keyboard

import android.graphics.*

/** Keep touch recognition untouched. Draw a bounded set of age bands from the outside in. */
internal class PenumbraTrail {
    private val samples = FloatArray(4 * 192)
    private val time = LongArray(192)
    private var first = 0
    private var count = 0
    private val paths = Array(12) { Path() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    companion object {
        internal val radii = floatArrayOf(22f, 17f, 13f, 10f, 7f, 5f, 3f, 1.5f, 0f)
        internal val powers = intArrayOf(5, 10, 16, 23, 37, 49, 71, 96, 246)
    }

    fun clear() { first = 0; count = 0 }

    fun stroke(x: Float, y: Float, ex: Float, ey: Float, now: Long) {
        if (x == ex && y == ey) return
        val slot = (first + count) % time.size
        if (count == time.size) first = (first + 1) % time.size else count++
        val i = slot * 4
        samples[i] = x; samples[i+1] = y; samples[i+2] = ex; samples[i+3] = ey
        time[slot] = now
    }

    fun draw(canvas: Canvas, now: Long, density: Float, width: Float, opacity: Int): Boolean {
        while (count > 0 && now - time[first] >= 420L) {
            first = (first + 1) % time.size
            count--
        }
        if (count == 0) return false
        for (p in paths) p.rewind()
        var prev = -1
        var band = -1
        for (n in 0 until count) {
            val slot = (first + n) % time.size
            val age = ((now - time[slot]) / 35L).toInt().coerceIn(0, paths.lastIndex)
            val p = paths[age]
            val i = slot * 4
            if (band != age || samples[prev+2] != samples[i] || samples[prev+3] != samples[i+1])
                p.moveTo(samples[i], samples[i+1])
            p.lineTo(samples[i+2], samples[i+3])
            prev = i; band = age
        }
        for (layer in radii.indices) {
            paint.color = if (layer == radii.lastIndex) Color.BLACK else Color.WHITE
            for (age in paths.lastIndex downTo 0) {
                if (paths[age].isEmpty) continue
                val t = 1f - age / 12f
                val fade = t * t * (3f - 2f * t)
                paint.alpha = (powers[layer] * fade * opacity / 255f).toInt()
                paint.strokeWidth = (width * .72f + radii[layer] * density) * (.35f + .65f * t)
                canvas.drawPath(paths[age], paint)
            }
        }
        return true
    }
}
