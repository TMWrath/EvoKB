package com.tmwrath.evokb.theme

import android.graphics.Color
import android.graphics.Typeface
import java.io.File

/**
 * Theme skeleton for EvoKB.
 *
 * The important design idea: a theme may define global defaults and then override
 * individual keys by token. This lets future UI theme one key, one row, or a full
 * keyboard without changing the keyboard layout engine.
 */
data class KeyStyle(
    val fillColor: Int? = null,
    val pressedFillColor: Int? = null,
    val textColor: Int? = null,
    val borderColor: Int? = null,
    val borderWidthDp: Float? = null,
    val keyBackgroundVisible: Boolean? = null,
    val fontSizeSp: Float? = null,
    val fontFamily: String? = null,
    val fontStyle: Int? = null,
    val letterSpacingEm: Float? = null
) {
    fun mergedWith(parent: KeyStyle): KeyStyle = KeyStyle(
        fillColor = fillColor ?: parent.fillColor,
        pressedFillColor = pressedFillColor ?: parent.pressedFillColor,
        textColor = textColor ?: parent.textColor,
        borderColor = borderColor ?: parent.borderColor,
        borderWidthDp = borderWidthDp ?: parent.borderWidthDp,
        keyBackgroundVisible = keyBackgroundVisible ?: parent.keyBackgroundVisible,
        fontSizeSp = fontSizeSp ?: parent.fontSizeSp,
        fontFamily = fontFamily ?: parent.fontFamily,
        fontStyle = fontStyle ?: parent.fontStyle,
        letterSpacingEm = letterSpacingEm ?: parent.letterSpacingEm
    )
}

data class KeyboardTheme(
    val id: String = DEFAULT_ID,
    val displayName: String = DEFAULT_NAME,
    val enabled: Boolean = true,
    val keyboardBackgroundColor: Int? = Color.WHITE,
    val keyboardVideo: String? = null,
    val keyboardBackgroundImageUri: String? = null,
    val keyboardBackgroundImageBlur: Int = 0,
    val keyboardBackgroundImageScale: Float = 1.0f,
    val keyboardBackgroundImageOffsetX: Float = 0.5f,
    val keyboardBackgroundImageOffsetY: Float = 0.5f,
    val keyboardBackgroundOverlayColor: Int? = null,
    val keyboardBackgroundOverlayOpacity: Int = 0,
    val adaptiveColorsEnabled: Boolean = false,
    val panelRowColor: Int? = Color.WHITE,
    val keyHintColor: Int? = null,
    // Cursor lens (spacebar-drag bubble) fill. Null = built-in dark bubble; when set, the lens
    // caret/text auto-derive a readable contrast color in KeyboardView.
    val cursorLensColor: Int? = null,
    val showKeyBackgrounds: Boolean = false,
    val keyEffect: String = EFFECT_NONE,
    // Optional per-theme custom colors for the animated key effects. Defaults to NONE (all built-in
    // colors), so a theme that never sets them renders exactly as before. See [EffectColorResolver].
    val effectColors: EffectColors = EffectColors.NONE,
    val globalKeyStyle: KeyStyle = KeyStyle(
        // Transparent fill = floating letters by default. A visible background only
        // appears once the user sets a fill (All Key Background Fill, the Key
        // Backgrounds shortcut, or per-key). pressedFillColor still gives press
        // feedback. textColor is left null so key text adapts to the keyboard
        // background (readable on light or dark); All Key Text Color sets an explicit
        // color. No default border: borders draw only when explicitly set.
        fillColor = Color.TRANSPARENT,
        pressedFillColor = Color.parseColor("#FFE5E7EB")
    ),
    // Rows, bars and panels have no background fill by default — they inherit
    // keyboardBackgroundColor (see KeyboardView.firstOpaqueOr). Set an individual
    // *_background fill to override one of them.
    val perKeyStyles: Map<String, KeyStyle> = emptyMap(),
    val panelAnimations: Map<String, String> = emptyMap(),
    val breathingSpeed: Int = 5
) {
    fun styleFor(token: String): KeyStyle = perKeyStyles[token]?.mergedWith(globalKeyStyle) ?: globalKeyStyle

    companion object {
        const val DEFAULT_ID = "default"
        const val DEFAULT_NAME = "Default"
        const val EFFECT_NONE = "none"
        const val EFFECT_BLOOD_KEYS = "blood_keys"
        const val EFFECT_HORROR_KEYS = "horror_keys" // legacy experimental value; migrate to Blood
        const val EFFECT_ARES_KEYS = "ares_keys"
        const val EFFECT_SIGNAL_LOSS_KEYS = "signal_loss_keys"
        const val EFFECT_ENCRYPTED_KEYS = "encrypted_keys"
        const val EFFECT_BREATHING = "breathing"
        const val EFFECT_RGB_KEYS = "rgb_keys"
        const val EFFECT_LIVING_KEYS = "living_keys"
        const val EFFECT_PENUMBRA_KEYS = "penumbra_keys"
        const val EFFECT_KEY_CAPS = "key_caps"

        fun default(): KeyboardTheme = KeyboardTheme()
    }
}

object KeyThemeTokens {
    const val SHIFT = "shift"
    const val BACKSPACE = "backspace"
    const val ENTER = "enter"
    const val SYMBOLS = "symbols"
    const val SPACE = "space"
    const val COMMA = "comma"
    const val PERIOD = "period"
    const val ARROW_LEFT = "arrow_left"
    const val ARROW_UP = "arrow_up"
    const val ARROW_DOWN = "arrow_down"
    const val ARROW_RIGHT = "arrow_right"
    const val ARROW_ROW = "arrow_row"
    const val ARROW_ROW_BACKGROUND = "arrow_row_background"
    const val NUMBER_ROW = "number_row"
    const val NUMBER_ROW_BACKGROUND = "number_row_background"
    const val TOOLBAR_CLIPBOARD = "toolbar_clipboard"
    const val TOOLBAR_SYMBOLS = "toolbar_symbols"
    const val TOOLBAR_SYMBOL_PAGE = "toolbar_symbol_page"
    const val TOOLBAR_SETTINGS = "toolbar_settings"
    const val ACTION_BAR = "action_bar"
    const val ACTION_BAR_BACKGROUND = "action_bar_background"
    const val EMOJI_BAR = "emoji_bar"
    const val EMOJI_BAR_BACKGROUND = "emoji_bar_background"
    const val TERMINAL_BAR = "terminal_bar"
    const val PANEL_SURFACE = "panel_surface"
    const val PANEL_ROW = "panel_row"
    const val PANEL_ACTION = "panel_action"
    const val CALCULATOR_PANEL = "calculator_panel"
    const val SCROLLING_TEXT_ROW = "scrolling_text_row"
    const val SCROLLING_TEXT_ROW_BACKGROUND = "scrolling_text_row_background"
    const val SUGGESTION_BAR = "suggestion_bar"
    const val SUGGESTION_BAR_BACKGROUND = "suggestion_bar_background"
    const val SPACEBAR_SECTION_FEEDBACK = "spacebar_section_feedback"
    const val SPACEBAR_WAVEFORM = "spacebar_waveform"

    const val HOLD_SYMBOL_COMMA = "hold_symbol_comma"
    const val HOLD_SYMBOL_PERIOD = "hold_symbol_period"
    const val HOLD_SYMBOL_NUMBER_ROW = "hold_symbol_number_row"

    fun letter(ch: Char): String = "letter_${ch.lowercaseChar()}"
    fun digit(ch: Char): String = "digit_$ch"
    fun symbol(label: String): String = "symbol_${label.codePointSlug()}"
    fun holdSymbol(ch: Char): String = "hold_symbol_${ch.lowercaseChar()}"

    /** Theme token for a key's long-press popup, or null when that popup is not themable. */
    fun holdSymbolForKey(key: Char): String? = when {
        key.isLetter() -> holdSymbol(key)
        key == ',' -> HOLD_SYMBOL_COMMA
        key == '.' -> HOLD_SYMBOL_PERIOD
        key.isDigit() -> HOLD_SYMBOL_NUMBER_ROW
        else -> null
    }

    /** Number-row digits and arrow keys are themed through their row token now —
     *  the editor selects the whole row when any of them is tapped. Stale per-key
     *  entries for them (from builds that allowed individual selection) silently
     *  shadow row edits, e.g. one digit keeping an old border color while the rest
     *  of the row updates. */
    fun isRowManagedKeyToken(token: String): Boolean =
        (token.startsWith("digit_") && token.length == "digit_0".length && token.last().isDigit()) ||
            token == ARROW_LEFT || token == ARROW_UP || token == ARROW_DOWN || token == ARROW_RIGHT

    private fun String.codePointSlug(): String = codePoints()
        .toArray()
        .joinToString("_") { it.toString(16) }
}

private object TypefaceResolverCache {
    private const val MAX_RESOLVED_TYPEFACES = 64
    private val fileTypefaces = mutableMapOf<String, Typeface>()
    private val resolvedTypefaces =
        BoundedResolutionCache<String, Int, Typeface, Typeface>(MAX_RESOLVED_TYPEFACES)

    fun resolve(familyValue: String, style: Int, fallback: Typeface): Typeface =
        resolvedTypefaces.getOrPut(familyValue, style, fallback) {
            val family = familyValue.trim()
            when {
                family.isBlank() -> Typeface.create(fallback, style)
                family.startsWith(FontStore.FILE_PREFIX) -> {
                    val path = FontStore.pathFromStoredValue(family)
                    val base = path?.let(::fileTypeface)
                    Typeface.create(base ?: fallback, style)
                }
                File(family).exists() -> {
                    val base = fileTypeface(family)
                    Typeface.create(base ?: fallback, style)
                }
                else -> Typeface.create(family, style)
            }
        }

    private fun fileTypeface(path: String): Typeface? = synchronized(fileTypefaces) {
        fileTypefaces[path]
    } ?: runCatching { Typeface.createFromFile(File(path)) }
        .getOrNull()
        ?.also { loaded ->
            synchronized(fileTypefaces) {
                fileTypefaces[path] = loaded
            }
        }
}

fun KeyStyle.resolveTypeface(fallback: Typeface): Typeface = TypefaceResolverCache.resolve(
    familyValue = fontFamily.orEmpty(),
    style = fontStyle ?: fallback.style,
    fallback = fallback
)

fun parseThemeColorOrNull(value: String?): Int? {
    if (value.isNullOrBlank()) return null
    return runCatching { Color.parseColor(value.trim()) }.getOrNull()
}

fun Int.toThemeColorString(): String = String.format("#%08X", this)

fun Int.toOpaqueThemeColor(): Int = Color.rgb(Color.red(this), Color.green(this), Color.blue(this))
