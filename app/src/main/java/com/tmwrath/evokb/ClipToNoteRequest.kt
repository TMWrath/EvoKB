package com.tmwrath.evokb

/**
 * The pending "convert this clip into a note?" decision raised by a long press in the
 * keyboard's clipboard panel. Holding it in a tiny state object (instead of letting the
 * confirm card call back directly) keeps the two rules that matter testable without a
 * device:
 *
 *  - Cancel never creates a note.
 *  - Confirm creates exactly one note, even if the button is double-tapped or the card is
 *    dismissed while the confirm is still being handled.
 *
 * The clip itself is never consumed — conversion copies the text, so pinned and unpinned
 * entries both survive either outcome.
 */
class ClipToNoteRequest(val clipId: String, val clipText: String) {

    private var settled = false

    val isSettled: Boolean get() = settled

    /** Returns the note body to save, or null if already settled or there is nothing to save. */
    fun confirm(): String? {
        if (settled) return null
        settled = true
        return clipText.takeIf { it.isNotBlank() }
    }

    /** Settles the request without producing a note. Safe to call after [confirm]. */
    fun cancel() {
        settled = true
    }

    /** Short single-line rendering of the clip for the confirm card's headline. */
    fun preview(): String = preview(clipText)

    companion object {
        const val PREVIEW_MAX_CHARS = 40

        fun preview(text: String): String {
            val flat = text.replace(WHITESPACE, " ").trim()
            return if (flat.length <= PREVIEW_MAX_CHARS) flat else flat.take(PREVIEW_MAX_CHARS) + "…"
        }

        private val WHITESPACE = Regex("\\s+")
    }
}
