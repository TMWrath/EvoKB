package com.tmwrath.evokb.proofread

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionFieldPolicyTest {
    @Test fun reportedInputTypeDoesNotOverridePrivacyFlags() {
        assertTrue(allowsSuggestionContext(0x224001, EditorInfo.IME_ACTION_SEND))
        for ((type, options) in listOf(0x224001 to EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            (0x224001 or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) to 0)) {
            assertNull(readEligibleContext(allowsSuggestionContext(type, options), { error("shadow read") }) {
                error("editor read")
            })
        }
    }

    @Test fun rejectedFieldNeverTouchesShadowOrEditorFallback() {
        val password = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        assertNull(readEligibleContext(allowsSuggestionContext(password, 0), { error("shadow read") }) {
            error("editor read")
        })
    }

    @Test fun normalFieldUsesShadowThenGuardedFallbackWhenNecessary() {
        val eligible = allowsSuggestionContext(InputType.TYPE_CLASS_TEXT, 0)
        assertEquals("cached", readEligibleContext(eligible, { "cached" }) { error("unnecessary read") })
        assertEquals("editor", readEligibleContext(eligible, { null }) { "editor" })
        assertNull(readEligibleContext(eligible, { null }) { null })
    }

    @Test fun ordinaryTextAndWebProseStillAllowSuggestions() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT)) {
            val type = InputType.TYPE_CLASS_TEXT or variation or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            assertTrue(allowsSuggestionContext(type, EditorInfo.IME_ACTION_DONE))
        }
    }

    @Test fun protectedTextVariationsNeverSupplySuggestionContext() {
        for (variation in listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_FILTER
        )) {
            val type = InputType.TYPE_CLASS_TEXT or variation or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            assertFalse("variation=$variation", allowsSuggestionContext(type, EditorInfo.IME_ACTION_NEXT))
        }
    }

    @Test fun noEditorTerminalNumberPinPhoneAndDateNeverSupplyContext() {
        for (type in listOf(null, InputType.TYPE_NULL, InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME)) {
            assertFalse("type=$type", allowsSuggestionContext(type, 0))
        }
    }

    @Test fun editorPrivacyFlagsOverrideOrdinaryText() {
        val prose = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertFalse(allowsSuggestionContext(prose or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 0))
        assertFalse(allowsSuggestionContext(prose, EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
    }
}
