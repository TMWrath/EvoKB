package com.tmwrath.evokb.proofread

import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.rules.RavenRuleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapitalizationPunctuationExpansionTest {
    private val engine = ProofreadEngine(RavenRuleRegistry.create())

    @Test
    fun `capitalizes a lowercase document opening`() {
        assertCorrection("the door opened.", "the", "The")
    }

    @Test
    fun `capitalizes a lowercase paragraph opening`() {
        assertCorrection("The door opened.\n\nthen she ran.", "then", "Then")
    }

    @Test
    fun `capitalizes after terminal punctuation and a closing quote`() {
        assertCorrection("“Run!” she shouted. “then move.”", "then", "Then")
    }

    @Test
    fun `removes whitespace before punctuation`() {
        assertCorrection("Wait , what?", " ,", ",")
    }

    @Test
    fun `adds a space after punctuation between words`() {
        assertCorrection("Wait,what happened?", ",", ", ")
    }

    @Test
    fun `does not alter protected punctuation constructions`() {
        val protected = listOf(
            "Dr. Rivera arrived.",
            "The value was 3.14.",
            "Wait... what happened?",
            "Visit https://example.com/a:b.",
            "Email me@example.com."
        )

        protected.forEach { text ->
            val findings = engine.check(text).findings.filter {
                it.ruleId == "capitalization-sentence-start" || it.ruleId == "punctuation-spacing"
            }
            assertTrue("Unexpected finding for: $text -> $findings", findings.isEmpty())
        }
    }

    @Test
    fun `accepted capitalization and punctuation corrections reach a fixed point`() {
        val original = "wait ,what happened? then we left."
        val corrected = applyUntilStable(original)

        assertEquals("Wait, what happened? Then we left.", corrected)
        assertTrue(engine.check(corrected).findings.none {
            it.ruleId == "capitalization-sentence-start" || it.ruleId == "punctuation-spacing"
        })
    }

    private fun assertCorrection(text: String, original: String, suggestion: String) {
        val finding = engine.check(text).findings.firstOrNull {
            it.original == original && it.suggestions.firstOrNull() == suggestion
        }
        assertTrue("Expected '$original' -> '$suggestion' in: $text", finding != null)
    }

    private fun applyUntilStable(text: String): String {
        var current = text
        repeat(10) {
            val finding = engine.check(current).findings.firstOrNull {
                it.ruleId == "capitalization-sentence-start" || it.ruleId == "punctuation-spacing"
            } ?: return current
            current = current.replaceRange(
                finding.range.first,
                finding.range.last + 1,
                finding.suggestions.first()
            )
        }
        error("Corrections did not reach a fixed point: $current")
    }
}
