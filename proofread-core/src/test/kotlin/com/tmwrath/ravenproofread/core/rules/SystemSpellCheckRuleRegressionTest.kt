package com.tmwrath.ravenproofread.core.rules

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class SystemSpellCheckRuleRegressionTest {
    @Test
    fun `teh is reported with the correction the`() {
        val findings = SystemSpellCheckRule().check("teh raven waited")

        assertEquals(1, findings.size)
        assertEquals("teh", findings.single().original)
        assertEquals(listOf("the"), findings.single().suggestions)
        assertTrue(findings.single().message.contains("the"))
    }
}
