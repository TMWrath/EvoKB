package com.tmwrath.evokb.keyboard

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import android.view.inputmethod.InputMethodManager
import com.tmwrath.evokb.KeyboardPrefs
import com.tmwrath.evokb.DebugPrefs
import com.tmwrath.evokb.R
import com.tmwrath.evokb.InteractionLogStore
import com.tmwrath.evokb.model.TouchModel
import com.tmwrath.evokb.theme.EffectColorResolver
import com.tmwrath.evokb.theme.ThemeSection
import com.tmwrath.evokb.theme.splitPanels
import com.tmwrath.evokb.theme.KeyStyle
import com.tmwrath.evokb.theme.KeyThemeTokens
import com.tmwrath.evokb.theme.KeyboardTheme
import com.tmwrath.evokb.theme.resolveTypeface
import com.tmwrath.evokb.theme.toOpaqueThemeColor
import com.tmwrath.evokb.gesture.GesturePoint
import com.tmwrath.evokb.gesture.GestureTrainingCapture
import com.tmwrath.evokb.gesture.LetterVisit
import com.tmwrath.evokb.handwriting.HandwritingPoint
import com.tmwrath.evokb.handwriting.HandwritingPrediction
import com.tmwrath.evokb.handwriting.HandwritingStore
import kotlin.math.hypot

data class AdaptiveColorSnapshot(
    val keyFillColor: Int,
    val pressedFillColor: Int,
    val textColor: Int,
    val panelRowColor: Int,
    val specialFillColor: Int,
    val specialTextColor: Int,
    val barBackgroundColor: Int,
    val hintColor: Int
)

class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        // Compiled once: ellipsizeForWidth runs per row inside onDraw for the
        // suggestion, clipboard, and notes panels.
        private val WHITESPACE = Regex("\\s+")

        const val KEY_BACKSPACE = '\b'
        const val KEY_ENTER = '\n'
        const val KEY_NEWLINE = '\u0007'
        const val KEY_SHIFT = '\u0001'
        const val KEY_SYM = ''
        const val KEY_TERMINAL_CTRL = '\u000E'
        const val KEY_TERMINAL_SYMBOLS = '\u000F'
        const val KEY_ARROW_LEFT = ''
        const val KEY_ARROW_UP = ''
        const val KEY_ARROW_DOWN = ''
        const val KEY_ARROW_RIGHT = ''
        // "ABC" key on the Number Pad layer: returns to the normal letters layer.
        const val KEY_NUMPAD_ABC = ''
        // Private-use sentinel, NOT '\t': keys are Chars, so a real text character as a key code
        // would collide with typed input (a literal tab from any layout/long-press mapping would
        // silently run indent state resets). The handler commits "\t" itself.
        const val KEY_INDENT = ''
        // Writer auto-commit gate: hold the auto-insert only when the best match is BOTH weak and
        // nearly tied with its runner-up (a coin flip that would type a wrong letter). Untrained
        // but distinctive glyphs still commit — synthetic-template matches legitimately score low.
        // When held, the candidate row shows and tapping a candidate commits it.
        private const val WRITER_AUTOCOMMIT_MIN_CONFIDENCE = 20
        private const val WRITER_AUTOCOMMIT_RIVAL_MARGIN = 4
        private const val HORROR_RIPPLE_DURATION_MS = 2600L
        private const val ARES_RIPPLE_DURATION_MS = 1250L
        private const val SIGNAL_LOSS_DURATION_MS = 560L
        private const val ENCRYPTED_FRAME_MS = 70L
        private const val RGB_FRAME_MS = 33L
        // Frame interval for slow ambient animations (scrolling text, living-key idle float).
        private const val IDLE_ANIMATION_FRAME_MS = 33L
        // Pause after pen-up before the drawn character is recognized and committed;
        // long enough to start a second stroke (t, i, x...) without splitting the letter.
        // Long enough to move between letters when writing a whole word without
        // the recognizer committing mid-word.

        private const val LIVING_RIPPLE_DURATION_MS = LivingMotion.LIFETIME
        private const val CURSOR_DRAG_START_DP = 10f
        // Vertical trackpad step is deliberately coarser than the horizontal char step
        // (~line height) so diagonal drags rarely trigger accidental line jumps.
        private const val TRACKPAD_LINE_STEP_DP = 26f
        private const val MAGNET_HIT_RADIUS_GENTLE_DP = 14f
        private const val MAGNET_HIT_RADIUS_NORMAL_DP = 22f
        private const val MAGNET_HIT_RADIUS_STRONG_DP = 28f
        private const val MAGNET_HIT_RADIUS_WILD_DP = 34f
        private const val SPACE_MAGNET_UPWARD_STRONG_DP = 8f
        private const val SPACE_MAGNET_UPWARD_WILD_DP = 16f

        // Space Assist (part of Magnet Keys) reclaims the bottom sliver of these
        // letter keys — the bottom row directly above the spacebar — for Space when
        // the tap clearly reaches downward, fixing errors like "whenbtyping". The
        // reclaim band reuses the magnet's spaceMagnetUpwardSlopDp() strength.
        private val SPACE_ASSIST_KEYS = setOf('b', 'v', 'n', 'm', 'c')

        private const val BOARD_SWIPE_EDGE_FRACTION = 0.18f
        private const val BOARD_SWIPE_MIN_WIDTH_FRACTION = 0.46f
        private const val BOARD_SWIPE_MAX_CROSS_AXIS_DP = 70f
        private const val BOARD_SWIPE_MAX_DURATION_MS = 650L
        private val THEME_CONTAINER_TOKENS = setOf(
            KeyThemeTokens.ACTION_BAR_BACKGROUND,
            KeyThemeTokens.EMOJI_BAR_BACKGROUND,
            KeyThemeTokens.NUMBER_ROW_BACKGROUND,
            KeyThemeTokens.ARROW_ROW_BACKGROUND,
            KeyThemeTokens.SUGGESTION_BAR_BACKGROUND,
            KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND,
            KeyThemeTokens.PANEL_SURFACE,
            KeyThemeTokens.CALCULATOR_PANEL,
            KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK,
            KeyThemeTokens.SPACEBAR_WAVEFORM
        )

        private val NUMBER_ROW = "1234567890".toCharArray()
        private val NUMBER_ROW_SHIFT_SYMBOLS = mapOf(
            '1' to '!',
            '2' to '@',
            '3' to '#',
            '4' to '$',
            '5' to '%',
            '6' to '^',
            '7' to '&',
            '8' to '*',
            '9' to '(',
            '0' to ')'
        )
        private val ROW0 = "qwertyuiop".toCharArray()
        private val ROW1 = "asdfghjkl".toCharArray()
        private val ROW2_LETTERS = "zxcvbnm".toCharArray()
        private val ENCRYPTED_KEYS = "qwertyuiopasdfghjklzxcvbnm".toCharArray()
        private val ENCRYPTED_SCRAMBLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?#@$%&*+=<>".toCharArray()

        // Symbol pages intentionally exclude digits. If the user's number row is off,
        // symbol mode temporarily shows the normal number row above the keyboard block.
        // Positions copied from the reference Android/Gboard-style symbol pages.
        private val SYM_P1_ROW0 = listOf(".", ",", "!", "?", ":", ";", "'", "\"", "-", "_")
        private val SYM_P1_ROW1 = listOf("(", ")", "[", "]", "{", "}", "<", ">", "/", "\\")
        private val SYM_P1_ROW2 = listOf("2nd", "@", "#", "\$", "%", "&", "*", "+", "", "")

        private val SYM_P2_ROW0 = listOf("=", "×", "÷", "√", "π", "∆", "^", "°", "~", "`")
        private val SYM_P2_ROW1 = listOf("£", "¢", "€", "¥", "©", "®", "™", "¶", "•", "|")
        private val SYM_P2_ROW2 = listOf("1st", "±", "≈", "≠", "≤", "≥", "∞", "…", "", "")

        private val LETTER_HOLD_SYMBOLS = mapOf(
            'q' to '1', 'w' to '2', 'e' to '3', 'r' to '4', 't' to '5',
            'y' to '6', 'u' to '7', 'i' to '8', 'o' to '9', 'p' to '0',
            'a' to '@', 's' to '#', 'd' to '$', 'f' to '%', 'g' to '&',
            'h' to '-', 'j' to '+', 'k' to '(', 'l' to ')',
            'z' to '?', 'x' to '!', 'c' to ';', 'v' to ':', 'b' to '\'',
            'n' to '"', 'm' to '/'
        )

        // Broad keyboard-symbol library used only when Scrollable Symbols + All Symbols is enabled.
        // Keep emoji out of this list; this is for punctuation, math, currency, brackets, arrows,
        // bullets, technical symbols, typographic marks, and other keyboard-style glyphs.
        private val SYMBOL_GROUPS = listOf(
            "Punctuation" to ".,!?:;…¡¿'\"‘’“”„‚-–—•·",
            "Brackets" to "()[]{}<>‹›«»〈〉",
            "Common & code" to "@#%&*_/\\|¦~`^¬",
            "Currency" to "\$¢£€¥₩₹₽₿₪₫₱¤",
            "Math" to "+=±×÷°√π∆∑∏∞≈≠≤≥∂∫µ",
            "Fractions & powers" to "⅛¼⅜½⅝¾⅞¹²³⁴⁵⁶⁷⁸⁹⁰₁₂₃₄₅₆₇₈₉₀",
            "Greek letters" to "αβγδλθφωΣΠΔΛΦΩ",
            "Arrows" to "←→↑↓↔↕↖↗↘↙⇐⇒⇑⇓⇔",
            "Print & legal" to "©®™§¶†‡※№℠℗",
            "Marks & shapes" to "✓✔✕✖✗✘★☆◇◆□■△▲▽▼○●◎◯◉◌◦▪▫◾◽",
            "Keyboard & controls" to "⌘⌥⌃⇧⇪⌫⌦⏎⎋⇥⇤␣⏻⌚",
            "Miscellaneous" to "♠♥♦♣♪♫♯♭☀☁☂☕⚠⚡⚙⚛"
        )
        private val ALL_KEYBOARD_SYMBOLS = SYMBOL_GROUPS.flatMap { (_, glyphs) -> glyphs.map(Char::toString) }

        fun allKeyboardSymbolsForTheme(): List<String> = ALL_KEYBOARD_SYMBOLS
        private val DEFAULT_EMOJI_BAR_ITEMS = listOf("😀", "😂", "😍", "😈", "🔥", "✨", "❤️", "👍")
        private val TERMINAL_SYMBOL_KEYS = listOf(
            "&&", "||", "|", ">", ">>", "<", "2>", "2>>", "&", ";", "~", "*",
            "?", ":", "!", "#", "\\", "/", "./", "../", "${'$'}( )", "${'$'}{ }", "` `", "\"\"",
            "' '", "=", "==", "!=", "<=", ">=", "[ ]", "{ }", "( )", "-", "--", "_"
        )
        private val TERMINAL_LINUX_PHRASES = listOf("sudo ", "sudo !!", "cd ", "ls -la", "pwd", "clear", "chmod +x ", "grep -R ", "tail -f ", "cat ", "nano ", "./", "systemctl status ", "journalctl -xe")
        private val TERMINAL_WINDOWS_PHRASES = listOf("cd ", "dir", "cls", "type ", "copy ", "del ", "mkdir ", "rmdir ", "ipconfig", "ping ", "tasklist", "taskkill /PID ", "powershell ", "Get-ChildItem")

        private const val SYMBOL_KEY_BASE = 0xE000
        private const val NOTES_ROW_DP = 66f
        private const val DICTIONARY_ROW_DP = 52f
        private const val DELETE_REPEAT_START_DELAY_MS = 380L
        private const val DELETE_REPEAT_INTERVAL_MS = 55L

        private const val HOLD_SYMBOL_LONG_PRESS_DELAY_MS = 650L
        private const val SHIFT_DOUBLE_TAP_MS = 220L
        // Max fraction of the screen the keyboard may occupy in landscape half-screen mode.
        private const val LANDSCAPE_HALF_FRACTION = 0.55f
        // Side Dock vertical fill: the row stack scales to fill the whole panel. Only a
        // lower bound is enforced so keys stay tappable on the folded screen; there is no
        // upper cap, so a tall panel is filled completely with no black bottom gap.
        private const val MIN_SIDE_DOCK_SCALE = 0.60f
        // Height of the always-visible Side Dock handle strip (collapse + move controls).
        private const val DOCK_HANDLE_DP = 30f
        private const val DELETE_DOUBLE_TAP_MS = 380L
        private const val EMOJI_VARIANT_LONG_PRESS_MS = 360L
        private const val CLIPBOARD_SAVE_AS_NOTE_LONG_PRESS_MS = 420L
        private const val SPACE_SECTION_LEFT = 0
        private const val SPACE_SECTION_MIDDLE = 1
        private const val SPACE_SECTION_RIGHT = 2
        private const val PINNED_ROW_ACCENT = 0xFFFFD86B.toInt()
        private const val DEFAULT_KEYBOARD_BACKGROUND = 0xFFEFF1F5.toInt()
    }

    interface KeyListener {
        fun onKey(key: Char): Boolean
        fun onRepeatedKey(key: Char): Boolean = onKey(key)
        fun onEmojiSelected(emoji: String) {}
        /**
         * Commit a literal multi-character token (the Web Panel's URL syntax tokens).
         * Shares the emoji string-commit path on purpose so tokens land on the live
         * InputConnection — and on any open composer — instead of introducing a second
         * dispatch route the IME would have to keep in sync.
         */
        fun onTextToken(token: String) = onEmojiSelected(token)
        fun onSuggestionSelected(suggestion: String) {}
        fun onDeleteLastWord() {}
        /** Cycle the case of the word at the cursor (lower → Title → UPPER). For the
         *  Word Case Cycle shift action. Returns true if it changed anything. */
        fun onCycleWordCase(): Boolean = false
    }

    data class CursorLensContext(
        val before: String,
        val after: String,
        val position: Int = -1,
        val total: Int = -1
    )

    interface CursorControlListener {
        fun onCursorDrag(deltaChars: Int): CursorLensContext?
        fun onCursorLensRequested(): CursorLensContext? = null
        fun onCursorLensChanged(context: CursorLensContext?, anchorX: Float) {}
        fun onCursorLensHidden() {}
        /** Trackpad panel: move the caret by whole lines (DPAD up/down). */
        fun onCursorLineMove(deltaLines: Int): CursorLensContext? = null
        /** Trackpad panel: jump to the start ([home] = true) or end of the current line. */
        fun onCursorEdge(home: Boolean): CursorLensContext? = null
    }

    data class ClipboardUiItem(
        val id: String,
        val text: String,
        val pinned: Boolean
    )

    data class NotesUiItem(
        val id: String,
        val title: String,
        val preview: String
    )

    interface ToolbarListener {
        fun onClipboardRequested()
        fun onClipboardPreviewPaste() {}
        fun onSettingsRequested()
        fun onClipboardItemSelected(id: String)
        fun onClipboardItemDelete(id: String)
        fun onClipboardItemPinToggle(id: String)
        fun onClipboardItemSaveAsNote(id: String) {}
        fun onNotesRequested() {}
        fun onNoteItemSelected(id: String) {}
        fun onNoteItemDelete(id: String) {}
        fun onNotesManageRequested() {}
        fun onNoteCreateRequested() {}
        /** Dictionary panel: populate the entry list and open it. */
        fun onDictionaryRequested() {}
        fun onDictionaryEntrySelected(entry: String) {}
        fun onDictionaryEntryDelete(entry: String) {}
        /** Dictionary panel "+ Add": saves the word before the cursor as an entry. */
        fun onDictionaryAddRequested() {}
        fun onDictionaryManageRequested() {}
        fun onDebugOverlayToggle(enabled: Boolean) {}
        fun onDebugTouchesToggle(enabled: Boolean) {}
        fun onDoubleSpacePeriodToggle(enabled: Boolean) {}
        fun onInteractionLogToggle(enabled: Boolean) {}
        fun onActionBarButton(action: String) {}
        fun onFixLastCorrectionRequested() {}
        fun onCalculatorResultSelected(result: String) {}
        /** Side Dock handle: collapse back to the standard bottom keyboard. */
        fun onSideDockCollapse() {}
        /** Side Dock handle: move the dock to the opposite screen edge. */
        fun onSideDockMoveSide() {}
    }

    interface CalibrationTapListener {
        fun onCalibrationTap(
            tappedKey: Char,
            tapX: Float, tapY: Float,
            visualCenterX: Float, visualCenterY: Float
        )
    }

    var keyListener: KeyListener? = null
    var actionPreviewMode = false
    var actionPreviewSelectedKey: Char? = null
        set(value) {
            field = value
            invalidate()
        }
    var toolbarListener: ToolbarListener? = null
    var cursorControlListener: CursorControlListener? = null
    var calibrationTapListener: CalibrationTapListener? = null
    var touchModel: TouchModel? = null

    var calibrationMode = false
    var gestureTypingEnabled = KeyboardPrefs.DEFAULT_GESTURE_TYPING_ENABLED
        set(value) {
            field = value
            clearGestureTrace()
            invalidate()
        }
    var boardSymbolGesturesEnabled = KeyboardPrefs.DEFAULT_BOARD_SYMBOL_GESTURES_ENABLED
        set(value) { field = value; invalidate() }
    var rgbEffectSpeed = KeyboardPrefs.DEFAULT_RGB_EFFECT_SPEED
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_RGB_EFFECT_SPEED, KeyboardPrefs.MAX_RGB_EFFECT_SPEED)
            invalidate()
        }
    private val breathHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val breathEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val halo = PenumbraTrail()
    var penumbraTrail = false
        set(value) {
            if (!value) halo.clear()
            field = value
            invalidate()
        }
    private val glitch = GlitchTrail()
    var glitchTrail = false
        set(value) {
            if (!value) glitch.clear()
            field = value
            invalidate()
        }
    private val penumbra = mutableMapOf<Char, Long>()
    fun clearTrailEffects() {
        penumbra.clear()
        glitch.clear()
        halo.clear()
        flames?.clear()
    }
    private var flames: FireField? = null
    private var flameBitmap: Bitmap? = null
    private val flamePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    var fireTrail = false
        set(value) {
            if (!value) flames?.clear()
            field = value
            invalidate()
        }
    var gestureTrailEnabled = KeyboardPrefs.DEFAULT_GESTURE_TRAIL_ENABLED
        set(value) {
            if (!value) clearTrailEffects()
            field = value
            invalidate()
        }
    var gestureTrailColor = KeyboardPrefs.getGestureTrailColor(context)
        set(value) {
            field = value
            updateGestureTrailPaint()
            invalidate()
        }
    var gestureTrailSizeDp = KeyboardPrefs.DEFAULT_GESTURE_TRAIL_SIZE_DP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_GESTURE_TRAIL_SIZE_DP, KeyboardPrefs.MAX_GESTURE_TRAIL_SIZE_DP)
            updateGestureTrailPaint()
            invalidate()
        }
    var gestureTrailOpacity = KeyboardPrefs.DEFAULT_GESTURE_TRAIL_OPACITY
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_GESTURE_TRAIL_OPACITY, KeyboardPrefs.MAX_GESTURE_TRAIL_OPACITY)
            updateGestureTrailPaint()
            invalidate()
        }
    var onGestureCapture: ((GestureTrainingCapture) -> Unit)? = null

    var debugMode = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var showDebugOverlay = true
        set(value) {
            field = value
            invalidate()
        }

    var showTouchDots = false
        set(value) {
            field = value
            invalidate()
        }

    // When true, the current input field is a password/sensitive field. All interaction
    // logging (typed keys AND raw touch coordinates) is suppressed so secrets can never
    // be reconstructed from a debug log, even if interaction logging is enabled.
    var interactionLoggingSuppressed = false

    var interactionLogEnabled = false
        set(value) {
            field = value
            if (!value) {
                interactionLogEntries.clear()
                lastInteractionKeyCenter = null
            }
            invalidate()
        }

    var magnetKeysEnabled = KeyboardPrefs.DEFAULT_MAGNET_KEYS_ENABLED
        set(value) {
            field = value
            invalidate()
        }

    var magnetStrength = KeyboardPrefs.DEFAULT_MAGNET_STRENGTH
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_MAGNET_STRENGTH, KeyboardPrefs.MAX_MAGNET_STRENGTH)
            invalidate()
        }

    var highlightKey: Char? = null
        set(value) {
            field = value
            invalidate()
        }

    var isShifted = false
        private set

    var isCapsLocked = false
        private set

    var symbolMode = false
        private set(value) {
            if (value != field) panelChanging(ThemeSection.SYMBOLS, value)
            field = value
        }

    // Number Pad layer: a real keyboard mode (not a popup/panel) that replaces the
    // QWERTY block with a 4x4 numeric grid. Opened by the "Num" action-bar button or
    // auto-opened for numeric fields; the on-pad "ABC" key returns to letters.
    var numberPadMode = false
        private set

    var numberPadStyle = KeyboardPrefs.DEFAULT_NUMPAD_STYLE

    var symPage = 0
        private set

    private val scrollableSymbolsEnabled: Boolean get() = true

    var scrollableSymbolsOrientation = KeyboardPrefs.DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION
        set(value) {
            field = value.takeIf { it == KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL || it == KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL }
                ?: KeyboardPrefs.DEFAULT_SCROLLABLE_SYMBOLS_ORIENTATION
            symbolScrollOffsetPx = 0f
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
        }

    var scrollableSymbolsAllSymbols = KeyboardPrefs.DEFAULT_SCROLLABLE_SYMBOLS_ALL_SYMBOLS
        set(value) {
            field = value
            symbolScrollOffsetPx = 0f
            scrollablePanelItemsCache = null
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
        }

    private var symbolScrollOffsetPx = 0f
    private var symbolScrollDownX = 0f
    private var symbolScrollDownY = 0f
    private var symbolScrollStartOffsetPx = 0f
    private var symbolScrollActive = false
    private var symbolScrollMoved = false

    private data class SymbolLine(val title: String?, val keys: List<String>, val topDp: Int, val heightDp: Int)
    private var scrollablePanelItemsCache: List<SymbolLine>? = null

    var bottomSafeInsetPx = 0
        private set

    var keyboardHeightDp = KeyboardPrefs.DEFAULT_HEIGHT_DP
        set(value) {
            field = value.coerceIn(208, 442)
            requestLayout()
            invalidate()
        }

    /** When false (default), the keyboard is capped to half the screen in landscape so the
     *  input field stays visible above it. True restores the full-height landscape keyboard. */
    var landscapeFullScreen = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    var showNumberRow = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var showNumberRowSymbolHints = true
        set(value) {
            field = value
            invalidate()
        }

    var holdLettersForSymbolsEnabled = KeyboardPrefs.DEFAULT_HOLD_LETTERS_FOR_SYMBOLS
        set(value) {
            field = value
            invalidate()
        }

    var customHoldSymbols: Map<Char, String> = emptyMap()
        set(value) {
            field = value.mapKeys { it.key.lowercaseChar() }.filterKeys { it in 'a'..'z' }.filterValues { it.isNotBlank() }
            invalidate()
        }

    var widerSpacebar = true
        set(value) {
            field = value
            buildKeyBounds(width.toFloat(), height.toFloat())
            requestLayout()
            invalidate()
        }

    var doubleSpacePeriod = false
        set(value) {
            field = value
            invalidate()
        }

    var cursorLensEnabled = true
        set(value) {
            field = value
            if (!value) clearCursorDragState()
            invalidate()
        }

    var speechToTextSpacebarSectionEnabled = false
        set(value) {
            field = value
            invalidate()
        }

    var settingsSpacebarHoldEnabled = false
        set(value) {
            field = value
            invalidate()
        }

    var symbolKeyEmojiLongPressEnabled = KeyboardPrefs.DEFAULT_SYMBOL_KEY_EMOJI_LONG_PRESS
        set(value) {
            field = value
            invalidate()
        }

    /**
     * The user's "Web Panel on hold" opt-in for the '.' key, pushed in with the other prefs so
     * the touch path never reads SharedPreferences per key press. Off keeps the period key's
     * ordinary hold popup.
     */
    var webPanelPeriodHoldEnabled = KeyboardPrefs.DEFAULT_WEB_PANEL_PERIOD_HOLD_ENABLED
        set(value) {
            field = value
            if (!value) closeWebPanel()
            invalidate()
        }

    var cursorLensTextSizeSp = KeyboardPrefs.DEFAULT_CURSOR_LENS_TEXT_SIZE_SP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_CURSOR_LENS_TEXT_SIZE_SP, KeyboardPrefs.MAX_CURSOR_LENS_TEXT_SIZE_SP)
            invalidate()
        }

    var cursorLensTopOffsetDp = KeyboardPrefs.DEFAULT_CURSOR_LENS_TOP_OFFSET_DP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_CURSOR_LENS_TOP_OFFSET_DP, KeyboardPrefs.MAX_CURSOR_LENS_TOP_OFFSET_DP)
            invalidate()
        }

    var cursorDragStepDp = KeyboardPrefs.DEFAULT_CURSOR_DRAG_STEP_DP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_CURSOR_DRAG_STEP_DP, KeyboardPrefs.MAX_CURSOR_DRAG_STEP_DP)
            invalidate()
        }

    var showArrowRow = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    /**
     * Landscape Side Dock mode: the IME host sizes this view as a tall narrow panel;
     * the row stack scales to fill it (see [sideDockScale]) and an always-visible
     * handle strip with collapse/move controls is added at the top. Set by the IME
     * service (never self-detected) so the settings preview stays independent.
     */
    var sideDockActive = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }
    /** Vertical fill scale used instead of the landscape half-screen cap while docked;
     *  computed in [onMeasure] from the offered panel height. */
    private var sideDockScale = 1f
    private val dockHandleBounds = RectF()
    private val dockCollapseBounds = RectF()
    private val dockMoveBounds = RectF()

    private fun dockHandleHeightPx(): Float =
        if (sideDockActive) DOCK_HANDLE_DP * resources.displayMetrics.density else 0f
    var showEmojiBar = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var showTerminalBar = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var terminalCtrlKeyEnabled = false
        set(value) {
            field = value
            if (!value) terminalCtrlArmed = false
            requestLayout()
            invalidate()
        }

    var terminalSymbolsKeyEnabled = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var terminalCommands: List<String> = KeyboardPrefs.DEFAULT_TERMINAL_COMMANDS.split("|")
        set(value) {
            field = value.filter { it.isNotBlank() }.distinct().take(KeyboardPrefs.MAX_TERMINAL_COMMANDS)
            invalidate()
        }

    var showScrollingTextRow = false
        set(value) {
            if (field != value) scrollingTextStartMs = SystemClock.uptimeMillis()
            field = value
            if (!value) releaseSceneCache()
            requestLayout()
            invalidate()
        }

    var scrollingText = ""
        set(value) {
            field = value.replace(WHITESPACE, " ").trim()
            invalidate()
        }

    var scrollingTextSpeed = 4
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_SCROLLING_TEXT_ROW_SPEED, KeyboardPrefs.MAX_SCROLLING_TEXT_ROW_SPEED)
            invalidate()
        }

    var scrollingTextSizeSp = 14f
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_SCROLLING_TEXT_ROW_TEXT_SIZE.toFloat(), KeyboardPrefs.MAX_SCROLLING_TEXT_ROW_TEXT_SIZE.toFloat())
            invalidate()
        }

    var scrollingTextColor = Color.WHITE
        set(value) { field = value; invalidate() }

    var scrollingTextBackgroundColor = Color.parseColor("#FF111827")
        set(value) { field = value; invalidate() }

    var scrollingTextEffect = KeyboardPrefs.SCROLL_EFFECT_PLAIN
        set(value) { field = value.takeIf { it in KeyboardPrefs.SCROLLING_TEXT_EFFECTS } ?: KeyboardPrefs.SCROLL_EFFECT_PLAIN; invalidate() }

    var scrollingTextContinuous = false
        set(value) { field = value; scrollingTextStartMs = SystemClock.uptimeMillis(); invalidate() }

    var emojiFavorites: List<String> = DEFAULT_EMOJI_BAR_ITEMS
        set(value) {
            field = value.filter { it.isNotBlank() }.distinct().take(KeyboardPrefs.MAX_EMOJI_FAVORITES).ifEmpty { DEFAULT_EMOJI_BAR_ITEMS }
            invalidate()
        }

    var spacebarCustomTextEnabled = false
        set(value) {
            field = value
            invalidate()
        }

    // true = draw ⚙/🎤 icon hints on the spacebar; false = draw "Set"/"Mic" text hints.
    var spacebarHintIconsEnabled = true
        set(value) {
            field = value
            invalidate()
        }

    var spacebarCustomText = ""
        set(value) {
            field = value.trim()
            invalidate()
        }

    var spacebarCustomTextSizeSp = KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_SIZE_SP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_SPACEBAR_TEXT_SIZE_SP, KeyboardPrefs.MAX_SPACEBAR_TEXT_SIZE_SP)
            invalidate()
        }

    // Real-time speech-to-text waveform shown inside the spacebar while listening.
    private val speechWaveBars = 28
    private val speechAmplitudes = ArrayDeque<Float>()
    private var latestSpeechAmplitude = 0f

    private val speechWaveformTick = object : Runnable {
        override fun run() {
            if (!speechListening) return
            speechAmplitudes.addLast(latestSpeechAmplitude)
            while (speechAmplitudes.size > speechWaveBars) speechAmplitudes.removeFirst()
            latestSpeechAmplitude *= 0.82f // decay between RMS callbacks so silence flattens
            invalidate()
            postDelayed(this, 45L)
        }
    }

    private val statusTick = Runnable { if (speechProcessing) invalidate() }
    var speechProcessing = false
        set(value) {
            if (field == value) return
            field = value
            removeCallbacks(statusTick)
            invalidate()
        }

    var speechListening: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            removeCallbacks(speechWaveformTick)
            if (value) {
                post(speechWaveformTick)
            } else {
                speechAmplitudes.clear()
                latestSpeechAmplitude = 0f
                invalidate()
            }
        }

    // Theme-editor preview only: draw a static sample waveform so the color is visible.
    var speechWaveformDemo: Boolean = false
        set(value) { field = value; invalidate() }

    /** Feeds real-time mic loudness (Android RMS dB, roughly -2..10) into the waveform. */
    fun pushSpeechAmplitude(rmsDb: Float) {
        val norm = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)
        latestSpeechAmplitude =
            if (norm > latestSpeechAmplitude) norm
            else latestSpeechAmplitude * 0.55f + norm * 0.45f
    }

    var suggestionBarEnabled = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var suggestionBarAlwaysShown = true
        set(value) {
            field = true
            requestLayout()
            invalidate()
        }

    var suggestionMaxShown: Int = 5
        set(value) {
            field = value.coerceIn(1, 6)
            invalidate()
        }

    var suggestions: List<String> = emptyList()
        set(value) {
            val normalized = value.filter { it.isNotBlank() }.distinct().take(suggestionMaxShown)
            // Re-set with the same content every keystroke (incl. the IME's prefix fast-path) — bail
            // so identical suggestions don't relayout/redraw the whole keyboard.
            if (normalized == field) return
            field = normalized
            // The suggestion bar height is fixed (42dp when enabled); its *content* never changes
            // layout, so no requestLayout(). Only the bar region repaints, not the key cache.
            invalidateOverlayOnly()
        }

    var suggestionIndicators: Map<String, Int> = emptyMap()
        set(value) {
            if (value == field) return
            field = value
            invalidateOverlayOnly()
        }

    var showToolbar = false
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    var actionBarPages: List<KeyboardPrefs.ActionBarPage> = KeyboardPrefs.DEFAULT_ACTION_BAR_PAGES.map { page ->
        KeyboardPrefs.ActionBarPage(page.map { KeyboardPrefs.ActionBarButton(it) })
    }
        set(value) {
            field = value.ifEmpty {
                KeyboardPrefs.DEFAULT_ACTION_BAR_PAGES.map { page -> KeyboardPrefs.ActionBarPage(page.map { KeyboardPrefs.ActionBarButton(it) }) }
            }
            currentActionBarPage = currentActionBarPage.coerceIn(0, field.lastIndex.coerceAtLeast(0))
            invalidate()
        }

    var clipboardButtonPreviewEnabled = false
        set(value) {
            field = value
            invalidate()
        }

    var latestClipboardPreview = ""
        set(value) {
            field = value.replace(WHITESPACE, " ").trim().take(80)
            invalidate()
        }

    private var currentActionBarPage = 0

    var symbolSwitchesInToolbar = false
        set(value) {
            field = value
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
        }

    var removeSymbolKeyWhenInToolbar = false
        set(value) {
            field = value
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
        }

    var layoutBlockOrder: List<String> = KeyboardPrefs.DEFAULT_BLOCK_ORDER
        set(value) {
            field = (value.filter { it in KeyboardPrefs.DEFAULT_BLOCK_ORDER } + KeyboardPrefs.DEFAULT_BLOCK_ORDER).distinct()
            if (width > 0 && height > 0) buildKeyBounds(width.toFloat(), height.toFloat())
            requestLayout()
            invalidate()
        }

    var layoutBlockEditorMode = false
        set(value) {
            field = value
            invalidate()
        }

    var layoutBlockOrderChangeListener: ((List<String>) -> Unit)? = null

    private var suggestionBarTopPx = 0f
    private val suggestionRects = mutableMapOf<Int, RectF>()
    private var toolbarTopPx = 0f
    private var scrollingTextTopPx = 0f
    private var scrollingTextStartMs = SystemClock.uptimeMillis()
    private var debugOptionsTopPx = 0f
    private var clipboardPanelTopPx = 0f
    private val layoutBlockBounds = linkedMapOf<String, RectF>()
    private var draggingLayoutBlock: String? = null

    var keyVisualHeightDp = KeyboardPrefs.DEFAULT_KEY_HEIGHT_DP
        set(value) {
            field = value.coerceIn(42, 82)
            requestLayout()
            invalidate()
        }

    var keyRowGapDp = KeyboardPrefs.DEFAULT_ROW_GAP_DP
        set(value) {
            field = value.coerceIn(4, 34)
            requestLayout()
            invalidate()
        }
    var keyTouchExpansionDp = KeyboardPrefs.DEFAULT_KEY_TOUCH_EXPANSION_DP
        set(value) { field = value.coerceIn(KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP, KeyboardPrefs.MAX_KEY_TOUCH_EXPANSION_DP) }
    var adaptiveTouchExpansionEnabled = KeyboardPrefs.DEFAULT_ADAPTIVE_TOUCH_EXPANSION_ENABLED

    var keyTextSizeSp = KeyboardPrefs.DEFAULT_KEY_TEXT_SIZE_SP
        set(value) {
            field = value.coerceIn(KeyboardPrefs.MIN_KEY_TEXT_SIZE_SP, KeyboardPrefs.MAX_KEY_TEXT_SIZE_SP)
            invalidate()
        }

    // Frame interval for animated key effects / scrolling text; comes from the
    // "Effect animation" setting (smooth/balanced/power saver).
    var effectFrameDelayMs = 33L
        set(value) { field = value.coerceIn(8L, 200L) }

    var longPressDelayMs = KeyboardPrefs.DEFAULT_LONG_PRESS_DELAY_MS.toLong()
        set(value) { field = value.coerceIn(KeyboardPrefs.MIN_LONG_PRESS_DELAY_MS.toLong(), KeyboardPrefs.MAX_LONG_PRESS_DELAY_MS.toLong()) }

    var writerCommitDelayMs = KeyboardPrefs.DEFAULT_WRITER_COMMIT_DELAY_MS.toLong()
        set(value) { field = value.coerceIn(KeyboardPrefs.MIN_WRITER_COMMIT_DELAY_MS.toLong(), KeyboardPrefs.MAX_WRITER_COMMIT_DELAY_MS.toLong()) }

    var holdDeleteEnabled = true

    var enterLongPressBehavior = KeyboardPrefs.DEFAULT_ENTER_LONG_PRESS_BEHAVIOR
        set(value) {
            field = value.takeIf { it in KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS }
                ?: KeyboardPrefs.DEFAULT_ENTER_LONG_PRESS_BEHAVIOR
        }

    // Shift key actions per interaction (set by the IME from prefs).
    var shiftTapAction = KeyboardPrefs.SHIFT_ACTION_CAP_NEXT
    var shiftDoubleTapAction = KeyboardPrefs.SHIFT_ACTION_CAPS_LOCK
    var shiftHoldAction = KeyboardPrefs.SHIFT_ACTION_WORD_CASE

    internal var videoReady = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    internal var videoAllowed = true
        set(value) {
            if (!value) penumbra.clear()
            field = value
            syncVideo()
        }
    private var videoVisible = false
    private val updateVideo = Runnable {
        val src = keyboardTheme.keyboardVideo?.takeIf {
            videoAllowed && videoVisible && isShown && keyboardTheme.enabled && !keyboardTheme.adaptiveColorsEnabled
        }
        (parent as? VideoHost)?.display(this, src)
    }
    private fun syncVideo() {
        if (!isAttachedToWindow) return
        removeCallbacks(updateVideo)
        post(updateVideo)
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        if (!isVisible) cancelPanelMotion()
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) penumbra.clear()
        videoVisible = isVisible
        syncVideo()
    }

    var keyboardTheme: KeyboardTheme = KeyboardTheme.default()
        set(value) {
            if (value.keyEffect != KeyboardTheme.EFFECT_PENUMBRA_KEYS) penumbra.clear()
            field = value.splitPanels()
            syncVideo()
            mergedKeyStyleCache.clear()
            invalidate()
        }

    // Caches per-key merged styles for the current theme; merging allocates new
    // KeyStyle objects, which is too costly to repeat for every key on every frame.
    private val mergedKeyStyleCache = HashMap<String, KeyStyle>()

    private fun mergedKeyStyleFor(keyToken: String, rowToken: String?): KeyStyle =
        mergedKeyStyleCache.getOrPut(if (rowToken == null) keyToken else "$keyToken|$rowToken") {
            val rowStyle = rowToken?.let { keyboardTheme.perKeyStyles[it]?.mergedWith(keyboardTheme.globalKeyStyle) }
                ?: keyboardTheme.globalKeyStyle
            keyboardTheme.perKeyStyles[keyToken]?.mergedWith(rowStyle) ?: rowStyle
        }

    var themeEditorMode = false
        set(value) {
            field = value
            invalidate()
        }


    var selectedThemeToken: String? = null
        set(value) {
            field = value
            invalidate()
        }

    var themeSelectionListener: ((token: String, label: String) -> Unit)? = null

    var clipboardPanelOpen = false
        private set(value) {
            if (value != field) panelChanging(ThemeSection.CLIPBOARD, value)
            field = value
        }

    var notesPanelOpen = false
        private set(value) {
            if (value != field) panelChanging(ThemeSection.NOTES, value)
            field = value
        }

    private val notesItems = mutableListOf<NotesUiItem>()
    private val notesItemRects = mutableMapOf<String, RectF>()
    private val notesDeleteRects = mutableMapOf<String, RectF>()
    private val notesManageRect = RectF()
    private val notesNewRect = RectF()
    private var notesPanelScrollPx = 0f
    private var notesPanelLastTouchY = 0f
    private var notesPanelDownX = 0f
    private var notesPanelDownY = 0f
    private var notesPanelMoved = false

    var dictionaryPanelOpen = false
        private set(value) {
            if (value != field) panelChanging(ThemeSection.DICTIONARY, value)
            field = value
        }

    // Dictionary panel state. Entries are plain strings (UserPhraseStore), so the entry
    // text doubles as the row id in the hit-test maps.
    private val dictionaryItems = mutableListOf<String>()
    private val dictionaryItemRects = mutableMapOf<String, RectF>()
    private val dictionaryDeleteRects = mutableMapOf<String, RectF>()
    private val dictionaryManageRect = RectF()
    private val dictionaryAddRect = RectF()
    private var dictionaryPanelScrollPx = 0f
    private var dictionaryPanelLastTouchY = 0f
    private var dictionaryPanelDownX = 0f
    private var dictionaryPanelDownY = 0f
    private var dictionaryPanelMoved = false

    private val clipboardItems = mutableListOf<ClipboardUiItem>()
    // Toggles the clipboard panel between full history (white star) and pinned-only (gold
    // star). Pinning never reorders history itself; this is just a separate view of it.
    private var clipboardShowPinnedOnly = false
    private val clipboardStarToggleRect = RectF()
    private val toolbarClipboardRect = RectF()
    // When the clipboard pill shows a copied-text preview it splits into two tap
    // zones: the icon (opens the clipboard panel) and the preview (pastes it).
    private val clipboardIconRect = RectF()
    private val clipboardPreviewRect = RectF()
    private val toolbarSymbolModeRect = RectF()
    private val toolbarSymbolPageRect = RectF()
    private val toolbarSettingsRect = RectF()
    private val debugOverlayToggleRect = RectF()
    private val debugTouchesToggleRect = RectF()
    private val debugSpacePeriodToggleRect = RectF()
    private val debugInteractionLogToggleRect = RectF()
    private val toolbarCloseRect = RectF()
    private val actionBarButtonRects = linkedMapOf<Int, RectF>()
    private val clipboardItemRects = mutableMapOf<String, RectF>()
    private val clipboardDeleteRects = mutableMapOf<String, RectF>()
    private val clipboardPinRects = mutableMapOf<String, RectF>()
    private val scrollableSymbolPanelRects = mutableMapOf<Char, RectF>()
    private var scrollableSymbolPanelMoved = false
    private var clipboardPanelScrollPx = 0f
    private var clipboardPanelLastTouchY = 0f
    private var clipboardPanelDownX = 0f
    private var clipboardPanelDownY = 0f
    private var clipboardPanelMoved = false
    private var clipboardLongPressId: String? = null
    private var clipboardLongPressFired = false
    private val clipboardLongPressRunnable = Runnable {
        val id = clipboardLongPressId ?: return@Runnable
        if (clipboardPanelMoved) return@Runnable
        clipboardLongPressFired = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        toolbarListener?.onClipboardItemSaveAsNote(id)
        invalidate()
    }
    private val emojiBarRects = mutableMapOf<String, RectF>()
    private val terminalBarRects = mutableMapOf<String, RectF>()
    private val terminalPanelRects = mutableMapOf<String, RectF>()
    private val terminalChevronRect = RectF()
    private val terminalCtrlRect = RectF()
    private var terminalBarTopPx = 0f
    private var terminalPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.TERMINAL, value)
            field = value
        }
    private var calculatorPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.CALCULATOR, value)
            field = value
        }
    private var calculatorPressed: String? = null
    private val calculatorExpression = StringBuilder()
    private var calculatorCursor = 0
    private var calculatorOffsets = floatArrayOf(0f)
    private var calculatorOrigin = 0f
    private var calculatorScroll = 0f
    private var calculatorMaxScroll = 0f
    private var calculatorReveal = true
    private var calculatorTouchStart: Float? = null
    private var calculatorScrollStart = 0f
    private var calculatorPanning = false
    private var calculatorBlinkStart = 0L
    private var calculatorResult = ""
    private val calculatorButtonRects = mutableMapOf<String, RectF>()

    // Trackpad (caret navigation) panel state.
    private var trackpadPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.TRACKPAD, value)
            field = value
        }
    private var trackpadDragActive = false
    private var trackpadDragStartX = 0f
    private var trackpadDragStartY = 0f
    private var trackpadLastStepX = 0
    private var trackpadLastStepY = 0
    private var trackpadContext: CursorLensContext? = null
    private var trackpadPressedButton: String? = null
    private val trackpadButtonRects = linkedMapOf<String, RectF>()
    private val trackpadSurfaceRect = RectF()

    // Web Panel (URL syntax tokens) state. Opens only from a period long press, and only when
    // the user opted in via [webPanelPeriodHoldEnabled] — see [WebPanelPolicy]. It is a
    // dismissible utility overlay, not a keyboard mode: it never remaps the letter keys and
    // the ordinary layout returns on close.
    private var webPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.WEB, value)
            field = value
        }
    private val webPanelTokenRects = linkedMapOf<String, RectF>()
    private val webPanelControlRects = linkedMapOf<Char, RectF>()
    private var webPanelPressedToken: String? = null
    // The long press that opens the panel ends with the finger still down over what are now
    // panel buttons; that release must be swallowed or it would insert a token nobody aimed at.
    private var webPanelSwallowNextUp = false

    /**
     * True when the focused editor is a URL/URI field. Contextual metadata only: it never
     * opens the Web Panel on its own (the panel has exactly one trigger). Set by the IME on
     * each field focus.
     */
    var uriOrientedEditor = false

    // Writer (handwriting input) panel state.
    private var writerPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.WRITER, value)
            field = value
        }
    private val writerStrokes = mutableListOf<MutableList<HandwritingPoint>>()
    private var writerActiveStroke: MutableList<HandwritingPoint>? = null
    private var writerStrokeStartMs = 0L
    private val writerCandidates = mutableListOf<HandwritingPrediction>()
    private var writerLastCommittedText: String? = null
    private val writerButtonRects = linkedMapOf<String, RectF>()
    private val writerCandidateRects = linkedMapOf<Int, RectF>()
    private val writerCanvasRect = RectF()
    private val writerPath = Path()
    private val writerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val writerCommitRunnable = Runnable { commitWriterStrokes() }
    private val calculatorBlackHoleMessage = "Opening black hole..."
    private var terminalCtrlArmed = false
    private var terminalPanelScrollPx = 0f
    private var terminalPanelLastTouchY = 0f
    private var terminalPanelDownX = 0f
    private var terminalPanelDownY = 0f
    private var terminalPanelMoved = false
    private var terminalSymbolsPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.TERMINAL_SYMBOLS, value)
            field = value
        }
    private var terminalSymbolsLinuxTab = true
    private var terminalSymbolsScrollPx = 0f
    private var terminalSymbolGridScrollPx = 0f
    private var terminalSymbolsLastTouchY = 0f
    private var terminalSymbolsDownX = 0f
    private var terminalSymbolsDownY = 0f
    private var terminalSymbolsMoved = false
    private var terminalSymbolsDraggingGrid = false
    private val terminalScroller = OverScroller(context)
    private val terminalSymbolsListScroller = OverScroller(context)
    private val terminalSymbolsGridScroller = OverScroller(context)
    private val emojiScroller = OverScroller(context)
    private val clipboardScroller = OverScroller(context)
    private val notesScroller = OverScroller(context)
    private val dictionaryScroller = OverScroller(context)
    private val scrollableSymbolsPanelScroller = OverScroller(context)
    private var panelVelocityTracker: VelocityTracker? = null
    private var activeFlingTarget: String? = null
    private val panelFlingRunnable = object : Runnable {
        override fun run() {
            if (stepPanelFling()) postOnAnimation(this)
        }
    }
    private val terminalSymbolRects = mutableMapOf<String, RectF>()
    private val terminalPhraseRects = mutableMapOf<String, RectF>()
    private val terminalLinuxTabRect = RectF()
    private val terminalWindowsTabRect = RectF()
    private val terminalSymbolsCloseRect = RectF()
    private val emojiPanelRects = mutableMapOf<String, RectF>()
    private val emojiPanelControlRects = mutableMapOf<Char, RectF>()
    private val emojiChevronRect = RectF()
    private var emojiBarTopPx = 0f
    private val emojiEditor = EmojiEditor()
    private val emojiQuery get() = emojiEditor.text
    private var queryShift = false
    private var queryPressed: String? = null
    private var queryOrigin = 0f
    private var queryBlinkStart = 0L
    private val queryPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun queryIndex(x: Float): Int = (0..emojiQuery.length).minByOrNull {
        kotlin.math.abs(queryOrigin + queryPaint.measureText(emojiQuery, 0, it) - x)
    } ?: 0
    private var editingEmojiQuery = false
    private val emojiSearchTargets = mutableMapOf<String, RectF>()
    private val emojiSearchIndex by lazy {
        context.assets.open("emoji_search.txt").bufferedReader().useLines { lines -> lines.map { it.split('\t', limit = 2) }.toList() }
    }
    private var filteredEmojiLines = emptyList<SymbolLine>()
    private fun visibleEmojiLines() = if (emojiQuery.isBlank()) emojiLines else filteredEmojiLines
    private fun updateEmojiQuery() {
        val words = emojiQuery.lowercase().trim().split(' ').filter { it.isNotEmpty() }
        filteredEmojiLines = if (words.isEmpty()) emptyList() else emojiSearchIndex.filter { entry -> words.all { it in entry[1] } }.map { it[0] }.chunked(6).mapIndexed { i, keys -> SymbolLine(null, keys, i * 52, 52) }
        emojiPanelScrollPx = 0f
        emojiScroller.forceFinished(true)
        invalidate()
    }
    private var emojiPanelOpen = false
        set(value) {
            if (value != field) panelChanging(ThemeSection.EMOJI, value)
            if (!value && field) {
                editingEmojiQuery = false
                queryPressed = null
                queryShift = false
                emojiEditor.clear()
                emojiSearchTargets.clear()
                emojiPanelControlRects.clear()
                emojiPanelRects.clear()
                emojiPanelScrollPx = 0f
                emojiScroller.forceFinished(true)
                clearEmojiVariantState()
            }
            field = value
        }
    private var emojiPanelScrollPx = 0f
    private var emojiLastTouchY = 0f
    private var emojiDownX = 0f
    private var emojiDownY = 0f
    private var emojiPressed: String? = null
    private var emojiPanelDragging = false
    private var emojiPanelMoved = false
    private var emojiVariantBase: String? = null
    private var emojiVariantOptions: List<String> = emptyList()
    private var emojiVariantSelectedIndex = 0
    private val emojiVariantChoiceRects = mutableListOf<RectF>()
    private val allEmojiItems: List<String> by lazy { loadEmojiItems() }
    private val emojiVariantGroups: Map<String, List<String>> by lazy { loadEmojiVariantGroups() }
    private val emojiVariantRunnable = Runnable {
        val base = emojiPressed ?: return@Runnable
        val options = emojiVariantGroups[base].orEmpty()
        if (options.size <= 1 || emojiPanelMoved) return@Runnable
        emojiVariantBase = base
        emojiVariantOptions = options
        emojiVariantSelectedIndex = options.indexOf(base).takeIf { it >= 0 } ?: 0
        parent?.requestDisallowInterceptTouchEvent(true)
        invalidate()
    }

    private val keyBounds = mutableMapOf<Char, RectF>()
    private val gesturePoints = mutableListOf<GesturePoint>()
    private val gestureVisits = mutableListOf<LetterVisit>()
    private val keyPointers = KeyPointerRouter()
    private var regularKeyContact = false
    private var swipeIntent: SwipeIntent? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var gestureStartClockMs = 0L
    private var gestureLastPointX = 0f
    private var gestureLastPointY = 0f
    private var gestureTrailLengthPx = 0f
    private var boardSwipeDownX = 0f
    private var boardSwipeDownY = 0f
    private var boardSwipeDownTime = 0L
    private var gestureCurrentLetter: Char? = null
    private var gestureCurrentLetterStartMs = 0L
    private val symbolLabels = mutableMapOf<Char, String>()
    private val symbolOutputs = mutableMapOf<Char, Char>()
    private var pressedKey: Char? = null
    private var spacebarDownSection: Int = SPACE_SECTION_LEFT
    private var keyCommittedOnDown = false
    private var lastShiftTapMs = 0L
    private var lastDeleteTapMs = 0L
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var repeatingDelete = false
    private var deleteRepeatFired = false
    private val deleteRepeatRunnable = object : Runnable {
        override fun run() {
            if (!repeatingDelete || pressedKey != KEY_BACKSPACE) return
            deleteRepeatFired = true
            val registered = keyListener?.onRepeatedKey(KEY_BACKSPACE) == true
            logInteraction(cursorDragStartX, cursorDragStartY, KEY_BACKSPACE, KEY_BACKSPACE, registered, source = "repeat")
            repeatHandler.postDelayed(this, DELETE_REPEAT_INTERVAL_MS)
        }
    }
    private val enterLongPressRunnable = Runnable {
        if (pressedKey != KEY_ENTER) return@Runnable
        val output = when (enterLongPressBehavior) {
            KeyboardPrefs.ENTER_LONG_PRESS_NEWLINE -> KEY_NEWLINE
            KeyboardPrefs.ENTER_LONG_PRESS_SEND -> KEY_ENTER
            else -> null
        } ?: return@Runnable
        longPressFired = true
        keyListener?.onKey(output)
        invalidate()
    }
    private var longPressFired = false
    private var settingsSpacebarHoldArmed = false
    private var cursorSpacebarHoldArmed = false
    private var micSpacebarHoldArmed = false
    private var longPressKey: Char? = null
    private var longPressAlternates: List<Char> = emptyList()
    private var longPressSelectedIndex = 0
    private val longPressChoiceRects = mutableListOf<RectF>()
    private val longPressRunnable = Runnable {
        val key = pressedKey ?: return@Runnable
        if (key == ' ' && spacebarDownSection == SPACE_SECTION_LEFT && settingsSpacebarHoldEnabled && !themeEditorMode && !calibrationMode) {
            longPressFired = true
            settingsSpacebarHoldArmed = true
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            toolbarListener?.onSettingsRequested()
            invalidate()
            return@Runnable
        }
        if (key == ' ' && spacebarDownSection == SPACE_SECTION_RIGHT && speechToTextSpacebarSectionEnabled && !themeEditorMode && !calibrationMode) {
            longPressFired = true
            micSpacebarHoldArmed = true
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            toolbarListener?.onActionBarButton(KeyboardPrefs.ACTION_SPEECH_TO_TEXT)
            invalidate()
            return@Runnable
        }
        if (key == ' ' && spacebarDownSection == SPACE_SECTION_MIDDLE && cursorLensEnabled && !themeEditorMode && !calibrationMode) {
            Log.d("EvoKBCursorLens", "middle space long-press fired; starting cursor lens")
            startCursorLens(cursorDragStartX, cursorDragStartY, haptic = true)
            longPressFired = true
            return@Runnable
        }
        if (key == KEY_SYM && symbolKeyEmojiLongPressEnabled && !symbolMode && !themeEditorMode && !calibrationMode) {
            longPressFired = true
            handleActionBarButton(KeyboardPrefs.ACTION_EMOJI)
            invalidate()
            return@Runnable
        }
        if (key == KEY_TERMINAL_CTRL && terminalSymbolsKeyEnabled && !themeEditorMode && !calibrationMode) {
            longPressFired = true
            terminalCtrlArmed = false
            terminalSymbolsPanelOpen = true
            terminalPanelOpen = false
            clipboardPanelOpen = false
            notesPanelOpen = false
            dictionaryPanelOpen = false
            emojiPanelOpen = false
            calculatorPanelOpen = false
            trackpadPanelOpen = false
            webPanelOpen = false
            terminalSymbolsScrollPx = 0f
            terminalSymbolGridScrollPx = 0f
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            invalidate()
            return@Runnable
        }
        if (webPanelLongPressCandidate(key)) {
            // The period long press is the Web Panel's only entry point, and only while the
            // user has opted in. It then supersedes the key's "…" alternate popup on the
            // letters layer; with the toggle off, and on the number pad, that popup is kept.
            longPressFired = true
            webPanelSwallowNextUp = true
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            openWebPanel()
            return@Runnable
        }
        val holdSymbol = holdSymbolForLetter(key)
        val alternates = if (holdSymbol != null) listOf(holdSymbol) else longPressAlternatesForKey(key)
        if (alternates.isEmpty()) return@Runnable
        longPressFired = true
        longPressKey = key
        longPressAlternates = alternates
        longPressSelectedIndex = 0
        invalidate()
    }

    private val evokbSymbolsTypeface: Typeface by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { Typeface.createFromAsset(context.assets, "fonts/evokb_symbols.ttf") }
            .getOrElse { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    }
    private val evokbSymbolsRegularTypeface: Typeface by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { Typeface.createFromAsset(context.assets, "fonts/evokb_symbols_regular.ttf") }
            .getOrElse { evokbSymbolsTypeface }
    }
    private val keyboardBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFEFF1F5") }
    private val backgroundImagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val backgroundOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cachedBackgroundImageUri: String? = null
    private var cachedBackgroundImageBitmap: Bitmap? = null
    private var cachedBackgroundImageBlur = -1
    private var cachedBlurredBackgroundBitmap: Bitmap? = null
    // View-sized bitmap with scale/offset/blur/overlay baked in, so each frame
    // blits 1:1 instead of re-scaling the (up to 2x) source bitmap.
    private var cachedComposedBackgroundBitmap: Bitmap? = null
    private var cachedComposedBackgroundKey: String? = null
    private val keyNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val keyPressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE3E9F4") }
    private val keySpecialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFF8F9FB") }
    private val keyEnterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF07142F") }
    private val keyHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE0ECFF") }
    // Reused across frames: allocated once, recolored per draw (draw paths must not allocate).
    private val panelDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val themeSelectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Must be visually distinct from user-selected theme border colors. A normal
        // key border can legitimately be cyan/blue, so selection uses a translucent
        // warm overlay instead of another cyan stroke.
        color = Color.parseColor("#66FFD166")
        style = Paint.Style.FILL
    }
    private val themeSelectionOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFD166")
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val toolbarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE1E4EA") }
    private val toolbarButtonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFF7F8FB") }
    private val toolbarActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD9E5FF") }
    private val clipboardPanelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFEFF1F5") }
    private val clipboardRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val clipboardPinnedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFFF8E5") }
    private val adaptivePanelRowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipboardActionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF59606B") }
    private val debugVisualCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAFFFFFF")
        style = Paint.Style.FILL
    }
    private val debugLearnedCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFD166")
        style = Paint.Style.FILL
    }
    private val debugLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFD166")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val debugTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFD166")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val debugBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CC10182D") }
    private val debugBannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.LEFT
        typeface = Typeface.MONOSPACE
    }
    private val longPressPopupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F51E2430") }
    private val longPressPopupSelectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF7DD3FC") }
    private val longPressPopupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val cursorLensDefaultFill = Color.parseColor("#F61A2030")
    private val cursorLensDefaultAccent = Color.parseColor("#FF7DD3FC")
    private val cursorLensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cursorLensDefaultFill }
    private val cursorLensAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cursorLensDefaultAccent }
    private val gestureTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AA7DD3FC")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5f * resources.displayMetrics.density
    }
    private val gestureTrailPath = Path()
    private val cursorLensTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private var cursorDragActive = false
    private var cursorDragStartX = 0f
    private var cursorDragStartY = 0f
    private var cursorDragLastStep = 0
    private var cursorLensContext: CursorLensContext? = null
    private var cursorLensAnchorX = 0f
    private var cursorLensAnchorY = 0f
    private val heatmapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(50, 255, 100, 0)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF15161A")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    // Panels and scrolling text use textPaint. Their alignment, font metrics and glow
    // must not become the starting state of the next key grid.
    private val keyLabelPaint = Paint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD }
    // Scratch objects reused by the per-key draw loop; onDraw runs at animation
    // rates, so per-key Paint/RectF allocations cause GC churn and frame drops.
    private val scratchBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val scratchBorderRect = RectF()
    private val scratchRowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratchKeyFillPaint = Paint()
    private val scratchVisualRect = RectF()
    private val animationTickRunnable = Runnable { invalidateForAnimation() }

    // Static-scene cache used while only the scrolling text row animates.
    private var sceneCacheBitmap: Bitmap? = null
    private var sceneCacheCanvas: Canvas? = null
    private var sceneCacheDirty = true
    private val viewBitmapDst = Rect()
    private val cornerRadius: Float
        get() = 9f * resources.displayMetrics.density
    private val gap: Float
        get() = 3.5f * resources.displayMetrics.density
    private var lastDebugMessage: String? = null
    private val interactionLogEntries = ArrayDeque<String>()
    private var lastInteractionKeyCenter: PointF? = null

    private data class TouchDot(val x: Float, val y: Float, val label: String, val startMs: Long)
    private val touchDots = mutableListOf<TouchDot>()
    private data class HorrorRipple(val key: Char, val x: Float, val y: Float, val startMs: Long, val seed: Int)
    private data class HorrorTextEffect(val red: Float, val dim: Float, val drop: Float)
    private data class SignalLossTextEffect(val intensity: Float, val jitter: Float, val slice: Float)
    private val horrorRipples = mutableListOf<HorrorRipple>()

    fun setBottomSafeInsetPx(insetPx: Int) {
        val safeInset = insetPx.coerceAtLeast(0)
        if (bottomSafeInsetPx == safeInset) return
        bottomSafeInsetPx = safeInset
        requestLayout()
        invalidate()
    }

    private fun requestKeyboardRelayoutAfterModeChange() {
        requestLayout()
        parent?.requestLayout()
        post {
            requestLayout()
            parent?.requestLayout()
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
        }
    }

    fun setClipboardItems(items: List<ClipboardUiItem>) {
        clipboardItems.clear()
        clipboardItems.addAll(items)
        invalidate()
    }

    fun openClipboardPanel() {
        clipboardPanelOpen = true
        clipboardShowPinnedOnly = false
        notesPanelOpen = false
        dictionaryPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelRects.clear()
        emojiPanelOpen = false
        trackpadPanelOpen = false
        webPanelOpen = false
        closeWriterPanel(invalidateView = false)
        clipboardPanelScrollPx = clipboardPanelScrollPx.coerceIn(0f, clipboardPanelMaxScrollPx())
        invalidate()
    }

    fun closeClipboardPanel() {
        clipboardPanelOpen = false
        clipboardPanelMoved = false
        invalidate()
    }

    fun setNotesItems(items: List<NotesUiItem>) {
        notesItems.clear()
        notesItems.addAll(items)
        notesPanelScrollPx = notesPanelScrollPx.coerceIn(0f, notesPanelMaxScrollPx())
        invalidate()
    }

    fun openNotesPanel() {
        notesPanelOpen = true
        dictionaryPanelOpen = false
        clipboardPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelRects.clear()
        emojiPanelOpen = false
        calculatorPanelOpen = false
        trackpadPanelOpen = false
        webPanelOpen = false
        closeWriterPanel(invalidateView = false)
        notesPanelScrollPx = notesPanelScrollPx.coerceIn(0f, notesPanelMaxScrollPx())
        invalidate()
    }

    fun closeNotesPanel() {
        notesPanelOpen = false
        notesPanelMoved = false
        invalidate()
    }

    fun setDictionaryItems(items: List<String>) {
        dictionaryItems.clear()
        dictionaryItems.addAll(items)
        dictionaryPanelScrollPx = dictionaryPanelScrollPx.coerceIn(0f, dictionaryPanelMaxScrollPx())
        invalidate()
    }

    /** Opens the dictionary panel over the keys, mirroring the notes panel takeover. */
    fun openDictionaryPanel() {
        dictionaryPanelOpen = true
        notesPanelOpen = false
        clipboardPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelRects.clear()
        emojiPanelOpen = false
        calculatorPanelOpen = false
        trackpadPanelOpen = false
        webPanelOpen = false
        closeWriterPanel(invalidateView = false)
        dictionaryPanelScrollPx = dictionaryPanelScrollPx.coerceIn(0f, dictionaryPanelMaxScrollPx())
        invalidate()
    }

    fun closeDictionaryPanel() {
        dictionaryPanelOpen = false
        dictionaryPanelMoved = false
        invalidate()
    }

    fun openCalculatorPanel() {
        calculatorTouchStart = null
        calculatorReveal = true
        calculatorPanelOpen = true
        clipboardPanelOpen = false
        notesPanelOpen = false
        dictionaryPanelOpen = false
        emojiPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        trackpadPanelOpen = false
        webPanelOpen = false
        closeWriterPanel(invalidateView = false)
        invalidate()
    }

    private fun closeCalculatorPanel() {
        calculatorPanelOpen = false
        invalidate()
    }

    fun openWriterPanel() {
        writerPanelOpen = true
        calculatorPanelOpen = false
        clipboardPanelOpen = false
        notesPanelOpen = false
        dictionaryPanelOpen = false
        emojiPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        trackpadPanelOpen = false
        webPanelOpen = false
        clearWriterInk()
        writerCandidates.clear()
        writerLastCommittedText = null
        // Warm off-thread; swallow failures — recognition just warms lazily instead.
        Thread { runCatching { HandwritingStore.warmCache(context) } }.start()
        invalidate()
    }

    fun closeWriterPanel(invalidateView: Boolean = true) {
        writerPanelOpen = false
        removeCallbacks(writerCommitRunnable)
        clearWriterInk()
        writerCandidates.clear()
        writerLastCommittedText = null
        if (invalidateView) invalidate()
    }

    private fun clearWriterInk() {
        writerStrokes.clear()
        writerActiveStroke = null
    }

    fun openTrackpadPanel() {
        trackpadPanelOpen = true
        clipboardPanelOpen = false
        notesPanelOpen = false
        dictionaryPanelOpen = false
        emojiPanelOpen = false
        calculatorPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelRects.clear()
        webPanelOpen = false
        closeWriterPanel(invalidateView = false)
        trackpadDragActive = false
        trackpadPressedButton = null
        trackpadContext = cursorControlListener?.onCursorLensRequested()
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    fun closeTrackpadPanel() {
        trackpadPanelOpen = false
        trackpadDragActive = false
        trackpadPressedButton = null
        trackpadContext = null
        invalidate()
    }

    /**
     * Opens the Web Panel over the keys, mirroring the other full-panel takeovers. The only
     * caller is the opted-in period long press (see [webPanelLongPressCandidate]) — nothing
     * about the focused editor may open it, so there is no auto-open path to this function.
     */
    fun openWebPanel() {
        webPanelOpen = true
        clipboardPanelOpen = false
        notesPanelOpen = false
        dictionaryPanelOpen = false
        emojiPanelOpen = false
        calculatorPanelOpen = false
        terminalPanelOpen = false
        terminalSymbolsPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelRects.clear()
        trackpadPanelOpen = false
        closeWriterPanel(invalidateView = false)
        webPanelPressedToken = null
        invalidate()
    }

    /** Closes the Web Panel and returns to the ordinary keyboard. */
    fun closeWebPanel() {
        webPanelOpen = false
        webPanelPressedToken = null
        webPanelSwallowNextUp = false
        invalidate()
    }

    /** True when a long press on [key] should open the Web Panel instead of a hold popup. */
    private fun webPanelLongPressCandidate(key: Char?): Boolean =
        WebPanelPolicy.shouldOpenOnLongPress(
            longPressedKey = key,
            periodHoldEnabled = webPanelPeriodHoldEnabled,
            uriOrientedEditor = uriOrientedEditor,
            symbolMode = symbolMode,
            numberPadMode = numberPadMode,
            restrictedMode = themeEditorMode || calibrationMode || layoutBlockEditorMode || actionPreviewMode
        )

    private fun handleWebPanelDown(x: Float, y: Float) {
        // The press that opened the panel is still down; it owns this gesture, so no button
        // may arm or highlight under it.
        if (webPanelSwallowNextUp) return
        webPanelPressedToken = webPanelTokenRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        if (webPanelPressedToken == null) {
            val controlKey = webPanelControlRects.entries.firstOrNull { it.value.contains(x, y) }?.key
            armPanelBackspaceRepeat(controlKey)
            armPanelEnterLongPress(controlKey)
        }
        invalidate()
    }

    private fun handleWebPanelUp(x: Float, y: Float) {
        // Release of the period long press that opened the panel: the finger is still over
        // what are now panel buttons, so it must not also insert a token.
        val repeatFired = stopDeleteRepeat()
        webPanelPressedToken = null
        if (webPanelSwallowNextUp) {
            webPanelSwallowNextUp = false
            return
        }
        if (toolbarCloseRect.contains(x, y)) {
            closeWebPanel()
            return
        }
        val controlKey = webPanelControlRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        if (controlKey != null) {
            // Same routing as every other panel ⌫/↵: through fireKey, so double-tap
            // delete-word, hold-to-repeat release suppression, and the Enter behavior pref
            // all behave exactly like the main keyboard keys.
            val skippedSingleBackspace = PanelKeyDispatch.shouldSuppressTapAfterRepeat(controlKey, repeatFired)
            val skippedSingleEnter = PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(controlKey, longPressFired)
            when (controlKey) {
                KEY_SYM -> closeWebPanel()
                KEY_BACKSPACE -> if (!skippedSingleBackspace) fireKey(KEY_BACKSPACE)
                KEY_ENTER -> if (!skippedSingleEnter) fireKey(KEY_ENTER)
                ' ' -> fireKey(' ')
            }
            return
        }
        // Tokens commit as literal strings through the IME's string-commit path, so they
        // land on the live InputConnection (and any open composer). The panel stays open —
        // building a URL takes several tokens.
        webPanelTokenRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
            keyListener?.onTextToken(it.key)
        }
    }

    private fun handleTrackpadDown(x: Float, y: Float) {
        trackpadPressedButton = trackpadButtonRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        trackpadDragActive = trackpadPressedButton == null && trackpadSurfaceRect.contains(x, y)
        if (trackpadDragActive) {
            trackpadDragStartX = x
            trackpadDragStartY = y
            trackpadLastStepX = 0
            trackpadLastStepY = 0
            parent?.requestDisallowInterceptTouchEvent(true)
        }
    }

    private fun handleTrackpadMove(x: Float, y: Float) {
        if (!trackpadDragActive) return
        val density = resources.displayMetrics.density
        // Same horizontal stepping as the spacebar cursor drag; vertical uses a coarser
        // line-height step so diagonal drags stay predictable.
        val stepX = ((x - trackpadDragStartX) / (cursorDragStepDp * density).coerceAtLeast(1f)).toInt()
        val stepY = ((y - trackpadDragStartY) / (TRACKPAD_LINE_STEP_DP * density).coerceAtLeast(1f)).toInt()
        val deltaChars = stepX - trackpadLastStepX
        val deltaLines = stepY - trackpadLastStepY
        if (deltaChars != 0) {
            trackpadContext = cursorControlListener?.onCursorDrag(deltaChars) ?: trackpadContext
            trackpadLastStepX = stepX
        }
        if (deltaLines != 0) {
            trackpadContext = cursorControlListener?.onCursorLineMove(deltaLines) ?: trackpadContext
            trackpadLastStepY = stepY
        }
        if (deltaChars != 0 || deltaLines != 0) invalidate()
    }

    private fun handleTrackpadUp(x: Float, y: Float) {
        val pressed = trackpadPressedButton
        trackpadPressedButton = null
        if (trackpadDragActive) {
            trackpadDragActive = false
            parent?.requestDisallowInterceptTouchEvent(false)
            return
        }
        if (pressed != null && trackpadButtonRects[pressed]?.contains(x, y) == true) {
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            when (pressed) {
                "Close" -> closeTrackpadPanel()
                "Home" -> trackpadContext = cursorControlListener?.onCursorEdge(home = true) ?: trackpadContext
                "End" -> trackpadContext = cursorControlListener?.onCursorEdge(home = false) ?: trackpadContext
            }
        }
    }


    private fun symbolModeLabel(): String = if (symbolMode) "ABC" else "◇"

    private fun beginPanelDrag(event: MotionEvent, scroller: OverScroller) {
        scroller.forceFinished(true)
        activeFlingTarget = null
        removeCallbacks(panelFlingRunnable)
        panelVelocityTracker?.recycle()
        panelVelocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
    }

    private fun trackPanelDrag(event: MotionEvent) {
        panelVelocityTracker?.addMovement(event)
    }

    private fun endPanelDrag(target: String, maxScroll: Float) {
        val tracker = panelVelocityTracker ?: return
        tracker.computeCurrentVelocity(1000)
        val velocityY = tracker.yVelocity
        tracker.recycle()
        panelVelocityTracker = null
        if (kotlin.math.abs(velocityY) < 550f || maxScroll <= 0f) return
        val startY = when (target) {
            "terminal" -> terminalPanelScrollPx
            "terminal_symbols_list" -> terminalSymbolsScrollPx
            "terminal_symbols_grid" -> terminalSymbolGridScrollPx
            "emoji" -> emojiPanelScrollPx
            "clipboard" -> clipboardPanelScrollPx
            "notes" -> notesPanelScrollPx
            "dictionary" -> dictionaryPanelScrollPx
            "symbols_panel" -> symbolScrollOffsetPx
            else -> return
        }.toInt()
        val scroller = when (target) {
            "terminal" -> terminalScroller
            "terminal_symbols_list" -> terminalSymbolsListScroller
            "terminal_symbols_grid" -> terminalSymbolsGridScroller
            "emoji" -> emojiScroller
            "clipboard" -> clipboardScroller
            "notes" -> notesScroller
            "dictionary" -> dictionaryScroller
            "symbols_panel" -> scrollableSymbolsPanelScroller
            else -> return
        }
        activeFlingTarget = target
        scroller.fling(0, startY, 0, (-velocityY).toInt(), 0, 0, 0, maxScroll.toInt())
        postOnAnimation(panelFlingRunnable)
    }

    private fun stepPanelFling(): Boolean {
        val target = activeFlingTarget ?: return false
        val scroller = when (target) {
            "terminal" -> terminalScroller
            "terminal_symbols_list" -> terminalSymbolsListScroller
            "terminal_symbols_grid" -> terminalSymbolsGridScroller
            "emoji" -> emojiScroller
            "clipboard" -> clipboardScroller
            "notes" -> notesScroller
            "dictionary" -> dictionaryScroller
            "symbols_panel" -> scrollableSymbolsPanelScroller
            else -> return false
        }
        if (!scroller.computeScrollOffset()) return false
        val y = scroller.currY.toFloat()
        when (target) {
            "terminal" -> terminalPanelScrollPx = y.coerceIn(0f, terminalPanelMaxScrollPx())
            "terminal_symbols_list" -> terminalSymbolsScrollPx = y.coerceIn(0f, terminalSymbolsMaxScrollPx())
            "terminal_symbols_grid" -> terminalSymbolGridScrollPx = y.coerceIn(0f, terminalSymbolGridMaxScrollPx())
            "emoji" -> emojiPanelScrollPx = y.coerceIn(0f, emojiPanelMaxScrollPx())
            "clipboard" -> clipboardPanelScrollPx = y.coerceIn(0f, clipboardPanelMaxScrollPx())
            "notes" -> notesPanelScrollPx = y.coerceIn(0f, notesPanelMaxScrollPx())
            "dictionary" -> dictionaryPanelScrollPx = y.coerceIn(0f, dictionaryPanelMaxScrollPx())
            "symbols_panel" -> symbolScrollOffsetPx = y.coerceIn(0f, scrollableSymbolsPanelMaxScrollPx(resources.displayMetrics.density))
        }
        invalidate()
        return !scroller.isFinished
    }

    private fun isKeyboardSymbolLabel(label: String): Boolean {
        if (label.isBlank()) return false
        if (label == "ABC" || label == "Ctrl" || label == "Ctrl*" || label == "$>" || label == "Set" || label == "Mic") return false
        val codePoints = label.codePoints().toArray()
        if (codePoints.isEmpty()) return false
        return codePoints.any { cp ->
            !Character.isLetterOrDigit(cp) || cp in 0x2190..0x2BFF || cp in 0x2300..0x23FF || cp in 0x25A0..0x27BF
        }
    }

    private fun resolveKeyboardSymbolTypeface(label: String, fallback: Typeface): Typeface {
        if (!isKeyboardSymbolLabel(label)) return fallback
        val codePoints = label.codePoints().toArray()
        return if (codePoints.any { it in 0x2190..0x21FF }) evokbSymbolsRegularTypeface else evokbSymbolsTypeface
    }

    private fun resolveSymbolTypeface(label: String, style: KeyStyle): Typeface =
        resolveKeyboardSymbolTypeface(label, style.resolveTypeface(Typeface.DEFAULT_BOLD))
    private fun symbolPageLabel(): String = if (scrollableSymbolsEnabled) "⇆" else if (symbolMode && symPage == 1) "1st" else "2nd"
    private fun symbolCode(row: Int, index: Int): Char = (SYMBOL_KEY_BASE + row * 32 + index).toChar()

    fun dismissEmojiSearch() {
        if (emojiPanelOpen) { emojiPanelOpen = false; invalidate() }
    }

    fun resetToLetters() {
        cancelPanelMotion()
        val hadPanelOpen = terminalPanelOpen || terminalSymbolsPanelOpen || emojiPanelOpen ||
            calculatorPanelOpen || clipboardPanelOpen || notesPanelOpen || dictionaryPanelOpen ||
            writerPanelOpen || trackpadPanelOpen || webPanelOpen
        closeWriterPanel(invalidateView = false)
        webPanelOpen = false
        webPanelPressedToken = null
        webPanelSwallowNextUp = false
        trackpadPanelOpen = false
        trackpadDragActive = false
        trackpadContext = null
        terminalPanelOpen = false
        terminalPanelRects.clear()
        terminalSymbolsPanelOpen = false
        terminalSymbolRects.clear()
        terminalPhraseRects.clear()
        emojiPanelOpen = false
        calculatorPanelOpen = false
        clipboardPanelOpen = false
        clipboardPanelMoved = false
        notesPanelOpen = false
        notesPanelMoved = false
        dictionaryPanelOpen = false
        dictionaryPanelMoved = false
        terminalCtrlArmed = false
        if (!symbolMode && !numberPadMode && !hadPanelOpen) return
        symbolMode = false
        numberPadMode = false
        isShifted = false
        isCapsLocked = false
        lastShiftTapMs = 0L
        symPage = 0
        symbolScrollOffsetPx = 0f
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestKeyboardRelayoutAfterModeChange()
        invalidate()
    }

    /** Raw (un-scaled) main keyboard block height. */
    private fun mainKeyboardHeightPxRaw(): Float {
        val density = resources.displayMetrics.density
        val baseHeight = keyboardHeightDp * density
        // Letter height and row gap are independent visual controls. If their requested
        // combined height needs more room than the current keyboard block, grow the block
        // instead of silently clamping the effect away.
        val requestedHeight = (keyVisualHeightDp + keyRowGapDp) * 4f * density
        return maxOf(baseHeight, requestedHeight)
    }
    private fun mainKeyboardHeightPx(): Float = mainKeyboardHeightPxRaw() * landscapeHeightScale()

    /** Raw (un-scaled) total height of every enabled block: main keyboard + optional bars. */
    private fun rawStackedHeightPx(): Float {
        val density = resources.displayMetrics.density
        return mainKeyboardHeightPxRaw() +
            (if (effectiveNumberRowVisible()) 44f * density else 0f) +
            (if (effectiveArrowRowVisible()) 54f * density else 0f) +
            (if (debugMode) 42f * density else 0f) +
            (if (suggestionBarEnabled) 42f * density else 0f) +
            (if (showToolbar) 42f * density else 0f) +
            (if (showEmojiBar) 48f * density else 0f) +
            (if (showTerminalBar) 48f * density else 0f) +
            (if (showScrollingTextRow) 38f * density else 0f)
    }

    /**
     * In landscape with half-screen mode on (default), shrink the whole keyboard so its
     * total height fits within [LANDSCAPE_HALF_FRACTION] of the screen, keeping the input
     * field visible above it. Returns 1f (no scaling) in portrait or full-screen mode.
     * In Side Dock mode the half-screen cap is replaced by [sideDockScale], which fills
     * the tall panel instead of shrinking away from it.
     */
    private fun landscapeHeightScale(): Float {
        if (sideDockActive) return sideDockScale
        if (landscapeFullScreen) return 1f
        val metrics = resources.displayMetrics
        if (metrics.widthPixels <= metrics.heightPixels) return 1f // portrait
        val rawTotal = rawStackedHeightPx()
        val cap = metrics.heightPixels * LANDSCAPE_HALF_FRACTION
        return if (rawTotal > cap && rawTotal > 0f) cap / rawTotal else 1f
    }

    /** Landscape detection robust for an IME: prefer display metrics (whole-screen w vs h, the
     *  same signal [landscapeHeightScale] uses) and OR-in Configuration.orientation as a fallback,
     *  since an IME can inherit a stale/portrait Configuration from an orientation-locked host. */
    private fun isLandscapeOrientation(): Boolean {
        val dm = resources.displayMetrics
        return dm.widthPixels > dm.heightPixels ||
            resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    }

    private fun transientSymbolNumberRow(): Boolean = symbolMode && !scrollableSymbolsEnabled && !showNumberRow
    // The Number Pad already carries its own digits, so the standalone number row is
    // hidden while it is active to avoid a redundant duplicate row.
    private fun effectiveNumberRowVisible(): Boolean = !numberPadMode && (showNumberRow || transientSymbolNumberRow())
    /**
     * Whether the optional arrow row is actually laid out/drawn. Honors the saved
     * [showArrowRow] preference, but suppresses the row in *standard* landscape (real
     * landscape orientation with the Side Dock inactive) so the keyboard is less
     * vertically squished; the row returns automatically in portrait. Side Dock
     * landscape modes ([sideDockActive]) keep the row per the saved preference.
     * Orientation comes from [isLandscapeOrientation], which OR-ins Configuration to
     * survive the stale portrait display metrics an IME can inherit on the Pixel Fold.
     */
    private fun effectiveArrowRowVisible(): Boolean =
        ArrowRowPolicy.isVisible(showArrowRow, isLandscapeOrientation(), sideDockActive)
    private fun numberRowHeightPx(): Float = (if (effectiveNumberRowVisible()) 44f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun arrowRowHeightPx(): Float = (if (effectiveArrowRowVisible()) 54f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun debugOptionsHeightPx(): Float = (if (debugMode) 42f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun suggestionBarHeightPx(): Float = (if (suggestionBarEnabled) 42f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun toolbarHeightPx(): Float = (if (showToolbar) 42f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun emojiBarHeightPx(): Float = (if (showEmojiBar) 48f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun terminalBarHeightPx(): Float = (if (showTerminalBar) 48f * resources.displayMetrics.density else 0f) * landscapeHeightScale()
    private fun scrollingTextRowHeightPx(): Float = (if (showScrollingTextRow) 38f * resources.displayMetrics.density else 0f) * landscapeHeightScale()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (sideDockActive && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            // Side Dock: the host offers the full panel height; scale the row stack to
            // fill it (bounded so keys neither vanish nor become billboards) instead of
            // applying the landscape half-screen cap.
            val offeredH = MeasureSpec.getSize(heightMeasureSpec)
            val raw = rawStackedHeightPx()
            // Fill the whole panel: scale the complete row stack to exactly the height
            // left after the handle strip and bottom inset. Only the lower bound is kept
            // (keys stay tappable on the folded screen); the old 1.35 upper cap left the
            // black bottom gap and is gone. The measured height is the full offered height.
            val avail = (offeredH - bottomSafeInsetPx - dockHandleHeightPx()).coerceAtLeast(1f)
            sideDockScale = if (raw > 0f) (avail / raw).coerceAtLeast(MIN_SIDE_DOCK_SCALE) else 1f
            setMeasuredDimension(w, offeredH)
            return
        }
        // Lego-block sizing: the main QWERTY keyboard is one block. Optional bars
        // stack above/below it as their own blocks and never shrink/stretch QWERTY.
        val desiredH = (mainKeyboardHeightPx() + numberRowHeightPx() + arrowRowHeightPx() + debugOptionsHeightPx() + suggestionBarHeightPx() + toolbarHeightPx() + emojiBarHeightPx() + terminalBarHeightPx() + scrollingTextRowHeightPx() + 0.5f).toInt() + bottomSafeInsetPx
        val h = when (MeasureSpec.getMode(heightMeasureSpec)) {
            // IME containers can offer a very tall exact height. EvoKB should keep
            // a keyboard-sized surface instead of scaling into billboard mode.
            MeasureSpec.EXACTLY -> minOf(desiredH, MeasureSpec.getSize(heightMeasureSpec))
            MeasureSpec.AT_MOST -> minOf(desiredH, MeasureSpec.getSize(heightMeasureSpec))
            else -> desiredH
        }
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildKeyBounds(w.toFloat(), h.toFloat())
    }

    private fun buildKeyBounds(w: Float, h: Float) {
        keyBounds.clear()
        symbolLabels.clear()
        symbolOutputs.clear()
        layoutBlockBounds.clear()
        val suggestionH = suggestionBarHeightPx()
        val toolbarH = toolbarHeightPx()
        val debugH = debugOptionsHeightPx()
        val numberH = numberRowHeightPx()
        val emojiH = emojiBarHeightPx()
        val terminalH = terminalBarHeightPx()
        val scrollingTextH = scrollingTextRowHeightPx()
        val keyboardH = mainKeyboardHeightPx()
        val arrowH = arrowRowHeightPx()
        var cursorY = 0f
        // Side Dock handle strip: always at the very top of the panel, outside the block
        // order, so a collapse control exists no matter which panels/layers are open.
        dockHandleBounds.setEmpty()
        dockCollapseBounds.setEmpty()
        dockMoveBounds.setEmpty()
        if (sideDockActive) {
            val density = resources.displayMetrics.density
            val handleH = dockHandleHeightPx()
            dockHandleBounds.set(0f, 0f, w, handleH)
            val btnW = (handleH * 2.2f).coerceAtMost(w / 3f)
            val pad = 3f * density
            dockMoveBounds.set(pad, pad, pad + btnW, handleH - pad)
            dockCollapseBounds.set(w - pad - btnW, pad, w - pad, handleH - pad)
            cursorY = handleH
        }
        var keyboardTop = 0f
        var keyboardBottom = keyboardH
        var numberTop = 0f
        var arrowTop = 0f
        var numberRowPlaced = false
        fun placeNumberRow() {
            numberTop = cursorY
            layoutBlockBounds[KeyboardPrefs.BLOCK_NUMBER_ROW] = RectF(0f, cursorY, w, cursorY + numberH)
            cursorY += numberH
            numberRowPlaced = true
        }
        suggestionBarTopPx = 0f
        toolbarTopPx = 0f
        terminalBarTopPx = 0f
        scrollingTextTopPx = 0f
        debugOptionsTopPx = 0f
        clipboardPanelTopPx = toolbarH
        if (debugMode) {
            debugOptionsTopPx = cursorY
            layoutBlockBounds["debug_options"] = RectF(0f, cursorY, w, cursorY + debugH)
            cursorY += debugH
        }
        fun placeSuggestionBar() {
            suggestionBarTopPx = cursorY
            layoutBlockBounds[KeyboardPrefs.BLOCK_SUGGESTION_BAR] = RectF(0f, cursorY, w, cursorY + suggestionH)
            cursorY += suggestionH
        }
        for (block in layoutBlockOrder) {
            when (block) {
                KeyboardPrefs.BLOCK_ACTION_BAR -> if (showToolbar) {
                    toolbarTopPx = cursorY
                    clipboardPanelTopPx = toolbarTopPx + toolbarH
                    layoutBlockBounds[KeyboardPrefs.BLOCK_ACTION_BAR] = RectF(0f, cursorY, w, cursorY + toolbarH)
                    cursorY += toolbarH
                }
                KeyboardPrefs.BLOCK_EMOJI_BAR -> if (showEmojiBar) {
                    emojiBarTopPx = cursorY
                    layoutBlockBounds[KeyboardPrefs.BLOCK_EMOJI_BAR] = RectF(0f, cursorY, w, cursorY + emojiH)
                    cursorY += emojiH
                }
                KeyboardPrefs.BLOCK_TERMINAL_BAR -> if (showTerminalBar) {
                    terminalBarTopPx = cursorY
                    layoutBlockBounds[KeyboardPrefs.BLOCK_TERMINAL_BAR] = RectF(0f, cursorY, w, cursorY + terminalH)
                    cursorY += terminalH
                }
                KeyboardPrefs.BLOCK_SCROLLING_TEXT_ROW -> if (showScrollingTextRow) {
                    scrollingTextTopPx = cursorY
                    layoutBlockBounds[KeyboardPrefs.BLOCK_SCROLLING_TEXT_ROW] = RectF(0f, cursorY, w, cursorY + scrollingTextH)
                    cursorY += scrollingTextH
                }
                KeyboardPrefs.BLOCK_SUGGESTION_BAR -> if (suggestionH > 0f) {
                    placeSuggestionBar()
                }
                KeyboardPrefs.BLOCK_NUMBER_ROW -> if (showNumberRow) {
                    placeNumberRow()
                }
                KeyboardPrefs.BLOCK_KEYBOARD -> {
                    if (transientSymbolNumberRow() && !numberRowPlaced) placeNumberRow()
                    keyboardTop = cursorY
                    keyboardBottom = keyboardTop + keyboardH
                    layoutBlockBounds[KeyboardPrefs.BLOCK_KEYBOARD] = RectF(0f, cursorY, w, cursorY + keyboardH)
                    cursorY += keyboardH
                }
                KeyboardPrefs.BLOCK_ARROW_ROW -> if (effectiveArrowRowVisible()) {
                    arrowTop = cursorY
                    layoutBlockBounds[KeyboardPrefs.BLOCK_ARROW_ROW] = RectF(0f, cursorY, w, cursorY + arrowH)
                    cursorY += arrowH
                }
            }
        }
        val sideInset = 2f * resources.displayMetrics.density
        val contentLeft: Float = sideInset
        val contentRight: Float = w - sideInset
        val contentW = (contentRight - contentLeft).coerceAtLeast(w * 0.92f)
        val u = contentW / 10f   // one visual column unit inside balanced side gutters
        // In landscape half-screen mode the keyboard *block* height (keyboardH) and every bar/row
        // height are shrunk by landscapeHeightScale() to fit the on-screen cap. The internal QWERTY
        // rows must shrink by the SAME factor: without it the rows render at full height, overflow
        // the shrunken block, and shove the space + arrow rows up into the letters (the landscape
        // arrow-row overlap bug). Returns 1f in portrait and landscape-fullscreen, so those are
        // unaffected.
        val rowStep = (keyVisualHeightDp + keyRowGapDp) * resources.displayMetrics.density * landscapeHeightScale()
        val rowBlockHeight = rowStep * 4f
        // The main keyboard is one block. Letter height + row gap define the internal
        // row stack; extra Keyboard Height is padding above/below that stack, not extra
        // space between rows and not a resize of the optional bars.
        val rowStackTop = keyboardTop + ((keyboardH - rowBlockHeight) / 2f).coerceAtLeast(0f)
        fun rowTop(row: Int): Float = rowStackTop + row * rowStep
        fun rowBottom(row: Int): Float = rowTop(row) + rowStep

        fun rowX(totalUnits: Float): Float = contentLeft + (contentW - totalUnits * u) / 2f
        fun keyRect(startX: Float, startUnits: Float, widthUnits: Float, top: Float, bottom: Float): RectF {
            val left = startX + startUnits * u
            val right = left + widthUnits * u
            return RectF(left + gap, top + gap, right - gap, bottom - gap)
        }
        fun addSymbol(row: Int, index: Int, label: String, rect: RectF) {
            val code = symbolCode(row, index)
            keyBounds[code] = rect
            symbolLabels[code] = label
            symbolOutputs[code] = label.first()
        }

        if (effectiveNumberRowVisible()) {
            val x0 = rowX(10f)
            NUMBER_ROW.forEachIndexed { i, ch ->
                keyBounds[ch] = keyRect(x0, i.toFloat(), 1f, numberTop, numberTop + numberH)
            }
        }

        // Main keyboard block: these four rows do not resize when bars are toggled.
        if (numberPadMode) {
            // 4x4 numeric grid replacing QWERTY. Only the top three digit triples
            // differ between Calculator (7-8-9 top) and Phone (1-2-3 top) styles; the
            // right column (⌫, -, /, Enter) and bottom row (ABC, 0, ., Enter) are shared.
            val phone = numberPadStyle == KeyboardPrefs.NUMPAD_STYLE_PHONE
            val topThree: List<List<Char>> = if (phone)
                listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
            else
                listOf(listOf('7', '8', '9'), listOf('4', '5', '6'), listOf('1', '2', '3'))
            val numpadRows: List<List<Char>> = listOf(
                topThree[0] + KEY_BACKSPACE,
                topThree[1] + '-',
                topThree[2] + '/',
                listOf(KEY_NUMPAD_ABC, '0', '.', KEY_ENTER)
            )
            val colW = contentW / 4f
            numpadRows.forEachIndexed { row, keys ->
                keys.forEachIndexed { col, ch ->
                    val left = contentLeft + col * colW
                    keyBounds[ch] = RectF(left + gap, rowTop(row) + gap, left + colW - gap, rowBottom(row) - gap)
                }
            }
        } else {
        if (symbolMode) {
            fun addSymbolRow(row: Int, labels: List<String>, pageOffsetUnits: Float = 0f, includeBackspace: Boolean = false, includePageSwitch: Boolean = true) {
                val rowStart = rowX(10f) + pageOffsetUnits * u - symbolScrollOffsetPx
                labels.take(10).forEachIndexed { i, label ->
                    if (label.isBlank()) return@forEachIndexed
                    val rect = keyRect(rowStart, i.toFloat(), 1f, rowTop(row), rowBottom(row))
                    when {
                        includePageSwitch && label in setOf("2nd", "1st") -> keyBounds[KEY_SHIFT] = rect
                        label in setOf("2nd", "1st") -> Unit
                        else -> addSymbol(row, (pageOffsetUnits.toInt() + i), label, rect)
                    }
                }
                if (includeBackspace) {
                    keyBounds[KEY_BACKSPACE] = keyRect(rowStart, 9f, 1f, rowTop(row), rowBottom(row))
                }
            }

            if (scrollableSymbolsEnabled) {
                val symbolPanelTop = rowTop(0)
                val symbolPanelBottom = rowTop(3)
                val symbolPanelHeight = (symbolPanelBottom - symbolPanelTop).coerceAtLeast(rowStep)
                val visibleSymbolRows = 3
                val symbolPanelRowStep = symbolPanelHeight / visibleSymbolRows
                fun panelRowTop(row: Int): Float = symbolPanelTop + row * symbolPanelRowStep
                fun panelRowBottom(row: Int): Float = panelRowTop(row) + symbolPanelRowStep

                val baseRows = if (scrollableSymbolsAllSymbols) {
                    if (scrollableSymbolsOrientation == KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL) {
                        (0 until visibleSymbolRows).map { row -> ALL_KEYBOARD_SYMBOLS.filterIndexed { index, _ -> index % visibleSymbolRows == row } }
                    } else {
                        ALL_KEYBOARD_SYMBOLS.chunked(10)
                    }
                } else {
                    listOf(
                        (SYM_P1_ROW0 + SYM_P2_ROW0).filter { it.isNotBlank() && it !in setOf("1st", "2nd") },
                        (SYM_P1_ROW1 + SYM_P2_ROW1).filter { it.isNotBlank() && it !in setOf("1st", "2nd") },
                        (SYM_P1_ROW2 + SYM_P2_ROW2).filter { it.isNotBlank() && it !in setOf("1st", "2nd") }
                    )
                }
                val compactRows = baseRows
                if (scrollableSymbolsOrientation == KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL) {
                    val all = compactRows.flatten()
                    val rows = all.chunked(10)
                    val maxScroll = ((rows.size - visibleSymbolRows).coerceAtLeast(0) * symbolPanelRowStep)
                    symbolScrollOffsetPx = symbolScrollOffsetPx.coerceIn(0f, maxScroll)
                    rows.forEachIndexed { rowIndex, labels ->
                        val top = symbolPanelTop + rowIndex * symbolPanelRowStep - symbolScrollOffsetPx
                        val bottom = top + symbolPanelRowStep
                        if (bottom >= symbolPanelTop && top <= symbolPanelBottom) {
                            val rowStart = rowX(10f)
                            labels.forEachIndexed { i, label ->
                                val rect = keyRect(rowStart, i.toFloat(), 1f, top, bottom)
                                addSymbol(rowIndex, i, label, rect)
                            }
                        }
                    }
                } else {
                    val widest = compactRows.maxOfOrNull { it.size } ?: 10
                    val maxScroll = ((widest - 10).coerceAtLeast(0) * u)
                    symbolScrollOffsetPx = symbolScrollOffsetPx.coerceIn(0f, maxScroll)
                    compactRows.take(visibleSymbolRows).forEachIndexed { row, labels ->
                        val rowStart = rowX(10f) - symbolScrollOffsetPx
                        labels.forEachIndexed { i, label ->
                            val rect = keyRect(rowStart, i.toFloat(), 1f, panelRowTop(row), panelRowBottom(row))
                            addSymbol(row, i, label, rect)
                        }
                    }
                }
            } else {
                val (symRow0, symRow1, symRow2) = if (symPage == 0)
                    Triple(SYM_P1_ROW0, SYM_P1_ROW1, SYM_P1_ROW2)
                else
                    Triple(SYM_P2_ROW0, SYM_P2_ROW1, SYM_P2_ROW2)
                addSymbolRow(0, symRow0)
                addSymbolRow(1, symRow1)
                addSymbolRow(2, symRow2, includeBackspace = true)
            }
        } else {
            val row0X = rowX(10f)
            ROW0.forEachIndexed { i, ch ->
                keyBounds[ch] = keyRect(row0X, i.toFloat(), 1f, rowTop(0), rowBottom(0))
            }

            // Terminal Ctrl sits at the start of the home row, just left of "A"
            // (directly above Shift). Terminal Symbols is no longer its own key —
            // it opens by holding Terminal Ctrl.
            val row1HasCtrl = terminalCtrlKeyEnabled
            val row1X = rowX(ROW1.size.toFloat() + if (row1HasCtrl) 1f else 0f)
            if (row1HasCtrl) {
                keyBounds[KEY_TERMINAL_CTRL] = keyRect(row1X, 0f, 1f, rowTop(1), rowBottom(1))
            }
            ROW1.forEachIndexed { i, ch ->
                val startUnits = if (row1HasCtrl) i + 1f else i.toFloat()
                keyBounds[ch] = keyRect(row1X, startUnits, 1f, rowTop(1), rowBottom(1))
            }

            val row2X = rowX(9.6f)
            keyBounds[KEY_SHIFT] = keyRect(row2X, 0f, 1.3f, rowTop(2), rowBottom(2))
            ROW2_LETTERS.forEachIndexed { i, ch ->
                keyBounds[ch] = keyRect(row2X, 1.3f + i, 1f, rowTop(2), rowBottom(2))
            }
            keyBounds[KEY_BACKSPACE] = keyRect(row2X, 8.3f, 1.3f, rowTop(2), rowBottom(2))
        }

        val hideKeyboardSymbolKey = symbolSwitchesInToolbar && removeSymbolKeyWhenInToolbar
        if (hideKeyboardSymbolKey) {
            // Full-width bottom row when ABC/123 lives in the toolbar.
            val row3X = rowX(10f)
            if (widerSpacebar) {
                keyBounds[' '] = keyRect(row3X, 0f, 8.7f, rowTop(3), rowBottom(3))
                keyBounds[KEY_ENTER] = keyRect(row3X, 8.7f, 1.3f, rowTop(3), rowBottom(3))
            } else {
                keyBounds[','] = keyRect(row3X, 0f, 1.3f, rowTop(3), rowBottom(3))
                keyBounds[' '] = keyRect(row3X, 1.3f, 6.1f, rowTop(3), rowBottom(3))
                keyBounds['.'] = keyRect(row3X, 7.4f, 1.3f, rowTop(3), rowBottom(3))
                keyBounds[KEY_ENTER] = keyRect(row3X, 8.7f, 1.3f, rowTop(3), rowBottom(3))
            }
        } else {
            // Full-width bottom row when ABC/123 is still on the keyboard.
            val row3X = rowX(10f)
            keyBounds[KEY_SYM] = keyRect(row3X, 0f, 1.3f, rowTop(3), rowBottom(3))
            if (widerSpacebar) {
                keyBounds[' '] = keyRect(row3X, 1.3f, 7.4f, rowTop(3), rowBottom(3))
                keyBounds[KEY_ENTER] = keyRect(row3X, 8.7f, 1.3f, rowTop(3), rowBottom(3))
            } else {
                keyBounds[','] = keyRect(row3X, 1.3f, 1.3f, rowTop(3), rowBottom(3))
                keyBounds[' '] = keyRect(row3X, 2.6f, 4.8f, rowTop(3), rowBottom(3))
                keyBounds['.'] = keyRect(row3X, 7.4f, 1.3f, rowTop(3), rowBottom(3))
                keyBounds[KEY_ENTER] = keyRect(row3X, 8.7f, 1.3f, rowTop(3), rowBottom(3))
            }
        }

        if (widerSpacebar) {
            keyBounds.remove(',')
            keyBounds.remove('.')
        }
        } // end non-number-pad main keyboard block

        if (effectiveArrowRowVisible()) {
            // Simple ← ↑ ↓ → row, shared by portrait and landscape. The old landscape-only
            // arrow layouts (split cluster, D-Pad, side padding) were superseded by the
            // landscape Side Dock mode.
            val arrowBottom = arrowTop + arrowH
            val arrowW = contentW / 4f
            keyBounds[KEY_ARROW_LEFT] = RectF(contentLeft + gap, arrowTop + gap, contentLeft + arrowW - gap, arrowBottom - gap)
            keyBounds[KEY_ARROW_UP] = RectF(contentLeft + arrowW + gap, arrowTop + gap, contentLeft + 2 * arrowW - gap, arrowBottom - gap)
            keyBounds[KEY_ARROW_DOWN] = RectF(contentLeft + 2 * arrowW + gap, arrowTop + gap, contentLeft + 3 * arrowW - gap, arrowBottom - gap)
            keyBounds[KEY_ARROW_RIGHT] = RectF(contentLeft + 3 * arrowW + gap, arrowTop + gap, contentRight - gap, arrowBottom - gap)
        }
    }

    internal var panelAnimation = PanelAnimation.OFF
        set(value) {
            if (field != value) cancelPanelMotion()
            field = value
        }
    private var motionMode = PanelAnimation.OFF
    private val compositor = PanelCompositor()
    private var previousFrame: Bitmap? = null
    private var motionTarget: ThemeSection? = null
    private var motionStart = -1L

    internal fun cancelPanelMotion() {
        if (previousFrame != null) postInvalidateOnAnimation()
        compositor.clear()
        previousFrame = null
        motionTarget = null
        motionStart = -1L
    }

    private fun panelChanging(section: ThemeSection, opening: Boolean) {
        // Clearing the previous panel during a panel-to-panel switch isn't a return.
        if (!opening && (activePanel != section || (motionTarget != null && motionTarget != section))) return
        val modes = keyboardTheme.panelAnimations
        motionMode = (modes[section.token] ?: modes["global"])?.let { PanelAnimation.parse(it) } ?: panelAnimation
        beginPanelMotion(if (opening) section else null)
    }

    private fun beginPanelMotion(next: ThemeSection?) {
        cancelPanelMotion()
        if (motionMode == PanelAnimation.OFF || width <= 0 || height <= 0 ||
            themeEditorMode || layoutBlockEditorMode || calibrationMode ||
            (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) return
        // Bound total transition pixels, including both Signal Loss frames; never keep editor pixels across sessions.
        val pixelBudget = if (motionMode == PanelAnimation.GLITCH) 1_000_000.0 else 2_000_000.0
        val scale = minOf(1.0, kotlin.math.sqrt(pixelBudget / width / height))
        val old = try {
            Bitmap.createBitmap(maxOf(1,(width*scale).toInt()), maxOf(1,(height*scale).toInt()), Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) { return }
        val snapshot = Canvas(old)
        snapshot.scale(old.width.toFloat()/width,old.height.toFloat()/height)
        drawKeyboardFrame(snapshot)
        previousFrame = old
        motionTarget = next
    }

    private fun drawPanelMotion(canvas: Canvas): Boolean {
        val old = previousFrame ?: return false
        val now = android.os.SystemClock.uptimeMillis()
        if (motionStart < 0) motionStart = now
        val duration = when (motionMode) {
            PanelAnimation.DOTS -> 340f
            PanelAnimation.GLITCH -> SIGNAL_LOSS_DURATION_MS.toFloat()
            PanelAnimation.PENUMBRA -> 510f
            else -> 240f
        }
        val t = (now-motionStart)/duration
        if (activePanel != motionTarget || t >= 1f) {
            cancelPanelMotion()
            return false
        }
        compositor.colors = keyboardTheme.effectColors
        compositor.render(canvas, old, width, height, resources.displayMetrics.density,
            motionMode, if (motionMode == PanelAnimation.GLITCH) t else t*t*(3f-2f*t),
            motionTarget == null, ::drawKeyboardFrame)
        postInvalidateOnAnimation()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        if (drawPanelMotion(canvas)) return
        drawKeyboardFrame(canvas)
        // Draw transient effects outside the scene cache, including the fade after lift.
        if (activePanel != null) return
        if (gestureTrailEnabled && penumbraTrail && !fireTrail) {
            updateGestureTrailPaint()
            if (halo.draw(canvas, android.os.SystemClock.uptimeMillis(), resources.displayMetrics.density,
                    gestureTrailPaint.strokeWidth, gestureTrailPaint.alpha)) postInvalidateOnAnimation()
            return
        }
        if (gestureTrailEnabled && glitchTrail && !fireTrail) {
            updateGestureTrailPaint()
            if (glitch.draw(canvas, android.os.SystemClock.uptimeMillis(), resources.displayMetrics.density,
                    gestureTrailPaint.strokeWidth, gestureTrailPaint.color)) postInvalidateOnAnimation()
            return
        }
        val fire = flames ?: return
        val image = flameBitmap ?: return
        val now = android.os.SystemClock.uptimeMillis()
        if (!gestureTrailEnabled || !fireTrail || !fire.alive(now)) return
        image.setPixels(fire.frame(now), 0, image.width, 0, 0, image.width, image.height)
        flamePaint.alpha = gestureTrailOpacity * 255 / 100
        drawViewBitmap(canvas, image, flamePaint)
        postInvalidateOnAnimation()
    }

    private fun drawKeyboardFrame(canvas: Canvas) {
        // When only the scrolling text row animates, the rest of the keyboard is
        // static between input events — render it once into a bitmap and per tick
        // just blit it and redraw the row. Re-drawing every key 30x/sec for a
        // marquee was the main cause of device-wide jank with the row enabled.
        if (!speechProcessing && scrollingRowOnlyAnimation()) {
            val cache = ensureSceneCache()
            if (cache != null) {
                if (sceneCacheDirty) {
                    cache.eraseColor(Color.TRANSPARENT)
                    sceneCacheCanvas?.let { drawScene(it, skipScrollingRow = true) }
                    sceneCacheDirty = false
                }
                drawViewBitmap(canvas, cache, null)
                drawScrollingTextRow(canvas, resources.displayMetrics.density)
                removeCallbacks(animationTickRunnable)
                postDelayed(animationTickRunnable, maxOf(IDLE_ANIMATION_FRAME_MS, effectFrameDelayMs))
                return
            }
        }
        // Plain typing: cache the static key grid and draw the suggestion bar live on top. The bar
        // changes every keystroke but the keys don't, so this keeps suggestion churn (and resting
        // frames) off the full-redraw path — only a real key/layout/theme change rebuilds the cache.
        if (!speechProcessing && canCacheStaticKeys()) {
            val cache = ensureSceneCache()
            if (cache != null) {
                if (sceneCacheDirty) {
                    cache.eraseColor(Color.TRANSPARENT)
                    sceneCacheCanvas?.let { drawScene(it, skipScrollingRow = false, skipSuggestionBar = true, skipGestureTrail = true) }
                    sceneCacheDirty = false
                }
                drawViewBitmap(canvas, cache, null)
                // Gesture trail and suggestion bar live *outside* the cached key grid, so they're
                // drawn live on top each frame. A swipe (or keystroke) then repaints only the overlay
                // instead of forcing the whole key scene to re-render every touch-move sample.
                if (swipeIntent?.active == true) drawGestureTrail(canvas)
                if (suggestionBarEnabled) drawSuggestionBar(canvas, resources.displayMetrics.density)
                return
            }
        }
        drawScene(canvas, skipScrollingRow = false)
    }

    /** True when the scrolling row is the only thing animating, so the scene behind it can be cached. */
    private fun scrollingRowOnlyAnimation(): Boolean =
        showScrollingTextRow &&
            (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_NONE || keyboardTheme.keyEffect == KeyboardTheme.EFFECT_KEY_CAPS) &&
            !themeEditorMode && !calibrationMode && !layoutBlockEditorMode && !debugMode &&
            !terminalPanelOpen && !terminalSymbolsPanelOpen && !emojiPanelOpen && !calculatorPanelOpen &&
            !clipboardPanelOpen && !notesPanelOpen && !dictionaryPanelOpen && !writerPanelOpen && !trackpadPanelOpen &&
            !webPanelOpen && !(symbolMode && scrollableSymbolsEnabled) &&
            pressedKey == null && longPressAlternates.isEmpty() && emojiVariantOptions.isEmpty() &&
            cursorLensContext == null && !cursorDragActive && gesturePoints.size < 2

    // These bitmaps are already composed in view pixels. Unlike the (left, top)
    // overload, an explicit destination rectangle ignores bitmap density metadata.
    private fun drawViewBitmap(canvas: Canvas, bitmap: Bitmap, paint: Paint?) {
        viewBitmapDst.set(0, 0, width, height)
        canvas.drawBitmap(bitmap, null, viewBitmapDst, paint)
    }

    private fun ensureSceneCache(): Bitmap? {
        val existing = sceneCacheBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) return existing
        sceneCacheBitmap?.takeIf { !it.isRecycled }?.recycle()
        sceneCacheBitmap = null
        sceneCacheCanvas = null
        // About to allocate a multi-MB ARGB_8888 bitmap. If the heap is at the wall,
        // shed caches first so this allocation has somewhere to land instead of OOMing.
        com.tmwrath.evokb.MemoryMonitor.freeMemoryIfNeeded()
        return runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull()?.also {
            sceneCacheBitmap = it
            sceneCacheCanvas = Canvas(it)
            sceneCacheDirty = true
        }
    }

    private fun releaseSceneCache() {
        sceneCacheBitmap?.takeIf { !it.isRecycled }?.recycle()
        sceneCacheBitmap = null
        sceneCacheCanvas = null
        sceneCacheDirty = true
    }

    // True while a batchInvalidates { } block is running: invalidate() calls are
    // collapsed into a single deferred repaint instead of one-per-property.
    private var suspendInvalidates = false
    private var pendingInvalidate = false

    /**
     * Runs [block] with invalidate() suspended, then issues at most ONE invalidate()
     * afterwards. Bulk config pushes (DriftKeyIME.applyKeyboardPrefs) set 70+
     * properties in a row, each of which used to dirty the scene cache and force a
     * fresh ~3.4MB ARGB_8888 bitmap on the next draw — 70 allocations in a burst the
     * GC couldn't keep up with, which OOM-crashed memory-tight devices. Collapsing
     * them to one allocation is the actual crash fix.
     */
    fun batchInvalidates(block: () -> Unit) {
        if (suspendInvalidates) { block(); return } // already batching; don't re-arm
        suspendInvalidates = true
        try {
            block()
        } finally {
            suspendInvalidates = false
            if (pendingInvalidate) {
                pendingInvalidate = false
                invalidate()
            }
        }
    }

    // Anything that calls invalidate() changed visible state, so the cached
    // static scene must re-render. Animation ticks go through
    // invalidateForAnimation() instead and keep the cache.
    override fun invalidate() {
        if (suspendInvalidates) {
            pendingInvalidate = true
            return
        }
        sceneCacheDirty = true
        super.invalidate()
    }

    private fun invalidateForAnimation() {
        super.invalidate()
    }

    // Repaints without dirtying the static-key cache. For overlays that live *outside* the cached
    // key grid (the suggestion bar, the gesture trail) — they're redrawn live every frame, so
    // changing them must not force the whole keyboard to re-render. Was the typing redraw storm:
    // each keystroke re-set suggestions -> invalidate() -> full drawScene.
    private fun invalidateOverlayOnly() {
        super.invalidate()
    }

    /**
     * True when the keyboard is in a plain typing state whose key grid is static between input
     * events, so it can be cached to a bitmap and the suggestion bar drawn live on top. Mirrors
     * [scrollingRowOnlyAnimation]'s exclusions but does not require the scrolling row, and allows a
     * pressed key (the press/release transition just rebuilds the cache once). Any active per-frame
     * effect, panel, popup, gesture, or editor falls back to a full redraw.
     */
    private fun canCacheStaticKeys(): Boolean =
        !showScrollingTextRow &&
            (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_NONE || keyboardTheme.keyEffect == KeyboardTheme.EFFECT_KEY_CAPS) &&
            !themeEditorMode && !calibrationMode && !layoutBlockEditorMode && !debugMode &&
            !terminalPanelOpen && !terminalSymbolsPanelOpen && !emojiPanelOpen && !calculatorPanelOpen &&
            !clipboardPanelOpen && !notesPanelOpen && !dictionaryPanelOpen && !writerPanelOpen && !trackpadPanelOpen &&
            !webPanelOpen && !(symbolMode && scrollableSymbolsEnabled) &&
            longPressAlternates.isEmpty() && emojiVariantOptions.isEmpty() &&
            cursorLensContext == null && !cursorDragActive
            // A gesture swipe keeps the key grid static (the pressed start key doesn't move and no key
            // highlight tracks the swipe); only the trail moves, and it's drawn live over the cache.

    private fun drawScene(canvas: Canvas, skipScrollingRow: Boolean, skipSuggestionBar: Boolean = false, skipGestureTrail: Boolean = false) {
        drawSceneContent(canvas, skipScrollingRow, skipSuggestionBar, skipGestureTrail)
        // Drawn after the content (which early-returns per panel) so the Side Dock
        // handle strip stays visible above every panel/layer — it is the escape hatch.
        drawDockHandle(canvas)
    }

    private fun handleDockHandleDown(x: Float, y: Float): Boolean {
        if (dockHandleBounds.isEmpty || !dockHandleBounds.contains(x, y)) return false
        when {
            dockCollapseBounds.contains(x, y) -> toolbarListener?.onSideDockCollapse()
            dockMoveBounds.contains(x, y) -> toolbarListener?.onSideDockMoveSide()
        }
        // Consume every touch on the handle strip so taps beside the buttons never
        // fall through to keys/panels underneath.
        return true
    }

    private fun drawDockHandle(canvas: Canvas) {
        if (!sideDockActive || dockHandleBounds.isEmpty) return
        val density = resources.displayMetrics.density
        val defaultKeyboardBackgroundColor = Color.parseColor("#FFEFF1F5")
        val bg = keyboardTheme.keyboardBackgroundColor ?: defaultKeyboardBackgroundColor
        // Strip behind the controls follows the keyboard background like other rows.
        scratchRowPaint.color = bg
        canvas.drawRect(dockHandleBounds, scratchRowPaint)
        // The move/collapse controls are themed exactly like normal special keys:
        // resolve the selected theme's global key style and apply its configured
        // fill/text/border. Adaptive/auto-contrast defaults are used only for
        // properties the theme leaves unset (transparent fill, null text/border).
        val style = if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) {
            keyboardTheme.globalKeyStyle
        } else KeyStyle()
        val baseFill = defaultKeyFillFor(bg, special = true, pressed = false)
        val btnPaint = themedFillPaint(
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = baseFill },
            style,
            pressed = false
        )
        val buttonFill = btnPaint.color
        // Label color follows the configured key text color; falls back to an
        // auto-contrast color against the button's actual fill when unset.
        val labelColor = style.textColor ?: readableTextColorFor(buttonFill)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textAlign = Paint.Align.CENTER
            textSize = 13f * density
        }
        val labelOffset = -(labelPaint.descent() + labelPaint.ascent()) / 2f
        fun drawButton(bounds: RectF, label: String) {
            canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, btnPaint)
            // Mirror normal keys: auto-contrast outline only when no themed border,
            // then draw the explicit themed border (borderColor + borderWidthDp).
            if (style.borderColor == null) {
                drawDefaultKeyBorderIfNeeded(canvas, bounds, buttonFill, bg, density)
            }
            drawThemeBorderIfNeeded(canvas, bounds, style, density)
            canvas.drawText(label, bounds.centerX(), bounds.centerY() + labelOffset, labelPaint)
        }
        drawButton(dockMoveBounds, "⇄")
        drawButton(dockCollapseBounds, "▼ dock")
    }

    private fun drawSceneContent(canvas: Canvas, skipScrollingRow: Boolean, skipSuggestionBar: Boolean = false, skipGestureTrail: Boolean = false) {
        val density = resources.displayMetrics.density
        val rowHeight = (keyVisualHeightDp + keyRowGapDp) * density
        // Key labels use the explicit Key Text Size setting. Do not auto-shrink
        // normal keyboard letters based on key height/theme presets; this stays
        // absolute so the font does not jump sizes between layouts.
        val configuredFontSize = keyTextSizeSp * density
        val textPaint = keyLabelPaint
        textPaint.textSize = configuredFontSize
        val textOffset = -(textPaint.descent() + textPaint.ascent()) / 2f
        val minVisualKeyHeight = (rowHeight * 0.42f).coerceIn(24f * density, 42f * density)
        val requestedKeyVisualHeight = keyVisualHeightDp * density
        val standardKeyVisualHeight = requestedKeyVisualHeight.coerceIn(minVisualKeyHeight, rowHeight)
        val bottomKeyVisualHeight = requestedKeyVisualHeight.coerceIn(minVisualKeyHeight, rowHeight)
        fun isBottomActionKey(key: Char): Boolean = key == KEY_SYM || key == KEY_TERMINAL_CTRL || key == ',' || key == ' ' || key == '.' || key == KEY_ENTER
        fun isArrowKey(key: Char): Boolean = key == KEY_ARROW_LEFT || key == KEY_ARROW_UP || key == KEY_ARROW_DOWN || key == KEY_ARROW_RIGHT
        fun visualRectForKey(key: Char, rect: RectF): RectF {
            val targetHeight = when {
                isBottomActionKey(key) -> bottomKeyVisualHeight
                isArrowKey(key) -> rect.height()
                // Number-row keycaps follow the standard key height (capped to the
                // shorter number row) so they render like normal keys.
                effectiveNumberRowVisible() && key.isDigit() -> standardKeyVisualHeight.coerceAtMost(rect.height())
                else -> standardKeyVisualHeight
            }
            val insetY = ((rect.height() - targetHeight) / 2f).coerceAtLeast(0f)
            // Reuses one scratch rect: each key's visual rect is consumed within its
            // own loop iteration, so no allocation per key is needed.
            scratchVisualRect.set(rect.left, rect.top + insetY, rect.right, rect.bottom - insetY)
            return scratchVisualRect
        }

        val defaultKeyboardBackgroundColor = Color.parseColor("#FFEFF1F5")
        val currentKeyboardBackgroundColor = if (videoReady) Color.BLACK else keyboardTheme.keyboardBackgroundColor ?: defaultKeyboardBackgroundColor
        keyboardBackgroundPaint.color = currentKeyboardBackgroundColor
        val adaptiveKeyboardTextColor = readableTextColorFor(currentKeyboardBackgroundColor)
        val adaptiveKeyNormalPaint = Paint(keyNormalPaint).apply { color = defaultKeyFillFor(currentKeyboardBackgroundColor, special = false, pressed = false) }
        val adaptiveKeySpecialPaint = Paint(keySpecialPaint).apply { color = defaultKeyFillFor(currentKeyboardBackgroundColor, special = true, pressed = false) }
        val adaptiveKeyPressedPaint = Paint(keyPressedPaint).apply { color = defaultKeyFillFor(currentKeyboardBackgroundColor, special = false, pressed = true) }
        val adaptiveKeyHighlightPaint = Paint(keyHighlightPaint).apply { color = defaultKeyFillFor(currentKeyboardBackgroundColor, special = true, pressed = true) }
        // Per-theme custom effect colors (EffectColors.NONE => built-in defaults, unchanged rendering).
        val effectColors = keyboardTheme.effectColors
        val horrorKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS
        val aresKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS
        val signalLossKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
        val encryptedKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_ENCRYPTED_KEYS
        val rgbKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        val pulseTime = android.os.SystemClock.uptimeMillis()
        val breathing = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_BREATHING && !numberPadMode
        val breathLevel = if (breathing) Breathing.level(pulseTime, keyboardTheme.breathingSpeed) else 0f
        val breathTint = effectColors.breathing ?: 0xFF38BDF8.toInt()
        if (breathing) {
            // Stroke-only falloff keeps the key face and wallpaper untouched.
            breathHalo.color = breathTint
            breathHalo.alpha = (breathLevel * 46).toInt()
            breathHalo.strokeWidth = density * 3.4f
            breathEdge.color = breathTint
            breathEdge.alpha = (breathLevel * 225).toInt()
            breathEdge.strokeWidth = density * 1.1f
        }
        if (keyboardTheme.keyEffect != KeyboardTheme.EFFECT_PENUMBRA_KEYS) penumbra.clear()
        else if (penumbra.isNotEmpty()) penumbra.values.removeAll { pulseTime - it >= 510L }
        val livingKeyEffectActive = keyboardTheme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        val keyEffectActive = horrorKeyEffectActive || aresKeyEffectActive || signalLossKeyEffectActive || encryptedKeyEffectActive || rgbKeyEffectActive || livingKeyEffectActive
        val horrorTimeMs = if (livingKeyEffectActive) android.os.SystemClock.uptimeMillis() else System.currentTimeMillis()
        if (keyEffectActive) {
            val duration = when {
                aresKeyEffectActive -> ARES_RIPPLE_DURATION_MS
                signalLossKeyEffectActive -> SIGNAL_LOSS_DURATION_MS
                encryptedKeyEffectActive -> ENCRYPTED_FRAME_MS
                rgbKeyEffectActive -> RGB_FRAME_MS
                livingKeyEffectActive -> LIVING_RIPPLE_DURATION_MS
                else -> HORROR_RIPPLE_DURATION_MS
            }
            horrorRipples.removeAll { horrorTimeMs - it.startMs > duration }
        }
        if (!videoReady) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), keyboardBackgroundPaint)
            drawKeyboardBackgroundImage(canvas)
        } else if (keyboardTheme.keyboardVideo != "beast") {
            canvas.drawColor(0x66000000)
        }
        val fullPanelOpen = terminalPanelOpen || terminalSymbolsPanelOpen || emojiPanelOpen || calculatorPanelOpen ||
            clipboardPanelOpen || notesPanelOpen || dictionaryPanelOpen || writerPanelOpen || trackpadPanelOpen ||
            webPanelOpen || (symbolMode && scrollableSymbolsEnabled)
        if (!fullPanelOpen) {
            if (debugMode) drawDebugOptionsBar(canvas, density, currentKeyboardBackgroundColor)
            // Suggestion bar is drawn live over the cached key grid (see onDraw); skip it here when
            // rendering into the static-key cache so suggestion changes don't rebuild the cache.
            if (suggestionBarEnabled && !skipSuggestionBar) drawSuggestionBar(canvas, density)
            if (showToolbar) drawToolbar(canvas, density)
            if (showEmojiBar) drawEmojiBar(canvas, density)
            if (showTerminalBar) drawTerminalBar(canvas, density)
            if (showScrollingTextRow && !skipScrollingRow) drawScrollingTextRow(canvas, density)
        }
        if (terminalPanelOpen) {
            drawTerminalPanel(canvas, density)
            return
        }
        if (terminalSymbolsPanelOpen) {
            drawTerminalSymbolsPanel(canvas, density)
            return
        }
        if (emojiPanelOpen) {
            drawEmojiPanel(canvas, density)
            return
        }
        if (calculatorPanelOpen) {
            drawCalculatorPanel(canvas, density)
            return
        }
        if (writerPanelOpen) {
            drawWriterPanel(canvas, density)
            return
        }
        if (trackpadPanelOpen) {
            drawTrackpadPanel(canvas, density)
            return
        }
        if (webPanelOpen) {
            drawWebPanel(canvas, density)
            return
        }
        if (clipboardPanelOpen) {
            drawClipboardPanel(canvas, density)
            return
        }
        if (notesPanelOpen) {
            drawNotesPanel(canvas, density)
            return
        }
        if (dictionaryPanelOpen) {
            drawDictionaryPanel(canvas, density)
            return
        }
        if (symbolMode && scrollableSymbolsEnabled) {
            drawScrollableSymbolsPanel(canvas, density)
            return
        }

        if (symbolMode) {
            keyboardTheme.perKeyStyles[ThemeSection.SYMBOLS.background]?.fillColor?.let { fill ->
                for ((key, rect) in keyBounds) {
                    if (!isArrowKey(key) && !(effectiveNumberRowVisible() && key.isDigit())) {
                        scratchRowPaint.color = fill
                        canvas.drawRect(rect, scratchRowPaint)
                    }
                }
            }
        }
        fun drawThemedRowBackground(block: String, rowToken: String, backgroundToken: String) {
            val rowRect = layoutBlockBounds[block] ?: return
            val backgroundStyle = themeStyleForToken(backgroundToken)
            // The row strip's background comes only from its own *_background override.
            // The row/key token (e.g. number_row) colors the KEYS via All Key Fill, so
            // it must not be used here or setting All Key Fill would tint the strip.
            // Inherited rows stay transparent so the keyboard background shows through.
            val drawnRowBg = firstOpaqueOr(Color.TRANSPARENT, backgroundStyle.fillColor)
            val fill = if (backgroundImageActive()) imageRowSurfaceFill(drawnRowBg) else drawnRowBg
            scratchRowPaint.color = fill
            canvas.drawRect(rowRect, scratchRowPaint)
            drawRowFadeBlend(canvas, rowRect, 0f)
        }
        if (effectiveNumberRowVisible()) {
            drawThemedRowBackground(KeyboardPrefs.BLOCK_NUMBER_ROW, KeyThemeTokens.NUMBER_ROW, KeyThemeTokens.NUMBER_ROW_BACKGROUND)
        }
        if (effectiveArrowRowVisible()) {
            drawThemedRowBackground(KeyboardPrefs.BLOCK_ARROW_ROW, KeyThemeTokens.ARROW_ROW, KeyThemeTokens.ARROW_ROW_BACKGROUND)
        }

        // Keys in these rows sit on the row strip, which is the *_background override
        // or (when inherited) the keyboard background — never the row/key token, which
        // now carries the All Key Fill for the keys themselves.
        val numberRowBackdrop = firstOpaqueOr(
            currentKeyboardBackgroundColor,
            themeStyleForToken(KeyThemeTokens.NUMBER_ROW_BACKGROUND).fillColor
        )
        val arrowRowBackdrop = firstOpaqueOr(
            currentKeyboardBackgroundColor,
            themeStyleForToken(KeyThemeTokens.ARROW_ROW_BACKGROUND).fillColor
        )

        for ((key, rect) in keyBounds) {
            val isSpecial = key == KEY_SHIFT || key == KEY_BACKSPACE || key == KEY_ENTER || key == KEY_SYM || key == KEY_NUMPAD_ABC || key == KEY_TERMINAL_CTRL ||
                key == KEY_TERMINAL_SYMBOLS || key == KEY_ARROW_LEFT || key == KEY_ARROW_UP || key == KEY_ARROW_DOWN || key == KEY_ARROW_RIGHT
            val isArrow = isArrowKey(key)
            val isNumberRowKey = effectiveNumberRowVisible() && key.isDigit()
            val isFloatingLabel = isNumberRowKey
            val keyThemeToken = themeTokenForKey(key)
            val rowThemeToken = when {
                isArrow -> KeyThemeTokens.ARROW_ROW
                isNumberRowKey -> KeyThemeTokens.NUMBER_ROW
                symbolMode -> ThemeSection.SYMBOLS.token
                else -> null
            }
            val mainKey = rowThemeToken == null && !numberPadMode
            val keyStyle = if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) {
                mergedKeyStyleFor(keyThemeToken, rowThemeToken)
            } else KeyStyle()
            val basePaint = themedFillPaint(when {
                key == pressedKey -> adaptiveKeyPressedPaint
                key == highlightKey?.lowercaseChar() -> adaptiveKeyHighlightPaint
                key == KEY_ENTER -> adaptiveKeyNormalPaint
                isArrow -> adaptiveKeyNormalPaint
                isSpecial -> adaptiveKeySpecialPaint
                else -> adaptiveKeyNormalPaint
            }, keyStyle, key == pressedKey, out = scratchKeyFillPaint)
            val horrorTextEffect = if ((mainKey && horrorKeyEffectActive)) horrorTextInfection(key, rect, horrorTimeMs, density) else HorrorTextEffect(0f, 0f, 0f)
            val signalLossTextEffect = if ((mainKey && signalLossKeyEffectActive)) signalLossTextEffect(key, rect, horrorTimeMs, density) else SignalLossTextEffect(0f, 0f, 0f)
            val horrorIntensity = when {
                (mainKey && aresKeyEffectActive) -> horrorRippleIntensity(rect.centerX(), rect.centerY(), horrorTimeMs, density, ARES_RIPPLE_DURATION_MS)
                (mainKey && horrorKeyEffectActive) -> horrorTextEffect.red
                (mainKey && signalLossKeyEffectActive) -> signalLossTextEffect.intensity
                else -> 0f
            }
            if ((mainKey && livingKeyEffectActive)) {
                val cx = rect.centerX()
                val cy = rect.centerY()
                livingMotion.begin(horrorTimeMs, cx / density, cy / density)
                for (i in horrorRipples.indices) {
                    val tap = horrorRipples[i]
                    livingMotion.touch((cx-tap.x)/density, (cy-tap.y)/density, horrorTimeMs-tap.startMs)
                }
                // Move the entire painted key, including hints, without editing keyBounds.
                canvas.save()
                canvas.translate(livingMotion.x.coerceIn(-1f,1f)*density, livingMotion.y.coerceIn(-1.7f,1.7f)*density)
                val compression = livingMotion.light * .036f
                if (compression > 0f) canvas.scale(1f-compression*.45f, 1f-compression, cx, cy)
            }
            val keyCapsStyleActive = false
            val paint = if (keyCapsStyleActive) {
                Paint(basePaint).apply {
                    color = when {
                        key == pressedKey -> Color.parseColor("#FF24262C")
                        isSpecial || key == KEY_ENTER || isArrow -> Color.parseColor("#FF202228")
                        else -> Color.parseColor("#FF26282E")
                    }
                }
            } else if (videoReady && key != pressedKey && basePaint.alpha > 105) {
                Paint(basePaint).apply { alpha = 105 }
            } else basePaint
            val hasCustomShape = keyStyle.fillColor != null || keyStyle.pressedFillColor != null || keyStyle.borderColor != null || keyStyle.borderWidthDp != null
            val keyBackgroundVisible = styleHasVisibleFill(keyStyle)
            val isThemeSelected = themeEditorMode && selectedThemeToken != null &&
                (selectedThemeToken == keyThemeToken || selectedThemeToken == rowThemeToken)
            val isActionPreviewSelected = actionPreviewMode && actionPreviewSelectedKey == key
            val shouldDrawKeyShape = when {
                isThemeSelected || isActionPreviewSelected -> true
                // Number-row digits are "floating labels" (no keycap) only while key
                // backgrounds are hidden and the theme defines no custom shape. As soon
                // as key backgrounds are enabled they render exactly like normal keys.
                isFloatingLabel && key != pressedKey && !hasCustomShape && !keyBackgroundVisible -> false
                key == pressedKey -> true
                keyCapsStyleActive -> true
                // Space has no visible label by default, so in floating-letter themes it
                // still needs a subtle keycap or it disappears on white backgrounds.
                key == ' ' -> true
                else -> keyBackgroundVisible
            }
            val visualRect = visualRectForKey(key, rect)
            val keyCornerRadius = when {
                keyCapsStyleActive -> (visualRect.height() * 0.22f).coerceAtLeast(cornerRadius)
                (mainKey && livingKeyEffectActive) -> (visualRect.height() * 0.46f).coerceAtLeast(cornerRadius)
                else -> cornerRadius
            }
            val keyBackdropColor = when {
                isNumberRowKey -> numberRowBackdrop
                isArrow -> arrowRowBackdrop
                symbolMode -> keyboardTheme.perKeyStyles[ThemeSection.SYMBOLS.background]?.fillColor ?: currentKeyboardBackgroundColor
                else -> currentKeyboardBackgroundColor
            }
            if (shouldDrawKeyShape) {
                // Space is forced to "draw a shape" so it stays locatable, but it should
                // only paint a keycap fill when the fill is actually set — otherwise it
                // floats like the letters (just a subtle outline below).
                val drawKeycapFill = styleHasVisibleFill(keyStyle) || key == pressedKey ||
                    keyCapsStyleActive || isThemeSelected || isActionPreviewSelected
                if (keyCapsStyleActive) {
                    drawKeyCapsKey(canvas, visualRect, paint.color, key == pressedKey, density)
                } else {
                    if (drawKeycapFill) canvas.drawRoundRect(visualRect, keyCornerRadius, keyCornerRadius, paint)
                    if ((mainKey && livingKeyEffectActive) && !drawKeycapFill && key == ' ') {
                        livingSpacePaint.color = readableTextColorFor(keyBackdropColor)
                        livingSpacePaint.alpha = 23
                        canvas.drawRoundRect(visualRect, keyCornerRadius, keyCornerRadius, livingSpacePaint)
                    } else if (!(mainKey && livingKeyEffectActive) && keyStyle.borderColor == null) {
                        // Space has no visible label by default, so when its fill is
                        // transparent it would vanish. Force the subtle auto-contrast
                        // outline by treating it as bg-colored so it stays locatable.
                        val outlineFill = if (key == ' ' && !styleHasVisibleFill(keyStyle)) keyBackdropColor else paint.color
                        drawDefaultKeyBorderIfNeeded(canvas, visualRect, outlineFill, keyBackdropColor, density)
                    }
                }
                if (!(mainKey && livingKeyEffectActive)) drawThemeBorderIfNeeded(canvas, visualRect, keyStyle, density)
                if (isThemeSelected || isActionPreviewSelected) {
                    val inset = 1.5f * density
                    val selectionRect = RectF(visualRect.left + inset, visualRect.top + inset, visualRect.right - inset, visualRect.bottom - inset)
                    canvas.drawRoundRect(selectionRect, keyCornerRadius, keyCornerRadius, themeSelectionPaint)
                    canvas.drawRoundRect(selectionRect, keyCornerRadius, keyCornerRadius, themeSelectionOutlinePaint)
                }
            } else {
                // No keycap background, but a themed border can still outline the key.
                if (!(mainKey && livingKeyEffectActive)) drawThemeBorderIfNeeded(canvas, visualRect, keyStyle, density)
            }
            
            // Effects are visual overlays that must render regardless of theme mode
            if ((mainKey && aresKeyEffectActive) && horrorIntensity > 0f) {
                drawHorrorKeyGlow(canvas, visualRect, horrorIntensity, density, EffectColorResolver.aresBright(effectColors))
            }
            if ((mainKey && livingKeyEffectActive) && livingMotion.light > 0f) {
                drawLivingWash(canvas, visualRect, livingMotion.light, EffectColorResolver.living(effectColors, isDarkColor(currentKeyboardBackgroundColor)))
            }

            val glowKey = breathLevel > 0.004f && mainKey && key != pressedKey
            if (glowKey) {
                canvas.drawRoundRect(visualRect, keyCornerRadius, keyCornerRadius, breathHalo)
                canvas.drawRoundRect(visualRect, keyCornerRadius, keyCornerRadius, breathEdge)
            }
            val baseLabel = when (key) {
                KEY_SHIFT -> when {
                    symbolMode && symPage == 0 -> "2nd"
                    symbolMode -> "1st"
                    isCapsLocked -> "⇪"
                    isShifted -> "⇧"
                    else -> "⇧"
                }
                KEY_BACKSPACE -> "⌫"
                KEY_ENTER -> "↵"
                KEY_SYM -> symbolModeLabel()
                KEY_NUMPAD_ABC -> "ABC"
                KEY_TERMINAL_CTRL -> if (terminalCtrlArmed) "Ctrl*" else "Ctrl"
                KEY_TERMINAL_SYMBOLS -> "$>"
                KEY_ARROW_LEFT -> "←"
                KEY_ARROW_UP -> "↑"
                KEY_ARROW_DOWN -> "↓"
                KEY_ARROW_RIGHT -> "→"
                ' ' -> if (spacebarCustomTextEnabled) spacebarCustomText else " "
                '.' -> "."
                else -> symbolLabels[key] ?: if (isShifted) key.uppercaseChar().toString() else key.toString()
            }
            val label = if ((mainKey && encryptedKeyEffectActive) && !themeEditorMode && !symbolMode) {
                encryptedVisualLabel(key, baseLabel, horrorTimeMs)
            } else baseLabel
            if (label.isNotEmpty()) {
                // Start each key with stock metrics before applying per-key styles.
                textPaint.textSize = configuredFontSize
                textPaint.typeface = Typeface.DEFAULT_BOLD
                textPaint.letterSpacing = 0f
                val keyFontSize = configuredFontSize
                val originalColor = textPaint.color
                val originalTypeface = textPaint.typeface
                val originalLetterSpacing = textPaint.letterSpacing
                val defaultTextColor = when {
                    keyCapsStyleActive -> Color.parseColor("#FFF5F7FA")
                    videoReady && key != pressedKey && (keyStyle.textColor == null || isDarkColor(keyStyle.textColor)) -> Color.WHITE
                    keyStyle.textColor != null -> keyStyle.textColor
                    !shouldDrawKeyShape || Color.alpha(paint.color) == 0 -> readableTextColorFor(keyBackdropColor)
                    else -> readableTextColorFor(paint.color)
                }
                // Effects take precedence over a manual theme text color so they
                // keep working when Adaptive Colors is off; defaultTextColor already
                // honors keyStyle.textColor for the non-effect case.
                val effectKeyColor = if (shouldDrawKeyShape) paint.color else currentKeyboardBackgroundColor
                when {
                    (mainKey && horrorKeyEffectActive) && horrorTextEffect.red > 0f -> textPaint.color = horrorTextColor(
                        horrorTextEffect.red,
                        EffectColorResolver.bloodBright(effectColors),
                        EffectColorResolver.bloodStain(effectColors, isDarkColor(effectKeyColor))
                    )
                    (mainKey && horrorKeyEffectActive) && horrorTextEffect.dim > 0f -> textPaint.color = horrorDimTextColor(defaultTextColor, currentKeyboardBackgroundColor, horrorTextEffect.dim)
                    (mainKey && signalLossKeyEffectActive) && signalLossTextEffect.intensity > 0f -> textPaint.color = defaultTextColor
                    (mainKey && rgbKeyEffectActive) -> textPaint.color = rgbTextColor(key, horrorTimeMs)
                    (mainKey && encryptedKeyEffectActive) && effectColors.encrypted != null -> textPaint.color = EffectColorResolver.encrypted(effectColors, defaultTextColor)
                    (mainKey && aresKeyEffectActive) && horrorIntensity > 0f -> textPaint.color = horrorTextColor(
                        horrorIntensity,
                        EffectColorResolver.aresBright(effectColors),
                        EffectColorResolver.aresStain(effectColors, isDarkColor(effectKeyColor))
                    )
                    else -> textPaint.color = defaultTextColor
                }
                val drawAresShadow = (mainKey && aresKeyEffectActive) && horrorIntensity > 0f
                if (drawAresShadow) {
                    // Halo defaults to the historic #CCFF1A1A; a custom Ares color tints it to match.
                    val aresGlow = if (effectColors.ares != null) {
                        (0xCC shl 24) or (EffectColorResolver.aresBright(effectColors) and 0x00FFFFFF)
                    } else Color.parseColor("#CCFF1A1A")
                    textPaint.setShadowLayer((2.5f + horrorIntensity * 6f) * density, 0f, 0f, aresGlow)
                }
                keyStyle.fontFamily?.let { textPaint.typeface = keyStyle.resolveTypeface(originalTypeface) }
                    ?: keyStyle.fontStyle?.let { textPaint.typeface = keyStyle.resolveTypeface(originalTypeface) }
                textPaint.typeface = resolveKeyboardSymbolTypeface(label, textPaint.typeface ?: originalTypeface)
                if (themeEditorMode && keyStyle.fontSizeSp != null) {
                    textPaint.textSize = keyStyle.fontSizeSp * density
                } else if (isArrow) {
                    textPaint.textSize = minOf(keyTextSizeSp * density, (arrowRowHeightPx() * 0.52f).coerceAtLeast(10f * density))
                }
                if (key == KEY_ENTER && !themeEditorMode) {
                    textPaint.textSize = keyFontSize * 1.18f
                }
                if (key == ' ' && spacebarCustomTextEnabled) {
                    textPaint.textSize = spacebarCustomTextSizeSp * density
                }
                textPaint.letterSpacing = keyStyle.letterSpacingEm ?: 0f
                if (key == ' ') {
                    val maxTextWidth = rect.width() * 0.82f
                    val measured = textPaint.measureText(label).coerceAtLeast(1f)
                    if (measured > maxTextWidth) {
                        textPaint.textSize = (keyFontSize * (maxTextWidth / measured)).coerceAtLeast(11f * density)
                    }
                }
                if (key == KEY_SHIFT && symbolMode) {
                    val maxTextWidth = rect.width() * 0.80f
                    val measured = textPaint.measureText(label).coerceAtLeast(1f)
                    if (measured > maxTextWidth) {
                        textPaint.textSize = (keyFontSize * (maxTextWidth / measured)).coerceAtLeast(9f * density)
                    }
                }
                if (key == KEY_TERMINAL_CTRL) {
                    // "Ctrl"/"Ctrl*" is a multi-char label on a single-unit key; scale it
                    // down so it fits inside the key instead of overflowing the edges.
                    val maxTextWidth = rect.width() * 0.74f
                    val measured = textPaint.measureText(label).coerceAtLeast(1f)
                    if (measured > maxTextWidth) {
                        textPaint.textSize = (keyFontSize * (maxTextWidth / measured)).coerceAtLeast(8f * density)
                    }
                }
                val labelRect = if (isBottomActionKey(key) || isNumberRowKey) visualRect else rect
                val textX = labelRect.centerX()
                val numberHint = if (showNumberRowSymbolHints && isNumberRowKey) NUMBER_ROW_SHIFT_SYMBOLS[key] else null
                val letterSymbolHint = if (holdLettersForSymbolsEnabled && !symbolMode && key.isLetter()) customHoldSymbols[key.lowercaseChar()]?.firstOrNull() ?: LETTER_HOLD_SYMBOLS[key.lowercaseChar()] else null
                // Match the existing corner-hint language: the period keeps its normal label,
                // while the enabled long-press Web Panel gets a small globe hint in the corner.
                // Do not use the emoji globe here: Android renders it as a platform-colored
                // bitmap glyph, which ignores the keyboard theme. Draw the globe as a small
                // monochrome vector-like mark below so it inherits the hint color and glow.
                val periodWebHint = key == '.' && webPanelPeriodHoldEnabled && !symbolMode && !themeEditorMode
                val textY = labelRect.centerY() + textOffset
                val showSpeechStatus = key == ' ' && (speechProcessing || speechListening || speechWaveformDemo)
                if (showSpeechStatus) {
                    // Spacebar shows speech status instead of its label/hints.
                } else if ((mainKey && signalLossKeyEffectActive) && signalLossTextEffect.intensity > 0f) {
                    drawSignalLossText(canvas, label, textX, textY, defaultTextColor, signalLossTextEffect, density)
                } else {
                    val onset = if (!mainKey || penumbra.isEmpty()) null else penumbra[key]
                    if (glowKey && key.isLetter()) {
                        val ink = textPaint.color
                        textPaint.color = blendToward(ink, breathTint, .68f * breathLevel)
                        textPaint.setShadowLayer(4f * density, 0f, 0f, breathEdge.color)
                        canvas.drawText(label, textX, textY, textPaint)
                        textPaint.clearShadowLayer()
                        textPaint.color = ink
                    } else if (onset == null) canvas.drawText(label, textX, textY, textPaint)
                    else {
                        val t = ((pulseTime - onset) / 510f).coerceIn(0f, 1f)
                        val fade = ((1f - t) / .88f).coerceAtMost(1f)
                        val power = (.72f + .28f * (t / .12f).coerceAtMost(1f)) * fade * fade * (3f - 2f * fade)
                        val ink = textPaint.color
                        val dx = (t * 4f - 1.2f) * density
                        textPaint.color = android.graphics.Color.BLACK
                        textPaint.setShadowLayer(8f * density, dx, -.6f * density, Color.argb((160 * power).toInt(), 255,255,255))
                        canvas.drawText(label, textX, textY, textPaint)
                        textPaint.setShadowLayer(2.2f * density, dx * .3f, 0f, Color.argb((240 * power).toInt(), 255,255,255))
                        canvas.drawText(label, textX, textY, textPaint)
                        textPaint.clearShadowLayer()
                        textPaint.color = android.graphics.Color.argb((Color.alpha(ink) * (1f - power)).toInt(), Color.red(ink), Color.green(ink), Color.blue(ink))
                        canvas.drawText(label, textX, textY, textPaint)
                        textPaint.color = ink
                    }
                }

                if (numberHint != null || letterSymbolHint != null || periodWebHint) {
                    val hint = numberHint ?: letterSymbolHint
                    val savedSize = textPaint.textSize
                    val savedColor = textPaint.color
                    val savedTypeface = textPaint.typeface
                    val savedAlign = textPaint.textAlign
                    val hintRect = visualRect
                    // Number hints only use the smaller/lighter corner style while the
                    // digit is a floating label; on a drawn keycap they match letter hints.
                    val isLetterHint = letterSymbolHint != null || shouldDrawKeyShape
                    val hintSize = if (isLetterHint) {
                        (keyFontSize * 0.40f).coerceIn(7f * density, 11f * density)
                    } else {
                        (keyFontSize * 0.34f).coerceIn(6f * density, 9.5f * density)
                    }
                    val hintBlend = if (isLetterHint) 0.42f else 0.52f
                    val autoHintColor = blendToward(defaultTextColor, if (shouldDrawKeyShape) paint.color else currentKeyboardBackgroundColor, hintBlend)
                    val hintColor = if (themeUsesAdaptiveColors()) autoHintColor else keyboardTheme.keyHintColor ?: autoHintColor
                    textPaint.textSize = hintSize
                    textPaint.color = hintColor
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    textPaint.textAlign = Paint.Align.RIGHT
                    val padX = if (isLetterHint) 5.5f * density else 3.0f * density
                    val padY = if (isLetterHint) 3.5f * density else 1.0f * density
                    if (periodWebHint) {
                        drawThemedWebHint(canvas, hintRect.right - padX, hintRect.top + hintSize * 0.58f + padY, hintSize * 0.38f, hintColor)
                    } else if (hint != null) {
                        canvas.drawText(hint.toString(), hintRect.right - padX, hintRect.top + hintSize + padY, textPaint)
                    }
                    textPaint.textAlign = savedAlign
                    textPaint.textSize = savedSize
                    textPaint.color = savedColor
                    textPaint.typeface = savedTypeface
                }
                if (key == KEY_SYM && symbolKeyEmojiLongPressEnabled && !symbolMode) {
                    val savedSize = textPaint.textSize
                    val savedColor = textPaint.color
                    val savedTypeface = textPaint.typeface
                    val savedAlign = textPaint.textAlign
                    val emojiHintSize = (keyFontSize * 0.48f).coerceIn(9f * density, 13f * density)
                    val emojiHintColor = blendToward(defaultTextColor, if (shouldDrawKeyShape) paint.color else currentKeyboardBackgroundColor, 0.36f)
                    textPaint.textSize = emojiHintSize
                    textPaint.color = if (themeUsesAdaptiveColors()) emojiHintColor else keyboardTheme.keyHintColor ?: emojiHintColor
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText("☻", visualRect.right - 5.5f * density, visualRect.top + emojiHintSize + 3.5f * density, textPaint)
                    textPaint.textAlign = savedAlign
                    textPaint.textSize = savedSize
                    textPaint.color = savedColor
                    textPaint.typeface = savedTypeface
                }
                if (key == ' ') {
                    fun drawSpacebarSectionFeedback(section: Int) {
                        val third = visualRect.width() / 3f
                        val left = visualRect.left + third * section
                        val sectionRect = RectF(left, visualRect.top, left + third, visualRect.bottom)
                        val feedbackStyle = themeStyleForToken(KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK)
                        val fallback = if (themeUsesAdaptiveColors()) adaptiveKeyHighlightPaint.color else Color.parseColor("#997DD3FC")
                        val feedbackPaint = Paint(keyHighlightPaint).apply {
                            color = feedbackStyle.pressedFillColor ?: feedbackStyle.fillColor ?: fallback
                        }
                        canvas.drawRoundRect(sectionRect, keyCornerRadius, keyCornerRadius, feedbackPaint)
                    }
                    if (settingsSpacebarHoldEnabled) {
                        if (settingsSpacebarHoldArmed) {
                            drawSpacebarSectionFeedback(SPACE_SECTION_LEFT)
                        }
                    }
                    if (cursorLensEnabled) {
                        if (cursorSpacebarHoldArmed || cursorDragActive) {
                            drawSpacebarSectionFeedback(SPACE_SECTION_MIDDLE)
                        }
                    }
                    if (speechToTextSpacebarSectionEnabled) {
                        if (micSpacebarHoldArmed) {
                            drawSpacebarSectionFeedback(SPACE_SECTION_RIGHT)
                        }
                    }
                }
                if (key == ' ' && settingsSpacebarHoldEnabled && !showSpeechStatus) {
                    val savedSize = textPaint.textSize
                    val savedColor = textPaint.color
                    val savedTypeface = textPaint.typeface
                    val savedAlign = textPaint.textAlign
                    val settingsHintSize = (keyFontSize * 0.48f).coerceIn(9f * density, 13f * density)
                    val settingsHintColor = blendToward(defaultTextColor, if (shouldDrawKeyShape) paint.color else currentKeyboardBackgroundColor, 0.36f)
                    textPaint.textSize = settingsHintSize
                    textPaint.color = if (themeUsesAdaptiveColors()) settingsHintColor else keyboardTheme.keyHintColor ?: settingsHintColor
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    textPaint.textAlign = Paint.Align.LEFT
                    // Settings hint: gear icon (matches the ☻ emoji-hint style) or "Set" text per user choice
                    canvas.drawText(if (spacebarHintIconsEnabled) "⚙" else "Set", visualRect.left + 7f * density, visualRect.top + settingsHintSize + 4f * density, textPaint)
                    textPaint.textAlign = savedAlign
                    textPaint.textSize = savedSize
                    textPaint.color = savedColor
                    textPaint.typeface = savedTypeface
                }
                if (key == ' ' && speechToTextSpacebarSectionEnabled && !showSpeechStatus) {
                    val savedSize = textPaint.textSize
                    val savedColor = textPaint.color
                    val savedTypeface = textPaint.typeface
                    val savedAlign = textPaint.textAlign
                    val micHintSize = (keyFontSize * 0.48f).coerceIn(9f * density, 13f * density)
                    val micHintColor = blendToward(defaultTextColor, if (shouldDrawKeyShape) paint.color else currentKeyboardBackgroundColor, 0.36f)
                    textPaint.textSize = micHintSize
                    textPaint.color = if (themeUsesAdaptiveColors()) micHintColor else keyboardTheme.keyHintColor ?: micHintColor
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    // Mic hint: a drawn monochrome mic glyph (matches the ⚙ weight) or "Mic" text per user choice
                    if (spacebarHintIconsEnabled) {
                        val box = micHintSize * 1.2f
                        val gcx = visualRect.right - 7f * density - box / 2f
                        val gcy = visualRect.top + 4f * density + box / 2f
                        drawMicGlyph(canvas, gcx, gcy, box, textPaint.color)
                    } else {
                        textPaint.textAlign = Paint.Align.RIGHT
                        canvas.drawText("Mic", visualRect.right - 7f * density, visualRect.top + micHintSize + 4f * density, textPaint)
                    }
                    textPaint.textAlign = savedAlign
                    textPaint.textSize = savedSize
                    textPaint.color = savedColor
                    textPaint.typeface = savedTypeface
                }
                if (showSpeechStatus && speechProcessing) {
                    drawTranscribing(canvas, visualRect, density, defaultTextColor)
                } else if (showSpeechStatus) {
                    val amps = if (speechListening) speechAmplitudes.toList() else demoWaveAmplitudes()
                    drawSpeechWaveform(canvas, visualRect, density, amps)
                }
                if (drawAresShadow) {
                    textPaint.clearShadowLayer()
                }
                textPaint.textSize = keyFontSize
                textPaint.color = originalColor
                textPaint.typeface = originalTypeface
                textPaint.letterSpacing = originalLetterSpacing
            }
            if ((mainKey && livingKeyEffectActive)) canvas.restore()
        }

        if (!skipGestureTrail && swipeIntent?.active == true) drawGestureTrail(canvas)
        if (layoutBlockEditorMode) drawLayoutBlockEditorOverlay(canvas, density)
        if (debugMode && showDebugOverlay) drawDebugOverlay(canvas, density)
        if (debugMode && showTouchDots) drawTouchDots(canvas, density)
        if (cursorControlListener == null) drawCursorLens(canvas, density)
        drawLongPressPopup(canvas, density)
        val needsAnimationFrame = breathing || penumbra.isNotEmpty() || showScrollingTextRow || (debugMode && showTouchDots && touchDots.isNotEmpty()) ||
            (keyEffectActive && horrorRipples.isNotEmpty()) || encryptedKeyEffectActive || rgbKeyEffectActive || livingKeyEffectActive
        if (needsAnimationFrame) {
            // Animate at the user-selected frame interval instead of every vsync; the
            // keyboard repaints fully per frame, so an unthrottled loop (vsync is
            // 120fps on current Pixels) causes device-wide jank whenever an effect
            // or the scrolling row is enabled — and ripples fire on every keypress.
            val frameDelayMs = when {
                keyEffectActive && horrorRipples.isNotEmpty() -> effectFrameDelayMs
                livingKeyEffectActive || penumbra.isNotEmpty() -> effectFrameDelayMs
                breathing || rgbKeyEffectActive -> maxOf(RGB_FRAME_MS, effectFrameDelayMs)
                encryptedKeyEffectActive -> maxOf(ENCRYPTED_FRAME_MS, effectFrameDelayMs)
                else -> maxOf(IDLE_ANIMATION_FRAME_MS, effectFrameDelayMs)
            }
            removeCallbacks(animationTickRunnable)
            postDelayed(animationTickRunnable, frameDelayMs)
        }
    }


    private fun startCursorLens(x: Float, y: Float, haptic: Boolean) {
        cursorDragActive = true
        cursorSpacebarHoldArmed = true
        if (haptic) performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        cursorDragLastStep = 0
        repeatHandler.removeCallbacks(longPressRunnable)
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        cursorLensContext = cursorControlListener?.onCursorLensRequested()
        Log.d("EvoKBCursorLens", "startCursorLens context=${cursorLensContext != null} x=$x y=$y")
        cursorLensAnchorX = x
        cursorLensAnchorY = y
        cursorControlListener?.onCursorLensChanged(cursorLensContext, x)
        parent?.requestDisallowInterceptTouchEvent(true)
        invalidate()
    }

    private fun maybeStartOrUpdateCursorDrag(x: Float, y: Float): Boolean {
        if (!cursorLensEnabled || pressedKey != ' ' || spacebarDownSection != SPACE_SECTION_MIDDLE || calibrationMode || themeEditorMode) return false
        val density = resources.displayMetrics.density
        val dx = x - cursorDragStartX
        val dy = y - cursorDragStartY
        if (!cursorDragActive) {
            val startThreshold = CURSOR_DRAG_START_DP * density
            if (kotlin.math.abs(dx) < startThreshold || kotlin.math.abs(dx) < kotlin.math.abs(dy) * 1.15f) return false
            startCursorLens(x, y, haptic = true)
        }
        val stepSize = (cursorDragStepDp * density).coerceAtLeast(1f)
        val currentStep = (dx / stepSize).toInt()
        val delta = currentStep - cursorDragLastStep
        if (delta != 0) {
            cursorLensContext = cursorControlListener?.onCursorDrag(delta) ?: cursorLensContext
            cursorDragLastStep = currentStep
        }
        cursorLensAnchorX = x
        cursorLensAnchorY = y
        cursorControlListener?.onCursorLensChanged(cursorLensContext, x)
        invalidate()
        return true
    }

    private fun clearCursorDragState() {
        cursorDragActive = false
        cursorDragLastStep = 0
        cursorLensContext = null
        cursorControlListener?.onCursorLensHidden()
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun drawCursorLens(canvas: Canvas, density: Float) {
        val context = cursorLensContext ?: return
        // Recolor the shared lens template paints from the active theme each draw. An explicit
        // cursorLensColor pick wins; otherwise fall back to the panel/popup tokens so the lens
        // belongs to the same themed family as Emoji/Clipboard/Notes instead of a fixed default
        // bubble. Null (no panel theming active either) keeps the built-in dark bubble.
        val panelFill = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE).fillColor?.takeIf { Color.alpha(it) > 0 }
        val themedLensFill = keyboardTheme.cursorLensColor ?: panelFill
        if (themedLensFill != null) {
            cursorLensPaint.color = themedLensFill
            val onLens = readableTextColorFor(themedLensFill)
            val panelActionFill = themeStyleForToken(KeyThemeTokens.PANEL_ACTION).fillColor?.takeIf { Color.alpha(it) > 0 }
            cursorLensAccentPaint.color = panelActionFill ?: onLens
            cursorLensTextPaint.color = onLens
        } else {
            cursorLensPaint.color = cursorLensDefaultFill
            cursorLensAccentPaint.color = cursorLensDefaultAccent
            cursorLensTextPaint.color = Color.WHITE
        }
        val beforeRaw = context.before.takeLast(10).replace("\n", "↵")
        val afterRaw = context.after.take(10).replace("\n", "↵")
        val before = if (beforeRaw.isBlank()) "·" else beforeRaw
        val after = if (afterRaw.isBlank()) "·" else afterRaw
        val label = "$before│$after"
        cursorLensTextPaint.textSize = (cursorLensTextSizeSp * density).coerceAtLeast(14f * density)
        val padX = 14f * density
        val lensW = (cursorLensTextPaint.measureText(label) + padX * 2f).coerceIn(112f * density, width - 16f * density)
        val lensH = 54f * density
        val left = (cursorLensAnchorX - lensW / 2f).coerceIn(8f * density, width - lensW - 8f * density)
        // Keep the lens at the very top of the IME surface so it sits as close as
        // Android allows to the app's text field, instead of floating over Space.
        val top = cursorLensTopOffsetDp * density
        val rect = RectF(left, top, left + lensW, top + lensH)
        canvas.drawRoundRect(rect, 18f * density, 18f * density, cursorLensPaint)
        val caretX = rect.centerX()
        canvas.drawRoundRect(RectF(caretX - 1.5f * density, rect.top + 10f * density, caretX + 1.5f * density, rect.bottom - 10f * density), 2f * density, 2f * density, cursorLensAccentPaint)
        canvas.drawText(label, rect.centerX(), rect.centerY() - (cursorLensTextPaint.descent() + cursorLensTextPaint.ascent()) / 2f, cursorLensTextPaint)
        if (context.position >= 0 && context.total >= 0) {
            val savedSize = cursorLensTextPaint.textSize
            val savedColor = cursorLensTextPaint.color
            cursorLensTextPaint.textSize = 9f * density
            // Position counter: muted variant of the lens text color so it stays readable on a
            // themed lens fill; the exact legacy off-white is kept for the default bubble.
            cursorLensTextPaint.color =
                if (themedLensFill != null) (savedColor and 0x00FFFFFF) or (0xBF shl 24)
                else Color.parseColor("#BFE5E7EB")
            canvas.drawText("${context.position}/${context.total}", rect.centerX(), rect.bottom - 5f * density, cursorLensTextPaint)
            cursorLensTextPaint.textSize = savedSize
            cursorLensTextPaint.color = savedColor
        }
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val source = when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER -> "hover_enter"
            MotionEvent.ACTION_HOVER_MOVE -> "hover_move"
            MotionEvent.ACTION_HOVER_EXIT -> "hover_exit"
            else -> "hover_${event.actionMasked}"
        }
        logRawTouch(source, event.x, event.y, hitTest(event.x, event.y), "hover", event)
        return super.onHoverEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) cancelPanelMotion()
        val action = event.actionMasked
        val changed = event.actionIndex
        val rollover = action == MotionEvent.ACTION_POINTER_DOWN && regularKeyContact && !longPressFired &&
            !cursorDragActive && hitTest(event.getX(changed), event.getY(changed)) != null
        keyPointers.route(action, event.getPointerId(changed), rollover) { id, routedAction ->
            val index = event.findPointerIndex(id)
            val canceledUp = routedAction == MotionEvent.ACTION_UP && action != MotionEvent.ACTION_POINTER_DOWN &&
                event.flags and MotionEvent.FLAG_CANCELED != 0
            if (index < 0 || canceledUp) {
                dispatchKeyContact(event, MotionEvent.ACTION_CANCEL, 0)
            } else {
                dispatchKeyContact(event, routedAction, index)
            }
        }
        return true
    }

    private fun dispatchKeyContact(event: MotionEvent, action: Int, index: Int) {
        if (action == MotionEvent.ACTION_DOWN) regularKeyContact = false
        if (event.pointerCount == 1 && event.actionMasked == action) {
            handleKeyContact(event)
            return
        }
        // Existing panels and key handlers read event.x/y. Give them only the owning finger.
        val single = MotionEvent.obtain(event.downTime, event.eventTime, action, event.getX(index),
            event.getY(index), event.metaState)
        try {
            handleKeyContact(single)
        } finally {
            single.recycle()
        }
    }

    private fun handleKeyContact(event: MotionEvent): Boolean {
        // Consume locally before generic repeats, shortcuts, swipe input or editor dispatch.
        if (calculatorPanelOpen) {
            val hit = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> calculatorButtonRects.entries.firstOrNull { it.value.contains(event.x, event.y) }?.key
                else -> null
            }
            if (hit != calculatorPressed) {
                calculatorPressed = hit
                invalidate()
            }
            if (handleCalculatorDisplay(event)) return true
        }
        if (handleQueryContact(event)) return true
        if (layoutBlockEditorMode) return handleLayoutBlockEditorTouch(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                logRawTouch("raw_down", event.x, event.y, hitTest(event.x, event.y), "start", event)
                // Side Dock handle first: the collapse/move controls must win over every
                // panel/layer so the user can always escape the docked layout.
                if (sideDockActive && handleDockHandleDown(event.x, event.y)) return true
                boardSwipeDownX = event.x
                boardSwipeDownY = event.y
                boardSwipeDownTime = event.eventTime
                if (terminalPanelOpen) beginPanelDrag(event, terminalScroller)
                if (terminalPanelOpen && handleTerminalDown(event.x, event.y)) return true
                if (terminalSymbolsPanelOpen && handleTerminalSymbolsDown(event)) return true
                if (calculatorPanelOpen) return true
                if (writerPanelOpen) {
                    handleWriterDown(event.x, event.y, event.eventTime)
                    return true
                }
                if (trackpadPanelOpen) {
                    handleTrackpadDown(event.x, event.y)
                    return true
                }
                if (webPanelOpen) {
                    handleWebPanelDown(event.x, event.y)
                    return true
                }
                if (clipboardPanelOpen) beginPanelDrag(event, clipboardScroller)
                if (clipboardPanelOpen && handleToolbarOrClipboardDown(event.x, event.y)) return true
                if (notesPanelOpen) beginPanelDrag(event, notesScroller)
                if (notesPanelOpen && handleNotesPanelDown(event.x, event.y)) return true
                if (dictionaryPanelOpen) beginPanelDrag(event, dictionaryScroller)
                if (dictionaryPanelOpen && handleDictionaryPanelDown(event.x, event.y)) return true
                if (symbolMode && scrollableSymbolsEnabled) beginPanelDrag(event, scrollableSymbolsPanelScroller)
                if (symbolMode && scrollableSymbolsEnabled && handleScrollableSymbolsPanelDown(event.x, event.y)) return true
                if (emojiPanelOpen) beginPanelDrag(event, emojiScroller)
                if (emojiPanelOpen && handleEmojiDown(event.x, event.y)) return true
                if (handleDebugOptionsDown(event.x, event.y)) return true
                if (handleSuggestionDown(event.x, event.y)) return true
                if (handleTerminalDown(event.x, event.y)) return true
                if (handleEmojiDown(event.x, event.y)) return true
                if (handleToolbarOrClipboardDown(event.x, event.y)) return true
                repeatHandler.removeCallbacks(longPressRunnable)
                repeatHandler.removeCallbacks(enterLongPressRunnable)
                repeatHandler.removeCallbacks(shiftHoldRunnable)
                longPressFired = false
                settingsSpacebarHoldArmed = false
                cursorSpacebarHoldArmed = false
                micSpacebarHoldArmed = false
                keyCommittedOnDown = false
                pressedKey = hitTest(event.x, event.y)
                if (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_PENUMBRA_KEYS && !themeEditorMode && !calibrationMode) {
                    pressedKey?.takeIf { it.isLetter() }?.let { penumbra[it] = android.os.SystemClock.uptimeMillis() }
                }
                regularKeyContact = pressedKey != null && !themeEditorMode && !calibrationMode &&
                    !(symbolMode && scrollableSymbolsEnabled)
                spacebarDownSection = if (pressedKey == ' ') spacebarSectionFor(event.x) else SPACE_SECTION_LEFT
                symbolScrollDownX = event.x
                symbolScrollDownY = event.y
                symbolScrollStartOffsetPx = symbolScrollOffsetPx
                symbolScrollActive = false
                symbolScrollMoved = false
                cursorDragStartX = event.x
                cursorDragStartY = event.y
                cursorDragLastStep = 0
                cursorDragActive = false
                cursorLensContext = null
                val pk = pressedKey
                val holdSymbolCandidate = pk?.let { holdSymbolForLetter(it) } != null
                val gestureCandidate = beginGestureTrace(event.x, event.y, event.eventTime)
                if (!calibrationMode && !gestureCandidate && pk == KEY_ENTER && enterLongPressBehavior != KeyboardPrefs.ENTER_LONG_PRESS_OFF) {
                    repeatHandler.postDelayed(enterLongPressRunnable, longPressDelayMs)
                }
                if (!calibrationMode && !gestureCandidate && pk == KEY_SHIFT && !symbolMode &&
                    shiftHoldAction != KeyboardPrefs.SHIFT_ACTION_NONE) {
                    repeatHandler.postDelayed(shiftHoldRunnable, longPressDelayMs)
                }
                if (!calibrationMode && !gestureCandidate && holdDeleteEnabled && pk == KEY_BACKSPACE) {
                    startDeleteRepeat()
                } else if (!calibrationMode && pk != null) {
                    val spaceSettingsHoldCandidate = pk == ' ' && spacebarDownSection == SPACE_SECTION_LEFT && settingsSpacebarHoldEnabled
                    val spaceCursorLensHoldCandidate = pk == ' ' && spacebarDownSection == SPACE_SECTION_MIDDLE && cursorLensEnabled
                    val spaceMicHoldCandidate = pk == ' ' && spacebarDownSection == SPACE_SECTION_RIGHT && speechToTextSpacebarSectionEnabled
                    val symEmojiHoldCandidate = pk == KEY_SYM && symbolKeyEmojiLongPressEnabled && !symbolMode
                    val terminalSymbolsHoldCandidate = pk == KEY_TERMINAL_CTRL && terminalSymbolsKeyEnabled
                    val webPanelHoldCandidate = webPanelLongPressCandidate(pk)
                    if (spaceSettingsHoldCandidate || spaceCursorLensHoldCandidate || spaceMicHoldCandidate || symEmojiHoldCandidate || terminalSymbolsHoldCandidate || webPanelHoldCandidate || holdSymbolCandidate || longPressAlternatesForKey(pk).isNotEmpty()) {
                        // Hold-symbol popups keep a floor so fast typists don't trigger them.
                        val delay = if (holdSymbolCandidate) maxOf(HOLD_SYMBOL_LONG_PRESS_DELAY_MS, longPressDelayMs) else longPressDelayMs
                        repeatHandler.postDelayed(longPressRunnable, delay)
                    } else if (!gestureCandidate && shouldCommitOnDown(pk)) {
                        commitResolvedKeyOnDown(pk, event.x, event.y)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                // The clipboard long press hands off to the IME, which closes the panel to put
                // its confirm card above the keys. The finger is still down over what are now
                // keys, so the rest of the gesture must be swallowed rather than fall through
                // to key handling.
                if (clipboardLongPressFired) return true
                if (terminalPanelOpen || terminalSymbolsPanelOpen || clipboardPanelOpen || notesPanelOpen || dictionaryPanelOpen || emojiPanelOpen || (symbolMode && scrollableSymbolsEnabled)) {
                    trackPanelDrag(event)
                }
                if (writerPanelOpen) {
                    handleWriterMove(event.x, event.y, event.eventTime)
                    return true
                }
                if (trackpadPanelOpen) {
                    handleTrackpadMove(event.x, event.y)
                    return true
                }
                // The token grid does not scroll, so a drag inside the panel is just a
                // slide off the pressed button — swallow it and let ACTION_UP decide.
                if (webPanelOpen) return true
                if (handleTerminalMove(event.x, event.y)) return true
                if (handleTerminalSymbolsMove(event.x, event.y)) return true
                if (handleClipboardPanelMove(event.x, event.y)) return true
                if (handleNotesPanelMove(event.x, event.y)) return true
                if (handleDictionaryPanelMove(event.x, event.y)) return true
                if (symbolMode && scrollableSymbolsEnabled && handleScrollableSymbolsPanelMove(event.x, event.y)) return true
                if (handleEmojiMove(event.x, event.y)) return true
                if (handleScrollableSymbolMove(event.x, event.y)) return true
                if (longPressFired && longPressAlternates.isNotEmpty()) {
                    updateLongPressSelection(event.x, event.y)
                    invalidate()
                    return true
                }
                if (swipeIntent != null && !keyPointers.overlapped && !longPressFired) {
                    for (i in 0 until event.historySize) {
                        updateGestureTrace(event.getHistoricalX(i), event.getHistoricalY(i),
                            event.getHistoricalEventTime(i))
                    }
                    updateGestureTrace(event.x, event.y, event.eventTime)
                    if (swipeIntent?.active == true) invalidateOverlayOnly()
                    return true
                }
                if (maybeStartOrUpdateCursorDrag(event.x, event.y)) return true
            }
            MotionEvent.ACTION_UP -> {
                var tapX = event.x
                var tapY = event.y
                if (terminalPanelOpen || terminalSymbolsPanelOpen || clipboardPanelOpen || notesPanelOpen || dictionaryPanelOpen || emojiPanelOpen || (symbolMode && scrollableSymbolsEnabled)) {
                    trackPanelDrag(event)
                }
                logRawTouch("raw_up", tapX, tapY, hitTest(tapX, tapY), "pressed=${pressedKey?.let { keyDebugLabel(it) } ?: "none"}", event)
                repeatHandler.removeCallbacks(longPressRunnable)
                repeatHandler.removeCallbacks(enterLongPressRunnable)
                repeatHandler.removeCallbacks(shiftHoldRunnable)
                if (terminalPanelOpen && handleTerminalUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (terminalSymbolsPanelOpen && handleTerminalSymbolsUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (calculatorPanelOpen && handleCalculatorUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (writerPanelOpen) {
                    handleWriterUp(tapX, tapY, event.eventTime)
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (trackpadPanelOpen) {
                    handleTrackpadUp(tapX, tapY)
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (webPanelOpen) {
                    handleWebPanelUp(tapX, tapY)
                    pressedKey = null
                    longPressFired = false
                    keyCommittedOnDown = false
                    invalidate()
                    return true
                }
                // Consume the release of a fired clipboard long press before the panel-open
                // check: the listener may already have closed the panel (the save-as-note
                // confirm card does), and without this the release would hit-test a key.
                if (clipboardLongPressFired) {
                    repeatHandler.removeCallbacks(clipboardLongPressRunnable)
                    clipboardLongPressFired = false
                    clipboardLongPressId = null
                    clipboardPanelMoved = false
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (clipboardPanelOpen && handleToolbarOrClipboardUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (notesPanelOpen && handleNotesPanelUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (dictionaryPanelOpen && handleDictionaryPanelUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (symbolMode && scrollableSymbolsEnabled && handleScrollableSymbolsPanelUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (emojiPanelOpen && handleEmojiUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (handleSuggestionUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (handleDebugOptionsUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (themeEditorMode && selectBlockThemeTarget(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (handleTerminalUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (handleEmojiUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (handleToolbarOrClipboardUp(tapX, tapY)) {
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (symbolScrollMoved) {
                    pressedKey = null
                    symbolScrollActive = false
                    symbolScrollMoved = false
                    clearGestureTrace()
                    clearLongPressState()
                    stopDeleteRepeat()
                    keyCommittedOnDown = false
                    invalidate()
                    return true
                }
                if (cursorDragActive) {
                    clearCursorDragState()
                    clearGestureTrace()
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                if (!keyPointers.overlapped && handleBoardSwipeAction(tapX, tapY, event.eventTime)) {
                    clearGestureTrace()
                    clearLongPressState()
                    stopDeleteRepeat()
                    keyCommittedOnDown = false
                    pressedKey = null
                    longPressFired = false
                    invalidate()
                    return true
                }
                val anchorTap = !longPressFired && (swipeIntent != null || regularKeyContact && keyPointers.overlapped)
                finishGestureTrace(tapX, tapY, event.eventTime)?.let { capture ->
                    clearLongPressState()
                    stopDeleteRepeat()
                    keyCommittedOnDown = false
                    pressedKey = null
                    longPressFired = false
                    onGestureCapture?.invoke(capture)
                    invalidate()
                    return true
                }
                if (anchorTap) {
                    tapX = boardSwipeDownX
                    tapY = boardSwipeDownY
                }
                val visualKey = hitTest(tapX, tapY) ?: pressedKey
                val skippedSingleBackspace = visualKey == KEY_BACKSPACE && stopDeleteRepeat()
                val wasLongPress = longPressFired
                val longPressOutput = if (wasLongPress) longPressAlternates.getOrNull(longPressSelectedIndex) else null
                clearLongPressState()
                pressedKey = null
                invalidate()

                if (skippedSingleBackspace) return true
                if (wasLongPress) {
                    val registered = longPressOutput?.let { keyListener?.onKey(it) } == true
                    logInteraction(tapX, tapY, visualKey, longPressOutput, registered, source = "long")
                    return true
                }
                if (keyCommittedOnDown) {
                    keyCommittedOnDown = false
                    pressedKey = null
                    invalidate()
                    return true
                }

                if (visualKey == null) {
                    logInteraction(tapX, tapY, null, null, false, source = "board")
                }
                visualKey?.let { key ->
                    val rect = keyBounds[key]
                    if (showTouchDots) addTouchDot(tapX, tapY, keyDebugLabel(key))
                    if ((keyboardTheme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS || keyboardTheme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS || keyboardTheme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS || keyboardTheme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS) && !themeEditorMode && !wasLongPress) {
                        val rippleX = rect?.centerX() ?: tapX
                        val rippleY = rect?.centerY() ?: tapY
                        val now = if (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS) android.os.SystemClock.uptimeMillis() else System.currentTimeMillis()
                        horrorRipples.add(HorrorRipple(key, rippleX, rippleY, now, horrorSeedFor(key, now)))
                        while (horrorRipples.size > 6) horrorRipples.removeAt(0)
                    }
                    if (themeEditorMode) {
                        val token = themeTokenForKey(key)
                        selectedThemeToken = token
                        themeSelectionListener?.invoke(token, displayLabelForKey(key))
                        return true
                    }
                    if (calibrationMode) {
                        if (rect != null) {
                            calibrationTapListener?.onCalibrationTap(
                                key, tapX, tapY, rect.centerX(), rect.centerY()
                            )
                        }
                    } else {
                        val resolved = touchModel?.takeIf { it.isCalibrated }
                            ?.resolveKey(tapX, tapY, keyBounds, key)
                            ?: key
                        if (debugMode) {
                            lastDebugMessage = buildDebugMessage(key, resolved, tapX, tapY)
                        }
                        val registered = fireKey(resolved)
                        logInteraction(tapX, tapY, key, resolved, registered, source = "up")
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                clearTrailEffects()
                logRawTouch("raw_cancel", event.x, event.y, pressedKey, "cancel", event)
                repeatHandler.removeCallbacks(clipboardLongPressRunnable)
                clipboardLongPressFired = false
                clipboardLongPressId = null
                repeatHandler.removeCallbacks(longPressRunnable)
                repeatHandler.removeCallbacks(enterLongPressRunnable)
                repeatHandler.removeCallbacks(shiftHoldRunnable)
                clearLongPressState()
                clearCursorDragState()
                clearGestureTrace()
                stopDeleteRepeat()
                keyCommittedOnDown = false
                webPanelPressedToken = null
                webPanelSwallowNextUp = false
                symbolScrollActive = false
                symbolScrollMoved = false
                pressedKey = null
                invalidate()
            }
        }
        return false
    }


    private fun handleScrollableSymbolMove(x: Float, y: Float): Boolean {
        if (!symbolMode || !scrollableSymbolsEnabled || calibrationMode || themeEditorMode || layoutBlockEditorMode) return false
        val keyboardBounds = layoutBlockBounds[KeyboardPrefs.BLOCK_KEYBOARD] ?: return false
        if (!keyboardBounds.contains(x, y)) return false
        val dx = x - symbolScrollDownX
        val dy = y - symbolScrollDownY
        val threshold = 8f * resources.displayMetrics.density
        val horizontal = scrollableSymbolsOrientation == KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL
        val delta = if (horizontal) dx else dy
        if (!symbolScrollActive && kotlin.math.abs(delta) < threshold) return false
        symbolScrollActive = true
        symbolScrollMoved = true
        repeatHandler.removeCallbacks(longPressRunnable)
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        stopDeleteRepeat()
        keyCommittedOnDown = false
        pressedKey = null
        val visibleSymbolRows = 3
        val compactRows = if (scrollableSymbolsAllSymbols) {
            if (horizontal) {
                (0 until visibleSymbolRows).map { row -> ALL_KEYBOARD_SYMBOLS.filterIndexed { index, _ -> index % visibleSymbolRows == row } }
            } else {
                ALL_KEYBOARD_SYMBOLS.chunked(10)
            }
        } else {
            listOf(
                (SYM_P1_ROW0 + SYM_P2_ROW0).filter { it.isNotBlank() && it !in setOf("1st", "2nd") },
                (SYM_P1_ROW1 + SYM_P2_ROW1).filter { it.isNotBlank() && it !in setOf("1st", "2nd") },
                (SYM_P1_ROW2 + SYM_P2_ROW2).filter { it.isNotBlank() && it !in setOf("1st", "2nd") }
            )
        }
        val maxScroll = if (horizontal) {
            val contentW = keyboardBounds.width()
            val unit = contentW / 10f
            ((compactRows.maxOfOrNull { it.size } ?: 10) - 10).coerceAtLeast(0) * unit
        } else {
            val rowStep = ((keyboardBounds.height() * 0.75f) / visibleSymbolRows).coerceAtLeast(1f)
            ((compactRows.flatten().chunked(10).size - visibleSymbolRows).coerceAtLeast(0) * rowStep)
        }
        symbolScrollOffsetPx = (symbolScrollStartOffsetPx - delta).coerceIn(0f, maxScroll)
        buildKeyBounds(width.toFloat(), height.toFloat())
        invalidate()
        return true
    }

    private fun handleBoardSwipeAction(upX: Float, upY: Float, eventTime: Long): Boolean {
        if (!boardSymbolGesturesEnabled) return false
        if (calibrationMode || themeEditorMode || layoutBlockEditorMode || numberPadMode) return false
        if (terminalPanelOpen || terminalSymbolsPanelOpen || clipboardPanelOpen || notesPanelOpen || dictionaryPanelOpen || emojiPanelOpen || calculatorPanelOpen || writerPanelOpen || trackpadPanelOpen || webPanelOpen) return false
        if (longPressFired || keyCommittedOnDown) return false
        if (width <= 0 || height <= 0) return false
        val dx = upX - boardSwipeDownX
        val dy = upY - boardSwipeDownY
        val absDx = kotlin.math.abs(dx)
        val absDy = kotlin.math.abs(dy)
        val density = resources.displayMetrics.density
        val maxCrossAxis = BOARD_SWIPE_MAX_CROSS_AXIS_DP * density
        val minHorizontal = width * BOARD_SWIPE_MIN_WIDTH_FRACTION
        val edge = width * BOARD_SWIPE_EDGE_FRACTION
        val duration = (eventTime - boardSwipeDownTime).coerceAtLeast(0L)
        if (duration > BOARD_SWIPE_MAX_DURATION_MS) return false

        if (!boardSymbolGesturesEnabled || absDx < minHorizontal || absDy > maxCrossAxis) return false
        return when {
            boardSwipeDownX <= edge && dx > 0f -> { advanceSymbolStateBySwipe(); true }
            boardSwipeDownX >= width - edge && dx < 0f -> { retreatSymbolStateBySwipe(); true }
            else -> false
        }
    }

    private fun advanceSymbolStateBySwipe() {
        when {
            !symbolMode -> { symbolMode = true; symPage = 0 }
            symPage == 0 -> symPage = 1
            else -> symPage = 1
        }
        resetShiftStateForSymbolGesture()
    }

    private fun retreatSymbolStateBySwipe() {
        when {
            symbolMode && symPage == 1 -> symPage = 0
            symbolMode -> { symbolMode = false; symPage = 0 }
            else -> return
        }
        resetShiftStateForSymbolGesture()
    }

    private fun resetShiftStateForSymbolGesture() {
        // Symbol positions are fixed.
        isShifted = false
        isCapsLocked = false
        lastShiftTapMs = 0L
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestLayout()
        invalidate()
    }

    private fun drawGestureTrail(canvas: Canvas) {
        if (activePanel != null) return
        if (!gestureTrailEnabled || fireTrail || glitchTrail || penumbraTrail || gesturePoints.size < 2) return
        updateGestureTrailPaint()
        gestureTrailPath.reset()
        gestureTrailPath.moveTo(gesturePoints.first().x, gesturePoints.first().y)
        for (i in 1 until gesturePoints.size) {
            gestureTrailPath.lineTo(gesturePoints[i].x, gesturePoints[i].y)
        }
        canvas.drawPath(gestureTrailPath, gestureTrailPaint)
    }


    private fun updateGestureTrailPaint() {
        val alpha = ((gestureTrailOpacity.coerceIn(KeyboardPrefs.MIN_GESTURE_TRAIL_OPACITY, KeyboardPrefs.MAX_GESTURE_TRAIL_OPACITY) / 100f) * 255f).toInt().coerceIn(0, 255)
        val trailRgb = if (themeUsesAdaptiveColors()) {
            adaptiveGestureTrailColor(keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND)
        } else {
            gestureTrailColor
        }
        gestureTrailPaint.color = (alpha shl 24) or (trailRgb and 0x00FFFFFF)
        gestureTrailPaint.strokeWidth = gestureTrailSizeDp.coerceIn(KeyboardPrefs.MIN_GESTURE_TRAIL_SIZE_DP, KeyboardPrefs.MAX_GESTURE_TRAIL_SIZE_DP) * resources.displayMetrics.density
    }

    private fun adaptiveGestureTrailColor(backgroundColor: Int): Int {
        return grayscaleAdaptiveFill(backgroundColor, 0.70f)
    }

    /** Waveform color: user override token if set, else an adaptive accent (works in adaptive mode). */
    private fun spacebarWaveformColor(): Int {
        val override = if (keyboardTheme.enabled) keyboardTheme.perKeyStyles[KeyThemeTokens.SPACEBAR_WAVEFORM]?.fillColor else null
        return override ?: adaptiveGestureTrailColor(keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5"))
    }

    private fun demoWaveAmplitudes(): List<Float> = (0 until speechWaveBars).map { i ->
        val t = i.toFloat() / (speechWaveBars - 1)
        (0.2f + 0.7f * kotlin.math.abs(kotlin.math.sin(t * Math.PI.toFloat() * 3f))).coerceIn(0.12f, 1f)
    }

    /**
     * Draws a clean monochrome microphone glyph centered at (cx, cy) within a box
     * of height [size], to match the weight of the ⚙ settings hint instead of the
     * color emoji.
     */
    private fun drawMicGlyph(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val s = size
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        // Mic body — filled pill (capsule)
        val bodyCy = cy - 0.10f * s
        val bodyW = 0.38f * s
        val bodyH = 0.54f * s
        val body = RectF(cx - bodyW / 2f, bodyCy - bodyH / 2f, cx + bodyW / 2f, bodyCy + bodyH / 2f)
        glyphPaint.style = Paint.Style.FILL
        canvas.drawRoundRect(body, bodyW / 2f, bodyW / 2f, glyphPaint)
        // Cradle bracket, stem, and base — stroked
        glyphPaint.style = Paint.Style.STROKE
        glyphPaint.strokeWidth = (0.09f * s).coerceAtLeast(1.2f)
        val r = 0.31f * s
        canvas.drawArc(RectF(cx - r, bodyCy - r, cx + r, bodyCy + r), 25f, 130f, false, glyphPaint)
        val stemBottom = cy + 0.42f * s
        canvas.drawLine(cx, bodyCy + r, cx, stemBottom, glyphPaint)
        val baseHalf = 0.17f * s
        canvas.drawLine(cx - baseHalf, stemBottom, cx + baseHalf, stemBottom, glyphPaint)
    }

    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
    }
    private val statusFrames = arrayOf("Transcribing.", "Transcribing..", "Transcribing...")

    private fun drawTranscribing(canvas: Canvas, rect: RectF, density: Float, tint: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        val paint = statusPaint
        paint.color = tint
        paint.textSize = minOf(14f * density, rect.height() * 0.44f)
        val width = paint.measureText(statusFrames.last())
        if (width <= 0f) return
        paint.textSize *= minOf(1f, rect.width() * 0.88f / width)
        // Reserve the full ellipsis width so the word stays still between frames.
        val x = rect.centerX() - paint.measureText(statusFrames.last()) / 2f
        val y = rect.centerY() - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(statusFrames[(now / 350L % statusFrames.size).toInt()], x, y, paint)
        removeCallbacks(statusTick)
        postDelayed(statusTick, 350L - now % 350L)
    }

    private fun drawSpeechWaveform(canvas: Canvas, rect: RectF, density: Float, amps: List<Float>) {
        if (amps.isEmpty()) return
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spacebarWaveformColor()
            style = Paint.Style.FILL
        }
        val n = amps.size
        val padX = 12f * density
        val usableW = (rect.width() - padX * 2f).coerceAtLeast(1f)
        val gap = 3f * density
        val barW = ((usableW - gap * (n - 1)) / n).coerceAtLeast(1.5f * density)
        val midY = rect.centerY()
        val maxH = rect.height() * 0.66f
        val r = barW / 2f
        for (i in 0 until n) {
            val amp = amps[i].coerceIn(0f, 1f)
            val barH = (amp * maxH).coerceAtLeast(barW)
            val left = rect.left + padX + i * (barW + gap)
            canvas.drawRoundRect(left, midY - barH / 2f, left + barW, midY + barH / 2f, r, r, barPaint)
        }
    }

    private fun beginGestureTrace(x: Float, y: Float, eventTime: Long): Boolean {
        clearGestureTrace()
        if (!gestureTypingEnabled || keyPointers.overlapped || calibrationMode || themeEditorMode ||
            symbolMode || numberPadMode) return false
        val downKey = pressedKey ?: return false
        val key = downKey.lowercaseChar()
        if (!key.isLetter()) return false
        val bounds = keyBounds[downKey] ?: return false
        swipeIntent = SwipeIntent(x, y, key, minOf(bounds.width(), bounds.height()), touchSlop)
        gestureStartClockMs = eventTime
        gestureLastPointX = x
        gestureLastPointY = y
        gestureTrailLengthPx = 0f
        addGesturePoint(x, y, eventTime)
        enterGestureLetter(key, 0L)
        parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    private fun updateGestureTrace(x: Float, y: Float, eventTime: Long) {
        val intent = swipeIntent ?: return
        addGesturePoint(x, y, eventTime)
        val key = hitTest(x, y)?.lowercaseChar()
        val wasActive = intent.active
        intent.sample(x, y, key)
        if (gestureTrailEnabled && intent.active) {
            val start = if (wasActive) gesturePoints.lastIndex else 1
            if (fireTrail) depositFire(start, eventTime)
            else if (glitchTrail || penumbraTrail) {
                for (i in maxOf(1, start) until gesturePoints.size) {
                    val a = gesturePoints[i - 1]
                    val b = gesturePoints[i]
                    if (penumbraTrail) halo.stroke(a.x, a.y, b.x, b.y, eventTime)
                    else glitch.stroke(a.x, a.y, b.x, b.y, resources.displayMetrics.density, eventTime)
                }
                postInvalidateOnAnimation()
            }
        }
        if (!wasActive && intent.active) {
            repeatHandler.removeCallbacks(longPressRunnable)
            repeatHandler.removeCallbacks(enterLongPressRunnable)
        }
        if (key != null && key.isLetter()) enterGestureLetter(key, eventTime - gestureStartClockMs)
    }

    private fun depositFire(start: Int, now: Long) {
        if (width <= 0 || height <= 0) return
        val density = resources.displayMetrics.density
        val scale = maxOf(density, width / 640f, height / 420f)
        val w = (width / scale).toInt().coerceAtLeast(2)
        val h = (height / scale).toInt().coerceAtLeast(2)
        if (flameBitmap?.width != w || flameBitmap?.height != h) {
            flames = FireField(w, h)
            flameBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        val fire = flames ?: return
        val sx = w.toFloat() / width
        val sy = h.toFloat() / height
        for (i in maxOf(1, start) until gesturePoints.size) {
            val a = gesturePoints[i - 1]
            val b = gesturePoints[i]
            fire.stroke(a.x * sx, a.y * sy, b.x * sx, b.y * sy,
                maxOf(1.4f, gestureTrailSizeDp * .6f * density / scale), now)
        }
        postInvalidateOnAnimation()
    }

    private fun finishGestureTrace(x: Float, y: Float, eventTime: Long): GestureTrainingCapture? {
        val intent = swipeIntent ?: return null
        if (longPressFired || keyPointers.overlapped) {
            clearGestureTrace()
            return null
        }
        updateGestureTrace(x, y, eventTime)
        if (!intent.active) {
            clearGestureTrace()
            return null
        }
        closeGestureLetter(eventTime - gestureStartClockMs)
        val duration = (eventTime - gestureStartClockMs).coerceAtLeast(0L)
        val rawLetters = gestureVisits.map { it.letter }
        val distinctLetters = rawLetters.distinct().size
        val shouldCapture = intent.canCapture(gesturePoints.size, distinctLetters, duration,
            gestureTrailLengthPx, resources.displayMetrics.density)
        val capture = if (shouldCapture) {
            val dwells = firstDwellMap(gestureVisits)
            GestureTrainingCapture(
                points = gesturePoints.toList(),
                lettersVisited = rawLetters,
                letterDwells = dwells,
                durationMs = duration,
                trailLengthPx = gestureTrailLengthPx,
                letterVisits = gestureVisits.toList(),
                rawLetterVisits = gestureVisits.toList(),
                rawLettersVisited = rawLetters,
                rawLetterDwells = dwells,
                targetWord = null
            )
        } else null
        clearGestureTrace()
        return capture
    }

    private fun addGesturePoint(x: Float, y: Float, eventTime: Long) {
        val relativeMs = if (gesturePoints.isEmpty()) 0L else (eventTime - gestureStartClockMs).coerceAtLeast(0L)
        if (gesturePoints.isNotEmpty()) {
            gestureTrailLengthPx += hypot((x - gestureLastPointX).toDouble(), (y - gestureLastPointY).toDouble()).toFloat()
        }
        gestureLastPointX = x
        gestureLastPointY = y
        gesturePoints.add(GesturePoint(x, y, relativeMs))
    }

    private fun enterGestureLetter(letter: Char, ms: Long) {
        if (gestureCurrentLetter == letter) return
        closeGestureLetter(ms)
        gestureCurrentLetter = letter
        gestureCurrentLetterStartMs = ms
    }

    private fun closeGestureLetter(ms: Long) {
        val letter = gestureCurrentLetter ?: return
        val dwell = (ms - gestureCurrentLetterStartMs).coerceAtLeast(0L)
        gestureVisits.add(LetterVisit(letter, gestureCurrentLetterStartMs, dwell))
        gestureCurrentLetter = null
    }

    private fun firstDwellMap(visits: List<LetterVisit>): Map<Char, Long> {
        val out = linkedMapOf<Char, Long>()
        visits.forEach { visit -> if (!out.containsKey(visit.letter)) out[visit.letter] = visit.dwellMs }
        return out
    }

    private fun clearGestureTrace() {
        gesturePoints.clear()
        gestureVisits.clear()
        swipeIntent = null
        gestureStartClockMs = 0L
        gestureTrailLengthPx = 0f
        gestureCurrentLetter = null
        parent?.requestDisallowInterceptTouchEvent(false)
    }


    private fun handleLayoutBlockEditorTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                draggingLayoutBlock = nearestLayoutBlock(event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val dragged = draggingLayoutBlock ?: nearestLayoutBlock(event.y)?.also { draggingLayoutBlock = it } ?: return true
                val enabledOrder = enabledLayoutBlocks().toMutableList()
                val oldIndex = enabledOrder.indexOf(dragged)
                if (oldIndex < 0) return true
                val newIndex = insertionIndexForLayoutDrag(event.y, enabledOrder, dragged)
                if (newIndex != oldIndex) {
                    enabledOrder.removeAt(oldIndex)
                    enabledOrder.add(newIndex.coerceIn(0, enabledOrder.size), dragged)
                    val newOrder = mergeEnabledBlockOrder(enabledOrder)
                    fieldLayoutBlockOrder(newOrder)
                    buildKeyBounds(width.toFloat(), height.toFloat())
                    layoutBlockOrderChangeListener?.invoke(newOrder)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                draggingLayoutBlock = null
                invalidate()
                return true
            }
        }
        return true
    }

    private fun nearestLayoutBlock(y: Float): String? {
        if (layoutBlockBounds.isEmpty()) buildKeyBounds(width.toFloat(), height.toFloat())
        layoutBlockBounds.entries.firstOrNull { it.value.contains(width / 2f, y) }?.let { return it.key }
        return layoutBlockBounds.entries.minByOrNull { kotlin.math.abs(it.value.centerY() - y) }?.key
    }

    private fun insertionIndexForLayoutDrag(y: Float, enabledOrder: List<String>, dragged: String): Int {
        val withoutDragged = enabledOrder.filterNot { it == dragged }
        val crossedIndex = withoutDragged.indexOfFirst { block ->
            val center = layoutBlockBounds[block]?.centerY() ?: return@indexOfFirst false
            y < center
        }
        return if (crossedIndex == -1) withoutDragged.size else crossedIndex
    }

    private fun enabledLayoutBlocks(): List<String> = layoutBlockOrder.filter { layoutBlockBounds.containsKey(it) }

    private fun mergeEnabledBlockOrder(enabledOrder: List<String>): List<String> {
        val enabledSet = enabledOrder.toSet()
        val merged = mutableListOf<String>()
        var enabledIndex = 0
        layoutBlockOrder.forEach { block ->
            if (block in enabledSet) {
                merged.add(enabledOrder.getOrElse(enabledIndex) { block })
                enabledIndex++
            } else {
                merged.add(block)
            }
        }
        return (merged + KeyboardPrefs.DEFAULT_BLOCK_ORDER).distinct()
    }

    private fun fieldLayoutBlockOrder(newOrder: List<String>) {
        layoutBlockOrder = newOrder
    }

    private fun drawLayoutBlockEditorOverlay(canvas: Canvas, density: Float) {
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            color = Color.parseColor("#CC7DD3FC")
        }
        val draggingOutline = Paint(outline).apply {
            color = Color.parseColor("#FFFFD166")
            strokeWidth = 3f * density
        }
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CC0F172A") }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        layoutBlockBounds.forEach { (block, rect) ->
            val inset = 4f * density
            val r = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            canvas.drawRoundRect(r, 12f * density, 12f * density, if (block == draggingLayoutBlock) draggingOutline else outline)
            val labelText = "⋮⋮ ${layoutBlockLabel(block)}"
            val horizontalPad = 8f * density
            val handleLeft = r.left + 6f * density
            val handleRight = (handleLeft + labelPaint.measureText(labelText) + horizontalPad * 2f).coerceAtMost(r.right - 6f * density)
            val handle = RectF(handleLeft, r.top + 6f * density, handleRight, (r.top + 30f * density).coerceAtMost(r.bottom - 4f * density))
            canvas.drawRoundRect(handle, 10f * density, 10f * density, handlePaint)
            canvas.drawText(labelText, handle.left + horizontalPad, handle.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f, labelPaint)
        }
    }

    private fun layoutBlockLabel(block: String): String = when (block) {
        KeyboardPrefs.BLOCK_ACTION_BAR -> "Action"
        KeyboardPrefs.BLOCK_EMOJI_BAR -> "Emoji"
        KeyboardPrefs.BLOCK_SCROLLING_TEXT_ROW -> "Scroll"
        KeyboardPrefs.BLOCK_SUGGESTION_BAR -> "Suggest"
        KeyboardPrefs.BLOCK_NUMBER_ROW -> "Numbers"
        KeyboardPrefs.BLOCK_KEYBOARD -> "Keyboard"
        KeyboardPrefs.BLOCK_ARROW_ROW -> "Arrows"
        else -> block
    }


    private fun shouldCommitOnDown(key: Char): Boolean {
        if (themeEditorMode || calibrationMode) return false
        if (symbolMode && scrollableSymbolsEnabled && symbolOutputs.containsKey(key)) return false
        if (key == ' ' || key == KEY_ENTER || key == KEY_BACKSPACE || key == KEY_SHIFT || key == KEY_SYM || key == KEY_NUMPAD_ABC) return false
        if (key == KEY_ARROW_LEFT || key == KEY_ARROW_UP || key == KEY_ARROW_DOWN || key == KEY_ARROW_RIGHT) return false
        return longPressAlternatesForKey(key).isEmpty()
    }

    private fun commitResolvedKeyOnDown(key: Char, tapX: Float, tapY: Float) {
        val rect = keyBounds[key]
        if (showTouchDots) addTouchDot(tapX, tapY, keyDebugLabel(key))
        val magnetRescued = exactHitTest(tapX, tapY) == null
        val resolved = if (magnetRescued) {
            key
        } else {
            touchModel?.takeIf { it.isCalibrated }
                ?.resolveKey(tapX, tapY, keyBounds, key)
                ?: key
        }
        if (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS ||
            keyboardTheme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS ||
            keyboardTheme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS ||
            keyboardTheme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        ) {
            val rippleRect = keyBounds[resolved] ?: rect
            val rippleX = rippleRect?.centerX() ?: tapX
            val rippleY = rippleRect?.centerY() ?: tapY
            val now = if (keyboardTheme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS) android.os.SystemClock.uptimeMillis() else System.currentTimeMillis()
            horrorRipples.add(HorrorRipple(resolved, rippleX, rippleY, now, horrorSeedFor(resolved, now)))
            while (horrorRipples.size > 6) horrorRipples.removeAt(0)
        }
        if (debugMode) {
            lastDebugMessage = buildDebugMessage(key, resolved, tapX, tapY)
        }
        val registered = fireKey(resolved)
        logInteraction(tapX, tapY, key, resolved, registered, source = "down")
        keyCommittedOnDown = true
    }

    private fun logRawTouch(source: String, x: Float, y: Float, hitKey: Char?, note: String, event: MotionEvent? = null) {
        if (interactionLoggingSuppressed) return
        val recordingEnabled = interactionLogEnabled || DebugPrefs.isInteractionLogEnabled(context)
        if (!recordingEnabled) return
        if (!interactionLogEnabled) interactionLogEnabled = true
        val exactKey = exactHitTest(x, y)
        val magnetic = magnetKeysEnabled && hitKey != null && exactKey == null
        val label = hitKey?.let { keyDebugLabel(it) } ?: "backboard"
        val rect = hitKey?.let { keyBounds[it] }
        val centerDistance = rect?.let {
            kotlin.math.sqrt((x - it.centerX()) * (x - it.centerX()) + (y - it.centerY()) * (y - it.centerY()))
        }
        val centerText = centerDistance?.let { "center=${it.toInt()}px" } ?: "center=n/a"
        val touchText = event?.let {
            val tool = when (it.getToolType(0)) {
                MotionEvent.TOOL_TYPE_FINGER -> "finger"
                MotionEvent.TOOL_TYPE_STYLUS -> "stylus"
                MotionEvent.TOOL_TYPE_MOUSE -> "mouse"
                MotionEvent.TOOL_TYPE_ERASER -> "eraser"
                else -> "unknown"
            }
            " tool=$tool pressure=${"%.3f".format(it.pressure)} size=${"%.3f".format(it.size)} major=${it.touchMajor.toInt()} minor=${it.touchMinor.toInt()} orient=${"%.3f".format(it.orientation)}"
        } ?: ""
        val line = "$source: x=${x.toInt()} y=${y.toInt()} hit=${if (hitKey != null) "yes" else "no"} magnet=${if (magnetic) "yes" else "no"} key=$label $centerText$touchText $note"
        InteractionLogStore.record(context, line)
    }

    private fun logInteraction(tapX: Float, tapY: Float, visualKey: Char?, outputKey: Char?, registered: Boolean, source: String) {
        if (interactionLoggingSuppressed) return
        val recordingEnabled = interactionLogEnabled || DebugPrefs.isInteractionLogEnabled(context)
        if (!recordingEnabled) return
        if (!interactionLogEnabled) interactionLogEnabled = true
        val interacted = true
        val keyHit = visualKey != null
        val label = visualKey?.let { keyDebugLabel(it) } ?: "backboard"
        val rect = visualKey?.let { keyBounds[it] }
        val centerDistance = rect?.let {
            kotlin.math.sqrt((tapX - it.centerX()) * (tapX - it.centerX()) + (tapY - it.centerY()) * (tapY - it.centerY()))
        }
        val currentCenter = rect?.let { PointF(it.centerX(), it.centerY()) }
        val prev = lastInteractionKeyCenter
        val between = if (currentCenter != null && prev != null) {
            val dx = currentCenter.x - prev.x
            val dy = currentCenter.y - prev.y
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            val angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble()))
            " prev=${dist.toInt()}px ${angle.toInt()}° ${directionForAngle(angle)}"
        } else " prev=none"
        val centerText = centerDistance?.let { " center=${it.toInt()}px" } ?: " center=n/a"
        val out = outputKey?.let { keyDebugLabel(it) } ?: "none"
        val line = "${source}: interacted=${if (interacted) "yes" else "no"} key=${if (keyHit) "yes" else "no"} ${label}->${out}${centerText}${between} typed=${if (registered) "yes" else "no"}"
        InteractionLogStore.record(context, line)
        interactionLogEntries.addFirst(line)
        while (interactionLogEntries.size > 12) interactionLogEntries.removeLast()
        if (currentCenter != null) lastInteractionKeyCenter = currentCenter
        lastDebugMessage = line
        invalidate()
    }

    private fun directionForAngle(angle: Double): String {
        val normalized = (angle + 360.0) % 360.0
        return when {
            normalized >= 337.5 || normalized < 22.5 -> "E"
            normalized < 67.5 -> "SE"
            normalized < 112.5 -> "S"
            normalized < 157.5 -> "SW"
            normalized < 202.5 -> "W"
            normalized < 247.5 -> "NW"
            normalized < 292.5 -> "N"
            else -> "NE"
        }
    }

    private fun startDeleteRepeat() {
        repeatingDelete = true
        deleteRepeatFired = false
        repeatHandler.removeCallbacks(deleteRepeatRunnable)
        repeatHandler.postDelayed(deleteRepeatRunnable, DELETE_REPEAT_START_DELAY_MS)
    }

    /**
     * Panel-key parity: arms the main keyboard's hold-to-repeat loop for a ⌫ button drawn
     * inside a panel (emoji, scrollable symbols, writer, action bar). The repeat runnable
     * guards on [pressedKey], so the press must be registered as a backspace press even
     * when the panel consumed ACTION_DOWN before the main hit-test ran.
     */
    private fun armPanelBackspaceRepeat(hitKey: Char?) {
        if (!PanelKeyDispatch.shouldArmBackspaceRepeat(hitKey, holdDeleteEnabled)) return
        pressedKey = KEY_BACKSPACE
        startDeleteRepeat()
    }

    /**
     * Panel-key parity: arms the main keyboard's Enter long-press behavior for an ↵ button
     * drawn inside a panel. If the configured override fires, ACTION_UP must not also send
     * the regular tap Enter.
     */
    private fun armPanelEnterLongPress(hitKey: Char?): Boolean {
        if (!PanelKeyDispatch.shouldArmEnterLongPress(hitKey, enterLongPressBehavior)) return false
        // Panel down-handlers consume the event before the main ACTION_DOWN reset runs,
        // so clear any stale fired flag here or the release suppression misfires.
        longPressFired = false
        pressedKey = KEY_ENTER
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        repeatHandler.postDelayed(enterLongPressRunnable, longPressDelayMs)
        return true
    }

    /**
     * Stops the repeat loop. Returns true when repeat already fired, so ACTION_UP
     * should not also send a final single backspace.
     */
    private fun stopDeleteRepeat(): Boolean {
        val alreadyFired = deleteRepeatFired
        repeatingDelete = false
        deleteRepeatFired = false
        repeatHandler.removeCallbacks(deleteRepeatRunnable)
        return alreadyFired
    }

    override fun onDetachedFromWindow() {
        cancelPanelMotion()
        penumbra.clear()
        removeCallbacks(updateVideo)
        glitch.clear()
        halo.clear()
        flames = null
        flameBitmap = null
        dismissEmojiSearch()
        keyPointers.reset()
        clearGestureTrace()
        stopDeleteRepeat()
        repeatHandler.removeCallbacks(longPressRunnable)
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        clearLongPressState()
        clearCursorDragState()
        terminalCtrlArmed = false
        terminalSymbolsPanelOpen = false
        webPanelOpen = false
        webPanelPressedToken = null
        webPanelSwallowNextUp = false
        removeCallbacks(animationTickRunnable)
        closeWriterPanel(invalidateView = false)
        clearBackgroundImageCache()
        releaseSceneCache()
        super.onDetachedFromWindow()
    }

    private fun clearLongPressState() {
        longPressFired = false
        settingsSpacebarHoldArmed = false
        cursorSpacebarHoldArmed = false
        micSpacebarHoldArmed = false
        longPressKey = null
        longPressAlternates = emptyList()
        longPressSelectedIndex = 0
        longPressChoiceRects.clear()
    }

    private fun updateLongPressSelection(x: Float, y: Float) {
        longPressChoiceRects.forEachIndexed { index, rect ->
            if (rect.contains(x, y)) {
                longPressSelectedIndex = index
                return
            }
        }
        if (longPressChoiceRects.isNotEmpty()) {
            longPressSelectedIndex = longPressChoiceRects.indices.minBy { index ->
                kotlin.math.abs(longPressChoiceRects[index].centerX() - x)
            }
        }
    }

    private fun drawLongPressPopup(canvas: Canvas, density: Float) {
        val key = longPressKey ?: return
        if (longPressAlternates.isEmpty()) return
        val anchor = keyBounds[key] ?: return
        val keyboardBg = keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND
        val special = key in setOf(KEY_SHIFT, KEY_BACKSPACE, KEY_ENTER, KEY_SYM)
        // Number-row digits are themed through their row token, so their popup
        // inherits the row style the same way the keys themselves do.
        val rowToken = if (key.isDigit() && effectiveNumberRowVisible()) KeyThemeTokens.NUMBER_ROW else null
        val baseKeyStyle = if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) mergedKeyStyleFor(themeTokenForKey(key), rowToken) else KeyStyle()
        val holdToken = KeyThemeTokens.holdSymbolForKey(key)
        val holdStyle = if (keyboardTheme.enabled && !themeUsesAdaptiveColors() && holdToken != null) {
            keyboardTheme.perKeyStyles[holdToken]?.mergedWith(baseKeyStyle) ?: baseKeyStyle
        } else {
            KeyStyle()
        }
        val defaultPopupFill = defaultKeyFillFor(keyboardBg, special = special, pressed = false)
        val popupFill = holdStyle.fillColor ?: defaultPopupFill
        val selectedFill = holdStyle.pressedFillColor ?: defaultKeyFillFor(keyboardBg, special = special, pressed = true)
        val popupTextColor = holdStyle.textColor ?: readableTextColorFor(popupFill)
        val popupPaint = Paint(longPressPopupPaint).apply { color = popupFill }
        val selectedPaint = Paint(longPressPopupSelectedPaint).apply { color = selectedFill }
        val itemW = 38f * density
        val itemH = 44f * density
        val padding = 4f * density
        val totalW = itemW * longPressAlternates.size + padding * 2f
        val left = (anchor.centerX() - totalW / 2f).coerceIn(4f * density, width - totalW - 4f * density)
        val top = (anchor.top - itemH - 8f * density).coerceAtLeast(4f * density)
        val popup = RectF(left, top, left + totalW, top + itemH + padding * 2f)
        canvas.drawRoundRect(popup, 14f * density, 14f * density, popupPaint)
        drawThemeBorderIfNeeded(canvas, popup, holdStyle, density)
        longPressChoiceRects.clear()
        longPressPopupTextPaint.textSize = (holdStyle.fontSizeSp ?: baseKeyStyle.fontSizeSp ?: 22f) * density
        longPressPopupTextPaint.color = popupTextColor
        longPressPopupTextPaint.typeface = holdStyle.resolveTypeface(baseKeyStyle.resolveTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)))
        longPressPopupTextPaint.letterSpacing = holdStyle.letterSpacingEm ?: baseKeyStyle.letterSpacingEm ?: 0f
        val textOffset = -(longPressPopupTextPaint.descent() + longPressPopupTextPaint.ascent()) / 2f
        longPressAlternates.forEachIndexed { index, ch ->
            val item = RectF(left + padding + itemW * index, top + padding, left + padding + itemW * (index + 1), top + padding + itemH)
            longPressChoiceRects.add(item)
            if (index == longPressSelectedIndex) {
                canvas.drawRoundRect(item, 10f * density, 10f * density, selectedPaint)
            }
            canvas.drawText(ch.toString(), item.centerX(), item.centerY() + textOffset, longPressPopupTextPaint)
        }
        longPressPopupTextPaint.letterSpacing = 0f
    }


    private fun loadEmojiItems(): List<String> {
        return runCatching {
            context.assets.open("emoji_list.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .toList()
            }
        }.getOrElse { DEFAULT_EMOJI_BAR_ITEMS }
    }

    private fun loadEmojiVariantGroups(): Map<String, List<String>> {
        return runCatching {
            context.assets.open("emoji_variants.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.mapNotNull { line ->
                    val parts = line.split('	').map { it.trim() }.filter { it.isNotEmpty() }
                    if (parts.size > 1) parts.first() to parts.drop(1).distinct() else null
                }.toMap()
            }
        }.getOrElse { emptyMap() }
    }

    private val emojiLines by lazy {
        var offset = 0
        buildList<SymbolLine> {
            context.assets.open("emoji_panel_groups.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val parts = line.split('\t')
                    add(SymbolLine(parts.first(), emptyList(), offset, 26)); offset += 26
                    for (row in parts.drop(1).chunked(6)) { add(SymbolLine(null, row, offset, 52)); offset += 52 }
                }
            }
        }
    }

    private fun emojiPanelMaxScrollPx(): Float {
        val d = resources.displayMetrics.density
        val last = visibleEmojiLines().lastOrNull() ?: return 0f
        return ((last.topDp + last.heightDp + 6) * d - (fullPanelContentBottom() - 86f * d - emojiControlsHeight(d))).coerceAtLeast(0f)
    }

    private fun emojiAt(x: Float, y: Float): String? {
        return if (emojiPanelOpen) {
            emojiPanelRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        } else {
            emojiBarRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        }
    }

    private fun clearEmojiVariantState() {
        repeatHandler.removeCallbacks(emojiVariantRunnable)
        emojiPressed = null
        emojiVariantBase = null
        emojiVariantOptions = emptyList()
        emojiVariantSelectedIndex = 0
        emojiVariantChoiceRects.clear()
    }

    private fun handleQueryContact(event: MotionEvent): Boolean {
        if (!emojiPanelOpen) return false
        val x = event.x
        val y = event.y
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            queryPressed = emojiSearchTargets.entries.firstOrNull { it.value.contains(x,y) }?.key
            if (queryPressed == "field") {
                emojiEditor.place(queryIndex(x))
                queryBlinkStart = android.os.SystemClock.uptimeMillis()
            }
        }
        val target = queryPressed ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                emojiScroller.forceFinished(true)
            }
            MotionEvent.ACTION_MOVE -> if (target == "field") emojiEditor.place(queryIndex(x), true)
            MotionEvent.ACTION_CANCEL -> queryPressed = null
            MotionEvent.ACTION_UP -> {
                queryPressed = null
                queryBlinkStart = android.os.SystemClock.uptimeMillis()
                if (target == "field") {
                    editingEmojiQuery = true
                } else if (emojiSearchTargets[target]?.contains(x,y) == true) {
                    when (target) {
                        "exit" -> emojiPanelOpen = false
                        "hide", "done" -> { editingEmojiQuery = false; queryShift = false }
                        "shift" -> queryShift = !queryShift
                        "clear" -> { emojiEditor.clear(); updateEmojiQuery() }
                        "delete" -> { emojiEditor.delete(); updateEmojiQuery() }
                        else -> if (target.length == 1) {
                            emojiEditor.insert(if (queryShift) target.uppercase() else target)
                            queryShift = false
                            updateEmojiQuery()
                        }
                    }
                }
            }
        }
        invalidate()
        return true
    }

    private fun handleEmojiDown(x: Float, y: Float): Boolean {
        if (themeEditorMode || layoutBlockEditorMode || (!showEmojiBar && !emojiPanelOpen)) return false
        if (!emojiPanelOpen && (clipboardPanelOpen || notesPanelOpen || terminalPanelOpen)) return false
        emojiDownX = x
        emojiDownY = y
        emojiLastTouchY = y
        emojiPanelDragging = false
        emojiPanelMoved = false
        if (toolbarCloseRect.contains(x, y) || emojiPanelControlRects.values.any { it.contains(x, y) }) {
            emojiPressed = null
            // Parity with the main keyboard ⌫: holding the panel's backspace repeats. The
            // control rects survive a panel close, so only arm while the panel is open.
            if (emojiPanelOpen && emojiQuery.isEmpty() && !editingEmojiQuery) {
                val controlKey = emojiPanelControlRects.entries.firstOrNull { it.value.contains(x, y) }?.key
                armPanelBackspaceRepeat(controlKey)
                armPanelEnterLongPress(controlKey)
            }
        } else {
            emojiPressed = emojiAt(x, y)
        }
        repeatHandler.removeCallbacks(emojiVariantRunnable)
        emojiPressed?.let { pressed ->
            if (emojiVariantGroups[pressed].orEmpty().size > 1) {
                repeatHandler.postDelayed(emojiVariantRunnable, EMOJI_VARIANT_LONG_PRESS_MS)
            }
        }
        if (emojiPanelOpen) {
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        return emojiChevronRect.contains(x, y) || emojiPressed != null
    }

    private fun handleEmojiMove(x: Float, y: Float): Boolean {
        if (emojiVariantBase != null && emojiVariantOptions.isNotEmpty()) {
            emojiVariantChoiceRects.indexOfFirst { it.contains(x, y) }.takeIf { it >= 0 }?.let {
                emojiVariantSelectedIndex = it
                invalidate()
            }
            return true
        }
        if (!emojiPanelOpen) return false
        val dy = y - emojiLastTouchY
        val totalDx = kotlin.math.abs(x - emojiDownX)
        val totalDy = kotlin.math.abs(y - emojiDownY)
        val threshold = 6f * resources.displayMetrics.density
        if (!emojiPanelDragging && totalDx < threshold && totalDy < threshold) return true
        repeatHandler.removeCallbacks(emojiVariantRunnable)
        emojiPanelDragging = true
        emojiPanelMoved = true
        emojiPressed = null
        pressedKey = null
        stopDeleteRepeat()
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        emojiLastTouchY = y
        val maxScroll = emojiPanelMaxScrollPx()
        emojiPanelScrollPx = (emojiPanelScrollPx - dy).coerceIn(0f, maxScroll)
        invalidate()
        return true
    }

    private fun handleEmojiUp(x: Float, y: Float): Boolean {
        if ((!showEmojiBar && !emojiPanelOpen) || themeEditorMode || layoutBlockEditorMode) return false
        repeatHandler.removeCallbacks(emojiVariantRunnable)
        emojiVariantBase?.let {
            val picked = emojiVariantOptions.getOrNull(emojiVariantSelectedIndex)
            clearEmojiVariantState()
            if (picked != null) {
                keyListener?.onEmojiSelected(picked)
                if (emojiQuery.isBlank() && !editingEmojiQuery) emojiPanelOpen = false
                emojiPanelDragging = false
                emojiPanelMoved = false
                invalidate()
                return true
            }
        }
        if (emojiPanelMoved) {
            emojiPanelDragging = false
            emojiPanelMoved = false
            emojiPressed = null
            endPanelDrag("emoji", emojiPanelMaxScrollPx())
            invalidate()
            return emojiPanelOpen
        }
        if (emojiPanelOpen && toolbarCloseRect.contains(x, y) || (!emojiPanelOpen && emojiChevronRect.contains(x, y))) {
            emojiPanelOpen = !emojiPanelOpen
            if (emojiPanelOpen) {
                clipboardPanelOpen = false
                notesPanelOpen = false
                dictionaryPanelOpen = false
                terminalPanelOpen = false
                webPanelOpen = false
                terminalCtrlArmed = false
                terminalPanelRects.clear()
            }
            emojiPanelDragging = false
            emojiPressed = null
            invalidate()
            return true
        }
        val controlKey = emojiPanelControlRects.entries.firstOrNull { it.value.contains(x, y) }?.key
        if (controlKey != null) {
            if (controlKey != KEY_SYM && (editingEmojiQuery || emojiQuery.isNotEmpty())) {
                when (controlKey) {
                    KEY_BACKSPACE -> { emojiEditor.delete(); updateEmojiQuery() }
                    KEY_ENTER -> editingEmojiQuery = false
                    ' ' -> { emojiEditor.insert(" "); updateEmojiQuery() }
                }
                invalidate()
                return true
            }
            // Route through fireKey so ⌫/↵ match the main keyboard exactly: double-tap
            // delete-word, hold-to-repeat release suppression, and the IME Enter pref.
            val skippedSingleBackspace = PanelKeyDispatch.shouldSuppressTapAfterRepeat(controlKey, stopDeleteRepeat())
            val skippedSingleEnter = PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(controlKey, longPressFired)
            when (controlKey) {
                KEY_SYM -> emojiPanelOpen = false
                KEY_BACKSPACE -> if (!skippedSingleBackspace) fireKey(KEY_BACKSPACE)
                KEY_ENTER -> if (!skippedSingleEnter) fireKey(KEY_ENTER)
                ' ' -> fireKey(' ')
            }
            emojiPanelDragging = false
            emojiPanelMoved = false
            emojiPressed = null
            invalidate()
            return true
        }
        val picked = emojiAt(x, y)
        if (picked != null) {
            keyListener?.onEmojiSelected(picked)
            if (emojiQuery.isBlank() && !editingEmojiQuery) emojiPanelOpen = false
            emojiPanelDragging = false
            emojiPanelMoved = false
            emojiPressed = null
            invalidate()
            return true
        }
        emojiPanelDragging = false
        emojiPanelMoved = false
        emojiPressed = null
        return emojiPanelOpen
    }


    private fun drawScrollingTextRow(canvas: Canvas, density: Float) {
        val h = scrollingTextRowHeightPx()
        val top = scrollingTextTopPx
        val rect = RectF(0f, top, width.toFloat(), top + h)
        val keyboardBg = keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND
        val imageActive = backgroundImageActive()
        val rowStyle = themeStyleForToken(KeyThemeTokens.SCROLLING_TEXT_ROW)
        val backgroundStyle = themeStyleForToken(KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND)
        val baseRowBg = if (themeUsesAdaptiveColors()) defaultKeyFillFor(keyboardBg, special = true, pressed = false) else keyboardBg
        val rowBg = firstOpaqueOr(baseRowBg, backgroundStyle.fillColor)
        val drawnRowBg = firstOpaqueOr(Color.TRANSPARENT, backgroundStyle.fillColor)
        val rowTextColor = rowStyle.textColor ?: readableTextColorFor(rowBg)
        val bgPaint = adaptivePanelRowPaint.apply { color = if (imageActive) imageRowSurfaceFill(drawnRowBg) else drawnRowBg }
        canvas.drawRect(rect, bgPaint)
        drawRowFadeBlend(canvas, rect, 0f)
        if (themeEditorMode && selectedThemeToken == KeyThemeTokens.SCROLLING_TEXT_ROW) {
            val inset = 2f * density
            canvas.drawRoundRect(RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset), 10f * density, 10f * density, themeSelectionPaint)
        }
        val text = scrollingText.ifBlank { KeyboardPrefs.DEFAULT_SCROLLING_TEXT_ROW_TEXT }
        val separator = "   •   "
        val display = if (scrollingTextContinuous) "$text$separator" else text
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = (rowStyle.fontSizeSp ?: scrollingTextSizeSp) * density
        textPaint.typeface = rowStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        val now = SystemClock.uptimeMillis()
        var color = rowTextColor
        if (scrollingTextEffect == KeyboardPrefs.SCROLL_EFFECT_PULSE) {
            val pulse = ((kotlin.math.sin(now / 240.0) + 1.0) * 0.22 + 0.56).toFloat()
            color = blendToward(rowTextColor, Color.WHITE, pulse.coerceIn(0f, 1f))
        }
        textPaint.color = color
        textPaint.clearShadowLayer()
        if (scrollingTextEffect == KeyboardPrefs.SCROLL_EFFECT_GLOW) {
            textPaint.setShadowLayer(8f * density, 0f, 0f, color)
        }
        val textWidth = textPaint.measureText(display).coerceAtLeast(1f)
        val pxPerSecond = (24f + scrollingTextSpeed * 18f) * density
        val elapsedSeconds = ((now - scrollingTextStartMs).coerceAtLeast(0L)) / 1000f
        val travelWidth = if (scrollingTextContinuous) textWidth else width + textWidth + 16f * density
        val offset = (elapsedSeconds * pxPerSecond) % travelWidth
        val y = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.save()
        canvas.clipRect(rect)
        fun drawOne(label: String, x: Float) {
            if (scrollingTextEffect == KeyboardPrefs.SCROLL_EFFECT_GLITCH) {
                val jitter = (((now / GlitchTrail.BEAT_MS + x.toInt()) % 3) - 1) * 1.2f * density
                val oldColor = textPaint.color
                textPaint.color = GlitchTrail.PINK
                canvas.drawText(label, x + jitter, y, textPaint)
                textPaint.color = oldColor
                canvas.drawText(label, x - jitter, y, textPaint)
            } else {
                canvas.drawText(label, x, y, textPaint)
            }
        }
        if (scrollingTextContinuous) {
            var x = -offset + 8f * density
            while (x < width + textWidth) {
                drawOne(display, x)
                x += textWidth
            }
        } else {
            drawOne(display, width + 8f * density - offset)
        }
        canvas.restore()
        textPaint.clearShadowLayer()
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawTerminalBar(canvas: Canvas, density: Float) {
        terminalBarRects.clear()
        if (!terminalPanelOpen) terminalPanelRects.clear()
        val h = terminalBarHeightPx()
        val top = terminalBarTopPx
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val imageActive = backgroundImageActive()
        val barStyle = themeStyleForToken(KeyThemeTokens.TERMINAL_BAR)
        val drawnBarBg = keyboardTheme.perKeyStyles[ThemeSection.TERMINAL_ROW.background]?.fillColor ?: Color.TRANSPARENT
        val keyboardBg = firstOpaqueOr(baseBg, drawnBarBg)
        val barFill = if (imageActive) imageRowSurfaceFill(drawnBarBg) else drawnBarBg
        canvas.drawRect(0f, top, width.toFloat(), top + h, Paint(toolbarPaint).apply { color = barFill })
        drawRowFadeBlend(canvas, RectF(0f, top, width.toFloat(), top + h), 0f)
        val side = 8f * density
        val gap = 7f * density
        val ctrlW = 58f * density
        val chevronW = 42f * density
        terminalCtrlRect.set(side, top + 5f * density, side + ctrlW, top + h - 5f * density)
        val ctrlStyle = themeStyleForToken(KeyThemeTokens.TERMINAL_BAR)
        val ctrlPaint = themedButtonPaint(KeyThemeTokens.TERMINAL_BAR, defaultKeyFillFor(keyboardBg, special = true, pressed = terminalCtrlArmed), terminalCtrlArmed)
        canvas.drawRoundRect(terminalCtrlRect, 14f * density, 14f * density, ctrlPaint)
        drawThemedDefaultBorder(canvas, terminalCtrlRect, ctrlPaint.color, keyboardBg, ctrlStyle, density)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = barStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        textPaint.textSize = 14f * density
        textPaint.color = themedButtonTextColor(KeyThemeTokens.TERMINAL_BAR, ctrlPaint.color)
        canvas.drawText(if (terminalCtrlArmed) "CTRL*" else "CTRL", terminalCtrlRect.centerX(), terminalCtrlRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        terminalChevronRect.set(width - side - chevronW, top + 5f * density, width - side, top + h - 5f * density)
        val chevPaint = themedButtonPaint(KeyThemeTokens.TERMINAL_BAR, defaultKeyFillFor(keyboardBg, special = true, pressed = terminalPanelOpen), terminalPanelOpen)
        canvas.drawRoundRect(terminalChevronRect, 14f * density, 14f * density, chevPaint)
        drawThemedDefaultBorder(canvas, terminalChevronRect, chevPaint.color, keyboardBg, barStyle, density)
        textPaint.color = themedButtonTextColor(KeyThemeTokens.TERMINAL_BAR, chevPaint.color)
        textPaint.textSize = 18f * density
        canvas.drawText(if (terminalPanelOpen) "⌃" else "⌄", terminalChevronRect.centerX(), terminalChevronRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        val commands = terminalCommands.take(3)
        val availableW = width - side * 2f - ctrlW - chevronW - gap * 4f
        val itemW = (availableW / commands.size.coerceAtLeast(1)).coerceAtLeast(54f * density)
        var x = terminalCtrlRect.right + gap
        textPaint.textSize = 12f * density
        commands.forEach { command ->
            val rect = RectF(x, top + 5f * density, (x + itemW).coerceAtMost(terminalChevronRect.left - gap), top + h - 5f * density)
            terminalBarRects[command] = rect
            val fill = themedButtonPaint(KeyThemeTokens.TERMINAL_BAR, defaultKeyFillFor(keyboardBg, special = false, pressed = false), false)
            canvas.drawRoundRect(rect, 14f * density, 14f * density, fill)
            drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, barStyle, density)
            textPaint.color = themedButtonTextColor(KeyThemeTokens.TERMINAL_BAR, fill.color)
            canvas.drawText(command.ellipsizeForWidth(textPaint, rect.width() - 10f * density), rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            x += itemW + gap
        }
    }

    private fun drawTerminalSymbolsPanel(canvas: Canvas, density: Float) {
        val top = 0f
        val bottom = fullPanelContentBottom()
        terminalSymbolRects.clear()
        terminalPhraseRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) })
        drawPanelEdgeFade(canvas, top, bottom)
        fun terminalPanelButtonPaint(token: String, special: Boolean, pressed: Boolean = false): Paint {
            val baseColor = defaultKeyFillFor(keyboardBg, special = special, pressed = pressed)
            return themedButtonPaint(token, baseColor, pressed)
        }

        terminalSymbolsCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = terminalPanelButtonPaint(KeyThemeTokens.PANEL_ACTION, special = true)
        canvas.drawRoundRect(terminalSymbolsCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, terminalSymbolsCloseRect, closeFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Terminal Symbols", 12f * density, top + 28f * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", terminalSymbolsCloseRect.centerX(), terminalSymbolsCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        val gap = 8f * density
        val leftW = (width * 0.42f).coerceAtLeast(120f * density)
        val splitX = leftW
        val contentTop = top + 48f * density
        val symbolColRight = splitX - gap
        val keyH = 40f * density
        val keyGap = 7f * density
        val keyW = ((symbolColRight - 12f * density - keyGap) / 2f).coerceAtLeast(42f * density)
        terminalSymbolGridScrollPx = terminalSymbolGridScrollPx.coerceIn(0f, terminalSymbolGridMaxScrollPx())
        canvas.save()
        canvas.clipRect(0f, contentTop, symbolColRight, bottom)
        TERMINAL_SYMBOL_KEYS.forEachIndexed { index, label ->
            val col = index % 2
            val row = index / 2
            val x = 8f * density + col * (keyW + keyGap)
            val y = contentTop + row * (keyH + keyGap) - terminalSymbolGridScrollPx
            val rect = RectF(x, y, x + keyW, y + keyH)
            if (rect.bottom >= contentTop && rect.top <= bottom - 4f * density) {
                terminalSymbolRects[label] = rect
                val token = KeyThemeTokens.symbol(label)
                val style = themeStyleForToken(token)
                val fill = themedButtonPaint(token, defaultKeyFillFor(keyboardBg, special = false, pressed = false), false)
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
                drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, style, density)
                textPaint.color = style.textColor ?: readableTextColorFor(fill.color)
                textPaint.textSize = 14f * density
                textPaint.typeface = resolveSymbolTypeface(label, style)
                canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
        }
        canvas.restore()
        drawLeftPanelScrollIndicator(canvas, density, contentTop, bottom, symbolColRight, terminalSymbolGridScrollPx, terminalSymbolGridMaxScrollPx())

        val phraseLeft = splitX + gap
        val phraseRight = width - 8f * density
        val tabTop = contentTop
        val tabH = 34f * density
        val tabW = ((phraseRight - phraseLeft - gap) / 2f).coerceAtLeast(52f * density)
        terminalLinuxTabRect.set(phraseLeft, tabTop, phraseLeft + tabW, tabTop + tabH)
        terminalWindowsTabRect.set(phraseLeft + tabW + gap, tabTop, phraseRight, tabTop + tabH)
        fun drawTab(rect: RectF, label: String, active: Boolean) {
            val tabStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
            val fill = terminalPanelButtonPaint(KeyThemeTokens.PANEL_ACTION, special = true, pressed = active)
            canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
            drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, tabStyle, density)
            textPaint.color = tabStyle.textColor ?: readableTextColorFor(fill.color)
            textPaint.textSize = 12.5f * density
            textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }
        drawTab(terminalLinuxTabRect, "Linux", terminalSymbolsLinuxTab)
        drawTab(terminalWindowsTabRect, "Windows", !terminalSymbolsLinuxTab)

        val phrases = if (terminalSymbolsLinuxTab) TERMINAL_LINUX_PHRASES else TERMINAL_WINDOWS_PHRASES
        val listTop = tabTop + tabH + 8f * density
        val rowH = 40f * density
        var y = listTop - terminalSymbolsScrollPx
        canvas.save()
        canvas.clipRect(phraseLeft, listTop, phraseRight, bottom)
        phrases.forEach { phrase ->
            val rect = RectF(phraseLeft, y, phraseRight, y + rowH - 6f * density)
            if (rect.bottom >= listTop && rect.top <= bottom - 4f * density) {
                terminalPhraseRects[phrase] = rect
                val phraseStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
                val fill = terminalPanelButtonPaint(KeyThemeTokens.PANEL_ACTION, special = false)
                canvas.drawRoundRect(rect, 10f * density, 10f * density, fill)
                drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, phraseStyle, density)
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.color = phraseStyle.textColor ?: readableTextColorFor(fill.color)
                textPaint.textSize = 12f * density
                textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                canvas.drawText(ellipsizeForWidth(phrase, rect.width() - 16f * density, textPaint), rect.left + 8f * density, rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            }
            y += rowH
        }
        canvas.restore()
        drawPanelScrollIndicator(canvas, density, listTop, bottom, terminalSymbolsScrollPx, terminalSymbolsMaxScrollPx())
    }

    private fun terminalSymbolsMaxScrollPx(): Float {
        val density = resources.displayMetrics.density
        val bottom = fullPanelContentBottom()
        val listTop = 48f * density + 34f * density + 8f * density
        val phrases = if (terminalSymbolsLinuxTab) TERMINAL_LINUX_PHRASES else TERMINAL_WINDOWS_PHRASES
        val viewportH = (bottom - listTop).coerceAtLeast(0f)
        val contentH = phrases.size * 40f * density
        return (contentH - viewportH + 6f * density).coerceAtLeast(0f)
    }

    private fun terminalSymbolGridMaxScrollPx(): Float {
        val density = resources.displayMetrics.density
        val bottom = fullPanelContentBottom()
        val contentTop = 48f * density
        val symbolRows = kotlin.math.ceil(TERMINAL_SYMBOL_KEYS.size / 2f).toInt()
        val viewportH = (bottom - contentTop).coerceAtLeast(0f)
        val contentH = symbolRows * 47f * density
        return (contentH - viewportH + 6f * density).coerceAtLeast(0f)
    }

    private fun drawLeftPanelScrollIndicator(canvas: Canvas, density: Float, top: Float, bottom: Float, right: Float, scrollPx: Float, maxScrollPx: Float) {
        if (maxScrollPx <= 0f) return
        val trackTop = top + 8f * density
        val trackBottom = bottom - 8f * density
        val trackH = (trackBottom - trackTop).coerceAtLeast(1f)
        val thumbH = (trackH * (trackH / (trackH + maxScrollPx))).coerceIn(18f * density, trackH)
        val thumbTop = trackTop + (trackH - thumbH) * (scrollPx / maxScrollPx).coerceIn(0f, 1f)
        val rect = RectF(right - 5f * density, thumbTop, right - 2f * density, thumbTop + thumbH)
        val bg = themedPanelSurfaceColor(keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND)
        val thumbColor = blendToward(themedPanelTextColor(bg), bg, 0.45f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = thumbColor }
        canvas.drawRoundRect(rect, 2f * density, 2f * density, paint)
    }

    private fun handleTerminalSymbolsDown(event: MotionEvent): Boolean {
        if (!terminalSymbolsPanelOpen || themeEditorMode || layoutBlockEditorMode) return false
        val x = event.x
        val y = event.y
        parent?.requestDisallowInterceptTouchEvent(true)
        terminalSymbolsDownX = x
        terminalSymbolsDownY = y
        terminalSymbolsLastTouchY = y
        terminalSymbolsMoved = false
        val density = resources.displayMetrics.density
        val splitX = (width * 0.42f).coerceAtLeast(120f * density)
        terminalSymbolsDraggingGrid = x < splitX
        beginPanelDrag(event, if (terminalSymbolsDraggingGrid) terminalSymbolsGridScroller else terminalSymbolsListScroller)
        return true
    }

    private fun handleTerminalSymbolsMove(x: Float, y: Float): Boolean {
        if (!terminalSymbolsPanelOpen || themeEditorMode || layoutBlockEditorMode) return false
        val dy = y - terminalSymbolsLastTouchY
        val totalDx = kotlin.math.abs(x - terminalSymbolsDownX)
        val totalDy = kotlin.math.abs(y - terminalSymbolsDownY)
        val threshold = 6f * resources.displayMetrics.density
        terminalSymbolsLastTouchY = y
        if (!terminalSymbolsMoved && totalDx < threshold && totalDy < threshold) return true
        terminalSymbolsMoved = true
        if (terminalSymbolsDraggingGrid) {
            terminalSymbolGridScrollPx = (terminalSymbolGridScrollPx - dy).coerceIn(0f, terminalSymbolGridMaxScrollPx())
        } else {
            terminalSymbolsScrollPx = (terminalSymbolsScrollPx - dy).coerceIn(0f, terminalSymbolsMaxScrollPx())
        }
        invalidate()
        return true
    }

    private fun handleTerminalSymbolsUp(x: Float, y: Float): Boolean {
        if (!terminalSymbolsPanelOpen || themeEditorMode || layoutBlockEditorMode) return false
        if (terminalSymbolsMoved) {
            val target = if (terminalSymbolsDraggingGrid) "terminal_symbols_grid" else "terminal_symbols_list"
            val maxScroll = if (terminalSymbolsDraggingGrid) terminalSymbolGridMaxScrollPx() else terminalSymbolsMaxScrollPx()
            terminalSymbolsMoved = false
            endPanelDrag(target, maxScroll)
            return true
        }
        if (terminalSymbolsCloseRect.contains(x, y)) {
            terminalSymbolsPanelOpen = false
            invalidate()
            return true
        }
        if (terminalLinuxTabRect.contains(x, y)) {
            terminalSymbolsLinuxTab = true
            terminalSymbolsScrollPx = 0f
            invalidate()
            return true
        }
        if (terminalWindowsTabRect.contains(x, y)) {
            terminalSymbolsLinuxTab = false
            terminalSymbolsScrollPx = 0f
            invalidate()
            return true
        }
        terminalSymbolRects.entries.firstOrNull { it.value.contains(x, y) }?.let { hit ->
            keyListener?.onEmojiSelected(hit.key)
            terminalSymbolsPanelOpen = false
            invalidate()
            return true
        }
        terminalPhraseRects.entries.firstOrNull { it.value.contains(x, y) }?.let { hit ->
            keyListener?.onEmojiSelected(hit.key)
            terminalSymbolsPanelOpen = false
            invalidate()
            return true
        }
        return true
    }

    private fun drawTerminalPanel(canvas: Canvas, density: Float) {
        // Terminal commands use the same full keyboard-surface takeover pattern as Clipboard.
        val top = 0f
        val bottom = fullPanelContentBottom()
        terminalPanelRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) }
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)

        terminalChevronRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        canvas.drawRoundRect(terminalChevronRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, terminalChevronRect, closeFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Terminal Commands", 12f * density, top + 28f * density, textPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", terminalChevronRect.centerX(), terminalChevronRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        val commands = terminalCommands.take(KeyboardPrefs.MAX_TERMINAL_COMMANDS)
        if (commands.isEmpty()) {
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = blendToward(panelTextColor, keyboardBg, 0.38f)
            textPaint.textSize = 12f * density
            canvas.drawText("Add terminal commands in Layout Settings.", 12f * density, top + 64f * density, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            return
        }

        val rowH = 58f * density
        val clipTop = top + 44f * density
        terminalPanelScrollPx = terminalPanelScrollPx.coerceIn(0f, terminalPanelMaxScrollPx())
        var y = top + 48f * density - terminalPanelScrollPx
        canvas.save()
        canvas.clipRect(0f, clipTop, width.toFloat(), bottom)
        commands.forEach { command ->
            val row = RectF(8f * density, y, width - 8f * density, y + rowH - 6f * density)
            if (row.bottom >= clipTop && row.top <= bottom - 6f * density) {
                terminalPanelRects[command] = row
                val rowStyle = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
                val rowFill = adaptivePanelRowPaint.apply { color = imageRowSurfaceFill(panelRowFillFor(keyboardBg, pinned = false)) }
                canvas.drawRoundRect(row, 12f * density, 12f * density, rowFill)
                drawRowFadeBlend(canvas, row, 12f * density)
                drawThemedDefaultBorder(canvas, row, rowFill.color, keyboardBg, rowStyle, density)
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.color = rowStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowFill.color))
                textPaint.textSize = 12.5f * density
                textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                val preview = ellipsizeForWidth(command, row.width() - 32f * density, textPaint)
                canvas.drawText(preview, row.left + 18f * density, row.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
            y += rowH
        }
        canvas.restore()
        drawPanelScrollIndicator(canvas, density, top, bottom, terminalPanelScrollPx, terminalPanelMaxScrollPx())
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun String.ellipsizeForWidth(paint: Paint, maxWidth: Float): String {
        if (paint.measureText(this) <= maxWidth) return this
        var s = this
        while (s.length > 1 && paint.measureText("$s…") > maxWidth) s = s.dropLast(1)
        return "$s…"
    }

    private fun terminalPanelMaxScrollPx(): Float {
        if (!showTerminalBar || terminalCommands.isEmpty()) return 0f
        val density = resources.displayMetrics.density
        val bottom = fullPanelContentBottom()
        val viewportH = (bottom - 48f * density).coerceAtLeast(0f)
        val contentH = terminalCommands.take(KeyboardPrefs.MAX_TERMINAL_COMMANDS).size * 58f * density
        return (contentH - viewportH + 6f * density).coerceAtLeast(0f)
    }

    private fun handleTerminalMove(x: Float, y: Float): Boolean {
        if (!terminalPanelOpen || themeEditorMode || layoutBlockEditorMode) return false
        val dy = y - terminalPanelLastTouchY
        val totalDx = kotlin.math.abs(x - terminalPanelDownX)
        val totalDy = kotlin.math.abs(y - terminalPanelDownY)
        val threshold = 6f * resources.displayMetrics.density
        terminalPanelLastTouchY = y
        if (!terminalPanelMoved && totalDx < threshold && totalDy < threshold) return true
        terminalPanelMoved = true
        terminalPanelScrollPx = (terminalPanelScrollPx - dy).coerceIn(0f, terminalPanelMaxScrollPx())
        invalidate()
        return true
    }

    private fun handleTerminalDown(x: Float, y: Float): Boolean {
        if (themeEditorMode || layoutBlockEditorMode || !showTerminalBar) return false
        if (!terminalPanelOpen && (clipboardPanelOpen || notesPanelOpen || emojiPanelOpen)) return false
        terminalPanelDownX = x
        terminalPanelDownY = y
        terminalPanelLastTouchY = y
        terminalPanelMoved = false
        if (terminalPanelOpen) {
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        return terminalCtrlRect.contains(x, y) ||
            terminalChevronRect.contains(x, y) ||
            terminalBarRects.values.any { it.contains(x, y) }
    }

    private fun handleTerminalUp(x: Float, y: Float): Boolean {
        if (themeEditorMode || layoutBlockEditorMode || !showTerminalBar) return false
        if (terminalPanelOpen) {
            if (terminalPanelMoved) {
                terminalPanelMoved = false
                endPanelDrag("terminal", terminalPanelMaxScrollPx())
                return true
            }
            if (terminalChevronRect.contains(x, y)) {
                closeTerminalPanel()
                return true
            }
            terminalPanelRects.entries.firstOrNull { it.value.contains(x, y) }?.let { hit ->
                keyListener?.onEmojiSelected(if (terminalCtrlArmed) hit.key.ctrlSequence() else hit.key)
                terminalCtrlArmed = false
                closeTerminalPanel()
                return true
            }
            return true
        }
        if (terminalCtrlRect.contains(x, y)) {
            terminalCtrlArmed = !terminalCtrlArmed
            invalidate()
            return true
        }
        if (terminalChevronRect.contains(x, y)) {
            terminalPanelOpen = true
            clipboardPanelOpen = false
            notesPanelOpen = false
            dictionaryPanelOpen = false
            emojiPanelOpen = false
            trackpadPanelOpen = false
            webPanelOpen = false
            terminalPanelScrollPx = terminalPanelScrollPx.coerceIn(0f, terminalPanelMaxScrollPx())
            invalidate()
            return true
        }
        terminalBarRects.entries.firstOrNull { it.value.contains(x, y) }?.let { hit ->
            keyListener?.onEmojiSelected(if (terminalCtrlArmed) hit.key.ctrlSequence() else hit.key)
            terminalCtrlArmed = false
            invalidate()
            return true
        }
        return false
    }

    private fun closeTerminalPanel() {
        terminalPanelOpen = false
        terminalCtrlArmed = false
        terminalPanelMoved = false
        terminalPanelRects.clear()
        invalidate()
    }

    private fun String.ctrlSequence(): String = when (trim().lowercase()) {
        "c", "ctrl+c" -> "\u0003"
        "d", "ctrl+d" -> "\u0004"
        "l", "ctrl+l" -> "\u000c"
        else -> this
    }

    private fun drawEmojiBar(canvas: Canvas, density: Float) {
        emojiBarRects.clear()
        val h = emojiBarHeightPx()
        val top = emojiBarTopPx
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val barStyle = themeStyleForToken(KeyThemeTokens.EMOJI_BAR)
        val backgroundStyle = themeStyleForToken(KeyThemeTokens.EMOJI_BAR_BACKGROUND)
        val keyboardBg = firstOpaqueOr(baseBg, backgroundStyle.fillColor)
        val drawnBarBg = firstOpaqueOr(Color.TRANSPARENT, backgroundStyle.fillColor)
        val textColor = barStyle.textColor ?: readableTextColorFor(keyboardBg)
        val rowRect = RectF(0f, top, width.toFloat(), top + h)
        canvas.drawRect(rowRect, Paint(toolbarPaint).apply { color = imageRowSurfaceFill(drawnBarBg) })
        drawRowFadeBlend(canvas, rowRect, 0f)
        if (themeEditorMode && selectedThemeToken == KeyThemeTokens.EMOJI_BAR) {
            val inset = 2f * density
            canvas.drawRoundRect(RectF(rowRect.left + inset, rowRect.top + inset, rowRect.right - inset, rowRect.bottom - inset), 10f * density, 10f * density, themeSelectionPaint)
        }
        val side = 8f * density
        val gap = 7f * density
        val chevronW = 42f * density
        val favorites = emojiFavorites.ifEmpty { DEFAULT_EMOJI_BAR_ITEMS }.take(KeyboardPrefs.MAX_EMOJI_FAVORITES)
        val itemW = ((width - side * 2f - chevronW - gap * favorites.size) / favorites.size).coerceAtLeast(28f * density)
        val itemH = h - 10f * density
        var x = side
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 24f * density
        textPaint.color = textColor
        textPaint.typeface = barStyle.resolveTypeface(Typeface.DEFAULT)
        favorites.forEach { emoji ->
            val rect = RectF(x, top + 5f * density, x + itemW, top + 5f * density + itemH)
            emojiBarRects[emoji] = rect
            if (styleHasVisibleFill(barStyle)) {
                canvas.drawRoundRect(rect, 10f*density, 10f*density, themedFillPaint(toolbarButtonPaint, barStyle, false))
            }
            drawThemeBorderIfNeeded(canvas, rect, barStyle, density)
            canvas.drawText(emoji, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            x += itemW + gap
        }
        emojiChevronRect.set(width - side - chevronW, top + 5f * density, width - side, top + h - 5f * density)
        val chevronColor = barStyle.textColor ?: readableTextColorFor(keyboardBg)
        val centerX = emojiChevronRect.centerX()
        val centerY = emojiChevronRect.centerY()
        val btnR = 16f * density
        val circleRect = RectF(centerX - btnR, centerY - btnR, centerX + btnR, centerY + btnR)
        val toggleFill = blendToward(chevronColor, keyboardBg, 0.78f)
        canvas.drawOval(circleRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = toggleFill
            alpha = if (emojiPanelOpen) 108 else 68
        })
        canvas.drawOval(circleRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = barStyle.borderColor ?: chevronColor
            style = Paint.Style.STROKE
            strokeWidth = (barStyle.borderWidthDp ?: 1.3f) * density
            alpha = if (emojiPanelOpen) 115 else 80
        })
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = chevronColor }
        if (emojiPanelOpen) {
            iconPaint.style = Paint.Style.STROKE
            iconPaint.strokeWidth = 3.0f * density
            iconPaint.strokeCap = Paint.Cap.ROUND
            iconPaint.strokeJoin = Paint.Join.ROUND
            val path = Path().apply {
                val cw = 7.0f * density; val ch = 4.0f * density
                moveTo(centerX - cw, centerY + ch)
                lineTo(centerX, centerY - ch)
                lineTo(centerX + cw, centerY + ch)
            }
            canvas.drawPath(path, iconPaint)
        } else {
            iconPaint.style = Paint.Style.FILL
            val dotR = 2.0f * density
            val sx = 5.0f * density; val sy = 4.6f * density
            val gx = centerX - sx; val gy = centerY - sy / 2f
            for (row in 0..1) for (col in 0..2)
                canvas.drawCircle(gx + col * sx, gy + row * sy, dotR, iconPaint)
        }
        textPaint.typeface = Typeface.DEFAULT_BOLD
    }

    private fun emojiControlsHeight(d: Float): Float {
        if (!editingEmojiQuery) return 58f*d
        return minOf(260f*d, (fullPanelContentBottom()-86f*d).coerceAtLeast(0f)*0.67f)
    }

    // Project the existing keyboard's key geometry into the panel. Never resize the IME
    // or mutate its normal hit map, shift state, or the host application's selection.
    private fun drawQueryKeys(canvas: Canvas, top: Float, bottom: Float, d: Float, bg: Int) {
        val keys = keyBounds.filterKeys { it in 'a'..'z' || it.isDigit() || it == KEY_SHIFT ||
            it == KEY_BACKSPACE || it == KEY_ENTER || it == KEY_SYM || it in " ,." }
        val bounds = if ('q' in keys) keys else buildMap<Char,RectF> {
            // A numeric editor can open Emoji from the toolbar without any letter bounds.
            listOf(ROW0,ROW1,charArrayOf(KEY_SHIFT)+ROW2_LETTERS+KEY_BACKSPACE).forEachIndexed { row, chars ->
                val step = width / 10f
                chars.forEachIndexed { i, ch ->
                    val x = (i+(10-chars.size)/2f)*step
                    put(ch,RectF(x+d,row*step+d,x+step-d,(row+1)*step-d))
                }
            }
            val u = width/10f
            put(' ', RectF(d,3*u+d,8*u-d,4*u-d)); put(KEY_ENTER,RectF(8*u+d,3*u+d,width-d,4*u-d))
        }
        val low = bounds.values.minOf { it.top }
        val scale = (bottom-top-4*d).coerceAtLeast(1f)/(bounds.values.maxOf { it.bottom }-low).coerceAtLeast(1f)
        val adaptiveKeyNormalPaint = Paint(keyNormalPaint).apply { color = defaultKeyFillFor(bg, false, false) }
        val adaptiveKeySpecialPaint = Paint(keySpecialPaint).apply { color = defaultKeyFillFor(bg, true, false) }
        val adaptiveKeyPressedPaint = Paint(keyPressedPaint).apply { color = defaultKeyFillFor(bg, false, true) }
        val labelPaint = Paint(keyLabelPaint).apply { textAlign = Paint.Align.CENTER }
        for ((key, src) in bounds) {
            val box = RectF(src.left,top+2*d+(src.top-low)*scale,src.right,top+2*d+(src.bottom-low)*scale)
            val target = when (key) {
                KEY_ENTER -> "done"
                KEY_SHIFT -> "shift"
                KEY_BACKSPACE -> "delete"
                KEY_SYM -> "exit"
                else -> key.toString()
            }
            emojiSearchTargets[target] = RectF(box).apply { inset(-2*d,-d) }
            val label = when (key) {
                KEY_ENTER -> "↵"
                KEY_SHIFT -> "⇧"
                KEY_BACKSPACE -> "⌫"
                KEY_SYM -> "ABC"
                ' ' -> "EvoKB"
                else -> if (queryShift) target.uppercase() else target
            }
            val pressed = queryPressed == target || (key == KEY_SHIFT && queryShift)
            val style = if (keyboardTheme.enabled && !themeUsesAdaptiveColors())
                themeStyleForToken(KeyThemeTokens.PANEL_ACTION) else KeyStyle()
            val fill = themedFillPaint(when {
                pressed -> adaptiveKeyPressedPaint
                key == KEY_SHIFT || key == KEY_BACKSPACE || key == KEY_SYM -> adaptiveKeySpecialPaint
                else -> adaptiveKeyNormalPaint
            },style,pressed,out = scratchKeyFillPaint)
            val radius = minOf(8*d,box.height()*0.24f)
            canvas.drawRoundRect(box,radius,radius,fill)
            drawThemedDefaultBorder(canvas,box,fill.color,bg,style,d)
            labelPaint.color = style.textColor ?: readableTextColorFor(fill.color)
            labelPaint.typeface = style.resolveTypeface(keyLabelPaint.typeface ?: Typeface.DEFAULT)
            labelPaint.textSize = minOf(keyTextSizeSp*d,box.height()*0.52f)
            labelPaint.textSize *= minOf(1f,box.width()*0.88f/labelPaint.measureText(label).coerceAtLeast(1f))
            canvas.drawText(label,box.centerX(),box.centerY()-(labelPaint.descent()+labelPaint.ascent())/2,labelPaint)
        }
    }

    private fun drawEmojiPanel(canvas: Canvas, density: Float) {
        emojiPanelRects.clear()
        emojiPanelControlRects.clear()
        val top = 0f
        val bottom = fullPanelContentBottom()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg, maxOpacity = 0.32f) }
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)

        val headerH = 42f * density
        val controlH = emojiControlsHeight(density)
        val searchBottom = top + headerH + 44f*density
        val gridTop = searchBottom
        val gridBottom = (bottom - controlH).coerceAtLeast(gridTop + 1f)
        val gapPx = 6f * density
        val columns = 6
        val rowH = 52f * density
        val cellW = width / columns.toFloat()
        val maxScroll = emojiPanelMaxScrollPx()
        emojiPanelScrollPx = emojiPanelScrollPx.coerceIn(0f, maxScroll)

        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, closeFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Emoji", 12f * density, top + 28f * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        emojiSearchTargets.clear()
        val field = RectF(8*density, headerH+2*density, width-8*density, searchBottom-4*density)
        canvas.drawRoundRect(field, 9*density, 9*density, closeFill)
        textPaint.textSize = 15*density
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textAlign = Paint.Align.LEFT
        val clearW = if (emojiQuery.isEmpty()) 0f else 42*density
        val hideW = if (editingEmojiQuery) textPaint.measureText("Hide keys") + 22*density else 0f
        val actionsLeft = field.right - clearW - hideW
        emojiSearchTargets["field"] = RectF(field).apply { right = actionsLeft }
        queryPaint.set(textPaint)
        val start = field.left + 10*density
        val end = (actionsLeft - 6*density).coerceAtLeast(start + density)
        val advance = queryPaint.measureText(emojiQuery, 0, emojiEditor.cursor)
        queryOrigin = minOf(start, end - advance)
        val caret = queryOrigin + advance
        canvas.save()
        canvas.clipRect(start-2*density,field.top,end+2*density,field.bottom)
        val ink = queryPaint.color
        if (editingEmojiQuery && emojiEditor.anchor != emojiEditor.cursor) {
            val anchor = queryOrigin + queryPaint.measureText(emojiQuery,0,emojiEditor.anchor)
            queryPaint.alpha = 75
            canvas.drawRect(minOf(anchor,caret), field.top+6*density, maxOf(anchor,caret), field.bottom-6*density, queryPaint)
            queryPaint.color = ink
        }
        if (emojiQuery.isEmpty()) queryPaint.alpha = 155
        canvas.drawText(emojiQuery.ifEmpty { "Search emoji" }, queryOrigin,field.centerY()-(queryPaint.ascent()+queryPaint.descent())/2,queryPaint)
        if (editingEmojiQuery && emojiEditor.cursor == emojiEditor.anchor) {
            val elapsed = (android.os.SystemClock.uptimeMillis() - queryBlinkStart) % 1000L
            if (elapsed < 500L) {
                queryPaint.color = ink
                canvas.drawRect(caret-density,field.top+7*density,caret+density,field.bottom-7*density,queryPaint)
            }
            postInvalidateDelayed(500L - elapsed % 500L)
        }
        canvas.restore()
        textPaint.textAlign = Paint.Align.CENTER
        if (editingEmojiQuery) {
            val hide = RectF(actionsLeft, field.top, actionsLeft + hideW, field.bottom)
            emojiSearchTargets["hide"] = hide
            canvas.drawText("Hide keys", hide.centerX(), hide.centerY()-(textPaint.ascent()+textPaint.descent())/2, textPaint)
        }
        if (clearW > 0) {
            val clear = RectF(field.right-clearW,field.top,field.right,field.bottom); emojiSearchTargets["clear"] = clear
            canvas.drawText("×",clear.centerX(),clear.centerY()+5*density,textPaint)
        }
        textPaint.color = panelTextColor
        panelDividerPaint.color = (panelTextColor and 0x00FFFFFF) or 0x55000000; panelDividerPaint.strokeWidth = density
        canvas.drawLine(0f,gridTop,width.toFloat(),gridTop,panelDividerPaint)
        canvas.save()
        canvas.clipRect(0f, gridTop, width.toFloat(), gridBottom)
        if (visibleEmojiLines().isEmpty()) canvas.drawText("No matching emoji", width/2f, gridTop+26*density, textPaint)
        visibleEmojiLines().forEach { line ->
            val labels = line.keys
            val rowTop = gridTop + line.topDp * density - emojiPanelScrollPx
            val rowBottom = rowTop + line.heightDp * density
            if (rowBottom >= gridTop && rowTop <= gridBottom) {
                if (line.title != null) {
                    textPaint.textAlign = Paint.Align.LEFT
                    textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                    textPaint.textSize = 13f*density
                    textPaint.color = panelTextColor
                    canvas.drawText(line.title, 12f*density, rowBottom - 5f*density, textPaint)
                }
                labels.forEachIndexed { col, emoji ->
                    val rect = RectF(col * cellW + gapPx, rowTop + gapPx / 2f, (col + 1) * cellW - gapPx, rowBottom - gapPx / 2f)
                    val hit = RectF(rect)
                    if (hit.intersect(0f, gridTop, width.toFloat(), gridBottom)) emojiPanelRects[emoji] = hit
                    if (emoji == emojiPressed) {
                        val pressedFill = Paint(keyPressedPaint).apply { color = defaultKeyFillFor(keyboardBg, special = false, pressed = true) }
                        canvas.drawRoundRect(rect, 10f * density, 10f * density, pressedFill)
                    }
                    textPaint.textAlign = Paint.Align.CENTER
                    textPaint.typeface = Typeface.DEFAULT
                    textPaint.textSize = 26f * density
                    textPaint.color = panelTextColor
                    canvas.drawText(emoji, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                }
            }
        }
        canvas.restore()
        drawPanelScrollIndicator(canvas, density, gridTop, gridBottom, emojiPanelScrollPx, maxScroll)

        if (editingEmojiQuery) drawQueryKeys(canvas, gridBottom, bottom, density, keyboardBg)
        else drawPanelFooter(canvas, density, gridBottom, bottom, keyboardBg, panelTextColor, emojiPanelControlRects, emojiPanelMoved)
        drawEmojiVariantPopup(canvas, density)
    }

    private fun drawEmojiVariantPopup(canvas: Canvas, density: Float) {
        if (emojiVariantOptions.isEmpty()) return
        val count = emojiVariantOptions.size
        val cell = 42f * density
        val pad = 6f * density
        val bubbleW = count * cell + pad * 2f
        val bubbleH = 50f * density
        val centerX = emojiDownX.coerceIn(bubbleW / 2f + 4f * density, width - bubbleW / 2f - 4f * density)
        val bottomLimit = (height - bottomSafeInsetPx - 6f * density).coerceAtLeast(bubbleH + 6f * density)
        val bubbleBottom = (emojiDownY - 14f * density).coerceIn(bubbleH + 6f * density, bottomLimit)
        val rect = RectF(centerX - bubbleW / 2f, bubbleBottom - bubbleH, centerX + bubbleW / 2f, bubbleBottom)
        val keyboardBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val style = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val fill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        canvas.drawRoundRect(rect, 18f * density, 18f * density, fill)
        drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, style, density)
        emojiVariantChoiceRects.clear()
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 25f * density
        textPaint.typeface = Typeface.DEFAULT
        emojiVariantOptions.forEachIndexed { index, emoji ->
            val item = RectF(rect.left + pad + index * cell, rect.top + 4f * density, rect.left + pad + (index + 1) * cell, rect.bottom - 4f * density)
            emojiVariantChoiceRects.add(item)
            if (index == emojiVariantSelectedIndex) {
                val selectedPaint = Paint(toolbarActivePaint).apply { color = defaultKeyFillFor(keyboardBg, special = true, pressed = true) }
                canvas.drawRoundRect(item, 14f * density, 14f * density, selectedPaint)
            }
            canvas.drawText(emoji, item.centerX(), item.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }
        textPaint.typeface = Typeface.DEFAULT_BOLD
    }

    private fun handleDebugOptionsDown(x: Float, y: Float): Boolean {
        if (!debugMode || themeEditorMode) return false
        return debugOverlayToggleRect.contains(x, y) || debugTouchesToggleRect.contains(x, y) || debugSpacePeriodToggleRect.contains(x, y) || debugInteractionLogToggleRect.contains(x, y)
    }

    private fun handleDebugOptionsUp(x: Float, y: Float): Boolean {
        if (!debugMode || themeEditorMode) return false
        return when {
            debugOverlayToggleRect.contains(x, y) -> {
                showDebugOverlay = !showDebugOverlay
                toolbarListener?.onDebugOverlayToggle(showDebugOverlay)
                true
            }
            debugTouchesToggleRect.contains(x, y) -> {
                showTouchDots = !showTouchDots
                toolbarListener?.onDebugTouchesToggle(showTouchDots)
                true
            }
            debugSpacePeriodToggleRect.contains(x, y) -> {
                doubleSpacePeriod = !doubleSpacePeriod
                toolbarListener?.onDoubleSpacePeriodToggle(doubleSpacePeriod)
                true
            }
            debugInteractionLogToggleRect.contains(x, y) -> {
                interactionLogEnabled = !interactionLogEnabled
                toolbarListener?.onInteractionLogToggle(interactionLogEnabled)
                true
            }
            else -> false
        }
    }

    private fun drawDebugOptionsBar(canvas: Canvas, density: Float, keyboardBg: Int) {
        val h = debugOptionsHeightPx()
        val top = debugOptionsTopPx
        val barPaint = Paint(toolbarPaint).apply { color = keyboardBg }
        val buttonPaint = Paint(toolbarButtonPaint).apply { color = defaultKeyFillFor(keyboardBg, special = true, pressed = false) }
        val activePaint = Paint(toolbarActivePaint).apply { color = Color.parseColor("#FFFFD166") }
        val margin = 8f * density
        val gap = 6f * density
        val usable = width.toFloat() - margin * 2f - gap * 3f
        val itemW = usable / 4f
        debugOverlayToggleRect.set(margin, top + 6f * density, margin + itemW, top + h - 6f * density)
        debugTouchesToggleRect.set(debugOverlayToggleRect.right + gap, top + 6f * density, debugOverlayToggleRect.right + gap + itemW, top + h - 6f * density)
        debugSpacePeriodToggleRect.set(debugTouchesToggleRect.right + gap, top + 6f * density, debugTouchesToggleRect.right + gap + itemW, top + h - 6f * density)
        debugInteractionLogToggleRect.set(debugSpacePeriodToggleRect.right + gap, top + 6f * density, width.toFloat() - margin, top + h - 6f * density)
        canvas.drawRect(0f, top, width.toFloat(), top + h, barPaint)
        drawDebugOptionButton(canvas, debugOverlayToggleRect, "Overlay", showDebugOverlay, buttonPaint, activePaint, density)
        drawDebugOptionButton(canvas, debugTouchesToggleRect, "Touches", showTouchDots, buttonPaint, activePaint, density)
        drawDebugOptionButton(canvas, debugSpacePeriodToggleRect, "Space .", doubleSpacePeriod, buttonPaint, activePaint, density)
        drawDebugOptionButton(canvas, debugInteractionLogToggleRect, "Log", interactionLogEnabled, buttonPaint, activePaint, density)
    }

    private fun drawDebugOptionButton(
        canvas: Canvas,
        rect: RectF,
        label: String,
        active: Boolean,
        offPaint: Paint,
        onPaint: Paint,
        density: Float
    ) {
        val fill = if (active) onPaint else offPaint
        canvas.drawRoundRect(rect, 14f * density, 14f * density, fill)
        textPaint.textSize = 12f * density
        textPaint.color = readableTextColorFor(fill.color)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
    }

    private fun clipboardPanelMaxScrollPx(): Float {
        val itemCount = visibleClipboardItems().size
        if (itemCount == 0) return 0f
        val density = resources.displayMetrics.density
        val bottom = fullPanelContentBottom()
        val viewportH = (bottom - 48f * density).coerceAtLeast(0f)
        val contentH = itemCount * 58f * density
        return (contentH - viewportH + 6f * density).coerceAtLeast(0f)
    }

    private fun handleClipboardPanelMove(x: Float, y: Float): Boolean {
        if (!clipboardPanelOpen || themeEditorMode) return false
        val dy = y - clipboardPanelLastTouchY
        val totalDx = kotlin.math.abs(x - clipboardPanelDownX)
        val totalDy = kotlin.math.abs(y - clipboardPanelDownY)
        val threshold = 6f * resources.displayMetrics.density
        clipboardPanelLastTouchY = y
        if (!clipboardPanelMoved && totalDx < threshold && totalDy < threshold) return true
        clipboardPanelMoved = true
        repeatHandler.removeCallbacks(clipboardLongPressRunnable)
        clipboardPanelScrollPx = (clipboardPanelScrollPx - dy).coerceIn(0f, clipboardPanelMaxScrollPx())
        invalidate()
        return true
    }

    private fun handleToolbarOrClipboardDown(x: Float, y: Float): Boolean {
        if (themeEditorMode) return false
        if (!clipboardPanelOpen && (terminalPanelOpen || emojiPanelOpen)) return false
        if (!showToolbar) return false
        if (clipboardPanelOpen) {
            clipboardPanelDownX = x
            clipboardPanelDownY = y
            clipboardPanelLastTouchY = y
            clipboardPanelMoved = false
            clipboardLongPressFired = false
            repeatHandler.removeCallbacks(clipboardLongPressRunnable)
            // Long-press saves the item as a note; only arm it over the row body, not the
            // pin/delete icon zones, so those single-tap actions stay unambiguous.
            val pressedId = clipboardItemRects.entries.firstOrNull { it.value.contains(x, y) }?.key
            val overIcon = clipboardPinRects.values.any { it.contains(x, y) } || clipboardDeleteRects.values.any { it.contains(x, y) }
            clipboardLongPressId = if (pressedId != null && !overIcon) pressedId else null
            clipboardLongPressId?.let { repeatHandler.postDelayed(clipboardLongPressRunnable, CLIPBOARD_SAVE_AS_NOTE_LONG_PRESS_MS) }
            return true
        }
        val hit = actionBarButtonRects.entries.firstOrNull { it.value.contains(x, y) } ?: return false
        // Parity with the main keyboard ⌫: holding the action-bar backspace button repeats.
        val action = currentActionButtons().getOrNull(hit.key)?.action
        if (action == KeyboardPrefs.ACTION_BACKSPACE) armPanelBackspaceRepeat(KEY_BACKSPACE)
        if (action == KeyboardPrefs.ACTION_ENTER) armPanelEnterLongPress(KEY_ENTER)
        return true
    }

    private fun notesPanelMaxScrollPx(): Float {
        if (notesItems.isEmpty()) return 0f
        val density = resources.displayMetrics.density
        val bottom = fullPanelContentBottom()
        val viewportH = (bottom - 48f * density).coerceAtLeast(0f)
        val contentH = notesItems.size * NOTES_ROW_DP * density
        return (contentH - viewportH + 6f * density).coerceAtLeast(0f)
    }

    private fun handleDictionaryPanelDown(x: Float, y: Float): Boolean {
        if (themeEditorMode || !dictionaryPanelOpen) return false
        dictionaryPanelDownX = x
        dictionaryPanelDownY = y
        dictionaryPanelLastTouchY = y
        dictionaryPanelMoved = false
        return true
    }

    private fun handleDictionaryPanelMove(x: Float, y: Float): Boolean {
        if (!dictionaryPanelOpen || themeEditorMode) return false
        val dy = y - dictionaryPanelLastTouchY
        val dx = kotlin.math.abs(x - dictionaryPanelDownX)
        val totalDy = kotlin.math.abs(y - dictionaryPanelDownY)
        val threshold = 6f * resources.displayMetrics.density
        dictionaryPanelLastTouchY = y
        if (!dictionaryPanelMoved && dx < threshold && totalDy < threshold) return true
        dictionaryPanelMoved = true
        dictionaryPanelScrollPx = (dictionaryPanelScrollPx - dy).coerceIn(0f, dictionaryPanelMaxScrollPx())
        invalidate()
        return true
    }

    private fun handleDictionaryPanelUp(x: Float, y: Float): Boolean {
        if (!dictionaryPanelOpen) return false
        if (dictionaryPanelMoved) {
            dictionaryPanelMoved = false
            endPanelDrag("dictionary", dictionaryPanelMaxScrollPx())
            return true
        }
        if (toolbarCloseRect.contains(x, y)) {
            closeDictionaryPanel()
            return true
        }
        val addSlop = 12f * resources.displayMetrics.density
        // The padded hit zone must stop short of the close button, which is tested first —
        // otherwise a near-miss on "+ Add" reads as "×" and silently closes the panel.
        if (dictionaryAddRect.contains(x, y) ||
            (x >= dictionaryAddRect.left - addSlop &&
                x <= minOf(dictionaryAddRect.right + addSlop, toolbarCloseRect.left) &&
                y >= dictionaryAddRect.top - addSlop &&
                y <= dictionaryAddRect.bottom + addSlop)) {
            toolbarListener?.onDictionaryAddRequested()
            return true
        }
        dictionaryItemRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
            toolbarListener?.onDictionaryEntrySelected(it.key)
        }
        return true
    }

    private fun handleNotesPanelDown(x: Float, y: Float): Boolean {
        if (themeEditorMode || !notesPanelOpen) return false
        notesPanelDownX = x
        notesPanelDownY = y
        notesPanelLastTouchY = y
        notesPanelMoved = false
        return true
    }

    private fun handleNotesPanelMove(x: Float, y: Float): Boolean {
        if (!notesPanelOpen || themeEditorMode) return false
        val dy = y - notesPanelLastTouchY
        val totalDx = kotlin.math.abs(x - notesPanelDownX)
        val totalDy = kotlin.math.abs(y - notesPanelDownY)
        val threshold = 6f * resources.displayMetrics.density
        notesPanelLastTouchY = y
        if (!notesPanelMoved && totalDx < threshold && totalDy < threshold) return true
        notesPanelMoved = true
        notesPanelScrollPx = (notesPanelScrollPx - dy).coerceIn(0f, notesPanelMaxScrollPx())
        invalidate()
        return true
    }

    private fun handleNotesPanelUp(x: Float, y: Float): Boolean {
        if (!notesPanelOpen) return false
        if (notesPanelMoved) {
            notesPanelMoved = false
            endPanelDrag("notes", notesPanelMaxScrollPx())
            return true
        }
        if (toolbarCloseRect.contains(x, y)) {
            closeNotesPanel()
            return true
        }
        if (notesNewRect.contains(x, y)) {
            toolbarListener?.onNoteCreateRequested()
            return true
        }
        if (notesManageRect.contains(x, y)) {
            toolbarListener?.onNotesManageRequested()
            return true
        }
        notesDeleteRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
            toolbarListener?.onNoteItemDelete(it.key)
            return true
        }
        notesItemRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
            toolbarListener?.onNoteItemSelected(it.key)
            return true
        }
        return true
    }

    private fun selectBlockThemeTarget(x: Float, y: Float): Boolean {
        if (suggestionBarEnabled && layoutBlockBounds[KeyboardPrefs.BLOCK_SUGGESTION_BAR]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.SUGGESTION_BAR
            themeSelectionListener?.invoke(KeyThemeTokens.SUGGESTION_BAR, "Suggestion Bar")
            return true
        }
        if (showScrollingTextRow && layoutBlockBounds[KeyboardPrefs.BLOCK_SCROLLING_TEXT_ROW]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.SCROLLING_TEXT_ROW
            themeSelectionListener?.invoke(KeyThemeTokens.SCROLLING_TEXT_ROW, "Scrolling Text Row")
            return true
        }
        if (effectiveNumberRowVisible() && layoutBlockBounds[KeyboardPrefs.BLOCK_NUMBER_ROW]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.NUMBER_ROW
            themeSelectionListener?.invoke(KeyThemeTokens.NUMBER_ROW, "Number Row")
            return true
        }
        if (effectiveArrowRowVisible() && layoutBlockBounds[KeyboardPrefs.BLOCK_ARROW_ROW]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.ARROW_ROW
            themeSelectionListener?.invoke(KeyThemeTokens.ARROW_ROW, "Arrow Row")
            return true
        }
        if (showToolbar && layoutBlockBounds[KeyboardPrefs.BLOCK_ACTION_BAR]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.ACTION_BAR
            themeSelectionListener?.invoke(KeyThemeTokens.ACTION_BAR, "Action Bar")
            return true
        }
        if (showEmojiBar && layoutBlockBounds[KeyboardPrefs.BLOCK_EMOJI_BAR]?.contains(x, y) == true) {
            selectedThemeToken = KeyThemeTokens.EMOJI_BAR
            themeSelectionListener?.invoke(KeyThemeTokens.EMOJI_BAR, "Emoji Bar")
            return true
        }
        return false
    }

    private fun handleToolbarOrClipboardUp(x: Float, y: Float): Boolean {
        if (!showToolbar) return false
        if (clipboardPanelOpen) {
            repeatHandler.removeCallbacks(clipboardLongPressRunnable)
            clipboardLongPressId = null
            // A fired long press is consumed by the ACTION_UP guard before this runs, so it
            // is deliberately not re-checked here — the panel may already be closed by then.
            if (clipboardPanelMoved) {
                clipboardPanelMoved = false
                endPanelDrag("clipboard", clipboardPanelMaxScrollPx())
                return true
            }
            if (toolbarCloseRect.contains(x, y)) {
                closeClipboardPanel()
                return true
            }
            if (clipboardStarToggleRect.contains(x, y)) {
                clipboardShowPinnedOnly = !clipboardShowPinnedOnly
                clipboardPanelScrollPx = 0f
                invalidate()
                return true
            }
            clipboardDeleteRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
                toolbarListener?.onClipboardItemDelete(it.key)
                return true
            }
            clipboardPinRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
                toolbarListener?.onClipboardItemPinToggle(it.key)
                return true
            }
            clipboardItemRects.entries.firstOrNull { it.value.contains(x, y) }?.let {
                toolbarListener?.onClipboardItemSelected(it.key)
                return true
            }
            return true
        }
        // Split clipboard pill: preview zone pastes the last copied text, icon zone opens the panel.
        if (!clipboardPreviewRect.isEmpty) {
            if (clipboardPreviewRect.contains(x, y)) {
                toolbarListener?.onClipboardPreviewPaste()
                return true
            }
            if (clipboardIconRect.contains(x, y)) {
                toolbarListener?.onClipboardRequested()
                return true
            }
        }
        val hit = actionBarButtonRects.entries.firstOrNull { it.value.contains(x, y) } ?: return false
        val action = currentActionButtons().getOrNull(hit.key)?.action ?: return false
        // Same release rule as the main keyboard ⌫: a hold that already repeated must not
        // also fire a trailing single backspace on ACTION_UP.
        if (action == KeyboardPrefs.ACTION_BACKSPACE &&
            PanelKeyDispatch.shouldSuppressTapAfterRepeat(KEY_BACKSPACE, stopDeleteRepeat())) {
            return true
        }
        if (action == KeyboardPrefs.ACTION_ENTER &&
            PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(KEY_ENTER, longPressFired)) {
            return true
        }
        handleActionBarButton(action)
        return true
    }

    private fun handleActionBarButton(action: String) {
        when (action) {
            // ⌫/Enter go through fireKey — the main keyboard's own dispatch — so the
            // action-bar twins inherit double-tap delete-word, the full IME backspace
            // ladder, composer interception, and the Enter behavior pref.
            KeyboardPrefs.ACTION_BACKSPACE -> fireKey(KEY_BACKSPACE)
            KeyboardPrefs.ACTION_ENTER -> fireKey(KEY_ENTER)
            KeyboardPrefs.ACTION_CLIPBOARD -> toolbarListener?.onClipboardRequested()
            KeyboardPrefs.ACTION_SETTINGS -> toolbarListener?.onSettingsRequested()
            KeyboardPrefs.ACTION_SYMBOLS -> toggleSymbolMode()
            KeyboardPrefs.ACTION_SYMBOL_PAGE -> toggleSymbolMode()
            KeyboardPrefs.ACTION_PREV_PAGE -> {
                currentActionBarPage = if (currentActionBarPage <= 0) actionBarPages.lastIndex.coerceAtLeast(0) else currentActionBarPage - 1
                invalidate()
            }
            KeyboardPrefs.ACTION_NEXT_PAGE -> {
                currentActionBarPage = if (currentActionBarPage >= actionBarPages.lastIndex) 0 else currentActionBarPage + 1
                invalidate()
            }
            KeyboardPrefs.ACTION_EMOJI -> {
                emojiPanelOpen = !emojiPanelOpen
                if (emojiPanelOpen) {
                    clipboardPanelOpen = false
                    notesPanelOpen = false
                    dictionaryPanelOpen = false
                    terminalPanelOpen = false
                    calculatorPanelOpen = false
                    trackpadPanelOpen = false
                    webPanelOpen = false
                    terminalCtrlArmed = false
                    terminalPanelRects.clear()
                }
                invalidate()
            }
            KeyboardPrefs.ACTION_CALCULATOR -> openCalculatorPanel()
            KeyboardPrefs.ACTION_WRITER -> if (writerPanelOpen) closeWriterPanel() else openWriterPanel()
            KeyboardPrefs.ACTION_TRACKPAD -> if (trackpadPanelOpen) closeTrackpadPanel() else openTrackpadPanel()
            KeyboardPrefs.ACTION_NUMPAD -> if (numberPadMode) exitNumberPadMode() else enterNumberPadMode()
            KeyboardPrefs.ACTION_NOTES -> if (notesPanelOpen) closeNotesPanel() else toolbarListener?.onNotesRequested()
            else -> toolbarListener?.onActionBarButton(action)
        }
    }

    private fun currentActionButtons(): List<KeyboardPrefs.ActionBarButton> {
        if (actionBarPages.isEmpty()) return emptyList()
        currentActionBarPage = currentActionBarPage.coerceIn(0, actionBarPages.lastIndex)
        return actionBarPages[currentActionBarPage].buttons
    }

    private fun drawSuggestionBar(canvas: Canvas, density: Float) {
        val h = suggestionBarHeightPx()
        val top = suggestionBarTopPx
        val keyboardBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val wordStyle = themeStyleForToken(KeyThemeTokens.SUGGESTION_BAR)
        val backgroundStyle = themeStyleForToken(KeyThemeTokens.SUGGESTION_BAR_BACKGROUND)
        val imageActive = backgroundImageActive()
        val barBg = firstOpaqueOr(keyboardBg, backgroundStyle.fillColor)
        val drawnBarBg = firstOpaqueOr(Color.TRANSPARENT, backgroundStyle.fillColor)
        val rowFill = if (imageActive) imageRowSurfaceFill(drawnBarBg) else drawnBarBg
        val buttonPaint = themedFillPaint(Paint(toolbarButtonPaint).apply {
            color = if (imageActive) translucentButtonColor(defaultKeyFillFor(barBg, special = true, pressed = false)) else defaultKeyFillFor(barBg, special = true, pressed = false)
        }, wordStyle, false)
        // Avoid chips disappearing into an identically-colored bar, but only force a
        // fallback button color when the auto text color would also be invisible against
        // that chip. This lets intentional black-on-black choices survive as long as the
        // words are still readable (e.g. black chips with white text on a dark theme).
        val autoTextColorForChip = readableTextColorFor(buttonPaint.color)
        if (colorDistance(buttonPaint.color, rowFill) < 42 && colorDistance(buttonPaint.color, autoTextColorForChip) < 72) {
            buttonPaint.color = if (isDarkColor(rowFill)) {
                blendToward(rowFill, Color.WHITE, 0.16f)
            } else {
                blendToward(rowFill, Color.BLACK, 0.10f)
            }
        }
        // Follow the key fill: chips show a background only when the fill is set,
        // otherwise the words float on the bar (text contrasts the bar itself).
        val chipHasBg = styleHasVisibleFill(wordStyle)
        val chipTextBg = if (chipHasBg) buttonPaint.color else barBg
        val requestedTextColor = wordStyle.textColor ?: readableTextColorFor(chipTextBg)
        val textColor = if (colorDistance(requestedTextColor, chipTextBg) < 72) {
            readableTextColorFor(chipTextBg)
        } else {
            requestedTextColor
        }
        val corner = 14f * density
        val bgPaint = Paint(toolbarPaint).apply { color = rowFill }
        val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        suggestionRects.clear()
        val rowRect = RectF(0f, top, width.toFloat(), top + h)
        canvas.drawRect(rowRect, bgPaint)
        drawRowFadeBlend(canvas, rowRect, 0f)
        if (themeEditorMode && selectedThemeToken == KeyThemeTokens.SUGGESTION_BAR) {
            val inset = 2f * density
            canvas.drawRoundRect(RectF(rowRect.left + inset, rowRect.top + inset, rowRect.right - inset, rowRect.bottom - inset), 10f * density, 10f * density, themeSelectionPaint)
        }
        val side = 8f * density
        val gap = 6f * density

        val shown = suggestions.take(suggestionMaxShown)
        if (shown.isEmpty()) return
        val startX = side
        val itemW = ((width - startX - side - gap * (shown.size - 1)) / shown.size).coerceAtLeast(54f * density)
        shown.forEachIndexed { index, word ->
            val left = startX + index * (itemW + gap)
            val rect = RectF(left, top + 6f * density, (left + itemW).coerceAtMost(width - side), top + h - 6f * density)
            suggestionRects[index] = rect
            if (chipHasBg) {
                canvas.drawRoundRect(rect, corner, corner, buttonPaint)
            }
            // Draw the border outside the fill check so an explicit themed border outlines
            // a borderless/floating chip too, matching how normal keys behave.
            drawThemedDefaultBorder(canvas, rect, buttonPaint.color, barBg, wordStyle, density)
            if (themeEditorMode && selectedThemeToken == KeyThemeTokens.SUGGESTION_BAR) {
                val inset = 1.5f * density
                canvas.drawRoundRect(RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset), 12f * density, 12f * density, themeSelectionPaint)
            }
            textPaint.textSize = (wordStyle.fontSizeSp ?: 14f) * density
            textPaint.color = textColor
            textPaint.typeface = wordStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
            textPaint.letterSpacing = wordStyle.letterSpacingEm ?: 0f
            val label = ellipsizeForWidth(word, rect.width() - 14f * density, textPaint)
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            suggestionIndicators[word]?.let { indicatorColor ->
                indicatorPaint.color = indicatorColor
                canvas.drawCircle(rect.left + 9f * density, rect.centerY(), 3f * density, indicatorPaint)
            }
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.letterSpacing = 0f
        }
    }

    private fun handleSuggestionDown(x: Float, y: Float): Boolean {
        if (themeEditorMode) return false
        return suggestionBarEnabled && suggestionRects.values.any { it.contains(x, y) }
    }

    private fun handleSuggestionUp(x: Float, y: Float): Boolean {
        if (themeEditorMode) return false
        if (!suggestionBarEnabled) return false
        if (suggestions.isEmpty()) return false
        val hit = suggestionRects.entries.firstOrNull { it.value.contains(x, y) } ?: return false
        suggestions.getOrNull(hit.key)?.let { keyListener?.onSuggestionSelected(it) }
        return true
    }

    private fun drawToolbar(canvas: Canvas, density: Float) {
        val h = toolbarHeightPx()
        val keyboardBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val imageActive = backgroundImageActive()
        val actionButtonStyle = themeStyleForToken(KeyThemeTokens.ACTION_BAR)
        val actionBarBackgroundStyle = themeStyleForToken(KeyThemeTokens.ACTION_BAR_BACKGROUND)
        // Bar background = its own action_bar_background override only (or keyboard bg).
        // action_bar (the button token) carries All Key Fill for the buttons, so it must
        // not tint the bar strip.
        val barBg = firstOpaqueOr(keyboardBg, actionBarBackgroundStyle.fillColor)
        val drawnBarBg = firstOpaqueOr(Color.TRANSPARENT, actionBarBackgroundStyle.fillColor)
        val toolbarBg = Paint(toolbarPaint).apply { color = if (imageActive) imageRowSurfaceFill(drawnBarBg) else drawnBarBg }
        val toolbarButton = themedFillPaint(Paint(toolbarButtonPaint).apply { color = if (imageActive) translucentButtonColor(defaultKeyFillFor(barBg, special = true, pressed = false)) else defaultKeyFillFor(barBg, special = true, pressed = false) }, actionButtonStyle, false)
        val toolbarActive = themedFillPaint(Paint(toolbarActivePaint).apply { color = if (imageActive) translucentButtonColor(defaultKeyFillFor(barBg, special = true, pressed = true), 235) else defaultKeyFillFor(barBg, special = true, pressed = true) }, actionButtonStyle, true)
        val top = toolbarTopPx
        toolbarClipboardRect.setEmpty()
        clipboardIconRect.setEmpty()
        clipboardPreviewRect.setEmpty()
        toolbarSymbolModeRect.setEmpty()
        toolbarSymbolPageRect.setEmpty()
        toolbarSettingsRect.setEmpty()
        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + h - 6f * density)
        actionBarButtonRects.clear()
        canvas.drawRect(0f, top, width.toFloat(), top + h, toolbarBg)
        drawRowFadeBlend(canvas, RectF(0f, top, width.toFloat(), top + h), 0f)
        if (themeEditorMode && selectedThemeToken == KeyThemeTokens.ACTION_BAR) {
            val inset = 2f * density
            canvas.drawRoundRect(RectF(inset, top + inset, width.toFloat() - inset, top + h - inset), 10f * density, 10f * density, themeSelectionPaint)
        }

        fun actionToken(action: String): String = KeyThemeTokens.ACTION_BAR

        fun actionLabel(action: String): String = when (action) {
            KeyboardPrefs.ACTION_CLIPBOARD -> if (clipboardButtonPreviewEnabled && latestClipboardPreview.isNotBlank()) latestClipboardPreview else "Clip"
            KeyboardPrefs.ACTION_SYMBOLS -> symbolModeLabel()
            KeyboardPrefs.ACTION_SYMBOL_PAGE -> symbolPageLabel()
            else -> KeyboardPrefs.actionBarButtonLabel(action)
        }

        fun drawToolbarButton(rect: RectF, token: String, label: String, active: Boolean = false, textSizeSp: Float = 14f) {
            val style = if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) mergedKeyStyleFor(token, KeyThemeTokens.ACTION_BAR) else KeyStyle()
            val fill = themedFillPaint(if (active) toolbarActive else toolbarButton, style, active)
            // Follow the key fill: only paint a button background when the fill is set
            // (or the button is active), otherwise the button floats on the bar.
            val hasButtonBg = active || styleHasVisibleFill(style)
            val textColor = style.textColor ?: readableTextColorFor(if (hasButtonBg) fill.color else barBg)
            if (hasButtonBg) {
                canvas.drawRoundRect(rect, 14f * density, 14f * density, fill)
            }
            // Draw the border outside the fill check so an explicit themed border outlines
            // a borderless/floating button too, matching how normal keys behave.
            drawThemedDefaultBorder(canvas, rect, fill.color, barBg, style, density)
            if (themeEditorMode && selectedThemeToken == token) {
                val inset = 1.5f * density
                val selectionRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                canvas.drawRoundRect(selectionRect, 12f * density, 12f * density, themeSelectionPaint)
            }
            textPaint.textSize = textSizeSp * density
            textPaint.color = textColor
            textPaint.typeface = style.resolveTypeface(Typeface.DEFAULT_BOLD)
            val fitted = ellipsizeForWidth(label, rect.width() - 12f * density, textPaint)
            val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            if (fitted == "🎤") {
                // Use the same vector mic glyph as the spacebar hint so the action-bar
                // mic matches the spacebar mic instead of a color emoji. Center it by
                // its glyph box, not by a text baseline, so it sits vertically centered
                // in the action-bar chip.
                val box = textPaint.textSize * 1.15f
                drawMicGlyph(canvas, rect.centerX(), rect.centerY(), box, textPaint.color)
            } else {
                canvas.drawText(fitted, rect.centerX(), textY, textPaint)
            }
            textPaint.typeface = Typeface.DEFAULT_BOLD
        }

        if (clipboardPanelOpen) {
            drawToolbarButton(toolbarCloseRect, KeyThemeTokens.ACTION_BAR, "×")
            return
        }

        val buttons = currentActionButtons()
        if (buttons.isEmpty()) return
        val side = 8f * density
        val gap = 6f * density
        val itemW = ((width - side * 2f - gap * (buttons.size - 1)) / buttons.size).coerceAtLeast(34f * density)
        var x = side
        buttons.forEachIndexed { index, button ->
            val rect = RectF(x, top + 6f * density, (x + itemW).coerceAtMost(width - side), top + h - 6f * density)
            actionBarButtonRects[index] = rect
            when (button.action) {
                KeyboardPrefs.ACTION_CLIPBOARD -> toolbarClipboardRect.set(rect)
                KeyboardPrefs.ACTION_SYMBOLS -> toolbarSymbolModeRect.set(rect)
                KeyboardPrefs.ACTION_SYMBOL_PAGE -> toolbarSymbolPageRect.set(rect)
                KeyboardPrefs.ACTION_SETTINGS -> toolbarSettingsRect.set(rect)
            }
            val active = when (button.action) {
                KeyboardPrefs.ACTION_CLIPBOARD -> clipboardPanelOpen
                KeyboardPrefs.ACTION_SYMBOLS -> symbolMode
                KeyboardPrefs.ACTION_EMOJI -> emojiPanelOpen
                KeyboardPrefs.ACTION_NUMPAD -> numberPadMode
                else -> false
            }
            val textSize = when (button.action) {
                KeyboardPrefs.ACTION_SETTINGS,
                KeyboardPrefs.ACTION_SPEECH_TO_TEXT,
                KeyboardPrefs.ACTION_SYMBOLS -> 17f
                else -> 13f
            }
            val showClipboardPreview = button.action == KeyboardPrefs.ACTION_CLIPBOARD &&
                clipboardButtonPreviewEnabled && latestClipboardPreview.isNotBlank()
            if (showClipboardPreview) {
                // One pill, two tap zones: "Clip" icon (opens panel) | copied-text preview (pastes).
                drawToolbarButton(rect, actionToken(button.action), "", active, textSize)
                val style = if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) keyboardTheme.styleFor(actionToken(button.action)) else KeyStyle()
                // Match drawToolbarButton's text contrast: when the button floats (no
                // fill) the text sits on the bar, so contrast against barBg, not the
                // unused base paint — otherwise auto text color is wrong on dark bars.
                val fill = themedFillPaint(if (active) toolbarActive else toolbarButton, style, active)
                val hasButtonBg = active || styleHasVisibleFill(style)
                val textColor = style.textColor ?: readableTextColorFor(if (hasButtonBg) fill.color else barBg)
                textPaint.color = textColor
                textPaint.typeface = style.resolveTypeface(Typeface.DEFAULT_BOLD)
                textPaint.textSize = 12f * density
                val iconLabel = "Clip"
                val iconW = (textPaint.measureText(iconLabel) + 18f * density).coerceIn(rect.width() * 0.28f, rect.width() * 0.6f)
                clipboardIconRect.set(rect.left, rect.top, rect.left + iconW, rect.bottom)
                clipboardPreviewRect.set(rect.left + iconW, rect.top, rect.right, rect.bottom)
                val dividerX = rect.left + iconW
                canvas.drawLine(dividerX, rect.top + 7f * density, dividerX, rect.bottom - 7f * density,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (textColor and 0x00FFFFFF) or 0x55000000; strokeWidth = 1f * density })
                val baselineOffset = -(textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(iconLabel, clipboardIconRect.centerX(), clipboardIconRect.centerY() + baselineOffset, textPaint)
                val fitted = ellipsizeForWidth(latestClipboardPreview, clipboardPreviewRect.width() - 12f * density, textPaint)
                canvas.drawText(fitted, clipboardPreviewRect.centerX(), clipboardPreviewRect.centerY() + baselineOffset, textPaint)
                textPaint.typeface = Typeface.DEFAULT_BOLD
            } else {
                drawToolbarButton(rect, actionToken(button.action), actionLabel(button.action), active, textSize)
            }
            x += itemW + gap
        }
    }


    // One measured offset per insertion point. Calculator keys are single BMP glyphs.
    private fun drawCalculatorExpression(canvas: Canvas, d: Float, paint: Paint) {
        val expr = calculatorExpression.toString()
        val left = 16f*d
        val right = (width - left).coerceAtLeast(left + 1f)
        val viewport = right-left
        val widths = FloatArray(expr.length)
        if (expr.isNotEmpty()) paint.getTextWidths(expr, widths)
        calculatorOffsets = FloatArray(expr.length+1)
        for (i in widths.indices) calculatorOffsets[i+1] = calculatorOffsets[i] + widths[i]
        val total = calculatorOffsets.last()
        val caret = calculatorOffsets[calculatorCursor]
        calculatorMaxScroll = (total-viewport).coerceAtLeast(0f)
        if (calculatorReveal) {
            calculatorScroll = calculatorScroll.coerceIn(caret-viewport, caret)
            calculatorReveal = false
        }
        calculatorScroll = calculatorScroll.coerceIn(0f,calculatorMaxScroll)
        calculatorOrigin = maxOf(left,right-total) - calculatorScroll
        canvas.save()
        canvas.clipRect(left-2*d,0f,right+2*d,39f*d)
        if (expr.isEmpty()) canvas.drawText("0",right,30f*d,paint)
        else {
            canvas.drawText(expr,calculatorOrigin+total,30f*d,paint)
            val x = calculatorOrigin+caret
            if (x in left-0.5f..right+0.5f && !calculatorPanning) {
                val phase = (android.os.SystemClock.uptimeMillis()-calculatorBlinkStart) % 1000L
                if (phase < 500L) canvas.drawRect(x-d,8f*d,x+d,34f*d,paint)
                postInvalidateDelayed(500L-phase%500L)
            }
        }
        canvas.restore()
    }

    private fun handleCalculatorDisplay(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            calculatorTouchStart = event.x.takeIf { event.y in 0f..39f*d }
            calculatorScrollStart = calculatorScroll
            calculatorPanning = false
        }
        val start = calculatorTouchStart ?: return false
        val delta = event.x-start
        if (calculatorMaxScroll > 0 && kotlin.math.abs(delta) > 6*d) calculatorPanning = true
        if (calculatorPanning) calculatorScroll = (calculatorScrollStart-delta).coerceIn(0f,calculatorMaxScroll)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!calculatorPanning && event.actionMasked == MotionEvent.ACTION_UP && event.y in 0f..39f*d) {
                    val local = event.x-calculatorOrigin
                    calculatorCursor = (calculatorOffsets.indices.minByOrNull {
                        kotlin.math.abs(calculatorOffsets[it]-local)
                    } ?: 0).coerceAtMost(calculatorExpression.length)
                    calculatorReveal = true
                    calculatorBlinkStart = android.os.SystemClock.uptimeMillis()
                }
                calculatorTouchStart = null
                calculatorPanning = false
            }
        }
        invalidate()
        return true
    }

    private fun drawCalculatorPanel(canvas: Canvas, density: Float) {
        val top = 0f
        val bottom = fullPanelContentBottom()
        calculatorButtonRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.CALCULATOR_PANEL)
        val bg = panelStyle.fillColor ?: baseBg
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) })
        drawPanelEdgeFade(canvas, top, bottom)
        val textPaint = Paint(textPaint).apply { typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD); color = panelStyle.textColor ?: readableTextColorFor(bg); textAlign = Paint.Align.RIGHT; textSize = 20f * density }
        val subPaint = Paint(textPaint).apply { color = panelStyle.textColor ?: blendToward(readableTextColorFor(bg), bg, 0.18f); textSize = 16f * density }
        drawCalculatorExpression(canvas, density, textPaint)
        canvas.drawText(calculatorResult.ifBlank { " " }, width - 16f*density, top + 55f*density, subPaint)
        val labels = listOf(
            listOf("C", "(", ")", "⌫"),
            listOf("π", "e", "√", "^"),
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "-"),
            listOf("0", ".", "%", "+"),
            listOf("!", "=", "Insert", "Close")
        )
        val gridTop = top + 58f*density
        val rowH = ((bottom - gridTop - 8f*density) / labels.size).coerceAtLeast(34f*density)
        val gap = 4f*density
        labels.forEachIndexed { r, row ->
            val cellW = (width.toFloat() - gap * (row.size + 1).toFloat()) / row.size.toFloat()
            row.forEachIndexed { c, label ->
                val left = gap + c.toFloat() * (cellW + gap)
                val rect = RectF(left, gridTop + r.toFloat() * rowH + gap, left + cellW, gridTop + (r + 1).toFloat() * rowH)
                calculatorButtonRects[label] = rect
                val op = label in listOf("+","-","×","÷","^","√","=","Insert")
                val token = if (op) KeyThemeTokens.PANEL_ACTION else KeyThemeTokens.PANEL_ROW
                val style = themeStyleForToken(token)
                val paint = themedFillPaint(Paint(keyNormalPaint).apply { color = defaultKeyFillFor(bg, special = op, pressed = false) }, style, calculatorPressed == label)
                canvas.drawRoundRect(rect, 10f*density, 10f*density, paint)
                drawThemedDefaultBorder(canvas, rect, paint.color, bg, style, density)
                val tp = Paint(textPaint).apply { color = style.textColor ?: readableTextColorFor(paint.color); textAlign = Paint.Align.CENTER; textSize = (style.fontSizeSp ?: if (label == "Insert") 15f else 18f)*density; typeface = style.resolveTypeface(Typeface.DEFAULT_BOLD) }
                canvas.drawText(label, rect.centerX(), rect.centerY() - (tp.descent()+tp.ascent())/2f, tp)
            }
        }
    }

    private fun handleCalculatorUp(x: Float, y: Float): Boolean {
        val label = calculatorButtonRects.entries.firstOrNull { it.value.contains(x, y) }?.key ?: return true
        when (label) {
            "Close" -> closeCalculatorPanel()
            "C" -> { calculatorExpression.clear(); calculatorCursor = 0; calculatorResult = "" }
            "⌫" -> {
                if (calculatorCursor > 0) {
                    calculatorCursor--
                    calculatorExpression.deleteCharAt(calculatorCursor)
                    updateCalculatorPreview()
                }
            }
            "=" -> {
                updateCalculatorPreview()
                rememberCalculation()
            }
            "Insert" -> {
                updateCalculatorPreview()
                val out = calculatorResult
                if (out.isNotBlank() && out != calculatorBlackHoleMessage) { rememberCalculation(); toolbarListener?.onCalculatorResultSelected(out) }
                closeCalculatorPanel()
            }
            else -> {
                calculatorExpression.insert(calculatorCursor,label)
                calculatorCursor += label.length
                updateCalculatorPreview()
            }
        }
        calculatorReveal = true
        calculatorBlinkStart = android.os.SystemClock.uptimeMillis()
        invalidate()
        return true
    }

    private fun rememberCalculation() {
        if (calculatorResult.isNotBlank() && calculatorResult != calculatorBlackHoleMessage && !isSensitiveEditorForHistory())
            com.tmwrath.evokb.CalcHistory.add(context, calculatorExpression.toString(), calculatorResult)
    }

    private fun isSensitiveEditorForHistory() = (context as? android.inputmethodservice.InputMethodService)?.currentInputEditorInfo?.let {
        val type = it.inputType and android.text.InputType.TYPE_MASK_VARIATION
        it.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 || type in listOf(16,128,144,224)
    } ?: true

    private fun updateCalculatorPreview() {
        calculatorResult = if (calculatorExpression.isBlank()) "" else CalculatorEngine.evaluate(calculatorExpression.toString()).fold(
            { it.text },
            { e -> if (e.message == "Divide by zero") calculatorBlackHoleMessage else "" }
        )
    }

    // --- Writer (handwriting input) panel -------------------------------------

    private fun drawTrackpadPanel(canvas: Canvas, density: Float) {
        val top = 0f
        val bottom = fullPanelContentBottom()
        trackpadButtonRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val bg = panelStyle.fillColor ?: baseBg
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) })
        drawPanelEdgeFade(canvas, top, bottom)
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(bg)

        // Header: title + close.
        val headerH = 40f * density
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 14f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Trackpad", 12f * density, top + 26f * density, textPaint)
        val closeRect = RectF(width - 52f * density, top + 5f * density, width - 8f * density, top + headerH - 5f * density)
        trackpadButtonRects["Close"] = closeRect
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = true, pressed = false), false)
        canvas.drawRoundRect(closeRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, closeRect, closeFill.color, bg, closeStyle, density)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", closeRect.centerX(), closeRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        // Bottom action row: Home / End line jumps.
        val controlH = 52f * density
        val controlTop = (bottom - controlH).coerceAtLeast(top + headerH + 1f)
        val gap = 6f * density
        val buttonW = (width - gap * 3f) / 2f
        listOf("Home", "End").forEachIndexed { index, label ->
            val left = gap + index * (buttonW + gap)
            val rect = RectF(left, controlTop + 4f * density, left + buttonW, bottom - 6f * density)
            trackpadButtonRects[label] = rect
            val style = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
            val fill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = true, pressed = false), false)
            canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
            drawThemedDefaultBorder(canvas, rect, fill.color, bg, style, density)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = style.resolveTypeface(Typeface.DEFAULT_BOLD)
            textPaint.textSize = (style.fontSizeSp ?: 15f) * density
            textPaint.color = style.textColor ?: readableTextColorFor(fill.color)
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }

        // Central drag surface.
        trackpadSurfaceRect.set(8f * density, top + headerH + 4f * density, width - 8f * density, controlTop - 4f * density)
        val rowStyle = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
        val surfaceFill = themedButtonPaint(KeyThemeTokens.PANEL_ROW, panelRowFillFor(bg, pinned = false), false)
        canvas.drawRoundRect(trackpadSurfaceRect, 16f * density, 16f * density, surfaceFill)
        drawThemedDefaultBorder(canvas, trackpadSurfaceRect, surfaceFill.color, bg, rowStyle, density)

        // Caret context readout (before│after) centered on the surface.
        val onSurface = rowStyle.textColor ?: readableTextColorFor(surfaceFill.color)
        val centerY = trackpadSurfaceRect.centerY()
        textPaint.textAlign = Paint.Align.CENTER
        val ctx = trackpadContext
        if (ctx != null) {
            val before = ctx.before.takeLast(14).replace('\n', '⏎')
            val after = ctx.after.take(14).replace('\n', '⏎')
            textPaint.typeface = panelStyle.resolveTypeface(Typeface.MONOSPACE)
            textPaint.textSize = 15f * density
            textPaint.color = onSurface
            canvas.drawText("$before│$after", trackpadSurfaceRect.centerX(), centerY - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        } else {
            textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT)
            textPaint.textSize = 13f * density
            textPaint.color = blendToward(onSurface, surfaceFill.color, 0.35f)
            canvas.drawText("Drag to move the cursor", trackpadSurfaceRect.centerX(), centerY - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT)
        textPaint.textSize = 11f * density
        textPaint.color = blendToward(onSurface, surfaceFill.color, 0.45f)
        canvas.drawText("← → characters · ↑ ↓ lines", trackpadSurfaceRect.centerX(), trackpadSurfaceRect.bottom - 12f * density, textPaint)
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        textPaint.textAlign = Paint.Align.CENTER
    }

    /**
     * Web Panel: a compact URL-syntax utility opened by holding the period key. It is a
     * dismissible overlay rather than a new input layer — "ABC" and "×" both return to the
     * ordinary keyboard, and space/⌫/↵ stay available so it can never strand text entry.
     * Colors come from the shared panel theme tokens, so it follows every EvoKB theme.
     */
    private fun drawWebPanel(canvas: Canvas, density: Float) {
        webPanelTokenRects.clear()
        webPanelControlRects.clear()
        val top = 0f
        val bottom = fullPanelContentBottom()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val bg = panelStyle.fillColor ?: baseBg
        canvas.drawRect(
            0f, top, width.toFloat(), fullPanelVisualBottom(),
            Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) }
        )
        drawPanelEdgeFade(canvas, top, bottom)
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(bg)

        // Header: title + close.
        val headerH = 40f * density
        val actionStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = true, pressed = false), false)
        toolbarCloseRect.set(width - 52f * density, top + 5f * density, width - 8f * density, top + headerH - 5f * density)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, closeFill.color, bg, actionStyle, density)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        textPaint.color = panelTextColor
        textPaint.textSize = 14f * density
        // Keep a compact symbol in the panel header so the Web Panel has the same
        // immediately recognizable visual cue as the other keyboard tools.
        canvas.drawText("🌐  Web", 12f * density, top + 26f * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = actionStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        // Bottom control row: back to letters, space, ⌫, ↵.
        val controlH = 58f * density
        val gridTop = top + headerH
        val gridBottom = (bottom - controlH).coerceAtLeast(gridTop + 1f)
        val gap = 6f * density
        val controlKeys = WebPanelPolicy.CONTROL_KEYS
        // The spacebar takes two shares of a narrow row, so the controls always fit even in
        // the Side Dock's tall/narrow layout instead of running off the right edge.
        val controlRowW = width - gap * (controlKeys.size + 1)
        val fixedW = minOf(62f * density, controlRowW / (controlKeys.size + 1))
        val spaceW = controlRowW - fixedW * (controlKeys.size - 1)
        var controlX = gap
        controlKeys.forEach { key ->
            val buttonW = if (key == ' ') spaceW else fixedW
            val rect = RectF(controlX, gridBottom + gap, controlX + buttonW, bottom - gap)
            controlX = rect.right + gap
            webPanelControlRects[key] = rect
            val fill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = key != ' ', pressed = false), false)
            canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
            drawThemedDefaultBorder(canvas, rect, fill.color, bg, actionStyle, density)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = actionStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
            textPaint.textSize = (actionStyle.fontSizeSp ?: if (key == ' ') 15f else 19f) * density
            textPaint.letterSpacing = actionStyle.letterSpacingEm ?: 0f
            textPaint.color = actionStyle.textColor ?: readableTextColorFor(fill.color)
            val label = when (key) {
                KEY_SYM -> "ABC"
                ' ' -> panelSpacebarLabel()
                KEY_BACKSPACE -> "⌫"
                else -> "↵"
            }
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            textPaint.letterSpacing = 0f
        }

        // Token grid: fixed rows, so the buttons never move under the thumb. A narrow
        // surface (Side Dock, split landscape) reflows into fewer columns rather than
        // shrinking the buttons below a thumb-sized target; the token order never changes.
        val widestRow = WebPanelPolicy.TOKEN_ROWS.maxOf { it.size }
        val fittingColumns = (width / (48f * density)).toInt().coerceIn(2, widestRow)
        val rows = if (fittingColumns >= widestRow) {
            WebPanelPolicy.TOKEN_ROWS
        } else {
            WebPanelPolicy.TOKENS.chunked(fittingColumns)
        }
        val cellH = ((gridBottom - gridTop) / rows.size).coerceAtLeast(1f)
        val rowStyle = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
        val baseTokenSize = (rowStyle.fontSizeSp ?: 16f) * density
        rows.forEachIndexed { rowIndex, tokens ->
            val cellW = width / tokens.size.toFloat()
            tokens.forEachIndexed { col, token ->
                val rect = RectF(
                    col * cellW + gap / 2f,
                    gridTop + rowIndex * cellH + gap / 2f,
                    (col + 1) * cellW - gap / 2f,
                    gridTop + (rowIndex + 1) * cellH - gap / 2f
                )
                webPanelTokenRects[token] = rect
                val pressed = token == webPanelPressedToken
                val fill = themedButtonPaint(KeyThemeTokens.PANEL_ROW, defaultKeyFillFor(bg, special = false, pressed = pressed), pressed)
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
                drawThemedDefaultBorder(canvas, rect, fill.color, bg, rowStyle, density)
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.typeface = rowStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                textPaint.letterSpacing = rowStyle.letterSpacingEm ?: 0f
                textPaint.color = rowStyle.textColor ?: readableTextColorFor(fill.color)
                // Shrink rather than clip: "www." must stay legible on narrow screens and
                // at large themed font sizes.
                val maxTextWidth = rect.width() - 10f * density
                var textSize = baseTokenSize
                textPaint.textSize = textSize
                while (textSize > 9f * density && textPaint.measureText(token) > maxTextWidth) {
                    textSize -= density
                    textPaint.textSize = textSize
                }
                canvas.drawText(token, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                textPaint.letterSpacing = 0f
            }
        }
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawWriterPanel(canvas: Canvas, density: Float) {
        val top = 0f
        val bottom = fullPanelContentBottom()
        writerButtonRects.clear()
        writerCandidateRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val bg = panelStyle.fillColor ?: baseBg
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) })
        drawPanelEdgeFade(canvas, top, bottom)
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(bg)

        // Header: title + close.
        val headerH = 40f * density
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 14f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Writer", 12f * density, top + 26f * density, textPaint)
        val closeRect = RectF(width - 52f * density, top + 5f * density, width - 8f * density, top + headerH - 5f * density)
        writerButtonRects["Close"] = closeRect
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = true, pressed = false), false)
        canvas.drawRoundRect(closeRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, closeRect, closeFill.color, bg, closeStyle, density)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", closeRect.centerX(), closeRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        // Candidate row: recognition alternates; tap to replace the last commit.
        val candidateH = 38f * density
        val candidateTop = top + headerH
        if (writerCandidates.isNotEmpty()) {
            val shown = writerCandidates.take(5)
            val side = 8f * density
            val gapPx = 6f * density
            val itemW = (width - side * 2f - gapPx * (shown.size - 1)) / shown.size
            shown.forEachIndexed { index, candidate ->
                val left = side + index * (itemW + gapPx)
                val rect = RectF(left, candidateTop + 3f * density, left + itemW, candidateTop + candidateH - 3f * density)
                writerCandidateRects[index] = rect
                val selected = candidate.text == writerLastCommittedText && index == 0
                val fill = themedButtonPaint(KeyThemeTokens.PANEL_ROW, defaultKeyFillFor(bg, special = true, pressed = selected), selected)
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
                drawThemedDefaultBorder(canvas, rect, fill.color, bg, themeStyleForToken(KeyThemeTokens.PANEL_ROW), density)
                textPaint.textSize = 16f * density
                textPaint.color = panelStyle.textColor ?: readableTextColorFor(fill.color)
                canvas.drawText(candidate.text, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
        } else {
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = 12f * density
            textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT)
            textPaint.color = blendToward(panelTextColor, bg, 0.35f)
            val hint = if (HandwritingStore.trainedCharCount(context) == 0) {
                "Write a letter below — train your handwriting in EvoKB Settings → Input → Writer Trainer"
            } else {
                "Write a letter below"
            }
            canvas.drawText(hint, width / 2f, candidateTop + candidateH / 2f + 4f * density, textPaint)
        }

        // Bottom action row.
        val actionH = 46f * density
        val actionTop = bottom - actionH
        val actions = listOf("Space", "⌫", "↵", "Clear")
        val side = 8f * density
        val gapPx = 6f * density
        val actionW = (width - side * 2f - gapPx * (actions.size - 1)) / actions.size
        actions.forEachIndexed { index, label ->
            val left = side + index * (actionW + gapPx)
            val rect = RectF(left, actionTop + 4f * density, left + actionW, bottom - 4f * density)
            writerButtonRects[label] = rect
            val style = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
            val fill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(bg, special = true, pressed = false), false)
            canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
            drawThemedDefaultBorder(canvas, rect, fill.color, bg, style, density)
            textPaint.textSize = 15f * density
            textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
            textPaint.color = style.textColor ?: readableTextColorFor(fill.color)
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }

        // Drawing canvas between candidates and actions.
        writerCanvasRect.set(8f * density, candidateTop + candidateH + 4f * density, width - 8f * density, actionTop - 4f * density)
        val canvasFill = defaultKeyFillFor(bg, special = false, pressed = false)
        val canvasPaint = Paint(keyNormalPaint).apply { color = canvasFill }
        canvas.drawRoundRect(writerCanvasRect, 14f * density, 14f * density, canvasPaint)
        drawDefaultKeyBorderIfNeeded(canvas, writerCanvasRect, canvasFill, bg, density)

        // Guideline to keep characters consistently sized for recognition.
        val guidePaint = scratchBorderPaint
        guidePaint.color = blendToward(readableTextColorFor(canvasFill), canvasFill, 0.82f)
        guidePaint.strokeWidth = 1f * density
        val midY = writerCanvasRect.centerY()
        canvas.drawLine(writerCanvasRect.left + 12f * density, midY, writerCanvasRect.right - 12f * density, midY, guidePaint)

        // Ink.
        writerStrokePaint.color = if (themeUsesAdaptiveColors()) readableTextColorFor(canvasFill) else gestureTrailColor
        writerStrokePaint.strokeWidth = 4.5f * density
        writerStrokes.forEach { stroke -> drawWriterStroke(canvas, stroke) }
        writerActiveStroke?.let { drawWriterStroke(canvas, it) }
    }

    private fun drawWriterStroke(canvas: Canvas, stroke: List<HandwritingPoint>) {
        if (stroke.isEmpty()) return
        if (stroke.size == 1) {
            canvas.drawPoint(stroke[0].x, stroke[0].y, writerStrokePaint)
            return
        }
        writerPath.rewind()
        writerPath.moveTo(stroke[0].x, stroke[0].y)
        for (i in 1 until stroke.size) writerPath.lineTo(stroke[i].x, stroke[i].y)
        canvas.drawPath(writerPath, writerStrokePaint)
    }

    private fun handleWriterDown(x: Float, y: Float, eventMs: Long) {
        if (writerCanvasRect.contains(x, y)) {
            removeCallbacks(writerCommitRunnable)
            if (writerStrokes.isEmpty()) writerStrokeStartMs = eventMs
            writerActiveStroke = mutableListOf(HandwritingPoint(x, y, eventMs - writerStrokeStartMs))
            invalidate()
        } else if (writerButtonRects["⌫"]?.contains(x, y) == true) {
            // Parity with the main keyboard ⌫: holding the panel's backspace repeats.
            armPanelBackspaceRepeat(KEY_BACKSPACE)
        } else if (writerButtonRects["↵"]?.contains(x, y) == true) {
            // Parity with the main keyboard ↵: holding fires the configured long-press
            // override. Commit pending ink now so the override lands after the drawn text.
            if (armPanelEnterLongPress(KEY_ENTER)) finishPendingWriterCommit()
        }
    }

    private fun handleWriterMove(x: Float, y: Float, eventMs: Long) {
        val stroke = writerActiveStroke ?: return
        val cx = x.coerceIn(writerCanvasRect.left, writerCanvasRect.right)
        val cy = y.coerceIn(writerCanvasRect.top, writerCanvasRect.bottom)
        val last = stroke.last()
        if (hypot(cx - last.x, cy - last.y) >= 1.5f) {
            stroke.add(HandwritingPoint(cx, cy, eventMs - writerStrokeStartMs))
            invalidate()
        }
    }

    private fun handleWriterUp(x: Float, y: Float, eventMs: Long) {
        val repeatFired = stopDeleteRepeat()
        val stroke = writerActiveStroke
        if (stroke != null) {
            writerActiveStroke = null
            if (stroke.size >= 2) {
                writerStrokes.add(stroke)
                removeCallbacks(writerCommitRunnable)
                postDelayed(writerCommitRunnable, writerCommitDelayMs)
            }
            return
        }
        writerCandidateRects.entries.firstOrNull { it.value.contains(x, y) }?.let { hit ->
            val candidate = writerCandidates.getOrNull(hit.key) ?: return
            // Replace the auto-committed text (a letter or a whole word) with the tapped
            // alternate — or commit it outright when the confidence gate held the auto-insert
            // back and nothing is in the field yet.
            val committed = writerLastCommittedText
            if (committed == null) {
                keyListener?.onEmojiSelected(candidate.text)
                writerLastCommittedText = candidate.text
            } else if (candidate.text != committed) {
                // Programmatic erase, not a user tap: bypasses fireKey on purpose, since
                // rapid handleDeleteKey calls would trip double-tap delete-word.
                repeat(committed.length) { keyListener?.onKey(KEY_BACKSPACE) }
                keyListener?.onEmojiSelected(candidate.text)
                writerLastCommittedText = candidate.text
            }
            return
        }
        val button = writerButtonRects.entries.firstOrNull { it.value.contains(x, y) }?.key ?: return
        when (button) {
            "Close" -> closeWriterPanel()
            "Space" -> { finishPendingWriterCommit(); keyListener?.onKey(' '); writerLastCommittedText = null; writerCandidates.clear() }
            // fireKey (not keyListener.onKey) keeps ⌫/↵ identical to the main keyboard keys:
            // double-tap delete-word, hold-repeat release suppression, and the Enter pref.
            "⌫" -> {
                removeCallbacks(writerCommitRunnable)
                clearWriterInk()
                if (!PanelKeyDispatch.shouldSuppressTapAfterRepeat(KEY_BACKSPACE, repeatFired)) fireKey(KEY_BACKSPACE)
                writerLastCommittedText = null
                writerCandidates.clear()
            }
            "↵" -> {
                finishPendingWriterCommit()
                if (!PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(KEY_ENTER, longPressFired)) fireKey(KEY_ENTER)
                writerLastCommittedText = null
                writerCandidates.clear()
            }
            "Clear" -> { removeCallbacks(writerCommitRunnable); clearWriterInk() }
        }
    }

    /** Runs a pending recognition immediately, so Space/Enter include the drawn letter. */
    private fun finishPendingWriterCommit() {
        if (writerStrokes.isNotEmpty()) {
            removeCallbacks(writerCommitRunnable)
            commitWriterStrokes()
        }
    }

    private fun commitWriterStrokes() {
        if (writerStrokes.isEmpty()) return
        val strokes: List<List<HandwritingPoint>> = writerStrokes.map { it.toList() }
        clearWriterInk()
        val predictions = HandwritingStore.recognizeWord(context, strokes, limit = 5)
        writerCandidates.clear()
        writerCandidates.addAll(predictions)
        val best = predictions.firstOrNull()
        val runnerUp = predictions.getOrNull(1)
        val coinFlip = best != null && runnerUp != null &&
            best.confidence < WRITER_AUTOCOMMIT_MIN_CONFIDENCE &&
            runnerUp.confidence >= best.confidence - WRITER_AUTOCOMMIT_RIVAL_MARGIN
        if (best != null && !coinFlip) {
            writerLastCommittedText = best.text
            keyListener?.onEmojiSelected(best.text)
        } else {
            writerLastCommittedText = null
        }
        invalidate()
    }


    private fun symbolLines(): List<SymbolLine> {
        scrollablePanelItemsCache?.let { return it }
        val allowed = if (scrollableSymbolsAllSymbols) null else
            (SYM_P1_ROW0 + SYM_P1_ROW1 + SYM_P1_ROW2 + SYM_P2_ROW0 + SYM_P2_ROW1 + SYM_P2_ROW2).toSet()
        var top = 0
        return buildList<SymbolLine> {
            add(SymbolLine(null, "1234567890".map(Char::toString), top, 48)); top += 48
            for ((title, glyphs) in SYMBOL_GROUPS) {
                val keys = glyphs.map(Char::toString).filter { allowed == null || it in allowed }
                if (keys.isEmpty()) continue
                add(SymbolLine(title, emptyList(), top, 26)); top += 26
                for (row in keys.chunked(6)) { add(SymbolLine(null, row, top, 52)); top += 52 }
            }
        }.also { scrollablePanelItemsCache = it }
    }

    private fun drawScrollableSymbolsPanel(canvas: Canvas, density: Float) {
        keyBounds.clear()
        symbolLabels.clear()
        symbolOutputs.clear()
        val top = 0f
        val bottom = fullPanelContentBottom()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg, maxOpacity = 0.32f) }
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)
        scrollableSymbolPanelRects.clear()

        val headerH = 42f * density
        val controlH = 58f * density
        val digitsTop = top + headerH
        val digitsHeight = symbolLines().first().heightDp * density
        val gridTop = digitsTop + digitsHeight
        val gridBottom = (bottom - controlH).coerceAtLeast(gridTop + 1f)
        val gridH = gridBottom - gridTop
        val gapPx = 6f * density
        val rows = symbolLines()
        val maxScroll = scrollableSymbolsPanelMaxScrollPx(density)
        symbolScrollOffsetPx = symbolScrollOffsetPx.coerceIn(0f, maxScroll)

        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, closeFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText(if (scrollableSymbolsAllSymbols) "Symbols — All" else "Symbols", 12f * density, top + 28f * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        textPaint.textSize = 20f * density
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        rows.forEachIndexed { rowIndex, line ->
            val pinned = rowIndex == 0
            val clipTop = if (pinned) digitsTop else gridTop
            val clipBottom = if (pinned) gridTop else gridBottom
            val rowTop = digitsTop + line.topDp * density - (if (pinned) 0f else symbolScrollOffsetPx)
            val rowBottom = rowTop + line.heightDp * density
            val labels = line.keys
            if (rowBottom > clipTop && rowTop < clipBottom) {
                canvas.save()
                canvas.clipRect(0f, clipTop, width.toFloat(), clipBottom)
                if (line.title != null) {
                    textPaint.textAlign = Paint.Align.LEFT
                    textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                    textPaint.textSize = 13f * density
                    textPaint.color = panelTextColor
                    canvas.drawText(line.title, 12f * density, rowBottom - 5f * density, textPaint)
                }
                val cellW = width / (if (rowIndex == 0) 10f else 6f)
                labels.forEachIndexed { col, label ->
                    val rect = RectF(col * cellW + gapPx, rowTop + gapPx / 2f, (col + 1) * cellW - gapPx, rowBottom - gapPx / 2f)
                    val code = symbolCode(rowIndex, col)
                    val hit = RectF(rect)
                    if (hit.intersect(0f, clipTop, width.toFloat(), clipBottom)) scrollableSymbolPanelRects[code] = hit
                    symbolLabels[code] = label
                    symbolOutputs[code] = label.first()
                    val token = KeyThemeTokens.symbol(label)
                    val style = themeStyleForToken(token)
                    val pressed = pressedKey == code && !scrollableSymbolPanelMoved
                    val fill = themedFillPaint(Paint(keyNormalPaint).apply { color = defaultKeyFillFor(keyboardBg, special = false, pressed = pressed) }, style, pressed)
                    // Follow the key fill: floating symbol unless a fill is set or it's pressed.
                    val symHasBg = pressed || styleHasVisibleFill(style)
                    if (symHasBg) {
                        canvas.drawRoundRect(rect, 10f * density, 10f * density, fill)
                    }
                    drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, style, density)
                    if (themeEditorMode && selectedThemeToken == token) {
                        val inset = 1.5f * density
                        canvas.drawRoundRect(RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset), 8f * density, 8f * density, themeSelectionPaint)
                    }
                    textPaint.textAlign = Paint.Align.CENTER
                    textPaint.typeface = resolveSymbolTypeface(label, style)
                    textPaint.textSize = (style.fontSizeSp ?: 20f) * density
                    textPaint.letterSpacing = style.letterSpacingEm ?: 0f
                    textPaint.color = style.textColor ?: readableTextColorFor(if (symHasBg) fill.color else keyboardBg)
                    canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                    textPaint.letterSpacing = 0f
                }
                canvas.restore()
            }
        }
        drawPanelScrollIndicator(canvas, density, gridTop, gridBottom, symbolScrollOffsetPx, maxScroll)

        // Separates the symbol grid from the space/backspace/enter/ABC row below — auto-contrasts
        // with the panel background the same way readableTextColorFor() already picks key text color.
        panelDividerPaint.color = (panelTextColor and 0x00FFFFFF) or 0x55000000
        panelDividerPaint.strokeWidth = 1f * density
        canvas.drawLine(0f, gridTop, width.toFloat(), gridTop, panelDividerPaint)
        drawPanelFooter(canvas, density, gridBottom, bottom, keyboardBg, panelTextColor, scrollableSymbolPanelRects, scrollableSymbolPanelMoved)
    }

    private fun drawPanelFooter(canvas: Canvas, density: Float, gridBottom: Float, bottom: Float, keyboardBg: Int, panelTextColor: Int, targets: MutableMap<Char, RectF>, moved: Boolean) {
        panelDividerPaint.color = (panelTextColor and 0x00FFFFFF) or 0x55000000
        panelDividerPaint.strokeWidth = density
        canvas.drawLine(0f, gridBottom, width.toFloat(), gridBottom, panelDividerPaint)
        val controlTop = gridBottom
        val rowX = 6f * density
        val rowW = width - 12f * density
        val abcW = 68f * density
        val delW = 68f * density
        val enterW = 68f * density
        val spaceW = (rowW - abcW - delW - enterW - 18f * density).coerceAtLeast(80f * density)
        val controlRect = RectF(rowX, controlTop + 6f * density, rowX + abcW, bottom - 6f * density)
        val spaceRect = RectF(controlRect.right + 6f * density, controlRect.top, controlRect.right + 6f * density + spaceW, controlRect.bottom)
        val delRect = RectF(spaceRect.right + 6f * density, controlRect.top, spaceRect.right + 6f * density + delW, controlRect.bottom)
        val enterRect = RectF(delRect.right + 6f * density, controlRect.top, delRect.right + 6f * density + enterW, controlRect.bottom)
        val controls = listOf(KEY_SYM to "ABC" to controlRect, ' ' to panelSpacebarLabel() to spaceRect, KEY_BACKSPACE to "⌫" to delRect, KEY_ENTER to "↵" to enterRect)
        controls.forEach { pair ->
            val key = pair.first.first
            val label = pair.first.second
            val rect = pair.second
            targets[key] = rect
            val token = themeTokenForKey(key)
            val style = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
            val pressed = pressedKey == key && !moved
            val fill = themedFillPaint(Paint(keySpecialPaint).apply { color = defaultKeyFillFor(keyboardBg, special = key != ' ', pressed = pressed) }, style, pressed)
            val ctrlHasBg = pressed || styleHasVisibleFill(style)
            if (ctrlHasBg) {
                canvas.drawRoundRect(rect, 12f * density, 12f * density, fill)
                drawThemedDefaultBorder(canvas, rect, fill.color, keyboardBg, style, density)
            } else if (key == ' ') {
                // Keep the floating spacebar locatable with a subtle outline.
                drawDefaultKeyBorderIfNeeded(canvas, rect, keyboardBg, keyboardBg, density)
            }
            if (themeEditorMode && selectedThemeToken == token) {
                val inset = 1.5f * density
                canvas.drawRoundRect(RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset), 10f * density, 10f * density, themeSelectionPaint)
            }
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = style.resolveTypeface(Typeface.DEFAULT_BOLD)
            textPaint.textSize = (style.fontSizeSp ?: if (key == ' ') 15f else 20f) * density
            textPaint.letterSpacing = style.letterSpacingEm ?: 0f
            textPaint.color = style.textColor ?: readableTextColorFor(if (ctrlHasBg) fill.color else keyboardBg)
            canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            textPaint.letterSpacing = 0f
        }
        textPaint.textAlign = Paint.Align.CENTER
    }

    // Label shown on the spacebar inside the full Symbols / Emoji panels. Mirrors the main
    // keyboard: use the user's custom spacebar text when enabled, otherwise the "EvoKB" brand.
    private fun panelSpacebarLabel(): String =
        if (spacebarCustomTextEnabled && spacebarCustomText.isNotBlank()) spacebarCustomText else "EvoKB"

    private fun scrollableSymbolPanelHit(x: Float, y: Float): Char? {
        val preferred = charArrayOf(KEY_SYM, ' ', KEY_BACKSPACE, KEY_ENTER)
        preferred.forEach { key ->
            val rect = scrollableSymbolPanelRects[key]
            if (rect != null && rect.contains(x, y)) return key
        }
        return scrollableSymbolPanelRects.entries.firstOrNull { it.value.contains(x, y) }?.key
    }

    private fun scrollableSymbolsPanelMaxScrollPx(density: Float): Float {
        val headerH = 42f * density
        val controlH = 58f * density
        val gridTop = headerH
        val gridBottom = (fullPanelContentBottom() - controlH).coerceAtLeast(gridTop + 1f)
        val gridH = gridBottom - gridTop
        val gapPx = 6f * density
        val last = symbolLines().lastOrNull() ?: return 0f
        return ((last.topDp + last.heightDp) * density - gridH + gapPx).coerceAtLeast(0f)
    }

    private fun handleScrollableSymbolsPanelDown(x: Float, y: Float): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        symbolScrollOffsetPx = symbolScrollOffsetPx.coerceIn(0f, scrollableSymbolsPanelMaxScrollPx(resources.displayMetrics.density))
        symbolScrollDownX = x
        symbolScrollDownY = y
        symbolScrollStartOffsetPx = symbolScrollOffsetPx
        scrollableSymbolPanelMoved = false
        pressedKey = scrollableSymbolPanelHit(x, y)
        // Parity with the main keyboard ⌫/↵: holding the panel's backspace repeats and
        // holding its Enter fires the configured long-press override.
        armPanelBackspaceRepeat(pressedKey)
        armPanelEnterLongPress(pressedKey)
        invalidate()
        return true
    }

    private fun handleScrollableSymbolsPanelMove(x: Float, y: Float): Boolean {
        val dy = y - symbolScrollDownY
        val dx = x - symbolScrollDownX
        val threshold = 8f * resources.displayMetrics.density
        val horizontal = scrollableSymbolsOrientation == KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL
        val delta = if (horizontal) dx else dy
        if (!scrollableSymbolPanelMoved && kotlin.math.abs(delta) < threshold) return true
        scrollableSymbolPanelMoved = true
        pressedKey = null
        stopDeleteRepeat()
        repeatHandler.removeCallbacks(enterLongPressRunnable)
        val maxScroll = scrollableSymbolsPanelMaxScrollPx(resources.displayMetrics.density)
        symbolScrollOffsetPx = (symbolScrollStartOffsetPx - delta).coerceIn(0f, maxScroll)
        invalidate()
        return true
    }

    private fun handleScrollableSymbolsPanelUp(x: Float, y: Float): Boolean {
        val key = scrollableSymbolPanelHit(x, y)
        // Same release rule as the main keyboard ⌫/↵: a hold that already repeated or a
        // fired Enter long-press must not also send the plain tap on ACTION_UP.
        val skippedSingleBackspace = PanelKeyDispatch.shouldSuppressTapAfterRepeat(key, stopDeleteRepeat())
        val skippedSingleEnter = PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(key, longPressFired)
        if (toolbarCloseRect.contains(x, y) || key == KEY_SYM) {
            symbolMode = false
            symPage = 0
            symbolScrollOffsetPx = 0f
            pressedKey = null
            scrollableSymbolPanelMoved = false
            buildKeyBounds(width.toFloat(), height.toFloat())
            invalidate()
            return true
        }
        if (!scrollableSymbolPanelMoved && key != null && !skippedSingleBackspace && !skippedSingleEnter) {
            fireKey(key)
        }
        pressedKey = null
        if (scrollableSymbolPanelMoved) {
            endPanelDrag("symbols_panel", scrollableSymbolsPanelMaxScrollPx(resources.displayMetrics.density))
        }
        scrollableSymbolPanelMoved = false
        invalidate()
        return true
    }

    /** The two clipboard sections never overlap. */
    private fun visibleClipboardItems(): List<ClipboardUiItem> =
        clipboardItems.filter { it.pinned == clipboardShowPinnedOnly }

    private fun drawClipboardPanel(canvas: Canvas, density: Float) {
        // Clipboard is a full keyboard-block takeover, not a panel attached to the
        // current Action Bar position. No matter where the Action Bar is reordered,
        // opening Clipboard should cover the entire IME content surface.
        val top = 0f
        val bottom = fullPanelContentBottom()
        clipboardItemRects.clear()
        clipboardDeleteRects.clear()
        clipboardPinRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) }
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)

        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        clipboardStarToggleRect.set(width - 96f * density, top + 6f * density, width - 60f * density, top + 40f * density)
        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, closeFill.color, keyboardBg, closeStyle, density)
        canvas.drawRoundRect(clipboardStarToggleRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, clipboardStarToggleRect, closeFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        val titleY = top + 28f * density
        canvas.drawText(if (clipboardShowPinnedOnly) "Starred Clips" else "Unstarred Clips", 12f * density, titleY, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 18f * density
        // White star = viewing normal history; gold star = viewing the pinned-only list.
        textPaint.color = if (clipboardShowPinnedOnly) Color.parseColor("#FFD54A") else (closeStyle.textColor ?: readableTextColorFor(closeFill.color))
        canvas.drawText(
            if (clipboardShowPinnedOnly) "★" else "☆",
            clipboardStarToggleRect.centerX(),
            clipboardStarToggleRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f,
            textPaint
        )
        textPaint.textSize = 20f * density
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)

        val displayItems = visibleClipboardItems()
        if (displayItems.isEmpty()) {
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = blendToward(panelTextColor, keyboardBg, 0.38f)
            textPaint.textSize = 12f * density
            val emptyText = if (clipboardShowPinnedOnly) {
                "No starred clips yet — tap ☆ on a clip to star it."
            } else {
                "Copy text, then open this panel to save it here."
            }
            canvas.drawText(emptyText, 12f * density, top + 64f * density, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            return
        }

        val rowH = 58f * density
        val clipTop = top + 44f * density
        clipboardPanelScrollPx = clipboardPanelScrollPx.coerceIn(0f, clipboardPanelMaxScrollPx())
        var y = top + 48f * density - clipboardPanelScrollPx
        canvas.save()
        canvas.clipRect(0f, clipTop, width.toFloat(), bottom)
        for (item in displayItems) {
            val row = RectF(8f * density, y, width - 8f * density, y + rowH - 6f * density)
            if (row.bottom >= clipTop && row.top <= bottom - 6f * density) {
                clipboardItemRects[item.id] = row
                val rowColor = if (item.pinned) {
                    panelRowFillFor(keyboardBg, pinned = true)
                } else {
                    panelRowFillFor(keyboardBg, pinned = false)
                }
                val rowStyle = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
                val rowPaint = adaptivePanelRowPaint.apply { color = imageRowSurfaceFill(rowColor) }
                canvas.drawRoundRect(row, 12f * density, 12f * density, rowPaint)
                drawRowFadeBlend(canvas, row, 12f * density)
                drawThemedDefaultBorder(canvas, row, rowPaint.color, keyboardBg, rowStyle, density)

                val pinRect = RectF(row.left + 8f * density, row.top + 8f * density, row.left + 40f * density, row.bottom - 8f * density)
                val delRect = RectF(row.right - 42f * density, row.top + 8f * density, row.right - 8f * density, row.bottom - 8f * density)
                clipboardPinRects[item.id] = pinRect
                // Pinned clips can't be deleted (see ClipboardStore.delete), so the row shows
                // no × and registers no delete hit rect — unpin first to get it back.
                if (!item.pinned) clipboardDeleteRects[item.id] = delRect

                textPaint.textAlign = Paint.Align.CENTER
                textPaint.color = blendToward((panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color))), rowPaint.color, 0.18f)
                textPaint.textSize = 16f * density
                canvas.drawText(if (item.pinned) "★" else "☆", pinRect.centerX(), pinRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                if (!item.pinned) {
                    canvas.drawText("×", delRect.centerX(), delRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
                }

                textPaint.textAlign = Paint.Align.LEFT
                textPaint.color = (panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color)))
                textPaint.textSize = 12.5f * density
                val preview = ellipsizeForWidth(item.text, row.width() - 96f * density, textPaint)
                canvas.drawText(preview, row.left + 44f * density, row.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
            y += rowH
        }
        canvas.restore()
        drawPanelScrollIndicator(canvas, density, top, bottom, clipboardPanelScrollPx, clipboardPanelMaxScrollPx())
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawNotesPanel(canvas: Canvas, density: Float) {
        // Mirrors the clipboard panel: a full content-surface takeover listing saved notes.
        // Tap a row to paste it, the × on a row deletes it, and "Manage" opens the full
        // Notes app for creating/editing.
        val top = 0f
        val bottom = fullPanelContentBottom()
        notesItemRects.clear()
        notesDeleteRects.clear()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) }
        val panelTextColor = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)

        val closeStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val closeFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        // Header buttons, right-to-left: ×, Manage, + New.
        val newFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = true), true)
        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        notesManageRect.set(width - 142f * density, top + 6f * density, width - 58f * density, top + 40f * density)
        notesNewRect.set(width - 226f * density, top + 6f * density, width - 148f * density, top + 40f * density)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, closeFill.color, keyboardBg, closeStyle, density)
        canvas.drawRoundRect(notesManageRect, 14f * density, 14f * density, closeFill)
        drawThemedDefaultBorder(canvas, notesManageRect, closeFill.color, keyboardBg, closeStyle, density)
        canvas.drawRoundRect(notesNewRect, 14f * density, 14f * density, newFill)
        drawThemedDefaultBorder(canvas, notesNewRect, newFill.color, keyboardBg, closeStyle, density)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelTextColor
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Notes", 12f * density, top + 28f * density, textPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 13f * density
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(newFill.color)
        canvas.drawText("+ New", notesNewRect.centerX(), notesNewRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.color = closeStyle.textColor ?: readableTextColorFor(closeFill.color)
        canvas.drawText("Manage", notesManageRect.centerX(), notesManageRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.textSize = 20f * density
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)

        if (notesItems.isEmpty()) {
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = blendToward(panelTextColor, keyboardBg, 0.38f)
            textPaint.textSize = 12f * density
            canvas.drawText("No notes yet — tap + New to create one.", 12f * density, top + 64f * density, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            return
        }

        val rowH = NOTES_ROW_DP * density
        val listTop = top + 44f * density
        notesPanelScrollPx = notesPanelScrollPx.coerceIn(0f, notesPanelMaxScrollPx())
        var y = top + 48f * density - notesPanelScrollPx
        canvas.save()
        canvas.clipRect(0f, listTop, width.toFloat(), bottom)
        for (item in notesItems) {
            val row = RectF(8f * density, y, width - 8f * density, y + rowH - 6f * density)
            if (row.bottom >= listTop && row.top <= bottom - 6f * density) {
                notesItemRects[item.id] = row
                val rowStyle = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
                val rowPaint = adaptivePanelRowPaint.apply { color = imageRowSurfaceFill(panelRowFillFor(keyboardBg, pinned = false)) }
                canvas.drawRoundRect(row, 12f * density, 12f * density, rowPaint)
                drawRowFadeBlend(canvas, row, 12f * density)
                drawThemedDefaultBorder(canvas, row, rowPaint.color, keyboardBg, rowStyle, density)

                val delRect = RectF(row.right - 42f * density, row.top + 8f * density, row.right - 8f * density, row.bottom - 8f * density)
                notesDeleteRects[item.id] = delRect
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.color = blendToward((panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color))), rowPaint.color, 0.18f)
                textPaint.textSize = 16f * density
                canvas.drawText("×", delRect.centerX(), delRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

                val textLeft = row.left + 14f * density
                val textWidth = row.width() - 70f * density
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.color = (panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color)))
                textPaint.textSize = 14f * density
                textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
                canvas.drawText(ellipsizeForWidth(item.title, textWidth, textPaint), textLeft, row.top + 26f * density, textPaint)
                textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT)
                if (item.preview.isNotBlank()) {
                    textPaint.textSize = 12f * density
                    textPaint.color = blendToward((panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color))), rowPaint.color, 0.32f)
                    canvas.drawText(ellipsizeForWidth(item.preview, textWidth, textPaint), textLeft, row.top + 46f * density, textPaint)
                }
                textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
            }
            y += rowH
        }
        canvas.restore()
        drawPanelScrollIndicator(canvas, density, top, bottom, notesPanelScrollPx, notesPanelMaxScrollPx())
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun drawDictionaryPanel(canvas: Canvas, density: Float) {
        val top = 0f
        val bottom = fullPanelContentBottom()
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val panelStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val keyboardBg = panelStyle.fillColor ?: baseBg
        val panelPaint = Paint(clipboardPanelPaint).apply { color = imagePanelSurfaceFill(panelStyle.fillColor, baseBg) }
        canvas.drawRect(0f, top, width.toFloat(), fullPanelVisualBottom(), panelPaint)
        drawPanelEdgeFade(canvas, top, bottom)
        val actionStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val actionFill = themedButtonPaint(KeyThemeTokens.PANEL_ACTION, defaultKeyFillFor(keyboardBg, special = true, pressed = false), false)
        toolbarCloseRect.set(width - 52f * density, top + 6f * density, width - 8f * density, top + 40f * density)
        dictionaryAddRect.set(width - 142f * density, top + 6f * density, width - 58f * density, top + 40f * density)
        canvas.drawRoundRect(dictionaryAddRect, 14f * density, 14f * density, actionFill)
        drawThemedDefaultBorder(canvas, dictionaryAddRect, actionFill.color, keyboardBg, actionStyle, density)
        canvas.drawRoundRect(toolbarCloseRect, 14f * density, 14f * density, actionFill)
        drawThemedDefaultBorder(canvas, toolbarCloseRect, actionFill.color, keyboardBg, actionStyle, density)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = panelStyle.textColor ?: readableTextColorFor(keyboardBg)
        textPaint.textSize = 13f * density
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        canvas.drawText("Dictionary", 12f * density, top + 28f * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = actionStyle.textColor ?: readableTextColorFor(actionFill.color)
        textPaint.textSize = 13f * density
        canvas.drawText("+ Add", dictionaryAddRect.centerX(), dictionaryAddRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.textSize = 20f * density
        canvas.drawText("×", toolbarCloseRect.centerX(), toolbarCloseRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT)
        textPaint.textSize = 12f * density
        textPaint.color = blendToward(panelStyle.textColor ?: readableTextColorFor(keyboardBg), keyboardBg, 0.25f)
        dictionaryItemRects.clear()
        if (dictionaryItems.isEmpty()) {
            canvas.drawText("Your learned and custom words appear here.", 12f * density, top + 64f * density, textPaint)
        } else {
            val rowH = 42f * density
            val listTop = top + 44f * density
            dictionaryPanelScrollPx = dictionaryPanelScrollPx.coerceIn(0f, dictionaryPanelMaxScrollPx())
            var y = top + 48f * density - dictionaryPanelScrollPx
            canvas.save()
            canvas.clipRect(0f, listTop, width.toFloat(), bottom)
            for (item in dictionaryItems) {
                val row = RectF(8f * density, y, width - 8f * density, y + rowH - 6f * density)
                if (row.bottom >= listTop && row.top <= bottom) {
                    // Hit rect clamped to the list viewport: rows clipped under the header
                    // band must not be tappable there.
                    dictionaryItemRects[item] = RectF(
                        row.left, maxOf(row.top, listTop), row.right, minOf(row.bottom, bottom)
                    )
                    val rowPaint = adaptivePanelRowPaint.apply { color = imageRowSurfaceFill(panelRowFillFor(keyboardBg, pinned = false)) }
                    canvas.drawRoundRect(row, 12f * density, 12f * density, rowPaint)
                    drawThemedDefaultBorder(canvas, row, rowPaint.color, keyboardBg, themeStyleForToken(KeyThemeTokens.PANEL_ROW), density)
                    textPaint.color = (panelStyle.textColor ?: readableTextColorFor(firstOpaqueOr(keyboardBg, rowPaint.color)))
                    canvas.drawText(ellipsizeForWidth(item, row.width() - 24f * density, textPaint), row.left + 12f * density, row.top + 25f * density, textPaint)
                }
                y += rowH
            }
            canvas.restore()
            drawPanelScrollIndicator(canvas, density, top, bottom, dictionaryPanelScrollPx, dictionaryPanelMaxScrollPx())
        }
        textPaint.typeface = panelStyle.resolveTypeface(Typeface.DEFAULT_BOLD)
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun dictionaryPanelMaxScrollPx(): Float {
        val density = resources.displayMetrics.density
        val content = dictionaryItems.size * 42f * density
        return (content - (fullPanelContentBottom() - 48f * density)).coerceAtLeast(0f)
    }

    private fun drawPanelScrollIndicator(canvas: Canvas, density: Float, top: Float, bottom: Float, scrollPx: Float, maxScrollPx: Float) {
        if (maxScrollPx <= 0f) return
        val trackTop = top + minOf(48f * density, (bottom-top)*0.1f)
        val trackBottom = bottom - 8f * density
        val trackH = trackBottom - trackTop
        if (trackH < 18f * density) return
        val thumbH = (trackH * (trackH / (trackH + maxScrollPx))).coerceIn(18f * density, trackH)
        val thumbTop = trackTop + (trackH - thumbH) * (scrollPx / maxScrollPx).coerceIn(0f, 1f)
        val rect = RectF(width - 5f * density, thumbTop, width - 2f * density, thumbTop + thumbH)
        val bg = themedPanelSurfaceColor(keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND)
        val thumbColor = blendToward(themedPanelTextColor(bg), bg, 0.45f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = thumbColor }
        canvas.drawRoundRect(rect, 2f * density, 2f * density, paint)
    }

    private fun ellipsizeForWidth(text: String, maxWidth: Float, paint: Paint): String {
        val singleLine = text.replace(WHITESPACE, " ").trim()
        if (paint.measureText(singleLine) <= maxWidth) return singleLine
        var end = singleLine.length.coerceAtMost(80)
        while (end > 4 && paint.measureText(singleLine.take(end) + "…") > maxWidth) end--
        return singleLine.take(end).trimEnd() + "…"
    }

    private fun isDarkColor(color: Int): Boolean {
        val r = color ushr 16 and 0xFF
        val g = color ushr 8 and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) < 150
    }

    private fun backgroundImageActive(): Boolean = videoReady || !keyboardTheme.adaptiveColorsEnabled && !keyboardTheme.keyboardBackgroundImageUri.isNullOrBlank()

    private fun translucentBarColor(base: Int): Int {
        val alpha = if (isDarkColor(base)) 150 else 115
        return (alpha shl 24) or (base and 0x00FFFFFF)
    }

    private fun translucentButtonColor(base: Int, alpha: Int = 218): Int =
        (alpha.coerceIn(0, 255) shl 24) or (base and 0x00FFFFFF)

    // Returns a panel surface fill that respects the background image when active.
    // Applies up to 68% opacity so the image remains visible. Uses the opaque color
    // for all logical decisions (text contrast, button fills) — only the draw paint changes.
    private fun imagePanelSurfaceFill(explicitFill: Int?, baseBg: Int, maxOpacity: Float = 0.68f): Int {
        val color = explicitFill ?: baseBg
        if (!backgroundImageActive()) return color
        val srcAlpha = color ushr 24 and 0xFF
        val maxAlpha = (0xFF * maxOpacity.coerceIn(0f, 1f)).toInt()
        return (minOf(srcAlpha, maxAlpha) shl 24) or (color and 0x00FFFFFF)
    }

    // Returns a row fill color that is more translucent than the panel when image is active,
    // letting the background image show through row surfaces.
    private fun imageRowSurfaceFill(baseFill: Int): Int {
        if (!backgroundImageActive()) return baseFill
        val srcAlpha = baseFill ushr 24 and 0xFF
        val maxAlpha = (0xFF * 0.50f).toInt()
        return (minOf(srcAlpha, maxAlpha) shl 24) or (baseFill and 0x00FFFFFF)
    }

    private fun drawRowFadeBlend(canvas: Canvas, rect: RectF, cornerRadius: Float) { }

    private fun drawPanelEdgeFade(canvas: Canvas, top: Float, bottom: Float) { }

    private fun fullPanelVisualBottom(): Float = height.toFloat()

    private fun fullPanelContentBottom(): Float = (height - bottomSafeInsetPx).coerceAtLeast(0).toFloat()

    private fun drawKeyboardBackgroundImage(canvas: Canvas) {
        if (keyboardTheme.adaptiveColorsEnabled) return
        val uriString = keyboardTheme.keyboardBackgroundImageUri?.takeIf { it.isNotBlank() } ?: return
        if (width <= 0 || height <= 0) return
        val composed = composedBackgroundBitmap(uriString) ?: return
        drawViewBitmap(canvas, composed, backgroundImagePaint)
    }

    // Composes the background once per (image, blur, scale, offset, overlay, view size)
    // instead of scaling the source bitmap on every frame — with effects or the
    // scrolling row animating, the per-frame scaled blit was a device-wide jank source.
    private fun composedBackgroundBitmap(uriString: String): Bitmap? {
        val blur = keyboardTheme.keyboardBackgroundImageBlur.coerceIn(0, 25)
        val overlayAlpha = keyboardTheme.keyboardBackgroundOverlayOpacity.coerceIn(0, 100) * 255 / 100
        val overlayColor = keyboardTheme.keyboardBackgroundOverlayColor
        val key = "$uriString|$blur|${keyboardTheme.keyboardBackgroundImageScale}|" +
            "${keyboardTheme.keyboardBackgroundImageOffsetX}|${keyboardTheme.keyboardBackgroundImageOffsetY}|" +
            "$overlayColor|$overlayAlpha|${width}x$height"
        cachedComposedBackgroundBitmap?.let { if (cachedComposedBackgroundKey == key && !it.isRecycled) return it }
        val source = loadKeyboardBackgroundBitmap(uriString) ?: return null
        val bitmap = if (blur > 0) blurredKeyboardBackgroundBitmap(source, blur) else source
        val srcW = bitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = bitmap.height.toFloat().coerceAtLeast(1f)
        val dstW = width.toFloat()
        val dstH = height.toFloat()
        val baseScale = maxOf(dstW / srcW, dstH / srcH)
        val userScale = keyboardTheme.keyboardBackgroundImageScale.coerceIn(0.5f, 3.0f)
        val scale = baseScale * userScale
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val overflowX = (scaledW - dstW).coerceAtLeast(0f)
        val overflowY = (scaledH - dstH).coerceAtLeast(0f)
        val left = -overflowX * keyboardTheme.keyboardBackgroundImageOffsetX.coerceIn(0f, 1f)
        val top = -overflowY * keyboardTheme.keyboardBackgroundImageOffsetY.coerceIn(0f, 1f)
        val composed = runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        val composeCanvas = Canvas(composed)
        composeCanvas.drawBitmap(bitmap, null, RectF(left, top, left + scaledW, top + scaledH), backgroundImagePaint)
        if (overlayColor != null && overlayAlpha > 0) {
            backgroundOverlayPaint.color = (overlayAlpha shl 24) or (overlayColor and 0x00FFFFFF)
            composeCanvas.drawRect(0f, 0f, dstW, dstH, backgroundOverlayPaint)
        }
        cachedComposedBackgroundBitmap?.takeIf { !it.isRecycled }?.recycle()
        cachedComposedBackgroundBitmap = composed
        cachedComposedBackgroundKey = key
        return composed
    }

    fun clearBackgroundImageCache() {
        val base = cachedBackgroundImageBitmap
        val blurred = cachedBlurredBackgroundBitmap
        if (blurred != null && blurred !== base && !blurred.isRecycled) blurred.recycle()
        if (base != null && !base.isRecycled) base.recycle()
        cachedBackgroundImageUri = null
        cachedBackgroundImageBitmap = null
        cachedBlurredBackgroundBitmap = null
        cachedBackgroundImageBlur = -1
        cachedComposedBackgroundBitmap?.takeIf { !it.isRecycled }?.recycle()
        cachedComposedBackgroundBitmap = null
        cachedComposedBackgroundKey = null
    }

    private fun loadKeyboardBackgroundBitmap(uriString: String): Bitmap? {
        if (cachedBackgroundImageUri == uriString && cachedBackgroundImageBitmap != null) return cachedBackgroundImageBitmap
        cachedBackgroundImageUri = uriString
        cachedBlurredBackgroundBitmap = null
        cachedBackgroundImageBlur = -1
        cachedBackgroundImageBitmap = runCatching {
            val uri = Uri.parse(uriString)
            val targetW = (width * 2).coerceAtLeast(720)
            val targetH = (height * 2).coerceAtLeast(480)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            val sample = calculateBackgroundImageSampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH)
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri).use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        }.getOrNull()
        return cachedBackgroundImageBitmap
    }

    private fun calculateBackgroundImageSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun blurredKeyboardBackgroundBitmap(source: Bitmap, blur: Int): Bitmap {
        if (cachedBackgroundImageBlur == blur && cachedBlurredBackgroundBitmap != null) return cachedBlurredBackgroundBitmap!!
        val previous = cachedBlurredBackgroundBitmap
        if (previous != null && previous !== source && !previous.isRecycled) previous.recycle()
        val radius = blur.coerceIn(0, 25)
        if (radius <= 0) {
            cachedBlurredBackgroundBitmap = source
            cachedBackgroundImageBlur = radius
            return source
        }
        val scaleDivisor = when {
            radius >= 18 -> 4
            radius >= 10 -> 3
            else -> 2
        }
        val smallW = (source.width / scaleDivisor).coerceAtLeast(16)
        val smallH = (source.height / scaleDivisor).coerceAtLeast(16)
        val tiny = Bitmap.createScaledBitmap(source, smallW, smallH, true).copy(Bitmap.Config.ARGB_8888, true)
        fastBoxBlurInPlace(tiny, (radius / scaleDivisor).coerceAtLeast(2), passes = 2)
        cachedBlurredBackgroundBitmap = Bitmap.createScaledBitmap(tiny, source.width, source.height, true)
        cachedBackgroundImageBlur = radius
        if (!tiny.isRecycled) tiny.recycle()
        return cachedBlurredBackgroundBitmap ?: source
    }

    private fun fastBoxBlurInPlace(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1 || radius <= 0) return
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(passes.coerceIn(1, 3)) {
            boxBlurHorizontal(pixels, temp, w, h, radius)
            boxBlurVertical(temp, pixels, w, h, radius)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (dx in -radius..radius) {
                    val px = src[row + (x + dx).coerceIn(0, w - 1)]
                    a += px ushr 24
                    r += px ushr 16 and 0xFF
                    g += px ushr 8 and 0xFF
                    b += px and 0xFF
                }
                dst[row + x] = ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until h) {
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (dy in -radius..radius) {
                    val px = src[(y + dy).coerceIn(0, h - 1) * w + x]
                    a += px ushr 24
                    r += px ushr 16 and 0xFF
                    g += px ushr 8 and 0xFF
                    b += px and 0xFF
                }
                dst[y * w + x] = ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            }
        }
    }

    private fun readableTextColorFor(backgroundColor: Int): Int {
        val panel = activePanel
        val backdrop = if (Color.alpha(backgroundColor) != 0) backgroundColor else
            panel?.let { keyboardTheme.perKeyStyles[it.background]?.fillColor }?.takeIf { Color.alpha(it) > 0 }
                ?: keyboardTheme.keyboardBackgroundColor ?: DEFAULT_KEYBOARD_BACKGROUND
        return if (isDarkColor(backdrop)) Color.WHITE else Color.parseColor("#FF15161A")
    }

    private fun colorDistance(a: Int, b: Int): Int {
        val ar = a ushr 16 and 0xFF
        val ag = a ushr 8 and 0xFF
        val ab = a and 0xFF
        val br = b ushr 16 and 0xFF
        val bg = b ushr 8 and 0xFF
        val bb = b and 0xFF
        return kotlin.math.abs(ar - br) + kotlin.math.abs(ag - bg) + kotlin.math.abs(ab - bb)
    }

    private fun needsKeyBorder(fillColor: Int, keyboardBackgroundColor: Int): Boolean =
        isDarkColor(keyboardBackgroundColor) || colorDistance(fillColor, keyboardBackgroundColor) < 90

    private fun defaultKeyFillFor(keyboardBackgroundColor: Int, special: Boolean, pressed: Boolean): Int {
        if (!themeUsesAdaptiveColors()) {
            return when {
                pressed -> Color.parseColor("#FFE3E9F4")
                special -> Color.parseColor("#FFF8F9FB")
                else -> Color.WHITE
            }
        }
        val amount = when {
            pressed -> if (isDarkColor(keyboardBackgroundColor)) 0.22f else 0.08f
            special -> if (isDarkColor(keyboardBackgroundColor)) 0.14f else 0.035f
            else -> if (isDarkColor(keyboardBackgroundColor)) 0.10f else 0.0f
        }
        return grayscaleAdaptiveFill(keyboardBackgroundColor, amount)
    }

    private fun panelRowFillFor(keyboardBackgroundColor: Int, pinned: Boolean): Int {
        if (keyboardTheme.enabled && !themeUsesAdaptiveColors()) {
            val style = themeStyleForToken(KeyThemeTokens.PANEL_ROW)
            if (activePanel != null) {
                val fill = style.fillColor ?: Color.TRANSPARENT
                return if (pinned) blendToward(if (Color.alpha(fill) == 0) keyboardBackgroundColor else fill, PINNED_ROW_ACCENT, 0.18f) else fill
            }
        }
        if (themeUsesAdaptiveColors()) {
            if (pinned) {
                return if (isDarkColor(keyboardBackgroundColor)) blendToward(keyboardBackgroundColor, PINNED_ROW_ACCENT, 0.18f) else clipboardPinnedPaint.color
            }
            return defaultKeyFillFor(keyboardBackgroundColor, special = false, pressed = false)
        }
        keyboardTheme.panelRowColor?.let { base ->
            return if (pinned) blendToward(base, PINNED_ROW_ACCENT, 0.18f) else base
        }
        return if (pinned) clipboardPinnedPaint.color else clipboardRowPaint.color
    }

    /** Resolves a bar/row/panel surface color: the first explicitly-set (opaque)
     *  candidate, else [fallback] (the keyboard background). Transparent (alpha 0)
     *  candidates count as "not set" so the keyboard background color drives every
     *  surface unless an individual opaque color overrides it. */
    private fun firstOpaqueOr(fallback: Int, vararg candidates: Int?): Int {
        for (c in candidates) if (c != null && Color.alpha(c) > 0) return c
        return fallback
    }

    /** Snapshot of the panel token colors for View-based popups (the note composer) that
     *  live outside the canvas draw pipeline but should match the themed panels. */
    data class PanelThemeColors(
        val surface: Int,
        val onSurface: Int,
        val inner: Int,
        val onInner: Int,
        val action: Int,
        val onAction: Int,
        val secondaryText: Int
    )

    /** Resolves the current panel palette the same way drawNotesPanel/drawClipboardPanel do,
     *  or null when theming is off (callers keep their static DkUi look). Forced opaque so a
     *  transparent panel fill never lets the host app bleed through a floating popup. */
    fun resolvePanelThemeColors(): PanelThemeColors? {
        if (!keyboardTheme.enabled) return null
        val baseBg = keyboardTheme.keyboardBackgroundColor ?: Color.parseColor("#FFEFF1F5")
        val surfaceStyle = themeStyleForToken(KeyThemeTokens.PANEL_SURFACE)
        val surface = (surfaceStyle.fillColor?.takeIf { Color.alpha(it) > 0 } ?: baseBg).toOpaqueThemeColor()
        val onSurface = surfaceStyle.textColor ?: readableTextColorFor(surface)
        val inner = panelRowFillFor(surface, pinned = false).toOpaqueThemeColor()
        val actionStyle = themeStyleForToken(KeyThemeTokens.PANEL_ACTION)
        val action = (actionStyle.fillColor?.takeIf { Color.alpha(it) > 0 }
            ?: defaultKeyFillFor(surface, special = true, pressed = false)).toOpaqueThemeColor()
        return PanelThemeColors(
            surface = surface,
            onSurface = onSurface,
            inner = inner,
            onInner = readableTextColorFor(inner),
            action = action,
            onAction = actionStyle.textColor ?: readableTextColorFor(action),
            secondaryText = blendToward(onSurface, surface, 0.42f)
        )
    }

    private val activePanel: ThemeSection?
        get() = when {
            terminalPanelOpen -> ThemeSection.TERMINAL
            terminalSymbolsPanelOpen -> ThemeSection.TERMINAL_SYMBOLS
            emojiPanelOpen -> ThemeSection.EMOJI
            calculatorPanelOpen -> ThemeSection.CALCULATOR
            writerPanelOpen -> ThemeSection.WRITER
            trackpadPanelOpen -> ThemeSection.TRACKPAD
            webPanelOpen -> ThemeSection.WEB
            clipboardPanelOpen -> ThemeSection.CLIPBOARD
            notesPanelOpen -> ThemeSection.NOTES
            dictionaryPanelOpen -> ThemeSection.DICTIONARY
            symbolMode -> ThemeSection.SYMBOLS
            else -> null
        }

    private fun themeStyleForToken(token: String): KeyStyle {
        if (!keyboardTheme.enabled || themeUsesAdaptiveColors()) return KeyStyle()
        val panel = activePanel
        if (panel != null) {
            when (token) {
                KeyThemeTokens.CALCULATOR_PANEL, KeyThemeTokens.PANEL_SURFACE ->
                    return mergedKeyStyleCache.getOrPut(panel.background) {
                        mergedKeyStyleFor(panel.token, null).copy(
                            fillColor = keyboardTheme.perKeyStyles[panel.background]?.fillColor)
                    }
                KeyThemeTokens.PANEL_ACTION, KeyThemeTokens.PANEL_ROW -> return mergedKeyStyleFor(panel.token, null)
            }
            if (token.startsWith("symbol_")) return mergedKeyStyleFor(token, panel.token)
        }
        // Container/background tokens are panels/surfaces, not keycaps. They must not
        // inherit the global All Key Background Fill, or changing key color paints
        // the calculator/panel background too. Key-shaped tokens still merge through
        // the global style via mergedKeyStyleFor/styleFor.
        return if (token in THEME_CONTAINER_TOKENS) {
            keyboardTheme.perKeyStyles[token] ?: KeyStyle()
        } else {
            mergedKeyStyleFor(token, null)
        }
    }

    private fun themedPanelSurfaceColor(defaultColor: Int, token: String = KeyThemeTokens.PANEL_SURFACE): Int =
        themeStyleForToken(token).fillColor?.takeIf { Color.alpha(it) > 0 } ?: defaultColor

    private fun themedPanelTextColor(surfaceColor: Int, token: String = KeyThemeTokens.PANEL_SURFACE): Int =
        themeStyleForToken(token).textColor ?: readableTextColorFor(surfaceColor)

    private fun themedButtonPaint(token: String, baseColor: Int, pressed: Boolean = false): Paint {
        val style = themeStyleForToken(token)
        return themedFillPaint(Paint(toolbarButtonPaint).apply { color = baseColor }, style, pressed)
    }

    private fun themedButtonTextColor(token: String, fillColor: Int): Int =
        themeStyleForToken(token).textColor ?: readableTextColorFor(fillColor)

    /** A key shows its background when its resolved fill color is set and not fully
     *  transparent. Key backgrounds are driven by the fill setting, not a separate
     *  visibility flag. */
    private fun styleHasVisibleFill(style: KeyStyle): Boolean {
        val fill = style.fillColor ?: return false
        return Color.alpha(fill) > 0
    }

    private fun drawThemedDefaultBorder(canvas: Canvas, rect: RectF, fillColor: Int, bgColor: Int, style: KeyStyle, density: Float) {
        // The auto-contrast border only makes sense behind a drawn keycap fill, so it
        // stays tied to fill visibility. An explicit themed border draws always.
        if (styleHasVisibleFill(style) && style.borderColor == null) {
            drawDefaultKeyBorderIfNeeded(canvas, rect, fillColor, bgColor, density)
        }
        drawThemeBorderIfNeeded(canvas, rect, style, density)
    }

    private fun themeUsesAdaptiveColors(): Boolean = keyboardTheme.adaptiveColorsEnabled

    /** Captures the colors that adaptive mode is currently deriving from the background,
     *  so callers can bake them into manual theme values before disabling adaptive. */
    fun snapshotAdaptiveColors(): AdaptiveColorSnapshot {
        val defaultBg = Color.parseColor("#FFEFF1F5")
        val bg = keyboardTheme.keyboardBackgroundColor ?: defaultBg
        val dark = isDarkColor(bg)
        // Mirror defaultKeyFillFor()'s adaptive grayscale steps for regular and special keys.
        val keyFill = grayscaleAdaptiveFill(bg, if (dark) 0.10f else 0.0f)
        val pressed = grayscaleAdaptiveFill(bg, if (dark) 0.22f else 0.08f)
        val specialFill = grayscaleAdaptiveFill(bg, if (dark) 0.14f else 0.035f)
        val keyText = readableTextColorFor(keyFill)
        return AdaptiveColorSnapshot(
            keyFillColor = keyFill,
            pressedFillColor = pressed,
            textColor = keyText,
            panelRowColor = keyFill,
            specialFillColor = specialFill,
            specialTextColor = readableTextColorFor(specialFill),
            barBackgroundColor = bg,
            hintColor = blendToward(keyText, keyFill, 0.45f)
        )
    }

    private fun blendToward(from: Int, to: Int, amount: Float): Int {
        val clamped = amount.coerceIn(0f, 1f)
        val a = from ushr 24 and 0xFF
        val fr = from ushr 16 and 0xFF
        val fg = from ushr 8 and 0xFF
        val fb = from and 0xFF
        val tr = to ushr 16 and 0xFF
        val tg = to ushr 8 and 0xFF
        val tb = to and 0xFF
        val r = (fr + (tr - fr) * clamped).toInt().coerceIn(0, 255)
        val g = (fg + (tg - fg) * clamped).toInt().coerceIn(0, 255)
        val b = (fb + (tb - fb) * clamped).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun drawThemedWebHint(canvas: Canvas, centerX: Float, centerY: Float, radius: Float, color: Int) {
        val globePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.16f).coerceAtLeast(1f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(centerX, centerY, radius, globePaint)
        canvas.drawOval(
            RectF(centerX - radius * 0.42f, centerY - radius, centerX + radius * 0.42f, centerY + radius),
            globePaint
        )
        canvas.drawLine(centerX - radius, centerY, centerX + radius, centerY, globePaint)
    }

    // Derives a grayscale tint or shade of `bg` by blending toward white (dark bg) or black
    // (light bg). No hue is preserved — adaptive colors are always achromatic contrast steps.
    private fun grayscaleAdaptiveFill(bg: Int, amount: Float): Int {
        if (amount == 0f) return bg
        val target = if (isDarkColor(bg)) Color.WHITE else Color.BLACK
        return blendToward(bg, target, amount)
    }

    /**
     * Returns [base] untouched, or a copy with the themed fill color applied.
     * Pass [out] to reuse a scratch Paint instead of allocating — only safe when
     * the caller never holds two themed paints at once (the per-key draw loop).
     */
    private fun themedFillPaint(base: Paint, style: KeyStyle, pressed: Boolean, out: Paint? = null): Paint {
        if (themeUsesAdaptiveColors()) return base
        val color = (if (pressed) style.pressedFillColor ?: style.fillColor else style.fillColor)
            ?: if (!pressed && activePanel != null) Color.TRANSPARENT else return base
        // An explicit zero alpha is a floating key, not a request for a white fallback.
        if (Color.alpha(color) == 0) return (out?.apply { set(base) } ?: Paint(base)).apply { this.color = color }
        return (out?.apply { set(base) } ?: Paint(base)).apply {
            this.color = if (backgroundImageActive()) {
                // Preserve original alpha from the theme color if it has transparency
                val originalAlpha = color ushr 24 and 0xFF
                if (originalAlpha < 255) {
                    // Theme color already has transparency, use it directly
                    color
                } else {
                    // Fully opaque theme color, apply default translucency for background image
                    translucentButtonColor(color)
                }
            } else color 
        }
    }

    private fun drawThemeBorderIfNeeded(canvas: Canvas, rect: RectF, style: KeyStyle, density: Float) {
        if (themeUsesAdaptiveColors()) return
        // A themed border is independent of key backgrounds: it can outline an
        // otherwise borderless/transparent key. It only draws when the user has
        // actually set both a border color and a non-zero width.
        val borderColor = style.borderColor ?: return
        val borderWidth = (style.borderWidthDp ?: 0f).coerceAtLeast(0f) * density
        if (borderWidth <= 0f) return
        val inset = borderWidth / 2f
        scratchBorderRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        scratchBorderPaint.color = borderColor
        scratchBorderPaint.strokeWidth = borderWidth
        canvas.drawRoundRect(scratchBorderRect, cornerRadius, cornerRadius, scratchBorderPaint)
    }


    private fun drawKeyCapsKey(canvas: Canvas, rect: RectF, fillColor: Int, pressed: Boolean, density: Float) {
        // Match the generated icon/reference more closely: dark matte key face,
        // rounded charcoal cap, subtle bevel, thin gray border, and a small
        // bottom/right depth lip instead of a shiny generic button gradient.
        val radius = (rect.height() * 0.18f).coerceIn(8f * density, 18f * density)
        val depth = if (pressed) 1.4f * density else 4.2f * density
        val sideInset = 1.0f * density
        val topInset = if (pressed) 2.2f * density else 1.2f * density
        val bottomInset = if (pressed) 1.4f * density else 3.4f * density

        val ambientRect = RectF(
            rect.left + 1.2f * density,
            rect.top + depth + 1.0f * density,
            rect.right - 1.2f * density,
            rect.bottom + depth
        )
        val ambientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (pressed) "#66000000" else "#99000000")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(ambientRect, radius, radius, ambientPaint)

        val baseRect = RectF(
            rect.left + sideInset,
            rect.top + topInset,
            rect.right - sideInset,
            rect.bottom - bottomInset + depth
        )
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (pressed) "#FF111216" else "#FF0D0E12")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(baseRect, radius, radius, basePaint)

        val faceRect = RectF(
            rect.left + 1.8f * density,
            rect.top + topInset,
            rect.right - 1.8f * density,
            rect.bottom - bottomInset
        )
        val faceTop = if (pressed) Color.parseColor("#FF26282E") else Color.parseColor("#FF2B2D33")
        val faceBottom = if (pressed) Color.parseColor("#FF1B1D22") else Color.parseColor("#FF1F2126")
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                faceRect.left, faceRect.top, faceRect.left, faceRect.bottom,
                faceTop,
                faceBottom,
                Shader.TileMode.CLAMP
            )
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(faceRect, radius * 0.92f, radius * 0.92f, facePaint)

        // The reference has a quiet top/left lift, not a bright glossy stripe.
        val topHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (pressed) "#18FFFFFF" else "#30FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * density
        }
        val highlightRect = RectF(
            faceRect.left + 1.5f * density,
            faceRect.top + 1.4f * density,
            faceRect.right - 1.5f * density,
            faceRect.bottom - 1.4f * density
        )
        canvas.drawRoundRect(highlightRect, radius * 0.78f, radius * 0.78f, topHighlightPaint)

        // Thin soft gray outline like the generated two-key icon.
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (pressed) "#FF363A42" else "#FF4B505A")
            style = Paint.Style.STROKE
            strokeWidth = 1.05f * density
        }
        canvas.drawRoundRect(faceRect, radius * 0.92f, radius * 0.92f, outlinePaint)

        // Slight bottom bevel line so the face reads as a physical keycap.
        val bevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (pressed) "#55101216" else "#AA101216")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        canvas.drawLine(
            faceRect.left + radius * 0.55f,
            faceRect.bottom - 1.2f * density,
            faceRect.right - radius * 0.55f,
            faceRect.bottom - 1.2f * density,
            bevelPaint
        )
    }

    private fun drawDefaultKeyBorderIfNeeded(canvas: Canvas, rect: RectF, fillColor: Int, keyboardBackgroundColor: Int, density: Float) {
        if (!needsKeyBorder(fillColor, keyboardBackgroundColor)) return
        val borderWidth = 1f * density
        val inset = borderWidth / 2f
        scratchBorderRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        scratchBorderPaint.color = if (isDarkColor(keyboardBackgroundColor)) {
            blendToward(keyboardBackgroundColor, Color.WHITE, 0.20f)
        } else {
            Color.parseColor("#FFE1E5EC")
        }
        scratchBorderPaint.strokeWidth = borderWidth
        canvas.drawRoundRect(scratchBorderRect, cornerRadius, cornerRadius, scratchBorderPaint)
    }





    private val livingMotion = LivingMotion()
    private val livingSpacePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val livingWash = Paint(Paint.ANTI_ALIAS_FLAG)
    private var livingWashColor = 0

    private fun drawLivingWash(canvas: Canvas, rect: RectF, light: Float, color: Int) {
        if (rect.isEmpty) return
        if (livingWash.shader == null || livingWashColor != color) {
            livingWashColor = color
            val rgb = color and 0x00FFFFFF
            livingWash.shader = android.graphics.RadialGradient(0f, 0f, 1f,
                intArrayOf(rgb or (108 shl 24), rgb or (50 shl 24), rgb),
                floatArrayOf(0f, .48f, 1f), android.graphics.Shader.TileMode.CLAMP)
        }
        livingWash.alpha = (255f * light).toInt()
        canvas.save()
        canvas.translate(rect.centerX(), rect.centerY())
        canvas.scale(rect.width() * .54f, rect.height() * .54f)
        canvas.drawCircle(0f, 0f, 1f, livingWash)
        canvas.restore()
    }

    private fun rgbTextColor(key: Char, timeMs: Long): Int {
        val keyPhase = (key.lowercaseChar().code % 26) / 26f
        val cycleMs = (3600L - (rgbEffectSpeed.coerceIn(KeyboardPrefs.MIN_RGB_EFFECT_SPEED, KeyboardPrefs.MAX_RGB_EFFECT_SPEED) - 1) * 400L).coerceAtLeast(300L)
        val timePhase = ((timeMs % cycleMs).toFloat() / cycleMs.toFloat())
        // Custom RGB Lyfe: cross-fade between two chosen anchors instead of the full-spectrum sweep.
        // Only active when BOTH anchors are set; otherwise the built-in rainbow is unchanged.
        val ec = keyboardTheme.effectColors
        if (EffectColorResolver.rgbCustomActive(ec)) {
            return EffectColorResolver.rgbCustomColor(ec, timePhase + keyPhase)
        }
        val hue = ((timePhase + keyPhase) * 360f) % 360f
        return Color.HSVToColor(floatArrayOf(hue, 0.95f, 1f))
    }

    private fun encryptedVisualLabel(key: Char, baseLabel: String, timeMs: Long): String {
        if (baseLabel.isEmpty()) return baseLabel
        val lower = key.lowercaseChar()
        if (!ENCRYPTED_KEYS.contains(lower)) return baseLabel
        val frame = (timeMs / ENCRYPTED_FRAME_MS).toInt()
        val n = horrorNoise01(frame, key.code, 1407)
        val idx = ((n * ENCRYPTED_SCRAMBLE.size * 31).toInt() + frame + key.code).mod(ENCRYPTED_SCRAMBLE.size)
        return ENCRYPTED_SCRAMBLE[idx].toString()
    }

    private fun signalLossTextEffect(key: Char, rect: RectF, timeMs: Long, density: Float): SignalLossTextEffect {
        if (horrorRipples.isEmpty()) return SignalLossTextEffect(0f, 0f, 0f)
        var strongest = 0f
        var jitter = 0f
        var slice = 0f
        val keyWidth = (width.toFloat() / 10f).coerceAtLeast(1f)
        val rowStep = ((keyVisualHeightDp + keyRowGapDp) * density).coerceAtLeast(1f)
        horrorRipples.forEach { burst ->
            val age = (timeMs - burst.startMs).coerceAtLeast(0L)
            if (age > SIGNAL_LOSS_DURATION_MS) return@forEach
            val progress = age.toFloat() / SIGNAL_LOSS_DURATION_MS.toFloat()
            val dxCells = kotlin.math.abs(rect.centerX() - burst.x) / keyWidth
            val dyRows = kotlin.math.abs(rect.centerY() - burst.y) / rowStep
            if (dyRows > 0.42f || dxCells > 1.45f) return@forEach
            val neighborStrength = (1f - dxCells * 0.34f).coerceIn(0f, 1f)
            val attack = (progress / 0.12f).coerceIn(0f, 1f)
            val decay = (1f - ((progress - 0.18f) / 0.82f)).coerceIn(0f, 1f)
            val intensity = neighborStrength * attack * decay
            val n = horrorNoise01(burst.seed, key.code, (progress * 100f).toInt() + 701)
            strongest = maxOf(strongest, intensity)
            jitter = if (intensity >= strongest) (n - 0.5f) * 2f else jitter
            slice = maxOf(slice, intensity * horrorNoise01(burst.seed, key.code, 733))
        }
        return SignalLossTextEffect(strongest.coerceIn(0f, 1f), jitter.coerceIn(-1f, 1f), slice.coerceIn(0f, 1f))
    }

    private fun drawSignalLossText(canvas: Canvas, label: String, x: Float, y: Float, baseTextColor: Int, effect: SignalLossTextEffect, density: Float) {
        val textPaint = keyLabelPaint
        val originalColor = textPaint.color
        val originalAlpha = textPaint.alpha
        val intensity = effect.intensity.coerceIn(0f, 1f)
        val split = (1.2f + intensity * 3.8f) * density
        val jitter = effect.jitter * (0.6f + intensity * 2.4f) * density
        val ec = keyboardTheme.effectColors
        textPaint.alpha = (120 + intensity * 120).toInt().coerceIn(0, 235)
        textPaint.color = EffectColorResolver.signalLossLeft(ec)
        canvas.drawText(label, x - split + jitter, y, textPaint)
        textPaint.color = EffectColorResolver.signalLossRight(ec)
        canvas.drawText(label, x + split + jitter * 0.55f, y, textPaint)
        if (effect.slice > 0.34f) {
            textPaint.alpha = (70 + effect.slice * 80).toInt().coerceIn(0, 150)
            textPaint.color = EffectColorResolver.signalLossSlice(ec)
            canvas.drawText(label, x + jitter * -1.2f, y - (1.8f * density), textPaint)
        }
        textPaint.alpha = originalAlpha
        textPaint.color = baseTextColor
        canvas.drawText(label, x + jitter * 0.35f, y, textPaint)
        textPaint.color = originalColor
        textPaint.alpha = originalAlpha
    }

    private fun horrorTextInfection(key: Char, rect: RectF, timeMs: Long, density: Float): HorrorTextEffect {
        if (horrorRipples.isEmpty()) return HorrorTextEffect(0f, 0f, 0f)
        var strongestRed = 0f
        var strongestDim = 0f
        var strongestDrop = 0f
        val keyWidth = (width.toFloat() / 10f).coerceAtLeast(1f)
        val rowStep = ((keyVisualHeightDp + keyRowGapDp) * density).coerceAtLeast(1f)
        horrorRipples.forEach { burst ->
            val age = (timeMs - burst.startMs).coerceAtLeast(0L)
            if (age > HORROR_RIPPLE_DURATION_MS) return@forEach
            val progress = age.toFloat() / HORROR_RIPPLE_DURATION_MS.toFloat()
            val dxCells = kotlin.math.abs(rect.centerX() - burst.x) / keyWidth
            val dyRows = kotlin.math.abs(rect.centerY() - burst.y) / rowStep

            // Blood is tightly scoped: only the released key's row, and only
            // the released key plus the immediate left/right keys. No key
            // backgrounds change; the text catches fast and fades darker.
            val sameRow = dyRows < 0.42f
            val sameOrAdjacentKey = dxCells < 1.45f
            if (!sameRow || !sameOrAdjacentKey) return@forEach

            val r1 = horrorNoise01(burst.seed, key.code, 17)
            val sameKeyBoost = if (key == burst.key) 0.30f else 0f
            val neighborStrength = (1f - dxCells * 0.36f).coerceIn(0f, 1f)

            // Fast spread: left/right catch almost immediately, not a slow crawl.
            val crawlDelay = (r1 * 0.025f + dxCells * 0.012f).coerceIn(0f, 0.055f)
            val localLife = ((progress - crawlDelay) / 0.96f).coerceIn(0f, 1f)
            if (progress < crawlDelay && sameKeyBoost == 0f) return@forEach

            val stainLife = localLife.coerceIn(0f, 1f)
            val redHold = when {
                stainLife < 0.34f -> 1f
                else -> (1f - ((stainLife - 0.34f) / 0.42f)).coerceIn(0f, 1f)
            }
            val red = (neighborStrength * 0.84f + sameKeyBoost).coerceIn(0f, 1f) * redHold
            val dimRise = ((stainLife - 0.24f) / 0.50f).coerceIn(0f, 1f)
            val dim = neighborStrength * dimRise * 0.88f
            strongestRed = maxOf(strongestRed, red)
            strongestDim = maxOf(strongestDim, dim)
            strongestDrop = 0f
        }
        return HorrorTextEffect(strongestRed.coerceIn(0f, 1f), strongestDim.coerceIn(0f, 1f), strongestDrop.coerceIn(0f, 1f))
    }

    private fun horrorSeedFor(key: Char, timeMs: Long): Int {
        var h = key.code * 1103515245 + 12345
        h = h xor (timeMs and 0x7FFFFFFF).toInt()
        h = h xor (h ushr 16)
        return h
    }

    private fun horrorNoise01(seed: Int, keyCode: Int, salt: Int): Float {
        var x = seed xor (keyCode * 374761393) xor (salt * 668265263)
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return (x and 0x7fffffff).toFloat() / 2147483647f
    }

    private fun horrorRippleIntensity(x: Float, y: Float, timeMs: Long, density: Float, durationMs: Long): Float {
        if (horrorRipples.isEmpty()) return 0f
        var strongest = 0f
        val maxRadius = if (durationMs == ARES_RIPPLE_DURATION_MS) {
            width.coerceAtLeast(height).toFloat() * 0.9f
        } else {
            82f * density
        }
        val bandWidth = if (durationMs == ARES_RIPPLE_DURATION_MS) 92f * density else 42f * density
        horrorRipples.forEach { ripple ->
            val age = (timeMs - ripple.startMs).coerceAtLeast(0L)
            if (age > durationMs) return@forEach
            val progress = age.toFloat() / durationMs.toFloat()
            val radius = if (durationMs == ARES_RIPPLE_DURATION_MS) {
                18f * density + maxRadius * progress
            } else {
                10f * density + maxRadius * kotlin.math.min(progress, 0.36f)
            }
            val dx = x - ripple.x
            val dy = y - ripple.y
            val distance = kotlin.math.sqrt(dx * dx + dy * dy)
            val band = (1f - kotlin.math.abs(distance - radius) / bandWidth).coerceIn(0f, 1f)
            val insideGlow = if (distance < radius) {
                if (durationMs == ARES_RIPPLE_DURATION_MS) (1f - progress) * 0.28f else (1f - progress * 0.42f) * 0.55f
            } else 0f
            val fade = if (durationMs == ARES_RIPPLE_DURATION_MS) {
                (1f - progress).coerceIn(0f, 1f)
            } else {
                (1f - progress * 0.58f).coerceIn(0.18f, 1f)
            }
            strongest = maxOf(strongest, (band * 0.95f + insideGlow) * fade)
        }
        return strongest.coerceIn(0f, 1f)
    }

    /**
     * Blends a key's text from its faded [stain] toward the bright infection [bright] by [intensity].
     * Blood and Ares each supply their own resolved colors; passing the built-in defaults reproduces
     * the historic #FF270505/#FF350606 stain and #FFFF1010 bright exactly.
     */
    private fun horrorTextColor(intensity: Float, bright: Int, stain: Int): Int =
        blendToward(stain, bright, intensity.coerceIn(0f, 1f))

    private fun horrorDimTextColor(baseTextColor: Int, keyboardColor: Int, intensity: Float): Int {
        val target = if (isDarkColor(keyboardColor)) Color.parseColor("#FF080202") else Color.parseColor("#FF180303")
        return blendToward(baseTextColor, target, (0.45f + intensity * 0.50f).coerceIn(0f, 0.95f))
    }

    private fun drawBloodDrops(canvas: Canvas, labelRect: RectF, label: String, key: Char, intensity: Float, density: Float) {
        if (label.isEmpty()) return
        val safeIntensity = intensity.coerceIn(0f, 1f)
        val labelWidth = textPaint.measureText(label).coerceAtLeast(8f * density)
        val centerX = labelRect.centerX()
        val baseY = labelRect.centerY() + (keyVisualHeightDp * density * 0.12f)
        val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ((45 + safeIntensity * 185).toInt().coerceIn(0, 230) shl 24) or 0x00900008
            style = Paint.Style.FILL
        }
        val drops = 2 + (horrorNoise01(key.code * 31, key.code, 211) * 2f).toInt().coerceIn(0, 1)
        for (i in 0 until drops) {
            val n1 = horrorNoise01(key.code * 97, key.code, 300 + i)
            val n2 = horrorNoise01(key.code * 193, key.code, 400 + i)
            val side = if (i % 2 == 0) -1f else 1f
            val x = centerX + side * labelWidth * (0.12f + n1 * 0.22f)
            val fall = (3.5f + n2 * 8f + safeIntensity * 7f) * density
            val radius = (1.2f + safeIntensity * 2.4f + n1 * 1.1f) * density
            val top = baseY + fall
            val oval = RectF(x - radius * 0.72f, top, x + radius * 0.72f, top + radius * (1.55f + n2 * 0.9f))
            canvas.drawOval(oval, dropPaint)
            if (safeIntensity > 0.34f) {
                val trailAlpha = (safeIntensity * 95).toInt().coerceIn(0, 110)
                val trailPaint = Paint(dropPaint).apply { color = (trailAlpha shl 24) or 0x00B0000A }
                val trail = RectF(x - radius * 0.22f, baseY + radius * 0.25f, x + radius * 0.22f, top + radius * 0.65f)
                canvas.drawRoundRect(trail, radius * 0.35f, radius * 0.35f, trailPaint)
            }
        }
    }

    private fun drawHorrorKeyGlow(canvas: Canvas, rect: RectF, intensity: Float, density: Float, ringColor: Int) {
        val borderWidth = (0.8f + intensity * 2.8f) * density
        val inset = borderWidth / 2f
        val borderRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        val alpha = (45 + intensity * 190).toInt().coerceIn(0, 255)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // Default ringColor rgb == 0xFF1010, matching the historic hardcoded ring.
            color = (alpha shl 24) or (ringColor and 0x00FFFFFF)
            strokeWidth = borderWidth
            style = Paint.Style.STROKE
        }
        canvas.drawRoundRect(borderRect, cornerRadius, cornerRadius, borderPaint)
    }

    private fun displayLabelForKey(key: Char): String = when (key) {
        KEY_SHIFT -> "Shift"
        KEY_BACKSPACE -> "Delete"
        KEY_ENTER -> "Enter"
        KEY_SYM -> symbolModeLabel()
        KEY_NUMPAD_ABC -> "ABC"
        KEY_TERMINAL_CTRL -> "Terminal Ctrl"
        KEY_TERMINAL_SYMBOLS -> "Terminal Symbols"
        KEY_ARROW_LEFT -> "Left Arrow"
        KEY_ARROW_UP -> "Up Arrow"
        KEY_ARROW_DOWN -> "Down Arrow"
        KEY_ARROW_RIGHT -> "Right Arrow"
        ' ' -> "Spacebar"
        ',' -> "Comma"
        '.' -> "Period"
        else -> symbolLabels[key] ?: if (key.isLetter()) key.uppercaseChar().toString() else key.toString()
    }

    private fun themeTokenForKey(key: Char): String = when (key) {
        KEY_SHIFT -> KeyThemeTokens.SHIFT
        KEY_BACKSPACE -> KeyThemeTokens.BACKSPACE
        KEY_ENTER -> KeyThemeTokens.ENTER
        KEY_SYM -> KeyThemeTokens.SYMBOLS
        KEY_NUMPAD_ABC -> KeyThemeTokens.SYMBOLS
        KEY_INDENT -> KeyThemeTokens.symbol("indent")
        KEY_TERMINAL_CTRL -> KeyThemeTokens.symbol("terminal_ctrl")
        KEY_TERMINAL_SYMBOLS -> KeyThemeTokens.symbol("terminal_symbols")
        KEY_ARROW_LEFT -> KeyThemeTokens.ARROW_LEFT
        KEY_ARROW_UP -> KeyThemeTokens.ARROW_UP
        KEY_ARROW_DOWN -> KeyThemeTokens.ARROW_DOWN
        KEY_ARROW_RIGHT -> KeyThemeTokens.ARROW_RIGHT
        ' ' -> KeyThemeTokens.SPACE
        ',' -> KeyThemeTokens.COMMA
        '.' -> KeyThemeTokens.PERIOD
        else -> when {
            symbolLabels[key] != null -> KeyThemeTokens.symbol(symbolLabels[key].orEmpty())
            key.isDigit() -> KeyThemeTokens.digit(key)
            key.isLetter() -> KeyThemeTokens.letter(key)
            else -> KeyThemeTokens.symbol(key.toString())
        }
    }

    private fun hitTest(x: Float, y: Float): Char? {
        exactHitTest(x, y)?.let { exact ->
            // Magnet's Space Assist reclaims an exact bottom-row letter hit for Space.
            if (shouldAssistSpace(exact, x, y)) return ' '
            return exact
        }
        // Magnet's upward Space rescue must run before the generic expansion slop,
        // otherwise expandedHitTest claims the gap tap for the adjacent bottom-row
        // letter and the rescue never fires (the regression this restores).
        if (magnetKeysEnabled) spaceMagnetHitTest(x, y)?.let { return it }
        expandedHitTest(x, y)?.let { return it }
        return if (magnetKeysEnabled) magneticHitTest(x, y) else null
    }

    /**
     * Space Assist (part of Magnet Keys): when a tap lands exactly on one of the
     * bottom-row letters directly above the spacebar (b/v/n/m/c) but in the lower
     * sliver of the key and horizontally over Space, treat it as a Space press.
     * Fixes the "whenbtyping" error where a downward thumb stroke clips the bottom
     * letter row. Shares the magnet's upward slop, so — like the rest of the
     * Space-reach-upward behavior — it only engages at Strong/Wild.
     */
    private fun shouldAssistSpace(key: Char, x: Float, y: Float): Boolean {
        if (!magnetKeysEnabled) return false
        if (symbolMode || calibrationMode || themeEditorMode || layoutBlockEditorMode) return false
        if (key !in SPACE_ASSIST_KEYS) return false
        val keyRect = keyBounds[key] ?: return false
        val spaceRect = keyBounds[' '] ?: return false
        // Space must actually sit below this key (skip layouts where it doesn't).
        if (spaceRect.top < keyRect.bottom) return false
        // Only taps horizontally over the spacebar count as "reaching for Space".
        if (x < spaceRect.left || x > spaceRect.right) return false
        val slop = spaceMagnetUpwardSlopDp() * resources.displayMetrics.density
        if (slop <= 0f) return false
        return y >= keyRect.bottom - slop
    }

    /**
     * Magnet's upward Space rescue: a near-Space tap in the dead gap just above
     * the spacebar is pulled to Space. Strength comes from the magnet slider.
     */
    private fun spaceMagnetHitTest(x: Float, y: Float): Char? {
        val spaceUpwardSlop = spaceMagnetUpwardSlopDp() * resources.displayMetrics.density
        if (spaceUpwardSlop <= 0f) return null
        val spaceRect = keyBounds[' '] ?: return null
        val bottomLetterBottom = keyBounds
            .filterKeys { it.isLetter() }
            .values
            .maxOfOrNull { it.bottom } ?: return null
        if (y > bottomLetterBottom - spaceUpwardSlop && y <= spaceRect.bottom) {
            val radius = magnetRadiusDp() * resources.displayMetrics.density
            if (distanceToRect(x, y, spaceRect) <= radius) return ' '
        }
        return null
    }

    private fun spacebarSectionFor(x: Float): Int {
        val rect = keyBounds[' '] ?: return SPACE_SECTION_LEFT
        val third = rect.width() / 3f
        return when {
            x >= rect.right - third -> SPACE_SECTION_RIGHT
            x >= rect.left + third -> SPACE_SECTION_MIDDLE
            else -> SPACE_SECTION_LEFT
        }
    }

    private fun exactHitTest(x: Float, y: Float): Char? {
        preferredActionHitTest(x, y)?.let { return it }
        for ((key, rect) in keyBounds) {
            if (rect.contains(x, y)) return key
        }
        return null
    }

    private fun preferredActionHitTest(x: Float, y: Float): Char? {
        val preferred = charArrayOf(KEY_BACKSPACE, KEY_ENTER, KEY_SYM, ' ', '.', ',', KEY_TERMINAL_CTRL)
        for (key in preferred) {
            val rect = keyBounds[key] ?: continue
            if (rect.contains(x, y)) return key
        }
        return null
    }

    private fun expandedHitTest(x: Float, y: Float): Char? {
        if (keyBounds.isEmpty()) return null
        val manualSlop = keyTouchExpansionDp * resources.displayMetrics.density
        val adaptiveSlop = if (adaptiveTouchExpansionEnabled && touchModel?.isCalibrated == true) 6f * resources.displayMetrics.density else 0f
        val slop = (manualSlop + adaptiveSlop).coerceAtMost(24f * resources.displayMetrics.density)
        if (slop <= 0f) return null
        var bestKey: Char? = null
        var bestDistance = Float.MAX_VALUE
        for ((key, rect) in keyBounds) {
            val distance = distanceToRect(x, y, rect)
            if (distance <= slop && distance < bestDistance) {
                bestDistance = distance
                bestKey = key
            }
        }
        return bestKey
    }

    private fun magneticHitTest(x: Float, y: Float): Char? {
        if (keyBounds.isEmpty()) return null
        val radius = magnetRadiusDp() * resources.displayMetrics.density
        // The Space-reach-upward rescue runs earlier in hitTest (spaceMagnetHitTest);
        // here we just snap to the nearest key within the magnet radius.
        var bestKey: Char? = null
        var bestDistance = Float.MAX_VALUE
        for ((key, rect) in keyBounds) {
            val distance = distanceToRect(x, y, rect)
            if (distance < bestDistance) {
                bestDistance = distance
                bestKey = key
            }
        }
        return if (bestDistance <= radius) bestKey else null
    }

    private fun magnetRadiusDp(): Float = when (magnetStrength.coerceIn(KeyboardPrefs.MIN_MAGNET_STRENGTH, KeyboardPrefs.MAX_MAGNET_STRENGTH)) {
        0 -> MAGNET_HIT_RADIUS_GENTLE_DP
        2 -> MAGNET_HIT_RADIUS_STRONG_DP
        3 -> MAGNET_HIT_RADIUS_WILD_DP
        else -> MAGNET_HIT_RADIUS_NORMAL_DP
    }

    private fun spaceMagnetUpwardSlopDp(): Float = when (magnetStrength.coerceIn(KeyboardPrefs.MIN_MAGNET_STRENGTH, KeyboardPrefs.MAX_MAGNET_STRENGTH)) {
        2 -> SPACE_MAGNET_UPWARD_STRONG_DP
        3 -> SPACE_MAGNET_UPWARD_WILD_DP
        else -> 0f
    }

    private fun distanceToRect(x: Float, y: Float, rect: RectF): Float {
        val dx = when {
            x < rect.left -> rect.left - x
            x > rect.right -> x - rect.right
            else -> 0f
        }
        val dy = when {
            y < rect.top -> rect.top - y
            y > rect.bottom -> y - rect.bottom
            else -> 0f
        }
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun fireKey(key: Char): Boolean {
        if (actionPreviewMode) return keyListener?.onKey(key) == true
        return when (key) {
            KEY_SHIFT -> {
                if (symbolMode && !scrollableSymbolsEnabled) {
                    toggleSymbolPage()
                } else {
                    handleShiftTap()
                }
                true
            }
            KEY_BACKSPACE -> { handleDeleteKey(); true }
            KEY_SYM -> { toggleSymbolMode(); true }
            KEY_NUMPAD_ABC -> { exitNumberPadMode(); true }
            KEY_TERMINAL_CTRL -> { terminalCtrlArmed = !terminalCtrlArmed; invalidate(); true }
            KEY_TERMINAL_SYMBOLS -> {
                terminalSymbolsPanelOpen = true
                terminalPanelOpen = false
                clipboardPanelOpen = false
                notesPanelOpen = false
                dictionaryPanelOpen = false
                emojiPanelOpen = false
                calculatorPanelOpen = false
                trackpadPanelOpen = false
                webPanelOpen = false
                terminalSymbolsScrollPx = 0f
                terminalSymbolGridScrollPx = 0f
                invalidate()
                true
            }
            else -> {
                val symbolOutput = symbolOutputs[key]
                val output = when {
                    symbolOutput != null -> symbolOutput
                    (isShifted || isCapsLocked) && key.isLetter() -> {
                        if (!isCapsLocked) {
                            isShifted = false
                            invalidate()
                        }
                        key.uppercaseChar()
                    }
                    else -> key
                }
                if (terminalCtrlArmed) {
                    val ctrlOutput = ctrlSequenceForKey(output)
                    terminalCtrlArmed = false
                    invalidate()
                    if (ctrlOutput != null) {
                        keyListener?.onEmojiSelected(ctrlOutput)
                        return true
                    }
                }
                keyListener?.onKey(output) == true
            }
        }
    }

    private fun ctrlSequenceForKey(key: Char): String? = when (key) {
        KEY_BACKSPACE -> "\u007F" // Ctrl+Backspace = DEL in terminal-style input
        else -> when (key.lowercaseChar()) {
            in 'a'..'z' -> ((key.lowercaseChar().code - 'a'.code + 1).toChar()).toString()
            '[' -> "\u001B" // Ctrl+[ = Escape
        '\\' -> "\u001C"
        ']' -> "\u001D"
        '^' -> "\u001E"
        '_' -> "\u001F"
            ' ' -> "\u0000"
            else -> null
        }
    }

    // ---- Unified shift dispatch: tap / double-tap / hold → a user-chosen action ----
    private val shiftHoldRunnable = Runnable {
        if (pressedKey != KEY_SHIFT || symbolMode) return@Runnable
        longPressFired = true // makes ACTION_UP skip the normal tap fire
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        dispatchShiftAction(shiftHoldAction)
    }

    /** Tap fires immediately (zero lag). Double-tap detected reactively on second tap. */
    private var shiftStateBeforeFirstTap = Pair(false, false)  // (isCapsLocked, isShifted)

    private fun handleShiftTap() {
        if (symbolMode) return
        val now = System.currentTimeMillis()
        val isDoubleTap = now - lastShiftTapMs <= SHIFT_DOUBLE_TAP_MS && lastShiftTapMs != 0L
        if (isDoubleTap) {
            // Restore pre-tap state, then apply the double-tap action cleanly.
            isCapsLocked = shiftStateBeforeFirstTap.first
            isShifted = shiftStateBeforeFirstTap.second
            dispatchShiftAction(shiftDoubleTapAction)
            lastShiftTapMs = 0L
        } else {
            shiftStateBeforeFirstTap = Pair(isCapsLocked, isShifted)
            dispatchShiftAction(shiftTapAction)
            lastShiftTapMs = now
        }
        invalidate()
    }

    private fun dispatchShiftAction(action: String) {
        when (action) {
            KeyboardPrefs.SHIFT_ACTION_CAP_NEXT -> {
                isCapsLocked = false
                isShifted = !isShifted
                invalidate()
            }
            KeyboardPrefs.SHIFT_ACTION_CAPS_LOCK -> {
                if (isCapsLocked) {
                    isCapsLocked = false
                    isShifted = false
                } else {
                    isCapsLocked = true
                    isShifted = true
                }
                invalidate()
            }
            KeyboardPrefs.SHIFT_ACTION_WORD_CASE -> {
                keyListener?.onCycleWordCase()
            }
            else -> Unit // none
        }
    }

    /** Reactive double-tap: first tap deletes char, second tap within window deletes word. */
    private fun handleDeleteKey() {
        val now = System.currentTimeMillis()
        val isDoubleTapEnabled = KeyboardPrefs.isDoubleTapDeleteWordEnabled(context)
        val isDoubleTap = PanelKeyDispatch.isDeleteWordDoubleTap(isDoubleTapEnabled, now, lastDeleteTapMs)

        if (isDoubleTap) {
            // Double-tap: delete word
            keyListener?.onDeleteLastWord()
        } else {
            // Single tap: delete one character
            keyListener?.onKey(KEY_BACKSPACE)
        }
        lastDeleteTapMs = now
    }

    private fun toggleSymbolMode() {
        // Leaving the Number Pad for symbols is fine; they are mutually exclusive layers.
        numberPadMode = false
        symbolMode = !symbolMode
        if (!symbolMode) {
            symPage = 0
            symbolScrollOffsetPx = 0f
        }
        // Symbol positions are fixed.
        isShifted = false
        isCapsLocked = false
        lastShiftTapMs = 0L
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestKeyboardRelayoutAfterModeChange()
        invalidate()
    }

    /** Switches the keyboard to the Number Pad layer (used by the "Num" action and auto-open). */
    fun enterNumberPadMode() {
        if (numberPadMode) return
        numberPadMode = true
        symbolMode = false
        symPage = 0
        symbolScrollOffsetPx = 0f
        isShifted = false
        isCapsLocked = false
        lastShiftTapMs = 0L
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestKeyboardRelayoutAfterModeChange()
        invalidate()
    }

    /** Returns from the Number Pad layer to the normal letters layer. */
    fun exitNumberPadMode() {
        if (!numberPadMode) return
        numberPadMode = false
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestKeyboardRelayoutAfterModeChange()
        invalidate()
    }

    private fun toggleSymbolPage() {
        if (!symbolMode) {
            symbolMode = true
            symPage = 1
        } else {
            symPage = if (symPage == 0) 1 else 0
        }
        scrollablePanelItemsCache = null
        isShifted = false
        isCapsLocked = false
        lastShiftTapMs = 0L
        buildKeyBounds(width.toFloat(), height.toFloat())
        requestLayout()
        invalidate()
    }

    private fun holdSymbolForLetter(key: Char): Char? {
        if (!holdLettersForSymbolsEnabled || symbolMode || calibrationMode || themeEditorMode || layoutBlockEditorMode) return null
        return customHoldSymbols[key.lowercaseChar()]?.firstOrNull() ?: LETTER_HOLD_SYMBOLS[key.lowercaseChar()]
    }

    private fun longPressAlternatesForKey(key: Char): List<Char> {
        val output = symbolOutputs[key] ?: key
        return when (output) {
            in '0'..'9' -> NUMBER_ROW_SHIFT_SYMBOLS[output]?.let { listOf(it) } ?: emptyList()
            '?' -> listOf('¿')
            '!' -> listOf('¡')
            '$' -> listOf('€', '£', '¥', '₩', '₹', '¢')
            '"' -> listOf('“', '”', '„')
            '\'' -> listOf('‘', '’', '`')
            '-' -> listOf('–', '—', '•')
            '/' -> listOf('\\')
            '\\' -> listOf('/')
            '(' -> listOf('[', '{', '<')
            ')' -> listOf(']', '}', '>')
            '[' -> listOf('(', '{', '<')
            ']' -> listOf(')', '}', '>')
            '<' -> listOf('≤', '‹')
            '>' -> listOf('≥', '›')
            '.' -> listOf('…')
            ',' -> listOf(';', ':')
            '%' -> listOf('‰')
            '=' -> listOf('≠', '≈')
            '+' -> listOf('±')
            '*' -> listOf('×')
            else -> emptyList()
        }
    }

    fun getKeyVisualCenter(key: Char): PointF? {
        val rect = keyBounds[key.lowercaseChar()] ?: return null
        return PointF(rect.centerX(), rect.centerY())
    }

    fun getKeyBoundsSnapshot(): Map<Char, RectF> = keyBounds.toMap()

    private fun addTouchDot(x: Float, y: Float, label: String) {
        val now = System.currentTimeMillis()
        touchDots.add(TouchDot(x, y, label, now))
        while (touchDots.size > 10) touchDots.removeAt(0)
    }

    private fun drawTouchDots(canvas: Canvas, density: Float) {
        val now = System.currentTimeMillis()
        touchDots.removeAll { now - it.startMs > 900L }
        for (dot in touchDots) {
            val age = now - dot.startMs
            val alpha = (220 - (age / 900f * 190f)).toInt().coerceIn(0, 220)
            if (alpha <= 0) continue
            val pulse = (age / 900f).coerceIn(0f, 1f)
            val radius = (10f + 10f * pulse) * density
            val ringPaint = Paint(debugLearnedCenterPaint).apply {
                this.alpha = alpha
                style = Paint.Style.STROKE
                strokeWidth = 2f * density
                color = Color.parseColor("#FF00D1FF")
            }
            val fillPaint = Paint(debugLearnedCenterPaint).apply {
                this.alpha = (alpha * 0.35f).toInt().coerceIn(0, 120)
                style = Paint.Style.FILL
                color = Color.parseColor("#FF00D1FF")
            }
            canvas.drawCircle(dot.x, dot.y, radius, fillPaint)
            canvas.drawCircle(dot.x, dot.y, radius, ringPaint)
            debugBannerTextPaint.textSize = 9f * density
            debugBannerTextPaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawText(dot.label, dot.x, dot.y - radius - 4f * density, debugBannerTextPaint)
        }
    }

    private fun drawDebugOverlay(canvas: Canvas, density: Float) {
        val model = touchModel
        debugTextPaint.textSize = 8f * density
        debugBannerTextPaint.textSize = 10f * density

        val bannerText = lastDebugMessage ?: if (model?.isCalibrated == true) {
            model.getCalibrationSummary(keyBounds)
        } else {
            "DEBUG: no calibration saved yet"
        }
        val logLines = if (interactionLogEnabled) interactionLogEntries.take(3) else emptyList()
        val bannerHeight = (20f + logLines.size * 13f) * density
        canvas.drawRect(0f, 0f, width.toFloat(), bannerHeight, debugBannerPaint)
        canvas.drawText(bannerText, 6f * density, 14f * density, debugBannerTextPaint)
        logLines.forEachIndexed { index, line ->
            canvas.drawText(line.take(92), 6f * density, (28f + index * 13f) * density, debugBannerTextPaint)
        }

        for ((key, rect) in keyBounds) {
            if (!key.isLetter()) continue
            val cx = rect.centerX()
            val cy = rect.centerY()

            // Heatmap clusters: weaker scattered spots stay faint/small; repeated spots get brighter.
            for (spot in (model?.getKeyHeatmapSpots(key) ?: emptyList())) {
                val strength = (spot.count / 8f).coerceIn(0.2f, 1f)
                heatmapPaint.alpha = (45 + 120 * strength).toInt().coerceIn(45, 165)
                val radius = (2.5f + 5.5f * strength) * density
                canvas.drawCircle(cx + spot.dx, cy + spot.dy, radius, heatmapPaint)
            }

            canvas.drawCircle(cx, cy, 2.5f * density, debugVisualCenterPaint)

            val offset = model?.getOffset(key) ?: continue
            val learnedX = cx + offset.dx
            val learnedY = cy + offset.dy
            canvas.drawLine(cx, cy, learnedX, learnedY, debugLinePaint)
            canvas.drawCircle(learnedX, learnedY, 4f * density, debugLearnedCenterPaint)
            val label = "${key}:${offset.dx.toInt()},${offset.dy.toInt()}(${offset.count})"
            val labelY = (rect.bottom - 5f * density).coerceAtLeast(rect.top + 10f * density)
            canvas.drawText(label, rect.centerX(), labelY, debugTextPaint)
        }
    }

    private fun buildDebugMessage(visualKey: Char, resolvedKey: Char?, tapX: Float, tapY: Float): String {
        val resolved = resolvedKey ?: '?'
        val corrected = resolvedKey != null && resolvedKey != visualKey
        val visualLabel = keyDebugLabel(visualKey)
        val resolvedLabel = keyDebugLabel(resolved)
        val correctionLabel = if (corrected) "CORRECTED" else "same"
        return "tap ${tapX.toInt()},${tapY.toInt()}  $visualLabel->$resolvedLabel  $correctionLabel"
    }

    private fun keyDebugLabel(key: Char): String = when (key) {
        KEY_BACKSPACE -> "⌫"
        KEY_ENTER -> "↵"
        KEY_SHIFT -> "⇧"
        KEY_SYM -> symbolModeLabel()
        KEY_ARROW_LEFT -> "←"
        KEY_ARROW_UP -> "↑"
        KEY_ARROW_DOWN -> "↓"
        KEY_ARROW_RIGHT -> "→"
        ' ' -> "space"
        else -> key.toString()
    }


}
