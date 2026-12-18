package com.tmwrath.evokb.keyboard

/** Local, single-line keyboard buffer. Never owns an Android editor or InputConnection. */
internal class EmojiEditor {
    var text = ""
        private set
    var cursor = 0
        private set
    var anchor = 0
        private set
    fun place(index: Int, extend: Boolean = false) {
        cursor = index.coerceIn(0, text.length)
        if (!extend) anchor = cursor
    }
    fun insert(value: String) {
        val start = minOf(anchor, cursor)
        val end = maxOf(anchor, cursor)
        val part = value.take(32 - text.length + end - start)
        text = text.replaceRange(start, end, part)
        place(start + part.length)
    }
    fun delete() {
        if (anchor == cursor && cursor > 0) anchor--
        insert("")
    }
    fun clear() { text = ""; place(0) }
}
