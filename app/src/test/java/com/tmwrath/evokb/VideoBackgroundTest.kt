package com.tmwrath.evokb

import android.widget.Button
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class VideoBackgroundTest {
    @Test fun beastAndRestore() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        fun button(name: String): Button {
            val a = host.get()
            val id = a.resources.getIdentifier(name, "id", a.packageName)
            assertNotEquals("Missing $name", 0, id)
            return a.findViewById(id)
        }
        fun source() = KeyboardThemeStore.exportJson(host.get()).optString("keyboardVideo", "")
        assertEquals("", source())
        button("btn_beast_video").performClick()
        val row = host.get().findViewById<android.view.View>(R.id.penumbra_row)
        row.performClick()
        host.recreate()
        assertEquals("beast", source())
        assertTrue(host.get().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.sw_theme_penumbra_key_effect).isChecked)
        assertEquals("penumbra_keys", KeyboardThemeStore.exportJson(host.get()).getString("keyEffect"))
        assertTrue(button("btn_pick_video").isEnabled)
        button("btn_stop_video").performClick()
        assertEquals("", source())
        host.pause().stop().destroy()
    }
}
