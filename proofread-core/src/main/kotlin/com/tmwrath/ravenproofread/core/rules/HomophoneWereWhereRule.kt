package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Flags "were are" where the interrogative "where" was intended. */
class HomophoneWereWhereRule : GrammarRule {
    override val ruleId = "homophone-were-where"
    override val severity = Severity.WARNING
    override val displayName = "were / where"

    override fun check(text: String): List<Finding> = WERE_BEFORE_ARE.findAll(text).map { match ->
        val original = match.groupValues[1]
        Finding(
            ruleId = ruleId,
            range = match.range.first..match.range.first + original.length - 1,
            original = original,
            suggestions = listOf(if (original.first().isUpperCase()) "Where" else "where"),
            message = "Did you mean \"where\"?",
            severity = severity
        )
    }.toList()

    private companion object {
        val WERE_BEFORE_ARE = Regex("""(?i)\b(were)\s+are\b""")
    }
}
