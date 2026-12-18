package com.tmwrath.evokb.keyboard

/**
 * Pure decision for whether the optional arrow row should actually be shown, given the
 * saved preference and the live runtime state. Kept free of Android types so it can be
 * unit-tested and reused by [KeyboardView] without duplicating the truth table.
 */
object ArrowRowPolicy {

    /**
     * @param showArrowRow   the user's saved "Show Arrow Keys" preference (never mutated by this).
     * @param isLandscape    true when the IME is in real landscape orientation.
     * @param sideDockActive true when a Side Dock landscape mode is active.
     *
     * The row is suppressed only in *standard* landscape — landscape with the Side Dock
     * inactive — so the keyboard is less vertically squished. Portrait and every Side Dock
     * landscape mode keep the row exactly as the saved preference dictates.
     */
    fun isVisible(showArrowRow: Boolean, isLandscape: Boolean, sideDockActive: Boolean): Boolean =
        showArrowRow && !(isLandscape && !sideDockActive)
}
