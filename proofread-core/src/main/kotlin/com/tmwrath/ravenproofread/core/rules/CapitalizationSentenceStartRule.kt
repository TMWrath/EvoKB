package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Flags lowercase starts after sentence punctuation and lowercase dialogue openings. */
class CapitalizationSentenceStartRule : GrammarRule {
    override val ruleId = "capitalization-sentence-start"
    override val severity = Severity.WARNING
    override val displayName = "Sentence capitalization"

    private val abbreviations = setOf("mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs", "etc")
    private val dialogueTags = setOf(
        "said", "asked", "answered", "replied", "whispered", "shouted", "yelled",
        "murmured", "muttered", "cried", "called", "added", "continued"
    )
    private val dialoguePronouns = setOf("he", "she", "they", "we", "i")
    private val tokenRegex = Regex("""\b[A-Za-z']+\b""")

    override fun check(text: String): List<Finding> {
        val tokens = tokenRegex.findAll(text).toList()
        if (tokens.isEmpty()) return emptyList()
        val starts = linkedSetOf<Int>()
        val unexpectedUppercase = linkedSetOf<Int>()
        val continuedDialoguePrefix = Regex(
            """[”\"]\s+(?:I|you|he|she|it|we|they|[A-Z][a-z]+)\s+(?:said|asked|answered|replied|whispered|shouted|yelled|murmured|muttered|cried|called|added|continued),\s+[“\"]\s*$""",
            RegexOption.IGNORE_CASE
        )

        // The first lexical token begins the document, including a quoted opening.
        starts += 0

        for ((index, token) in tokens.withIndex()) {
            // A lowercase attribution after closing dialogue punctuation is not
            // a new sentence: “Who sent you?” she asked.
            if (token.value.lowercase() in dialoguePronouns &&
                tokens.getOrNull(index + 1)?.value?.lowercase() in dialogueTags
            ) {
                var closingQuote = token.range.first - 1
                while (closingQuote >= 0 && text[closingQuote].isWhitespace()) closingQuote--
                if (closingQuote >= 0 &&
                    text[closingQuote] in setOf('"', '\'', '\u201d', '\u2019')
                ) continue
            }
            // A quote opening at document start or after clause punctuation begins dialogue.
            var quote = token.range.first - 1
            while (quote >= 0 && text[quote].isWhitespace()) quote--
            if (quote >= 0 && text[quote] in setOf('"', '\u201c')) {
                var beforeQuote = quote - 1
                while (beforeQuote >= 0 && text[beforeQuote].isWhitespace()) beforeQuote--
                val isResumedDialogue = continuedDialoguePrefix.containsMatchIn(text.substring(0, token.range.first))
                if (!isResumedDialogue && (beforeQuote < 0 || text[beforeQuote] in ",:;.!?")) starts += index
            }
            if (index == 0) continue
            var p = token.range.first - 1
            while (p >= 0 && text[p].isWhitespace()) p--
            while (p >= 0 && text[p] in "\"'\u201c\u201d\u2018\u2019") p--
            if (p < 0) continue

            if (text[p] == '.' || text[p] == '!' || text[p] == '?') {
                // A lowercase attribution after closing dialogue punctuation is not
                // a new sentence: “Who sent you?” she asked.
                val betweenPunctuationAndToken = text.substring(p + 1, token.range.first)
                if (betweenPunctuationAndToken.any { it in "\"'\u201d\u2019" } &&
                    token.value.lowercase() in dialogueTags
                ) continue
                // An ellipsis is continuation punctuation, not a sentence boundary.
                if (text[p] == '.' && p >= 2 && text.substring(p - 2, p + 1) == "...") continue
                if (text[p] == '.' && isProtectedInlinePeriod(text, p)) continue
                val previous = tokens[index - 1]
                if (text[p] == '.' && previous.value.lowercase() in abbreviations) continue
                if (text[p] == '.' && Regex("""(?:[A-Z]\.){2,}$""").containsMatchIn(text.substring(0, p + 1))) continue
                starts += index
            } else if (text[p] == ',' || text[p] == ':' || text[p] == ';') {
                // Opening dialogue after ordinary clause punctuation starts with a capital.
                val between = text.substring(p + 1, token.range.first)
                val trimmed = between.trimStart()
                if ((trimmed.startsWith('"') || trimmed.startsWith('\u201c')) && text.getOrNull(p + 1) !in setOf('"', '\u201d')) starts += index
            }
        }

        val commonMidSentenceWords = setOf("suddenly", "there", "neither", "before", "outside", "something")
        for ((index, token) in tokens.withIndex()) {
            if (index == 0 || token.value.length < 2 || !token.value.first().isUpperCase()) continue
            val isContinuedDialogueConjunction =
                token.value.lowercase() in setOf("and", "but") &&
                    continuedDialoguePrefix.containsMatchIn(text.substring(0, token.range.first))
            if (token.value.lowercase() !in commonMidSentenceWords && !isContinuedDialogueConjunction) continue
            var p = token.range.first - 1
            while (p >= 0 && text[p].isWhitespace()) p--
            while (p >= 0 && text[p] in "\"'\u201c\u201d\u2018\u2019") p--
            if (p >= 0 && text[p] !in ".!?") {
                starts += index
                unexpectedUppercase += index
            }
        }

        return starts.mapNotNull { index ->
            val token = tokens[index]
            val isUnexpectedUppercase = index in unexpectedUppercase
            if (!token.value.first().isLowerCase() && !isUnexpectedUppercase) return@mapNotNull null
            val beforeToken = text.substring(0, token.range.first).trimEnd()
            if (token.value.lowercase() in dialoguePronouns &&
                tokens.getOrNull(index + 1)?.value?.lowercase() in dialogueTags &&
                beforeToken.lastOrNull() in setOf('"', '\'', '\u201d', '\u2019')
            ) return@mapNotNull null
            Finding(
                ruleId = ruleId,
                range = token.range.first..token.range.last,
                original = token.value,
                suggestions = listOf(if (isUnexpectedUppercase) token.value.lowercase() else token.value.replaceFirstChar { it.uppercaseChar() }),
                message = if (isUnexpectedUppercase) "This word should not be capitalized mid-sentence." else "Sentence should start with a capital letter.",
                severity = severity
            )
        }
    }

    private fun isProtectedInlinePeriod(text: String, period: Int): Boolean {
        if (text.getOrNull(period - 1)?.isDigit() == true && text.getOrNull(period + 1)?.isDigit() == true) {
            return true
        }
        val segmentStart = text.lastIndexOfAny(charArrayOf(' ', '\t', '\n'), period - 1).let { it + 1 }
        val nextWhitespace = text.indexOfAny(charArrayOf(' ', '\t', '\n'), period + 1)
        val segmentEnd = if (nextWhitespace < 0) text.length else nextWhitespace
        val segment = text.substring(segmentStart, segmentEnd)
        return "://" in segment || '@' in segment
    }
}
