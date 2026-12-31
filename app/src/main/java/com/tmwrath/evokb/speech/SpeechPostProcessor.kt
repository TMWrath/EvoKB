package com.tmwrath.evokb.speech

import android.content.Context

/**
 * Lightweight post-processing for dictated text before it is committed by the IME.
 *
 * This intentionally stays conservative: it corrects a small set of common
 * rhotacism/STT confusions only when the whole token is a known safe miss-hearing,
 * preserving Tyler's wording instead of trying to "polish" the sentence.
 */
object SpeechPostProcessor {
    private val rhotacismCorrections = mapOf(
        "vewy" to "very",
        "sowwy" to "sorry",
        "thwee" to "three",
        "fwee" to "free",
        "fwiend" to "friend",
        "fwiends" to "friends",
        "bweak" to "break",
        "bwoke" to "broke",
        "bwoken" to "broken",
        "bwother" to "brother",
        "bwain" to "brain",
        "bwight" to "bright",
        "pwoblem" to "problem",
        "pwoblems" to "problems",
        "pwobably" to "probably",
        "pwetty" to "pretty",
        "pwease" to "please",
        "pwess" to "press",
        "pwivate" to "private",
        "gwoup" to "group",
        "gwoups" to "groups",
        "gween" to "green",
        "gwow" to "grow",
        "gwowing" to "growing",
        "cwazy" to "crazy",
        "cweate" to "create",
        "cweated" to "created",
        "cweating" to "creating",
        "cwedit" to "credit",
        "twuck" to "truck",
        "twue" to "true",
        "twuly" to "truly",
        "twouble" to "trouble",
        "dwive" to "drive",
        "dwiver" to "driver",
        "dwagon" to "dragon",
        "fwom" to "from",
        "fwont" to "front",
        "fwame" to "frame",
        "wight" to "right",
        "wun" to "run",
        "wunning" to "running",
        "wed" to "red",
        "wead" to "read",
        "weady" to "ready",
        "wemember" to "remember",
        "wetry" to "retry",
        "wetrying" to "retrying",
        "wedo" to "redo",
        "woute" to "route",
        "wule" to "rule",
        "wules" to "rules",
        "willy" to "really",
        "wayne" to "rain",
        "waining" to "raining",
        "wained" to "rained",
        "aphewion" to "Aphelion",
        "aphelion" to "Aphelion",
        "evo kb" to "EvoKB",
        "evokb" to "EvoKB",
        "nexus point" to "Nexus Point"
    )

    private val fruitWords = setOf(
        "apple", "apples", "banana", "bananas", "pear", "pears", "peach", "peaches",
        "orange", "oranges", "mango", "mangos", "mangoes", "avocado", "avocados",
        "tomato", "tomatoes", "fruit", "fruits", "melon", "melons", "berry", "berries"
    )

    /**
     * Processes a transcript using only the built-in correction map.
     * Kept for tests and contexts without a [Context].
     */
    fun process(raw: String): String = process(raw, emptyMap())

    /**
     * Live entry point used by the IME: layers the user's taught corrections
     * (from [RhotacismCorrections]) on top of the built-in map so anything
     * learned in the Rhotacism Trainer applies immediately.
     */
    fun process(context: Context, raw: String): String =
        if (com.tmwrath.evokb.KeyboardPrefs.trainerEnabled(context)) process(raw, RhotacismCorrections.all(context)) else raw

    private fun process(raw: String, userCorrections: Map<String, String>): String {
        if (raw.isBlank()) return raw
        val phraseFixed = applyPhraseCorrections(raw.trim())
        val tokenFixed = TOKEN_REGEX.replace(phraseFixed) { match ->
            val token = match.value
            val key = token.lowercase()
            // User-taught corrections win over the built-in map.
            val corrected = userCorrections[key] ?: rhotacismCorrections[key] ?: return@replace token
            corrected.matchCapitalizationFrom(token)
        }
        return applyContextualCorrections(tokenFixed)
    }

    private fun applyPhraseCorrections(text: String): String {
        var out = text
        listOf("evo kb" to "EvoKB", "nexus point" to "Nexus Point", "see ch" to "speech").forEach { (from, to) ->
            out = out.replace(Regex("\\b${Regex.escape(from)}\\b", RegexOption.IGNORE_CASE), to)
        }
        return out
    }

    private fun applyContextualCorrections(text: String): String {
        val tokens = TOKEN_REGEX.findAll(text).toList()
        if (tokens.isEmpty()) return text
        val replacements = mutableListOf<Pair<IntRange, String>>()
        tokens.forEachIndexed { index, match ->
            if (!match.value.equals("white", ignoreCase = true)) return@forEachIndexed
            val nearbyFruit = ((index - 4).coerceAtLeast(0)..(index + 2).coerceAtMost(tokens.lastIndex))
                .any { tokens[it].value.lowercase() in fruitWords }
            if (nearbyFruit) {
                replacements += match.range to "ripe".matchCapitalizationFrom(match.value)
            }
        }
        if (replacements.isEmpty()) return text
        val out = StringBuilder(text)
        replacements.asReversed().forEach { (range, replacement) ->
            out.replace(range.first, range.last + 1, replacement)
        }
        return out.toString()
    }

    private fun String.matchCapitalizationFrom(original: String): String = when {
        this == "Aphelion" || this == "EvoKB" || this == "Nexus Point" -> this
        original.all { !it.isLetter() || it.isUpperCase() } -> uppercase()
        original.firstOrNull()?.isUpperCase() == true -> replaceFirstChar { it.uppercaseChar() }
        else -> this
    }

    private val TOKEN_REGEX = Regex("[A-Za-z]+(?:'[A-Za-z]+)?")
}
