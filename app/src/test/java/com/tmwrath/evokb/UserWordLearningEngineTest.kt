package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserWordLearningEngineTest {
    @Test
    fun ranksFrequentlyTypedWordsAboveDictionaryOrder() {
        var learned = emptyMap<String, Int>()
        repeat(3) { learned = UserWordLearningEngine.recordWord(learned, "customword") }
        repeat(1) { learned = UserWordLearningEngine.recordWord(learned, "customer") }

        val suggestions = UserWordLearningEngine.suggestionsFor("cus", learned, limit = 3)

        assertEquals(listOf("customword", "customer"), suggestions)
    }

    @Test
    fun serializesAndRestoresLearnedCounts() {
        val learned = mapOf("customword" to 4, "customer" to 2)
        val restored = UserWordLearningEngine.decode(UserWordLearningEngine.encode(learned))

        assertEquals(4, restored["customword"])
        assertEquals(2, restored["customer"])
    }

    @Test
    fun learnedWordCanAutocorrectOneLetterMiss() {
        val learned = mapOf("customword" to 4)

        assertEquals("customword", UserWordLearningEngine.autocorrectCandidate("customworf", learned))
    }

    @Test
    fun learnedAutocorrectRequiresRepeatedUse() {
        val learned = mapOf("customword" to 1)

        assertNull(UserWordLearningEngine.autocorrectCandidate("customworf", learned))
    }

    @Test
    fun oneAccidentalUseDoesNotProtectAMisspellingFromProofreading() {
        val learned = mapOf("speling" to 1, "Tyler" to 4)

        assertEquals(setOf("tyler"), UserWordLearningEngine.protectedWords(learned))
    }

    @Test
    fun doesNotAutocorrectAlreadyLearnedWord() {
        val learned = mapOf("their" to 5, "there" to 5)

        assertNull(UserWordLearningEngine.autocorrectCandidate("their", learned))
    }
}
