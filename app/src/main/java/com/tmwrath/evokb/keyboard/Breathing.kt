package com.tmwrath.evokb.keyboard

/** One smooth pulse for the entire board. Compute once per frame, not per key. */
internal object Breathing {
    fun periodMs(speed: Int) = 6000L - (speed.coerceIn(1, 10) - 1) * 530L

    fun level(elapsedMs: Long, speed: Int): Float {
        val period = periodMs(speed)
        return (0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * (elapsedMs % period) / period)).toFloat()
    }
}
