package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The confirmation gate behind the keyboard clipboard panel's "Add to notes?" card
 * ([ClipToNoteConfirmCard], wired from `DriftKeyIME.onClipboardItemSaveAsNote`). The card
 * itself is Android views, but the decision — cancel saves nothing, confirm saves exactly
 * once — lives here so it is pinned without a device.
 */
class ClipToNoteRequestTest {

    private fun request(text: String = "wifi password") = ClipToNoteRequest("clip-1", text)

    @Test
    fun confirmYieldsTheClipTextVerbatimAsTheNoteBody() {
        assertEquals("12 Main St \"apt 3\"", request("12 Main St \"apt 3\"").confirm())
    }

    @Test
    fun cancelNeverProducesANoteBody() {
        val req = request()

        req.cancel()

        assertTrue(req.isSettled)
        assertNull(req.confirm())
    }

    /** A double-tapped confirm button must not create two notes. */
    @Test
    fun confirmOnlyFiresOnce() {
        val req = request()

        assertEquals("wifi password", req.confirm())
        assertNull(req.confirm())
    }

    /** Dismissing the card after confirming (the card calls dismiss + cancel) must not re-save. */
    @Test
    fun cancellingAfterConfirmDoesNotResurrectTheSave() {
        val req = request()
        req.confirm()

        req.cancel()

        assertNull(req.confirm())
    }

    @Test
    fun blankClipsSettleWithoutCreatingANote() {
        val req = request("   \n ")

        assertNull(req.confirm())
        assertTrue(req.isSettled)
    }

    @Test
    fun aFreshRequestIsUnsettled() {
        assertFalse(request().isSettled)
    }

    @Test
    fun previewCollapsesNewlinesSoTheCardStaysOneIdea() {
        assertEquals("shipping address 12 Main St", ClipToNoteRequest.preview("shipping address\n  12 Main St  "))
    }

    @Test
    fun previewTruncatesLongClipsWithAnEllipsis() {
        val long = "x".repeat(ClipToNoteRequest.PREVIEW_MAX_CHARS + 5)

        val preview = ClipToNoteRequest.preview(long)

        assertEquals("x".repeat(ClipToNoteRequest.PREVIEW_MAX_CHARS) + "…", preview)
    }

    @Test
    fun previewLeavesShortClipsAlone() {
        assertEquals("wifi password", request().preview())
    }

    /** The clip is copied, not moved — the id stays available for the panel to keep showing it. */
    @Test
    fun theClipIdentityIsCarriedThroughForTheUnchangedClipboardEntry() {
        val req = request()

        req.confirm()

        assertEquals("clip-1", req.clipId)
        assertEquals("wifi password", req.clipText)
    }
}
