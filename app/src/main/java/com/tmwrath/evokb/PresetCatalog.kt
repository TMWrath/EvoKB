package com.tmwrath.evokb

import android.content.Context
import android.graphics.Color
import com.tmwrath.evokb.theme.KeyStyle
import com.tmwrath.evokb.theme.KeyThemeTokens
import com.tmwrath.evokb.theme.KeyboardTheme


object PresetCatalog {
    data class ThemePreset(val name: String, val description: String, val theme: KeyboardTheme)
    data class SettingsPreset(val name: String, val description: String, val apply: (Context) -> Unit)

    fun settingsPresets(): List<SettingsPreset> = listOf(
        SettingsPreset("Blank Slate", "Turns optional helpers off so the keyboard starts simple and quiet.") { context ->
            applyBlankSlateSettings(context)
        },
        SettingsPreset("Basic", "Everyday defaults: suggestions, swipe, autocorrect, double-space period, cursor lens, sound, vibrate, and hold delete.") { context ->
            applyBasicSettings(context)
        },
        SettingsPreset("Advanced", "The full power setup: action bar, suggestions, swipe, voice typing, number and arrow rows, scrollable all-symbols panel, hold symbols, magnet keys, sound, vibrate, cursor lens, and hold delete.") { context ->
            applyAdvancedSettings(context)
        },
        SettingsPreset("Programmer", "Terminal-focused: Ctrl and terminal symbols keys, terminal command bar, number/arrow rows with word jump, trackpad and indent shortcuts, scrollable all-symbols panel, and quiet feedback.") { context ->
            applyProgrammerSettings(context)
        },
        SettingsPreset("Writer", "Distraction-light writing: suggestions, autocorrect, sentence capitalization, swipe, voice typing, cursor lens, and one-tap access to notes, the writer panel, clipboard, and emoji.") { context ->
            applyWriterSettings(context)
        },
        SettingsPreset("Showcase", "Everything on: every bar and row, two pages of action shortcuts (notes, writer, trackpad, numpad, calculator and more), emoji favorites, magnet keys, adaptive touch, swipe, and voice typing.") { context ->
            applyShowcaseSettings(context)
        }
    )

    /**
     * A palette a full-coverage theme is built from. Every built-in theme styles the whole
     * keyboard surface — keys, bars, rows, panels, popups, spacebar extras — from these colors,
     * so applying one shows how far theming reaches and gives a complete starting point to edit.
     */
    private data class ThemePalette(
        val id: String,
        val name: String,
        val description: String,
        val background: Int,
        val barSurface: Int,
        val panelSurface: Int,
        val keyFill: Int,
        val keyPressed: Int,
        val specialFill: Int,
        val text: Int,
        val hint: Int,
        val accent: Int,
        val accentPressed: Int,
        val accentText: Int,
        val border: Int
    )


    fun themePresets(): List<ThemePreset> {
        fun c(hex: String): Int = Color.parseColor(hex)
        val palettes = listOf(
            ThemePalette(
                id = "clean_light", name = "Clean Light",
                description = "Bright and airy with crisp dark labels and a blue accent.",
                background = c("#FFF9FAFB"), barSurface = c("#FFFFFFFF"), panelSurface = c("#FFFFFFFF"),
                keyFill = c("#FFFFFFFF"), keyPressed = c("#FFE5E7EB"), specialFill = c("#FFEEF1F4"),
                text = c("#FF111827"), hint = c("#FF6B7280"),
                accent = c("#FF2563EB"), accentPressed = c("#FF1D4ED8"), accentText = c("#FFFFFFFF"),
                border = c("#FFE5E7EB")
            ),
            ThemePalette(
                id = "midnight", name = "Midnight",
                description = "Low-glare near-black with soft gray keys and a blue accent.",
                background = c("#FF050505"), barSurface = c("#FF101010"), panelSurface = c("#FF0A0A0A"),
                keyFill = c("#FF171717"), keyPressed = c("#FF2B2B2B"), specialFill = c("#FF212121"),
                text = c("#FFFFFFFF"), hint = c("#FF9CA3AF"),
                accent = c("#FF3B82F6"), accentPressed = c("#FF2563EB"), accentText = c("#FFFFFFFF"),
                border = c("#FF303030")
            ),
            ThemePalette(
                id = "slate", name = "Slate",
                description = "Dark slate gray with charcoal keys and steel accents.",
                background = c("#FF282828"), barSurface = c("#FF202020"), panelSurface = c("#FF161616"),
                keyFill = c("#FF191919"), keyPressed = c("#FF383838"), specialFill = c("#FF232323"),
                text = c("#FFFFFFFF"), hint = c("#FF979797"),
                accent = c("#FF64748B"), accentPressed = c("#FF475569"), accentText = c("#FFFFFFFF"),
                border = c("#FF3A3A3A")
            ),
            ThemePalette(
                id = "blackout", name = "Blackout",
                description = "Pitch black for AMOLED screens — pure monochrome, no glow.",
                background = c("#FF000000"), barSurface = c("#FF000000"), panelSurface = c("#FF000000"),
                keyFill = c("#FF000000"), keyPressed = c("#FF383838"), specialFill = c("#FF0D0D0D"),
                text = c("#FFFFFFFF"), hint = c("#FFE0E0E0"),
                accent = c("#FF262626"), accentPressed = c("#FF404040"), accentText = c("#FFFFFFFF"),
                border = c("#FF1F1F1F")
            ),
            ThemePalette(
                id = "neon_ice", name = "Neon Ice",
                description = "Deep navy with icy cyan accents and glowing highlights.",
                background = c("#FF07111F"), barSurface = c("#FF0A1828"), panelSurface = c("#FF061019"),
                keyFill = c("#FF0F2238"), keyPressed = c("#FF173B61"), specialFill = c("#FF13304F"),
                text = c("#FFEAF6FF"), hint = c("#FF7DD3FC"),
                accent = c("#FF38BDF8"), accentPressed = c("#FF0EA5E9"), accentText = c("#FF06121F"),
                border = c("#FF1E3A5F")
            ),
            ThemePalette(
                id = "soft_purple", name = "Soft Purple",
                description = "Muted violet tones for gentle evening contrast.",
                background = c("#FF140A1F"), barSurface = c("#FF1B0F2A"), panelSurface = c("#FF10081A"),
                keyFill = c("#FF261338"), keyPressed = c("#FF3B1D5A"), specialFill = c("#FF2F1946"),
                text = c("#FFF4ECFF"), hint = c("#FFC4B5FD"),
                accent = c("#FFA78BFA"), accentPressed = c("#FF8B5CF6"), accentText = c("#FF1E1233"),
                border = c("#FF3B2A55")
            ),
            ThemePalette(
                id = "evergreen", name = "Evergreen",
                description = "Deep forest greens with a fresh mint accent.",
                background = c("#FF081209"), barSurface = c("#FF0D1B12"), panelSurface = c("#FF0A160E"),
                keyFill = c("#FF15281F"), keyPressed = c("#FF224434"), specialFill = c("#FF1B3529"),
                text = c("#FFECFDF5"), hint = c("#FF6EE7B7"),
                accent = c("#FF34D399"), accentPressed = c("#FF10B981"), accentText = c("#FF06281B"),
                border = c("#FF1E3A2F")
            ),
            ThemePalette(
                id = "ember", name = "Ember",
                description = "Warm charred browns with a glowing amber accent.",
                background = c("#FF1C0B08"), barSurface = c("#FF260F0A"), panelSurface = c("#FF190905"),
                keyFill = c("#FF2E140C"), keyPressed = c("#FF4A2113"), specialFill = c("#FF3A1A0F"),
                text = c("#FFFFF7ED"), hint = c("#FFFDBA74"),
                accent = c("#FFFB923C"), accentPressed = c("#FFF97316"), accentText = c("#FF2A1205"),
                border = c("#FF44251A")
            )
        )
        // Gallery Forest uses one global style, including the special keys.
        val forest = KeyboardTheme(
            id = "forest", displayName = "Forest",
            keyboardBackgroundColor = c("#FF0A241B"), panelRowColor = c("#FF0A241B"),
            keyHintColor = c("#FFDCF2DD"), showKeyBackgrounds = true,
            globalKeyStyle = KeyStyle(
                fillColor = c("#FF183D2D"), textColor = c("#FFDCF2DD"),
                borderColor = c("#FF44745B"), borderWidthDp = 1f
            )
        )
        return palettes.map { ThemePreset(it.name, it.description, fullCoverageTheme(it)) } +
            ThemePreset(forest.displayName, "Pine green keys with pale lettering and soft green borders.", forest)
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun fullCoverageTheme(p: ThemePalette): KeyboardTheme {
        val barText = KeyStyle(textColor = p.text)
        val barBackground = KeyStyle(fillColor = p.barSurface)
        val special = KeyStyle(fillColor = p.specialFill, pressedFillColor = p.keyPressed, textColor = p.text)
        val accent = KeyStyle(fillColor = p.accent, pressedFillColor = p.accentPressed, textColor = p.accentText)
        return KeyboardTheme(
            id = p.id,
            displayName = p.name,
            enabled = true,
            keyboardBackgroundColor = p.background,
            adaptiveColorsEnabled = false,
            panelRowColor = p.barSurface,
            keyHintColor = p.hint,
            cursorLensColor = p.accent,
            keyEffect = KeyboardTheme.EFFECT_NONE,
            globalKeyStyle = KeyStyle(
                fillColor = p.keyFill,
                pressedFillColor = p.keyPressed,
                textColor = p.text,
                borderColor = p.border,
                borderWidthDp = 1f
            ),
            perKeyStyles = mapOf(
                // Modifier / accent keys
                KeyThemeTokens.SHIFT to special,
                KeyThemeTokens.BACKSPACE to special,
                KeyThemeTokens.SYMBOLS to special,
                KeyThemeTokens.ENTER to accent,
                KeyThemeTokens.SPACE to special,
                // Bars and rows (foreground + background)
                KeyThemeTokens.ACTION_BAR to barText,
                KeyThemeTokens.ACTION_BAR_BACKGROUND to barBackground,
                KeyThemeTokens.SUGGESTION_BAR to KeyStyle(fillColor = p.barSurface, pressedFillColor = p.keyPressed, textColor = p.text),
                KeyThemeTokens.SUGGESTION_BAR_BACKGROUND to barBackground,
                KeyThemeTokens.EMOJI_BAR to barText,
                KeyThemeTokens.EMOJI_BAR_BACKGROUND to barBackground,
                KeyThemeTokens.TERMINAL_BAR to special,
                KeyThemeTokens.NUMBER_ROW to barText,
                KeyThemeTokens.NUMBER_ROW_BACKGROUND to barBackground,
                KeyThemeTokens.ARROW_ROW to barText,
                KeyThemeTokens.ARROW_ROW_BACKGROUND to barBackground,
                KeyThemeTokens.SCROLLING_TEXT_ROW to KeyStyle(fillColor = p.barSurface, pressedFillColor = p.keyPressed, textColor = p.text, borderColor = p.barSurface),
                KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND to barBackground,
                // Panels: symbols, clipboard, notes, writer, trackpad, terminal, calculator
                KeyThemeTokens.PANEL_SURFACE to KeyStyle(fillColor = p.panelSurface),
                KeyThemeTokens.PANEL_ROW to KeyStyle(fillColor = p.keyFill, pressedFillColor = p.keyPressed, textColor = p.text),
                KeyThemeTokens.PANEL_ACTION to accent,
                KeyThemeTokens.CALCULATOR_PANEL to KeyStyle(fillColor = p.panelSurface),
                // Long-press symbol popups
                KeyThemeTokens.HOLD_SYMBOL_COMMA to special,
                KeyThemeTokens.HOLD_SYMBOL_PERIOD to special,
                KeyThemeTokens.HOLD_SYMBOL_NUMBER_ROW to special,
                // Spacebar extras: hold-section feedback and the voice waveform
                KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK to KeyStyle(fillColor = withAlpha(p.accent, 0x66)),
                KeyThemeTokens.SPACEBAR_WAVEFORM to KeyStyle(fillColor = p.accent)
            )
        )
    }

    fun applyBlankSlateSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.blankSlate())
    }

    fun applyBasicSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.basic())
    }

    fun applyAdvancedSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.advanced())
    }

    fun applyProgrammerSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.programmer())
    }

    fun applyWriterSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.writer())
    }

    fun applyShowcaseSettings(context: Context) {
        KeyboardPrefs.importLayoutJson(context, PresetPayloads.showcase())
    }
}
