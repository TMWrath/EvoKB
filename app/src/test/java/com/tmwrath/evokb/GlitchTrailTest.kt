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
class GlitchTrailTest {
    @Test fun glitchIsOneTapExclusiveAndPortable() {
        val app = RuntimeEnvironment.getApplication()
        KeyboardPrefs.setGestureTypingEnabled(app, false)
        KeyboardPrefs.setGestureTrailEnabled(app, false)
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val id = app.resources.getIdentifier("sw_glitch_trail", "id", app.packageName)
        assertTrue("Missing Glitch trail switch", id != 0)
        fun toggle(key: Int) = host.get().findViewById<SwitchCompat>(key)
        assertTrue(toggle(id).isEnabled)
        toggle(id).performClick()
        assertTrue(toggle(R.id.sw_gesture_typing).isChecked && toggle(R.id.sw_gesture_trail_enabled).isChecked)
        val saved = KeyboardPrefs.exportLayoutJson(app)
        assertTrue(saved.getBoolean("glitchTrail"))
        host.recreate()
        assertTrue(toggle(id).isChecked)
        toggle(R.id.sw_fire_trail).performClick()
        assertFalse(toggle(id).isChecked)
        toggle(id).performClick()
        assertFalse(toggle(R.id.sw_fire_trail).isChecked)
        toggle(id).performClick()
        assertFalse(KeyboardPrefs.exportLayoutJson(app).getBoolean("glitchTrail"))
        KeyboardPrefs.importLayoutJson(app, saved)
        assertTrue(KeyboardPrefs.exportLayoutJson(app).getBoolean("glitchTrail"))
        saved.remove("glitchTrail")
        KeyboardPrefs.importLayoutJson(app, saved)
        assertFalse(KeyboardPrefs.exportLayoutJson(app).getBoolean("glitchTrail"))
        host.pause().stop().destroy()
    }
}
