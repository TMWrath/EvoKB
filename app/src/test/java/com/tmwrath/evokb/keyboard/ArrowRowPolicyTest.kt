package com.tmwrath.evokb.keyboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrowRowPolicyTest {

    // ---- Preference off: never shown, regardless of orientation/dock. ----

    @Test
    fun prefOffHiddenEverywhere() {
        assertFalse(ArrowRowPolicy.isVisible(showArrowRow = false, isLandscape = false, sideDockActive = false))
        assertFalse(ArrowRowPolicy.isVisible(showArrowRow = false, isLandscape = true, sideDockActive = false))
        assertFalse(ArrowRowPolicy.isVisible(showArrowRow = false, isLandscape = true, sideDockActive = true))
        assertFalse(ArrowRowPolicy.isVisible(showArrowRow = false, isLandscape = false, sideDockActive = true))
    }

    // ---- Preference on: shown except in standard landscape. ----

    @Test
    fun portraitAlwaysShownWhenEnabled() {
        // Portrait: the saved preference is honored whether or not a dock flag lingers.
        assertTrue(ArrowRowPolicy.isVisible(showArrowRow = true, isLandscape = false, sideDockActive = false))
        assertTrue(ArrowRowPolicy.isVisible(showArrowRow = true, isLandscape = false, sideDockActive = true))
    }

    @Test
    fun standardLandscapeSuppressesRow() {
        // Standard landscape (no Side Dock): the only case that hides an enabled row.
        assertFalse(ArrowRowPolicy.isVisible(showArrowRow = true, isLandscape = true, sideDockActive = false))
    }

    @Test
    fun sideDockLandscapeKeepsRow() {
        // Side Dock landscape modes are unaffected and keep the row per the saved preference.
        assertTrue(ArrowRowPolicy.isVisible(showArrowRow = true, isLandscape = true, sideDockActive = true))
    }
}
