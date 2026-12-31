package com.tmwrath.evokb

import android.view.ViewGroup
import android.widget.*
import androidx.core.view.descendants
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainerScreenTest {
    @Test fun onePromptAndOnlyRelevantActions() {
        val controller = Robolectric.buildActivity(RhotacismTrainerActivity::class.java).setup()
        val root = controller.get().findViewById<ViewGroup>(android.R.id.content)
        fun visible() = root.descendants.filterIsInstance<TextView>().filter { it.isShown }.toList()
        fun texts() = visible().map { it.text.toString() }
        assertTrue(texts().containsAll(listOf("reading", "Record", "Skip", "More options")))
        assertFalse(visible().any { it is EditText })
        assertFalse(texts().any { it.contains("Delete") || it.contains("Save & next") })
        listOf("writing", "arithmetic", "Reading, writing and arithmetic.",
            "I'm reading a book.", "I'm writing a letter.", "Let's practice arithmetic.",
            "reading", "writing", "arithmetic", "room", "worm").forEach { expected ->
            visible().single { it.text.toString()=="Skip" }.performClick()
            assertTrue(expected, expected in texts())
        }
        visible().single { it.text.toString()=="More options" }.performClick()
        assertTrue("Saved recordings" in texts())
        controller.pause().stop().destroy()
    }
}
