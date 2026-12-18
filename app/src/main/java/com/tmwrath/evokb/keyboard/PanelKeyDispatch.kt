package com.tmwrath.evokb.keyboard

import com.tmwrath.evokb.KeyboardPrefs

/**
 * Shared parity rules for Enter/Backspace buttons drawn inside panels (emoji, scrollable
 * symbols, writer, action bar). A panel's ⌫/↵ must behave exactly like the main keyboard
 * keys: same double-tap delete-word window, same hold-to-repeat arming, same Enter
 * long-press override, release suppression, and the same IME-side routing (enter-behavior pref, composer interception,
 * backspace fallback ladder). Panels get the routing by dispatching through
 * KeyboardView.fireKey; the gating decisions live here so every surface shares one
 * definition and the rules stay unit-testable without a View.
 */
object PanelKeyDispatch {

    /** Window in which a second backspace tap upgrades to delete-last-word. */
    const val DOUBLE_TAP_DELETE_WORD_MS = 220L

    /** True when a press landing on a panel ⌫ should arm the shared hold-to-repeat loop. */
    fun shouldArmBackspaceRepeat(hitKey: Char?, holdDeleteEnabled: Boolean): Boolean =
        hitKey == KeyboardView.KEY_BACKSPACE && holdDeleteEnabled

    /** True when a panel ↵ press should arm the shared main-key Enter long-press override. */
    fun shouldArmEnterLongPress(hitKey: Char?, enterLongPressBehavior: String): Boolean =
        hitKey == KeyboardView.KEY_ENTER && enterLongPressBehavior != KeyboardPrefs.ENTER_LONG_PRESS_OFF

    /**
     * True when the release tap must be swallowed because the hold-to-repeat loop already
     * deleted; without this the release would send one extra backspace after a hold.
     */
    fun shouldSuppressTapAfterRepeat(hitKey: Char?, repeatAlreadyFired: Boolean): Boolean =
        hitKey == KeyboardView.KEY_BACKSPACE && repeatAlreadyFired

    /** True when a panel ↵ release should not also send the normal tap after long-press fired. */
    fun shouldSuppressTapAfterEnterLongPress(hitKey: Char?, enterLongPressFired: Boolean): Boolean =
        hitKey == KeyboardView.KEY_ENTER && enterLongPressFired

    /** Reactive double tap: second backspace tap inside the window deletes the last word. */
    fun isDeleteWordDoubleTap(doubleTapEnabled: Boolean, nowMs: Long, lastDeleteTapMs: Long): Boolean =
        doubleTapEnabled && lastDeleteTapMs != 0L && nowMs - lastDeleteTapMs <= DOUBLE_TAP_DELETE_WORD_MS
}
