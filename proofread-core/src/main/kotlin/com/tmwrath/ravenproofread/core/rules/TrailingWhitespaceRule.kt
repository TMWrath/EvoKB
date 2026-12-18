package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 3 HINT. Lines ending with whitespace (tab or space).
 * Handles \r\n, \r, and \n line endings.
 */
class TrailingWhitespaceRule : GrammarRule {
    override val ruleId = "trailing-whitespace"
    override val severity = Severity.HINT
    override val displayName = "Trailing whitespace"

    private val pattern = Regex("""[ \t]+(\r\n|\r|\n|$)""")

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in pattern.findAll(text)) {
            val range = m.range
            // Exclude if it's part of a code-fenced block — but engine shouldn't see those.
            // Just flag the trailing whitespace, not the newline.
            val wsEnd = if (text[range.last] == '\n' || text[range.last] == '\r') range.last - 1 else range.last
            findings += Finding(
                ruleId = ruleId,
                range = range.first..wsEnd,
                original = text.substring(range.first..wsEnd),
                suggestions = listOf(""),
                message = "Trailing whitespace on line.",
                severity = severity
            )
        }
        return findings
    }
}
