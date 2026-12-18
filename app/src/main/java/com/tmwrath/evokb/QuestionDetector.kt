package com.tmwrath.evokb

import com.tmwrath.ravenproofread.core.InformalQuestionClassifier

object QuestionDetector {

    private val QUESTION_STARTERS = setOf(
        "who", "what", "when", "where", "why", "how",
        "do", "does", "did",
        "can", "could", "would", "should", "will",
        "is", "are", "am", "was", "were",
        "have", "has", "had"
    )

    // Discourse/interjection words that may precede a question starter
    private val LEADING_INTERJECTIONS = setOf(
        "oh", "so", "well", "hey", "wait", "ok", "okay", "hmm"
    )

    private val STANDALONE_GREETINGS = setOf(
        "hey", "hi", "hello", "yo",
        "good morning", "good afternoon", "good evening"
    )

    // Tag-question tokens: "You shouldn't do that, right"
    private val TAG_QUESTION_TOKENS = setOf(
        "right", "correct", "okay", "ok", "yeah", "yes", "no"
    )
    // Require at least this many words before the tag token to avoid false positives
    private const val MIN_WORDS_BEFORE_TAG = 3

    // Compiled once: shouldEndWithQuestionMark runs on the space-commit typing path.
    private val WHITESPACE = Regex("\\s+")

    fun shouldEndWithQuestionMark(textBeforeCursor: String): Boolean {
        val text = textBeforeCursor.trimEnd()
        if (text.isEmpty()) return false
        if (text.last() in ".!?") return false

        val sentence = currentSentence(text).trim().lowercase()
        if (sentence.isEmpty()) return false

        if (InformalQuestionClassifier.isQuestion(sentence)) return true
        if (sentence.startsWith("is there")) return true

        val firstWord = sentence.takeWhile { it.isLetter() }
        if (firstWord in QUESTION_STARTERS) return true

        // "Oh did you know" / "So can you help" — skip leading interjection then recheck
        if (firstWord in LEADING_INTERJECTIONS) {
            val rest = sentence.substring(firstWord.length).trimStart()
            if (rest.startsWith("is there")) return true
            val restFirstWord = rest.takeWhile { it.isLetter() }
            if (restFirstWord.isNotEmpty() && restFirstWord in QUESTION_STARTERS) return true
        }

        // When a standalone greeting precedes a comma-like separator, also examine the clause after it.
        // Some keyboards/Telegram paths may produce U+201A (‚) while testing comma behavior.
        val lastComma = sentence.indexOfLast { it == ',' || it == '‚' }
        if (lastComma >= 0) {
            val beforeComma = sentence.substring(0, lastComma).trim()
            if (beforeComma in STANDALONE_GREETINGS) {
                val clauseAfterComma = sentence.substring(lastComma + 1).trim()
                if (clauseAfterComma.startsWith("is there")) return true
                val clauseFirstWord = clauseAfterComma.takeWhile { it.isLetter() }
                if (clauseFirstWord in QUESTION_STARTERS) return true
            }
        }

        // Tag-question detection: "You know you shouldn't do that right"
        val words = sentence.split(WHITESPACE).filter { it.isNotEmpty() }
        if (words.size >= MIN_WORDS_BEFORE_TAG + 1) {
            val lastWord = words.last().trimEnd { !it.isLetter() }
            if (lastWord in TAG_QUESTION_TOKENS) return true
        }

        return false
    }

    fun shouldInsertCommaAfterGreeting(textBeforeCursor: String): Boolean {
        val text = textBeforeCursor.trimEnd()
        if (text.isEmpty()) return false
        if (text.last() in ".,!?‚") return false

        val sentence = currentSentence(text).trim().lowercase()
        return sentence in STANDALONE_GREETINGS
    }

    private fun currentSentence(text: String): String {
        val lastBoundary = text.indexOfLast { it == '.' || it == '!' || it == '?' }
        return if (lastBoundary >= 0) text.substring(lastBoundary + 1) else text
    }
}
