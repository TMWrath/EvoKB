package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 3 HINT. Preposition at end of sentence/question.
 * Doesn't flag clauses like "the book I was looking for" — only if nothing follows.
 */
class PrepositionStrandingRule : GrammarRule {
    override val ruleId = "preposition-stranding"
    override val severity = Severity.HINT
    override val displayName = "Stranded preposition"

    private val stranding = setOf(
        "with", "to", "from", "at", "by", "for", "of", "on", "in", "about",
        "against", "between", "into", "through", "during", "before", "after",
        "above", "below", "under", "over", "near", "around", "off",
        "out", "up", "down", "upon", "since", "until", "within", "without",
        "toward", "towards", "along", "across"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // Only flag if a preposition is the very last word before punctuation/end
        val sentences = Regex("""[^.!?]+[.!?]|[^.!?]+$""")
        for (m in sentences.findAll(text)) {
            val sentence = m.value
            val lastWordMatch = Regex("""(?i)\b([a-z]+)\b""").findAll(sentence).lastOrNull() ?: continue
            val lastWord = lastWordMatch.groupValues[1].lowercase()
            if (lastWord in stranding) {
                findings += Finding(
                    ruleId = ruleId,
                    range = lastWordMatch.range.first..lastWordMatch.range.last,
                    original = text.substring(lastWordMatch.range.first..lastWordMatch.range.last),
                    suggestions = emptyList(),
                    message = "Preposition at end of sentence. Consider restructuring.",
                    severity = severity
                )
            }
        }
        return findings
    }
}
