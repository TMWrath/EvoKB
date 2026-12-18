package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity
import com.tmwrath.ravenproofread.core.QuoteStyle
import com.tmwrath.ravenproofread.core.RuleContext

/**
 * Tier 3 HINT. Mix of curly and straight quotes in the same document.
 */
class QuotationMarkConsistencyRule : GrammarRule {
    override val ruleId = "quotation-mark-consistency"
    override val severity = Severity.HINT
    override val displayName = "Quote style consistency"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        val hasStraight = text.contains("\"") || text.contains("'")
        val hasCurly = text.contains("\u201C") || text.contains("\u201D") ||
            text.contains("\u2018") || text.contains("\u2019")
        if (hasStraight && hasCurly) {
            // Flag each straight quote in the document for review
            val pattern = Regex("""["']""")
            for (m in pattern.findAll(text)) {
                findings += Finding(
                    ruleId = ruleId,
                    range = m.range.first..m.range.last,
                    original = text.substring(m.range.first..m.range.last),
                    suggestions = if (m.value == "\"") listOf("\u201C", "\u201D") else listOf("\u2018", "\u2019"),
                    message = "Mixed quote styles in document.",
                    severity = severity
                )
            }
        }
        return findings
    }

    override fun check(text: String, context: RuleContext): List<Finding> {
        val style = context.quoteStyle ?: return check(text)
        val pattern = when (style) {
            QuoteStyle.STRAIGHT -> Regex("""[“”‘’]""")
            QuoteStyle.SMART -> Regex("""[\"']""")
        }
        return pattern.findAll(text).map { m ->
            Finding(
                ruleId = ruleId,
                range = m.range,
                original = m.value,
                suggestions = if (style == QuoteStyle.STRAIGHT) {
                    listOf(if (m.value in setOf("‘", "’")) "'" else "\"")
                } else {
                    listOf("“", "”")
                },
                message = "Quote mark does not match the document quote style.",
                severity = severity
            )
        }.toList()
    }
}
