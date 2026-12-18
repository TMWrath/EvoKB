package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. then/than confusion.
 * - After comparative (-er, more, less) → expect "than"; flag "then"
 * - After time word (now, later, after, when, before) → expect "then"; flag "than"
 */
class HomophoneThenThanRule : GrammarRule {
    override val ruleId = "homophone-then-than"
    override val severity = Severity.WARNING
    override val displayName = "then / than"

    private val comparativeRegex = Regex("""(?i)\b(\w+er|more|less|worse|better)\s+(then|than)\b""")
    private val sequenceThanRegex = Regex("""(?i)\b(left|arrived|finished|ate|slept|waited)\s+than\s+(?=(?:we|I|he|she|they|you|it)\b)""")

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in comparativeRegex.findAll(text)) {
            val word = m.groupValues[2].lowercase()
            if (word == "then") {
                findings += makeFinding(m.range.first + m.groupValues[1].length + 1,
                    m.range.last, "than", text)
            }
        }
        for (m in sequenceThanRegex.findAll(text)) {
            val thanStart = m.range.first + m.groupValues[1].length + 1
            findings += makeFinding(thanStart, thanStart + 3, "then", text)
        }
        return findings
    }

    private fun makeFinding(start: Int, end: Int, suggestion: String, text: String) = Finding(
        ruleId = ruleId,
        range = start..end,
        original = text.substring(start..end),
        suggestions = listOf(suggestion),
        message = "Did you mean \"$suggestion\"?",
        severity = severity
    )
}
