package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpellCorrectionEngineTest {
    private val words = setOf("hey", "there", "hello", "world", "typing", "space", "keyboard", "horror")

    @Test
    fun splitsTwoKnownWordsWhenSpaceDidNotRegister() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heythere", words)

        assertEquals("hey there", correction?.replacement)
    }

    @Test
    fun removesBottomRowMistapBetweenTwoWords() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heyvthere", words)

        assertEquals("hey there", correction?.replacement)
        assertEquals('v', correction?.removedSpaceMistap)
    }

    @Test
    fun doesNotSplitKnownDictionaryWord() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("keyboard", words)

        assertNull(correction)
    }

    @Test
    fun worksBeforeDictionaryCacheWarmsForCommonMissingSpaceExample() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heythere", emptySet())

        assertEquals("hey there", correction?.replacement)
    }

    @Test
    fun worksBeforeDictionaryCacheWarmsForCommonBottomRowMistapExample() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heyvthere", emptySet())

        assertEquals("hey there", correction?.replacement)
        assertEquals('v', correction?.removedSpaceMistap)
    }

    @Test
    fun ignoresNonBottomRowExtraLetterBetweenWords() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heyqthere", words)

        assertNull(correction)
    }

    @Test
    fun correctsMisspelledWordAfterBreakingMissingSpace() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heytherw", words) { word ->
            if (word == "therw") "there" else null
        }

        assertEquals("hey there", correction?.replacement)
        assertEquals("therw", correction?.right)
        assertEquals("there", correction?.correctedRight)
    }

    @Test
    fun correctsMisspelledWordAfterRemovingBottomRowMistap() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heybtherw", words) { word ->
            if (word == "therw") "there" else null
        }

        assertEquals("hey there", correction?.replacement)
        assertEquals('b', correction?.removedSpaceMistap)
        assertEquals("there", correction?.correctedRight)
    }

    @Test
    fun rejectsSplitWhenUnknownSideCannotBeCorrected() {
        val correction = SpellCorrectionEngine.splitRunTogetherWords("heyvzzzzz", words) { null }

        assertNull(correction)
    }

    @Test
    fun protectsCommonCompoundWordsBeforeDictionaryCacheWarms() {
        assertNull(SpellCorrectionEngine.splitRunTogetherWords("cannot", emptySet()))
        assertNull(SpellCorrectionEngine.splitRunTogetherWords("within", emptySet()))
        assertNull(SpellCorrectionEngine.splitRunTogetherWords("forgo", emptySet()))
    }

    @Test
    fun doesNotSplitCommonValidWordsThatLookSplittableBeforeDictionaryCacheWarms() {
        assertNull(SpellCorrectionEngine.splitRunTogetherWords("theme", emptySet()))
        assertNull(SpellCorrectionEngine.splitRunTogetherWords("actual", emptySet()))
    }
}
