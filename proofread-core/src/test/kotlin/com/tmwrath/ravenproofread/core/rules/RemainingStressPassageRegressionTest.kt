package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.EngineConfig
import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.QuoteStyle
import com.tmwrath.ravenproofread.core.RuleContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemainingStressPassageRegressionTest {
    private val engine = ProofreadEngine(
        listOf(
            CapitalizationProperNounRule(),
            CapitalizationSentenceStartRule(),
            CommaSpliceRule(),
            HomophoneToTooTwoRule(),
            MissingCommaIntroRule(),
            SeededPunctuationRule()
        )
    )
    private val productionEngine = ProofreadEngine(RavenRuleRegistry.create())

    private fun correction(source: String, expected: String): String {
        val finding = engine.check(source).findings.firstOrNull { apply(source, it) == expected }
        assertTrue("Expected exact correction:\n$source\n→ $expected\nGot: ${engine.check(source).findings}", finding != null)
        return apply(source, finding!!)
    }

    private fun apply(source: String, finding: Finding): String =
        source.replaceRange(finding.range.first, finding.range.last + 1, finding.suggestions.first())

    @Test
    fun `remaining stress passage errors have exact stable corrections`() {
        val cases = listOf(
            "For several seconds, everything Outside the windshield disappeared." to
                "For several seconds, everything outside the windshield disappeared.",
            "The car continued rolling forward, its tires slid across the wet pavement." to
                "The car continued rolling forward; its tires slid across the wet pavement.",
            "Then without warning the passenger-side window shattered." to
                "Then, without warning, the passenger-side window shattered.",
            "Daniel ducked instinctively; meanwhile I covered my face with my arms." to
                "Daniel ducked instinctively; meanwhile, I covered my face with my arms.",
            "The object twitched once then unfolded a pair of thin, leathery wings." to
                "The object twitched once, then unfolded a pair of thin, leathery wings.",
            "“That isn’t a bird,” I whispered “and I don’t think it came from the storm.”" to
                "“That isn’t a bird,” I whispered, “and I don’t think it came from the storm.”",
            "Before Daniel could answer the creature turned its head toward us." to
                "Before Daniel could answer, the creature turned its head toward us.",
            "Its eyes were closed, its mouth however, was stretched into a wide smile." to
                "Its eyes were closed; its mouth however, was stretched into a wide smile.",
            "Its mouth however, was stretched into a wide smile." to
                "Its mouth, however, was stretched into a wide smile.",
            "For a moment, I saw Something enormous moving beneath the surface." to
                "For a moment, I saw something enormous moving beneath the surface.",
            "Daniel saw it to, and he quietly asked me." to
                "Daniel saw it too, and he quietly asked me."
        )

        for ((source, expected) in cases) {
            val corrected = correction(source, expected)
            val inverse = engine.check(corrected).findings.filter { it.suggestions.isNotEmpty() && apply(corrected, it) == source }
            assertTrue("Correction must not loop back: $corrected -> $inverse", inverse.isEmpty())
        }
    }

    @Test
    fun `continued dialogue conjunction is lowercased and reaches a fixed point`() {
        val source = "“That isn’t a bird,” I whispered, “And I don’t think it came from the storm.”"
        val expected = "“That isn’t a bird,” I whispered, “and I don’t think it came from the storm.”"

        val corrected = correction(source, expected)
        assertEquals(expected, corrected)
        assertTrue(
            "Corrected continued dialogue must be stable, got ${engine.check(corrected).findings}",
            engine.check(corrected).findings.isEmpty()
        )
    }

    @Test
    fun `continued dialogue remains stable inside a production-style smart-quoted passage`() {
        val prefix = "The rain hammered the windshield. Daniel gripped the wheel. "
        val source = prefix + "“That isn’t a bird,” I whispered, “And I don’t think it came from the storm.”"
        val expected = prefix + "“That isn’t a bird,” I whispered, “and I don’t think it came from the storm.”"
        val config = EngineConfig(checkSpelling = false, context = RuleContext(quoteStyle = QuoteStyle.SMART))

        val finding = productionEngine.check(source, config).findings.single {
            it.ruleId == "capitalization-sentence-start" &&
                it.original == "And" && it.suggestions == listOf("and")
        }
        val corrected = apply(source, finding)
        val correctedCapitalizationFindings = productionEngine.check(corrected, config).findings.filter {
            it.ruleId == "capitalization-sentence-start"
        }
        val expectedCapitalizationFindings = productionEngine.check(expected, config).findings.filter {
            it.ruleId == "capitalization-sentence-start"
        }

        assertEquals(expected, corrected)
        assertTrue(
            "Applied correction must be a capitalization fixed point, got $correctedCapitalizationFindings",
            correctedCapitalizationFindings.isEmpty()
        )
        assertTrue(
            "Starting from corrected text must not offer And, got $expectedCapitalizationFindings",
            expectedCapitalizationFindings.none { it.original == "and" && it.suggestions == listOf("And") }
        )
    }

    @Test
    fun `new quoted sentence after attribution keeps its capital`() {
        val valid = "“That isn’t a bird,” I whispered. “And it isn’t alone.”"
        assertTrue("Expected a fixed point, got ${engine.check(valid).findings}", engine.check(valid).findings.isEmpty())
    }

    @Test
    fun `nearby valid constructions remain untouched`() {
        val valid = listOf(
            "Something enormous moved beneath Lake Erie.",
            "I went outside with Daniel.",
            "Daniel tried to slow down the car.",
            "The creature then unfolded its wings.",
            "If you answer, then I will leave.",
            "However hard it rained, we continued.",
            "I saw it to the end.",
            "I wanted to leave, and Daniel agreed.",
            "Before Daniel could answer, the creature turned its head.",
            "Then, without warning, the window shattered.",
            "Its mouth, however, was stretched into a smile.",
            "“That isn’t a bird,” I whispered, “and it isn’t alone.”"
        )

        for (text in valid) {
            val findings = engine.check(text).findings
            assertTrue("Expected fixed point for '$text', got $findings", findings.isEmpty())
        }
    }
}
