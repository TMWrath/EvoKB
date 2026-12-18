package com.tmwrath.ravenproofread.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TylerPassageRegressionTest {
    @Test
    fun `recieved is corrected to received`() {
        val finding = SystemSpellCheckRule().check("She recieved the message.").single()
        assertEquals("recieved", finding.original)
        assertEquals(listOf("received"), finding.suggestions)
    }

    @Test
    fun `lowercase dialogue tag remains lowercase after question dialogue`() {
        val findings = CapitalizationSentenceStartRule().check("“Who sent you?” she asked.")
        assertTrue(
            "Unexpected findings: " + findings.joinToString { "${it.original}@${it.range}:${it.message}" },
            findings.none { it.original == "she" }
        )
    }

    @Test
    fun `someone were is corrected to someone was`() {
        val finding = SubjectVerbAgreementRule().check("Someone were waiting inside.").single()
        assertEquals("were", finding.original)
        assertEquals(listOf("was"), finding.suggestions)
    }
}
