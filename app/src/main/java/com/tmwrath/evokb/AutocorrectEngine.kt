package com.tmwrath.evokb

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Deterministic, frequency-aware autocorrect ranker.
 *
 * The design follows the conventional noisy-channel shape used by open-source spell checkers:
 * generate a bounded edit-distance vocabulary, estimate the keyboard error cost, then combine
 * that likelihood with word frequency and optional previous-word context. The implementation is
 * original to EvoKB; see docs/AUTOCORRECT.md for the ideas and projects consulted.
 */
object AutocorrectEngine {
    private const val MAX_WORD_LENGTH = 18
    private const val MAX_RAW_COST = 2.35

    private data class Point(val x: Double, val y: Double)

    private data class RankedCandidate(
        val word: String,
        val score: Double,
        val editCost: Double,
        val frequencyRank: Int
    )

    private val keyCoords = buildMap {
        "qwertyuiop".forEachIndexed { index, c -> put(c, Point(index.toDouble(), 0.0)) }
        "asdfghjkl".forEachIndexed { index, c -> put(c, Point(index + 0.5, 1.0)) }
        "zxcvbnm".forEachIndexed { index, c -> put(c, Point(index + 1.0, 2.0)) }
    }

    fun candidate(
        word: String,
        suggestionLengthBuckets: Map<Int, List<String>>,
        rankedCommonWords: Map<String, Int>,
        commonAutocorrectWords: List<String>,
        protectedWords: Set<String> = emptySet(),
        previousWord: String? = null,
        contextualRanks: Map<String, Int> = emptyMap()
    ): String? = candidates(
        word = word,
        suggestionLengthBuckets = suggestionLengthBuckets,
        rankedCommonWords = rankedCommonWords,
        commonAutocorrectWords = commonAutocorrectWords,
        protectedWords = protectedWords,
        previousWord = previousWord,
        contextualRanks = contextualRanks,
        limit = 1
    ).firstOrNull()

    fun candidates(
        word: String,
        suggestionLengthBuckets: Map<Int, List<String>>,
        rankedCommonWords: Map<String, Int>,
        commonAutocorrectWords: List<String>,
        protectedWords: Set<String> = emptySet(),
        previousWord: String? = null,
        contextualRanks: Map<String, Int> = emptyMap(),
        limit: Int
    ): List<String> {
        val input = word.lowercase()
        if (limit <= 0 || input.length !in 2..MAX_WORD_LENGTH || input in protectedWords) return emptyList()
        if (input.any { it !in 'a'..'z' }) return emptyList()
        // A correction target must be stable when typed again; callers must not need
        // a second protection set to prevent valid ranked words changing into neighbours.
        if (input in rankedCommonWords) return emptyList()

        val maxLengthDelta = if (input.length >= 6) 2 else 1
        // Probe one-edit neighbours by hash lookup before visiting length buckets.
        // Ordinary typing errors should score dozens of words, not the whole dictionary.
        val neighbours = linkedSetOf<String>()
        fun offer(value: String) { if (value in rankedCommonWords) neighbours.add(value) }
        for (i in input.indices) {
            offer(input.removeRange(i, i + 1))
            for (c in 'a'..'z') if (c != input[i]) offer(input.substring(0, i) + c + input.substring(i + 1))
            if (i + 1 < input.length) offer(input.substring(0, i) + input[i + 1] + input[i] + input.substring(i + 2))
        }
        for (i in 0..input.length) for (c in 'a'..'z') offer(input.substring(0, i) + c + input.substring(i))
        val vocabulary = (if (neighbours.isNotEmpty()) neighbours.asSequence() else sequence {
            for (length in (input.length - maxLengthDelta)..(input.length + maxLengthDelta)) {
                yieldAll(suggestionLengthBuckets[length].orEmpty())
            }
            yieldAll(commonAutocorrectWords)
        })
            .map { it.lowercase() }
            .filter { candidate ->
                candidate != input &&
                    candidate.length in 2..MAX_WORD_LENGTH &&
                    candidate.all { it in 'a'..'z' } &&
                    candidate in rankedCommonWords
            }
            .distinct()

        val scratch = Array(3) { DoubleArray(MAX_WORD_LENGTH + 1) }
        val ranked = vocabulary.mapNotNull { candidate ->
            val editCost = weightedDamerauLevenshtein(input, candidate, MAX_RAW_COST, scratch)
            if (!isPlausible(input, candidate, editCost)) return@mapNotNull null
            val frequencyRank = rankedCommonWords[candidate] ?: Int.MAX_VALUE
            RankedCandidate(
                word = candidate,
                score = combinedScore(
                    input = input,
                    candidate = candidate,
                    editCost = editCost,
                    frequencyRank = frequencyRank,
                    previousWord = previousWord,
                    contextualRank = contextualRanks[candidate]
                ),
                editCost = editCost,
                frequencyRank = frequencyRank
            )
        }.sortedWith(
            compareBy<RankedCandidate> { it.score }
                .thenBy { it.editCost }
                .thenBy { it.frequencyRank }
                .thenBy { it.word }
        ).toList()

        if (ranked.isEmpty()) return emptyList()
        val best = ranked.first()
        if (!hasEnoughConfidence(input, best, ranked.getOrNull(1))) return emptyList()
        return ranked.take(limit).map { it.word }
    }

    private fun combinedScore(
        input: String,
        candidate: String,
        editCost: Double,
        frequencyRank: Int,
        previousWord: String?,
        contextualRank: Int?
    ): Double {
        val length = max(input.length, candidate.length).coerceAtLeast(1)
        val normalizedEdit = editCost / length
        val prefixRatio = commonPrefixLength(input, candidate).toDouble() / minOf(input.length, candidate.length)
        val firstLetterBonus = if (input.first() == candidate.first()) 0.13 else 0.0
        val lastLetterBonus = if (input.last() == candidate.last()) 0.025 else 0.0
        val prefixBonus = prefixRatio * 0.12

        // Rank is zero-based and frequency ordered. Log scaling lets frequency settle close calls
        // without allowing a very common but visibly wrong word to beat a close keyboard match.
        val frequencyPenalty = ln(frequencyRank.coerceAtLeast(0) + 1.0) / 115.0
        val contextBonus = if (!previousWord.isNullOrBlank() && contextualRank != null) {
            0.18 / (1.0 + ln(contextualRank.coerceAtLeast(0) + 1.0))
        } else 0.0

        return normalizedEdit + frequencyPenalty - firstLetterBonus - lastLetterBonus - prefixBonus - contextBonus
    }

    private fun hasEnoughConfidence(
        input: String,
        best: RankedCandidate,
        runnerUp: RankedCandidate?
    ): Boolean {
        val normalizedCost = best.editCost / max(input.length, best.word.length)
        val threshold = when (input.length) {
            2, 3 -> 0.29
            4, 5 -> 0.31
            else -> 0.35
        }
        if (normalizedCost > threshold) return false
        // Alphabetical ordering is deterministic, but is not evidence of user intent.
        if (runnerUp != null && abs(runnerUp.score - best.score) < 0.000001) return false

        // Short words are easy to damage. Require either a strong edge match or a nearby-key /
        // transposition-quality edit. Longer words carry enough shape evidence on their own.
        if (input.length <= 3 && input.first() != best.word.first() && input.last() != best.word.last()) return false

        // Only reject a near tie when the best result is already at the loose edge of acceptance.
        // This keeps suggestion lists useful while preventing uncertain Space commits.
        if (runnerUp != null && normalizedCost > threshold * 0.82 && runnerUp.score - best.score < 0.025) return false
        return true
    }

    private fun isPlausible(input: String, candidate: String, editCost: Double): Boolean {
        if (editCost > MAX_RAW_COST) return false
        if (abs(input.length - candidate.length) > if (input.length >= 6) 2 else 1) return false
        val initialTransposition = input.length == candidate.length &&
            input[0] == candidate[1] && input[1] == candidate[0] &&
            input.substring(2) == candidate.substring(2)
        if (input.length <= 4 && input.first() != candidate.first() && !initialTransposition) return false
        return true
    }

    /** Optimal-string-alignment Damerau-Levenshtein with QWERTY-aware substitution costs. */
    private fun weightedDamerauLevenshtein(a: String, b: String, cutoff: Double, rows: Array<DoubleArray>): Double {
        if (abs(a.length - b.length).toDouble() > cutoff) return cutoff + 1.0
        for (j in 0..b.length) rows[0][j] = j.toDouble()

        for (i in 1..a.length) {
            rows[i % 3][0] = i.toDouble()
            var rowMin = Double.POSITIVE_INFINITY
            for (j in 1..b.length) {
                val substitution = rows[(i - 1) % 3][j - 1] + substitutionCost(a[i - 1], b[j - 1])
                var value = minOf(rows[(i - 1) % 3][j] + 1.0, rows[i % 3][j - 1] + 1.0, substitution)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = minOf(value, rows[(i - 2) % 3][j - 2] + 0.45)
                }
                rows[i % 3][j] = value
                rowMin = minOf(rowMin, value)
            }
            if (rowMin > cutoff && i > b.length + cutoff.toInt()) return cutoff + 1.0
        }
        return rows[a.length % 3][b.length]
    }

    private val substitutionCosts = DoubleArray(26 * 26) { index ->
        calculateSubstitutionCost('a' + index / 26, 'a' + index % 26)
    }

    private fun substitutionCost(a: Char, b: Char): Double = substitutionCosts[(a - 'a') * 26 + (b - 'a')]

    private fun calculateSubstitutionCost(a: Char, b: Char): Double {
        if (a == b) return 0.0
        val left = keyCoords[a] ?: return 1.15
        val right = keyCoords[b] ?: return 1.15
        val distance = sqrt((left.x - right.x) * (left.x - right.x) + (left.y - right.y) * (left.y - right.y))
        return when {
            distance <= 1.15 -> 0.55
            distance <= 2.10 -> 0.82
            else -> 1.15
        }
    }

    private fun commonPrefixLength(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var length = 0
        while (length < limit && a[length] == b[length]) length++
        return length
    }
}
