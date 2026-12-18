package com.tmwrath.evokb.proofread

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** Decide before reading surrounding text, not just before displaying a result. */
internal fun allowsSuggestionContext(inputType: Int?, imeOptions: Int): Boolean {
    if (inputType == null || inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
    if (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0 ||
        imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
    return when (inputType and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_URI,
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_FILTER -> false
        else -> true
    }
}

/** Both sources are private: an ineligible editor must bypass even the cached shadow. */
internal inline fun readEligibleContext(
    eligible: Boolean,
    cached: () -> String?,
    fallback: () -> String?
): String? = if (eligible) cached() ?: fallback() else null
