package com.tmwrath.evokb.keyboard

/**
 * Rules for the Web Panel — the compact URL-syntax utility that can open from a long press on
 * the period key of the main keyboard.
 *
 * The product contract lives here, free of Android types, so it is unit-testable without a
 * View and there is exactly one place that decides when the panel appears:
 *  - the panel is opt-in: it stays closed unless the user turns on "Web Panel on hold" for
 *    the '.' key in Input → Key Actions (see KeyboardPrefs.isWebPanelPeriodHoldEnabled),
 *  - once enabled, the only trigger is a period long press on the main letters layer,
 *  - a URI/URL-oriented editor must never open the panel on its own,
 *  - ordinary period taps never reach this object at all — [KeyboardView] consults it only
 *    from the long-press runnable, so short-tap period entry is untouched.
 *
 * When the toggle is off this returns false for every input, which is what lets '.' fall
 * through to its ordinary alternate/hold popup in [KeyboardView]'s long-press runnable.
 */
object WebPanelPolicy {

    /** The only key that opens the panel. */
    const val TRIGGER_KEY = '.'

    /**
     * Practical URL syntax tokens, grouped into fixed rows. The order is deliberately
     * constant: the panel is muscle-memory surface, so it must not reshuffle per field even
     * though the focused editor's URI metadata is known.
     */
    val TOKEN_ROWS: List<List<String>> = listOf(
        listOf("http://", "https://", "www.", ".com", ".net"),
        listOf(".org", ".io", "/"),
        listOf("_", "-", "@")
    )

    /** Flattened [TOKEN_ROWS], in the same reading order. */
    val TOKENS: List<String> = TOKEN_ROWS.flatten()

    /**
     * Bottom-row control keys, left to right. The panel always offers a way back to the
     * letters plus the ordinary space/⌫/↵, so it can never strand text entry — these route
     * through the shared panel dispatch (see [PanelKeyDispatch]), not a parallel path.
     */
    val CONTROL_KEYS: List<Char> = listOf(
        KeyboardView.KEY_SYM,
        ' ',
        KeyboardView.KEY_BACKSPACE,
        KeyboardView.KEY_ENTER
    )

    /**
     * @param longPressedKey  the key the long press landed on, or null when the press was
     *                        not on a key.
     * @param periodHoldEnabled the user's "Web Panel on hold" preference for the '.' key.
     *                        Required: when false the panel never opens, so the period key
     *                        keeps whatever hold behavior it had before the feature existed.
     * @param uriOrientedEditor true when the focused editor is a URL/URI field. Accepted —
     *                        and deliberately never able to make this return true — so the
     *                        "a URL field must not take the keyboard over" rule is stated
     *                        and tested here rather than left as an unwritten assumption at
     *                        the call site.
     * @param symbolMode      true on the symbols layer, which keeps its own key behavior.
     * @param numberPadMode   true on the number pad, whose '.' is a decimal point.
     * @param restrictedMode  true for the theme editor, calibration, layout block editor,
     *                        and action preview surfaces, which reuse [KeyboardView] for
     *                        configuration rather than typing.
     */
    fun shouldOpenOnLongPress(
        longPressedKey: Char?,
        periodHoldEnabled: Boolean,
        uriOrientedEditor: Boolean,
        symbolMode: Boolean,
        numberPadMode: Boolean,
        restrictedMode: Boolean
    ): Boolean {
        if (!periodHoldEnabled) return false
        if (symbolMode || numberPadMode || restrictedMode) return false
        return longPressedKey == TRIGGER_KEY
    }
}
