package com.tmwrath.evokb

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.ui.DkUi
import androidx.core.view.setPadding

/**
 * Dictionary-entry composer card shown directly above the keys, INSIDE the IME's own input
 * view: [show] inserts the card into the mirror+keyboard wrapper just above the keyboard, so
 * the IME window simply grows and the card renders in the same window as the keyboard itself.
 *
 * This is deliberately NOT a PopupWindow. Two on-device rounds proved a PopupWindow shown
 * from this IME never becomes visible on Tyler's device — first with the exact
 * NoteComposerPopup configuration (APK 897d858a…), then again with the cursor-lens
 * isClippingEnabled=false + elevation convention (APK 8999fbae…) — while views hosted in the
 * input view (mirror strip, panels) always render. Hosting the card in-window removes the
 * whole class of IME-attached-window failures instead of betting on a third flag combination.
 *
 * The interaction contract matches [NoteComposerPopup]: the card never steals the input
 * connection — the IME feeds resolved keystrokes into the draft via [append] / [backspace] /
 * [newline], and the text renders in a plain TextView, not an EditText. Save/Cancel are real
 * buttons inside the IME window, so they receive touches like any key.
 */
class DictionaryComposerPopup(
    private val context: Context,
    private val host: LinearLayout,
    private val keyboard: View,
    private val themeColors: KeyboardView.PanelThemeColors?,
    private val onSave: (String) -> Unit,
    private val onCancel: () -> Unit
) {
    private val draft = DictionaryDraft()
    private val valueView: TextView
    private val cardWrapper: FrameLayout
    val isShowing get() = cardWrapper.parent != null

    init {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).toInt()
        val tc = themeColors
        fun stroke(on: Int, alpha: Int) = (on and 0x00FFFFFF) or (alpha shl 24)
        fun rounded(fill: Int, radiusDp: Float, strokeColor: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * d
            setStroke(dp(1f), strokeColor)
        }
        // GradientDrawable drops dk_button_*'s built-in padding and press feedback, so
        // restore both here (pressed = fill nudged toward its text color).
        fun buttonBg(fill: Int, on: Int): Drawable = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                rounded(blend(fill, on, 0.14f), 16f, stroke(on, 0x20))
            )
            addState(intArrayOf(), rounded(fill, 16f, stroke(on, 0x20)))
        }
        fun Button.theme(fill: Int, on: Int, fallbackRes: Int) {
            setTextColor(on)
            isAllCaps = false
            if (tc != null) {
                background = buttonBg(fill, on)
                setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
            } else {
                setBackgroundResource(fallbackRes)
            }
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // The static DkUi fallback drawables keep the field visually distinct from the
            // card when theming is off; flat DkUi.SURFACE-on-SURFACE was invisible.
            if (tc != null) background = rounded(tc.surface, 22f, stroke(tc.onSurface, 0x24))
            else setBackgroundResource(R.drawable.dk_card_modern)
            setPadding(dp(14f))
        }
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(context).apply {
            text = "Add to dictionary"; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(tc?.onSurface ?: DkUi.TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(Button(context).apply {
            text = "×"; textSize = 18f; minWidth = dp(44f)
            theme(tc?.action ?: DkUi.SURFACE, tc?.onAction ?: DkUi.TEXT_PRIMARY, R.drawable.dk_button_secondary)
            setOnClickListener { cancel() }
        })
        card.addView(header)
        valueView = TextView(context).apply {
            textSize = 17f; setTextColor(tc?.onInner ?: DkUi.TEXT_PRIMARY); setPadding(dp(10f))
            // Growth cap: entries are ≤80 chars (~3 wrapped lines); without a cap a runaway
            // draft would keep growing the IME window and squeeze the keys (dock mode
            // especially, where the window height is fixed and the keyboard takes the rest).
            maxLines = 4
            if (tc != null) background = rounded(tc.inner, 18f, stroke(tc.onInner, 0x18))
            else setBackgroundResource(R.drawable.dk_card_inner)
            setOnClickListener { render() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) }
        }
        card.addView(valueView)
        card.addView(Button(context).apply {
            text = "Save word or phrase"
            theme(tc?.action ?: DkUi.SURFACE, tc?.onAction ?: DkUi.TEXT_PRIMARY, R.drawable.dk_button_primary)
            setOnClickListener { saveAndClose() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) }
        })
        // Bottom padding keeps a small gap between the card and the top of the keys.
        cardWrapper = FrameLayout(context).apply { setPadding(dp(8f), dp(4f), dp(8f), dp(6f)); addView(card) }
    }

    fun show() {
        render()
        if (cardWrapper.parent != null) return
        // Insert directly above the keyboard child so the card sits between the mirror
        // strip (if visible) and the keys; the wrap-content IME window grows to fit it.
        val index = host.indexOfChild(keyboard).takeIf { it >= 0 } ?: host.childCount
        host.addView(
            cardWrapper,
            index,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        android.util.Log.d(
            "EvoKBDictionary",
            "composer card attached index=$index hostChildren=${host.childCount} showing=$isShowing"
        )
    }

    fun dismiss() { (cardWrapper.parent as? ViewGroup)?.removeView(cardWrapper) }
    fun append(ch: Char) { draft.append(ch); render() }
    fun appendString(s: String) { draft.append(s); render() }
    fun space() { draft.space(); render() }
    fun backspace() { draft.backspace(); render() }
    fun newline() { draft.newline(); render() }
    private fun render() { valueView.text = draft.displayText() }
    private fun saveAndClose() { onSave(draft.trimmed()); dismiss() }
    private fun cancel() { onCancel(); dismiss() }

    private companion object {
        fun blend(from: Int, to: Int, amount: Float): Int {
            val f = amount.coerceIn(0f, 1f)
            fun ch(a: Int, b: Int) = (a + (b - a) * f).toInt()
            return Color.argb(
                255,
                ch(Color.red(from), Color.red(to)),
                ch(Color.green(from), Color.green(to)),
                ch(Color.blue(from), Color.blue(to))
            )
        }
    }
}
