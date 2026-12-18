package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersonalCorrectionEngineTest {
    @Test
    fun correctsStandaloneLowercaseI() {
        assertEquals("I", PersonalCorrectionEngine.autocorrectCandidate("i"))
        // Engine normalizes input, so "I" also maps through
        assertEquals("I", PersonalCorrectionEngine.autocorrectCandidate("I"))
    }

    @Test
    fun correctsHighConfidenceObservedTypos() {
        assertEquals("I'm", PersonalCorrectionEngine.autocorrectCandidate("Im"))
        assertEquals("how", PersonalCorrectionEngine.autocorrectCandidate("jow"))
        assertEquals("experience", PersonalCorrectionEngine.autocorrectCandidate("experince"))
        assertEquals("ok", PersonalCorrectionEngine.autocorrectCandidate("ol"))
        assertEquals("the", PersonalCorrectionEngine.autocorrectCandidate("teh"))
        assertEquals("and", PersonalCorrectionEngine.autocorrectCandidate("adn"))
        assertEquals("because", PersonalCorrectionEngine.autocorrectCandidate("becuase"))
        assertEquals("definitely", PersonalCorrectionEngine.autocorrectCandidate("definately"))
        assertEquals("receive", PersonalCorrectionEngine.autocorrectCandidate("recieve"))
        assertEquals("that", PersonalCorrectionEngine.autocorrectCandidate("taht"))
        assertEquals("this", PersonalCorrectionEngine.autocorrectCandidate("thsi"))
        assertEquals("separate", PersonalCorrectionEngine.autocorrectCandidate("seperate"))
        assertEquals("weird", PersonalCorrectionEngine.autocorrectCandidate("wierd"))
        assertEquals("didn't", PersonalCorrectionEngine.autocorrectCandidate("didnt"))
        assertEquals("don't", PersonalCorrectionEngine.autocorrectCandidate("dont"))
        assertEquals("doesn't", PersonalCorrectionEngine.autocorrectCandidate("doesnt"))
        assertEquals("isn't", PersonalCorrectionEngine.autocorrectCandidate("isnt"))
        assertEquals("aren't", PersonalCorrectionEngine.autocorrectCandidate("arent"))
        assertEquals("wasn't", PersonalCorrectionEngine.autocorrectCandidate("wasnt"))
        assertEquals("weren't", PersonalCorrectionEngine.autocorrectCandidate("werent"))
        assertEquals("hasn't", PersonalCorrectionEngine.autocorrectCandidate("hasnt"))
        assertEquals("haven't", PersonalCorrectionEngine.autocorrectCandidate("havent"))
        assertEquals("hadn't", PersonalCorrectionEngine.autocorrectCandidate("hadnt"))
        assertEquals("wouldn't", PersonalCorrectionEngine.autocorrectCandidate("wouldnt"))
        assertEquals("couldn't", PersonalCorrectionEngine.autocorrectCandidate("couldnt"))
        assertEquals("shouldn't", PersonalCorrectionEngine.autocorrectCandidate("shouldnt"))
        assertEquals("you're", PersonalCorrectionEngine.autocorrectCandidate("youre"))
        assertEquals("they're", PersonalCorrectionEngine.autocorrectCandidate("theyre"))
        assertEquals("we've", PersonalCorrectionEngine.autocorrectCandidate("weve"))
        assertEquals("they've", PersonalCorrectionEngine.autocorrectCandidate("theyve"))
        assertEquals("you'd", PersonalCorrectionEngine.autocorrectCandidate("youd"))
        assertEquals("they'd", PersonalCorrectionEngine.autocorrectCandidate("theyd"))
        assertEquals("you'll", PersonalCorrectionEngine.autocorrectCandidate("youll"))
        assertEquals("they'll", PersonalCorrectionEngine.autocorrectCandidate("theyll"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("lets"))
    }

    @Test
    fun doesNotAutocorrectAmbiguousValidWords() {
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("van"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("son"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("ok"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("cant"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("wont"))
        assertNull(PersonalCorrectionEngine.autocorrectCandidate("ill"))
        assertEquals(emptyList<String>(), PersonalCorrectionEngine.suggestionsFor("ill"))
    }

    @Test
    fun offersAmbiguousWordsAsSuggestionsOnly() {
        assertEquals(listOf("can"), PersonalCorrectionEngine.suggestionsFor("van"))
        assertEquals(listOf("so"), PersonalCorrectionEngine.suggestionsFor("son"))
        assertEquals(listOf("let's"), PersonalCorrectionEngine.suggestionsFor("lets"))
        assertEquals(listOf("can't"), PersonalCorrectionEngine.suggestionsFor("cant"))
        assertEquals(listOf("won't"), PersonalCorrectionEngine.suggestionsFor("wont"))
    }

    @Test
    fun suggestsProfessionalPunctuationCleanup() {
        assertEquals(listOf("let's"), PersonalCorrectionEngine.suggestionsFor("lets"))
        assertEquals(listOf("an issue"), PersonalCorrectionEngine.suggestionsFor("issue"))
    }

    @Test
    fun correctsObservedFragmentedPhrases() {
        assertEquals(
            PhraseCorrection(original = "syn cs", replacement = "sync"),
            PersonalCorrectionEngine.phraseAutocorrectCandidate("when the syn cs")
        )
        assertNull(PersonalCorrectionEngine.phraseAutocorrectCandidate("sync"))
    }
}
