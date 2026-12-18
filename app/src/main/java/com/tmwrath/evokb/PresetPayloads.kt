package com.tmwrath.evokb

import org.json.JSONArray
import org.json.JSONObject

object PresetPayloads {
    private const val DEFAULT_TERMINAL_COMMANDS = "ls -la|pwd|cd|clear|git status|git pull|npm install|npm run dev|python3|ssh|sudo systemctl status"
    private const val DEFAULT_EMOJI_FAVORITES = "😀 😂 😍 😈 🔥 ✨ ❤️ 👍"

    fun blankSlateValues(): Map<String, Any> = baseValues() + mapOf(
        "suggestionBarEnabled" to false,
        "gestureTypingEnabled" to false,
        "gestureTrailEnabled" to false,
        "cursorLensEnabled" to false,
        "holdDeleteEnabled" to false,
        "numberRowEnabled" to false,
        "arrowRowEnabled" to false,
        "actionBarEnabled" to false,
        "emojiBarEnabled" to false,
        "terminalBarEnabled" to false,
        "terminalCtrlKeyEnabled" to false,
        "terminalSymbolsKeyEnabled" to false,
        "scrollingTextRowEnabled" to false,
        "speechToTextEnabled" to false,
        "autocorrectEnabled" to false,
        "doubleSpacePeriodEnabled" to false,
        "soundOnKeypress" to false,
        "vibrateOnKeypress" to false,
        "scrollableSymbolsEnabled" to true,
        "scrollableSymbolsAllSymbols" to false,
        "holdLettersForSymbols" to false,
        "symbolSwitchesInToolbar" to false,
        "removeSymbolKeyWhenInToolbar" to false,
        "magnetKeysEnabled" to false,
        "magnetStrength" to KeyboardPrefs.DEFAULT_MAGNET_STRENGTH,
        "mirrorInputFieldEnabled" to false,
        "adaptiveTouchExpansionEnabled" to false
    )

    fun basicValues(): Map<String, Any> = blankSlateValues() + mapOf(
        "suggestionBarEnabled" to true,
        "gestureTypingEnabled" to true,
        "gestureTrailEnabled" to true,
        "cursorLensEnabled" to true,
        "holdDeleteEnabled" to true,
        "autocorrectEnabled" to true,
        "doubleSpacePeriodEnabled" to true,
        "soundOnKeypress" to true,
        "vibrateOnKeypress" to true,
        "adaptiveTouchExpansionEnabled" to true
    )

    fun advancedValues(): Map<String, Any> = blankSlateValues() + mapOf(
        "numberRowEnabled" to true,
        "numberRowSymbolHintsEnabled" to true,
        "widerSpacebarEnabled" to true,
        "arrowRowEnabled" to true,
        "actionBarEnabled" to true,
        "scrollableSymbolsEnabled" to true,
        "scrollableSymbolsOrientation" to KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL,
        "scrollableSymbolsAllSymbols" to true,
        "holdLettersForSymbols" to true,
        "vibrateOnKeypress" to true,
        "soundOnKeypress" to true,
        "holdDeleteEnabled" to true,
        "doubleSpacePeriodEnabled" to true,
        "cursorLensEnabled" to true,
        "magnetKeysEnabled" to true,
        "magnetStrength" to 3,
        "suggestionBarEnabled" to true,
        "autocorrectEnabled" to true,
        "speechToTextEnabled" to true,
        "gestureTypingEnabled" to true,
        "gestureTrailEnabled" to true,
        "terminalCtrlKeyEnabled" to false,
        "terminalSymbolsKeyEnabled" to false,
        "adaptiveTouchExpansionEnabled" to true,
        "actionBarPages" to listOf(listOf(KeyboardPrefs.ACTION_CLIPBOARD, KeyboardPrefs.ACTION_CALCULATOR, KeyboardPrefs.ACTION_SETTINGS, KeyboardPrefs.ACTION_SPEECH_TO_TEXT))
    )

    fun programmerValues(): Map<String, Any> = blankSlateValues() + mapOf(
        "numberRowEnabled" to true,
        "numberRowSymbolHintsEnabled" to true,
        "widerSpacebarEnabled" to true,
        "arrowRowEnabled" to true,
        "arrowDoubleTapWordJump" to true,
        "actionBarEnabled" to true,
        "scrollableSymbolsEnabled" to true,
        "scrollableSymbolsOrientation" to KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL,
        "scrollableSymbolsAllSymbols" to true,
        "holdLettersForSymbols" to true,
        "vibrateOnKeypress" to false,
        "soundOnKeypress" to false,
        "holdDeleteEnabled" to true,
        "doubleSpacePeriodEnabled" to false,
        "cursorLensEnabled" to false,
        "magnetKeysEnabled" to false,
        "magnetStrength" to 3,
        "suggestionBarEnabled" to false,
        "autocorrectEnabled" to true,
        "speechToTextEnabled" to true,
        "gestureTypingEnabled" to false,
        "gestureTrailEnabled" to true,
        "terminalBarEnabled" to true,
        "terminalCtrlKeyEnabled" to true,
        "terminalSymbolsKeyEnabled" to true,
        "adaptiveTouchExpansionEnabled" to true,
        "actionBarPages" to listOf(listOf(
            KeyboardPrefs.ACTION_SETTINGS,
            KeyboardPrefs.ACTION_CALCULATOR,
            KeyboardPrefs.ACTION_CLIPBOARD,
            KeyboardPrefs.ACTION_TRACKPAD,
            KeyboardPrefs.ACTION_INDENT,
            KeyboardPrefs.ACTION_SPEECH_TO_TEXT
        ))
    )

    fun writerValues(): Map<String, Any> = blankSlateValues() + mapOf(
        "suggestionBarEnabled" to true,
        "autocorrectEnabled" to true,
        "sentenceCapitalizationEnabled" to true,
        "doubleSpacePeriodEnabled" to true,
        "gestureTypingEnabled" to true,
        "gestureTrailEnabled" to true,
        "speechToTextEnabled" to true,
        "cursorLensEnabled" to true,
        "holdDeleteEnabled" to true,
        "arrowRowEnabled" to true,
        "arrowDoubleTapWordJump" to true,
        "actionBarEnabled" to true,
        "adaptiveTouchExpansionEnabled" to true,
        "vibrateOnKeypress" to true,
        "actionBarPages" to listOf(listOf(
            KeyboardPrefs.ACTION_NOTES,
            KeyboardPrefs.ACTION_WRITER,
            KeyboardPrefs.ACTION_CLIPBOARD,
            KeyboardPrefs.ACTION_EMOJI,
            KeyboardPrefs.ACTION_SETTINGS
        ))
    )

    fun showcaseValues(): Map<String, Any> = blankSlateValues() + mapOf(
        "numberRowEnabled" to true,
        "numberRowSymbolHintsEnabled" to true,
        "widerSpacebarEnabled" to true,
        "arrowRowEnabled" to true,
        "arrowDoubleTapWordJump" to true,
        "actionBarEnabled" to true,
        "emojiBarEnabled" to true,
        "scrollingTextRowEnabled" to true,
        "suggestionBarEnabled" to true,
        "autocorrectEnabled" to true,
        "sentenceCapitalizationEnabled" to true,
        "doubleSpacePeriodEnabled" to true,
        "gestureTypingEnabled" to true,
        "gestureTrailEnabled" to true,
        "speechToTextEnabled" to true,
        "cursorLensEnabled" to true,
        "holdDeleteEnabled" to true,
        "scrollableSymbolsEnabled" to true,
        "scrollableSymbolsOrientation" to KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL,
        "scrollableSymbolsAllSymbols" to true,
        "holdLettersForSymbols" to true,
        "magnetKeysEnabled" to true,
        "magnetStrength" to KeyboardPrefs.DEFAULT_MAGNET_STRENGTH,
        "adaptiveTouchExpansionEnabled" to true,
        "soundOnKeypress" to true,
        "vibrateOnKeypress" to true,
        "actionBarPages" to listOf(
            listOf(
                KeyboardPrefs.ACTION_CLIPBOARD,
                KeyboardPrefs.ACTION_CALCULATOR,
                KeyboardPrefs.ACTION_NOTES,
                KeyboardPrefs.ACTION_WRITER,
                KeyboardPrefs.ACTION_NEXT_PAGE
            ),
            listOf(
                KeyboardPrefs.ACTION_PREV_PAGE,
                KeyboardPrefs.ACTION_TRACKPAD,
                KeyboardPrefs.ACTION_NUMPAD,
                KeyboardPrefs.ACTION_EMOJI,
                KeyboardPrefs.ACTION_INDENT,
                KeyboardPrefs.ACTION_SPEECH_TO_TEXT,
                KeyboardPrefs.ACTION_SETTINGS
            )
        )
    )

    fun blankSlate(): JSONObject = toJson(blankSlateValues())
    fun basic(): JSONObject = toJson(basicValues())
    fun advanced(): JSONObject = toJson(advancedValues())
    fun programmer(): JSONObject = toJson(programmerValues())
    fun writer(): JSONObject = toJson(writerValues())
    fun showcase(): JSONObject = toJson(showcaseValues())

    private fun baseValues(): Map<String, Any> = linkedMapOf(
        "keyboardHeightDp" to 296,
        "keyHeightDp" to 70,
        "keyTextSizeSp" to 24,
        "rowGapDp" to 4,
        "keyTouchExpansionDp" to KeyboardPrefs.DEFAULT_KEY_TOUCH_EXPANSION_DP,
        "numberRowEnabled" to true,
        "numberRowSymbolHintsEnabled" to true,
        "widerSpacebarEnabled" to true,
        "arrowRowEnabled" to true,
        "actionBarEnabled" to true,
        "emojiBarEnabled" to false,
        "terminalBarEnabled" to false,
        "terminalCommands" to DEFAULT_TERMINAL_COMMANDS,
        "emojiFavorites" to DEFAULT_EMOJI_FAVORITES,
        "scrollingTextRowEnabled" to false,
        "scrollingTextRowText" to "EvoKB",
        "scrollingTextRowSpeed" to 4,
        "scrollingTextRowTextSize" to 14,
        "scrollingTextRowTextColor" to "#FF000000",
        "scrollingTextRowBackgroundColor" to "#FFFFFFFF",
        "scrollingTextRowEffect" to KeyboardPrefs.SCROLL_EFFECT_PLAIN,
        "scrollingTextRowContinuous" to false,
        "spacebarTextEnabled" to true,
        "spacebarText" to "EvoKB",
        "spacebarTextSizeSp" to 18,
        "vibrationStrength" to 100,
        "cursorLensTextSizeSp" to 20,
        "cursorLensTopOffsetDp" to 8,
        "cursorDragStepDp" to 16,
        "suggestionBarAlwaysShown" to true,
        "sentenceCapitalizationEnabled" to false,
        "arrowDoubleTapWordJump" to false,
        "gestureAutoTrainEnabled" to false,
        "customBoardGesturesEnabled" to false,
        "boardSymbolGesturesEnabled" to false,
        "gestureTrailColor" to "#FF7DD3FC",
        "gestureTrailSizeDp" to 5,
        "gestureTrailOpacity" to 67,
        "enterLongPressBehavior" to KeyboardPrefs.ENTER_LONG_PRESS_OFF,
        "enterPressBehavior" to KeyboardPrefs.ENTER_LONG_PRESS_SEND,
        "rgbEffectSpeed" to 5,
        "scrollableSymbolsEnabled" to true,
        "scrollableSymbolsOrientation" to KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL,
        "scrollableSymbolsAllSymbols" to true,
        "holdLettersForSymbols" to true,
        "customHoldSymbols" to emptyMap<String, String>(),
        "symbolSwitchesInToolbar" to false,
        "removeSymbolKeyWhenInToolbar" to false,
        "actionBarClipboardPreview" to false,
        "mirrorInputFieldEnabled" to false,
        "layoutBlockOrder" to listOf(
            KeyboardPrefs.BLOCK_ACTION_BAR,
            KeyboardPrefs.BLOCK_EMOJI_BAR,
            KeyboardPrefs.BLOCK_TERMINAL_BAR,
            KeyboardPrefs.BLOCK_SCROLLING_TEXT_ROW,
            KeyboardPrefs.BLOCK_SUGGESTION_BAR,
            KeyboardPrefs.BLOCK_NUMBER_ROW,
            KeyboardPrefs.BLOCK_KEYBOARD,
            KeyboardPrefs.BLOCK_ARROW_ROW
        ),
        "actionBarPages" to listOf(listOf(KeyboardPrefs.ACTION_CLIPBOARD, KeyboardPrefs.ACTION_CALCULATOR, KeyboardPrefs.ACTION_SETTINGS, KeyboardPrefs.ACTION_SPEECH_TO_TEXT))
    )

    private fun toJson(values: Map<String, Any>): JSONObject = JSONObject().apply {
        values.forEach { (key, value) -> put(key, value.toJsonValue()) }
    }

    private fun Any.toJsonValue(): Any = when (this) {
        is Map<*, *> -> JSONObject().also { obj -> forEach { (k, v) -> if (k is String && v != null) obj.put(k, v.toJsonValue()) } }
        is Iterable<*> -> JSONArray().also { arr -> forEach { item -> arr.put(item?.toJsonValue()) } }
        else -> this
    }
}
