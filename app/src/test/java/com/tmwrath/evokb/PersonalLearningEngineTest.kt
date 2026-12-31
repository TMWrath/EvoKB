package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalLearningEngineTest {

    @Test fun rejectionExpiresAndConfirmationRestoresThePair() {
        val rejected = PersonalLearningEngine.recordRejection(empty, "teh", "the")
        val confirmed = PersonalLearningEngine.recordCandidate(rejected, "teh", "the")
        assertFalse(PersonalLearningEngine.isRejected(confirmed, "teh", "the"))
        assertFalse(PersonalLearningEngine.isRejected(PersonalLearningEngine.decode("r:teh:the"), "teh", "the"))
        assertFalse(PersonalLearningEngine.isRejected(PersonalLearningEngine.decode("r:teh:the:1"), "teh", "the"))
    }

    private val empty = PersonalLearningEngine.LearningData()

    @Test
    fun suggestionAppearsOnlyAfterThreshold() {
        var data = empty
        repeat(PersonalLearningEngine.SUGGEST_THRESHOLD - 1) {
            data = PersonalLearningEngine.recordCandidate(data, "teh", "the")
        }
        assertNull("should not suggest before threshold", PersonalLearningEngine.suggestionFor(data, "teh"))
        data = PersonalLearningEngine.recordCandidate(data, "teh", "the")
        assertEquals("the", PersonalLearningEngine.suggestionFor(data, "teh"))
    }

    @Test
    fun noSuggestionWhenOriginalEqualsReplacementNormalized() {
        // "hte" vs "the" are different — but "the" vs "the" should be dropped
        var data = empty
        repeat(10) { data = PersonalLearningEngine.recordCandidate(data, "the", "the") }
        assertNull(PersonalLearningEngine.suggestionFor(data, "the"))
    }

    @Test
    fun noSuggestionForWordTooShort() {
        var data = empty
        // "a" is length 1 — below minimum, should be silently dropped
        repeat(10) { data = PersonalLearningEngine.recordCandidate(data, "a", "an") }
        assertNull(PersonalLearningEngine.suggestionFor(data, "a"))
    }

    @Test
    fun rejectionBlocksExactNormalizedPair() {
        var data = empty
        data = PersonalLearningEngine.recordRejection(data, "jow", "how")
        assertTrue(PersonalLearningEngine.isRejected(data, "jow", "how"))
    }

    @Test
    fun rejectionDoesNotBlockDifferentReplacement() {
        var data = empty
        data = PersonalLearningEngine.recordRejection(data, "jow", "how")
        assertFalse(PersonalLearningEngine.isRejected(data, "jow", "jaw"))
    }

    @Test
    fun rejectionDoesNotBlockDifferentOriginal() {
        var data = empty
        data = PersonalLearningEngine.recordRejection(data, "jow", "how")
        assertFalse(PersonalLearningEngine.isRejected(data, "tow", "how"))
    }

    @Test
    fun roundTripPreservesRejections() {
        var data = empty
        data = PersonalLearningEngine.recordRejection(data, "jow", "how")
        data = PersonalLearningEngine.recordRejection(data, "vreak", "break")
        val decoded = PersonalLearningEngine.decode(PersonalLearningEngine.encode(data))
        assertTrue(PersonalLearningEngine.isRejected(decoded, "jow", "how"))
        assertTrue(PersonalLearningEngine.isRejected(decoded, "vreak", "break"))
        assertFalse(PersonalLearningEngine.isRejected(decoded, "jow", "jaw"))
    }

    @Test
    fun roundTripPreservesSuggestionCounts() {
        var data = empty
        repeat(5) { data = PersonalLearningEngine.recordCandidate(data, "teh", "the") }
        val decoded = PersonalLearningEngine.decode(PersonalLearningEngine.encode(data))
        assertEquals("the", PersonalLearningEngine.suggestionFor(decoded, "teh"))
    }

    @Test
    fun decodeHandlesCorruptLines() {
        // Mix of garbage, invalid count, and one valid pending entry
        val corrupt = "garbage\n\np:a:b:notanumber\np:ok:fine:4\nr:\n"
        val data = PersonalLearningEngine.decode(corrupt)
        assertNotNull(data)
        // "ok" -> "fine" with count 4 >= threshold — should survive
        assertEquals("fine", PersonalLearningEngine.suggestionFor(data, "ok"))
    }

    @Test
    fun wordsAreSimilarAcceptsNearTypos() {
        assertTrue(PersonalLearningEngine.wordsAreSimilar("teh", "the"))
        assertTrue(PersonalLearningEngine.wordsAreSimilar("recieve", "receive"))
        assertTrue(PersonalLearningEngine.wordsAreSimilar("hte", "the"))
    }

    @Test
    fun wordsAreSimilarRejectsUnrelatedWords() {
        assertFalse(PersonalLearningEngine.wordsAreSimilar("abcdef", "abczxy"))
        assertFalse(PersonalLearningEngine.wordsAreSimilar("hello", "world"))
        assertFalse(PersonalLearningEngine.wordsAreSimilar("keyboard", "language"))
    }

    @Test
    fun wordsAreSimilarHandlesEmptyInput() {
        assertFalse(PersonalLearningEngine.wordsAreSimilar("", "the"))
        assertFalse(PersonalLearningEngine.wordsAreSimilar("the", ""))
    }

    @Test
    fun normalizationAppliedOnRecordAndLookup() {
        var data = empty
        // Record with mixed case
        repeat(5) { data = PersonalLearningEngine.recordCandidate(data, "Teh", "The") }
        // Lookup also normalizes — "Teh" normalizes to "teh", "The" to "the"
        assertEquals("the", PersonalLearningEngine.suggestionFor(data, "TEH"))
        assertEquals("the", PersonalLearningEngine.suggestionFor(data, "teh"))
    }

    @Test
    fun highestCountReplacementIsPreferred() {
        var data = empty
        repeat(5) { data = PersonalLearningEngine.recordCandidate(data, "teh", "the") }
        repeat(3) { data = PersonalLearningEngine.recordCandidate(data, "teh", "ten") }
        // "the" has count 5, "ten" has count 3 — both >= threshold, "the" wins
        assertEquals("the", PersonalLearningEngine.suggestionFor(data, "teh"))
    }
}
