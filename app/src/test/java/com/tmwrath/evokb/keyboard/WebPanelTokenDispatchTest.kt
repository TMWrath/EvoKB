package com.tmwrath.evokb.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Web Panel tokens must reach the editor through the IME's literal-string commit path
 * (the same one emoji and terminal text use), not through a second dispatch route and not
 * as a stream of synthetic character keys — a multi-character token like "www." cannot be
 * expressed as a Char.
 */
class WebPanelTokenDispatchTest {

    private class RecordingKeyListener : KeyboardView.KeyListener {
        val committedText = mutableListOf<String>()
        val committedKeys = mutableListOf<Char>()

        override fun onKey(key: Char): Boolean {
            committedKeys += key
            return true
        }

        override fun onEmojiSelected(emoji: String) {
            committedText += emoji
        }
    }

    @Test
    fun everyTokenCommitsAsLiteralTextInOrder() {
        val listener = RecordingKeyListener()
        WebPanelPolicy.TOKENS.forEach { listener.onTextToken(it) }
        assertEquals(WebPanelPolicy.TOKENS, listener.committedText)
        assertTrue("tokens must not be re-dispatched as single key presses", listener.committedKeys.isEmpty())
    }

    @Test
    fun multiCharacterTokensSurviveIntact() {
        val listener = RecordingKeyListener()
        listener.onTextToken("www.")
        listener.onTextToken("://")
        listener.onTextToken(".com")
        assertEquals(listOf("www.", "://", ".com"), listener.committedText)
    }

    @Test
    fun anOverridingListenerStillSeesTokensSeparatelyIfItWants() {
        // The default implementation delegates to onEmojiSelected, but the hook exists so
        // the IME can special-case tokens later without touching the panel.
        val listener = object : KeyboardView.KeyListener {
            val tokens = mutableListOf<String>()
            val emoji = mutableListOf<String>()
            override fun onKey(key: Char) = true
            override fun onEmojiSelected(emoji: String) {
                this.emoji += emoji
            }

            override fun onTextToken(token: String) {
                tokens += token
            }
        }
        listener.onTextToken(".org")
        assertEquals(listOf(".org"), listener.tokens)
        assertTrue(listener.emoji.isEmpty())
    }
}
