package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetPayloadsTest {
    @Test
    fun advancedExplicitlyClearsProgrammerOnlyTerminalKeys() {
        val advanced = PresetPayloads.advancedValues()

        assertFalse(advanced["terminalCtrlKeyEnabled"] as Boolean)
        assertFalse(advanced["terminalSymbolsKeyEnabled"] as Boolean)
    }

    @Test
    fun programmerExplicitlyEnablesTerminalKeys() {
        val programmer = PresetPayloads.programmerValues()

        assertTrue(programmer["terminalCtrlKeyEnabled"] as Boolean)
        assertTrue(programmer["terminalSymbolsKeyEnabled"] as Boolean)
    }

    @Test
    fun presetsExplicitlySetAdaptiveTouchExpansionSoOldStateCannotLeak() {
        assertFalse(PresetPayloads.blankSlateValues()["adaptiveTouchExpansionEnabled"] as Boolean)
        assertTrue(PresetPayloads.basicValues()["adaptiveTouchExpansionEnabled"] as Boolean)
        assertTrue(PresetPayloads.advancedValues()["adaptiveTouchExpansionEnabled"] as Boolean)
        assertTrue(PresetPayloads.programmerValues()["adaptiveTouchExpansionEnabled"] as Boolean)
    }

    @Test
    fun allBuiltInPresetsOwnTheSameSettingsSurface() {
        val blank = PresetPayloads.blankSlateValues().keys
        fun assertSameSurface(name: String, keys: Set<String>) {
            assertEquals(
                "$name preset surface mismatch. Missing=${blank - keys}, Extra=${keys - blank}",
                blank,
                keys
            )
        }
        assertSameSurface("Basic", PresetPayloads.basicValues().keys)
        assertSameSurface("Advanced", PresetPayloads.advancedValues().keys)
        assertSameSurface("Programmer", PresetPayloads.programmerValues().keys)
        assertSameSurface("Writer", PresetPayloads.writerValues().keys)
        assertSameSurface("Showcase", PresetPayloads.showcaseValues().keys)
    }

    @Test
    fun writerFocusesOnProseHelpersAndKeepsNoiseOff() {
        val writer = PresetPayloads.writerValues()

        assertTrue(writer["suggestionBarEnabled"] as Boolean)
        assertTrue(writer["autocorrectEnabled"] as Boolean)
        assertTrue(writer["sentenceCapitalizationEnabled"] as Boolean)
        assertTrue(writer["speechToTextEnabled"] as Boolean)
        assertFalse(writer["numberRowEnabled"] as Boolean)
        assertFalse(writer["terminalBarEnabled"] as Boolean)
        assertFalse(writer["soundOnKeypress"] as Boolean)
    }

    @Test
    fun showcaseEnablesEveryBarAndRow() {
        val showcase = PresetPayloads.showcaseValues()

        assertTrue(showcase["actionBarEnabled"] as Boolean)
        assertTrue(showcase["emojiBarEnabled"] as Boolean)
        assertTrue(showcase["scrollingTextRowEnabled"] as Boolean)
        assertTrue(showcase["numberRowEnabled"] as Boolean)
        assertTrue(showcase["arrowRowEnabled"] as Boolean)
        assertTrue(showcase["suggestionBarEnabled"] as Boolean)
        assertTrue(showcase["magnetKeysEnabled"] as Boolean)
        assertTrue(showcase["adaptiveTouchExpansionEnabled"] as Boolean)
    }

    @Test
    fun multiPageActionBarsIncludePageNavigation() {
        @Suppress("UNCHECKED_CAST")
        val pages = PresetPayloads.showcaseValues()["actionBarPages"] as List<List<String>>

        assertTrue(pages.size > 1)
        assertTrue(pages.first().contains(KeyboardPrefs.ACTION_NEXT_PAGE))
        assertTrue(pages.last().contains(KeyboardPrefs.ACTION_PREV_PAGE))
    }

    @Test
    fun blankSlateExplicitlyClearsSymbolAndHelperOptions() {
        val blank = PresetPayloads.blankSlateValues()

        assertFalse(blank["holdLettersForSymbols"] as Boolean)
        // Scrolling is the only Symbols layout, even with optional helpers off.
        org.junit.Assert.assertTrue(blank["scrollableSymbolsEnabled"] as Boolean)
        assertFalse(blank["scrollableSymbolsAllSymbols"] as Boolean)
        assertFalse(blank["symbolSwitchesInToolbar"] as Boolean)
        assertFalse(blank["removeSymbolKeyWhenInToolbar"] as Boolean)
        assertFalse(blank["terminalCtrlKeyEnabled"] as Boolean)
        assertFalse(blank["terminalSymbolsKeyEnabled"] as Boolean)
        assertFalse(blank["actionBarEnabled"] as Boolean)
        assertEquals(emptyMap<String, String>(), blank["customHoldSymbols"])
    }
}
