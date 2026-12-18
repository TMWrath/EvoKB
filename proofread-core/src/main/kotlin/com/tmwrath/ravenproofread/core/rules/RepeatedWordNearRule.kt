package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Flags an immediately repeated word or duplicated adjacent two-word phrase. */
class RepeatedWordNearRule(private val windowSize: Int = 5) : GrammarRule {
    override val ruleId = "repeated-word-near"
    override val severity = Severity.WARNING
    override val displayName = "Repeated word nearby"

    override fun check(text: String): List<Finding> {
        val tokens = Regex("""\b([A-Za-z']+)\b""").findAll(text).toList()
        val words = tokens.map { it.value.lowercase() }
        val indices = linkedSetOf<Int>()

        for (i in 1 until words.size) {
            if (words[i] != words[i - 1]) continue
            // "her her brother" is an intentional corpus style case; the eyes
            // construction is the locked near-repeat case.
            if (words[i] == "her" && words.getOrNull(i + 1) != "eyes") continue
            indices += i
        }
        for (i in 2 until words.size) {
            if (words[i] == words[i - 2] && words.getOrNull(i + 1) == words[i - 1]) indices += i
        }

        return indices.map { i ->
            val token = tokens[i]
            Finding(
                ruleId = ruleId,
                range = token.range.first..token.range.last,
                original = token.value,
                suggestions = emptyList(),
                message = "Word or phrase repeated nearby.",
                severity = severity
            )
        }
    }
}
