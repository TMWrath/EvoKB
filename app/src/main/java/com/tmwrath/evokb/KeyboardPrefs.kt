package com.tmwrath.evokb

import com.tmwrath.evokb.keyboard.PanelAnimation

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object KeyboardPrefs {
    private const val KEY_PANEL_ANIMATION = "panel_animation"
    internal fun getPanelAnimation(context: Context) = PanelAnimation.parse(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PANEL_ANIMATION, null))

    internal fun setPanelAnimation(context: Context, mode: PanelAnimation) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PANEL_ANIMATION, mode.name).apply()
    }

    private const val PREFS = "driftkey_keyboard_prefs"
    private const val KEY_HEIGHT_DP = "keyboard_height_dp"
    private const val KEY_HEIGHT_PERCENT = "keyboard_height_percent" // legacy migration key
    private const val KEY_NUMBER_ROW_ENABLED = "number_row_enabled"
    private const val KEY_NUMBER_ROW_SYMBOL_HINTS_ENABLED = "number_row_symbol_hints_enabled"
    private const val KEY_WIDER_SPACEBAR_ENABLED = "wider_spacebar_enabled"
    private const val KEY_ARROW_ROW_ENABLED = "arrow_row_enabled"
    private const val KEY_NUMPAD_STYLE = "numpad_style"
    private const val KEY_NUMPAD_AUTO_OPEN = "numpad_auto_open"
    private const val KEY_LANDSCAPE_FULL_SCREEN = "landscape_full_screen"
    private const val KEY_ACTION_BAR_ENABLED = "action_bar_enabled"
    private const val KEY_EMOJI_BAR_ENABLED = "emoji_bar_enabled"
    private const val KEY_TERMINAL_BAR_ENABLED = "terminal_bar_enabled"
    private const val KEY_TERMINAL_COMMANDS = "terminal_commands"
    private const val KEY_SCROLLING_TEXT_ROW_ENABLED = "scrolling_text_row_enabled"
    private const val KEY_SCROLLING_TEXT_ROW_TEXT = "scrolling_text_row_text"
    private const val KEY_SCROLLING_TEXT_ROW_SPEED = "scrolling_text_row_speed"
    private const val KEY_SCROLLING_TEXT_ROW_TEXT_SIZE = "scrolling_text_row_text_size"
    private const val KEY_SCROLLING_TEXT_ROW_TEXT_COLOR = "scrolling_text_row_text_color"
    private const val KEY_SCROLLING_TEXT_ROW_BG_COLOR = "scrolling_text_row_bg_color"
    private const val KEY_SCROLLING_TEXT_ROW_EFFECT = "scrolling_text_row_effect"
    private const val KEY_SCROLLING_TEXT_ROW_CONTINUOUS = "scrolling_text_row_continuous"
    private const val KEY_EMOJI_FAVORITES = "emoji_favorites"
    private const val KEY_SPACEBAR_TEXT_ENABLED = "spacebar_text_enabled"
    private const val KEY_SPACEBAR_TEXT = "spacebar_text"
    private const val KEY_SPACEBAR_TEXT_SIZE_SP = "spacebar_text_size_sp"
    private const val KEY_VIBRATE_ON_KEYPRESS = "vibrate_on_keypress"
    private const val KEY_VIBRATION_STRENGTH = "vibration_strength"
    private const val KEY_SOUND_ON_KEYPRESS = "sound_on_keypress"
    private const val KEY_HOLD_DELETE_ENABLED = "hold_delete_enabled"
    private const val KEY_DOUBLE_TAP_DELETE_WORD_ENABLED = "double_tap_delete_word_enabled"
    private const val KEY_DOUBLE_TAP_DELETE_SENSITIVITY_MS = "double_tap_delete_sensitivity_ms"
    private const val KEY_SELECTION_BACKSPACE_ENABLED = "selection_backspace_enabled"
    private const val KEY_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED = "selection_backspace_double_clear_enabled"
    private const val KEY_DOUBLE_SPACE_PERIOD_ENABLED = "double_space_period_enabled"
    private const val KEY_WEB_PANEL_PERIOD_HOLD_ENABLED = "web_panel_period_hold_enabled"
    private const val KEY_SCROLLABLE_SYMBOLS_ENABLED = "scrollable_symbols_enabled"
    private const val KEY_SCROLLABLE_SYMBOLS_ORIENTATION = "scrollable_symbols_orientation"
    private const val KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS = "scrollable_symbols_all_symbols"
    private const val KEY_HOLD_LETTERS_FOR_SYMBOLS = "hold_letters_for_symbols"
    private const val KEY_SYMBOL_KEY_EMOJI_LONG_PRESS = "symbol_key_emoji_long_press"
    private const val KEY_CUSTOM_HOLD_SYMBOLS = "custom_hold_symbols"
    private const val KEY_SYMBOL_SWITCHES_IN_TOOLBAR = "symbol_switches_in_toolbar"
    private const val KEY_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR = "remove_symbol_key_when_in_toolbar"
    private const val KEY_ACTION_BAR_PAGES = "action_bar_pages"
    private const val KEY_ACTION_BAR_CLIPBOARD_PREVIEW = "action_bar_clipboard_preview"
    private const val KEY_BLOCK_ORDER = "layout_block_order"
    private const val KEY_KEY_HEIGHT_DP = "key_visual_height_dp"
    private const val KEY_KEY_TEXT_SIZE_SP = "key_text_size_sp"
    private const val KEY_ROW_GAP_DP = "key_row_gap_dp"
    private const val KEY_KEY_TOUCH_EXPANSION_DP = "key_touch_expansion_dp"
    private const val KEY_ADAPTIVE_TOUCH_EXPANSION_ENABLED = "adaptive_touch_expansion_enabled"
    private const val KEY_CURSOR_LENS_ENABLED = "cursor_lens_enabled"
    private const val KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED = "spacebar_cursor_lens_section_enabled"
    private const val KEY_SPACEBAR_MIC_SECTION_ENABLED = "spacebar_mic_section_enabled"
    private const val KEY_SPACEBAR_SETTINGS_HOLD_ENABLED = "spacebar_settings_hold_enabled"
    private const val KEY_SPACEBAR_HINT_ICONS_ENABLED = "spacebar_hint_icons_enabled"
    private const val KEY_MIRROR_INPUT_FIELD_ENABLED = "mirror_input_field_enabled"
    private const val KEY_TERMINAL_CTRL_KEY_ENABLED = "terminal_ctrl_key_enabled"
    private const val KEY_TERMINAL_SYMBOLS_KEY_ENABLED = "terminal_symbols_key_enabled"
    private const val KEY_CURSOR_LENS_TEXT_SIZE_SP = "cursor_lens_text_size_sp"
    private const val KEY_CURSOR_LENS_TOP_OFFSET_DP = "cursor_lens_top_offset_dp"
    private const val KEY_CURSOR_DRAG_STEP_DP = "cursor_drag_step_dp"
    private const val KEY_MAGNET_KEYS_ENABLED = "magnet_keys_enabled"
    private const val KEY_MAGNET_STRENGTH = "magnet_strength"
    private const val KEY_SUGGESTION_BAR_ENABLED = "suggestion_bar_enabled"
    private const val KEY_SUGGESTION_BAR_ALWAYS_SHOW = "suggestion_bar_always_show"
    private const val KEY_SUGGESTION_COUNT = "suggestion_count"
    private const val KEY_AUTOCORRECT_ENABLED = "autocorrect_enabled"
    private const val KEY_SPEECH_TO_TEXT_ENABLED = "speech_to_text_enabled"
    private const val KEY_LEARNED_USER_WORDS = "learned_user_words"
    private const val KEY_CUSTOM_DICTIONARY_ENTRIES = "custom_dictionary_entries"
    private const val KEY_PERSONAL_LEARNING = "personal_learning"
    private const val KEY_SENTENCE_CAPITALIZATION_ENABLED = "sentence_capitalization_enabled"
    private const val KEY_ARROW_DOUBLE_TAP_WORD_JUMP = "arrow_double_tap_word_jump"
    // Superseded by the landscape Side Dock mode; kept only so migrateSupersededPrefs()
    // can delete stale values written by older versions.
    private const val LEGACY_KEY_LANDSCAPE_ARROW_PADDING = "landscape_arrow_padding"
    private const val LEGACY_KEY_ARROW_STYLE = "arrow_style"
    private const val KEY_LANDSCAPE_MODE = "landscape_keyboard_mode"
    private const val KEY_SIDE_DOCK_WIDTH_PCT = "side_dock_width_pct"
    private const val KEY_GESTURE_TYPING_ENABLED = "gesture_typing_enabled"
    private const val KEY_GESTURE_AUTO_TRAIN_ENABLED = "gesture_auto_train_enabled"
    private const val KEY_CUSTOM_BOARD_GESTURES_ENABLED = "custom_board_gestures_enabled"
    private const val KEY_BOARD_SYMBOL_GESTURES_ENABLED = "board_symbol_gestures_enabled"
    private const val KEY_GESTURE_TRAIL_ENABLED = "gesture_trail_enabled"
    private const val KEY_GESTURE_TRAIL_COLOR = "gesture_trail_color"
    private const val KEY_GESTURE_TRAIL_COLOR_PRESET = "gesture_trail_color_preset" // legacy retry key
    private const val KEY_GESTURE_TRAIL_SIZE_DP = "gesture_trail_size_dp"
    private const val KEY_GESTURE_TRAIL_OPACITY = "gesture_trail_opacity"
    private const val KEY_ENTER_LONG_PRESS_BEHAVIOR = "enter_long_press_behavior"
    private const val KEY_ENTER_PRESS_BEHAVIOR = "enter_press_behavior"
    private const val KEY_SHIFT_TAP_ACTION = "shift_tap_action"
    private const val KEY_SHIFT_DOUBLE_TAP_ACTION = "shift_double_tap_action"
    private const val KEY_SHIFT_HOLD_ACTION = "shift_hold_action"
    private const val KEY_RGB_EFFECT_SPEED = "rgb_effect_speed"
    private const val KEY_EFFECT_ANIMATION_MODE = "effect_animation_mode"
    private const val KEY_LONG_PRESS_DELAY_MS = "long_press_delay_ms"
    const val MIN_LONG_PRESS_DELAY_MS = 250
    const val MAX_LONG_PRESS_DELAY_MS = 700
    const val DEFAULT_LONG_PRESS_DELAY_MS = 400
    private const val KEY_WRITER_COMMIT_DELAY_MS = "writer_commit_delay_ms"
    const val MIN_WRITER_COMMIT_DELAY_MS = 400
    const val MAX_WRITER_COMMIT_DELAY_MS = 2000
    const val DEFAULT_WRITER_COMMIT_DELAY_MS = 900
    const val EFFECT_ANIMATION_SMOOTH = "smooth"
    const val EFFECT_ANIMATION_BALANCED = "balanced"
    const val EFFECT_ANIMATION_POWER_SAVER = "power_saver"
    val EFFECT_ANIMATION_MODES = listOf(EFFECT_ANIMATION_SMOOTH, EFFECT_ANIMATION_BALANCED, EFFECT_ANIMATION_POWER_SAVER)
    const val DEFAULT_EFFECT_ANIMATION_MODE = EFFECT_ANIMATION_BALANCED

    const val MIN_HEIGHT_DP = 208
    const val MAX_HEIGHT_DP = 442
    const val DEFAULT_HEIGHT_DP = 208
    const val RESET_LAYOUT_HEIGHT_DP = 208
    const val MIN_KEY_HEIGHT_DP = 42
    const val MAX_KEY_HEIGHT_DP = 82
    const val DEFAULT_KEY_HEIGHT_DP = 42
    const val RESET_LAYOUT_KEY_HEIGHT_DP = 42
    const val MIN_KEY_TEXT_SIZE_SP = 12
    const val MAX_KEY_TEXT_SIZE_SP = 32
    const val DEFAULT_KEY_TEXT_SIZE_SP = 24
    const val RESET_LAYOUT_KEY_TEXT_SIZE_SP = 24
    const val MIN_ROW_GAP_DP = 4
    const val MAX_ROW_GAP_DP = 34
    const val DEFAULT_ROW_GAP_DP = 4
    const val RESET_LAYOUT_ROW_GAP_DP = 4
    const val MIN_KEY_TOUCH_EXPANSION_DP = 0
    const val MAX_KEY_TOUCH_EXPANSION_DP = 18
    const val DEFAULT_KEY_TOUCH_EXPANSION_DP = 6
    const val DEFAULT_ADAPTIVE_TOUCH_EXPANSION_ENABLED = true
    const val DEFAULT_CURSOR_LENS_ENABLED = false
    const val DEFAULT_SPACEBAR_CURSOR_LENS_SECTION_ENABLED = false
    const val DEFAULT_SPACEBAR_MIC_SECTION_ENABLED = false
    const val DEFAULT_SPACEBAR_SETTINGS_HOLD_ENABLED = false
    // true = show ⚙/🎤 icon hints on the spacebar; false = show "Set"/"Mic" text hints.
    const val DEFAULT_SPACEBAR_HINT_ICONS_ENABLED = true
    const val DEFAULT_MIRROR_INPUT_FIELD_ENABLED = false
    const val DEFAULT_TERMINAL_CTRL_KEY_ENABLED = false
    const val DEFAULT_TERMINAL_SYMBOLS_KEY_ENABLED = false
    const val MIN_CURSOR_LENS_TEXT_SIZE_SP = 14
    const val MAX_CURSOR_LENS_TEXT_SIZE_SP = 28
    const val DEFAULT_CURSOR_LENS_TEXT_SIZE_SP = 20
    const val MIN_CURSOR_LENS_TOP_OFFSET_DP = 0
    const val MAX_CURSOR_LENS_TOP_OFFSET_DP = 96
    const val DEFAULT_CURSOR_LENS_TOP_OFFSET_DP = 8
    const val MIN_CURSOR_DRAG_STEP_DP = 8
    const val MAX_CURSOR_DRAG_STEP_DP = 32
    const val DEFAULT_CURSOR_DRAG_STEP_DP = 16
    const val DEFAULT_MAGNET_KEYS_ENABLED = false
    const val DEFAULT_SUGGESTION_BAR_ENABLED = false
    const val DEFAULT_SUGGESTION_BAR_ALWAYS_SHOW = true
    const val MIN_SUGGESTION_COUNT = 3
    const val MAX_SUGGESTION_COUNT = 6
    const val DEFAULT_SUGGESTION_COUNT = 5
    const val DEFAULT_AUTOCORRECT_ENABLED = false
    const val DEFAULT_SPEECH_TO_TEXT_ENABLED = false
    const val DEFAULT_SENTENCE_CAPITALIZATION_ENABLED = false
    const val DEFAULT_ARROW_DOUBLE_TAP_WORD_JUMP = false
    const val DEFAULT_GESTURE_TYPING_ENABLED = false
    const val DEFAULT_GESTURE_AUTO_TRAIN_ENABLED = false
    const val DEFAULT_CUSTOM_BOARD_GESTURES_ENABLED = false
    const val DEFAULT_BOARD_SYMBOL_GESTURES_ENABLED = false
    const val DEFAULT_GESTURE_TRAIL_ENABLED = false
    const val DEFAULT_GESTURE_TRAIL_COLOR = "#FF7DD3FC"
    const val MIN_GESTURE_TRAIL_SIZE_DP = 3
    const val MAX_GESTURE_TRAIL_SIZE_DP = 10
    const val DEFAULT_GESTURE_TRAIL_SIZE_DP = 5
    const val MIN_GESTURE_TRAIL_OPACITY = 20
    const val MAX_GESTURE_TRAIL_OPACITY = 100
    const val DEFAULT_GESTURE_TRAIL_OPACITY = 67
    const val ENTER_LONG_PRESS_NEWLINE = "newline"
    const val ENTER_LONG_PRESS_SEND = "send"
    const val ENTER_LONG_PRESS_OFF = "off"
    const val DEFAULT_ENTER_LONG_PRESS_BEHAVIOR = ENTER_LONG_PRESS_NEWLINE
    const val DEFAULT_ENTER_PRESS_BEHAVIOR = ENTER_LONG_PRESS_SEND
    val ENTER_LONG_PRESS_BEHAVIORS = listOf(ENTER_LONG_PRESS_NEWLINE, ENTER_LONG_PRESS_SEND, ENTER_LONG_PRESS_OFF)
    const val MIN_RGB_EFFECT_SPEED = 1
    const val MAX_RGB_EFFECT_SPEED = 10
    const val DEFAULT_RGB_EFFECT_SPEED = 5
    const val MIN_MAGNET_STRENGTH = 0
    const val MAX_MAGNET_STRENGTH = 3
    const val DEFAULT_MAGNET_STRENGTH = 1
    const val DEFAULT_NUMBER_ROW_ENABLED = false
    const val DEFAULT_NUMBER_ROW_SYMBOL_HINTS_ENABLED = false
    const val DEFAULT_WIDER_SPACEBAR_ENABLED = false
    const val DEFAULT_ARROW_ROW_ENABLED = false
    // Number Pad layer style. Calculator/classic (7-8-9 on top) is the default
    // because "number pad" usually means a ten-key/calculator block; Phone style
    // (1-2-3 on top) matches PIN/phone-entry expectations.
    const val NUMPAD_STYLE_CALCULATOR = 0
    const val NUMPAD_STYLE_PHONE = 1
    const val DEFAULT_NUMPAD_STYLE = NUMPAD_STYLE_CALCULATOR
    const val DEFAULT_NUMPAD_AUTO_OPEN = true
    const val DEFAULT_LANDSCAPE_FULL_SCREEN = false
    // Landscape keyboard mode (Experimental Side Dock). Standard keeps the normal
    // bottom-attached keyboard; the dock modes turn the keyboard into a tall side
    // panel so the app stays visible/usable on the other side.
    const val LANDSCAPE_MODE_STANDARD = 0
    const val LANDSCAPE_MODE_DOCK_RIGHT = 1
    const val LANDSCAPE_MODE_DOCK_LEFT = 2
    const val DEFAULT_LANDSCAPE_MODE = LANDSCAPE_MODE_STANDARD
    const val MIN_SIDE_DOCK_WIDTH_PCT = 40
    const val MAX_SIDE_DOCK_WIDTH_PCT = 65
    const val DEFAULT_SIDE_DOCK_WIDTH_PCT = 52
    const val DEFAULT_ACTION_BAR_ENABLED = false
    const val DEFAULT_EMOJI_BAR_ENABLED = false
    const val DEFAULT_TERMINAL_BAR_ENABLED = false
    const val DEFAULT_TERMINAL_COMMANDS = "ls -la|pwd|cd|clear|git status|git pull|npm install|npm run dev|python3|ssh|sudo systemctl status"
    const val MAX_TERMINAL_COMMANDS = 16
    const val MAX_TERMINAL_COMMAND_LENGTH = 80
    const val DEFAULT_SCROLLING_TEXT_ROW_ENABLED = false
    const val DEFAULT_SCROLLING_TEXT_ROW_TEXT = "EvoKB"
    const val MIN_SCROLLING_TEXT_ROW_SPEED = 1
    const val MAX_SCROLLING_TEXT_ROW_SPEED = 10
    const val DEFAULT_SCROLLING_TEXT_ROW_SPEED = 4
    const val MIN_SCROLLING_TEXT_ROW_TEXT_SIZE = 10
    const val MAX_SCROLLING_TEXT_ROW_TEXT_SIZE = 24
    const val DEFAULT_SCROLLING_TEXT_ROW_TEXT_SIZE = 14
    const val DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR = "#FF000000"
    const val DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR = "#FFFFFFFF"
    const val DEFAULT_SCROLLING_TEXT_ROW_CONTINUOUS = false
    const val SCROLL_EFFECT_PLAIN = "plain"
    const val SCROLL_EFFECT_GLOW = "glow"
    const val SCROLL_EFFECT_PULSE = "pulse"
    const val SCROLL_EFFECT_GLITCH = "glitch"
    val SCROLLING_TEXT_EFFECTS = listOf(SCROLL_EFFECT_PLAIN, SCROLL_EFFECT_GLOW, SCROLL_EFFECT_PULSE, SCROLL_EFFECT_GLITCH)
    const val MAX_SCROLLING_TEXT_LENGTH = 180
    const val DEFAULT_EMOJI_FAVORITES = "😀 😂 😍 😈 🔥 ✨ ❤️ 👍"
    const val MAX_EMOJI_FAVORITES = 12
    const val DEFAULT_SPACEBAR_TEXT_ENABLED = false
    const val DEFAULT_SPACEBAR_TEXT = "EvoKB"
    const val MIN_SPACEBAR_TEXT_SIZE_SP = 10
    const val MAX_SPACEBAR_TEXT_SIZE_SP = 32
    const val DEFAULT_SPACEBAR_TEXT_SIZE_SP = 18
    const val MAX_SPACEBAR_TEXT_LENGTH = 24
    const val MIN_VIBRATION_STRENGTH = 0
    const val MAX_VIBRATION_STRENGTH = 100
    const val DEFAULT_VIBRATION_STRENGTH = 100
    const val DEFAULT_VIBRATE_ON_KEYPRESS = false
    const val DEFAULT_SOUND_ON_KEYPRESS = false
    const val DEFAULT_HOLD_DELETE_ENABLED = false
    const val DEFAULT_DOUBLE_TAP_DELETE_WORD_ENABLED = false
    const val DEFAULT_DOUBLE_TAP_DELETE_SENSITIVITY_MS = 380 // Similar to shift double-tap but slightly different
    const val DEFAULT_SELECTION_BACKSPACE_ENABLED = true
    const val DEFAULT_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED = true
    const val MIN_DOUBLE_TAP_DELETE_SENSITIVITY_MS = 250
    const val MAX_DOUBLE_TAP_DELETE_SENSITIVITY_MS = 700
    const val DEFAULT_DOUBLE_SPACE_PERIOD_ENABLED = false

    /**
     * Off by default: holding '.' keeps its ordinary alternate popup unless the user opts in
     * from Input → '.' → Key Actions.
     */
    const val DEFAULT_WEB_PANEL_PERIOD_HOLD_ENABLED = false
    const val DEFAULT_SCROLLABLE_SYMBOLS_ENABLED = true
    const val SCROLLABLE_SYMBOLS_HORIZONTAL = "horizontal"
    const val SCROLLABLE_SYMBOLS_VERTICAL = "vertical"
    const val DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION = SCROLLABLE_SYMBOLS_HORIZONTAL
    const val DEFAULT_SCROLLABLE_SYMBOLS_ALL_SYMBOLS = false
    const val DEFAULT_HOLD_LETTERS_FOR_SYMBOLS = false
    const val DEFAULT_SYMBOL_KEY_EMOJI_LONG_PRESS = false
    const val DEFAULT_SYMBOL_SWITCHES_IN_TOOLBAR = false
    const val DEFAULT_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR = false
    const val DEFAULT_ACTION_BAR_CLIPBOARD_PREVIEW = false
    const val ACTION_CLIPBOARD = "clipboard"
    const val ACTION_PREV_PAGE = "prev_page"
    const val ACTION_NEXT_PAGE = "next_page"
    const val ACTION_SYMBOLS = "symbols"
    const val ACTION_SYMBOL_PAGE = "symbol_page"
    const val ACTION_EMOJI = "emoji"
    const val ACTION_SETTINGS = "settings"
    const val ACTION_SPACE = "space"
    const val ACTION_BACKSPACE = "backspace"
    const val ACTION_ENTER = "enter"
    const val ACTION_CALCULATOR = "calculator"
    const val ACTION_SPEECH_TO_TEXT = "speech_to_text"
    const val ACTION_WRITER = "writer"
    const val ACTION_NUMPAD = "numpad"
    const val ACTION_NOTES = "notes"
    const val ACTION_INDENT = "indent"
    const val ACTION_TRACKPAD = "trackpad"
    const val ACTION_DICTIONARY = "dictionary"
    const val MAX_ACTION_BAR_PAGES = 5
    const val MAX_ACTION_BAR_BUTTONS_PER_PAGE = 8
    val AVAILABLE_ACTION_BAR_BUTTONS = listOf(
        ACTION_CLIPBOARD,
        ACTION_PREV_PAGE,
        ACTION_NEXT_PAGE,
        ACTION_SYMBOLS,
        ACTION_EMOJI,
        ACTION_SETTINGS,
        ACTION_SPACE,
        ACTION_BACKSPACE,
        ACTION_ENTER,
        ACTION_CALCULATOR,
        ACTION_SPEECH_TO_TEXT,
        ACTION_WRITER,
        ACTION_NUMPAD,
        ACTION_NOTES,
        ACTION_INDENT,
        ACTION_TRACKPAD,
        ACTION_DICTIONARY
    )
    val DEFAULT_ACTION_BAR_PAGES = listOf(
        listOf(ACTION_CLIPBOARD)
    )
    data class ActionBarButton(val action: String)
    data class ActionBarPage(val buttons: List<ActionBarButton>)
    const val BLOCK_ACTION_BAR = "action_bar"
    const val BLOCK_NUMBER_ROW = "number_row"
    const val BLOCK_EMOJI_BAR = "emoji_bar"
    const val BLOCK_TERMINAL_BAR = "terminal_bar"
    const val BLOCK_SCROLLING_TEXT_ROW = "scrolling_text_row"
    const val BLOCK_SUGGESTION_BAR = "suggestion_bar"
    const val BLOCK_KEYBOARD = "keyboard"
    const val BLOCK_ARROW_ROW = "arrow_row"
    val DEFAULT_BLOCK_ORDER = listOf(BLOCK_ACTION_BAR, BLOCK_EMOJI_BAR, BLOCK_TERMINAL_BAR, BLOCK_SCROLLING_TEXT_ROW, BLOCK_SUGGESTION_BAR, BLOCK_NUMBER_ROW, BLOCK_KEYBOARD, BLOCK_ARROW_ROW)

    fun getHeightDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_HEIGHT_DP)) {
            return prefs.getInt(KEY_HEIGHT_DP, DEFAULT_HEIGHT_DP)
                .coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
        }

        if (!prefs.contains(KEY_HEIGHT_PERCENT)) return DEFAULT_HEIGHT_DP

        // Migrate old percentage-based values into direct dp. Old behavior was
        // baseHeight = 260dp * percent / 100.
        val legacyPercent = prefs.getInt(KEY_HEIGHT_PERCENT, 80).coerceIn(80, 170)
        return (260f * legacyPercent / 100f).roundToInt()
            .coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
    }

    fun setHeightDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_HEIGHT_DP, dp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP))
            .apply()
    }

    fun effectiveMainHeightDp(heightDp: Int, keyHeightDp: Int, rowGapDp: Int): Int {
        return maxOf(
            heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
            (keyHeightDp.coerceIn(MIN_KEY_HEIGHT_DP, MAX_KEY_HEIGHT_DP) +
                rowGapDp.coerceIn(MIN_ROW_GAP_DP, MAX_ROW_GAP_DP)) * 4
        )
    }

    fun getEffectiveMainHeightDp(context: Context): Int {
        return effectiveMainHeightDp(getHeightDp(context), getKeyHeightDp(context), getRowGapDp(context))
    }

    fun registerChangeListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(listener)
    }

    const val ADAPTIVE = "adaptive_learning_enabled"
    const val RESET_GENERATION = "adaptive_reset_generation"
    fun adaptiveLearning(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(ADAPTIVE, true)

    fun setAdaptiveLearning(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ADAPTIVE, enabled).apply()
    }

    fun resetAdaptiveLearning(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_LEARNED_USER_WORDS).remove(KEY_PERSONAL_LEARNING)
            .putLong(RESET_GENERATION, prefs.getLong(RESET_GENERATION, 0) + 1).apply()
    }

    fun getLearnedUserWords(context: Context): Map<String, Int> =
        if (adaptiveLearning(context)) storedWords(context) else emptyMap()

    fun storedWords(context: Context): Map<String, Int> {
        val serialized = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LEARNED_USER_WORDS, "")
            .orEmpty()
        return UserWordLearningEngine.decode(serialized)
    }

    fun setLearnedUserWords(context: Context, words: Map<String, Int>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LEARNED_USER_WORDS, UserWordLearningEngine.encode(words))
            .apply()
    }

    private fun rawLearnedUserWords(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LEARNED_USER_WORDS, "").orEmpty()

    fun recordLearnedUserWord(context: Context, rawWord: String): Map<String, Int> {
        if (!adaptiveLearning(context)) return emptyMap()
        // Persist with a last-used day so eviction/decay can weigh recency, not just count.
        val stats = UserWordLearningEngine.decodeStats(rawLearnedUserWords(context))
        val nowDay = UserWordLearningEngine.dayOf(System.currentTimeMillis())
        val updated = UserWordLearningEngine.recordWordStats(stats, rawWord, nowDay)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LEARNED_USER_WORDS, UserWordLearningEngine.encodeStats(updated))
            .apply()
        return updated.mapValues { it.value.count }
    }

    /**
     * Decays the learned-word dictionary: words idle for 30+ days lose half their weight,
     * fully-decayed words are dropped. Cheap and idempotent — call on app/keyboard start.
     */
    fun pruneLearnedUserWords(context: Context, suspect: (String) -> Boolean, refresh: () -> Unit) {
        if (!adaptiveLearning(context)) return
        val snapshot = UserWordLearningEngine.decodeStats(rawLearnedUserWords(context))
        if (snapshot.isEmpty()) return
        val day = UserWordLearningEngine.dayOf(System.currentTimeMillis())
        val cleaned = UserWordLearningEngine.pruneDecay(snapshot, day).filterKeys { !suspect(it) }
        if (cleaned == snapshot) return
        // Serialize with keyboard writes and reset on the UI thread. Never restore a removed entry.
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (!adaptiveLearning(context)) return@post
            val live = UserWordLearningEngine.decodeStats(rawLearnedUserWords(context)).toMutableMap()
            snapshot.forEach { (word, stat) ->
                if (live[word] == stat) {
                    val next = cleaned[word]
                    if (next == null) live.remove(word) else live[word] = next
                }
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_LEARNED_USER_WORDS, UserWordLearningEngine.encodeStats(live)).apply()
            refresh()
        }
    }

    fun getCustomDictionaryEntries(context: Context): List<String> {
        val serialized = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_DICTIONARY_ENTRIES, "")
            .orEmpty()
        return serialized.lineSequence()
            .map { sanitizeCustomDictionaryEntry(it) }
            .filter { it.length in 2..80 }
            .distinctBy { it.lowercase() }
            .take(500)
            .toList()
    }

    fun setCustomDictionaryEntries(context: Context, entries: List<String>) {
        val cleaned = entries
            .map { sanitizeCustomDictionaryEntry(it) }
            .filter { it.length in 2..80 }
            .distinctBy { it.lowercase() }
            .take(500)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_DICTIONARY_ENTRIES, cleaned.joinToString("\n"))
            .apply()
    }

    fun addCustomDictionaryEntry(context: Context, rawEntry: String): List<String> {
        val entry = sanitizeCustomDictionaryEntry(rawEntry)
        if (entry.length !in 2..80) return getCustomDictionaryEntries(context)
        val updated = (listOf(entry) + getCustomDictionaryEntries(context))
            .distinctBy { it.lowercase() }
        setCustomDictionaryEntries(context, updated)
        return getCustomDictionaryEntries(context)
    }

    fun removeCustomDictionaryEntry(context: Context, rawEntry: String): List<String> {
        val target = sanitizeCustomDictionaryEntry(rawEntry).lowercase()
        val updated = getCustomDictionaryEntries(context).filterNot { it.lowercase() == target }
        setCustomDictionaryEntries(context, updated)
        return updated
    }

    private fun sanitizeCustomDictionaryEntry(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s+"), " ")
            .filter { ch -> ch.isLetterOrDigit() || ch in setOf('@', '.', '_', '-', '+', '#', '/', '&', '\'', ' ') }
    }

    fun getPersonalLearning(context: Context): PersonalLearningEngine.LearningData =
        if (adaptiveLearning(context)) storedLearning(context) else PersonalLearningEngine.LearningData()

    fun storedLearning(context: Context): PersonalLearningEngine.LearningData {
        val serialized = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PERSONAL_LEARNING, "").orEmpty()
        return runCatching { PersonalLearningEngine.decode(serialized) }
            .getOrDefault(PersonalLearningEngine.LearningData())
    }

    fun savePersonalLearning(context: Context, data: PersonalLearningEngine.LearningData) {
        if (!adaptiveLearning(context)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PERSONAL_LEARNING, PersonalLearningEngine.encode(data))
            .apply()
    }

    fun getKeyHeightDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_KEY_HEIGHT_DP, DEFAULT_KEY_HEIGHT_DP)
            .coerceIn(MIN_KEY_HEIGHT_DP, MAX_KEY_HEIGHT_DP)
    }

    fun setKeyHeightDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_KEY_HEIGHT_DP, dp.coerceIn(MIN_KEY_HEIGHT_DP, MAX_KEY_HEIGHT_DP))
            .apply()
    }

    fun getKeyTextSizeSp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_KEY_TEXT_SIZE_SP, DEFAULT_KEY_TEXT_SIZE_SP)
            .coerceIn(MIN_KEY_TEXT_SIZE_SP, MAX_KEY_TEXT_SIZE_SP)
    }

    fun setKeyTextSizeSp(context: Context, sp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_KEY_TEXT_SIZE_SP, sp.coerceIn(MIN_KEY_TEXT_SIZE_SP, MAX_KEY_TEXT_SIZE_SP))
            .apply()
    }

    fun getRowGapDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_ROW_GAP_DP, DEFAULT_ROW_GAP_DP)
            .coerceIn(MIN_ROW_GAP_DP, MAX_ROW_GAP_DP)
    }

    fun setRowGapDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_ROW_GAP_DP, dp.coerceIn(MIN_ROW_GAP_DP, MAX_ROW_GAP_DP))
            .apply()
    }

    fun getKeyTouchExpansionDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_KEY_TOUCH_EXPANSION_DP, DEFAULT_KEY_TOUCH_EXPANSION_DP)
            .coerceIn(MIN_KEY_TOUCH_EXPANSION_DP, MAX_KEY_TOUCH_EXPANSION_DP)
    }

    fun setKeyTouchExpansionDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_KEY_TOUCH_EXPANSION_DP, dp.coerceIn(MIN_KEY_TOUCH_EXPANSION_DP, MAX_KEY_TOUCH_EXPANSION_DP))
            .apply()
    }

    fun isAdaptiveTouchExpansionEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ADAPTIVE_TOUCH_EXPANSION_ENABLED, DEFAULT_ADAPTIVE_TOUCH_EXPANSION_ENABLED)
    }

    fun setAdaptiveTouchExpansionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ADAPTIVE_TOUCH_EXPANSION_ENABLED, enabled)
            .apply()
    }

    fun isCursorLensEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_CURSOR_LENS_ENABLED, DEFAULT_CURSOR_LENS_ENABLED)
    }

    fun setCursorLensEnabled(context: Context, enabled: Boolean) {
        // Cursor Lens is a single user-facing feature. Keep the legacy spacebar-section
        // flag in sync so old presets/imports or secondary panels cannot make the UI
        // look enabled while the spacebar activation path is effectively stale/off.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CURSOR_LENS_ENABLED, enabled)
            .putBoolean(KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, enabled)
            .apply()
    }

    fun isSpacebarCursorLensSectionEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, DEFAULT_SPACEBAR_CURSOR_LENS_SECTION_ENABLED)
    }

    fun setSpacebarCursorLensSectionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, enabled)
            .apply()
    }

    fun isMirrorInputFieldEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_MIRROR_INPUT_FIELD_ENABLED, DEFAULT_MIRROR_INPUT_FIELD_ENABLED)
    }

    fun setMirrorInputFieldEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MIRROR_INPUT_FIELD_ENABLED, enabled)
            .apply()
    }

    fun isTerminalCtrlKeyEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_TERMINAL_CTRL_KEY_ENABLED, DEFAULT_TERMINAL_CTRL_KEY_ENABLED)
    }

    fun setTerminalCtrlKeyEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TERMINAL_CTRL_KEY_ENABLED, enabled)
            .apply()
    }

    fun isTerminalSymbolsKeyEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_TERMINAL_SYMBOLS_KEY_ENABLED, DEFAULT_TERMINAL_SYMBOLS_KEY_ENABLED)
    }

    fun setTerminalSymbolsKeyEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TERMINAL_SYMBOLS_KEY_ENABLED, enabled)
            .apply()
    }

    fun isMagnetKeysEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_MAGNET_KEYS_ENABLED, DEFAULT_MAGNET_KEYS_ENABLED)
    }

    fun setMagnetKeysEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MAGNET_KEYS_ENABLED, enabled)
            .apply()
    }

    fun isGestureTypingEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_GESTURE_TYPING_ENABLED, DEFAULT_GESTURE_TYPING_ENABLED)
    }

    fun setGestureTypingEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GESTURE_TYPING_ENABLED, enabled)
            .apply()
    }

    fun isGestureAutoTrainEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_GESTURE_AUTO_TRAIN_ENABLED, DEFAULT_GESTURE_AUTO_TRAIN_ENABLED)
    }

    fun setGestureAutoTrainEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GESTURE_AUTO_TRAIN_ENABLED, enabled)
            .apply()
    }

    fun areCustomBoardGesturesEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_CUSTOM_BOARD_GESTURES_ENABLED, DEFAULT_CUSTOM_BOARD_GESTURES_ENABLED)
    }

    fun setCustomBoardGesturesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CUSTOM_BOARD_GESTURES_ENABLED, enabled)
            .apply()
    }

    fun areBoardSymbolGesturesEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val legacyDefault = prefs.getBoolean(KEY_CUSTOM_BOARD_GESTURES_ENABLED, DEFAULT_BOARD_SYMBOL_GESTURES_ENABLED)
        return prefs.getBoolean(KEY_BOARD_SYMBOL_GESTURES_ENABLED, legacyDefault)
    }

    fun setBoardSymbolGesturesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BOARD_SYMBOL_GESTURES_ENABLED, enabled)
            .apply()
    }

    fun penumbraTrail(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean("gesture_penumbra_trail", false)

    fun setPenumbraTrail(context: Context, enabled: Boolean) = setTrail(context, "gesture_penumbra_trail", enabled)
    fun setGlitchTrail(context: Context, enabled: Boolean) = setTrail(context, "gesture_glitch_trail", enabled)
    fun setFireTrail(context: Context, enabled: Boolean) = setTrail(context, "gesture_fire_trail", enabled)

    private fun setTrail(context: Context, key: String, enabled: Boolean) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (enabled) {
            edit.putBoolean("gesture_penumbra_trail", false)
                .putBoolean("gesture_fire_trail", false)
                .putBoolean("gesture_glitch_trail", false)
        }
        edit.putBoolean(key, enabled).apply()
    }

    fun glitchTrail(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean("gesture_glitch_trail", false)
    fun fireTrail(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean("gesture_fire_trail", false)

    fun isGestureTrailEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_GESTURE_TRAIL_ENABLED)) {
            return prefs.getBoolean(KEY_GESTURE_TRAIL_ENABLED, DEFAULT_GESTURE_TRAIL_ENABLED)
        }
        return isGestureTypingEnabled(context)
    }

    fun setGestureTrailEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GESTURE_TRAIL_ENABLED, enabled)
            .apply()
    }

    fun getEnterLongPressBehavior(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ENTER_LONG_PRESS_BEHAVIOR, DEFAULT_ENTER_LONG_PRESS_BEHAVIOR)
            ?.takeIf { it in ENTER_LONG_PRESS_BEHAVIORS }
            ?: DEFAULT_ENTER_LONG_PRESS_BEHAVIOR
    }

    fun setEnterLongPressBehavior(context: Context, behavior: String) {
        val cleaned = behavior.takeIf { it in ENTER_LONG_PRESS_BEHAVIORS } ?: DEFAULT_ENTER_LONG_PRESS_BEHAVIOR
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTER_LONG_PRESS_BEHAVIOR, cleaned)
            .apply()
    }

    fun getEnterPressBehavior(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ENTER_PRESS_BEHAVIOR, DEFAULT_ENTER_PRESS_BEHAVIOR)
            ?.takeIf { it in ENTER_LONG_PRESS_BEHAVIORS }
            ?: DEFAULT_ENTER_PRESS_BEHAVIOR
    }

    fun setEnterPressBehavior(context: Context, behavior: String) {
        val cleaned = behavior.takeIf { it in ENTER_LONG_PRESS_BEHAVIORS } ?: DEFAULT_ENTER_PRESS_BEHAVIOR
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTER_PRESS_BEHAVIOR, cleaned)
            .apply()
    }

    fun enterLongPressBehaviorLabel(behavior: String): String = when (behavior) {
        ENTER_LONG_PRESS_NEWLINE -> "New line"
        ENTER_LONG_PRESS_SEND -> "Enter / Send"
        ENTER_LONG_PRESS_OFF -> "Off"
        else -> behavior
    }

    // ---- Shift key actions (tap / double-tap / hold) ----
    const val SHIFT_ACTION_CAP_NEXT = "cap_next"
    const val SHIFT_ACTION_CAPS_LOCK = "caps_lock"
    const val SHIFT_ACTION_WORD_CASE = "word_case_cycle"
    const val SHIFT_ACTION_NONE = "none"
    val SHIFT_ACTIONS = listOf(SHIFT_ACTION_CAP_NEXT, SHIFT_ACTION_CAPS_LOCK, SHIFT_ACTION_WORD_CASE, SHIFT_ACTION_NONE)

    fun shiftActionLabel(action: String): String = when (action) {
        SHIFT_ACTION_CAP_NEXT -> "Cap Next Letter"
        SHIFT_ACTION_CAPS_LOCK -> "Caps Lock"
        SHIFT_ACTION_WORD_CASE -> "Word Case Cycle"
        SHIFT_ACTION_NONE -> "Nothing"
        else -> action
    }

    private fun shiftAction(context: Context, key: String, default: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, default)
            ?.takeIf { it in SHIFT_ACTIONS } ?: default

    private fun setShiftAction(context: Context, key: String, action: String) {
        val cleaned = action.takeIf { it in SHIFT_ACTIONS } ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, cleaned).apply()
    }

    fun getShiftTapAction(context: Context): String = shiftAction(context, KEY_SHIFT_TAP_ACTION, SHIFT_ACTION_CAP_NEXT)
    fun setShiftTapAction(context: Context, action: String) = setShiftAction(context, KEY_SHIFT_TAP_ACTION, action)
    fun getShiftDoubleTapAction(context: Context): String = shiftAction(context, KEY_SHIFT_DOUBLE_TAP_ACTION, SHIFT_ACTION_CAPS_LOCK)
    fun setShiftDoubleTapAction(context: Context, action: String) = setShiftAction(context, KEY_SHIFT_DOUBLE_TAP_ACTION, action)
    fun getShiftHoldAction(context: Context): String = shiftAction(context, KEY_SHIFT_HOLD_ACTION, SHIFT_ACTION_WORD_CASE)
    fun setShiftHoldAction(context: Context, action: String) = setShiftAction(context, KEY_SHIFT_HOLD_ACTION, action)


    private fun parseThemeColor(value: String?): Int? = runCatching {
        val trimmed = value?.trim().orEmpty()
        when {
            trimmed.matches(Regex("#[0-9A-Fa-f]{6}")) -> android.graphics.Color.parseColor(trimmed)
            trimmed.matches(Regex("#[0-9A-Fa-f]{8}")) -> android.graphics.Color.parseColor(trimmed)
            else -> null
        }
    }.getOrNull()

    private fun Int.toThemeColorString(): String = String.format("#%08X", this)

    fun getGestureTrailColor(context: Context): Int {
        val fallback = parseThemeColor(DEFAULT_GESTURE_TRAIL_COLOR) ?: android.graphics.Color.rgb(125, 211, 252)
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_GESTURE_TRAIL_COLOR, null)
            parseThemeColor(raw)?.let { return@runCatching it }
            when (prefs.getString(KEY_GESTURE_TRAIL_COLOR_PRESET, null)) {
                "white" -> android.graphics.Color.WHITE
                "green" -> android.graphics.Color.rgb(52, 211, 153)
                "purple" -> android.graphics.Color.rgb(192, 132, 252)
                "red" -> android.graphics.Color.rgb(248, 113, 113)
                "orange" -> android.graphics.Color.rgb(251, 146, 60)
                else -> fallback
            }
        }.getOrElse { fallback }
    }

    fun setGestureTrailColor(context: Context, color: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GESTURE_TRAIL_COLOR, color.toThemeColorString())
            .apply()
    }

    // Compatibility shim: Suggestion Bar now behaves like a normal row.
    // If enabled, it is always shown; the old auto-hide/always-show preference is ignored.
    fun isSuggestionBarAlwaysShown(context: Context): Boolean = true

    fun setSuggestionBarAlwaysShown(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SUGGESTION_BAR_ALWAYS_SHOW, true)
            .apply()
    }

    fun isSuggestionBarEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SUGGESTION_BAR_ENABLED, DEFAULT_SUGGESTION_BAR_ENABLED)

    fun setSuggestionBarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SUGGESTION_BAR_ENABLED, enabled)
            .apply()
    }

    fun getSuggestionCount(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt(KEY_SUGGESTION_COUNT, DEFAULT_SUGGESTION_COUNT)
        .coerceIn(MIN_SUGGESTION_COUNT, MAX_SUGGESTION_COUNT)

    fun setSuggestionCount(context: Context, count: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SUGGESTION_COUNT, count.coerceIn(MIN_SUGGESTION_COUNT, MAX_SUGGESTION_COUNT))
            .apply()
    }

    fun isAutocorrectEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_AUTOCORRECT_ENABLED, DEFAULT_AUTOCORRECT_ENABLED)

    fun setAutocorrectEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTOCORRECT_ENABLED, enabled)
            .apply()
    }

    private const val KEY_TRAINER = "rhotacism_trainer_enabled"
    fun trainerEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_TRAINER, false)

    fun setTrainerEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_TRAINER, enabled).apply()
    }

    fun isSpeechToTextEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SPEECH_TO_TEXT_ENABLED, DEFAULT_SPEECH_TO_TEXT_ENABLED)

    fun setSpeechToTextEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPEECH_TO_TEXT_ENABLED, enabled)
            .apply()
    }

    fun isSpacebarMicSectionEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SPACEBAR_MIC_SECTION_ENABLED, DEFAULT_SPACEBAR_MIC_SECTION_ENABLED)

    fun setSpacebarMicSectionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_MIC_SECTION_ENABLED, enabled)
            .apply()
    }

    fun isSpacebarSettingsHoldEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SPACEBAR_SETTINGS_HOLD_ENABLED, DEFAULT_SPACEBAR_SETTINGS_HOLD_ENABLED)

    fun setSpacebarSettingsHoldEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_SETTINGS_HOLD_ENABLED, enabled)
            .apply()
    }

    fun isSpacebarHintIconsEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SPACEBAR_HINT_ICONS_ENABLED, DEFAULT_SPACEBAR_HINT_ICONS_ENABLED)

    fun setSpacebarHintIconsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_HINT_ICONS_ENABLED, enabled)
            .apply()
    }

    fun isSymbolKeyEmojiLongPressEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SYMBOL_KEY_EMOJI_LONG_PRESS, DEFAULT_SYMBOL_KEY_EMOJI_LONG_PRESS)

    fun setSymbolKeyEmojiLongPressEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SYMBOL_KEY_EMOJI_LONG_PRESS, enabled)
            .apply()
    }

    fun isSentenceCapitalizationEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_SENTENCE_CAPITALIZATION_ENABLED, DEFAULT_SENTENCE_CAPITALIZATION_ENABLED)

    fun setSentenceCapitalizationEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SENTENCE_CAPITALIZATION_ENABLED, enabled)
            .apply()
    }


    fun isArrowDoubleTapWordJumpEnabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_ARROW_DOUBLE_TAP_WORD_JUMP, DEFAULT_ARROW_DOUBLE_TAP_WORD_JUMP)

    fun setArrowDoubleTapWordJumpEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ARROW_DOUBLE_TAP_WORD_JUMP, enabled)
            .apply()
    }

    fun getGestureTrailSizeDp(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_GESTURE_TRAIL_SIZE_DP, DEFAULT_GESTURE_TRAIL_SIZE_DP)
            .coerceIn(MIN_GESTURE_TRAIL_SIZE_DP, MAX_GESTURE_TRAIL_SIZE_DP)
    }

    fun setGestureTrailSizeDp(context: Context, sizeDp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GESTURE_TRAIL_SIZE_DP, sizeDp.coerceIn(MIN_GESTURE_TRAIL_SIZE_DP, MAX_GESTURE_TRAIL_SIZE_DP))
            .apply()
    }

    fun getGestureTrailOpacity(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_GESTURE_TRAIL_OPACITY, DEFAULT_GESTURE_TRAIL_OPACITY)
            .coerceIn(MIN_GESTURE_TRAIL_OPACITY, MAX_GESTURE_TRAIL_OPACITY)
    }

    fun setGestureTrailOpacity(context: Context, opacity: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GESTURE_TRAIL_OPACITY, opacity.coerceIn(MIN_GESTURE_TRAIL_OPACITY, MAX_GESTURE_TRAIL_OPACITY))
            .apply()
    }


    fun getRgbEffectSpeed(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_RGB_EFFECT_SPEED, DEFAULT_RGB_EFFECT_SPEED)
            .coerceIn(MIN_RGB_EFFECT_SPEED, MAX_RGB_EFFECT_SPEED)
    }

    fun setRgbEffectSpeed(context: Context, speed: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RGB_EFFECT_SPEED, speed.coerceIn(MIN_RGB_EFFECT_SPEED, MAX_RGB_EFFECT_SPEED))
            .apply()
    }

    fun getEffectAnimationMode(context: Context): String {
        val mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EFFECT_ANIMATION_MODE, DEFAULT_EFFECT_ANIMATION_MODE)
        return if (mode in EFFECT_ANIMATION_MODES) mode!! else DEFAULT_EFFECT_ANIMATION_MODE
    }

    fun setEffectAnimationMode(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EFFECT_ANIMATION_MODE, if (mode in EFFECT_ANIMATION_MODES) mode else DEFAULT_EFFECT_ANIMATION_MODE)
            .apply()
    }

    /** Frame interval for animated key effects and the scrolling text row. */
    fun effectAnimationFrameDelayMs(context: Context): Long = when (getEffectAnimationMode(context)) {
        EFFECT_ANIMATION_SMOOTH -> 16L
        EFFECT_ANIMATION_POWER_SAVER -> 66L
        else -> 33L
    }

    fun getLongPressDelayMs(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt(KEY_LONG_PRESS_DELAY_MS, DEFAULT_LONG_PRESS_DELAY_MS)
        .coerceIn(MIN_LONG_PRESS_DELAY_MS, MAX_LONG_PRESS_DELAY_MS)

    fun setLongPressDelayMs(context: Context, delayMs: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LONG_PRESS_DELAY_MS, delayMs.coerceIn(MIN_LONG_PRESS_DELAY_MS, MAX_LONG_PRESS_DELAY_MS))
            .apply()
    }

    fun getWriterCommitDelayMs(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt(KEY_WRITER_COMMIT_DELAY_MS, DEFAULT_WRITER_COMMIT_DELAY_MS)
        .coerceIn(MIN_WRITER_COMMIT_DELAY_MS, MAX_WRITER_COMMIT_DELAY_MS)

    fun setWriterCommitDelayMs(context: Context, delayMs: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_WRITER_COMMIT_DELAY_MS, delayMs.coerceIn(MIN_WRITER_COMMIT_DELAY_MS, MAX_WRITER_COMMIT_DELAY_MS))
            .apply()
    }

    fun getMagnetStrength(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_MAGNET_STRENGTH, DEFAULT_MAGNET_STRENGTH)
            .coerceIn(MIN_MAGNET_STRENGTH, MAX_MAGNET_STRENGTH)
    }

    fun setMagnetStrength(context: Context, strength: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MAGNET_STRENGTH, strength.coerceIn(MIN_MAGNET_STRENGTH, MAX_MAGNET_STRENGTH))
            .apply()
    }

    fun magnetStrengthName(strength: Int): String = when (strength.coerceIn(MIN_MAGNET_STRENGTH, MAX_MAGNET_STRENGTH)) {
        0 -> "Gentle"
        2 -> "Strong"
        3 -> "Wild"
        else -> "Normal"
    }

    fun getCursorLensTextSizeSp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_CURSOR_LENS_TEXT_SIZE_SP, DEFAULT_CURSOR_LENS_TEXT_SIZE_SP)
            .coerceIn(MIN_CURSOR_LENS_TEXT_SIZE_SP, MAX_CURSOR_LENS_TEXT_SIZE_SP)
    }

    fun setCursorLensTextSizeSp(context: Context, sp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CURSOR_LENS_TEXT_SIZE_SP, sp.coerceIn(MIN_CURSOR_LENS_TEXT_SIZE_SP, MAX_CURSOR_LENS_TEXT_SIZE_SP))
            .apply()
    }

    fun getCursorLensTopOffsetDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_CURSOR_LENS_TOP_OFFSET_DP, DEFAULT_CURSOR_LENS_TOP_OFFSET_DP)
            .coerceIn(MIN_CURSOR_LENS_TOP_OFFSET_DP, MAX_CURSOR_LENS_TOP_OFFSET_DP)
    }

    fun setCursorLensTopOffsetDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CURSOR_LENS_TOP_OFFSET_DP, dp.coerceIn(MIN_CURSOR_LENS_TOP_OFFSET_DP, MAX_CURSOR_LENS_TOP_OFFSET_DP))
            .apply()
    }

    fun getCursorDragStepDp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_CURSOR_DRAG_STEP_DP, DEFAULT_CURSOR_DRAG_STEP_DP)
            .coerceIn(MIN_CURSOR_DRAG_STEP_DP, MAX_CURSOR_DRAG_STEP_DP)
    }

    fun setCursorDragStepDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CURSOR_DRAG_STEP_DP, dp.coerceIn(MIN_CURSOR_DRAG_STEP_DP, MAX_CURSOR_DRAG_STEP_DP))
            .apply()
    }

    fun isNumberRowEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_NUMBER_ROW_ENABLED, DEFAULT_NUMBER_ROW_ENABLED)
    }

    fun setNumberRowEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NUMBER_ROW_ENABLED, enabled)
            .apply()
    }

    fun areNumberRowSymbolHintsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_NUMBER_ROW_SYMBOL_HINTS_ENABLED, DEFAULT_NUMBER_ROW_SYMBOL_HINTS_ENABLED)
    }

    fun setNumberRowSymbolHintsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NUMBER_ROW_SYMBOL_HINTS_ENABLED, enabled)
            .apply()
    }

    fun isWiderSpacebarEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_WIDER_SPACEBAR_ENABLED, DEFAULT_WIDER_SPACEBAR_ENABLED)
    }

    fun setWiderSpacebarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WIDER_SPACEBAR_ENABLED, enabled)
            .apply()
    }

    fun isArrowRowEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ARROW_ROW_ENABLED, DEFAULT_ARROW_ROW_ENABLED)
    }

    fun setArrowRowEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ARROW_ROW_ENABLED, enabled)
            .apply()
    }

    /**
     * One-time cleanup of preferences whose runtime branches were removed when the
     * landscape Side Dock replaced the old landscape arrow-key options. Nothing reads
     * these keys anymore; deleting them guarantees stale values can never resurface.
     */
    fun migrateSupersededPrefs(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(LEGACY_KEY_LANDSCAPE_ARROW_PADDING) || prefs.contains(LEGACY_KEY_ARROW_STYLE)) {
            prefs.edit()
                .remove(LEGACY_KEY_LANDSCAPE_ARROW_PADDING)
                .remove(LEGACY_KEY_ARROW_STYLE)
                .apply()
        }
    }

    fun getNumberPadStyle(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return when (prefs.getInt(KEY_NUMPAD_STYLE, DEFAULT_NUMPAD_STYLE)) {
            NUMPAD_STYLE_PHONE -> NUMPAD_STYLE_PHONE
            else -> NUMPAD_STYLE_CALCULATOR
        }
    }

    fun setNumberPadStyle(context: Context, style: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_NUMPAD_STYLE, if (style == NUMPAD_STYLE_PHONE) NUMPAD_STYLE_PHONE else NUMPAD_STYLE_CALCULATOR)
            .apply()
    }

    fun isNumberPadAutoOpenEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_NUMPAD_AUTO_OPEN, DEFAULT_NUMPAD_AUTO_OPEN)
    }

    fun setNumberPadAutoOpenEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NUMPAD_AUTO_OPEN, enabled)
            .apply()
    }

    /** Landscape keyboard mode: standard bottom keyboard or the Experimental Side Dock. */
    fun getLandscapeKeyboardMode(context: Context): Int =
        when (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_LANDSCAPE_MODE, DEFAULT_LANDSCAPE_MODE)) {
            LANDSCAPE_MODE_DOCK_RIGHT -> LANDSCAPE_MODE_DOCK_RIGHT
            LANDSCAPE_MODE_DOCK_LEFT -> LANDSCAPE_MODE_DOCK_LEFT
            else -> LANDSCAPE_MODE_STANDARD
        }

    fun setLandscapeKeyboardMode(context: Context, mode: Int) {
        val safeMode = when (mode) {
            LANDSCAPE_MODE_DOCK_RIGHT, LANDSCAPE_MODE_DOCK_LEFT -> mode
            else -> LANDSCAPE_MODE_STANDARD
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LANDSCAPE_MODE, safeMode)
            .apply()
    }

    /** Side Dock panel width as a percentage of the landscape screen width. */
    fun getSideDockWidthPct(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_SIDE_DOCK_WIDTH_PCT, DEFAULT_SIDE_DOCK_WIDTH_PCT)
            .coerceIn(MIN_SIDE_DOCK_WIDTH_PCT, MAX_SIDE_DOCK_WIDTH_PCT)

    fun setSideDockWidthPct(context: Context, pct: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SIDE_DOCK_WIDTH_PCT, pct.coerceIn(MIN_SIDE_DOCK_WIDTH_PCT, MAX_SIDE_DOCK_WIDTH_PCT))
            .apply()
    }

    /** Landscape keyboard height: false = half-screen (default, keeps the field visible), true = full. */
    fun isLandscapeFullScreen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_LANDSCAPE_FULL_SCREEN, DEFAULT_LANDSCAPE_FULL_SCREEN)

    fun setLandscapeFullScreen(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LANDSCAPE_FULL_SCREEN, enabled)
            .apply()
    }

    fun isActionBarEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ACTION_BAR_ENABLED, DEFAULT_ACTION_BAR_ENABLED)
    }

    fun setActionBarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTION_BAR_ENABLED, enabled)
            .apply()
    }


    fun isEmojiBarEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_EMOJI_BAR_ENABLED, DEFAULT_EMOJI_BAR_ENABLED)
    }

    fun setEmojiBarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EMOJI_BAR_ENABLED, enabled)
            .apply()
    }

    fun isTerminalBarEnabled(context: Context): Boolean = false

    fun setTerminalBarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_TERMINAL_BAR_ENABLED, enabled).apply()
    }

    fun getTerminalCommands(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sanitizeTerminalCommands(prefs.getString(KEY_TERMINAL_COMMANDS, DEFAULT_TERMINAL_COMMANDS).orEmpty())
    }

    fun setTerminalCommands(context: Context, raw: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TERMINAL_COMMANDS, sanitizeTerminalCommands(raw).joinToString("|")) .apply()
    }

    fun isScrollingTextRowEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SCROLLING_TEXT_ROW_ENABLED, DEFAULT_SCROLLING_TEXT_ROW_ENABLED)
    }

    fun setScrollingTextRowEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCROLLING_TEXT_ROW_ENABLED, enabled)
            .apply()
    }

    fun getScrollingTextRowText(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sanitizeScrollingText(prefs.getString(KEY_SCROLLING_TEXT_ROW_TEXT, DEFAULT_SCROLLING_TEXT_ROW_TEXT).orEmpty())
            .ifBlank { DEFAULT_SCROLLING_TEXT_ROW_TEXT }
    }

    fun setScrollingTextRowText(context: Context, text: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCROLLING_TEXT_ROW_TEXT, sanitizeScrollingText(text))
            .apply()
    }

    fun getScrollingTextRowSpeed(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SCROLLING_TEXT_ROW_SPEED, DEFAULT_SCROLLING_TEXT_ROW_SPEED)
            .coerceIn(MIN_SCROLLING_TEXT_ROW_SPEED, MAX_SCROLLING_TEXT_ROW_SPEED)
    }

    fun setScrollingTextRowSpeed(context: Context, speed: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SCROLLING_TEXT_ROW_SPEED, speed.coerceIn(MIN_SCROLLING_TEXT_ROW_SPEED, MAX_SCROLLING_TEXT_ROW_SPEED))
            .apply()
    }

    fun getScrollingTextRowTextSize(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SCROLLING_TEXT_ROW_TEXT_SIZE, DEFAULT_SCROLLING_TEXT_ROW_TEXT_SIZE)
            .coerceIn(MIN_SCROLLING_TEXT_ROW_TEXT_SIZE, MAX_SCROLLING_TEXT_ROW_TEXT_SIZE)
    }

    fun setScrollingTextRowTextSize(context: Context, size: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SCROLLING_TEXT_ROW_TEXT_SIZE, size.coerceIn(MIN_SCROLLING_TEXT_ROW_TEXT_SIZE, MAX_SCROLLING_TEXT_ROW_TEXT_SIZE))
            .apply()
    }

    fun getScrollingTextRowTextColor(context: Context): String = sanitizeHexColor(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SCROLLING_TEXT_ROW_TEXT_COLOR, DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR),
        DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR
    )

    fun setScrollingTextRowTextColor(context: Context, color: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SCROLLING_TEXT_ROW_TEXT_COLOR, sanitizeHexColor(color, DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR)).apply()
    }

    fun getScrollingTextRowBackgroundColor(context: Context): String = sanitizeHexColor(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SCROLLING_TEXT_ROW_BG_COLOR, DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR),
        DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR
    )

    fun setScrollingTextRowBackgroundColor(context: Context, color: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SCROLLING_TEXT_ROW_BG_COLOR, sanitizeHexColor(color, DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR)).apply()
    }

    fun getScrollingTextRowEffect(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SCROLLING_TEXT_ROW_EFFECT, SCROLL_EFFECT_PLAIN).orEmpty().takeIf { it in SCROLLING_TEXT_EFFECTS } ?: SCROLL_EFFECT_PLAIN
    }

    fun setScrollingTextRowEffect(context: Context, effect: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SCROLLING_TEXT_ROW_EFFECT, effect.takeIf { it in SCROLLING_TEXT_EFFECTS } ?: SCROLL_EFFECT_PLAIN).apply()
    }

    fun isScrollingTextRowContinuous(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SCROLLING_TEXT_ROW_CONTINUOUS, DEFAULT_SCROLLING_TEXT_ROW_CONTINUOUS)
    }

    fun setScrollingTextRowContinuous(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCROLLING_TEXT_ROW_CONTINUOUS, enabled)
            .apply()
    }

    fun getEmojiFavorites(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sanitizeEmojiFavorites(prefs.getString(KEY_EMOJI_FAVORITES, DEFAULT_EMOJI_FAVORITES).orEmpty())
    }

    fun setEmojiFavorites(context: Context, favorites: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EMOJI_FAVORITES, sanitizeEmojiFavorites(favorites).joinToString(" "))
            .apply()
    }

    private fun sanitizeEmojiFavorites(value: String): List<String> {
        val tokens = value.trim().split(Regex("[\\s,]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return tokens.take(MAX_EMOJI_FAVORITES).ifEmpty {
            DEFAULT_EMOJI_FAVORITES.split(" ").filter { it.isNotBlank() }
        }
    }

    fun isSpacebarTextEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SPACEBAR_TEXT_ENABLED, DEFAULT_SPACEBAR_TEXT_ENABLED)
    }

    fun setSpacebarTextEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_TEXT_ENABLED, enabled)
            .apply()
    }

    fun getSpacebarText(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY_SPACEBAR_TEXT, DEFAULT_SPACEBAR_TEXT).orEmpty().trim()
        return sanitizeSpacebarText(value.ifBlank { DEFAULT_SPACEBAR_TEXT })
    }

    fun setSpacebarText(context: Context, text: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPACEBAR_TEXT, sanitizeSpacebarText(text))
            .apply()
    }

    fun getSpacebarTextSizeSp(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_SPACEBAR_TEXT_SIZE_SP, DEFAULT_SPACEBAR_TEXT_SIZE_SP)
            .coerceIn(MIN_SPACEBAR_TEXT_SIZE_SP, MAX_SPACEBAR_TEXT_SIZE_SP)
    }

    fun setSpacebarTextSizeSp(context: Context, sizeSp: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SPACEBAR_TEXT_SIZE_SP, sizeSp.coerceIn(MIN_SPACEBAR_TEXT_SIZE_SP, MAX_SPACEBAR_TEXT_SIZE_SP))
            .apply()
    }

    fun isVibrateOnKeypressEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_VIBRATE_ON_KEYPRESS, DEFAULT_VIBRATE_ON_KEYPRESS)
    }

    fun setVibrateOnKeypressEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VIBRATE_ON_KEYPRESS, enabled)
            .apply()
    }

    fun getVibrationStrength(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_VIBRATION_STRENGTH, DEFAULT_VIBRATION_STRENGTH)
            .coerceIn(MIN_VIBRATION_STRENGTH, MAX_VIBRATION_STRENGTH)
    }

    fun setVibrationStrength(context: Context, strength: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_VIBRATION_STRENGTH, strength.coerceIn(MIN_VIBRATION_STRENGTH, MAX_VIBRATION_STRENGTH))
            .apply()
    }

    fun isSoundOnKeypressEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SOUND_ON_KEYPRESS, DEFAULT_SOUND_ON_KEYPRESS)
    }

    fun setSoundOnKeypressEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SOUND_ON_KEYPRESS, enabled)
            .apply()
    }

    fun isHoldDeleteEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HOLD_DELETE_ENABLED, DEFAULT_HOLD_DELETE_ENABLED)
    }

    fun setHoldDeleteEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HOLD_DELETE_ENABLED, enabled)
            .apply()
    }

    fun isDoubleTapDeleteWordEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DOUBLE_TAP_DELETE_WORD_ENABLED, DEFAULT_DOUBLE_TAP_DELETE_WORD_ENABLED)
    }

    fun setDoubleTapDeleteWordEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DOUBLE_TAP_DELETE_WORD_ENABLED, enabled)
            .apply()
    }

    fun isSelectionBackspaceEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SELECTION_BACKSPACE_ENABLED, DEFAULT_SELECTION_BACKSPACE_ENABLED)
    }

    fun setSelectionBackspaceEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SELECTION_BACKSPACE_ENABLED, enabled)
            .apply()
    }

    fun isSelectionBackspaceDoubleClearEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED, DEFAULT_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED)
    }

    fun setSelectionBackspaceDoubleClearEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED, enabled)
            .apply()
    }


    fun getDoubleTapDeleteSensitivityMs(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_DOUBLE_TAP_DELETE_SENSITIVITY_MS, DEFAULT_DOUBLE_TAP_DELETE_SENSITIVITY_MS)
    }

    fun setDoubleTapDeleteSensitivityMs(context: Context, sensitivityMs: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DOUBLE_TAP_DELETE_SENSITIVITY_MS, sensitivityMs)
            .apply()
    }

    fun isDoubleSpacePeriodEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DOUBLE_SPACE_PERIOD_ENABLED, DEFAULT_DOUBLE_SPACE_PERIOD_ENABLED)
    }

    fun setDoubleSpacePeriodEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DOUBLE_SPACE_PERIOD_ENABLED, enabled)
            .apply()
    }

    /** True when holding the main letters-layer '.' opens the Web Panel instead of its hold popup. */
    fun isWebPanelPeriodHoldEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_WEB_PANEL_PERIOD_HOLD_ENABLED, DEFAULT_WEB_PANEL_PERIOD_HOLD_ENABLED)
    }

    fun setWebPanelPeriodHoldEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WEB_PANEL_PERIOD_HOLD_ENABLED, enabled)
            .apply()
    }



    fun getScrollableSymbolsOrientation(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SCROLLABLE_SYMBOLS_ORIENTATION, DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION)
            ?.takeIf { it == SCROLLABLE_SYMBOLS_HORIZONTAL || it == SCROLLABLE_SYMBOLS_VERTICAL }
            ?: DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION
    }

    fun setScrollableSymbolsOrientation(context: Context, orientation: String) {
        val cleaned = orientation.takeIf { it == SCROLLABLE_SYMBOLS_HORIZONTAL || it == SCROLLABLE_SYMBOLS_VERTICAL }
            ?: DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCROLLABLE_SYMBOLS_ORIENTATION, cleaned)
            .apply()
    }

    fun isScrollableSymbolsAllSymbolsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS, DEFAULT_SCROLLABLE_SYMBOLS_ALL_SYMBOLS)
    }

    fun setScrollableSymbolsAllSymbolsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS, enabled)
            .apply()
    }

    fun isHoldLettersForSymbolsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HOLD_LETTERS_FOR_SYMBOLS, DEFAULT_HOLD_LETTERS_FOR_SYMBOLS)
    }

    fun setHoldLettersForSymbolsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HOLD_LETTERS_FOR_SYMBOLS, enabled)
            .apply()
    }

    fun getCustomHoldSymbols(context: Context): Map<Char, String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_HOLD_SYMBOLS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().mapNotNull { key ->
                val ch = key.firstOrNull()?.lowercaseChar() ?: return@mapNotNull null
                val value = obj.optString(key).trim().take(12)
                if (ch in 'a'..'z' && value.isNotBlank()) ch to value else null
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun setCustomHoldSymbol(context: Context, key: Char, symbols: String) {
        val cleanKey = key.lowercaseChar()
        if (cleanKey !in 'a'..'z') return
        val current = JSONObject(getCustomHoldSymbols(context).mapKeys { it.key.toString() })
        val cleanSymbols = symbols.trim().take(12)
        if (cleanSymbols.isBlank()) current.remove(cleanKey.toString()) else current.put(cleanKey.toString(), cleanSymbols)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_HOLD_SYMBOLS, current.toString())
            .apply()
    }

    fun clearCustomHoldSymbol(context: Context, key: Char) = setCustomHoldSymbol(context, key, "")

    fun setCustomHoldSymbols(context: Context, symbols: Map<Char, String>) {
        val cleaned = JSONObject()
        symbols.forEach { (key, value) ->
            val cleanKey = key.lowercaseChar()
            val cleanValue = value.trim().take(12)
            if (cleanKey in 'a'..'z' && cleanValue.isNotBlank()) {
                cleaned.put(cleanKey.toString(), cleanValue)
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_HOLD_SYMBOLS, cleaned.toString())
            .apply()
    }

    fun areSymbolSwitchesInToolbarEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SYMBOL_SWITCHES_IN_TOOLBAR, DEFAULT_SYMBOL_SWITCHES_IN_TOOLBAR)
    }

    fun setSymbolSwitchesInToolbarEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SYMBOL_SWITCHES_IN_TOOLBAR, enabled)
            .apply()
    }

    fun shouldRemoveSymbolKeyWhenInToolbar(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR, DEFAULT_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR)
    }

    fun setRemoveSymbolKeyWhenInToolbar(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR, enabled)
            .apply()
    }

    fun getLayoutBlockOrder(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_BLOCK_ORDER, null)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in DEFAULT_BLOCK_ORDER }
            .orEmpty()
        return (saved + DEFAULT_BLOCK_ORDER).distinct().filter { it in DEFAULT_BLOCK_ORDER }
    }

    fun setLayoutBlockOrder(context: Context, order: List<String>) {
        val cleaned = (order.filter { it in DEFAULT_BLOCK_ORDER } + DEFAULT_BLOCK_ORDER).distinct()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLOCK_ORDER, cleaned.joinToString(","))
            .apply()
    }

    fun resetThemeAppearance(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SPACEBAR_TEXT_ENABLED, DEFAULT_SPACEBAR_TEXT_ENABLED)
            .putString(KEY_SPACEBAR_TEXT, DEFAULT_SPACEBAR_TEXT)
            .putInt(KEY_SPACEBAR_TEXT_SIZE_SP, DEFAULT_SPACEBAR_TEXT_SIZE_SP)
            .putString(KEY_SCROLLING_TEXT_ROW_TEXT, DEFAULT_SCROLLING_TEXT_ROW_TEXT)
            .putInt(KEY_SCROLLING_TEXT_ROW_SPEED, DEFAULT_SCROLLING_TEXT_ROW_SPEED)
            .putInt(KEY_SCROLLING_TEXT_ROW_TEXT_SIZE, DEFAULT_SCROLLING_TEXT_ROW_TEXT_SIZE)
            .putString(KEY_SCROLLING_TEXT_ROW_TEXT_COLOR, DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR)
            .putString(KEY_SCROLLING_TEXT_ROW_BG_COLOR, DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR)
            .putString(KEY_SCROLLING_TEXT_ROW_EFFECT, SCROLL_EFFECT_PLAIN)
            .putBoolean(KEY_SCROLLING_TEXT_ROW_CONTINUOUS, DEFAULT_SCROLLING_TEXT_ROW_CONTINUOUS)
            .putBoolean("gesture_glitch_trail", false)
            .putBoolean("gesture_penumbra_trail", false)
            .putBoolean("gesture_fire_trail", false)
            .putBoolean(KEY_GESTURE_TRAIL_ENABLED, DEFAULT_GESTURE_TRAIL_ENABLED)
            .putString(KEY_GESTURE_TRAIL_COLOR, DEFAULT_GESTURE_TRAIL_COLOR)
            .putInt(KEY_GESTURE_TRAIL_SIZE_DP, DEFAULT_GESTURE_TRAIL_SIZE_DP)
            .putInt(KEY_GESTURE_TRAIL_OPACITY, DEFAULT_GESTURE_TRAIL_OPACITY)
            .putString(KEY_ENTER_LONG_PRESS_BEHAVIOR, DEFAULT_ENTER_LONG_PRESS_BEHAVIOR)
            .putInt(KEY_RGB_EFFECT_SPEED, DEFAULT_RGB_EFFECT_SPEED)
            .putString(KEY_EFFECT_ANIMATION_MODE, DEFAULT_EFFECT_ANIMATION_MODE)
            .commit()
    }

    fun resetLayout(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_HEIGHT_DP, RESET_LAYOUT_HEIGHT_DP)
            .remove(KEY_PANEL_ANIMATION)
            .putInt(KEY_KEY_HEIGHT_DP, RESET_LAYOUT_KEY_HEIGHT_DP)
            .putInt(KEY_KEY_TEXT_SIZE_SP, RESET_LAYOUT_KEY_TEXT_SIZE_SP)
            .putInt(KEY_ROW_GAP_DP, RESET_LAYOUT_ROW_GAP_DP)
            .putBoolean(KEY_MAGNET_KEYS_ENABLED, DEFAULT_MAGNET_KEYS_ENABLED)
            .putInt(KEY_MAGNET_STRENGTH, DEFAULT_MAGNET_STRENGTH)
            .putBoolean(KEY_SUGGESTION_BAR_ENABLED, DEFAULT_SUGGESTION_BAR_ENABLED)
            .putBoolean(KEY_SUGGESTION_BAR_ALWAYS_SHOW, DEFAULT_SUGGESTION_BAR_ALWAYS_SHOW)
            .putInt(KEY_SUGGESTION_COUNT, DEFAULT_SUGGESTION_COUNT)
            .putBoolean(KEY_NUMBER_ROW_ENABLED, false)
            .putBoolean(KEY_NUMBER_ROW_SYMBOL_HINTS_ENABLED, DEFAULT_NUMBER_ROW_SYMBOL_HINTS_ENABLED)
            .putBoolean(KEY_WIDER_SPACEBAR_ENABLED, DEFAULT_WIDER_SPACEBAR_ENABLED)
            .putBoolean(KEY_ARROW_ROW_ENABLED, false)
            .remove(LEGACY_KEY_LANDSCAPE_ARROW_PADDING)
            .remove(LEGACY_KEY_ARROW_STYLE)
            .putInt(KEY_NUMPAD_STYLE, DEFAULT_NUMPAD_STYLE)
            .putBoolean(KEY_NUMPAD_AUTO_OPEN, DEFAULT_NUMPAD_AUTO_OPEN)
            .putBoolean(KEY_LANDSCAPE_FULL_SCREEN, DEFAULT_LANDSCAPE_FULL_SCREEN)
            .putInt(KEY_LANDSCAPE_MODE, DEFAULT_LANDSCAPE_MODE)
            .putInt(KEY_SIDE_DOCK_WIDTH_PCT, DEFAULT_SIDE_DOCK_WIDTH_PCT)
            .putBoolean(KEY_ACTION_BAR_ENABLED, DEFAULT_ACTION_BAR_ENABLED)
            .putBoolean(KEY_EMOJI_BAR_ENABLED, false)
            .putBoolean(KEY_TERMINAL_BAR_ENABLED, false)
            .putString(KEY_TERMINAL_COMMANDS, DEFAULT_TERMINAL_COMMANDS)
            .putBoolean(KEY_SCROLLING_TEXT_ROW_ENABLED, false)
            .putString(KEY_SCROLLING_TEXT_ROW_TEXT, DEFAULT_SCROLLING_TEXT_ROW_TEXT)
            .putInt(KEY_SCROLLING_TEXT_ROW_SPEED, DEFAULT_SCROLLING_TEXT_ROW_SPEED)
            .putInt(KEY_SCROLLING_TEXT_ROW_TEXT_SIZE, DEFAULT_SCROLLING_TEXT_ROW_TEXT_SIZE)
            .putString(KEY_SCROLLING_TEXT_ROW_TEXT_COLOR, DEFAULT_SCROLLING_TEXT_ROW_TEXT_COLOR)
            .putString(KEY_SCROLLING_TEXT_ROW_BG_COLOR, DEFAULT_SCROLLING_TEXT_ROW_BG_COLOR)
            .putString(KEY_SCROLLING_TEXT_ROW_EFFECT, SCROLL_EFFECT_PLAIN)
            .putBoolean(KEY_SCROLLING_TEXT_ROW_CONTINUOUS, DEFAULT_SCROLLING_TEXT_ROW_CONTINUOUS)
            .putString(KEY_EMOJI_FAVORITES, DEFAULT_EMOJI_FAVORITES)
            .putBoolean(KEY_SPACEBAR_TEXT_ENABLED, DEFAULT_SPACEBAR_TEXT_ENABLED)
            .putString(KEY_SPACEBAR_TEXT, DEFAULT_SPACEBAR_TEXT)
            .putInt(KEY_SPACEBAR_TEXT_SIZE_SP, DEFAULT_SPACEBAR_TEXT_SIZE_SP)
            .putBoolean(KEY_AUTOCORRECT_ENABLED, DEFAULT_AUTOCORRECT_ENABLED)
            .putBoolean(KEY_TRAINER, false)
            .putBoolean(KEY_SPEECH_TO_TEXT_ENABLED, DEFAULT_SPEECH_TO_TEXT_ENABLED)
            .putBoolean(KEY_SENTENCE_CAPITALIZATION_ENABLED, DEFAULT_SENTENCE_CAPITALIZATION_ENABLED)
            .putBoolean(KEY_DOUBLE_SPACE_PERIOD_ENABLED, DEFAULT_DOUBLE_SPACE_PERIOD_ENABLED)
            .putBoolean(KEY_CURSOR_LENS_ENABLED, DEFAULT_CURSOR_LENS_ENABLED)
            .putBoolean(KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, DEFAULT_SPACEBAR_CURSOR_LENS_SECTION_ENABLED)
            .putBoolean(KEY_SPACEBAR_MIC_SECTION_ENABLED, DEFAULT_SPACEBAR_MIC_SECTION_ENABLED)
            .putBoolean(KEY_SPACEBAR_SETTINGS_HOLD_ENABLED, DEFAULT_SPACEBAR_SETTINGS_HOLD_ENABLED)
            .putBoolean(KEY_SPACEBAR_HINT_ICONS_ENABLED, DEFAULT_SPACEBAR_HINT_ICONS_ENABLED)
            .putBoolean(KEY_MIRROR_INPUT_FIELD_ENABLED, DEFAULT_MIRROR_INPUT_FIELD_ENABLED)
            .putBoolean(KEY_TERMINAL_CTRL_KEY_ENABLED, DEFAULT_TERMINAL_CTRL_KEY_ENABLED)
            .putBoolean(KEY_TERMINAL_SYMBOLS_KEY_ENABLED, DEFAULT_TERMINAL_SYMBOLS_KEY_ENABLED)
            .putInt(KEY_CURSOR_LENS_TEXT_SIZE_SP, DEFAULT_CURSOR_LENS_TEXT_SIZE_SP)
            .putInt(KEY_CURSOR_LENS_TOP_OFFSET_DP, DEFAULT_CURSOR_LENS_TOP_OFFSET_DP)
            .putInt(KEY_CURSOR_DRAG_STEP_DP, DEFAULT_CURSOR_DRAG_STEP_DP)
            .putBoolean(KEY_SCROLLABLE_SYMBOLS_ENABLED, DEFAULT_SCROLLABLE_SYMBOLS_ENABLED)
            .putString(KEY_SCROLLABLE_SYMBOLS_ORIENTATION, DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION)
            .putBoolean(KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS, DEFAULT_SCROLLABLE_SYMBOLS_ALL_SYMBOLS)
            .putBoolean(KEY_HOLD_LETTERS_FOR_SYMBOLS, DEFAULT_HOLD_LETTERS_FOR_SYMBOLS)
            .putBoolean(KEY_SYMBOL_KEY_EMOJI_LONG_PRESS, DEFAULT_SYMBOL_KEY_EMOJI_LONG_PRESS)
            .putBoolean(KEY_SYMBOL_SWITCHES_IN_TOOLBAR, DEFAULT_SYMBOL_SWITCHES_IN_TOOLBAR)
            .putBoolean(KEY_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR, DEFAULT_REMOVE_SYMBOL_KEY_WHEN_IN_TOOLBAR)
            .putBoolean(KEY_ACTION_BAR_CLIPBOARD_PREVIEW, DEFAULT_ACTION_BAR_CLIPBOARD_PREVIEW)
            .putString(KEY_BLOCK_ORDER, DEFAULT_BLOCK_ORDER.joinToString(","))
            .putString(KEY_ACTION_BAR_PAGES, actionBarPagesToJson(defaultActionBarPages()).toString())
            .commit()
    }

    fun resetInput(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTOCORRECT_ENABLED, DEFAULT_AUTOCORRECT_ENABLED)
            .putBoolean(KEY_SENTENCE_CAPITALIZATION_ENABLED, DEFAULT_SENTENCE_CAPITALIZATION_ENABLED)
            .putInt(KEY_LONG_PRESS_DELAY_MS, DEFAULT_LONG_PRESS_DELAY_MS)
            .putInt(KEY_WRITER_COMMIT_DELAY_MS, DEFAULT_WRITER_COMMIT_DELAY_MS)
            .putBoolean(KEY_TRAINER, false)
            .putBoolean(KEY_SPEECH_TO_TEXT_ENABLED, DEFAULT_SPEECH_TO_TEXT_ENABLED)
            .putBoolean(KEY_DOUBLE_SPACE_PERIOD_ENABLED, DEFAULT_DOUBLE_SPACE_PERIOD_ENABLED)
            .putBoolean(KEY_WEB_PANEL_PERIOD_HOLD_ENABLED, DEFAULT_WEB_PANEL_PERIOD_HOLD_ENABLED)
            .putString(KEY_ENTER_LONG_PRESS_BEHAVIOR, DEFAULT_ENTER_LONG_PRESS_BEHAVIOR)
            .putString(KEY_ENTER_PRESS_BEHAVIOR, DEFAULT_ENTER_PRESS_BEHAVIOR)
            .putBoolean(KEY_DOUBLE_TAP_DELETE_WORD_ENABLED, DEFAULT_DOUBLE_TAP_DELETE_WORD_ENABLED)
            .putInt(KEY_DOUBLE_TAP_DELETE_SENSITIVITY_MS, DEFAULT_DOUBLE_TAP_DELETE_SENSITIVITY_MS)
            .putBoolean(KEY_SELECTION_BACKSPACE_ENABLED, DEFAULT_SELECTION_BACKSPACE_ENABLED)
            .putBoolean(KEY_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED, DEFAULT_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED)
            .putBoolean(KEY_GESTURE_TYPING_ENABLED, DEFAULT_GESTURE_TYPING_ENABLED)
            .putBoolean(KEY_GESTURE_AUTO_TRAIN_ENABLED, DEFAULT_GESTURE_AUTO_TRAIN_ENABLED)
            .putBoolean(KEY_CUSTOM_BOARD_GESTURES_ENABLED, DEFAULT_CUSTOM_BOARD_GESTURES_ENABLED)
            .putBoolean(KEY_BOARD_SYMBOL_GESTURES_ENABLED, DEFAULT_BOARD_SYMBOL_GESTURES_ENABLED)
            .putBoolean(KEY_CURSOR_LENS_ENABLED, DEFAULT_CURSOR_LENS_ENABLED)
            .putBoolean(KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, DEFAULT_SPACEBAR_CURSOR_LENS_SECTION_ENABLED)
            .putBoolean(KEY_SPACEBAR_MIC_SECTION_ENABLED, DEFAULT_SPACEBAR_MIC_SECTION_ENABLED)
            .putBoolean(KEY_SPACEBAR_SETTINGS_HOLD_ENABLED, DEFAULT_SPACEBAR_SETTINGS_HOLD_ENABLED)
            .putBoolean(KEY_SPACEBAR_HINT_ICONS_ENABLED, DEFAULT_SPACEBAR_HINT_ICONS_ENABLED)
            .putBoolean(KEY_MIRROR_INPUT_FIELD_ENABLED, DEFAULT_MIRROR_INPUT_FIELD_ENABLED)
            .putBoolean(KEY_TERMINAL_CTRL_KEY_ENABLED, DEFAULT_TERMINAL_CTRL_KEY_ENABLED)
            .putBoolean(KEY_TERMINAL_SYMBOLS_KEY_ENABLED, DEFAULT_TERMINAL_SYMBOLS_KEY_ENABLED)
            .putBoolean(KEY_SCROLLABLE_SYMBOLS_ENABLED, DEFAULT_SCROLLABLE_SYMBOLS_ENABLED)
            .putString(KEY_SCROLLABLE_SYMBOLS_ORIENTATION, DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION)
            .putBoolean(KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS, DEFAULT_SCROLLABLE_SYMBOLS_ALL_SYMBOLS)
            .putBoolean(KEY_HOLD_LETTERS_FOR_SYMBOLS, DEFAULT_HOLD_LETTERS_FOR_SYMBOLS)
            .putBoolean(KEY_SYMBOL_KEY_EMOJI_LONG_PRESS, DEFAULT_SYMBOL_KEY_EMOJI_LONG_PRESS)
            .putBoolean(KEY_HOLD_DELETE_ENABLED, DEFAULT_HOLD_DELETE_ENABLED)
            .remove(KEY_CUSTOM_HOLD_SYMBOLS)
            .commit()
    }

    /**
     * Pref keys that belong to the Input tab (typing behaviour). Used by ConfigBackup to split
     * the keyboard-prefs file into an Inputs export and a Layout export (Layout = everything
     * here that isn't an input key or dictionary data). Kept in sync with [resetInput].
     */
    val INPUT_SETTING_KEYS: Set<String> = setOf(
        KEY_AUTOCORRECT_ENABLED, KEY_SENTENCE_CAPITALIZATION_ENABLED,
        KEY_SHIFT_TAP_ACTION, KEY_SHIFT_DOUBLE_TAP_ACTION, KEY_SHIFT_HOLD_ACTION,
        KEY_ARROW_DOUBLE_TAP_WORD_JUMP, KEY_LONG_PRESS_DELAY_MS, KEY_WRITER_COMMIT_DELAY_MS,
        KEY_SPEECH_TO_TEXT_ENABLED, KEY_TRAINER, KEY_DOUBLE_SPACE_PERIOD_ENABLED, KEY_WEB_PANEL_PERIOD_HOLD_ENABLED,
        KEY_ENTER_LONG_PRESS_BEHAVIOR, KEY_ENTER_PRESS_BEHAVIOR,
        KEY_DOUBLE_TAP_DELETE_WORD_ENABLED, KEY_DOUBLE_TAP_DELETE_SENSITIVITY_MS,
        KEY_SELECTION_BACKSPACE_ENABLED, KEY_SELECTION_BACKSPACE_DOUBLE_CLEAR_ENABLED,
        KEY_GESTURE_TYPING_ENABLED, KEY_GESTURE_AUTO_TRAIN_ENABLED, KEY_CUSTOM_BOARD_GESTURES_ENABLED,
        KEY_BOARD_SYMBOL_GESTURES_ENABLED, "gesture_fire_trail", "gesture_glitch_trail", "gesture_penumbra_trail", KEY_GESTURE_TRAIL_ENABLED, KEY_GESTURE_TRAIL_COLOR,
        KEY_GESTURE_TRAIL_COLOR_PRESET, KEY_GESTURE_TRAIL_SIZE_DP, KEY_GESTURE_TRAIL_OPACITY,
        KEY_CURSOR_LENS_ENABLED, KEY_CURSOR_LENS_TEXT_SIZE_SP, KEY_CURSOR_LENS_TOP_OFFSET_DP,
        KEY_CURSOR_DRAG_STEP_DP, KEY_SPACEBAR_CURSOR_LENS_SECTION_ENABLED, KEY_SPACEBAR_MIC_SECTION_ENABLED,
        KEY_SPACEBAR_SETTINGS_HOLD_ENABLED, KEY_SPACEBAR_HINT_ICONS_ENABLED, KEY_MIRROR_INPUT_FIELD_ENABLED,
        KEY_TERMINAL_CTRL_KEY_ENABLED, KEY_TERMINAL_SYMBOLS_KEY_ENABLED, KEY_SCROLLABLE_SYMBOLS_ENABLED,
        KEY_SCROLLABLE_SYMBOLS_ORIENTATION, KEY_SCROLLABLE_SYMBOLS_ALL_SYMBOLS, KEY_HOLD_LETTERS_FOR_SYMBOLS,
        KEY_SYMBOL_KEY_EMOJI_LONG_PRESS, KEY_HOLD_DELETE_ENABLED, KEY_CUSTOM_HOLD_SYMBOLS
    )

    /** User-data keys stored inside the keyboard-prefs file (custom + learned words, personal model). */
    val DICTIONARY_PREF_KEYS: Set<String> =
        setOf(KEY_LEARNED_USER_WORDS, KEY_CUSTOM_DICTIONARY_ENTRIES, KEY_PERSONAL_LEARNING)

    fun getActionBarPages(context: Context): List<ActionBarPage> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ACTION_BAR_PAGES, null) ?: return defaultActionBarPages()
        return try {
            val root = JSONArray(raw)
            val pages = mutableListOf<ActionBarPage>()
            for (i in 0 until root.length().coerceAtMost(MAX_ACTION_BAR_PAGES)) {
                val arr = root.optJSONArray(i) ?: continue
                val buttons = mutableListOf<ActionBarButton>()
                for (j in 0 until arr.length().coerceAtMost(MAX_ACTION_BAR_BUTTONS_PER_PAGE)) {
                    val action = arr.optString(j).trim()
                    if (action in AVAILABLE_ACTION_BAR_BUTTONS) buttons += ActionBarButton(action)
                }
                if (buttons.isNotEmpty()) pages += ActionBarPage(buttons)
            }
            sanitizeActionBarPages(pages)
        } catch (_: Exception) {
            defaultActionBarPages()
        }
    }

    fun setActionBarPages(context: Context, pages: List<ActionBarPage>) {
        val cleaned = sanitizeActionBarPages(pages)
        val root = JSONArray()
        cleaned.forEach { page ->
            val arr = JSONArray()
            page.buttons.forEach { arr.put(it.action) }
            root.put(arr)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTION_BAR_PAGES, root.toString())
            .apply()
    }

    fun isActionBarClipboardPreviewEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ACTION_BAR_CLIPBOARD_PREVIEW, DEFAULT_ACTION_BAR_CLIPBOARD_PREVIEW)
    }

    fun setActionBarClipboardPreviewEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTION_BAR_CLIPBOARD_PREVIEW, enabled)
            .apply()
    }

    fun actionBarButtonLabel(action: String): String = when (action) {
        ACTION_CLIPBOARD -> "Clip"
        ACTION_PREV_PAGE -> "‹"
        ACTION_NEXT_PAGE -> "›"
        ACTION_SYMBOLS -> "123"
        ACTION_SYMBOL_PAGE -> "◇"
        ACTION_EMOJI -> "Emoji"
        ACTION_SETTINGS -> "⚙"
        ACTION_SPACE -> "Space"
        ACTION_BACKSPACE -> "⌫"
        ACTION_ENTER -> "Enter"
        ACTION_CALCULATOR -> "Calc"
        ACTION_SPEECH_TO_TEXT -> "🎤"
        ACTION_WRITER -> "Write"
        ACTION_NUMPAD -> "Num"
        ACTION_NOTES -> "Notes"
        ACTION_INDENT -> "⇥"
        ACTION_TRACKPAD -> "Nav"
        ACTION_DICTIONARY -> "Dict"
        else -> action
    }

    fun actionBarButtonName(action: String): String = when (action) {
        ACTION_CLIPBOARD -> "Clipboard"
        ACTION_PREV_PAGE -> "Previous Page"
        ACTION_NEXT_PAGE -> "Next Page"
        ACTION_SYMBOLS -> "Symbols / ABC"
        ACTION_SYMBOL_PAGE -> "Symbols"
        ACTION_EMOJI -> "Emoji Picker"
        ACTION_SETTINGS -> "Settings"
        ACTION_SPACE -> "Space"
        ACTION_BACKSPACE -> "Backspace"
        ACTION_ENTER -> "Enter / Send"
        ACTION_CALCULATOR -> "Calculator"
        ACTION_SPEECH_TO_TEXT -> "Speech to Text"
        ACTION_WRITER -> "Writer (handwriting)"
        ACTION_NUMPAD -> "Number Pad"
        ACTION_NOTES -> "Notes"
        ACTION_INDENT -> "Indent / Tab"
        ACTION_TRACKPAD -> "Trackpad (caret nav)"
        ACTION_DICTIONARY -> "Dictionary"
        else -> action
    }

    fun exportLayoutJson(context: Context): JSONObject = JSONObject().apply {
        put("panelAnimation", getPanelAnimation(context).name)
        put("keyboardHeightDp", getHeightDp(context))
        put("keyHeightDp", getKeyHeightDp(context))
        put("keyTextSizeSp", getKeyTextSizeSp(context))
        put("rowGapDp", getRowGapDp(context))
        put("keyTouchExpansionDp", getKeyTouchExpansionDp(context))
        put("adaptiveTouchExpansionEnabled", isAdaptiveTouchExpansionEnabled(context))
        put("numberRowEnabled", isNumberRowEnabled(context))
        put("numberRowSymbolHintsEnabled", areNumberRowSymbolHintsEnabled(context))
        put("widerSpacebarEnabled", isWiderSpacebarEnabled(context))
        put("arrowRowEnabled", isArrowRowEnabled(context))
        put("landscapeKeyboardMode", getLandscapeKeyboardMode(context))
        put("sideDockWidthPct", getSideDockWidthPct(context))
        put("numberPadStyle", getNumberPadStyle(context))
        put("numberPadAutoOpen", isNumberPadAutoOpenEnabled(context))
        put("actionBarEnabled", isActionBarEnabled(context))
        put("emojiBarEnabled", isEmojiBarEnabled(context))
        put("terminalBarEnabled", isTerminalBarEnabled(context))
        put("terminalCtrlKeyEnabled", isTerminalCtrlKeyEnabled(context))
        put("terminalSymbolsKeyEnabled", isTerminalSymbolsKeyEnabled(context))
        put("terminalCommands", getTerminalCommands(context).joinToString("|"))
        put("emojiFavorites", getEmojiFavorites(context).joinToString(" "))
        put("scrollingTextRowEnabled", isScrollingTextRowEnabled(context))
        put("scrollingTextRowText", getScrollingTextRowText(context))
        put("scrollingTextRowSpeed", getScrollingTextRowSpeed(context))
        put("scrollingTextRowTextSize", getScrollingTextRowTextSize(context))
        put("scrollingTextRowTextColor", getScrollingTextRowTextColor(context))
        put("scrollingTextRowBackgroundColor", getScrollingTextRowBackgroundColor(context))
        put("scrollingTextRowEffect", getScrollingTextRowEffect(context))
        put("scrollingTextRowContinuous", isScrollingTextRowContinuous(context))
        put("spacebarTextEnabled", isSpacebarTextEnabled(context))
        put("spacebarText", getSpacebarText(context))
        put("spacebarTextSizeSp", getSpacebarTextSizeSp(context))
        put("vibrateOnKeypress", isVibrateOnKeypressEnabled(context))
        put("vibrationStrength", getVibrationStrength(context))
        put("soundOnKeypress", isSoundOnKeypressEnabled(context))
        put("holdDeleteEnabled", isHoldDeleteEnabled(context))
        put("doubleTapDeleteWordEnabled", isDoubleTapDeleteWordEnabled(context))
        put("doubleTapDeleteSensitivityMs", getDoubleTapDeleteSensitivityMs(context))
        put("selectionBackspaceEnabled", isSelectionBackspaceEnabled(context))
        put("selectionBackspaceDoubleClearEnabled", isSelectionBackspaceDoubleClearEnabled(context))
        put("doubleSpacePeriodEnabled", isDoubleSpacePeriodEnabled(context))
        put("webPanelPeriodHoldEnabled", isWebPanelPeriodHoldEnabled(context))
        put("mirrorInputFieldEnabled", isMirrorInputFieldEnabled(context))
        put("cursorLensEnabled", isCursorLensEnabled(context))
        put("spacebarCursorLensSectionEnabled", isSpacebarCursorLensSectionEnabled(context))
        put("spacebarMicSectionEnabled", isSpacebarMicSectionEnabled(context))
        put("spacebarSettingsHoldEnabled", isSpacebarSettingsHoldEnabled(context))
        put("spacebarHintIconsEnabled", isSpacebarHintIconsEnabled(context))
        put("cursorLensTextSizeSp", getCursorLensTextSizeSp(context))
        put("cursorLensTopOffsetDp", getCursorLensTopOffsetDp(context))
        put("cursorDragStepDp", getCursorDragStepDp(context))
        put("magnetKeysEnabled", isMagnetKeysEnabled(context))
        put("magnetStrength", getMagnetStrength(context))
        put("suggestionBarEnabled", isSuggestionBarEnabled(context))
        put("suggestionCount", getSuggestionCount(context))
        put("suggestionBarAlwaysShown", true)
        put("autocorrectEnabled", isAutocorrectEnabled(context))
        put("speechToTextEnabled", isSpeechToTextEnabled(context))
        put("sentenceCapitalizationEnabled", isSentenceCapitalizationEnabled(context))
        put("shiftTapAction", getShiftTapAction(context))
        put("shiftDoubleTapAction", getShiftDoubleTapAction(context))
        put("shiftHoldAction", getShiftHoldAction(context))
        put("arrowDoubleTapWordJump", isArrowDoubleTapWordJumpEnabled(context))
        put("gestureTypingEnabled", isGestureTypingEnabled(context))
        put("gestureAutoTrainEnabled", isGestureAutoTrainEnabled(context))
        put("customBoardGesturesEnabled", areCustomBoardGesturesEnabled(context))
        put("boardSymbolGesturesEnabled", areBoardSymbolGesturesEnabled(context))
        put("glitchTrail", glitchTrail(context))
        put("penumbraTrail", penumbraTrail(context))
        put("fireTrail", fireTrail(context))
        put("gestureTrailEnabled", isGestureTrailEnabled(context))
        put("gestureTrailColor", getGestureTrailColor(context).toThemeColorString())
        put("gestureTrailSizeDp", getGestureTrailSizeDp(context))
        put("gestureTrailOpacity", getGestureTrailOpacity(context))
        put("enterLongPressBehavior", getEnterLongPressBehavior(context))
        put("enterPressBehavior", getEnterPressBehavior(context))
        put("rgbEffectSpeed", getRgbEffectSpeed(context))
        put("effectAnimationMode", getEffectAnimationMode(context))
        put("longPressDelayMs", getLongPressDelayMs(context))
        put("writerCommitDelayMs", getWriterCommitDelayMs(context))
        put("scrollableSymbolsEnabled", true)
        put("scrollableSymbolsOrientation", getScrollableSymbolsOrientation(context))
        put("scrollableSymbolsAllSymbols", isScrollableSymbolsAllSymbolsEnabled(context))
        put("holdLettersForSymbols", isHoldLettersForSymbolsEnabled(context))
        put("symbolKeyEmojiLongPress", isSymbolKeyEmojiLongPressEnabled(context))
        put("customHoldSymbols", JSONObject(getCustomHoldSymbols(context).mapKeys { it.key.toString() }))
        put("symbolSwitchesInToolbar", areSymbolSwitchesInToolbarEnabled(context))
        put("removeSymbolKeyWhenInToolbar", shouldRemoveSymbolKeyWhenInToolbar(context))
        put("actionBarClipboardPreview", isActionBarClipboardPreviewEnabled(context))
        put("layoutBlockOrder", JSONArray().apply { getLayoutBlockOrder(context).forEach { put(it) } })
        put("actionBarPages", actionBarPagesToJson(getActionBarPages(context)))
    }

    internal fun importVisuals(context: Context, obj: JSONObject) {
        obj.optString("scrollingTextRowTextColor", "").takeIf { it.isNotBlank() }?.let { setScrollingTextRowTextColor(context, it) }
        obj.optString("scrollingTextRowBackgroundColor", "").takeIf { it.isNotBlank() }?.let { setScrollingTextRowBackgroundColor(context, it) }
        obj.optString("scrollingTextRowEffect", "").takeIf { it.isNotBlank() }?.let { setScrollingTextRowEffect(context, it) }
        setGlitchTrail(context, obj.optBoolean("glitchTrail", false))
        setPenumbraTrail(context, obj.optBoolean("penumbraTrail", false))
        setFireTrail(context, obj.optBoolean("fireTrail", false))
        setGestureTrailEnabled(context, obj.optBoolean("gestureTrailEnabled", isGestureTrailEnabled(context)))
        obj.optString("gestureTrailColor", "").takeIf { it.isNotBlank() }?.let {
            parseThemeColor(it)?.let { color -> setGestureTrailColor(context, color) }
        }
        setGestureTrailSizeDp(context, obj.optInt("gestureTrailSizeDp", getGestureTrailSizeDp(context)))
        setGestureTrailOpacity(context, obj.optInt("gestureTrailOpacity", getGestureTrailOpacity(context)))
        setRgbEffectSpeed(context, obj.optInt("rgbEffectSpeed", getRgbEffectSpeed(context)))
        setEffectAnimationMode(context, obj.optString("effectAnimationMode", getEffectAnimationMode(context)))
    }

    fun importLayoutJson(context: Context, obj: JSONObject) {
        if (obj.has("panelAnimation")) setPanelAnimation(context, PanelAnimation.parse(obj.optString("panelAnimation")))
        importVisuals(context, obj)
        setHeightDp(context, obj.optInt("keyboardHeightDp", getHeightDp(context)))
        setKeyHeightDp(context, obj.optInt("keyHeightDp", getKeyHeightDp(context)))
        setKeyTextSizeSp(context, obj.optInt("keyTextSizeSp", getKeyTextSizeSp(context)))
        setRowGapDp(context, obj.optInt("rowGapDp", getRowGapDp(context)))
        setKeyTouchExpansionDp(context, obj.optInt("keyTouchExpansionDp", getKeyTouchExpansionDp(context)))
        setNumberRowEnabled(context, obj.optBoolean("numberRowEnabled", isNumberRowEnabled(context)))
        setNumberRowSymbolHintsEnabled(context, obj.optBoolean("numberRowSymbolHintsEnabled", areNumberRowSymbolHintsEnabled(context)))
        setWiderSpacebarEnabled(context, obj.optBoolean("widerSpacebarEnabled", isWiderSpacebarEnabled(context)))
        setArrowRowEnabled(context, obj.optBoolean("arrowRowEnabled", isArrowRowEnabled(context)))
        // "landscapeArrowPadding" / "arrowStyle" in old config exports are intentionally
        // ignored — those options were superseded by the landscape Side Dock mode.
        setLandscapeKeyboardMode(context, obj.optInt("landscapeKeyboardMode", getLandscapeKeyboardMode(context)))
        setSideDockWidthPct(context, obj.optInt("sideDockWidthPct", getSideDockWidthPct(context)))
        setNumberPadStyle(context, obj.optInt("numberPadStyle", getNumberPadStyle(context)))
        setNumberPadAutoOpenEnabled(context, obj.optBoolean("numberPadAutoOpen", isNumberPadAutoOpenEnabled(context)))
        setActionBarEnabled(context, obj.optBoolean("actionBarEnabled", isActionBarEnabled(context)))
        setEmojiBarEnabled(context, obj.optBoolean("emojiBarEnabled", isEmojiBarEnabled(context)))
        setTerminalBarEnabled(context, obj.optBoolean("terminalBarEnabled", isTerminalBarEnabled(context)))
        obj.optString("terminalCommands", "").takeIf { it.isNotBlank() }?.let { setTerminalCommands(context, it) }
        obj.optString("emojiFavorites", "").takeIf { it.isNotBlank() }?.let { setEmojiFavorites(context, it) }
        setScrollingTextRowEnabled(context, obj.optBoolean("scrollingTextRowEnabled", isScrollingTextRowEnabled(context)))
        obj.optString("scrollingTextRowText", "").takeIf { it.isNotBlank() }?.let { setScrollingTextRowText(context, it) }
        setScrollingTextRowSpeed(context, obj.optInt("scrollingTextRowSpeed", getScrollingTextRowSpeed(context)))
        setScrollingTextRowTextSize(context, obj.optInt("scrollingTextRowTextSize", getScrollingTextRowTextSize(context)))

        setScrollingTextRowContinuous(context, obj.optBoolean("scrollingTextRowContinuous", isScrollingTextRowContinuous(context)))
        setSpacebarTextEnabled(context, obj.optBoolean("spacebarTextEnabled", isSpacebarTextEnabled(context)))
        obj.optString("spacebarText", "").takeIf { it.isNotBlank() }?.let { setSpacebarText(context, it) }
        setSpacebarTextSizeSp(context, obj.optInt("spacebarTextSizeSp", getSpacebarTextSizeSp(context)))
        setVibrateOnKeypressEnabled(context, obj.optBoolean("vibrateOnKeypress", isVibrateOnKeypressEnabled(context)))
        setVibrationStrength(context, obj.optInt("vibrationStrength", getVibrationStrength(context)))
        setSoundOnKeypressEnabled(context, obj.optBoolean("soundOnKeypress", isSoundOnKeypressEnabled(context)))
        setHoldDeleteEnabled(context, obj.optBoolean("holdDeleteEnabled", isHoldDeleteEnabled(context)))
        setDoubleTapDeleteWordEnabled(context, obj.optBoolean("doubleTapDeleteWordEnabled", isDoubleTapDeleteWordEnabled(context)))
        setDoubleTapDeleteSensitivityMs(context, obj.optInt("doubleTapDeleteSensitivityMs", getDoubleTapDeleteSensitivityMs(context)))
        setSelectionBackspaceEnabled(context, obj.optBoolean("selectionBackspaceEnabled", isSelectionBackspaceEnabled(context)))
        setSelectionBackspaceDoubleClearEnabled(context, obj.optBoolean("selectionBackspaceDoubleClearEnabled", isSelectionBackspaceDoubleClearEnabled(context)))
        setDoubleSpacePeriodEnabled(context, obj.optBoolean("doubleSpacePeriodEnabled", isDoubleSpacePeriodEnabled(context)))
        setWebPanelPeriodHoldEnabled(context, obj.optBoolean("webPanelPeriodHoldEnabled", isWebPanelPeriodHoldEnabled(context)))
        setCursorLensEnabled(context, obj.optBoolean("cursorLensEnabled", isCursorLensEnabled(context)))
        setSpacebarCursorLensSectionEnabled(context, obj.optBoolean("spacebarCursorLensSectionEnabled", isSpacebarCursorLensSectionEnabled(context)))
        setSpacebarMicSectionEnabled(context, obj.optBoolean("spacebarMicSectionEnabled", isSpacebarMicSectionEnabled(context)))
        setSpacebarSettingsHoldEnabled(context, obj.optBoolean("spacebarSettingsHoldEnabled", isSpacebarSettingsHoldEnabled(context)))
        setSpacebarHintIconsEnabled(context, obj.optBoolean("spacebarHintIconsEnabled", isSpacebarHintIconsEnabled(context)))
        setCursorLensTextSizeSp(context, obj.optInt("cursorLensTextSizeSp", getCursorLensTextSizeSp(context)))
        setCursorLensTopOffsetDp(context, obj.optInt("cursorLensTopOffsetDp", getCursorLensTopOffsetDp(context)))
        setCursorDragStepDp(context, obj.optInt("cursorDragStepDp", getCursorDragStepDp(context)))
        setAdaptiveTouchExpansionEnabled(context, obj.optBoolean("adaptiveTouchExpansionEnabled", isAdaptiveTouchExpansionEnabled(context)))
        setMagnetKeysEnabled(context, obj.optBoolean("magnetKeysEnabled", isMagnetKeysEnabled(context)))
        setMagnetStrength(context, obj.optInt("magnetStrength", getMagnetStrength(context)))
        setSuggestionBarEnabled(context, obj.optBoolean("suggestionBarEnabled", isSuggestionBarEnabled(context)))
        setSuggestionCount(context, obj.optInt("suggestionCount", getSuggestionCount(context)))
        setSuggestionBarAlwaysShown(context, obj.optBoolean("suggestionBarAlwaysShown", isSuggestionBarAlwaysShown(context)))
        setAutocorrectEnabled(context, obj.optBoolean("autocorrectEnabled", isAutocorrectEnabled(context)))
        setSpeechToTextEnabled(context, obj.optBoolean("speechToTextEnabled", isSpeechToTextEnabled(context)))
        setSentenceCapitalizationEnabled(context, obj.optBoolean("sentenceCapitalizationEnabled", isSentenceCapitalizationEnabled(context)))
        obj.optString("shiftTapAction", "").takeIf { it.isNotBlank() }?.let { setShiftTapAction(context, it) }
        obj.optString("shiftDoubleTapAction", "").takeIf { it.isNotBlank() }?.let { setShiftDoubleTapAction(context, it) }
        obj.optString("shiftHoldAction", "").takeIf { it.isNotBlank() }?.let { setShiftHoldAction(context, it) }
        setArrowDoubleTapWordJumpEnabled(context, obj.optBoolean("arrowDoubleTapWordJump", isArrowDoubleTapWordJumpEnabled(context)))
        setMirrorInputFieldEnabled(context, obj.optBoolean("mirrorInputFieldEnabled", isMirrorInputFieldEnabled(context)))
        setTerminalCtrlKeyEnabled(context, obj.optBoolean("terminalCtrlKeyEnabled", isTerminalCtrlKeyEnabled(context)))
        setTerminalSymbolsKeyEnabled(context, obj.optBoolean("terminalSymbolsKeyEnabled", isTerminalSymbolsKeyEnabled(context)))
        setGestureTypingEnabled(context, obj.optBoolean("gestureTypingEnabled", isGestureTypingEnabled(context)))
        setGestureAutoTrainEnabled(context, obj.optBoolean("gestureAutoTrainEnabled", isGestureAutoTrainEnabled(context)))
        setCustomBoardGesturesEnabled(context, obj.optBoolean("customBoardGesturesEnabled", areCustomBoardGesturesEnabled(context)))
        setBoardSymbolGesturesEnabled(context, obj.optBoolean("boardSymbolGesturesEnabled", areBoardSymbolGesturesEnabled(context)))

        obj.optString("enterLongPressBehavior", "").takeIf { it.isNotBlank() }?.let { setEnterLongPressBehavior(context, it) }
        obj.optString("enterPressBehavior", "").takeIf { it.isNotBlank() }?.let { setEnterPressBehavior(context, it) }

        setLongPressDelayMs(context, obj.optInt("longPressDelayMs", getLongPressDelayMs(context)))
        setWriterCommitDelayMs(context, obj.optInt("writerCommitDelayMs", getWriterCommitDelayMs(context)))

        obj.optString("scrollableSymbolsOrientation", "").takeIf { it.isNotBlank() }?.let { setScrollableSymbolsOrientation(context, it) }
        setScrollableSymbolsAllSymbolsEnabled(context, obj.optBoolean("scrollableSymbolsAllSymbols", isScrollableSymbolsAllSymbolsEnabled(context)))
        setHoldLettersForSymbolsEnabled(context, obj.optBoolean("holdLettersForSymbols", isHoldLettersForSymbolsEnabled(context)))
        setSymbolKeyEmojiLongPressEnabled(context, obj.optBoolean("symbolKeyEmojiLongPress", isSymbolKeyEmojiLongPressEnabled(context)))
        obj.optJSONObject("customHoldSymbols")?.let { custom ->
            val symbols = custom.keys().asSequence().mapNotNull { key ->
                val ch = key.firstOrNull()?.lowercaseChar() ?: return@mapNotNull null
                val value = custom.optString(key).trim().take(12)
                if (ch in 'a'..'z' && value.isNotBlank()) ch to value else null
            }.toMap()
            setCustomHoldSymbols(context, symbols)
        }
        setSymbolSwitchesInToolbarEnabled(context, obj.optBoolean("symbolSwitchesInToolbar", areSymbolSwitchesInToolbarEnabled(context)))
        setRemoveSymbolKeyWhenInToolbar(context, obj.optBoolean("removeSymbolKeyWhenInToolbar", shouldRemoveSymbolKeyWhenInToolbar(context)))
        setActionBarClipboardPreviewEnabled(context, obj.optBoolean("actionBarClipboardPreview", isActionBarClipboardPreviewEnabled(context)))
        obj.optJSONArray("layoutBlockOrder")?.let { array ->
            val order = (0 until array.length()).mapNotNull { array.optString(it).takeIf { value -> value.isNotBlank() } }
            setLayoutBlockOrder(context, order)
        }
        obj.optJSONArray("actionBarPages")?.let { setActionBarPages(context, actionBarPagesFromJson(it)) }
    }

    private fun actionBarPagesToJson(pages: List<ActionBarPage>): JSONArray = JSONArray().apply {
        pages.forEach { page -> put(JSONArray().apply { page.buttons.forEach { put(it.action) } }) }
    }

    private fun actionBarPagesFromJson(root: JSONArray): List<ActionBarPage> {
        val pages = mutableListOf<ActionBarPage>()
        for (i in 0 until root.length().coerceAtMost(MAX_ACTION_BAR_PAGES)) {
            val arr = root.optJSONArray(i) ?: continue
            val buttons = mutableListOf<ActionBarButton>()
            for (j in 0 until arr.length().coerceAtMost(MAX_ACTION_BAR_BUTTONS_PER_PAGE)) {
                arr.optString(j).takeIf { it in AVAILABLE_ACTION_BAR_BUTTONS }?.let { buttons += ActionBarButton(it) }
            }
            if (buttons.isNotEmpty()) pages += ActionBarPage(buttons)
        }
        return sanitizeActionBarPages(pages)
    }

    private fun defaultActionBarPages(): List<ActionBarPage> = DEFAULT_ACTION_BAR_PAGES.map { page ->
        ActionBarPage(page.map { ActionBarButton(it) })
    }

    private fun sanitizeActionBarPages(pages: List<ActionBarPage>): List<ActionBarPage> {
        val cleaned = pages.take(MAX_ACTION_BAR_PAGES).mapNotNull { page ->
            val buttons = page.buttons
                .map { it.action.trim() }
                .filter { it in AVAILABLE_ACTION_BAR_BUTTONS }
                .take(MAX_ACTION_BAR_BUTTONS_PER_PAGE)
                .map { ActionBarButton(it) }
            if (buttons.isEmpty()) null else ActionBarPage(buttons)
        }
        return cleaned.ifEmpty { defaultActionBarPages() }
    }

    private fun sanitizeSpacebarText(text: String): String = text
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_SPACEBAR_TEXT_LENGTH)

    private fun sanitizeTerminalCommands(value: String): List<String> {
        val commands = value.split(Regex("[\\n|]+"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_TERMINAL_COMMANDS)
            .map { it.take(MAX_TERMINAL_COMMAND_LENGTH) }
        return commands.ifEmpty { DEFAULT_TERMINAL_COMMANDS.split("|") }
    }

    private fun sanitizeScrollingText(text: String): String = text
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_SCROLLING_TEXT_LENGTH)

    private fun sanitizeHexColor(value: String?, fallback: String): String {
        val raw = value.orEmpty().trim()
        return if (raw.matches(Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})"))) raw else fallback
    }
}
