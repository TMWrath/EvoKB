package com.tmwrath.evokb.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Coverage for the "Convert to note" clipboard action. Both entry points (the keyboard
 * panel's long press via `DriftKeyIME.onClipboardItemSaveAsNote` and the settings-app
 * long-press menu) create the note the same way: `NotesStore.add(title = "", body = clip)`.
 * These tests pin that shape — the clip text lands in the body verbatim and survives a
 * store round-trip, and the note lists under the clip's own text rather than "Untitled".
 */
class ClipToNoteConversionTest {

    /** Mirrors the note NotesStore.add() builds for a converted clip. */
    private fun convertedNote(clipText: String) = NotesStore.Note(
        id = "1000-1",
        title = "",
        body = clipText,
        createdAt = 1_000L,
        modifiedAt = 1_000L
    )

    @Test
    fun conversionKeepsClipTextVerbatimThroughAStoreRoundTrip() {
        val note = convertedNote("shipping address: 12 Main St \"apt 3\"")

        val (kept, json) = NotesStore.fitAndSerialize(listOf(note))

        assertEquals(listOf(note), kept)
        assertEquals(listOf(note), NotesStore.parseNotes(json))
        assertEquals("shipping address: 12 Main St \"apt 3\"", NotesStore.parseNotes(json).first().body)
    }

    @Test
    fun convertedNoteListsUnderTheClipTextNotUntitled() {
        assertEquals("wifi password", convertedNote("wifi password").displayTitle())
    }

    @Test
    fun blankTitleIsNotTreatedAsAnEmptyNoteAndDropped() {
        val note = convertedNote("body only clip")

        val (_, json) = NotesStore.fitAndSerialize(listOf(note))

        assertEquals(1, NotesStore.parseNotes(json).size)
    }
}
