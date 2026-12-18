package com.tmwrath.ravenproofread.core

/**
 * Interface implemented by every rule.
 *
 * Rules are stateless and thread-safe. They receive the source text and
 * produce zero or more findings. Rules must not mutate the input.
 */
interface GrammarRule {
    /** Stable identifier used in [Finding.ruleId] and config lookups. */
    val ruleId: String

    /** Severity tier assigned to findings from this rule. */
    val severity: Severity

    /** Human-readable rule name shown in the settings UI. */
    val displayName: String

    /**
     * True when the rule belongs to the spelling lane rather than the grammar lane.
     *
     * [ProofreadEngine] runs the spelling lane first, so a spelling rule must opt in here
     * instead of being ordered by its position in the registry.
     */
    val checksSpelling: Boolean get() = false

    /**
     * Inspect the text and return any findings.
     *
     * @param text The full source text being checked.
     * @return Zero or more findings. May be empty.
     */
    fun check(text: String): List<Finding>

    /** Context-aware entry point. Rules without document metadata use [check]. */
    fun check(text: String, context: RuleContext): List<Finding> = check(text)
}
