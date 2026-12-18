package com.tmwrath.ravenproofread.core

import com.tmwrath.ravenproofread.core.rules.DoubleWordRule
import com.tmwrath.ravenproofread.core.rules.RavenRuleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pipeline contract: spelling is checked first, grammar second, and spelling
 * findings are surfaced ahead of grammar findings regardless of text offset.
 */
class ProofreadEnginePassOrderTest {
    private class RecordingRule(
        override val ruleId: String,
        private val log: MutableList<String>
    ) : GrammarRule {
        override val severity = Severity.ERROR
        override val displayName = ruleId
        override fun check(text: String): List<Finding> {
            log += ruleId
            return emptyList()
        }
    }

    private class RecordingSpellChecker(private val log: MutableList<String>) : SpellChecker {
        override fun check(text: String): List<Finding> {
            log += "spell"
            return emptyList()
        }
    }

    @Test
    fun `spelling is evaluated before any grammar rule`() {
        val log = mutableListOf<String>()
        val engine = ProofreadEngine(
            rules = listOf(RecordingRule("grammar-a", log), RecordingRule("grammar-b", log)),
            spellChecker = RecordingSpellChecker(log)
        )

        engine.check("send teh mesage")

        assertEquals(listOf("spell", "grammar-a", "grammar-b"), log)
    }

    @Test
    fun `spelling findings are surfaced before equally severe earlier grammar findings`() {
        val engine = ProofreadEngine(
            rules = listOf(DoubleWordRule()),
            spellChecker = object : SpellChecker {
                override fun check(text: String): List<Finding> = listOf(
                    Finding(
                        ruleId = "test-spell-check",
                        range = 8..13,
                        original = "mesage",
                        suggestions = listOf("message"),
                        message = "\"mesage\" may be misspelled.",
                        severity = Severity.ERROR
                    )
                )
            }
        )

        val ruleIds = engine.check("the the mesage").findings.map { it.ruleId }

        assertEquals(listOf("test-spell-check", "double-word"), ruleIds)
    }

    @Test
    fun `the registry spell check rule runs in the spelling pass`() {
        val engine = ProofreadEngine(RavenRuleRegistry.create())

        val ruleIds = engine.check("Open the the teh door").findings.map { it.ruleId }

        assertEquals("system-spell-check", ruleIds.first())
        assertTrue("Expected a grammar finding after spelling: $ruleIds", "double-word" in ruleIds)
    }

    @Test
    fun `disabling the spelling pass skips injected and rule-backed spelling while grammar still runs`() {
        val engine = ProofreadEngine(
            rules = listOf(SystemSpellCheckLikeRule(), DoubleWordRule()),
            spellChecker = object : SpellChecker {
                override fun check(text: String): List<Finding> = error("injected spelling must be skipped")
            }
        )

        val ruleIds = engine.check("the the mesage", EngineConfig(checkSpelling = false))
            .findings.map { it.ruleId }

        assertEquals(listOf("double-word"), ruleIds)
    }

    private class SystemSpellCheckLikeRule : GrammarRule {
        override val ruleId = "test-rule-backed-spell-check"
        override val severity = Severity.ERROR
        override val displayName = "Rule-backed spelling"
        override val checksSpelling = true

        override fun check(text: String): List<Finding> = listOf(
            Finding(
                ruleId = ruleId,
                range = 8..13,
                original = "mesage",
                suggestions = listOf("message"),
                message = "\"mesage\" may be misspelled.",
                severity = severity
            )
        )
    }

    @Test
    fun `disabling the spelling pass also disables spelling-lane rules`() {
        val engine = ProofreadEngine(
            rules = RavenRuleRegistry.create(),
            spellChecker = object : SpellChecker {
                override fun check(text: String): List<Finding> = error("spelling must be skipped")
            }
        )

        val ruleIds = engine.check("Open the the teh door", EngineConfig(checkSpelling = false))
            .findings.map { it.ruleId }

        assertTrue(
            "checkSpelling=false must skip the whole spelling lane, got: $ruleIds",
            ruleIds.none { it == "system-spell-check" }
        )
        assertTrue("Grammar rules must still run: $ruleIds", "double-word" in ruleIds)
    }
}
