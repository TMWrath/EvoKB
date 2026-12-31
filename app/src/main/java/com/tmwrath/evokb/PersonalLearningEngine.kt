package com.tmwrath.evokb

/**
 * Persistent personal autocorrect learning: tracks user-confirmed corrections (suggestion taps,
 * manual re-types) and user-rejected autocorrects (undo backspace). Android-free for testability.
 *
 * Privacy: only short normalized (letters-only, lowercase) word pairs are stored, never raw text.
 * Data is bounded: at most MAX_CORRECTION_PAIRS correction pairs and MAX_REJECTED_PAIRS rejections.
 */
object PersonalLearningEngine {
    const val SUGGEST_THRESHOLD = 3
    private const val MAX_CORRECTION_PAIRS = 500
    private const val MAX_REJECTED_PAIRS = 1_000
    private const val MAX_COUNT = 99
    private const val MAX_EDIT_DISTANCE_SIMILAR = 2

    data class LearningData(
        val pending: Map<String, Map<String, Int>> = emptyMap(),
        val rejected: Set<String> = emptySet(),
        val expires: Map<String, Int> = emptyMap()
    )

    /** Record a confirmed correction (suggestion tap or detected manual re-type). */
    fun recordCandidate(data: LearningData, original: String, replacement: String): LearningData {
        val normOrig = normalize(original)
        val normRepl = normalize(replacement)
        if (!isValidWord(normOrig) || !isValidWord(normRepl) || normOrig == normRepl) return data
        val pending = data.pending.toMutableMap()
        val inner = pending.getOrDefault(normOrig, emptyMap()).toMutableMap()
        inner[normRepl] = (inner.getOrDefault(normRepl, 0) + 1).coerceAtMost(MAX_COUNT)
        pending[normOrig] = inner
        val trimmed = if (pending.size > MAX_CORRECTION_PAIRS) {
            pending.entries
                .sortedByDescending { (_, v) -> v.values.maxOrNull() ?: 0 }
                .take(MAX_CORRECTION_PAIRS)
                .associate { it.key to it.value }
        } else pending
        val key = rejectionKey(normOrig, normRepl)
        return data.copy(pending = trimmed, rejected = data.rejected - key, expires = data.expires - key)
    }

    /** Record that the user explicitly rejected an autocorrection (undo backspace). */
    fun recordRejection(data: LearningData, original: String, replacement: String): LearningData {
        val key = rejectionKey(original, replacement)
        if (!isValidWord(normalize(original)) || !isValidWord(normalize(replacement))) return data
        val next = (data.rejected - key) + key
        val trimmed = if (next.size > MAX_REJECTED_PAIRS) {
            next.drop(next.size - MAX_REJECTED_PAIRS).toSet()
        } else next
        val orig = normalize(original)
        val remaining = data.pending[orig].orEmpty() - normalize(replacement)
        val pending = if (remaining.isEmpty()) data.pending - orig else data.pending + (orig to remaining)
        return LearningData(pending, trimmed, data.expires.filterKeys { it in trimmed } + (key to (today() + 7)))
    }

    /** Returns true if this specific original→replacement autocorrect was previously rejected. */
    fun isRejected(data: LearningData, original: String, replacement: String): Boolean =
        (data.expires[rejectionKey(original, replacement)] ?: 0) > today()

    private fun today() = UserWordLearningEngine.dayOf(System.currentTimeMillis())

    /**
     * Returns the learned replacement suggestion for [word] if it has been confirmed enough times,
     * or null if count < SUGGEST_THRESHOLD. Always suggestion-only, never silent autocorrect.
     */
    fun suggestionFor(data: LearningData, word: String): String? {
        val clean = normalize(word)
        val inner = data.pending[clean] ?: return null
        return inner.entries
            .filter { it.value >= SUGGEST_THRESHOLD }
            .maxByOrNull { it.value }
            ?.key
    }

    /**
     * Heuristic: two words are "similar" (plausibly a correction of the same word) when their
     * edit distance is within MAX_EDIT_DISTANCE_SIMILAR. Used to filter manual-correction noise.
     */
    fun wordsAreSimilar(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (kotlin.math.abs(na.length - nb.length) > MAX_EDIT_DISTANCE_SIMILAR) return false
        return editDistance(na, nb) <= MAX_EDIT_DISTANCE_SIMILAR
    }

    fun normalize(raw: String): String = raw.lowercase().filter { it in 'a'..'z' }

    // Serialization: one entry per line.
    //   r:orig:repl:endDay   → temporary rejection; undated legacy vetoes retire
    //   p:orig:repl:count    → pending correction count
    fun encode(data: LearningData): String = buildString {
        for (key in data.rejected) {
            val end = data.expires[key] ?: continue
            if (end > today()) append("r:$key:$end\n")
        }
        for ((orig, repls) in data.pending) {
            for ((repl, count) in repls) {
                append("p:$orig:$repl:$count\n")
            }
        }
    }

    fun decode(serialized: String): LearningData {
        if (serialized.isBlank()) return LearningData()
        val pending = mutableMapOf<String, MutableMap<String, Int>>()
        val rejected = mutableMapOf<String, Int>()
        for (line in serialized.lineSequence()) {
            try {
                when {
                    line.startsWith("r:") -> {
                        val end = line.substringAfterLast(':').toIntOrNull() ?: continue
                        if (end <= today() || end > today() + 7) continue
                        val key = line.substring(2).substringBeforeLast(':')
                        // key must be "orig:repl" — both parts letters-only
                        val sep = key.indexOf(':')
                        if (sep > 0 && sep < key.lastIndex) {
                            val o = key.substring(0, sep)
                            val r = key.substring(sep + 1)
                            if (isValidWord(o) && isValidWord(r)) rejected[key] = end
                        }
                    }
                    line.startsWith("p:") -> {
                        val parts = line.substring(2).split(":", limit = 3)
                        if (parts.size == 3) {
                            val orig = parts[0]
                            val repl = parts[1]
                            val count = parts[2].toIntOrNull() ?: continue
                            if (isValidWord(orig) && isValidWord(repl) && count > 0) {
                                pending.getOrPut(orig) { mutableMapOf() }[repl] =
                                    count.coerceAtMost(MAX_COUNT)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // skip corrupt line
            }
        }
        return LearningData(pending, rejected.keys, rejected)
    }

    private fun rejectionKey(original: String, replacement: String) =
        "${normalize(original)}:${normalize(replacement)}"

    private fun isValidWord(word: String): Boolean = word.length in 2..24

    private fun editDistance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > MAX_EDIT_DISTANCE_SIMILAR) {
            return MAX_EDIT_DISTANCE_SIMILAR + 1
        }
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    curr[j] = minOf(curr[j], prev[j - 2] + 1)
                }
            }
            for (j in prev.indices) prev[j] = curr[j]
        }
        return prev[b.length]
    }
}