package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.InformalQuestionClassifier
import com.tmwrath.ravenproofread.core.Severity

/** Adds a question mark when an unpunctuated phrase has clear interrogative syntax. */
class MissingTerminalPunctuationRule : GrammarRule {
    override val ruleId = "missing-terminal-punctuation"
    override val severity = Severity.WARNING
    override val displayName = "Missing terminal punctuation"

    override fun check(text: String): List<Finding> {
        val contentEnd = text.indexOfLast { !it.isWhitespace() }
        if (contentEnd < 0 || text[contentEnd] in TERMINAL_PUNCTUATION) return emptyList()

        val clauseBoundary = text.substring(0, contentEnd).indexOfLast { char ->
            char in TERMINAL_PUNCTUATION || char == '\n' || char == ':'
        }
        val contentStart = (clauseBoundary + 1..contentEnd)
            .firstOrNull { index -> !text[index].isWhitespace() }
            ?: return emptyList()
        val phrase = text.substring(contentStart, contentEnd + 1)
        if (!isClearQuestion(phrase)) return emptyList()

        return listOf(
            Finding(
                ruleId = ruleId,
                range = contentStart..contentEnd,
                original = phrase,
                suggestions = listOf("$phrase?"),
                message = "Add a question mark to complete this question.",
                severity = severity
            )
        )
    }

    private fun isClearQuestion(phrase: String): Boolean =
        QUESTION_PATTERN.containsMatchIn(phrase) || InformalQuestionClassifier.isQuestion(phrase)

    companion object {
        private val TERMINAL_PUNCTUATION = setOf('.', '!', '?')
        private val QUESTION_PATTERN = Regex(
            """^(?:hey\b[\s,]*)?(?:""" +
                """(?:how|where|why|when|what|who|which)\s+""" +
                """(?:am|are|is|was|were|do|does|did|can|could|will|would|should|have|has|had)\b|""" +
                """(?:am|are|is|was|were|do|does|did|can|could|will|would|should|have|has|had)\s+""" +
                """(?:i|you|we|they|he|she|it|this|that|there)\b)""",
            RegexOption.IGNORE_CASE
        )
    }
}
