package com.tmwrath.evokb

import com.tmwrath.evokb.speech.LocalSpeechSession
import org.junit.Assert.*
import org.junit.Test

class LocalSpeechSessionTest {
    @Test fun cancelledAndReplacedSessionsRejectLateTranscripts() {
        val session = LocalSpeechSession()
        val first = session.start()
        assertTrue(session.accepts(first))
        session.cancel()
        assertFalse(session.accepts(first))
        val second = session.start()
        assertFalse(session.accepts(first))
        assertTrue(session.accepts(second))
        session.finish(second)
        assertFalse(session.accepts(second))
    }
    @Test fun oldCompletionCannotCloseNewRecording() {
        val session = LocalSpeechSession()
        val old = session.start()
        val current = session.start()
        session.finish(old)
        assertTrue(session.accepts(current))
    }
}
