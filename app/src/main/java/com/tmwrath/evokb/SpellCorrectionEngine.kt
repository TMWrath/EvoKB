package com.tmwrath.evokb

/**
 * Small, deterministic correction helpers used before heavier spellcheck paths.
 *
 * Keep this class Android-free so behavior can be unit-tested quickly on the JVM.
 */
object SpellCorrectionEngine {
    private val bottomRowSpaceMistapLetters = setOf('z', 'x', 'c', 'v', 'b', 'n', 'm')

    private val commonSplitWords = setOf(
        "a", "i", "am", "an", "as", "at", "be", "by", "do", "go", "he", "hi", "if", "in", "is", "it", "me", "my", "no", "of", "ok", "on", "or", "so", "to", "up", "us", "we",
        "and", "are", "but", "can", "did", "for", "get", "got", "had", "has", "have", "hey", "how", "let", "like", "not", "now", "out", "see", "she", "the", "then", "there", "they", "this", "that", "was", "what", "when", "where", "why", "will", "with", "would", "you", "your",
        "hello", "world", "space", "typing", "keyboard", "message", "theme", "actual"
    )

    private val protectedCommonWords = setOf(
        "cannot", "within", "without", "myself", "yourself", "himself", "herself", "itself", "ourselves", "themselves", "therein", "therefore", "outdo", "forgo", "into", "onto", "upon", "maybe", "anyone", "everyone", "someone", "today", "tonight", "tomorrow"
    )

    data class SplitCorrection(
        val replacement: String,
        val left: String,
        val right: String,
        val removedSpaceMistap: Char? = null,
        val correctedLeft: String = left,
        val correctedRight: String = right
    )

    fun splitRunTogetherWords(
        token: String,
        dictionaryWords: Set<String>,
        autocorrect: (String) -> String? = { null }
    ): SplitCorrection? {
        val clean = token.lowercase().filter { it in 'a'..'z' }
        if (clean.length < 5 || clean.length != token.length) return null
        if (isKnownWord(clean, dictionaryWords) || clean in protectedCommonWords) return null

        exactMissingSpaceSplit(clean, dictionaryWords, autocorrect)?.let { return it }
        return bottomRowMistapSplit(clean, dictionaryWords, autocorrect)
    }

    private fun exactMissingSpaceSplit(
        clean: String,
        dictionaryWords: Set<String>,
        autocorrect: (String) -> String?
    ): SplitCorrection? {
        return splitIndexes(clean.length)
            .asSequence()
            .mapNotNull { index ->
                val left = clean.substring(0, index)
                val right = clean.substring(index)
                validOrCorrectedSplit(left, right, dictionaryWords, autocorrect)?.let { corrected ->
                    SplitCorrection(
                        replacement = "${corrected.first} ${corrected.second}",
                        left = left,
                        right = right,
                        correctedLeft = corrected.first,
                        correctedRight = corrected.second
                    )
                }
            }
            .sortedWith(splitComparator())
            .firstOrNull()
    }

    private fun bottomRowMistapSplit(
        clean: String,
        dictionaryWords: Set<String>,
        autocorrect: (String) -> String?
    ): SplitCorrection? {
        return clean.indices.asSequence()
            .filter { clean[it] in bottomRowSpaceMistapLetters }
            .mapNotNull { index ->
                val left = clean.substring(0, index)
                val right = clean.substring(index + 1)
                validOrCorrectedSplit(left, right, dictionaryWords, autocorrect)?.let { corrected ->
                    SplitCorrection(
                        replacement = "${corrected.first} ${corrected.second}",
                        left = left,
                        right = right,
                        removedSpaceMistap = clean[index],
                        correctedLeft = corrected.first,
                        correctedRight = corrected.second
                    )
                }
            }
            .sortedWith(splitComparator())
            .firstOrNull()
    }

    private fun splitIndexes(length: Int): List<Int> {
        return (2..(length - 2)).toList()
    }

    private fun validOrCorrectedSplit(
        left: String,
        right: String,
        dictionaryWords: Set<String>,
        autocorrect: (String) -> String?
    ): Pair<String, String>? {
        if (left.length < 2 || right.length < 2) return null
        // Avoid turning random medium-length junk into two tiny words too eagerly.
        if (left.length < 3 && right.length < 3) return null
        val correctedLeft = knownOrCorrectedWord(left, dictionaryWords, autocorrect) ?: return null
        val correctedRight = knownOrCorrectedWord(right, dictionaryWords, autocorrect) ?: return null
        return correctedLeft to correctedRight
    }

    private fun knownOrCorrectedWord(
        word: String,
        dictionaryWords: Set<String>,
        autocorrect: (String) -> String?
    ): String? {
        if (isKnownWord(word, dictionaryWords)) return word
        val corrected = autocorrect(word) ?: return null
        return corrected.takeIf { candidate ->
            candidate != word &&
                candidate.all { it in 'a'..'z' } &&
                isKnownWord(candidate, dictionaryWords)
        }
    }

    private fun isKnownWord(word: String, dictionaryWords: Set<String>): Boolean {
        return word in commonSplitWords || word in dictionaryWords
    }

    private fun splitComparator(): Comparator<SplitCorrection> {
        return compareBy<SplitCorrection> { if (it.removedSpaceMistap == null) 0 else 1 }
            .thenBy { correctionCost(it) }
            .thenByDescending { minOf(it.correctedLeft.length, it.correctedRight.length) }
            .thenBy { kotlin.math.abs(it.correctedLeft.length - it.correctedRight.length) }
            .thenBy { it.replacement }
    }

    private fun correctionCost(correction: SplitCorrection): Int {
        var cost = if (correction.removedSpaceMistap == null) 0 else 1
        if (correction.left != correction.correctedLeft) cost += 1
        if (correction.right != correction.correctedRight) cost += 1
        return cost
    }
}
