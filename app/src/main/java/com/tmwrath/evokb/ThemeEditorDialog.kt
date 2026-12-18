package com.tmwrath.evokb

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.*
import kotlin.math.roundToInt

// The activity palette doesn't traverse separate windows. Keep title, scrollable
// content and fixed actions together on one opaque surface, even over photos.
internal fun editorDialog(host: Activity, p: SettingsPalette, title: String, body: View,
                          confirm: Int, applyDraft: () -> Unit): Dialog {
    val metrics = host.resources.displayMetrics
    fun dp(n: Int) = (n * metrics.density).roundToInt()
    fun shape(fill: Int, edge: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1),edge)
    }
    val dialog = Dialog(host)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val panel = LinearLayout(host).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16),dp(16),dp(16),dp(12))
    }
    panel.addView(TextView(host).apply {
        text = title
        textSize = 18f
        setTextColor(p.ink)
        setTypeface(typeface,Typeface.BOLD)
        setPadding(0,0,0,dp(14))
    })
    SettingsChrome().apply(body,p)
    fun style(field: TextView, primary: Boolean = false) {
        field.backgroundTintList = null
        field.background = RippleDrawable(ColorStateList.valueOf(p.edge),
            shape(p.control,if (primary) p.accent else p.edge,14),null)
        field.setTextColor(if (primary) p.accent else p.ink)
        field.setPadding(dp(10),dp(6),dp(10),dp(6))
        field.minimumHeight = dp(46)
        field.minWidth = 0
        field.elevation = 0f
        field.stateListAnimator = null
        if (field is Button) {
            field.isAllCaps = false
            field.textSize = 14f
            field.setTypeface(field.typeface,Typeface.BOLD)
        }
    }
    fun controls(v: View) {
        when (v) {
            is Button, is EditText -> style(v as TextView)
            is ViewGroup -> for (i in 0 until v.childCount) controls(v.getChildAt(i))
        }
    }
    controls(body)
    panel.addView(ScrollView(host).apply { addView(body) },LinearLayout.LayoutParams(-1,-2,1f))
    val footer = LinearLayout(host).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0,dp(12),0,0)
    }
    fun action(label: Int, primary: Boolean) {
        val button = Button(host).apply {
            id = if (primary) android.R.id.button1 else android.R.id.button2
            setText(label)
            style(this,primary)
            setOnClickListener {
                if (primary) applyDraft()
                dialog.dismiss()
            }
        }
        footer.addView(button,LinearLayout.LayoutParams(0,-2,if (primary) 1.55f else 1f).apply {
            if (primary) marginStart = dp(10)
        })
    }
    action(android.R.string.cancel,false)
    action(confirm,true)
    panel.addView(footer)
    dialog.setContentView(panel)
    dialog.window?.apply {
        setBackgroundDrawable(shape(p.drawer,p.edge,22))
        setLayout(minOf(metrics.widthPixels-dp(24),dp(540)),ViewGroup.LayoutParams.WRAP_CONTENT)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setDimAmount(.52f)
    }
    return dialog
}
