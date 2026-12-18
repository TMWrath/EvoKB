package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Normalizes high-confidence spacing immediately around punctuation. */
class PunctuationSpacingRule : GrammarRule {
    override val ruleId = "punctuation-spacing"
    override val severity = Severity.WARNING
    override val displayName = "Punctuation spacing"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()

        Regex("""[\t ]+[,.;:!?]""").findAll(text).forEach { match ->
            findings += Finding(
                ruleId,
                match.range,
                match.value,
                listOf(match.value.last().toString()),
                "Remove the space before this punctuation mark.",
                severity
            )
        }

        Regex("""[,.;:!?](?=[A-Za-z])""").findAll(text).forEach { match ->
            val punctuation = match.range.first
            if (isProtectedConstruction(text, punctuation)) return@forEach
            findings += Finding(
                ruleId,
                match.range,
                match.value,
                listOf(match.value + " "),
                "Add a space after this punctuation mark.",
                severity
            )
        }

        return findings
    }

    private fun isProtectedConstruction(text: String, punctuation: Int): Boolean {
        if (text[punctuation] == '.' &&
            text.getOrNull(punctuation - 1)?.isDigit() == true &&
            text.getOrNull(punctuation + 1)?.isDigit() == true
        ) {
            return true
        }
        val segmentStart = text.lastIndexOfAny(charArrayOf(' ', '\t', '\n'), punctuation - 1).let { it + 1 }
        val nextWhitespace = text.indexOfAny(charArrayOf(' ', '\t', '\n'), punctuation + 1)
        val segmentEnd = if (nextWhitespace < 0) text.length else nextWhitespace
        val segment = text.substring(segmentStart, segmentEnd)
        return "://" in segment || '@' in segment
    }
}