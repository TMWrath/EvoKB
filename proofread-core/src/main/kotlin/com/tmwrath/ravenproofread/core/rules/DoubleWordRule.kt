package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 1 ERROR. Detects a word repeated consecutively ("the the", "and and", "I I").
 *
 * Allowlist: "that that", "had had", "so so", "very very" (intentional emphasis).
 * Allowlist: dialogue repetition like '"no, no," she said'.
 */
class DoubleWordRule(
    private val personalAllowlist: Set<String> = setOf("that", "had", "so", "very", "her", "his")
) : GrammarRule {
    override val ruleId = "double-word"
    override val severity = Severity.ERROR
    override val displayName = "Double word"

    // Match (word) (same-word) — word boundary on both sides.
    private val pattern = Regex("""(?i)\b([A-Za-z']+)(?:\s+|,\s+)\1\b""")

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in pattern.findAll(text)) {
            val word = m.groupValues[1].lowercase()
            if (word in personalAllowlist && !m.value.contains(',')) continue
            val range = m.range.first..m.range.last
            findings += Finding(
                ruleId = ruleId,
                range = range,
                original = text.substring(range),
                suggestions = listOf(word),
                message = "Repeated word \"${text.substring(range)}\".",
                severity = severity
            )
        }
        // A contraction can repeat its lexical base: "That's that".
        val contractionRepeat = Regex("""(?i)\b([A-Za-z]+)'s\s+\1\b""")
        for (m in contractionRepeat.findAll(text)) {
            if (findings.none { it.range == m.range }) {
                findings += Finding(
                    ruleId = ruleId,
                    range = m.range,
                    original = text.substring(m.range),
                    suggestions = listOf(m.groupValues[1]),
                    message = "Repeated word \"${text.substring(m.range)}\".",
                    severity = severity
                )
            }
        }
        return findings
    }
}
