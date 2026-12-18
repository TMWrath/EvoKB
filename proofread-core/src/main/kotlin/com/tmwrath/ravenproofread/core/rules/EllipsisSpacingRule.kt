package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Flags malformed dot ellipses while accepting compact three-dot style. */
class EllipsisSpacingRule : GrammarRule {
    override val ruleId = "ellipsis-spacing"
    override val severity = Severity.HINT
    override val displayName = "Ellipsis spacing"

    override fun check(text: String): List<Finding> {
        val matches = linkedMapOf<IntRange, String>()
        Regex("""\.{4,}""").findAll(text).forEach { matches[it.range] = "Use three dots for an ellipsis." }
        Regex("""(?<!\.)\.\.(?!\.)""").findAll(text).forEach { matches[it.range] = "Use three dots for an ellipsis." }
        Regex("""\s\.\.\.(?=\s)""").findAll(text).forEach { matches[it.range] = "Remove the space before the ellipsis." }
        return matches.map { (range, message) ->
            Finding(ruleId, range, text.substring(range), listOf("..."), message, severity)
        }
    }
}
