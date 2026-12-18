package com.tmwrath.evokb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dictionary is a selectable action-bar action. It has no dedicated panel: the keyboard's
 * action dispatch falls through to `DriftKeyIME.onActionBarButton`, which opens the
 * settings app on its existing Dictionary section via [MainActivity.EXTRA_OPEN_TAB].
 */
class ActionBarDictionaryActionTest {

    @Test
    fun dictionaryIsOfferedInTheActionBarEditor() {
        assertTrue(KeyboardPrefs.ACTION_DICTIONARY in KeyboardPrefs.AVAILABLE_ACTION_BAR_BUTTONS)
    }

    @Test
    fun dictionaryHasItsOwnLabelAndName() {
        assertEquals("Dict", KeyboardPrefs.actionBarButtonLabel(KeyboardPrefs.ACTION_DICTIONARY))
        assertEquals("Dictionary", KeyboardPrefs.actionBarButtonName(KeyboardPrefs.ACTION_DICTIONARY))
    }

    /** Persisted pages drop unknown actions, so the id must stay in the allow-list verbatim. */
    @Test
    fun dictionaryActionIdIsStable() {
        assertEquals("dictionary", KeyboardPrefs.ACTION_DICTIONARY)
    }

    /** The extra is matched against the settings tab enum by name; drift silently no-ops. */
    @Test
    fun dictionaryTabExtraMatchesTheSettingsSectionName() {
        assertEquals("Dictionary", MainActivity.TAB_DICTIONARY)
    }

    @Test
    fun actionBarButtonIdsAreUnique() {
        val actions = KeyboardPrefs.AVAILABLE_ACTION_BAR_BUTTONS

        assertEquals(actions.size, actions.toSet().size)
    }
}
