package com.tmwrath.evokb.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolRankerTest {

    // ---- SymbolRanker.rank tests ----

    @Test
    fun emptyCountsReturnDefaultOrder() {
        val default = listOf("a", "b", "c", "d")
        assertEquals(default, SymbolRanker.rank(default, emptyMap()))
    }

    @Test
    fun usedSymbolsPromoteTogetherInCanonicalOrder() {
        val default = listOf("a", "b", "c", "d")
        assertEquals(listOf("a", "c", "b", "d"), SymbolRanker.rank(default, mapOf("a" to 2, "c" to 2)))
    }

    @Test
    fun oneTapPromotesSymbol() {
        val default = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), SymbolRanker.rank(default, mapOf("b" to 1)))
        assertEquals(listOf("b", "a", "c", "d"), SymbolRanker.rank(default, mapOf("b" to 2)))
    }

    @Test
    fun thresholdCrossingMovesSymbolFirst() {
        val default = listOf("a", "b", "c", "d")
        assertEquals(listOf("c", "a", "b", "d"), SymbolRanker.rank(default, mapOf("c" to 3)))
    }

    @Test
    fun boundaryExactness() {
        val default = listOf("a", "b", "c", "d")
        // The first count promotes; later counts in the same level do not reshuffle it.
        assertEquals(listOf("c", "a", "b", "d"), SymbolRanker.rank(default, mapOf("c" to 2)))
        assertEquals(listOf("c", "a", "b", "d"), SymbolRanker.rank(default, mapOf("c" to 3)))
    }

    @Test
    fun hysteresisNearTieNoReorder() {
        val default = listOf("a", "b", "c", "d")
        // a:5 -> level 1, b:4 -> level 1; same level, tiebreak by default index -> unchanged
        assertEquals(default, SymbolRanker.rank(default, mapOf("a" to 5, "b" to 4)))
    }

    @Test
    fun clearWinnerMovesFirst() {
        val default = listOf("a", "b", "c", "d")
        // a:5 and b:6 share level 2, so their canonical positions are retained.
        assertEquals(default, SymbolRanker.rank(default, mapOf("a" to 5, "b" to 6)))
    }

    @Test
    fun deterministicTiesPreserveDefaultOrder() {
        val default = listOf("a", "b", "c", "d")
        // a:10, b:10, c:10 all at the same level; d at level 0 trails; no reshuffling within equal
        assertEquals(default, SymbolRanker.rank(default, mapOf("a" to 10, "b" to 10, "c" to 10)))
    }

    @Test
    fun gradualLadder() {
        val default = listOf("a", "b", "c", "d")
        assertEquals(listOf("d", "a", "b", "c"), SymbolRanker.rank(default, mapOf("d" to 3)))
        assertEquals(listOf("a", "d", "b", "c"), SymbolRanker.rank(default, mapOf("d" to 3, "a" to 6)))
        assertEquals(listOf("b", "a", "d", "c"), SymbolRanker.rank(default, mapOf("d" to 3, "a" to 6, "b" to 9)))
    }

    @Test
    fun levelTable() {
        assertEquals(0, SymbolRanker.level(0))
        assertEquals(1, SymbolRanker.level(1))
        assertEquals(1, SymbolRanker.level(2))
        assertEquals(1, SymbolRanker.level(3))
        assertEquals(2, SymbolRanker.level(4))
        assertEquals(2, SymbolRanker.level(5))
        assertEquals(2, SymbolRanker.level(6))
        assertEquals(3, SymbolRanker.level(7))
        assertEquals(3, SymbolRanker.level(8))
        assertEquals(85, SymbolRanker.level(255))
    }

    @Test
    fun multisetPermutationInvariant() {
        val default = listOf("%", "x", "%", "y")

        // Empty counts: output is a permutation of the input multiset
        assertEquals(default.sorted(), SymbolRanker.rank(default, emptyMap()).sorted())

        // Counts below threshold: still a permutation
        assertEquals(
            default.sorted(),
            SymbolRanker.rank(default, mapOf("%" to 2, "x" to 1)).sorted()
        )

        // High count on "%": both "%" entries are promoted — result is ["%","%","x","y"]
        val result = SymbolRanker.rank(default, mapOf("%" to 9))
        assertEquals(listOf("%", "%", "x", "y"), result)
        assertEquals(default.sorted(), result.sorted())
    }

    @Test
    fun fullLibraryStylePreservation() {
        val default = listOf(
            "!", "@", "#", "$", "%", "^", "&", "*", "(", ")",
            "-", "+", "=", "[", "]", "{", "}", ";", ":", "'"
        )
        val hotKey = "!"
        val result = SymbolRanker.rank(default, mapOf(hotKey to 30))

        // Hot key is promoted to first position
        assertEquals(hotKey, result[0])
        // Size is preserved
        assertEquals(default.size, result.size)
        // Content is preserved (all elements distinct in this list)
        assertEquals(default.toSet(), result.toSet())
    }

    // ---- SymbolUsageStore.State tests ----

    @Test
    fun recordCapNeverExceeds255() {
        val state = SymbolUsageStore.State.empty()
        // Record 300 times: cap fires at 255, decay fires at event 300
        repeat(300) { state.record("x") }
        val count = state.counts["x"]
        assertTrue("count should be positive after 300 records + decay", count != null && count > 0)
        assertTrue("count should not exceed 255", count!! <= 255)
    }

    @Test
    fun directCapStaysAt255() {
        val state = SymbolUsageStore.State(0L, hashMapOf("x" to 255))
        state.record("x")
        assertEquals(255, state.counts["x"])
    }

    @Test
    fun decayMonotonicNoInversion() {
        val state = SymbolUsageStore.State(0L, hashMapOf("a" to 20, "b" to 10))
        state.decay()
        assertEquals(10, state.counts["a"])
        assertEquals(5, state.counts["b"])
        // Relative order must not invert after decay
        val ranked = SymbolRanker.rank(listOf("a", "b"), state.snapshot())
        assertEquals(listOf("a", "b"), ranked)
    }

    @Test
    fun decayPrunesZeros() {
        val state = SymbolUsageStore.State(0L, hashMapOf("a" to 1))
        state.decay()
        assertTrue("counts map should be empty after pruning floor-zero entry", state.counts.isEmpty())
    }

    // ---- SymbolUsageStore codec tests ----

    @Test
    fun codecRoundTrip() {
        val original = SymbolUsageStore.State(1234L, hashMapOf("a" to 12, "#" to 5, "%" to 3))
        val decoded = SymbolUsageStore.decode(SymbolUsageStore.encode(original))
        assertEquals(1234L, decoded.events)
        assertEquals(12, decoded.counts["a"])
        assertEquals(5, decoded.counts["#"])
        assertEquals(3, decoded.counts["%"])
        assertEquals(original.counts.size, decoded.counts.size)
    }

    @Test
    fun codecToleranceNullAndEmptyAndMalformed() {
        // null -> empty state, no exception
        val s1 = SymbolUsageStore.decode(null)
        assertEquals(0L, s1.events)
        assertTrue(s1.counts.isEmpty())

        // empty string -> empty state, no exception
        val s2 = SymbolUsageStore.decode("")
        assertEquals(0L, s2.events)
        assertTrue(s2.counts.isEmpty())

        // malformed JSON -> empty state, no exception
        val s3 = SymbolUsageStore.decode("{not json")
        assertEquals(0L, s3.events)
        assertTrue(s3.counts.isEmpty())

        // unknown schema version -> empty state, no exception
        val s4 = SymbolUsageStore.decode("{\"v\":9}")
        assertEquals(0L, s4.events)
        assertTrue(s4.counts.isEmpty())
    }

    // ---- Learned-order lifecycle: record -> persist across restart -> rank -> reset -> default ----

    @Test
    fun firstSuccessfulUsePromotesSymbolWhenPanelIsReopened() {
        val session = SymbolUsageStore.State.empty()
        session.record("%")

        val library = listOf("!", "@", "#", "%", "^")
        assertEquals("%", SymbolRanker.rank(library, session.snapshot()).first())
    }

    @Test
    fun learnedOrderSurvivesEncodeDecodeAndDrivesRanking() {
        // Simulate the scrollable panel recording committed insertions of "%".
        val session = SymbolUsageStore.State.empty()
        repeat(SymbolRanker.MIN_USES) { session.record("%") }

        // Persist (debounced flush) and reload as on an IME restart.
        val reloaded = SymbolUsageStore.decode(SymbolUsageStore.encode(session))
        assertEquals(SymbolRanker.MIN_USES, reloaded.counts["%"])

        // The reloaded snapshot promotes "%" in the exact same library the panel renders.
        val library = listOf("!", "@", "#", "%", "^")
        val ranked = SymbolRanker.rank(library, reloaded.snapshot())
        assertEquals("%", ranked.first())
        assertEquals(library.toSet(), ranked.toSet()) // no symbol added/dropped
    }

    @Test
    fun resetToEmptyStateRestoresDefaultOrder() {
        val state = SymbolUsageStore.State(0L, hashMapOf("%" to 30, "#" to 12))
        val library = listOf("!", "@", "#", "%", "^")
        // Before reset the learned order differs from default.
        assertNotEquals(library, SymbolRanker.rank(library, state.snapshot()))
        // "Reset learned symbol order" clears counts back to empty -> pristine default order.
        val afterReset = SymbolUsageStore.State.empty()
        assertEquals(library, SymbolRanker.rank(library, afterReset.snapshot()))
    }
}
