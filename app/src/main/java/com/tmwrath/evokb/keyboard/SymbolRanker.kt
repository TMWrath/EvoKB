package com.tmwrath.evokb.keyboard

/**
 * Pure, deterministic ranking for usage-adaptive symbol ordering.
 *
 * The single ranking produced here drives BOTH the fixed symbol pages (SYM_P1/SYM_P2) and the
 * scrollable symbol panel / all-symbols library, so the two surfaces always agree.
 *
 * Design guarantees (all structural, independent of caller state):
 * - **Multiset permutation:** [rank] sorts the supplied list in place, so its output is always the
 *   exact same multiset as the input — no symbol can be added, dropped, or duplicated. Cross-page and
 *   within-page duplicate glyphs are preserved with their multiplicity for free.
 * - **Default preserved below threshold:** a symbol keeps its canonical slot until it individually
 *   reaches [MIN_USES] successful commits. With every count below the threshold the sort collapses to
 *   the canonical index order, so the output is bit-identical to the input default order.
 * - **Total, transitive, stable order:** the sort key is `(level DESC, defaultIndex ASC)` — a
 *   lexicographic key over two total orders, never a non-transitive pairwise comparator. Equal
 *   elements (including identical duplicate glyphs, which share a level) keep their input order, so
 *   equals are never reshuffled.
 * - **Gradual movement / hysteresis:** ranking depends only on the quantized [level] of a count, not
 *   the raw count. A single [record] raises one count by 1, which advances its level by at most one
 *   and only when the tap lands exactly on a [STEP] boundary; between boundaries the whole order is
 *   invariant to the increment. To overtake a neighbour a symbol needs a full [STEP]-wide lead, so
 *   near-tie counts never flap.
 */
object SymbolRanker {
    /** A successful commit is enough to promote a symbol on the next safe panel refresh. */
    const val MIN_USES = 1

    /** Additional commits per promotion level above the threshold — the overtake gap / hysteresis. */
    const val STEP = 3

    /** Per-symbol count ceiling (fits a byte); prevents unbounded growth. */
    const val CAP = 255

    /**
     * Quantized effective score. Monotone non-decreasing step function of [count]:
     * 0 -> 0 ; 1,2,3 -> 1 ; 4,5,6 -> 2 ; ... ; 255 -> 85.
     */
    fun level(count: Int): Int =
        if (count < MIN_USES) 0 else 1 + (count - MIN_USES) / STEP

    /**
     * Returns a permutation of [defaultOrder] ranked by usage. [defaultOrder] must be the canonical
     * default order (never a previously-ranked snapshot) so the result is stable and never drifts.
     * Ties fall back to the canonical index, so an unused board is returned unchanged.
     */
    fun rank(defaultOrder: List<String>, counts: Map<String, Int>): List<String> =
        defaultOrder.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<String>> { level(counts[it.value] ?: 0) }
                    .thenBy { it.index }
            )
            .map { it.value }
}
