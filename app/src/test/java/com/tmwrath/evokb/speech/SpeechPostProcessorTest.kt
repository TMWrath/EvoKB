package com.tmwrath.evokb.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechPostProcessorTest {
    @Test
    fun correctsSafeRhotacismTokens() {
        assertEquals(
            "I am very sorry my friend has a problem",
            SpeechPostProcessor.process("I am vewy sowwy my fwiend has a pwoblem")
        )
    }

    @Test
    fun preservesCapitalizationAndProjectNames() {
        assertEquals(
            "Aphelion and EvoKB help Nexus Point",
            SpeechPostProcessor.process("aphewion and evo kb help nexus point")
        )
        assertEquals("speech to text", SpeechPostProcessor.process("see ch to text"))
        assertEquals("Right", SpeechPostProcessor.process("Wight"))
    }

    @Test
    fun leavesRealWordsAlone() {
        assertEquals(
            "we want world work wrong write walk walking walked",
            SpeechPostProcessor.process("we want world work wrong write walk walking walked")
        )
        assertEquals(
            "I need to walk on the keyboard",
            SpeechPostProcessor.process("I need to walk on the keyboard")
        )
        assertEquals(
            "I need to work on the keyboard",
            SpeechPostProcessor.process("I need to work on the keyboard")
        )
    }

    @Test
    fun correctsTylerReportedSoundAlikes() {
        assertEquals("rain will really work", SpeechPostProcessor.process("wayne will willy work"))
    }

    @Test
    fun correctsWhiteToRipeOnlyNearFruitContext() {
        assertEquals("This apple is ripe", SpeechPostProcessor.process("This apple is white"))
        assertEquals("The wall is white", SpeechPostProcessor.process("The wall is white"))
    }
}
