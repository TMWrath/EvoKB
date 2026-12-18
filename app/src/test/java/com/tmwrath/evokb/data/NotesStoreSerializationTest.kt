package com.tmwrath.evokb.data

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for NotesStore's deterministic serialization core ([NotesStore.parseNotes] +
 * [NotesStore.fitAndSerialize]). The Context-bound load/save wrappers add only
 * SharedPreferences plumbing and the recovery-key snapshot around these functions.
 */
class NotesStoreSerializationTest {

    private fun note(
        id: String,
        title: String = "title-$id",
        body: String = "body-$id",
        modifiedAt: Long = 1_000L
    ) = NotesStore.Note(id = id, title = title, body = body, createdAt = modifiedAt, modifiedAt = modifiedAt)

    // --- normal save/load round-trip ---

    @Test
    fun roundTrip_preservesAllFields() {
        val notes = listOf(
            note("a", title = "Groceries", body = "milk\neggs", modifiedAt = 3L),
            note("b", title = "", body = "body only", modifiedAt = 2L),
            note("c", title = "unicode ✓ \"quotes\"", body = "line1\nline2", modifiedAt = 1L)
        )
        val (kept, json) = NotesStore.fitAndSerialize(notes)
        assertEquals(notes, kept)
        assertEquals(notes, NotesStore.parseNotes(json))
    }

    @Test
    fun emptyList_serializesToEmptyArray() {
        val (kept, json) = NotesStore.fitAndSerialize(emptyList())
        assertTrue(kept.isEmpty())
        assertEquals("[]", json)
        assertTrue(NotesStore.parseNotes("[]").isEmpty())
    }

    @Test
    fun serialization_isDeterministic() {
        val notes = listOf(note("a", modifiedAt = 2L), note("b", modifiedAt = 1L))
        assertEquals(NotesStore.fitAndSerialize(notes), NotesStore.fitAndSerialize(notes))
    }

    @Test
    fun output_isSortedNewestFirst() {
        val notes = listOf(note("old", modifiedAt = 1L), note("new", modifiedAt = 9L), note("mid", modifiedAt = 5L))
        val (kept, _) = NotesStore.fitAndSerialize(notes)
        assertEquals(listOf("new", "mid", "old"), kept.map { it.id })
    }

    // --- corrupt data (load()'s recovery path relies on parseNotes throwing) ---

    @Test
    fun corruptJson_throwsInsteadOfReturningPartialData() {
        assertThrows(JSONException::class.java) { NotesStore.parseNotes("{not json at all") }
        assertThrows(JSONException::class.java) { NotesStore.parseNotes("") }
        assertThrows(JSONException::class.java) { NotesStore.parseNotes("{\"a\":1}") } // object, not array
    }

    @Test
    fun malformedEntries_areSkippedNotFatal() {
        val json = """[
            {"id":"good","title":"keep me","body":"x","createdAt":1,"modifiedAt":1},
            {"title":"no id","body":"skip"},
            {"id":"blank","title":"","body":"","createdAt":1,"modifiedAt":1},
            "not an object",
            42
        ]"""
        val parsed = NotesStore.parseNotes(json)
        assertEquals(listOf("good"), parsed.map { it.id })
    }

    @Test
    fun missingTimestamps_defaultSafely() {
        val parsed = NotesStore.parseNotes("""[{"id":"a","title":"t","body":"b"}]""")
        assertEquals(0L, parsed.single().createdAt)
        assertEquals(0L, parsed.single().modifiedAt)
    }

    // --- size trimming: newest notes kept, never a silent full wipe ---

    @Test
    fun overBudget_keepsNewestThatFit_dropsOldest() {
        // Each note is ~120 chars serialized; budget fits roughly two of them.
        val notes = listOf(
            note("newest", body = "x".repeat(50), modifiedAt = 3L),
            note("middle", body = "y".repeat(50), modifiedAt = 2L),
            note("oldest", body = "z".repeat(50), modifiedAt = 1L)
        )
        val (all, _) = NotesStore.fitAndSerialize(notes)
        assertEquals(3, all.size)
        val budget = NotesStore.fitAndSerialize(notes.take(2)).second.length
        val (kept, json) = NotesStore.fitAndSerialize(notes, maxChars = budget)
        assertEquals(listOf("newest", "middle"), kept.map { it.id })
        assertTrue(json.length <= budget)
        assertEquals(kept, NotesStore.parseNotes(json))
    }

    @Test
    fun overBudget_neverWritesEmptyArrayWhenOneNoteFits() {
        val big = note("big", body = "b".repeat(500), modifiedAt = 2L)
        val bigger = note("bigger", body = "c".repeat(500), modifiedAt = 3L)
        val oneNoteSize = NotesStore.fitAndSerialize(listOf(bigger)).second.length
        val (kept, json) = NotesStore.fitAndSerialize(listOf(big, bigger), maxChars = oneNoteSize)
        assertEquals(listOf("bigger"), kept.map { it.id })
        assertTrue(json != "[]")
    }

    @Test
    fun keptListAlwaysMatchesSerializedJson() {
        val notes = (1..20).map { note("n$it", body = "b".repeat(100), modifiedAt = it.toLong()) }
        for (budget in listOf(2, 150, 800, 2_000, 100_000)) {
            val (kept, json) = NotesStore.fitAndSerialize(notes, maxChars = budget)
            assertEquals("budget=$budget", kept, NotesStore.parseNotes(json))
            assertTrue("budget=$budget", json.length <= maxOf(budget, 2))
        }
    }

    @Test
    fun maxNotesCap_enforced() {
        val notes = (1..600).map { note("n$it", modifiedAt = it.toLong()) }
        val (kept, _) = NotesStore.fitAndSerialize(notes)
        assertEquals(500, kept.size)
        assertEquals("n600", kept.first().id) // newest survive the cap
    }

    @Test
    fun oversizeFields_areCappedOnSerializeAndParse() {
        val (kept, json) = NotesStore.fitAndSerialize(
            listOf(note("a", title = "t".repeat(5_000), body = "b".repeat(200_000)))
        )
        assertEquals(NotesStore.MAX_TITLE_LENGTH, kept.single().title.length)
        assertEquals(NotesStore.MAX_BODY_LENGTH, kept.single().body.length)
        assertEquals(kept, NotesStore.parseNotes(json))
    }
}
