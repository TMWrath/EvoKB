package com.tmwrath.evokb

import android.view.View
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-mdpi")
class AboutLicensesTest {
    @Test fun openAndCloseLocalDocuments() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val app = host.get()
        fun view(id: Int) = app.findViewById<TextView>(id)
        app.findViewById<View>(R.id.tab_about).performClick()
        assertTrue(view(R.id.about_version).isShown)
        for (id in listOf(R.id.check_updates, R.id.btn_open_feature_guide, R.id.btn_supporter_action)) {
            assertTrue(view(id).hasOnClickListeners())
        }
        for ((button, body, expected) in listOf(
            Triple(R.id.about_notice, R.id.about_notice_body, "not an official Cactus Compute package"),
            Triple(R.id.about_apache, R.id.about_apache_body, "END OF TERMS AND CONDITIONS"),
            Triple(R.id.about_font, R.id.about_font_body, "SIL OPEN FONT LICENSE"),
            Triple(R.id.about_unicode, R.id.about_unicode_body, "UNICODE LICENSE"),
            Triple(R.id.about_scowl, R.id.about_scowl_body, "Kevin Atkinson"),
            Triple(R.id.about_credits, R.id.about_credits_body, "Mike")
        )) {
            assertFalse(view(body).isShown)
            view(button).performClick()
            assertTrue(view(body).isShown)
            assertTrue(view(body).text.contains(expected, ignoreCase = true))
            view(button).performClick()
            assertFalse(view(body).isShown)
        }
        host.pause().stop().destroy()
    }
}
