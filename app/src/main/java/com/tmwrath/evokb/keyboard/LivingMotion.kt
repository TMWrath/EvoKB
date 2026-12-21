package com.tmwrath.evokb.keyboard

import kotlin.math.sin
import kotlin.math.sqrt

/** One scratch sample per view. Inputs and offsets in dp, never hit-test coordinates. */
internal class LivingMotion {
    companion object { const val LIFETIME = 940L }
    var x = 0f; private set
    var y = 0f; private set
    var light = 0f; private set

    fun begin(ms: Long, cx: Float, cy: Float) {
        val t = ms * .001
        // Spatial phase keeps neighbors together. No shared timer reset between frequencies.
        val swell = sin(t * 1.48 - cx * .012 + cy * .009)
        val undertow = sin(t * .93 + cx * .006 + cy * .016)
        x = (.51 * undertow + .24 * sin(t * 1.71 + cy * .012)).toFloat()
        y = (.91 * swell + .34 * undertow).toFloat()
        light = 0f
    }

    fun touch(dx: Float, dy: Float, age: Long) {
        val squared = dx*dx + dy*dy
        if (age <= 0 || age >= LIFETIME || squared >= 132f*132f) return
        val distance = sqrt(squared)
        val u = (age - distance * 2.35f) / 625f
        if (u <= 0f || u >= 1f) return
        val reach = 1f - distance / 132f
        val fade = 1f - u
        val pulse = (9f * u * fade * fade * fade * reach * reach).coerceIn(0f,1f)
        // Saturate overlapping presses instead of accumulating a hard flash.
        val extra = (1f-light) * pulse
        light += extra
        x += extra * dx * .035f
        y += extra * (dy * .035f + 1.1f)
    }
}
