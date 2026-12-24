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
class PenumbraTrailTest {
    @Test fun penumbraIsOneTapExclusiveAndPortable() {
        val app = RuntimeEnvironment.getApplication()
        KeyboardPrefs.setGestureTypingEnabled(app, false)
        KeyboardPrefs.setGestureTrailEnabled(app, false)
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val id = app.resources.getIdentifier("sw_penumbra_trail", "id", app.packageName)
        assertTrue("Missing Penumbra trail switch", id != 0)
        fun toggle(key: Int) = host.get().findViewById<SwitchCompat>(key)
        assertTrue(toggle(id).isEnabled)
        toggle(id).performClick()
        assertTrue(toggle(R.id.sw_gesture_typing).isChecked && toggle(R.id.sw_gesture_trail_enabled).isChecked)
        val saved = KeyboardPrefs.exportLayoutJson(app)
        assertTrue(saved.getBoolean("penumbraTrail"))
        host.recreate()
        assertTrue(toggle(id).isChecked)
        toggle(R.id.sw_glitch_trail).performClick()
        assertFalse(toggle(id).isChecked)
        toggle(id).performClick()
        assertFalse(toggle(R.id.sw_glitch_trail).isChecked)
        toggle(R.id.sw_fire_trail).performClick()
        assertFalse(toggle(id).isChecked)
        toggle(id).performClick()
        assertFalse(toggle(R.id.sw_fire_trail).isChecked)
        toggle(id).performClick()
        assertFalse(KeyboardPrefs.exportLayoutJson(app).getBoolean("penumbraTrail"))
        KeyboardPrefs.importLayoutJson(app, saved)
        assertTrue(KeyboardPrefs.exportLayoutJson(app).getBoolean("penumbraTrail"))
        saved.remove("penumbraTrail")
        KeyboardPrefs.importLayoutJson(app, saved)
        assertFalse(KeyboardPrefs.exportLayoutJson(app).getBoolean("penumbraTrail"))
        host.pause().stop().destroy()
    }
}