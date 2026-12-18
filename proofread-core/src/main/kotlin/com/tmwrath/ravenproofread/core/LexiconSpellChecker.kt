package com.tmwrath.ravenproofread.core

import java.util.Locale

/**
 * Vocabulary-backed spelling checker shared by every Raven proofread consumer.
 *
 * The lexicon is supplied by the host so Android apps can use a large bundled dictionary while
 * tests and desktop consumers can provide their own ranked vocabulary. Words are stored in a trie;
 * suggestions are found with a bounded Damerau-Levenshtein traversal rather than a full dictionary scan.
 */
class LexiconSpellChecker(
    rankedWords: Iterable<String>,
    protectedWords: Set<String> = emptySet(),
    private val maxSuggestions: Int = 3,
    // Host-owned, mutable dictionary policy; don't freeze it into the process-long trie.
    private val suppressSpelling: (word: String, knownCorrection: String?) -> Boolean = { _, _ -> false }
) : SpellChecker {
    private class Node {
        val children = linkedMapOf<Char, Node>()
        var rank: Int? = null
    }

    private data class Candidate(val word: String, val distance: Int, val rank: Int)

    private val root = Node()
    private val protected = protectedWords.mapTo(hashSetOf()) { it.lowercase(Locale.ROOT) }

    init {
        rankedWords.forEachIndexed { rank, rawWord ->
            val word = rawWord.trim().lowercase(Locale.ROOT)
            if (word.length >= MIN_WORD_LENGTH && word.all(Char::isLetter)) {
                var node = root
                word.forEach { char -> node = node.children.getOrPut(char) { Node() } }
                if (node.rank == null) node.rank = rank
            }
        }
    }

    override fun check(text: String): List<Finding> = OfflineSpelling.words(text).mapNotNull { match ->
        val original = match.value
        val normalized = original.lowercase(Locale.ROOT)
        if (maxSuggestions <= 0 || normalized.length < MIN_WORD_LENGTH || normalized in protected) {
            return@mapNotNull null
        }

        val exact = OfflineSpelling.corrections[normalized]
        if (suppressSpelling(normalized, exact)) return@mapNotNull null
        val suggestions = if (exact != null) {
            listOf(OfflineSpelling.preserveCase(original, exact))
        } else {
            if (original.all(Char::isUpperCase) || contains(normalized)) return@mapNotNull null
            suggestions(normalized).map { OfflineSpelling.preserveCase(original, it.word) }
        }
        if (suggestions.isEmpty()) return@mapNotNull null
        Finding(
            ruleId = RULE_ID,
            range = match.range,
            original = original,
            suggestions = suggestions,
            message = "\"$original\" may be misspelled. Did you mean \"${suggestions.first()}\"?",
            severity = Severity.ERROR
        )
    }.toList()

    private fun contains(word: String): Boolean {
        var node = root
        word.forEach { char -> node = node.children[char] ?: return false }
        return node.rank != null
    }

    private fun suggestions(input: String): List<Candidate> {
        val maximumDistance = if (input.length <= 4) 1 else 2
        val initialRow = IntArray(input.length + 1) { it }
        val candidates = mutableListOf<Candidate>()
        root.children.forEach { (char, node) ->
            search(
                node = node,
                char = char,
                prefix = "",
                input = input,
                previousRow = initialRow,
                previousPreviousRow = null,
                previousChar = null,
                maximumDistance = maximumDistance,
                output = candidates
            )
        }
        return candidates.sortedWith(
            compareBy<Candidate> { it.distance }
                .thenBy { it.rank }
                .thenBy { it.word }
        ).take(maxSuggestions)
    }

    private fun search(
        node: Node,
        char: Char,
        prefix: String,
        input: String,
        previousRow: IntArray,
        previousPreviousRow: IntArray?,
        previousChar: Char?,
        maximumDistance: Int,
        output: MutableList<Candidate>
    ) {
        val word = prefix + char
        val row = IntArray(input.length + 1)
        row[0] = previousRow[0] + 1
        for (column in 1..input.length) {
            val insertion = row[column - 1] + 1
            val deletion = previousRow[column] + 1
            val substitution = previousRow[column - 1] + if (input[column - 1] == char) 0 else 1
            var distance = minOf(insertion, deletion, substitution)
            if (
                previousPreviousRow != null && previousChar != null && column > 1 &&
                input[column - 1] == previousChar && input[column - 2] == char
            ) {
                distance = minOf(distance, previousPreviousRow[column - 2] + 1)
            }
            row[column] = distance
        }

        val rank = node.rank
        if (rank != null && row[input.length] in 1..maximumDistance) {
            output += Candidate(word, row[input.length], rank)
        }
        if (row.minOrNull()!! <= maximumDistance) {
            node.children.forEach { (nextChar, child) ->
                search(
                    node = child,
                    char = nextChar,
                    prefix = word,
                    input = input,
                    previousRow = row,
                    previousPreviousRow = previousRow,
                    previousChar = char,
                    maximumDistance = maximumDistance,
                    output = output
                )
            }
        }
    }

    companion object {
        const val RULE_ID = "lexicon-spell-check"
        private const val MIN_WORD_LENGTH = 3
    }
}
