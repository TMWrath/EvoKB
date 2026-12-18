package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. 1990's (decade, should be 1990s) vs plural apple's.
 * Letter plurals (p's, q's) allowlisted.
 */
class ApostrophePossessiveVsPluralRule : GrammarRule {
    override val ruleId = "apostrophe-possessive-vs-plural"
    override val severity = Severity.WARNING
    override val displayName = "Apostrophe misuse"

    private val letterPlurals = setOf("p", "q", "a", "i", "u", "n", "m")

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // Decade: NUMBER's → NUMBERs
        val decadePattern = Regex("""\b(\d{2,4})'s\b""")
        for (m in decadePattern.findAll(text)) {
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.last,
                original = text.substring(m.range.first..m.range.last),
                suggestions = listOf("${m.groupValues[1]}s"),
                message = "Decades don't use apostrophes. Use \"${m.groupValues[1]}s\".",
                severity = severity
            )
        }
        // Letter plurals allowlist: "p's and q's", "a's", "i's"
        // No flag needed.
        // Plural 's: WORD's where WORD is not possessive → check if next word is noun
        // Heuristic: if WORD's is followed by a verb or punctuation (not a noun), it's plural.
        val pattern = Regex("""\b([A-Za-z]+)'s\b""")
        val contractions = setOf("it", "he", "she", "that", "there", "what", "who", "how", "where", "when", "why", "let", "you", "we", "they", "i")
        for (m in pattern.findAll(text)) {
            // Skip if it's a decade (already handled)
            if (m.groupValues[1].all { it.isDigit() }) continue
            // Skip letter plurals
            if (m.groupValues[1].length == 1 && m.groupValues[1].lowercase() in letterPlurals) continue
            // Skip common contractions (It's, He's, She's, That's, etc.)
            if (m.groupValues[1].lowercase() in contractions) continue
            // Check next word
            val afterEnd = m.range.last + 1
            if (afterEnd >= text.length) continue
            val nextStart = skipWs(text, afterEnd)
            if (nextStart >= text.length) continue
            val nextWord = readWord(text, nextStart).lowercase()
            // If next word is a verb (is, was, are, were, has, have, runs, jumps, ...)
            // → it's a plural (apples are red)
            val verbAfter = setOf(
                "is", "are", "was", "were", "be", "been", "being",
                "has", "have", "had",
                "run", "runs", "running", "jump", "jumps", "jumping",
                "sit", "sits", "sitting", "stand", "stands", "standing",
                "fly", "flies", "flying", "swim", "swims", "swimming",
                "fall", "falls", "falling", "grow", "grows", "growing",
                "lie", "lies", "lying", "lay", "lays", "laying",
                "do", "does", "did", "go", "goes", "went", "gone",
                "come", "comes", "came", "leaves", "left",
                "make", "makes", "made", "take", "takes", "took"
            )
            // Common plural indicators
            val pluralIndicators = setOf("are", "were", "have", "do", "go", "many", "several", "lots")
            if (nextWord in verbAfter || nextWord in pluralIndicators) {
                val word = m.groupValues[1]
                findings += Finding(
                    ruleId = ruleId,
                    range = m.range.first..m.range.last,
                    original = text.substring(m.range.first..m.range.last),
                    suggestions = listOf("${word}s"),
                    message = "Plural, not possessive. Use \"${word}s\".",
                    severity = severity
                )
            }
        }
        // A short locative phrase may separate the plural noun from its verb.
        val pluralWithPhrase = Regex("""(?i)\b([a-z]+)'s\s+(?:on|in)\s+(?:the\s+)?[a-z]+(?:\s+[a-z]+){0,2}\s+(?:are|were)\b""")
        for (m in pluralWithPhrase.findAll(text)) {
            val apostropheWord = Regex("""(?i)\b([a-z]+)'s\b""").find(m.value) ?: continue
            val start = m.range.first + apostropheWord.range.first
            val end = m.range.first + apostropheWord.range.last
            if (findings.none { it.range.first == start }) {
                val stem = apostropheWord.groupValues[1]
                findings += Finding(ruleId, start..end, text.substring(start..end), listOf("${stem}s"), "Plural, not possessive. Use \"${stem}s\".", severity)
            }
        }
        return findings
    }

    private fun skipWs(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun readWord(s: String, start: Int): String {
        val sb = StringBuilder()
        var i = start
        while (i < s.length && s[i].isLetter()) {
            sb.append(s[i]); i++
        }
        return sb.toString()
    }
}
