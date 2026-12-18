package com.tmwrath.evokb.gesture

data class GesturePoint(val x: Float, val y: Float, val ms: Long)

/** One letter position with its dwell time — safe for repeated chars (e.g. "there" → two e entries). */
data class LetterVisit(val letter: Char, val startMs: Long, val dwellMs: Long, val synthetic: Boolean = false)

data class GestureTrainingCapture(
    val points: List<GesturePoint>,
    /** Target-aligned letters when targetWord is set; raw crossed keys otherwise. Backward-compat field. */
    val lettersVisited: List<Char>,
    /** First occurrence dwell per unique char for the aligned sequence. Backward-compat field. */
    val letterDwells: Map<Char, Long>,
    val durationMs: Long,
    val trailLengthPx: Float,
    /** Ordered, duplicate-safe visits aligned to targetWord (or raw if no target). */
    val letterVisits: List<LetterVisit> = emptyList(),
    /** Every key visit the finger physically crossed, in temporal order, including repeated non-consecutive letters. */
    val rawLetterVisits: List<LetterVisit> = emptyList(),
    /** Every key the finger physically crossed, in temporal order. */
    val rawLettersVisited: List<Char> = rawLetterVisits.map { it.letter },
    /** Dwell per first unique crossed key (raw, unfiltered, backward/debug field). */
    val rawLetterDwells: Map<Char, Long> = emptyMap(),
    val targetWord: String? = null
)
