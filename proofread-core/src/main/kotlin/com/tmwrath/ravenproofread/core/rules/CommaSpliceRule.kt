package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Detects two simple independent clauses joined by a bare comma. */
class CommaSpliceRule : GrammarRule {
    override val ruleId = "comma-splice"
    override val severity = Severity.WARNING
    override val displayName = "Comma splice"

    private val subject = "(?:I|you|he|she|it|we|they|none\\s+of\\s+them|the\\s+[A-Za-z]+)"
    private val verb = "(?:am|is|are|was|were|went|left|stayed|purred|barked|had|have|has|did|do|does|said|wanted|felt|seemed|noticed|notice|watched|watch|looked|look|stood|stand|waited|wait|moved|move|heard|hear|saw|see|knew|know|thought|think|walked|walk|ran|run|became|become)"
    private val pattern = Regex("""(?i)\b$subject\s+(?:only\s+)?$verb\b[^,;.!?]*,\s*(?!and\b|but\b|or\b|nor\b|for\b|yet\b|so\b)($subject)\s+(?:only\s+)?$verb\b""")

    override fun check(text: String): List<Finding> = pattern.findAll(text).mapNotNull { match ->
        val prefix = text.substring(0, match.range.first)
        if (Regex("""(?i)\bwhen\s+$""").containsMatchIn(prefix)) return@mapNotNull null

        val comma = text.indexOf(',', match.range.first)
        Finding(ruleId, comma..comma, ",", listOf(";"), "Possible comma splice. Try a semicolon, period, or conjunction.", severity)
    }.toList()
}
