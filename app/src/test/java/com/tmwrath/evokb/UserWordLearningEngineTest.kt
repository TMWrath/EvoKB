package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserWordLearningEngineTest {
    @Test fun repeatedNearMissesAreNotVocabularyAndDecayIsIdempotent() {
        val english = setOf("something", "because", "the")
        for (word in listOf("somthing", "becuase", "thw"))
            assertEquals(true, UserWordLearningEngine.likelyTypo(word, english))
        assertEquals(false, UserWordLearningEngine.likelyTypo("aphelion", english))
        val stats = mapOf("test" to UserWordLearningEngine.Stat(16, 1))
        val once = UserWordLearningEngine.pruneDecay(stats, 61)
        assertEquals(4, once.getValue("test").count)
        assertEquals(once, UserWordLearningEngine.pruneDecay(once, 61))
    }

    @Test fun fourMistakesCannotBecomeProtectedOrTargets() {
        val words = mapOf("speling" to 4)
        assertEquals(emptySet<String>(), UserWordLearningEngine.protectedWords(words))
        assertNull(UserWordLearningEngine.autocorrectCandidate("spelingg", words))
    }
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
        val learned = mapOf("customword" to 8)

        assertEquals("customword", UserWordLearningEngine.autocorrectCandidate("customworf", learned))
    }

    @Test
    fun learnedAutocorrectRequiresRepeatedUse() {
        val learned = mapOf("customword" to 1)

        assertNull(UserWordLearningEngine.autocorrectCandidate("customworf", learned))
    }

    @Test
    fun oneAccidentalUseDoesNotProtectAMisspellingFromProofreading() {
        val learned = mapOf("speling" to 1, "Tyler" to 8)

        assertEquals(setOf("tyler"), UserWordLearningEngine.protectedWords(learned))
    }

    @Test
    fun doesNotAutocorrectAlreadyLearnedWord() {
        val learned = mapOf("their" to 5, "there" to 5)

        assertNull(UserWordLearningEngine.autocorrectCandidate("their", learned))
    }
}
