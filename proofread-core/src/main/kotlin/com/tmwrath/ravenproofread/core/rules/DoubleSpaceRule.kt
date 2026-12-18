package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 3 HINT. Two or more consecutive spaces between words.
 */
class DoubleSpaceRule : GrammarRule {
    override val ruleId = "double-space"
    override val severity = Severity.HINT
    override val displayName = "Double space"

    private val pattern = Regex("""[ \t]{2,}""")

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in pattern.findAll(text)) {
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.last,
                original = text.substring(m.range.first..m.range.last),
                suggestions = listOf(" "),
                message = "Multiple consecutive spaces.",
                severity = severity
            )
        }
        return findings
    }
}
