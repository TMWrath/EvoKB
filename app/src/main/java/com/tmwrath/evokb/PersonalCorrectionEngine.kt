package com.tmwrath.evokb

/**
 * Bridge between Tyler/Telegram-observed typo patterns and EvoKB correction.
 *
 * Conservative rule: only high-confidence examples autocorrect. Ambiguous real words are
 * suggestion-only so EvoKB does not clobber intentional words like "van" or "son".
 */
object PersonalCorrectionEngine {
    private val highConfidenceAutocorrect = mapOf(
        "i" to "I",
        "im" to "I'm",
        "jow" to "how",
        "experince" to "experience",
        "lokks" to "looks",
        "vreak" to "break",
        "kore" to "more",
        "ol" to "ok",
        "teh" to "the",
        "adn" to "and",
        "taht" to "that",
        "thsi" to "this",
        "becuase" to "because",
        "definately" to "definitely",
        "seperate" to "separate",
        "recieve" to "receive",
        "wierd" to "weird",
        "didnt" to "didn't",
        "dont" to "don't",
        "doesnt" to "doesn't",
        "isnt" to "isn't",
        "arent" to "aren't",
        "wasnt" to "wasn't",
        "werent" to "weren't",
        "hasnt" to "hasn't",
        "havent" to "haven't",
        "hadnt" to "hadn't",
        "wouldnt" to "wouldn't",
        "couldnt" to "couldn't",
        "shouldnt" to "shouldn't",
        "youre" to "you're",
        "theyre" to "they're",
        "weve" to "we've",
        "theyve" to "they've",
        "youd" to "you'd",
        "theyd" to "they'd",
        "youll" to "you'll",
        "theyll" to "they'll"
    )

    private val phraseAutocorrect = mapOf(
        "syn cs" to "sync"
    )

    private val suggestionOnly = mapOf(
        "van" to "can",
        "son" to "so",
        "lets" to "let's",
        "ok" to "Okay",
        "issue" to "an issue",
        // Real but uncommon words; suggest only, never silently autocorrect.
        "cant" to "can't",
        "wont" to "won't"
    )

    fun autocorrectCandidate(rawWord: String): String? {
        val clean = normalize(rawWord)
        return highConfidenceAutocorrect[clean]
    }

    fun suggestionsFor(rawPrefix: String): List<String> {
        val clean = normalize(rawPrefix)
        if (clean.isEmpty()) return emptyList()
        val direct = highConfidenceAutocorrect[clean]
        val suggestionOnlyCandidate = suggestionOnly[clean]
        return listOfNotNull(direct, suggestionOnlyCandidate)
            .distinctBy { it.lowercase() }
    }

    fun phraseAutocorrectCandidate(rawTextBeforeCursor: String): PhraseCorrection? {
        val suffix = rawTextBeforeCursor.takeLast(32)
        val normalizedSuffix = suffix.lowercase()
        val match = phraseAutocorrect.entries
            .firstOrNull { normalizedSuffix.endsWith(it.key) }
            ?: return null
        val rawOriginal = suffix.takeLast(match.key.length)
        return PhraseCorrection(original = rawOriginal, replacement = match.value)
    }

    private fun normalize(raw: String): String {
        return raw.lowercase().filter { it in 'a'..'z' }
    }
}

data class PhraseCorrection(val original: String, val replacement: String)
