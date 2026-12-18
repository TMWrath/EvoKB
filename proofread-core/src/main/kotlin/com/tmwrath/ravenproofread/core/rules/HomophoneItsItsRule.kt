package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 1 ERROR. its vs it's confusion.
 *
 * Decision tree:
 * - "it's" + non-verb / end-of-sentence / starts-with-a-vowel-sound-noun → flag → "its"
 * - "its" + next word is a verb-form, or is "a"/"an"/"the"+noun → flag → "it's"
 * - "it's been/a/the/an" → always correct.
 */
class HomophoneItsItsRule : GrammarRule {
    override val ruleId = "homophone-its-its"
    override val severity = Severity.ERROR
    override val displayName = "its / it's"

    private val pattern = Regex("""(?i)\b(its|it['`’]s)\b""")
    // Common verb-like words that often follow a contraction ("it's raining" etc).
    private val afterItsVerbAllowlist = setOf(
        "been", "a", "an", "the", "is", "was", "will", "would", "should",
        "going", "got", "getting", "like", "seems", "appears", "looks",
        "raining", "snowing", "cold", "hot", "nice", "fine", "ok", "okay",
        "true", "false", "real", "important", "possible", "unlikely",
        "raining", "sunny", "cloudy", "windy", "stormy",
        "time", "morning", "evening", "afternoon", "night",
        "my", "your", "his", "her", "their", "our",
        "so", "very", "really", "quite", "just", "only",
        "not", "no", "never"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in pattern.findAll(text)) {
            val word = m.value
            val start = m.range.first
            val end = m.range.last
            // Look at the next word
            val afterStart = end + 1
            if (afterStart >= text.length) continue
            // Skip whitespace
            val nextWordStart = skipWhitespace(text, afterStart)
            if (nextWordStart >= text.length) {
                // End of input — "its" at end of sentence should be "it's"
                if (word.equals("its", ignoreCase = true)) {
                    findings += makeFinding(start, end, word, "it's", text)
                }
                continue
            }
            val nextWord = readWord(text, nextWordStart)
            val lower = word.lowercase().replace('`', '\'').replace('’', '\'')

            when (lower) {
                "it's" -> {
                    // If next word is a verb-form OR a strong "its" context (a/an/vowel noun), flag
                    val nextLower = nextWord.lowercase()
                    val looksLikeVerb = nextLower !in afterItsVerbAllowlist
                    if (looksLikeVerb && !Regex("""(?i)^[a-z]+['’]s$""").matches(nextWord)) {
                        findings += makeFinding(start, end, word, "its", text)
                    }
                }
                "its" -> {
                    // If next word is "a/an/the + vowel noun" → suggest "it's"
                    val nextLower = nextWord.lowercase()
                    if (nextLower == "a" || nextLower == "an" || nextLower == "the") {
                        findings += makeFinding(start, end, word, "it's", text)
                    }
                }
            }
        }
        return findings
    }

    private fun makeFinding(start: Int, end: Int, original: String, suggestion: String, text: String) =
        Finding(
            ruleId = ruleId,
            range = start..end,
            original = text.substring(start..end),
            suggestions = listOf(suggestion),
            message = "Did you mean \"$suggestion\"?",
            severity = severity
        )

    private fun skipWhitespace(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun readWord(s: String, start: Int): String {
        val sb = StringBuilder()
        var i = start
        while (i < s.length && (s[i].isLetter() || s[i] == '\'' || s[i] == '’')) {
            sb.append(s[i]); i++
        }
        return sb.toString()
    }
}
