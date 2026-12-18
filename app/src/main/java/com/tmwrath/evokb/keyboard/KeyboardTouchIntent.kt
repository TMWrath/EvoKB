package com.tmwrath.evokb.keyboard

import android.view.MotionEvent

/** The key handler has one pressed key and one hold timer. Finish that press before a rollover. */
internal class KeyPointerRouter {
    private var owner = MotionEvent.INVALID_POINTER_ID
    var overlapped = false
        private set

    fun reset() {
        owner = MotionEvent.INVALID_POINTER_ID
        overlapped = false
    }

    inline fun route(action: Int, changedId: Int, rollover: Boolean, send: (Int, Int) -> Unit) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                overlapped = false
                owner = changedId
                send(owner, MotionEvent.ACTION_DOWN)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                overlapped = true
                if (rollover) {
                    if (owner != MotionEvent.INVALID_POINTER_ID) send(owner, MotionEvent.ACTION_UP)
                    owner = changedId
                    send(owner, MotionEvent.ACTION_DOWN)
                }
            }
            MotionEvent.ACTION_MOVE -> if (owner != MotionEvent.INVALID_POINTER_ID) send(owner, action)
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                if (changedId == owner) {
                    send(owner, MotionEvent.ACTION_UP)
                    owner = MotionEvent.INVALID_POINTER_ID
                }
                if (action == MotionEvent.ACTION_UP) reset()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (owner != MotionEvent.INVALID_POINTER_ID) send(owner, action)
                reset()
            }
        }
    }
}

/** Require travel away from DOWN, not the sum of tiny movements around a key junction. */
internal class SwipeIntent(
    private val x: Float,
    private val y: Float,
    private val startLetter: Char,
    keySize: Float,
    touchSlop: Float
) {
    private val radius = maxOf(2f * touchSlop, keySize)
    var active = false
        private set

    fun sample(sampleX: Float, sampleY: Float, letter: Char?) {
        if (active || letter == null || !letter.isLetter() || letter == startLetter) return
        val dx = sampleX - x
        val dy = sampleY - y
        if (dx * dx + dy * dy >= radius * radius) active = true
    }

    fun canCapture(samples: Int, distinctLetters: Int, durationMs: Long, trailPx: Float, density: Float): Boolean =
        active && samples >= 3 && distinctLetters >= 3 && durationMs >= 130L && trailPx >= 120f * density
}
