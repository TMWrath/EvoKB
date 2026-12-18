package com.tmwrath.ravenproofread.core

/**
 * The main entry point for proofing text.
 *
 * Runs two ordered lanes over the text: spelling first (the injected [SpellChecker]
 * plus any rule with [GrammarRule.checksSpelling]), then grammar. Spelling findings
 * are always surfaced ahead of grammar findings so a typo is offered before a rule
 * that fires earlier in the same text. Thread-safe. Stateless across calls.
 */
class ProofreadEngine(
    private val rules: List<GrammarRule>,
    private val spellChecker: SpellChecker? = null
) {
    /**
     * Run the spelling lane and then the grammar lane against [text].
     *
     * @param text The full source text. Must not be mutated.
     * @param config Engine configuration. Rules disabled here are skipped.
     * @return Spelling findings first, then grammar findings; each lane sorted by
     *         severity and start offset.
     */
    fun check(text: String, config: EngineConfig = EngineConfig()): ProofreadResult {
        val start = System.currentTimeMillis()
        val enabled = rules.filter { config.ruleConfigs[it.ruleId]?.enabled != false }

        val spelling = buildList {
            if (config.checkSpelling && spellChecker != null) {
                addAll(spellChecker.check(text))
            }
            if (config.checkSpelling) {
                for (rule in enabled) {
                    if (rule.checksSpelling) addAll(rule.check(text, config.context))
                }
            }
        }
        val grammar = buildList {
            for (rule in enabled) {
                if (!rule.checksSpelling) addAll(rule.check(text, config.context))
            }
        }

        val findings = spelling.sortedWith(findingOrder) + grammar.sortedWith(findingOrder)
        return ProofreadResult(findings, System.currentTimeMillis() - start)
    }

    private val findingOrder: Comparator<Finding> =
        compareBy<Finding> { severityRank(it.severity) }
            .thenBy { it.range.first }
            .thenBy { genericRuleRank(it.ruleId) }
            .thenBy { it.ruleId }

    private fun genericRuleRank(ruleId: String): Int = when (ruleId) {
        "capitalization-sentence-start", "punctuation-spacing" -> 1
        else -> 0
    }

    private fun severityRank(severity: Severity): Int = when (severity) {
        Severity.ERROR -> 0
        Severity.WARNING -> 1
        Severity.HINT -> 2
    }
}

/**
 * Abstraction over the system spell checker so the engine can be tested
 * without an Android device.
 */
interface SpellChecker {
    fun check(text: String): List<Finding>
}
