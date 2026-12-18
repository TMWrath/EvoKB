package com.tmwrath.evokb

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.ui.DkUi
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.setPadding

/**
 * A small note editor that floats above the keyboard. It is a non-focusable [PopupWindow]
 * so it never steals the input connection from the host app: the keyboard keeps typing as
 * normal, and the IME feeds each resolved keystroke into this popup's draft buffer via
 * [append] / [backspace] / [newline]. The text is rendered into plain TextViews (not an
 * EditText) precisely to avoid the IME-vs-EditText conflict.
 *
 * Tap the title or body area to choose which field the keys feed; a caret marks the active
 * field. Save commits the draft; the × / Cancel discards it.
 *
 * When [themeColors] is provided (keyboard theming active), the card, fields and buttons are
 * painted from the shared panel tokens so the popup matches the Emoji/Clipboard/Notes panels;
 * when null, the static DkUi look is kept unchanged.
 */
class NoteComposerPopup(
    private val context: Context,
    private val anchor: View,
    private val onSave: (title: String, body: String) -> Unit,
    private val onCancel: () -> Unit,
    private val themeColors: KeyboardView.PanelThemeColors? = null
) {
    private val title = StringBuilder()
    private val body = StringBuilder()
    private var activeTitle = true

    // The popup stays non-focusable. A tap selects a local buffer, not an Android editor.
    private inner class DraftField(val forTitle: Boolean) : TextView(this@NoteComposerPopup.context) {
        var offset = 0
        private val caretPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private var touchOffset: Int? = null
        init {
            isClickable = true
            isFocusable = false
            hint = if (forTitle) "Title" else "Note…"
            setHintTextColor(themeColors?.secondaryText ?: DkUi.TEXT_SECONDARY)
            setOnClickListener {
                activeTitle = forTitle
                offset = (touchOffset ?: offset).coerceIn(0, text.length)
                render()
            }
        }
        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { isPressed = true; return true }
                android.view.MotionEvent.ACTION_CANCEL -> isPressed = false
                android.view.MotionEvent.ACTION_UP -> {
                    isPressed = false
                    if (event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) {
                        touchOffset = getOffsetForPosition(event.x, event.y).coerceIn(0, text.length)
                        performClick()
                        touchOffset = null
                    }
                }
            }
            return true
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            if (activeTitle != forTitle) return
            val lines = layout ?: return
            val pos = offset.coerceIn(0, lines.text.length)
            val line = lines.getLineForOffset(pos)
            val x = totalPaddingLeft + lines.getPrimaryHorizontal(pos)
            caretPaint.color = currentTextColor
            caretPaint.strokeWidth = 2f * resources.displayMetrics.density
            canvas.drawLine(x, (totalPaddingTop + lines.getLineTop(line)).toFloat(), x,
                (totalPaddingTop + lines.getLineBottom(line)).toFloat(), caretPaint)
        }
        fun revealCursor() {
            val lines = layout ?: return
            val line = lines.getLineForOffset(offset.coerceIn(0, lines.text.length))
            requestRectangleOnScreen(android.graphics.Rect(0, totalPaddingTop + lines.getLineTop(line),
                width, totalPaddingTop + lines.getLineBottom(line)), true)
        }
    }
    private val titleView: DraftField
    private val bodyView: DraftField
    private val bodyScroll: ScrollView
    private val popup: PopupWindow

    val isShowing: Boolean get() = popup.isShowing

    init {
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        val tc = themeColors

        // Themed replacements for the static dk_* drawables, preserving their corner radii
        // and 1dp hairline stroke (stroke = the panel text color at the drawables' alphas).
        fun stroke(on: Int, alpha: Int) = (on and 0x00FFFFFF) or (alpha shl 24)
        fun rounded(fill: Int, radiusDp: Float, strokeColor: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * density
            setStroke(dp(1f), strokeColor)
        }
        // Buttons: GradientDrawable drops dk_button_*'s built-in 18/12dp padding and press
        // feedback, so restore both here (pressed = fill nudged toward its text color).
        fun buttonBg(fill: Int, on: Int): Drawable = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                rounded(blend(fill, on, 0.14f), 16f, stroke(on, 0x20))
            )
            addState(intArrayOf(), rounded(fill, 16f, stroke(on, 0x20)))
        }
        fun Button.applyTheme(fill: Int, on: Int) {
            background = buttonBg(fill, on)
            setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (tc != null) background = rounded(tc.surface, 22f, stroke(tc.onSurface, 0x24))
            else setBackgroundResource(R.drawable.dk_card_modern)
            setPadding(dp(14f))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "New note"
            setTextColor(tc?.onSurface ?: DkUi.TEXT_PRIMARY)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Button(context).apply {
            text = "×"
            isAllCaps = false
            textSize = 18f
            setTextColor(tc?.onAction ?: DkUi.TEXT_PRIMARY)
            if (tc != null) applyTheme(tc.action, tc.onAction)
            else setBackgroundResource(R.drawable.dk_button_secondary)
            minWidth = dp(44f)
            setOnClickListener { cancel() }
        })
        card.addView(header)

        titleView = DraftField(true).apply {
            setTextColor(tc?.onInner ?: DkUi.TEXT_PRIMARY)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            if (tc != null) background = rounded(tc.inner, 18f, stroke(tc.onInner, 0x18))
            else setBackgroundResource(R.drawable.dk_card_inner)
            setPadding(dp(10f))
            minHeight = dp(48f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(10f), 0, 0) }
        }
        card.addView(titleView)

        bodyView = DraftField(false).apply {
            setPadding(dp(10f))
            setTextColor(tc?.onInner ?: DkUi.TEXT_PRIMARY)
            textSize = 15f
            gravity = Gravity.TOP or Gravity.START
        }
        bodyScroll = ScrollView(context).apply {
            if (tc != null) background = rounded(tc.inner, 18f, stroke(tc.onInner, 0x18))
            else setBackgroundResource(R.drawable.dk_card_inner)
            isFillViewport = true
            addView(bodyView, FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(110f)
            ).apply { setMargins(0, dp(8f), 0, 0) }
        }
        card.addView(bodyScroll)

        card.addView(Button(context).apply {
            text = "Save note"
            isAllCaps = false
            setTextColor(tc?.onAction ?: DkUi.TEXT_PRIMARY)
            if (tc != null) applyTheme(tc.action, tc.onAction)
            else setBackgroundResource(R.drawable.dk_button_primary)
            setOnClickListener { saveAndClose() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(10f), 0, 0) }
        })

        val wrapper = FrameLayout(context).apply {
            setPadding(dp(8f), 0, dp(8f), 0)
            addView(card)
        }

        popup = PopupWindow(
            wrapper,
            anchor.width.takeIf { it > 0 } ?: ViewGroupMatchParent,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            isFocusable = false
            isOutsideTouchable = false
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
        }
    }

    fun show() {
        render()
        // Float just above the keyboard: bottom-anchored, lifted by the keyboard's height.
        popup.showAtLocation(anchor, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, anchor.height)
    }

    fun dismiss() {
        if (popup.isShowing) popup.dismiss()
    }

    // ---- keystroke routing (called by the IME) ----

    private fun activeField() = if (activeTitle) titleView else bodyView
    private fun active() = if (activeTitle) title else body

    fun append(ch: Char) = appendString(ch.toString())
    fun space() = append(' ')
    fun appendString(s: String) {
        val field = activeField()
        active().insert(field.offset, s)
        field.offset += s.length
        render()
    }

    fun backspace() {
        val field = activeField()
        if (field.offset == 0) return
        val buffer = active()
        val start = android.text.TextUtils.getOffsetBefore(buffer, field.offset)
        buffer.delete(start, field.offset)
        field.offset = start
        render()
    }

    fun newline() {
        if (!activeTitle) return append('\n')
        activeTitle = false
        render()
    }

    private fun saveAndClose() {
        onSave(title.toString(), body.toString())
        dismiss()
    }

    private fun cancel() {
        onCancel()
        dismiss()
    }

    private fun render() {
        if (!title.contentEquals(titleView.text)) titleView.text = title.toString()
        if (!body.contentEquals(bodyView.text)) bodyView.text = body.toString()
        titleView.alpha = if (activeTitle) 1f else 0.85f
        bodyScroll.alpha = if (activeTitle) 0.85f else 1f
        titleView.invalidate()
        bodyView.invalidate()
        if (!activeTitle) bodyScroll.post { if (!activeTitle) bodyView.revealCursor() }
    }

    private companion object {
        const val ViewGroupMatchParent = LinearLayout.LayoutParams.MATCH_PARENT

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
