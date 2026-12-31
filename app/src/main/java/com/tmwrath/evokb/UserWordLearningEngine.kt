package com.tmwrath.evokb

/** Android-free helper for learning and ranking words the user repeatedly types. */
object UserWordLearningEngine {
    private const val MAX_WORDS = 2_000
    private const val MAX_COUNT = 9_999
    private const val TRUSTED_WORD_MIN_COUNT = 8

    data class LearnedWord(val word: String, val count: Int)

    /** Per-word frequency plus the day it was last used (epoch-days), for decay/eviction. */
    data class Stat(val count: Int, val lastUsedDay: Int)

    private const val DECAY_AGE_DAYS = 30   // unused this long -> halve the count
    private const val DAY_UNKNOWN = 0       // legacy entries with no recorded day

    fun normalizeWord(raw: String): String = raw.lowercase().filter { it in 'a'..'z' }

    /** Epoch-day from a wall-clock millis value, the unit we persist for recency. */
    fun dayOf(timeMillis: Long): Int = (timeMillis / 86_400_000L).toInt()

    fun decode(serialized: String): Map<String, Int> =
        decodeStats(serialized).mapValues { it.value.count }

    fun encode(words: Map<String, Int>): String = rankedWords(words)
        .take(MAX_WORDS)
        .joinToString("\n") { "${it.word}:${it.count}" }

    fun recordWord(words: Map<String, Int>, rawWord: String): Map<String, Int> {
        val word = normalizeWord(rawWord)
        if (word.length !in 2..24) return words
        val updated = words.toMutableMap()
        updated[word] = ((updated[word] ?: 0) + 1).coerceAtMost(MAX_COUNT)
        return if (updated.size <= MAX_WORDS) updated else rankedWords(updated).take(MAX_WORDS).associate { it.word to it.count }
    }

    // ---- Stats layer: same data, but carrying lastUsed so we can decay & evict by
    // frequency*recency instead of raw frequency. Persistence uses these; the hot
    // read paths (suggestions/autocorrect) still consume the plain count map above. ----

    /** Parses "word:count" (legacy) or "word:count:day" lines into stats. */
    fun decodeStats(serialized: String): Map<String, Stat> {
        if (serialized.isBlank()) return emptyMap()
        return serialized.lineSequence().mapNotNull { line ->
            val first = line.indexOf(':')
            if (first <= 0 || first == line.lastIndex) return@mapNotNull null
            val word = normalizeWord(line.substring(0, first))
            if (word.length < 2) return@mapNotNull null
            val rest = line.substring(first + 1)
            val second = rest.indexOf(':')
            val count = (if (second < 0) rest else rest.substring(0, second)).toIntOrNull() ?: return@mapNotNull null
            if (count <= 0) return@mapNotNull null
            val day = if (second < 0) DAY_UNKNOWN else rest.substring(second + 1).toIntOrNull() ?: DAY_UNKNOWN
            word to Stat(count.coerceAtMost(MAX_COUNT), day.coerceAtLeast(0))
        }.toMap()
    }

    fun encodeStats(stats: Map<String, Stat>): String = rankByScore(stats)
        .take(MAX_WORDS)
        .joinToString("\n") { (word, stat) -> "$word:${stat.count}:${stat.lastUsedDay}" }

    /** Records one occurrence of [rawWord] as used on [nowDay], applying the cap by score. */
    fun recordWordStats(stats: Map<String, Stat>, rawWord: String, nowDay: Int): Map<String, Stat> {
        val word = normalizeWord(rawWord)
        if (word.length !in 2..24) return stats
        val updated = stats.toMutableMap()
        val prev = updated[word]?.count ?: 0
        updated[word] = Stat((prev + 1).coerceAtMost(MAX_COUNT), nowDay)
        if (updated.size <= MAX_WORDS) return updated
        return rankByScore(updated).take(MAX_WORDS).toMap()
    }

    /**
     * Halves the count of every word not used within [DECAY_AGE_DAYS] of [nowDay], and
     * drops anything that decays to zero. Legacy entries (no recorded day) are treated
     * as just-seen on first prune so they aren't wiped immediately. Idempotent enough to
     * run on each app/keyboard start.
     */
    fun pruneDecay(stats: Map<String, Stat>, nowDay: Int): Map<String, Stat> {
        if (stats.isEmpty()) return stats
        val out = LinkedHashMap<String, Stat>(stats.size)
        for ((word, stat) in stats) {
            if (stat.lastUsedDay == DAY_UNKNOWN) {
                out[word] = stat.copy(lastUsedDay = nowDay) // stamp now; decay starts from here
                continue
            }
            if (nowDay - stat.lastUsedDay < DECAY_AGE_DAYS) {
                out[word] = stat
                continue
            }
            val periods = (nowDay - stat.lastUsedDay) / DECAY_AGE_DAYS
            val decayed = stat.count ushr periods.coerceAtMost(30)
            if (decayed > 0) out[word] = stat.copy(count = decayed, lastUsedDay = stat.lastUsedDay + periods * DECAY_AGE_DAYS)
            // else: fully decayed -> evicted
        }
        return out
    }

    /** Ranks by frequency weighted by recency, so a stale high-count word can lose to a fresh one. */
    private fun rankByScore(stats: Map<String, Stat>): List<Pair<String, Stat>> {
        val nowDay = dayOf(System.currentTimeMillis())
        return stats.entries
            .filter { normalizeWord(it.key).length >= 2 && it.value.count > 0 }
            .sortedWith(
                compareByDescending<Map.Entry<String, Stat>> { score(it.value, nowDay) }
                    .thenByDescending { it.value.count }
                    .thenBy { it.key }
            )
            .map { it.key to it.value }
    }

    /** frequency * recency-weight; recency-weight halves for every DECAY_AGE_DAYS of idleness. */
    private fun score(stat: Stat, nowDay: Int): Double {
        if (stat.lastUsedDay == DAY_UNKNOWN) return stat.count.toDouble()
        val ageDays = (nowDay - stat.lastUsedDay).coerceAtLeast(0)
        val recency = Math.pow(0.5, ageDays.toDouble() / DECAY_AGE_DAYS)
        return stat.count * recency
    }

    fun suggestionsFor(prefix: String, words: Map<String, Int>, limit: Int): List<String> {
        val clean = normalizeWord(prefix)
        if (clean.isEmpty()) return emptyList()
        return rankedWords(words).asSequence()
            .filter { it.word.length > clean.length && it.word.startsWith(clean) }
            .map { it.word }
            .take(limit)
            .toList()
    }

    // Check single edits against common English, never scan the whole vocabulary on Space.
    fun likelyTypo(word: String, common: Set<String>): Boolean {
        if (word in common || word.length !in 2..24) return false
        for (i in 0..word.length) {
            val left = word.take(i)
            val right = word.drop(i)
            if (i < word.length && left + right.drop(1) in common) return true
            if (right.length >= 2 && left + right[1] + right[0] + right.drop(2) in common) return true
            for (c in 'a'..'z') {
                if (left + c + right in common || (right.isNotEmpty() && left + c + right.drop(1) in common)) return true
            }
        }
        return false
    }

    fun isTrusted(words: Map<String, Int>, normalized: String): Boolean =
        (words[normalized] ?: 0) >= TRUSTED_WORD_MIN_COUNT

    /** Only repeatedly used words are trusted enough to suppress dictionary proofreading. */
    fun protectedWords(words: Map<String, Int>): Set<String> = words.asSequence()
        .filter { (_, count) -> count >= TRUSTED_WORD_MIN_COUNT }
        .map { (word, _) -> normalizeWord(word) }
        .filter { it.length in 2..24 }
        .toSet()

    fun autocorrectCandidate(word: String, words: Map<String, Int>): String? {
        val clean = normalizeWord(word)
        if (clean.length < 3 || clean in words) return null
        return rankedWords(words).asSequence()
            .filter { it.count >= TRUSTED_WORD_MIN_COUNT }
            .filter { kotlin.math.abs(it.word.length - clean.length) <= 1 }
            .mapNotNull { learned ->
                val distance = editDistanceAtMost(clean, learned.word, 1)
                if (distance == 1) learned.word to learned.count else null
            }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.length }.thenBy { it.first })
            .firstOrNull()?.first
    }

    private fun rankedWords(words: Map<String, Int>): List<LearnedWord> = words.asSequence()
        .mapNotNull { (word, count) ->
            val clean = normalizeWord(word)
            if (clean.length < 2 || count <= 0) null else LearnedWord(clean, count)
        }
        .distinctBy { it.word }
        .sortedWith(compareByDescending<LearnedWord> { it.count }.thenBy { it.word })
        .toList()

    private fun editDistanceAtMost(a: String, b: String, maxDistance: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    curr[j] = minOf(curr[j], prev[j - 2] + 1)
                }
                rowMin = minOf(rowMin, curr[j])
            }
            if (rowMin > maxDistance) return maxDistance + 1
            for (j in prev.indices) prev[j] = curr[j]
        }
        return prev[b.length]
    }
}