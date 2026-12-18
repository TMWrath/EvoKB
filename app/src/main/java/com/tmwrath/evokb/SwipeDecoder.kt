package com.tmwrath.evokb

import android.content.Context

/**
 * Geometric swipe (gesture-typing) decoder.
 *
 * The keyboard captures the ordered sequence of keys the finger physically crossed
 * (`rawLettersVisited`). This decoder turns that crossed-key path into the most likely
 * word by testing each dictionary entry as an ordered subsequence of the path, anchored
 * at the start/end keys, then ranking the survivors by how cleanly they fit plus word
 * frequency. It needs no per-word training, so common words work immediately; the
 * training-based predictor still overrides it when it is confident.
 */
object SwipeDecoder {

    // QWERTY (col,row) grid — same layout the autocorrect engine uses for key distance.
    private val coords: Map<Char, Pair<Float, Float>> = mapOf(
        'q' to (0.0f to 0.0f), 'w' to (1.0f to 0.0f), 'e' to (2.0f to 0.0f), 'r' to (3.0f to 0.0f), 't' to (4.0f to 0.0f),
        'y' to (5.0f to 0.0f), 'u' to (6.0f to 0.0f), 'i' to (7.0f to 0.0f), 'o' to (8.0f to 0.0f), 'p' to (9.0f to 0.0f),
        'a' to (0.5f to 1.0f), 's' to (1.5f to 1.0f), 'd' to (2.5f to 1.0f), 'f' to (3.5f to 1.0f), 'g' to (4.5f to 1.0f),
        'h' to (5.5f to 1.0f), 'j' to (6.5f to 1.0f), 'k' to (7.5f to 1.0f), 'l' to (8.5f to 1.0f),
        'z' to (1.0f to 2.0f), 'x' to (2.0f to 2.0f), 'c' to (3.0f to 2.0f), 'v' to (4.0f to 2.0f),
        'b' to (5.0f to 2.0f), 'n' to (6.0f to 2.0f), 'm' to (7.0f to 2.0f)
    )

    private const val NEIGHBOR_DIST = 1.6f          // adjacent keys (incl. diagonal ~1.41)
    private const val NEIGHBOR_DIST_SQ = NEIGHBOR_DIST * NEIGHBOR_DIST

    // The first letter anchors the swipe (see features/gesture-typing-swipe-to-text.md):
    // a candidate whose first/last key sits far from the gesture start/end is rejected
    // outright, no matter how common or shape-similar it is.
    private const val ANCHOR_HARD_DIST = 1.9f   // distance from path start/end beyond which we reject

    // Penalty weights (lower total = better fit). Crossed keys between letters are cheap
    // (path noise); substituting a neighbour for a letter that was never actually swiped is
    // expensive; a candidate longer than the traced path is penalised hard.
    private const val SKIP_PENALTY = 0.16       // base cost per crossed key skipped between matched letters
    private const val SKIP_DWELL_PENALTY = 0.95 // extra cost for skipping a *dwelled* key (an intended letter)
    private const val NEIGHBOR_PENALTY = 0.95   // a letter matched to a neighbour key, not exact
    private const val TAIL_PENALTY = 0.10       // crossed keys left over after the last letter
    private const val OVERLENGTH_PENALTY = 1.6  // per letter the candidate exceeds the path length
    private const val DOUBLE_PENALTY = 0.3      // a doubled letter (single dwell on the key)
    private const val FREQ_TIEBREAK = 0.6       // max frequency contribution — a tie-breaker, not a rescue

    private const val MAX_WORDS = 12000

    private class Entry(val word: String, val rank: Int)

    @Volatile private var entries: List<Entry> = emptyList()
    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val list = ArrayList<Entry>(MAX_WORDS)
            runCatching {
                context.assets.open("swipe_core_words.txt").bufferedReader().useLines { lines ->
                    var rank = 0
                    for (line in lines) {
                        val w = line.trim().lowercase().filter { it in 'a'..'z' }
                        if (w.length in 2..15) {
                            list.add(Entry(w, rank))
                            rank++
                            if (list.size >= MAX_WORDS) break
                        }
                    }
                }
            }
            entries = list
            loaded = list.isNotEmpty()
        }
    }

    /**
     * Best word guesses for a crossed-key path, most likely first. Empty if nothing fits.
     * [dwellsMs] (per raw key, same order/length as [rawLetters]) lets the scorer tell
     * intended letters — where the finger lingered — from pass-through noise it flew over.
     */
    fun decode(rawLetters: List<Char>, dwellsMs: List<Long> = emptyList(), limit: Int = 4): List<String> {
        val (path, pathDwell) = compressWithDwell(rawLetters, dwellsMs)
        if (path.size < 2 || entries.isEmpty()) return emptyList()
        val start = path.first()
        val end = path.last()
        val maxDwell = (pathDwell.maxOrNull() ?: 0L).coerceAtLeast(1L).toDouble()
        val dwellNorm = DoubleArray(pathDwell.size) { pathDwell[it] / maxDwell } // 0..1
        val maxRank = (entries.size - 1).coerceAtLeast(1).toDouble()
        val scored = ArrayList<Pair<String, Double>>(64)
        for (e in entries) {
            val w = e.word
            if (w.length < 2) continue
            // Hard start/end anchoring before any shape scoring.
            val startDist = keyDist(w.first(), start) ?: continue
            if (startDist > ANCHOR_HARD_DIST) continue
            val endDist = keyDist(w.last(), end) ?: continue
            if (endDist > ANCHOR_HARD_DIST) continue
            val fit = scoreWord(w, path, dwellNorm, startDist, endDist) ?: continue
            // Frequency is only a small tie-breaker, never a rescue path.
            scored.add(w to (fit + (e.rank / maxRank) * FREQ_TIEBREAK))
        }
        if (scored.isEmpty()) return emptyList()
        return scored.sortedBy { it.second }.asSequence().map { it.first }.distinct().take(limit).toList()
    }

    /**
     * Greedy ordered match of [w] against the crossed-key [path]. Returns a fit penalty
     * (lower is better) or null if the word cannot be traced along the path — i.e. one of
     * its letters was never swiped, or it relies on too many neighbour substitutions.
     */
    private fun scoreWord(w: String, path: List<Char>, dwellNorm: DoubleArray, startDist: Float, endDist: Float): Double? {
        var pi = 0
        var penalty = anchorPenalty(startDist) + anchorPenalty(endDist)
        var neighborSubs = 0
        // A word can only borrow so many neighbour keys before it clearly wasn't the one
        // swiped — this is what stops common words whose letters weren't actually crossed.
        val maxNeighborSubs = w.length / 3 + 1
        for (i in w.indices) {
            val c = w[i]
            var found = -1
            var exact = false
            // Prefer the next exact occurrence of this letter…
            var j = pi
            while (j < path.size) {
                if (path[j] == c) { found = j; exact = true; break }
                j++
            }
            // …otherwise the next adjacent key (slip onto a neighbour).
            if (found < 0) {
                var k = pi
                while (k < path.size) {
                    if (near(c, path[k])) { found = k; break }
                    k++
                }
            }
            if (found < 0) {
                // Doubled letter (e.g. "ll") usually means a single dwell — allow it.
                if (i > 0 && w[i] == w[i - 1]) { penalty += DOUBLE_PENALTY; continue }
                return null
            }
            // Skipping a key the finger lingered on (an intended letter the candidate
            // doesn't use) is expensive; skipping a key it flew over is cheap.
            var s = pi
            while (s < found) {
                penalty += SKIP_PENALTY + SKIP_DWELL_PENALTY * dwellNorm[s]
                s++
            }
            if (!exact) {
                neighborSubs++
                if (neighborSubs > maxNeighborSubs) return null
                penalty += NEIGHBOR_PENALTY
            }
            pi = found + 1
        }
        // Leftover crossed keys after the last matched letter are penalised by dwell, like
        // skips: a word that ends early and leaves a dwelled-on (intended) key unused is a
        // poor fit — this is what stops short words ("yu") beating the real one ("you").
        var t = pi
        while (t < path.size) {
            penalty += TAIL_PENALTY + SKIP_DWELL_PENALTY * dwellNorm[t]
            t++
        }
        // Penalise candidates longer than the path could plausibly spell; do NOT reward
        // shorter words being padded by path noise (that biased ranking toward long words).
        penalty += (w.length - path.size).coerceAtLeast(0) * OVERLENGTH_PENALTY
        return penalty
    }

    /** Graded start/end anchor cost (caller already hard-rejected beyond ANCHOR_HARD_DIST). */
    private fun anchorPenalty(dist: Float): Double = when {
        dist <= 0.75f -> 0.0
        dist <= 1.25f -> 0.2
        else -> 0.6
    }

    /**
     * Collapse consecutive duplicate keys ([t,t,h,h,e] -> [t,h,e]) while keeping the
     * strongest dwell seen for each merged run, so the dwell signal survives compression.
     */
    private fun compressWithDwell(letters: List<Char>, dwells: List<Long>): Pair<List<Char>, LongArray> {
        val outChars = ArrayList<Char>(letters.size)
        val outDwell = ArrayList<Long>(letters.size)
        for (idx in letters.indices) {
            val c = letters[idx].lowercaseChar()
            if (c !in 'a'..'z') continue
            val d = dwells.getOrElse(idx) { 0L }
            if (outChars.isNotEmpty() && outChars.last() == c) {
                outDwell[outDwell.lastIndex] = maxOf(outDwell.last(), d)
            } else {
                outChars.add(c)
                outDwell.add(d)
            }
        }
        return outChars to outDwell.toLongArray()
    }

    private fun near(a: Char, b: Char): Boolean {
        if (a == b) return true
        val ac = coords[a] ?: return false
        val bc = coords[b] ?: return false
        val dx = ac.first - bc.first
        val dy = ac.second - bc.second
        return dx * dx + dy * dy <= NEIGHBOR_DIST_SQ
    }

    /** QWERTY-grid distance between two keys, or null if either is off the letter grid. */
    private fun keyDist(a: Char, b: Char): Float? {
        if (a == b) return 0f
        val ac = coords[a] ?: return null
        val bc = coords[b] ?: return null
        val dx = ac.first - bc.first
        val dy = ac.second - bc.second
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
