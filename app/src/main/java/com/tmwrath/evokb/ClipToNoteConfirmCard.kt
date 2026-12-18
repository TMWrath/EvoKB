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
import androidx.core.view.setPadding
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.ui.DkUi

/**
 * "Add to notes?" confirmation shown when a clipboard entry is long-pressed in the keyboard's
 * clipboard panel. It mirrors the settings app's `ClipboardSettingsController.confirmConvertToNote`
 * AlertDialog, but an IME cannot put up an AlertDialog without a host-app window token, so this
 * is the same in-window card [DictionaryComposerPopup] uses: the card is inserted into the
 * mirror+keyboard wrapper directly above the keys, so it renders in the IME's own window.
 *
 * PopupWindows shown from this IME have twice been proven invisible on Tyler's device (see
 * [DictionaryComposerPopup]'s KDoc), so this deliberately does not use one.
 *
 * The card never takes the input connection: it has no text entry, only Cancel / Add to notes.
 */
class ClipToNoteConfirmCard(
    private val context: Context,
    private val host: LinearLayout,
    private val keyboard: View,
    private val themeColors: KeyboardView.PanelThemeColors?,
    private val request: ClipToNoteRequest,
    private val onConfirm: (String) -> Unit,
    private val onCancel: () -> Unit
) {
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
            if (tc != null) background = rounded(tc.surface, 22f, stroke(tc.onSurface, 0x24))
            else setBackgroundResource(R.drawable.dk_card_modern)
            setPadding(dp(14f))
        }
        card.addView(TextView(context).apply {
            text = "Add to notes?"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(tc?.onSurface ?: DkUi.TEXT_PRIMARY)
        })
        card.addView(TextView(context).apply {
            text = "\"${request.preview()}\" will be saved as a new note. The clip stays in your clipboard."
            textSize = 13f
            setTextColor(tc?.secondaryText ?: DkUi.TEXT_SECONDARY)
            // Cap the growth: the IME window wraps this card, and a long clip must not push
            // the keys off-screen (dock mode especially, where the window height is fixed).
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(10f))
            if (tc != null) background = rounded(tc.inner, 18f, stroke(tc.onInner, 0x18))
            else setBackgroundResource(R.drawable.dk_card_inner)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) }
        })
        val buttons = LinearLayout(context).apply {
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) }
        }
        buttons.addView(Button(context).apply {
            text = "Cancel"
            theme(tc?.action ?: DkUi.SURFACE, tc?.onAction ?: DkUi.TEXT_PRIMARY, R.drawable.dk_button_secondary)
            setOnClickListener { cancel() }
        })
        buttons.addView(Button(context).apply {
            text = "Add to notes"
            theme(tc?.action ?: DkUi.SURFACE, tc?.onAction ?: DkUi.TEXT_PRIMARY, R.drawable.dk_button_primary)
            setOnClickListener { confirm() }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8f) }
        })
        card.addView(buttons)
        // Bottom padding keeps a small gap between the card and the top of the keys.
        cardWrapper = FrameLayout(context).apply { setPadding(dp(8f), dp(4f), dp(8f), dp(6f)); addView(card) }
    }

    fun show() {
        if (cardWrapper.parent != null) return
        // Insert directly above the keyboard child so the card sits between the mirror
        // strip (if visible) and the keys; the wrap-content IME window grows to fit it.
        val index = host.indexOfChild(keyboard).takeIf { it >= 0 } ?: host.childCount
        host.addView(
            cardWrapper,
            index,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    fun dismiss() { (cardWrapper.parent as? ViewGroup)?.removeView(cardWrapper) }

    /** Dismissing the card any other way (panel close, IME teardown) must not create a note. */
    fun dismissWithoutSaving() {
        request.cancel()
        dismiss()
    }

    private fun confirm() {
        val body = request.confirm()
        dismiss()
        if (body != null) onConfirm(body) else onCancel()
    }

    private fun cancel() {
        request.cancel()
        dismiss()
        onCancel()
    }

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
