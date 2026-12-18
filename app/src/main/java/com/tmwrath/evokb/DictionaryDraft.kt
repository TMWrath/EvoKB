package com.tmwrath.evokb

/**
 * Plain-Kotlin draft buffer behind [DictionaryComposerPopup]. Kept free of Android types so
 * the composer's editing/save behavior is coverable by the plain-JVM test suite (this project
 * has no Robolectric, so the view layer itself cannot be instantiated in unit tests).
 */
class DictionaryDraft {
    private val value = StringBuilder()

    val isEmpty: Boolean get() = value.isEmpty()

    fun append(ch: Char) {
        value.append(ch)
    }

    fun append(text: String) {
        value.append(text)
    }

    fun space() {
        value.append(' ')
    }

    fun newline() {
        value.append('\n')
    }

    fun backspace() {
        if (value.isNotEmpty()) value.deleteCharAt(value.length - 1)
    }

    /** What Save hands to the store: the draft with surrounding whitespace stripped. */
    fun trimmed(): String = value.toString().trim()

    /** Text rendered in the card: hint when empty, otherwise the draft; caret always trails. */
    fun displayText(): String = if (value.isEmpty()) "Word or phrase…▏" else "$value▏"
}
