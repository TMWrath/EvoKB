package com.tmwrath.evokb

import android.app.Activity
import android.content.Context
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets

/** The themed borderless ripple used by the Setup nav-bar back arrow, for matching icon buttons. */
fun Context.borderlessRipple(): Drawable? {
    val tv = TypedValue()
    theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
    return if (tv.resourceId != 0) getDrawable(tv.resourceId) else null
}

fun Activity.applySystemBarPadding(rootId: Int, applyTop: Boolean = true, applyBottom: Boolean = false) {
    val root = findViewById<View>(rootId) ?: return
    val baseLeft = root.paddingLeft
    val baseTop = root.paddingTop
    val baseRight = root.paddingRight
    val baseBottom = root.paddingBottom
    root.setOnApplyWindowInsetsListener { view, insets: WindowInsets ->
        @Suppress("DEPRECATION")
        val statusTop = if (applyTop) insets.systemWindowInsetTop else 0
        @Suppress("DEPRECATION")
        val navBottom = if (applyBottom) insets.systemWindowInsetBottom else 0
        view.setPadding(baseLeft, baseTop + statusTop, baseRight, baseBottom + navBottom)
        insets
    }
    root.requestApplyInsets()
}
