package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.ProofreadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissedCommaRegressionTest {
    private val engine = ProofreadEngine(
        listOf(SeededPunctuationRule(), MissingCommaIntroRule(), CommaSpliceRule())
    )

    @Test
    fun `dialogue before an attribution receives a comma inside the quote`() {
        val source = "“Maybe we should turn back” Daniel said, gripping the steering wheel."
        val expected = "“Maybe we should turn back,” Daniel said, gripping the steering wheel."

        val finding = engine.check(source).findings.single { it.ruleId == "seeded-punctuation" }
        val corrected = apply(source, finding)

        assertEquals(expected, corrected)
        assertTrue(engine.check(corrected).findings.isEmpty())
    }

    @Test
    fun `terminal dialogue punctuation before an attribution is unchanged`() {
        val texts = listOf(
            "“Maybe we should turn back,” Daniel said.",
            "“Should we turn back?” Daniel asked.",
            "“Turn back!” Daniel shouted."
        )

        for (text in texts) {
            assertTrue("Expected no punctuation finding for $text", engine.check(text).findings.isEmpty())
        }
    }

    @Test
    fun `dependent clause before a main clause receives a comma`() {
        val source = "I agreed, but when he tried to slow down the brakes made a sharp grinding noise."
        val expected = "I agreed, but when he tried to slow down, the brakes made a sharp grinding noise."

        val finding = engine.check(source).findings.single { it.ruleId == "seeded-punctuation" }
        val corrected = apply(source, finding)

        assertEquals(expected, corrected)
        assertTrue(engine.check(corrected).findings.isEmpty())
    }

    @Test
    fun `when clause without a following main clause is unchanged`() {
        val texts = listOf(
            "He panicked when he tried to slow down the car.",
            "I noticed when he tried to slow down."
        )

        for (text in texts) {
            assertTrue("Expected no punctuation finding for $text", engine.check(text).findings.isEmpty())
        }
    }

    private fun apply(text: String, finding: Finding): String =
        text.replaceRange(finding.range.first, finding.range.last + 1, finding.suggestions.single())
}
