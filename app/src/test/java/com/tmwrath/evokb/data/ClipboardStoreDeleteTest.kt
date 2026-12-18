package com.tmwrath.evokb.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM coverage for the deletion rule behind [ClipboardStore.delete]: pinned clips are
 * protected, unpinned deletion is unchanged. The Context-bound wrapper adds only the
 * load/save plumbing around [ClipboardStore.removeDeletable].
 */
class ClipboardStoreDeleteTest {

    private fun clip(id: String, pinned: Boolean = false) = ClipboardStore.ClipItem(
        id = id,
        text = "text-$id",
        pinned = pinned,
        createdAt = 1_000L
    )

    private val items = listOf(clip("a"), clip("b", pinned = true), clip("c"))

    @Test
    fun deletingUnpinnedClipRemovesIt() {
        val updated = ClipboardStore.removeDeletable(items, "a")

        assertEquals(listOf("b", "c"), updated.map { it.id })
    }

    @Test
    fun deletingPinnedClipKeepsTheWholeList() {
        val updated = ClipboardStore.removeDeletable(items, "b")

        assertEquals(items, updated)
    }

    @Test
    fun unpinningFirstMakesTheClipDeletableAgain() {
        val unpinned = items.map { if (it.id == "b") it.copy(pinned = false) else it }

        val updated = ClipboardStore.removeDeletable(unpinned, "b")

        assertEquals(listOf("a", "c"), updated.map { it.id })
    }

    @Test
    fun unknownIdChangesNothing() {
        assertEquals(items, ClipboardStore.removeDeletable(items, "missing"))
    }

    @Test
    fun emptyListStaysEmpty() {
        assertTrue(ClipboardStore.removeDeletable(emptyList(), "a").isEmpty())
    }
}
