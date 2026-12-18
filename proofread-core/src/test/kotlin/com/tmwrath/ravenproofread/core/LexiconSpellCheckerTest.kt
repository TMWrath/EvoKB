package com.tmwrath.ravenproofread.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LexiconSpellCheckerTest {
    private val checker = LexiconSpellChecker(
        rankedWords = listOf(
            "the", "spelling", "selling", "sealing", "signing", "accommodate",
            "receive", "beautiful", "message", "separate", "necessary"
        ),
        protectedWords = setOf("Aphelion")
    )

    @Test
    fun `missing multiple letters finds the best ranked spelling correction`() {
        val finding = checker.check("spelig").single()

        assertEquals("spelig", finding.original)
        assertEquals("spelling", finding.suggestions.first())
    }

    @Test
    fun `captures broad edit shapes instead of a curated typo list`() {
        val cases = mapOf(
            "teh" to "the",                 // transposition
            "recieve" to "receive",         // transposition in a longer word
            "accomodate" to "accommodate",  // insertion
            "beautifull" to "beautiful",    // deletion
            "necesary" to "necessary",      // repeated-letter insertion
            "seperate" to "separate"         // substitution
        )

        cases.forEach { (typo, expected) ->
            assertEquals(expected, checker.check(typo).single().suggestions.first())
        }
    }

    @Test
    fun `known and protected words do not produce findings`() {
        assertTrue(checker.check("spelling Aphelion").isEmpty())
    }

    @Test
    fun `reported keyboard slip beats other one edit candidates and keeps case`() {
        val ranked = LexiconSpellChecker(listOf("jut", "just"), maxSuggestions = 1)
        for ((original, correction) in listOf("juat" to "just", "Juat" to "Just", "JUAT" to "JUST")) {
            val finding = ranked.check("($original!)").single()
            assertEquals(1..4, finding.range)
            assertEquals(listOf(correction), finding.suggestions)
        }
        assertTrue(LexiconSpellChecker(listOf("just"), setOf("Juat")).check("juat").isEmpty())
    }

    @Test
    fun `clean contractions acronyms and identifiers are not spelling targets`() {
        val ranked = LexiconSpellChecker(listOf("should", "can", "maps", "mask", "just", "time"))
        val text = "shouldn’t can't MAP myMap juat42 note_juat juaté https://example.com/juat juat@example.org"
        val findings = ranked.check(text)
        assertTrue(findings.toString(), findings.isEmpty())
    }

    @Test
    fun `preserves source range and capitalization in suggestions`() {
        val finding = checker.check("A Spelig error").single()

        assertEquals(2..7, finding.range)
        assertEquals("Spelig", finding.original)
        assertEquals("Spelling", finding.suggestions.first())
    }
}
