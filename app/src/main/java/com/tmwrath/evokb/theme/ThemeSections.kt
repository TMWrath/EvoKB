package com.tmwrath.evokb.theme

/** A section has a surface and foreground controls. Null means inherit, even
 * when the inherited color is transparent. Never copy resolved defaults to disk. */
internal enum class ThemeSection(val label: String, val token: String) {
    SUGGESTIONS("Suggestions", KeyThemeTokens.SUGGESTION_BAR),
    ACTIONS("Actions", KeyThemeTokens.ACTION_BAR),
    NUMBERS("Numbers", KeyThemeTokens.NUMBER_ROW),
    ARROWS("Arrows", KeyThemeTokens.ARROW_ROW),
    EMOJI_ROW("Emojis", KeyThemeTokens.EMOJI_BAR),
    SCROLLING("Scrolling Text", KeyThemeTokens.SCROLLING_TEXT_ROW),
    TERMINAL_ROW("Terminal", KeyThemeTokens.TERMINAL_BAR),
    SYMBOLS("Symbols", "panel.symbols"),
    EMOJI("Emojis", "panel.emoji"),
    CALCULATOR("Calculator", "panel.calculator"),
    NOTES("Notes", "panel.notes"),
    CLIPBOARD("Clipboard", "panel.clipboard"),
    TRACKPAD("Trackpad", "panel.trackpad"),
    WRITER("Writer", "panel.writer"),
    WEB("Web", "panel.web"),
    DICTIONARY("Dictionary", "panel.dictionary"),
    TERMINAL("Terminal", "panel.terminal"),
    TERMINAL_SYMBOLS("Terminal Symbols", "panel.terminal_symbols");

    val panel = token.startsWith("panel.")
    val background = "${token}_background"
}

/** Expand old shared panel overrides on first edit. Don't change saved presets. */
internal fun KeyboardTheme.splitPanels(): KeyboardTheme {
    val shared = perKeyStyles[KeyThemeTokens.PANEL_SURFACE]
    val calc = perKeyStyles[KeyThemeTokens.CALCULATOR_PANEL]
    val action = perKeyStyles[KeyThemeTokens.PANEL_ACTION]
    val row = perKeyStyles[KeyThemeTokens.PANEL_ROW]
    if (shared == null && calc == null && action == null && row == null) return this
    val styles = perKeyStyles.toMutableMap()
    for (section in ThemeSection.values()) {
        if (!section.panel) continue
        val surface = if (section == ThemeSection.CALCULATOR) calc ?: shared else shared
        val controls = (action ?: KeyStyle()).mergedWith(row ?: KeyStyle()).mergedWith(
            surface?.copy(fillColor = null) ?: KeyStyle())
        if (controls != KeyStyle()) styles.putIfAbsent(section.token, controls)
        surface?.fillColor?.let { styles.putIfAbsent(section.background, KeyStyle(fillColor = it)) }
    }
    styles.keys.removeAll(setOf(KeyThemeTokens.PANEL_SURFACE, KeyThemeTokens.CALCULATOR_PANEL,
        KeyThemeTokens.PANEL_ACTION, KeyThemeTokens.PANEL_ROW))
    return copy(perKeyStyles = styles)
}
