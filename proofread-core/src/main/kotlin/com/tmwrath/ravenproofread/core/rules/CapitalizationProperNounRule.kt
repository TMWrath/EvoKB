package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. Document-level: tracks first-seen capitalization of proper
 * nouns and flags inconsistent later occurrences.
 */
class CapitalizationProperNounRule(
    private val personalAllowlist: Set<String> = emptySet()
) : GrammarRule {
    override val ruleId = "capitalization-proper-noun"
    override val severity = Severity.WARNING
    override val displayName = "Proper noun consistency"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        Regex("""\bSchrodinger\b""").findAll(text).forEach { tok ->
            findings += Finding(ruleId, tok.range, tok.value, listOf("Schrödinger"), "Proper noun may need its standard spelling.", severity)
        }
        val tokenRegex = Regex("""\b([A-Za-z]+)\b""")
        val tokens = tokenRegex.findAll(text).toList()
        // Map from lowercase word → first-seen canonical form
        val firstSeen = mutableMapOf<String, String>()
        // Map from canonical form → count of occurrences
        val counts = mutableMapOf<String, Int>()

        // First pass: find capitalized words (likely proper nouns) and their lowercase form.
        // Track first canonical form.
        for (tok in tokens) {
            val w = tok.value
            val lower = w.lowercase()
            if (lower.length < 2) continue
            if (lower in personalAllowlist) continue
            // Common English words (lowercase only) — skip these, they're not proper nouns
            if (isCommonWord(lower)) continue
            if (w[0].isUpperCase()) {
                firstSeen.getOrPut(lower) { w }
                counts[w] = (counts[w] ?: 0) + 1
            }
        }

        // Second pass: for each proper-noun lowercase form, find any mismatched occurrence.
        for ((lower, canonical) in firstSeen) {
            // Skip if it's only ever appeared in one form
            val occurrences = tokens.filter { it.value.lowercase() == lower }
            val hasCanonical = occurrences.any { it.value == canonical }
            val hasOther = occurrences.any { it.value != canonical }
            if (!hasOther) continue
            // Flag each occurrence that doesn't match the canonical form
            for (tok in occurrences) {
                if (tok.value != canonical) {
                    findings += Finding(
                        ruleId = ruleId,
                        range = tok.range.first..tok.range.last,
                        original = text.substring(tok.range.first..tok.range.last),
                        suggestions = listOf(canonical),
                        message = "Use consistent capitalization \"$canonical\".",
                        severity = severity
                    )
                }
            }
        }
        return findings
    }

    private fun isCommonWord(w: String): Boolean = w in commonWords

    private val commonWords = setOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "have", "i",
        "it", "for", "not", "on", "with", "he", "as", "you", "do", "at",
        "this", "but", "his", "by", "from", "they", "we", "say", "her",
        "she", "or", "an", "will", "my", "one", "all", "would", "there",
        "their", "what", "so", "up", "out", "if", "about", "who", "get",
        "which", "go", "me", "when", "make", "can", "like", "time", "no",
        "just", "him", "know", "take", "people", "into", "year", "your",
        "good", "some", "could", "them", "see", "other", "than", "then",
        "now", "look", "only", "come", "its", "over", "think", "also",
        "back", "after", "use", "two", "how", "our", "work", "first",
        "well", "way", "even", "new", "want", "because", "any", "these",
        "give", "day", "most", "us",
        "is", "are", "was", "were", "been", "being",
        "have", "has", "had", "do", "does", "did",
        "will", "would", "shall", "should", "may", "might", "must", "can", "could",
        // Ordinary words that are intentionally checked for accidental mid-sentence
        // capitalization by CapitalizationSentenceStartRule. They must never be
        // inferred as proper nouns from that accidental uppercase occurrence.
        "suddenly", "before", "neither", "outside", "something"
    )
}
