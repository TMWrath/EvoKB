package com.tmwrath.evokb

import androidx.appcompat.widget.SwitchCompat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class FireSwitchTest {
    @Test fun tapFireFromDisabledAndReopen() {
        val app = RuntimeEnvironment.getApplication()
        KeyboardPrefs.setGestureTypingEnabled(app, false)
        KeyboardPrefs.setGestureTrailEnabled(app, false)
        KeyboardPrefs.setFireTrail(app, false)
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        fun toggle(id: Int) = host.get().findViewById<SwitchCompat>(id)
        val fire = toggle(R.id.sw_fire_trail)
        val trail = toggle(R.id.sw_gesture_trail_enabled)
        val swipe = toggle(R.id.sw_gesture_typing)
        assertTrue("Fire must accept a tap when swipe and trail are off", fire.isEnabled && fire.isClickable)
        fire.performClick()
        assertTrue(fire.isChecked && swipe.isChecked && trail.isChecked)
        assertTrue(KeyboardPrefs.fireTrail(app) && KeyboardPrefs.isGestureTypingEnabled(app) && KeyboardPrefs.isGestureTrailEnabled(app))
        swipe.performClick()
        assertFalse(fire.isChecked || trail.isChecked || KeyboardPrefs.isGestureTypingEnabled(app))
        assertTrue(fire.isEnabled && trail.isEnabled)
        fire.performClick()
        host.recreate()
        assertTrue(toggle(R.id.sw_fire_trail).isChecked)
        toggle(R.id.sw_fire_trail).performClick()
        assertFalse(KeyboardPrefs.fireTrail(app))
        assertTrue(KeyboardPrefs.isGestureTypingEnabled(app) && KeyboardPrefs.isGestureTrailEnabled(app))
        host.pause().stop().destroy()
    }
}
