package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 1 ERROR. Wrong article before vowel sound ("a apple" should be "an apple").
 *
 * Sound-based, not letter-based. Ships with ~30 exception words; extensible.
 */
class ArticleAAnRule : GrammarRule {
    override val ruleId = "article-a-an"
    override val severity = Severity.ERROR
    override val displayName = "a / an"

    // Silent h: "an" before these
    // Silent h: expect "an"
    private val silentH = setOf("honest", "honor", "honour", "honorable", "heir", "hourly", "hour", "herb")

    // yu-sound (starts with consonant letter but vowel sound): "a" before these
    private val yuSound = setOf(
        "university", "unique", "user", "european", "ewe", "ubiquitous",
        "unanimous", "universal", "united", "usual", "utility",
        "one", "once"
    )

    // Words that start with vowel SOUND (so "a apple" is wrong)
    private val vowelStart = setOf(
        "apple", "elephant", "iguana", "octopus", "umbrella", "egg", "ink", "orange",
        "ant", "owl", "ear", "eye", "hour", "honest", "honor", "heir"
    )

    // Words that start with CONSONANT sound (so "an cat" is wrong)
    private val consonantStart = setOf(
        "cat", "dog", "pig", "book", "table", "car", "house", "horse", "user",
        "university", "unique", "european", "one", "once"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // Match " a " or " an " or " A " or " An " or " AN " or " A "
        val pattern = Regex("""(?i)\b(a|an)\s+([A-Za-z']+)""")
        for (m in pattern.findAll(text)) {
            val article = m.groupValues[1]
            val nextWord = m.groupValues[2]
            val articleStart = m.range.first
            val articleEnd = articleStart + article.length - 1
            val articleLower = article.lowercase()
            val wordLower = nextWord.lowercase()

            // Exception table first
            val expectAn = when {
                wordLower in yuSound -> false  // consonant y-sound takes "a"
                wordLower in silentH -> true
                wordLower in vowelStart -> true
                else -> startsWithVowelLetter(wordLower)
            }
            val expectA = when {
                wordLower in yuSound -> true
                wordLower in silentH -> false
                wordLower in consonantStart -> true
                else -> !startsWithVowelLetter(wordLower)
            }

            // Article "a" before vowel sound → should be "an"
            if (articleLower == "a" && expectAn) {
                findings += makeFinding(articleStart, articleEnd, text, "an")
            }
            // Article "an" before consonant sound → should be "a"
            else if (articleLower == "an" && expectA && wordLower !in silentH && wordLower !in vowelStart) {
                findings += makeFinding(articleStart, articleEnd, text, "a")
            }
        }
        return findings
    }

    private fun startsWithVowelLetter(word: String): Boolean {
        if (word.isEmpty()) return false
        return word[0] in "aeiouAEIOU"
    }

    private fun makeFinding(start: Int, end: Int, text: String, suggestion: String) =
        Finding(
            ruleId = ruleId,
            range = start..end,
            original = text.substring(start..end),
            suggestions = listOf(suggestion),
            message = "Use \"$suggestion\" before a word starting with a vowel sound.",
            severity = severity
        )
}
