package com.tmwrath.ravenproofread.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomophoneWereWhereRuleTest {
    private val rule = HomophoneWereWhereRule()

    @Test
    fun `were at the start of a location question suggests where`() {
        val finding = rule.check("Were are you?").single()

        assertEquals(0..3, finding.range)
        assertEquals("Were", finding.original)
        assertEquals(listOf("Where"), finding.suggestions)
    }

    @Test
    fun `valid were questions stay unchanged`() {
        assertTrue(rule.check("Were you there?").isEmpty())
        assertTrue(rule.check("Were they ready?").isEmpty())
    }
}
