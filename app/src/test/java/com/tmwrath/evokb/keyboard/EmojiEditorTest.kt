package com.tmwrath.evokb.keyboard
import org.junit.Assert.*
import org.junit.Test

class EmojiEditorTest {
    @Test fun editingIsLocal() {
        val e = EmojiEditor()
        e.insert("hart"); e.place(1); e.insert("e"); assertEquals("heart", e.text)
        e.place(5); e.place(2,true); e.insert("llo"); assertEquals("hello", e.text)
        e.place(0); e.delete(); assertEquals("hello",e.text)
        e.place(1); e.place(4,true); e.delete(); assertEquals("ho",e.text)
        e.insert(" "); assertEquals("h o",e.text)
        e.clear(); assertEquals(0,e.cursor); assertEquals("",e.text)
    }
    @Test fun cappedInsertionPreservesSuffix() {
        val e = EmojiEditor(); e.insert("x".repeat(32)); e.place(0); e.insert("y")
        assertEquals("x".repeat(32), e.text); assertEquals(0,e.cursor)
    }
}
