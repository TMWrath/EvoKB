package com.tmwrath.ravenproofread.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingTerminalPunctuationRuleTest {
    private val rule = MissingTerminalPunctuationRule()

    @Test
    fun `adds a question mark to a conversational question`() {
        val finding = rule.check("hey how are you").single()

        assertEquals(0..14, finding.range)
        assertEquals(listOf("hey how are you?"), finding.suggestions)
    }

    @Test
    fun `adds a question mark to an auxiliary first question`() {
        val finding = rule.check("Are you ok").single()

        assertEquals(0..9, finding.range)
        assertEquals(listOf("Are you ok?"), finding.suggestions)
    }

    @Test
    fun `adds a question mark to bounded informal state checks`() {
        val questions = listOf(
            "Hey, you ok",
            "you okay",
            "we good",
            "everyone ready",
            "this alright",
            "something wrong",
            "anything wrong",
            "anyone there",
            "you still there",
            "all good",
            "all set",
            "So, we ready",
            "WELL, EVERYTHING OKAY"
        )
        questions.forEach { text ->
            assertEquals(listOf("$text?"), rule.check(text).single().suggestions)
        }

        val statements = listOf(
            "you look okay",
            "we had good food",
            "everyone got ready",
            "everything seems alright",
            "something went wrong",
            "anyone can be there",
            "all good things end"
        )
        statements.forEach { text ->
            assertTrue("Expected no punctuation correction for: $text", rule.check(text).isEmpty())
        }

        assertTrue(rule.check("Hey, you ok?").isEmpty())
    }

    @Test
    fun `adds punctuation only to the unfinished trailing sentence`() {
        val finding = rule.check("Good morning. hey how are you").single()

        assertEquals(14..28, finding.range)
        assertEquals("hey how are you", finding.original)
        assertEquals(listOf("hey how are you?"), finding.suggestions)
    }

    @Test
    fun `adds a question mark to a conversational question after a colon`() {
        val text = "Like i can say: hey, are you ok"
        val phrase = "hey, are you ok"
        val phraseStart = text.indexOf(phrase)

        val finding = rule.check(text).single()

        assertEquals(phraseStart until text.length, finding.range)
        assertEquals(phrase, finding.original)
        assertEquals(listOf("$phrase?"), finding.suggestions)
    }

    @Test
    fun `leaves an unfinished declarative phrase alone`() {
        assertTrue(rule.check("hey this is working").isEmpty())
    }

    @Test
    fun `leaves already punctuated questions alone`() {
        assertTrue(rule.check("hey how are you?").isEmpty())
    }
}
