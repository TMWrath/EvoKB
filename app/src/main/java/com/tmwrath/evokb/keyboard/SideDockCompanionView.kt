package com.tmwrath.evokb.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * A non-focusable editor-shaped companion for landscape Side Dock mode.
 *
 * It mirrors a bounded window of the real editor through the IME's InputConnection;
 * it never becomes an input target itself, avoiding recursive IME focus. The panel
 * intentionally covers the host app under the otherwise-transparent half of the IME,
 * giving the user a stable, readable writing surface where Android cannot provide a
 * true horizontal IME inset.
 */
class SideDockCompanionView(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density + 0.5f).toInt()

    private val iconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    private val appNameView = TextView(context).apply {
        text = "Current app"
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val statusView = TextView(context).apply {
        text = "LIVE MIRROR"
        textSize = 10f
        letterSpacing = 0.12f
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }
    val editorView: TextView = TextView(context).apply {
        textSize = 18f
        gravity = Gravity.TOP or Gravity.START
        setTextIsSelectable(true)
        isFocusable = false
        isFocusableInTouchMode = false
        isCursorVisible = false
        setLineSpacing(dp(3).toFloat(), 1.08f)
        setPadding(dp(18), dp(16), dp(18), dp(20))
        hint = "Start typing…"
    }
    private val contextTextView = TextView(context).apply {
        textSize = 14f
        gravity = Gravity.TOP or Gravity.START
        setTextIsSelectable(true)
        isFocusable = false
        setLineSpacing(dp(2).toFloat(), 1.05f)
        setPadding(dp(16), dp(13), dp(16), dp(13))
        hint = "Visible app context will appear here"
    }
    private val contextScroll = ScrollView(context).apply {
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(contextTextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val editorScroll = ScrollView(context).apply {
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(editorView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    init {
        orientation = VERTICAL
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setPadding(dp(14), dp(14), dp(14), dp(14))

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            addView(iconView, LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })
            addView(appNameView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(statusView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        addView(contextScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.42f).apply {
            bottomMargin = dp(10)
        })
        addView(editorScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.58f))
        applyColors(Color.rgb(18, 19, 23), Color.rgb(29, 31, 37), Color.WHITE, Color.rgb(139, 233, 196))
    }

    fun setApp(icon: Drawable?, label: CharSequence?) {
        iconView.setImageDrawable(icon)
        iconView.visibility = if (icon == null) View.GONE else View.VISIBLE
        appNameView.text = label?.takeIf { it.isNotBlank() } ?: "Current app"
    }

    fun setAppContextText(value: CharSequence?) {
        contextTextView.text = value?.takeIf { it.isNotBlank() } ?: ""
        contextTextView.hint = "Visible app context will appear here"
    }

    fun setMirrorText(value: CharSequence, protected: Boolean = false) {
        editorView.text = value
        editorView.hint = if (protected) "Protected field" else "Start typing…"
        statusView.text = if (protected) "PROTECTED" else "LIVE MIRROR"
        editorScroll.post { editorScroll.fullScroll(View.FOCUS_DOWN) }
    }

    fun applyColors(surface: Int, card: Int, text: Int, accent: Int) {
        setBackgroundColor(surface)
        appNameView.setTextColor(text)
        statusView.setTextColor(accent)
        editorView.setTextColor(text)
        editorView.setHintTextColor((text and 0x00FFFFFF) or 0x66000000)
        contextTextView.setTextColor((text and 0x00FFFFFF) or 0xCC000000.toInt())
        contextTextView.setHintTextColor((text and 0x00FFFFFF) or 0x66000000)
        (getChildAt(0) as? View)?.background = rounded(card, 16, accent, 1)
        contextScroll.background = rounded(card, 16, accent, 1)
        contextTextView.background = null
        editorScroll.background = rounded(card, 18, accent, 1)
    }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int, strokeDp: Int) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            setStroke(dp(strokeDp), (strokeColor and 0x00FFFFFF) or 0x44000000)
        }
}
