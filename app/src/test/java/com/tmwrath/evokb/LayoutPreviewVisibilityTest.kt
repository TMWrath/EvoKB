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
@Config(sdk = [35], qualifiers = "w410dp-mdpi")
class LayoutPreviewVisibilityTest {
    @Test fun blockEditorHelpFollowsPreviewAcrossTabsAndReopen() {
        fun open() = Robolectric.buildActivity(MainActivity::class.java).setup()
        var host = open()
        fun view(id: Int) = host.get().findViewById<View>(id)
        fun checkPreview(shown: Boolean) {
            val expected = if (shown) View.VISIBLE else View.GONE
            assertEquals(expected, view(R.id.preview_container).visibility)
            val section = view(R.id.section_layout)
            assertEquals(View.VISIBLE, section.visibility)
            assertEquals(expected, view(R.id.layout_block_editor_title).visibility)
            assertEquals(expected, view(R.id.layout_block_editor_desc).visibility)
            val toggle = view(R.id.toggle_keyboard_preview) as TextView
            assertEquals(View.VISIBLE, toggle.visibility)
            assertEquals(host.get().getString(if (shown) R.string.hide_keyboard_preview else R.string.show_keyboard_preview), toggle.text.toString())
            for (tab in listOf(R.id.btn_layout_tab_size,R.id.btn_layout_tab_blocks,R.id.btn_layout_tab_buttons)) {
                assertTrue(view(tab).isShown)
            }
        }
        view(R.id.tab_layout).performClick()
        checkPreview(true)
        view(R.id.toggle_keyboard_preview).performClick()
        checkPreview(false)
        view(R.id.tab_input).performClick()
        view(R.id.tab_layout).performClick()
        checkPreview(false)
        host.pause().stop().destroy()
        host = open()
        view(R.id.tab_layout).performClick()
        checkPreview(false)
        view(R.id.toggle_keyboard_preview).performClick()
        checkPreview(true)
        host.pause().stop().destroy()
    }
}
