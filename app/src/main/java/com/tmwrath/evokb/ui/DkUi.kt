package com.tmwrath.evokb.ui

import android.graphics.Color

/**
 * Single source of truth for **app-screen chrome** colors (settings, Notes, editors, training
 * screens). Mirrors `res/values/colors.xml` (`dk_*`) so code-built UI matches the XML-themed core
 * app instead of drifting into a separate palette. Keep these in sync with colors.xml.
 *
 * NOTE: this is for app UI only — the keyboard's own rendering and per-theme color math
 * (KeyboardView, PresetCatalog, theme previews) intentionally compute their own colors and must
 * not be routed through here.
 */
object DkUi {
    val BACKGROUND = Color.parseColor("#FF030303")   // dk_background
    val SURFACE = Color.parseColor("#FF101010")      // dk_surface
    val RAISED = Color.parseColor("#FF191919")       // dk_primary (raised surface)
    val ACCENT = Color.parseColor("#FF7DD3FC")       // dk_accent (ice blue)
    val ACCENT_SOFT = Color.parseColor("#CC7DD3FC")  // accent, translucent
    val TEXT_PRIMARY = Color.parseColor("#FFFFFFFF")     // dk_text_primary
    val TEXT_SECONDARY = Color.parseColor("#FF8F8F8F")   // dk_text_secondary
    val DIVIDER = Color.parseColor("#33FFFFFF")          // dk_divider
    val KEY_NORMAL = Color.parseColor("#FF171717")       // key_normal (for keyboard-like training views)
}
