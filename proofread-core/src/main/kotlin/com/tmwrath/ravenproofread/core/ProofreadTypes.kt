package com.tmwrath.ravenproofread.core

/**
 * Severity tier for a proofing finding.
 *
 * - ERROR:    High-confidence issues that almost always need fixing.
 *             Rendered as red underline. Auto-fix button shown.
 *             Example: misspelled word, double word.
 *
 * - WARNING:  Grammar issues with strong signal. Likely a real problem.
 *             Rendered as yellow underline. Auto-fix button shown.
 *             Example: subject-verb disagreement, common homophone.
 *
 * - HINT:     Style suggestions. Off by default. User opts in per rule.
 *             Rendered as blue underline. Auto-fix only if suggestion exists.
 *             Example: weak verb, double space, sentence too long.
 */
enum class Severity {
    ERROR,
    WARNING,
    HINT
}

/**
 * A single proofing finding produced by the engine.
 *
 * @property ruleId    Stable id matching a rule implementation (e.g. "double-word").
 * @property range     Inclusive character offsets into the source text that the
 *                     finding covers. [start, endInclusive].
 * @property original  The exact substring from the source text that was flagged.
 *                     Must equal text.substring(range).
 * @property suggestions  Zero or more replacement candidates. Empty = no auto-fix.
 * @property message   Human-readable explanation shown in the finding popup.
 * @property severity  Tier used for UI styling and filtering.
 */
data class Finding(
    val ruleId: String,
    val range: IntRange,
    val original: String,
    val suggestions: List<String>,
    val message: String,
    val severity: Severity
) {
    init {
        require(range.first >= 0) { "range.start must be non-negative" }
        require(range.last >= range.first) { "range.end must be >= range.start" }
        require(ruleId.isNotBlank()) { "ruleId must not be blank" }
    }

    /** Convenience: number of characters covered. */
    val length: Int get() = range.last - range.first + 1
}

/**
 * Configuration for a single rule.
 *
 * @property enabled   Whether the rule fires at all.
 * @property threshold Optional numeric threshold (e.g. sentence-length word count).
 */
data class RuleConfig(
    val enabled: Boolean = true,
    val threshold: Int? = null
)

/**
 * Engine-wide configuration passed to [ProofreadEngine.check].
 */
enum class QuoteStyle { STRAIGHT, SMART }

data class RuleContext(
    val quoteStyle: QuoteStyle? = null
)

data class EngineConfig(
    val ruleConfigs: Map<String, RuleConfig> = emptyMap(),
    val checkSpelling: Boolean = true,
    val context: RuleContext = RuleContext()
)

/**
 * The result of running the engine over a piece of text.
 */
data class ProofreadResult(
    val findings: List<Finding>,
    val durationMillis: Long
) {
    val errorCount: Int get() = findings.count { it.severity == Severity.ERROR }
    val warningCount: Int get() = findings.count { it.severity == Severity.WARNING }
    val hintCount: Int get() = findings.count { it.severity == Severity.HINT }
}
