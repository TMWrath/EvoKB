package com.tmwrath.evokb.keyboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.ceil

/** Display samples only. The recognizer keeps the original touch coordinates. */
internal class GlitchTrail {
    companion object {
        const val PINK = 0xFFFF3B6B.toInt()
        const val BEAT_MS = 90L
        private const val CAP = 192
        private const val LIFE = 360L
    }
    private val lines = FloatArray(CAP * 4)
    private val times = LongArray(CAP)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.SQUARE }
    private var end = 0
    private var count = 0

    fun clear() { count = 0 }

    fun stroke(x: Float, y: Float, ex: Float, ey: Float, density: Float, now: Long) {
        val dx = ex - x
        val dy = ey - y
        val pieces = ceil(maxOf(abs(dx), abs(dy)) / (9f * density)).toInt().coerceIn(1, CAP)
        for (n in 0 until pieces) {
            val i = end * 4
            lines[i] = x + dx * n / pieces
            lines[i+1] = y + dy * n / pieces
            lines[i+2] = x + dx * (n+1) / pieces
            lines[i+3] = y + dy * (n+1) / pieces
            times[end] = now
            end = (end + 1) % CAP
            if (count < CAP) count++
        }
    }

    fun draw(canvas: Canvas, now: Long, density: Float, width: Float, color: Int): Boolean {
        while (count > 0 && now - times[(end + CAP - count) % CAP] >= LIFE) count--
        if (count == 0) return false
        val beat = (now / BEAT_MS).toInt()
        val split = (if (beat % 3 == 0) -1f else 1f) * density * (if (beat % 3 == 1) 2.4f else 1.2f)
        // Paint all echoes first so one segment never cuts through its neighbor's core.
        for (layer in 0..1) {
            ink.color = if (layer == 0) PINK else color
            for (n in count downTo 1) {
                val index = (end + CAP - n) % CAP
                val age = (now - times[index]).coerceAtLeast(0L)
                val fade = 1f - (age - BEAT_MS).coerceAtLeast(0L).toFloat() / (LIFE - BEAT_MS)
                val bits = (index * 73 + beat * 31) and 63
                if (age > 180 && bits < 24) continue
                val shear = if (bits < 12) (bits - 6) * density else 0f
                val offset = if (layer == 0) split + shear else -split
                val lift = if (layer == 0) -abs(split) - density else 0f
                val i = index * 4
                ink.strokeWidth = width * (.32f + .68f * fade)
                ink.alpha = (Color.alpha(color) * fade).toInt()
                canvas.drawLine(lines[i]+offset, lines[i+1]+lift, lines[i+2]+offset, lines[i+3]+lift, ink)
                if (bits < 10) {
                    val sx = lines[i] + shear * 2
                    val sy = lines[i+1] + (if (layer == 0) -1 else 1) * (width + density * (bits % 5))
                    ink.strokeWidth = density
                    canvas.drawLine(sx, sy, sx + (3 + bits) * density, sy, ink)
                }
            }
        }
        return true
    }
}
