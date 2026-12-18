package com.tmwrath.evokb.keyboard

import com.tmwrath.evokb.KeyboardPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parity contract for Enter/Backspace buttons drawn inside panels (emoji, scrollable
 * symbols, writer, action bar): they share the main keyboard's hold-to-repeat arming,
 * release suppression, and double-tap delete-word rules via these helpers.
 */
class PanelKeyDispatchTest {

    // KeyboardView key codes are const vals, so referencing them here stays a pure JVM
    // test; these assertions pin the sentinels the panel dispatch contract depends on.
    @Test
    fun specialKeySentinelsMatchMainKeyboard() {
        assertEquals('\b', KeyboardView.KEY_BACKSPACE)
        assertEquals('\n', KeyboardView.KEY_ENTER)
    }

    @Test
    fun armsRepeatOnlyForBackspaceWithHoldDeleteEnabled() {
        assertTrue(PanelKeyDispatch.shouldArmBackspaceRepeat(KeyboardView.KEY_BACKSPACE, holdDeleteEnabled = true))
        assertFalse(PanelKeyDispatch.shouldArmBackspaceRepeat(KeyboardView.KEY_BACKSPACE, holdDeleteEnabled = false))
    }

    @Test
    fun neverArmsRepeatForOtherKeys() {
        assertFalse(PanelKeyDispatch.shouldArmBackspaceRepeat(KeyboardView.KEY_ENTER, holdDeleteEnabled = true))
        assertFalse(PanelKeyDispatch.shouldArmBackspaceRepeat(' ', holdDeleteEnabled = true))
        assertFalse(PanelKeyDispatch.shouldArmBackspaceRepeat(null, holdDeleteEnabled = true))
    }

    @Test
    fun suppressesReleaseTapOnlyWhenBackspaceRepeatAlreadyFired() {
        assertTrue(PanelKeyDispatch.shouldSuppressTapAfterRepeat(KeyboardView.KEY_BACKSPACE, repeatAlreadyFired = true))
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterRepeat(KeyboardView.KEY_BACKSPACE, repeatAlreadyFired = false))
    }

    @Test
    fun neverSuppressesReleaseForOtherKeys() {
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterRepeat(KeyboardView.KEY_ENTER, repeatAlreadyFired = true))
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterRepeat(null, repeatAlreadyFired = true))
    }

    @Test
    fun armsEnterLongPressForEveryEnabledBehavior() {
        assertTrue(PanelKeyDispatch.shouldArmEnterLongPress(KeyboardView.KEY_ENTER, KeyboardPrefs.ENTER_LONG_PRESS_NEWLINE))
        assertTrue(PanelKeyDispatch.shouldArmEnterLongPress(KeyboardView.KEY_ENTER, KeyboardPrefs.ENTER_LONG_PRESS_SEND))
    }

    @Test
    fun neverArmsEnterLongPressWhenOverrideDisabled() {
        assertFalse(PanelKeyDispatch.shouldArmEnterLongPress(KeyboardView.KEY_ENTER, KeyboardPrefs.ENTER_LONG_PRESS_OFF))
    }

    @Test
    fun neverArmsEnterLongPressForOtherKeys() {
        assertFalse(PanelKeyDispatch.shouldArmEnterLongPress(KeyboardView.KEY_BACKSPACE, KeyboardPrefs.ENTER_LONG_PRESS_NEWLINE))
        assertFalse(PanelKeyDispatch.shouldArmEnterLongPress(' ', KeyboardPrefs.ENTER_LONG_PRESS_SEND))
        assertFalse(PanelKeyDispatch.shouldArmEnterLongPress(null, KeyboardPrefs.ENTER_LONG_PRESS_NEWLINE))
    }

    @Test
    fun suppressesEnterReleaseOnlyWhenLongPressAlreadyFired() {
        assertTrue(PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(KeyboardView.KEY_ENTER, enterLongPressFired = true))
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(KeyboardView.KEY_ENTER, enterLongPressFired = false))
    }

    @Test
    fun neverSuppressesEnterReleaseForOtherKeys() {
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(KeyboardView.KEY_BACKSPACE, enterLongPressFired = true))
        assertFalse(PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(null, enterLongPressFired = true))
    }

    @Test
    fun secondBackspaceTapInsideWindowIsDeleteWord() {
        assertTrue(PanelKeyDispatch.isDeleteWordDoubleTap(doubleTapEnabled = true, nowMs = 1000L, lastDeleteTapMs = 900L))
        assertTrue(
            PanelKeyDispatch.isDeleteWordDoubleTap(
                doubleTapEnabled = true,
                nowMs = 1000L + PanelKeyDispatch.DOUBLE_TAP_DELETE_WORD_MS,
                lastDeleteTapMs = 1000L
            )
        )
    }

    @Test
    fun slowSecondTapIsSingleDelete() {
        assertFalse(
            PanelKeyDispatch.isDeleteWordDoubleTap(
                doubleTapEnabled = true,
                nowMs = 1001L + PanelKeyDispatch.DOUBLE_TAP_DELETE_WORD_MS,
                lastDeleteTapMs = 1000L
            )
        )
    }

    @Test
    fun disabledPrefNeverUpgradesToDeleteWord() {
        assertFalse(PanelKeyDispatch.isDeleteWordDoubleTap(doubleTapEnabled = false, nowMs = 1000L, lastDeleteTapMs = 900L))
    }

    @Test
    fun firstEverTapIsSingleDelete() {
        // lastDeleteTapMs == 0 is the unset sentinel; a first tap must never delete a word.
        assertFalse(PanelKeyDispatch.isDeleteWordDoubleTap(doubleTapEnabled = true, nowMs = 100L, lastDeleteTapMs = 0L))
    }
}
