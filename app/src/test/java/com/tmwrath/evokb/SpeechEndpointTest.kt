package com.tmwrath.evokb

import com.tmwrath.evokb.speech.SpeechEndpoint
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechEndpointTest {
    @Test fun speechThenSilenceFinishes() {
        val e = SpeechEndpoint()
        assertEquals(SpeechEndpoint.Decision.CONTINUE, e.accept(.04, 2048))
        assertEquals(SpeechEndpoint.Decision.CONTINUE, e.accept(.001, 24000))
        assertEquals(SpeechEndpoint.Decision.FINISH, e.accept(.001, 2048))
    }
    @Test fun pauseAndResumedSpeechResetsSilenceTimer() {
        val e = SpeechEndpoint()
        e.accept(.04, 2048); e.accept(.001, 20000); e.accept(.04, 2048)
        assertEquals(SpeechEndpoint.Decision.CONTINUE, e.accept(.001, 20000))
        assertEquals(SpeechEndpoint.Decision.FINISH, e.accept(.001, 6000))
    }
    @Test fun initialSilenceEndsWithoutTranscribing() {
        val e = SpeechEndpoint()
        assertEquals(SpeechEndpoint.Decision.CONTINUE, e.accept(0.0, 127999))
        assertEquals(SpeechEndpoint.Decision.NO_SPEECH, e.accept(0.0, 1))
    }
    @Test fun briefClickDoesNotStartSpeech() {
        val e = SpeechEndpoint()
        e.accept(.05, 400); e.accept(0.0, 100)
        assertEquals(SpeechEndpoint.Decision.NO_SPEECH, e.accept(0.0, 127500))
    }
}
