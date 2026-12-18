package com.tmwrath.evokb.keyboard

import android.content.Context
import android.view.View
import android.view.ViewGroup

/**
 * IME root container that switches between the standard bottom keyboard and the
 * Experimental landscape Side Dock.
 *
 * Standard mode: a transparent wrap-content pass-through — the child (the existing
 * mirror+keyboard wrapper) is measured exactly as it was when it was the IME root,
 * so portrait and standard-landscape behavior are unchanged.
 *
 * Dock mode: the host consumes the full width and height the IME frame offers and
 * lays the child out as a panel of [dockWidthFraction] width, anchored to the bottom
 * of the chosen screen edge. Everything outside the child stays transparent; the IME
 * service reports only the child's rect as touchable (see DriftKeyIME.onComputeInsets),
 * so the host app remains visible and usable beside the panel where Android permits.
 */
class SideDockHostView(context: Context) : ViewGroup(context) {
    companion object {
        const val DOCK_NONE = 0
        const val DOCK_RIGHT = 1
        const val DOCK_LEFT = 2
        // Absolute floor for the panel so a small width percentage on a narrow window
        // can never produce an untypable sliver.
        private const val MIN_PANEL_WIDTH_DP = 220f
    }

    var dockMode: Int = DOCK_NONE
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var dockWidthFraction: Float = 0.52f
        set(value) {
            val clamped = value.coerceIn(0.30f, 0.70f)
            if (field == clamped) return
            field = clamped
            requestLayout()
        }

    val dockActive: Boolean
        get() = dockMode != DOCK_NONE

    /** Child 0 is the existing mirror+keyboard wrapper; child 1 is the dock companion. */
    private val keyboardChild: View?
        get() = if (childCount > 0) getChildAt(0) else null
    private val companionChild: View?
        get() = if (childCount > 1) getChildAt(1) else null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val keyboard = keyboardChild
        val companion = companionChild
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (keyboard == null) {
            setMeasuredDimension(w, 0)
            return
        }
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        if (!dockActive || heightMode == MeasureSpec.UNSPECIFIED) {
            companion?.visibility = View.GONE
            keyboard.measure(widthMeasureSpec, heightMeasureSpec)
            setMeasuredDimension(w, keyboard.measuredHeight)
            return
        }

        companion?.visibility = View.VISIBLE
        val offeredH = MeasureSpec.getSize(heightMeasureSpec)
        val minPanelPx = MIN_PANEL_WIDTH_DP * resources.displayMetrics.density
        val panelW = (w * dockWidthFraction).coerceAtLeast(minPanelPx).coerceAtMost(w.toFloat()).toInt()
        val companionW = (w - panelW).coerceAtLeast(0)
        keyboard.measure(
            MeasureSpec.makeMeasureSpec(panelW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(offeredH, MeasureSpec.EXACTLY)
        )
        companion?.measure(
            MeasureSpec.makeMeasureSpec(companionW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(offeredH, MeasureSpec.EXACTLY)
        )
        setMeasuredDimension(w, offeredH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val keyboard = keyboardChild ?: return
        val companion = companionChild
        val w = r - l
        val h = b - t
        val keyboardW = keyboard.measuredWidth
        if (!dockActive) {
            keyboard.layout(0, 0, keyboardW, keyboard.measuredHeight)
            return
        }
        if (dockMode == DOCK_LEFT) {
            keyboard.layout(0, 0, keyboardW, h)
            companion?.layout(keyboardW, 0, w, h)
        } else {
            companion?.layout(0, 0, w - keyboardW, h)
            keyboard.layout(w - keyboardW, 0, w, h)
        }
    }
}
