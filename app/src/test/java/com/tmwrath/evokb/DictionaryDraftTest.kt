package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behavior of the dictionary composer's draft buffer: what the IME's keystroke routing
 * (DriftKeyIME.handleDictionaryComposerKey and the suggestion/emoji append paths) feeds in,
 * what the card renders, and what Save hands to UserPhraseStore. This replaced the earlier
 * source-convention placement test when the composer moved from a PopupWindow (never visible
 * on device) to a card hosted inside the IME's input view.
 */
class DictionaryDraftTest {

    @Test
    fun `empty draft renders hint with caret and reports empty`() {
        val draft = DictionaryDraft()
        assertTrue(draft.isEmpty)
        assertEquals("Word or phrase…▏", draft.displayText())
        assertEquals("", draft.trimmed())
    }

    @Test
    fun `typed characters and suggestion strings render with trailing caret`() {
        val draft = DictionaryDraft()
        draft.append('h')
        draft.append('i')
        draft.space()
        draft.append("there")
        assertEquals("hi there▏", draft.displayText())
        assertEquals("hi there", draft.trimmed())
    }

    @Test
    fun `backspace removes last character and is a no-op when empty`() {
        val draft = DictionaryDraft()
        draft.backspace() // must not throw on empty
        draft.append("ab")
        draft.backspace()
        assertEquals("a▏", draft.displayText())
        draft.backspace()
        assertTrue(draft.isEmpty)
        assertEquals("Word or phrase…▏", draft.displayText())
    }

    @Test
    fun `save trims surrounding whitespace and newlines but keeps inner spaces`() {
        val draft = DictionaryDraft()
        draft.space()
        draft.append("EvoKB rules")
        draft.newline()
        draft.space()
        assertEquals("EvoKB rules", draft.trimmed())
    }

    @Test
    fun `whitespace-only draft trims to blank so save can be rejected`() {
        val draft = DictionaryDraft()
        draft.space()
        draft.newline()
        assertEquals("", draft.trimmed())
    }
}
