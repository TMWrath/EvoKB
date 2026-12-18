package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 3 HINT. Sentence longer than threshold words. Default 30.
 * HINT only — long sentences may be intentional.
 */
class SentenceLengthRule(
    private val threshold: Int = 30
) : GrammarRule {
    override val ruleId = "sentence-length"
    override val severity = Severity.HINT
    override val displayName = "Long sentence"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        val sentenceRegex = Regex("""[^.!?]+[.!?]""")
        for (m in sentenceRegex.findAll(text)) {
            val sentence = m.value
            val words = sentence.split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (words.size > threshold) {
                findings += Finding(
                    ruleId = ruleId,
                    range = m.range.first..m.range.last,
                    original = text.substring(m.range.first..m.range.last),
                    suggestions = emptyList(),
                    message = "Sentence has ${words.size} words (over ${threshold}). Consider splitting.",
                    severity = severity
                )
            }
        }
        return findings
    }
}
