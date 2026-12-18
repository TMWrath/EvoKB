package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutocorrectEngineTest {
    @Test
    fun equallyLikelyNeighboursDoNotBecomeAlphabeticalSpaceCorrections() {
        assertNull(AutocorrectEngine.candidate(
            "gello", mapOf(5 to listOf("hello", "fello")),
            mapOf("hello" to 100, "fello" to 100), emptyList()
        ))
    }

    @Test
    fun shortWordInitialTranspositionIsNotAnUnrelatedFirstLetterReplacement() {
        assertEquals("the", AutocorrectEngine.candidate(
            "hte", mapOf(3 to listOf("the")), mapOf("the" to 0), emptyList()
        ))
    }

    @Test
    fun rankedValidWordsAreFixedPointsWithoutAnExtraProtectionSet() {
        val words = listOf("hello", "jello", "spelling", "selling", "the", "ten", "doing", "going")
        val ranks = words.withIndex().associate { it.value to it.index }
        for (word in words) {
            assertNull("Must preserve valid word: $word", AutocorrectEngine.candidate(
                word, words.groupBy { it.length }, ranks, emptyList()
            ))
        }
    }

    @Test
    fun spellingTypoReturnsSeveralRankedCandidatesIncludingSpelling() {
        val candidates = AutocorrectEngine.candidates(
            word = "speling",
            suggestionLengthBuckets = mapOf(
                7 to listOf("spieling", "spewing"),
                8 to listOf("spelling", "soaking")
            ),
            rankedCommonWords = mapOf(
                "soaking" to 10,
                "spelling" to 100,
                "spieling" to 200,
                "spewing" to 300
            ),
            commonAutocorrectWords = emptyList(),
            limit = 3
        )

        assertEquals("spelling", candidates.first())
        assertTrue(candidates.size >= 2)
        assertTrue("spieling" in candidates)
    }

    @Test
    fun spellingTypoMissingTwoLettersRanksSpellingFirst() {
        val candidates = AutocorrectEngine.candidates(
            word = "spelig",
            suggestionLengthBuckets = mapOf(
                6 to listOf("selling", "signing"),
                7 to listOf("sealing"),
                8 to listOf("spelling", "soaking")
            ),
            rankedCommonWords = mapOf(
                "soaking" to 10,
                "selling" to 20,
                "signing" to 30,
                "sealing" to 40,
                "spelling" to 100
            ),
            commonAutocorrectWords = emptyList(),
            limit = 3
        )

        assertEquals("spelling", candidates.first())
    }

    @Test
    fun validDoingIsNotCorrectedToThing() {
        assertNull(
            AutocorrectEngine.candidate(
                word = "doing",
                suggestionLengthBuckets = mapOf(5 to listOf("thing")),
                rankedCommonWords = mapOf("thing" to 0),
                commonAutocorrectWords = listOf("thing"),
                protectedWords = setOf("doing")
            )
        )
    }

    @Test
    fun typoDpingStillCorrectsToDoingWhenDoingIsAvailable() {
        assertEquals(
            "doing",
            AutocorrectEngine.candidate(
                word = "dping",
                suggestionLengthBuckets = mapOf(5 to listOf("doing", "thing")),
                rankedCommonWords = mapOf("doing" to 0, "thing" to 1),
                commonAutocorrectWords = listOf("doing", "thing"),
                protectedWords = setOf("doing")
            )
        )
    }

    @Test
    fun sameLengthWordsKeepFirstLetterAsStrongEvidence() {
        assertNull(
            AutocorrectEngine.candidate(
                word = "tape",
                suggestionLengthBuckets = mapOf(4 to listOf("rape")),
                rankedCommonWords = mapOf("rape" to 0),
                commonAutocorrectWords = listOf("rape")
            )
        )
    }

    @Test
    fun longWordAllowsNearbyFirstKeyMissWhenRestOfShapeMatches() {
        assertEquals(
            "letters",
            AutocorrectEngine.candidate(
                word = "ketters",
                suggestionLengthBuckets = mapOf(7 to listOf("letters")),
                rankedCommonWords = mapOf("letters" to 0),
                commonAutocorrectWords = listOf("letters")
            )
        )
    }

    @Test
    fun closeShapeBeatsMoreCommonWorseShape() {
        assertEquals(
            "goth",
            AutocorrectEngine.candidate(
                word = "gith",
                suggestionLengthBuckets = mapOf(4 to listOf("with", "goth")),
                rankedCommonWords = mapOf("with" to 0, "goth" to 500),
                commonAutocorrectWords = listOf("with", "goth")
            )
        )
    }

    @Test
    fun farOffCommonCandidateIsRejectedEvenIfCommon() {
        assertNull(
            AutocorrectEngine.candidate(
                word = "majortiy",
                suggestionLengthBuckets = mapOf(8 to listOf("mountain")),
                rankedCommonWords = mapOf("mountain" to 0),
                commonAutocorrectWords = listOf("mountain")
            )
        )
    }

    @Test
    fun shortNearbyLastKeyMissCanCorrectOlToOk() {
        assertEquals(
            "ok",
            AutocorrectEngine.candidate(
                word = "ol",
                suggestionLengthBuckets = mapOf(2 to listOf("ok")),
                rankedCommonWords = mapOf("ok" to 0),
                commonAutocorrectWords = listOf("ok")
            )
        )
    }

    @Test
    fun somewhatCommonWordIsAValidAutocorrectTargetWhenInRankedVocab() {
        // "gorgeous" is somewhat-common (low frequency rank, but present). With the expanded
        // frequency-ranked vocabulary now feeding rankedCommonWords, a nearby-key typo should
        // correct to it instead of returning null.
        assertEquals(
            "gorgeous",
            AutocorrectEngine.candidate(
                word = "gorgeius",
                suggestionLengthBuckets = mapOf(8 to listOf("gorgeous")),
                rankedCommonWords = mapOf("gorgeous" to 7030),
                commonAutocorrectWords = emptyList()
            )
        )
    }

    @Test
    fun rareLongTailWordNotInRankedVocabIsNotACorrectionTarget() {
        // Even though "gorgeous" would be a strong shape match, if it is NOT in the ranked
        // target vocabulary (simulating the rare long-tail beyond the cap), it must not win.
        assertNull(
            AutocorrectEngine.candidate(
                word = "gorgeius",
                suggestionLengthBuckets = mapOf(8 to listOf("gorgeous")),
                rankedCommonWords = emptyMap(),
                commonAutocorrectWords = emptyList()
            )
        )
    }

    @Test
    fun moreCommonWordBeatsLessCommonWordOnEqualShape() {
        // When two ranked candidates are equally close in shape/distance, frequency rank breaks
        // the tie toward the more common word.
        assertEquals(
            "message",
            AutocorrectEngine.candidate(
                word = "messate",
                suggestionLengthBuckets = mapOf(7 to listOf("message", "massage")),
                rankedCommonWords = mapOf("message" to 139, "massage" to 9000),
                commonAutocorrectWords = emptyList()
            )
        )
    }

    @Test
    fun qwertyProximityBeatsACommonButFarSubstitution() {
        assertEquals(
            "hello",
            AutocorrectEngine.candidate(
                word = "gello",
                suggestionLengthBuckets = mapOf(5 to listOf("hello", "jello")),
                rankedCommonWords = mapOf("jello" to 1, "hello" to 200),
                commonAutocorrectWords = emptyList()
            )
        )
    }

    @Test
    fun adjacentTranspositionCorrectsOnSpaceCandidatePath() {
        assertEquals(
            "the",
            AutocorrectEngine.candidate(
                word = "teh",
                suggestionLengthBuckets = mapOf(3 to listOf("the", "ten")),
                rankedCommonWords = mapOf("the" to 0, "ten" to 50),
                commonAutocorrectWords = emptyList()
            )
        )
    }

    @Test
    fun previousWordContextSettlesAnOtherwiseCloseCandidate() {
        assertEquals(
            "you",
            AutocorrectEngine.candidate(
                word = "yiu",
                suggestionLengthBuckets = mapOf(3 to listOf("yin", "you")),
                rankedCommonWords = mapOf("yin" to 10, "you" to 20),
                commonAutocorrectWords = emptyList(),
                previousWord = "thank",
                contextualRanks = mapOf("you" to 0)
            )
        )
    }

    @Test
    fun distantShortWordIsNotAutoCommitted() {
        assertNull(
            AutocorrectEngine.candidate(
                word = "cat",
                suggestionLengthBuckets = mapOf(3 to listOf("dog")),
                rankedCommonWords = mapOf("dog" to 0),
                commonAutocorrectWords = emptyList()
            )
        )
    }
}
