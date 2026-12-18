package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.ProofreadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingCommaInterjectionTest {
    private val rule = MissingCommaIntroRule()
    private val engine = ProofreadEngine(RavenRuleRegistry.create())

    @Test
    fun `suggests a comma after hey before a complete question`() {
        val finding = rule.check("Hey are you there?").single()

        assertEquals("missing-comma-intro", finding.ruleId)
        assertEquals(0..2, finding.range)
        assertEquals("Hey", finding.original)
        assertEquals(listOf("Hey,"), finding.suggestions)
    }

    @Test
    fun `limits an interjection correction to the trailing sentence`() {
        val text = "I found you. Hey are you there?"
        val finding = rule.check(text).single()

        assertEquals(13..15, finding.range)
        val corrected = text.replaceRange(finding.range, finding.suggestions.single())
        assertEquals("I found you. Hey, are you there?", corrected)
    }

    @Test
    fun `recognizes a conversational question beginning with where`() {
        val finding = rule.check("hey where are you").single()

        assertEquals(0..2, finding.range)
        assertEquals(listOf("hey,"), finding.suggestions)
    }

    @Test
    fun `recognizes a lowercase interjection after a colon in existing text`() {
        val text = "Ok sometimes it works sometimes it doesn't ... Like i can say: hey are you ok"
        val finding = rule.check(text).single { it.original == "hey" }

        assertEquals(text.lastIndexOf("hey")..text.lastIndexOf("hey") + 2, finding.range)
        assertEquals(listOf("hey,"), finding.suggestions)
    }

    @Test
    fun `recognizes a lowercase interjection after completed punctuation`() {
        val text = "That worked. hey are you ok"
        val finding = rule.check(text).single()

        assertEquals(text.indexOf("hey")..text.indexOf("hey") + 2, finding.range)
    }

    @Test
    fun `accepted interjection comma is a production fixed point`() {
        val corrected = "Hey, are you there?"

        assertTrue(engine.check(corrected).findings.none { it.ruleId == "missing-comma-intro" })
    }

    @Test
    fun `leaves greeting idiom hey there alone`() {
        assertTrue(rule.check("Hey there!").isEmpty())
    }
}
