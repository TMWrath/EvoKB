package com.tmwrath.evokb

import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import com.tmwrath.evokb.data.CalibrationStore
import com.tmwrath.evokb.data.ClipboardStore
import com.tmwrath.evokb.data.NotesStore
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.keyboard.SideDockCompanionView
import com.tmwrath.evokb.keyboard.SideDockHostView
import com.tmwrath.evokb.KeyboardPrefs
import com.tmwrath.evokb.model.TouchModel
import com.tmwrath.evokb.theme.KeyboardThemeStore
import com.tmwrath.evokb.gesture.GestureTrainingCapture
import com.tmwrath.evokb.gesture.GestureTrainingStore
import com.tmwrath.evokb.speech.PermissionHelper
import com.tmwrath.evokb.speech.SpeechEngine
import com.tmwrath.evokb.speech.SpeechPostProcessor
import com.tmwrath.evokb.speech.WhistleSpeechEngine
import com.tmwrath.evokb.proofread.ProofreadSuggestion
import com.tmwrath.evokb.proofread.ProofreadSuggestionBridge
import com.tmwrath.evokb.proofread.allowsSuggestionContext
import com.tmwrath.evokb.proofread.rankedProofreadWords
import com.tmwrath.evokb.proofread.readEligibleContext
import com.tmwrath.evokb.proofread.routeSuggestionRow
import com.tmwrath.ravenproofread.core.LexiconSpellChecker
import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.Severity
import com.tmwrath.ravenproofread.core.rules.RavenRuleRegistry

class DriftKeyIME : InputMethodService(), KeyboardView.KeyListener, KeyboardView.ToolbarListener, KeyboardView.CursorControlListener {

    companion object {
        private const val DOUBLE_SPACE_PERIOD_TIMEOUT_MS = 900L
        private const val MANUAL_CORRECTION_WINDOW_MS = 15_000L
        // InputConnection responsiveness safety. Smart typing reads the app's text via
        // getTextBeforeCursor, a synchronous IPC into the target app. A slow/ANRing app
        // (the Pixel 10 Fold Telegram ANR) can block that call for seconds on the IME's
        // main thread, freezing typing. These guard that path.
        private const val TAG_INPUT_SAFETY = "EvoKBInputSafety"
        // Longest known-good text-before-cursor shadow EvoKB keeps from its own commits.
        private const val INPUT_CONTEXT_MAX_CHARS = 160
        // A surrounding-text read slower than this trips the circuit breaker.
        private const val IC_SLOW_READ_MS = 100L
        // While the breaker is open, EvoKB does no synchronous smart reads for this long.
        private const val IC_SLOW_COOLDOWN_MS = 4_000L
        // Coalesce suggestion-bar refreshes so a burst of edits (held backspace,
        // fast typing) does only one surrounding-text read instead of one per
        // keystroke — the read is a slow IPC round-trip in terminals like Termux.
        private const val SUGGESTION_REFRESH_DEBOUNCE_MS = 70L
        // Window for a double backspace tap to mean "delete the whole selection".
        private const val SELECTION_BACKSPACE_DOUBLE_TAP_MS = 400L
        // Double-tap window for arrow keys to jump by word instead of by character.
        private const val ARROW_DOUBLE_TAP_MS = 350L
        private const val AUTO_CAP_CONTEXT_CHARS = 16
        private const val GESTURE_COMMIT_CONFIDENCE = 55
        private const val GESTURE_AUTO_TRAIN_CONFIDENCE = 75
        private const val GESTURE_AUTO_TRAIN_MIN_SAMPLES = 2
        // Cap how much surrounding text the mirror preview reads, so it stays
        // bounded even in a terminal (Termux) where the field is the whole buffer.
        private const val MIRROR_INPUT_BEFORE_CHARS = 200
        private const val MIRROR_INPUT_AFTER_CHARS = 40
        private const val MAX_SUGGESTION_WORDS = 90_000
        private const val MAX_SUGGESTION_WORDS_PER_PREFIX = 220
        private const val MAX_SUGGESTIONS_SHOWN = 6
        // Upper bound on words that can be autocorrect *targets*. Frequency-ranked, so this keeps
        // common + somewhat-common words eligible while excluding the rare long tail that would
        // otherwise cause false corrections (e.g. a typo snapping to an obscure word).
        private const val AUTOCORRECT_TARGET_VOCAB_CAP = 30_000
        // Small high-confidence bigram prior. This is deliberately only a tie-breaker; keyboard
        // distance remains dominant, so context cannot drag a typo toward an unrelated word.
        private val COMMON_NEXT_WORD_RANKS = mapOf(
            "i" to listOf("am", "have", "was", "will", "would", "think", "know", "need", "want"),
            "you" to listOf("are", "have", "were", "will", "would", "can", "know", "need", "want"),
            "we" to listOf("are", "have", "were", "will", "would", "can", "need"),
            "they" to listOf("are", "have", "were", "will", "would", "can"),
            "the" to listOf("best", "same", "first", "last", "other", "next", "only"),
            "to" to listOf("be", "have", "do", "make", "get", "go", "see", "know"),
            "thank" to listOf("you"),
            "how" to listOf("are", "do", "did", "can", "would"),
            "what" to listOf("is", "are", "was", "were", "do", "did"),
            "this" to listOf("is", "was", "will", "would", "can"),
            "that" to listOf("is", "was", "will", "would", "can")
        ).mapValues { (_, words) -> words.withIndex().associate { it.value to it.index } }
        private val FALLBACK_SUGGESTION_WORDS = listOf("the", "there", "they", "then", "that", "this", "thing", "thanks", "thank", "you", "your", "yes", "yeah", "hello", "help", "love", "wrath", "aphelion", "keyboard", "message", "settings", "input", "suggestion", "suggestions", "speech", "goth", "test", "text")
        private val COMMON_COMPLETION_WORDS = listOf(
            "have", "haven", "havent", "having", "has", "had", "hello", "help", "here", "there", "their", "they", "that", "this", "thanks", "thank", "you", "your", "yes", "message", "keyboard", "settings", "suggestion", "suggestions", "speech", "goth"
        )
        private val SINGLE_LETTER_SUGGESTIONS = mapOf(
            "a" to listOf("A", "And", "Are", "At", "As", "About"),
            "b" to listOf("Be", "But", "Because", "By", "Been", "Back"),
            "c" to listOf("Can", "Could", "Come", "Cool", "Call", "Cause"),
            "d" to listOf("Do", "Did", "Don’t", "Does", "Done", "Down"),
            "e" to listOf("Even", "Ever", "Every", "Either", "End", "Else"),
            "f" to listOf("For", "From", "Fine", "First", "Feel", "Find"),
            "g" to listOf("Good", "Got", "Get", "Going", "Great", "Give"),
            "h" to listOf("Have", "Hey", "Hi", "How", "Here", "Help"),
            "i" to listOf("I", "Is", "It", "I’m", "In", "If"),
            "j" to listOf("Just", "Job", "Join", "Jesus", "Joke", "Jump"),
            "k" to listOf("K", "Know", "Kind", "Keep", "Keyboard", "Key"),
            "l" to listOf("Like", "Love", "Let", "Look", "Long", "Little"),
            "m" to listOf("Me", "My", "More", "Maybe", "Message", "Make"),
            "n" to listOf("No", "Not", "Now", "Need", "Nice", "Never"),
            "o" to listOf("O", "Ok", "Oh", "On", "Of", "One"),
            "p" to listOf("Please", "Put", "Part", "People", "Phone", "Probably"),
            "q" to listOf("Question", "Quick", "Quite", "Quit", "Queue", "Quiet"),
            "r" to listOf("Right", "Really", "Run", "Ready", "Remember", "Reply"),
            "s" to listOf("So", "See", "Sure", "Should", "Still", "Sorry"),
            "t" to listOf("The", "To", "That", "This", "Thanks", "There"),
            "u" to listOf("Up", "Use", "Under", "Until", "Update", "Us"),
            "v" to listOf("Very", "Video", "Voice", "Version", "View", "Visit"),
            "w" to listOf("What", "Why", "When", "Would", "We", "With"),
            "x" to listOf("X", "Extra", "Xbox", "Xray", "Xml", "Xoxo"),
            "y" to listOf("You", "Yes", "Yeah", "Your", "Yet", "Yesterday"),
            "z" to listOf("Zero", "Zip", "Zone", "Zoom", "Zebra", "Zelda")
        )
        private val DIRECT_AUTOCORRECT_OVERRIDES = mapOf(
            "dont" to "don't",
            "cant" to "can't",
            "wont" to "won't",
            "isnt" to "isn't",
            "arent" to "aren't",
            "wasnt" to "wasn't",
            "werent" to "weren't",
            "couldnt" to "couldn't",
            "shouldnt" to "shouldn't",
            "wouldnt" to "wouldn't",
            "didnt" to "didn't",
            "doesnt" to "doesn't",
            "havent" to "haven't",
            "hasnt" to "hasn't",
            "hadnt" to "hadn't",
            "youre" to "you're",
            "youve" to "you've",
            "youll" to "you'll",
            "ive" to "I've",
            "theyre" to "they're",
            "theyve" to "they've",
            "thats" to "that's",
            "whats" to "what's",
            "wheres" to "where's",
            "tou" to "you",
            "im" to "I'm",
            "hes" to "he's",
            "shes" to "she's",
            "weve" to "we've",
            "youd" to "you'd",
            "couldve" to "could've",
            "shouldve" to "should've",
            "wouldve" to "would've",
            "mustve" to "must've",
            "alot" to "a lot",
            // High-frequency transpositions / misspellings (none are real words, so direct
            // overrides are safe — they only fire on an exact match of the wrong token).
            "teh" to "the",
            "adn" to "and",
            "nad" to "and",
            "jsut" to "just",
            "wich" to "which",
            "waht" to "what",
            "taht" to "that",
            "wnat" to "want",
            "knwo" to "know",
            "konw" to "know",
            "tahn" to "than",
            "thier" to "their",
            "recieve" to "receive",
            "wierd" to "weird",
            "freind" to "friend",
            "becuase" to "because",
            "becasue" to "because",
            "beleive" to "believe",
            "definately" to "definitely",
            "seperate" to "separate",
            "untill" to "until",
            "hottor" to "horror",
            "hortor" to "horror",
            "horrot" to "horror"
        )
        private val KEY_COORDS = mapOf(
            'q' to Pair(0.0f, 0.0f), 'w' to Pair(1.0f, 0.0f), 'e' to Pair(2.0f, 0.0f), 'r' to Pair(3.0f, 0.0f), 't' to Pair(4.0f, 0.0f),
            'y' to Pair(5.0f, 0.0f), 'u' to Pair(6.0f, 0.0f), 'i' to Pair(7.0f, 0.0f), 'o' to Pair(8.0f, 0.0f), 'p' to Pair(9.0f, 0.0f),
            'a' to Pair(0.5f, 1.0f), 's' to Pair(1.5f, 1.0f), 'd' to Pair(2.5f, 1.0f), 'f' to Pair(3.5f, 1.0f), 'g' to Pair(4.5f, 1.0f),
            'h' to Pair(5.5f, 1.0f), 'j' to Pair(6.5f, 1.0f), 'k' to Pair(7.5f, 1.0f), 'l' to Pair(8.5f, 1.0f),
            'z' to Pair(1.0f, 2.0f), 'x' to Pair(2.0f, 2.0f), 'c' to Pair(3.0f, 2.0f), 'v' to Pair(4.0f, 2.0f),
            'b' to Pair(5.0f, 2.0f), 'n' to Pair(6.0f, 2.0f), 'm' to Pair(7.0f, 2.0f)
        )
        private const val NEAR_KEY_DISTANCE = 1.85f
        private const val EXTENDED_NEAR_KEY_DISTANCE = 2.85f
        private val COMMON_AUTOCORRECT_WORDS = listOf(
            "the",
            "of",
            "and",
            "to",
            "in",
            "is",
            "you",
            "that",
            "it",
            "he",
            "was",
            "for",
            "on",
            "are",
            "with",
            "as",
            "i",
            "his",
            "they",
            "be",
            "at",
            "one",
            "have",
            "this",
            "from",
            "or",
            "had",
            "by",
            "but",
            "some",
            "what",
            "there",
            "we",
            "can",
            "out",
            "other",
            "were",
            "all",
            "your",
            "when",
            "up",
            "use",
            "word",
            "how",
            "said",
            "an",
            "each",
            "she",
            "which",
            "do",
            "their",
            "time",
            "if",
            "will",
            "way",
            "about",
            "many",
            "then",
            "them",
            "would",
            "write",
            "like",
            "so",
            "these",
            "her",
            "long",
            "make",
            "thing",
            "see",
            "him",
            "two",
            "has",
            "look",
            "more",
            "day",
            "could",
            "go",
            "come",
            "did",
            "doing",
            "my",
            "sound",
            "no",
            "most",
            "number",
            "who",
            "over",
            "know",
            "water",
            "than",
            "call",
            "first",
            "people",
            "may",
            "down",
            "side",
            "forgo",
            "been",
            "now",
            "find",
            "any",
            "new",
            "work",
            "part",
            "take",
            "get",
            "place",
            "made",
            "live",
            "where",
            "after",
            "back",
            "little",
            "only",
            "round",
            "man",
            "year",
            "came",
            "show",
            "every",
            "good",
            "goth",
            "me",
            "give",
            "our",
            "under",
            "name",
            "very",
            "through",
            "just",
            "form",
            "much",
            "great",
            "think",
            "say",
            "help",
            "before",
            "turn",
            "cause",
            "same",
            "mean",
            "move",
            "right",
            "old",
            "too",
            "does",
            "tell",
            "sentence",
            "set",
            "want",
            "well",
            "also",
            "play",
            "small",
            "end",
            "put",
            "home",
            "read",
            "hand",
            "large",
            "spell",
            "add",
            "even",
            "here",
            "must",
            "big",
            "high",
            "such",
            "follow",
            "act",
            "why",
            "ask",
            "change",
            "went",
            "light",
            "kind",
            "off",
            "need",
            "house",
            "picture",
            "try",
            "us",
            "again",
            "point",
            "mother",
            "world",
            "near",
            "build",
            "self",
            "head",
            "stand",
            "page",
            "should",
            "found",
            "answer",
            "school",
            "study",
            "still",
            "learn",
            "cover",
            "food",
            "thought",
            "let",
            "keep",
            "eye",
            "never",
            "last",
            "door",
            "between",
            "hard",
            "start",
            "might",
            "story",
            "left",
            "late",
            "run",
            "dont",
            "while",
            "press",
            "close",
            "night",
            "real",
            "life",
            "few",
            "stop",
            "open",
            "seem",
            "together",
            "next",
            "begin",
            "got",
            "walk",
            "example",
            "often",
            "always",
            "music",
            "those",
            "both",
            "book",
            "letter",
            "care",
            "second",
            "group",
            "friend",
            "idea",
            "once",
            "base",
            "hear",
            "sure",
            "watch",
            "color",
            "face",
            "main",
            "enough",
            "list",
            "though",
            "feel",
            "talk",
            "soon",
            "body",
            "dog",
            "family",
            "leave",
            "song",
            "state",
            "black",
            "short",
            "question",
            "happen",
            "complete",
            "area",
            "problem",
            "piece",
            "told",
            "knew",
            "best",
            "hour",
            "better",
            "true",
            "remember",
            "step",
            "early",
            "hold",
            "reach",
            "fast",
            "listen",
            "table",
            "less",
            "morning",
            "simple",
            "love",
            "person",
            "money",
            "notice",
            "voice",
            "fall",
            "power",
            "fine",
            "machine",
            "note",
            "wait",
            "plan",
            "figure",
            "field",
            "correct",
            "done",
            "drive",
            "front",
            "week",
            "final",
            "quick",
            "sleep",
            "warm",
            "free",
            "minute",
            "strong",
            "special",
            "mind",
            "behind",
            "clear",
            "fact",
            "nothing",
            "course",
            "stay",
            "full",
            "blue",
            "yet",
            "busy",
            "test",
            "record",
            "common",
            "possible",
            "age",
            "dry",
            "wonder",
            "laugh",
            "ago",
            "check",
            "game",
            "yes",
            "cool",
            "miss",
            "bed",
            "bring",
            "sit",
            "perhaps",
            "fill",
            "phone",
            "keyboard",
            "message",
            "text",
            "settings",
            "input",
            "suggestion",
            "suggestions",
            "hello",
            "thanks",
            "thank",
            "yeah",
            "gonna",
            "because",
            "jump",
            "apple",
            "apply"
        )
    }

    private lateinit var keyboardView: KeyboardView
    /** IME root: switches between standard bottom keyboard and the landscape Side Dock. */
    private var sideDockHost: SideDockHostView? = null
    private var sideDockCompanion: SideDockCompanionView? = null
    private var sideDockCaptureGeneration = 0
    /** The mirror+keyboard wrapper inside [sideDockHost]. */
    private var inputWrapper: LinearLayout? = null
    private val touchModel = TouchModel()
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var accessibilityTone: ToneGenerator? = null
    private var keywordSoundPlayer: MediaPlayer? = null
    private var clipboardManager: ClipboardManager? = null
    /** Cache for clipboard store contents — avoids re-reading the up-to-120KB JSON from
     *  SharedPreferences on every field focus. Populated by [captureSystemClipboard] and
     *  consumed by [applyKeyboardPrefs], [refreshClipboardPanelFromLoaded]. Re-queried from
     *  the system clipboard only when captureSystemClipboard runs (i.e. once per field focus). */
    private var cachedClipboardItems: List<ClipboardStore.ClipItem> = emptyList()
    private var noteComposer: NoteComposerPopup? = null
    private var dictionaryComposer: DictionaryComposerPopup? = null
    private var clipToNoteConfirm: ClipToNoteConfirmCard? = null
    private var cursorLensPopup: PopupWindow? = null
    private var cursorLensTextView: TextView? = null
    private data class LastAutocorrect(
        val original: String,
        val replacement: String
    )

    private var mirrorInputView: TextView? = null
    private var lastSpaceTapMs = 0L
    private var lastAutocorrect: LastAutocorrect? = null
    private var suppressAutocorrectForWord: String? = null
    // --- InputConnection safety (see TAG_INPUT_SAFETY) ---
    // Shadow of the text immediately before the cursor, maintained from EvoKB's own
    // commits so the touch/keypress path never has to read the app synchronously.
    @Volatile private var inputContextBefore: String = ""
    // True only when the shadow is trusted (seeded for this field and not invalidated
    // by an external edit / cursor move). When false, smart behavior is skipped rather
    // than synchronously querying the app on the hot path.
    @Volatile private var inputContextValid: Boolean = false
    // Absolute cursor position EvoKB expects after its own edits, used to tell our edits
    // apart from external ones in onUpdateSelection. -1 until first seeded.
    private var predictedCursor: Int = -1
    // Circuit breaker: when a surrounding-text read is slow/fails, synchronous smart
    // reads are paused until this uptime so a slow app can't repeatedly stall typing.
    @Volatile private var icSlowUntilMs: Long = 0L
    @Volatile private var suggestionWords: List<String> = emptyList()
    @Volatile private var suggestionWordSet: Set<String> = emptySet()
    @Volatile private var suggestionUniBuckets: Map<String, List<String>> = emptyMap()
    @Volatile private var suggestionBuckets: Map<String, List<String>> = emptyMap()
    @Volatile private var suggestionTriBuckets: Map<String, List<String>> = emptyMap()
    @Volatile private var suggestionLengthBuckets: Map<Int, List<String>> = emptyMap()
    @Volatile private var commonAutocorrectRank: Map<String, Int> = COMMON_AUTOCORRECT_WORDS.withIndex().associate { it.value to it.index }
    @Volatile private var learnedUserWords: Map<String, Int> = emptyMap()
    @Volatile private var customDictionaryEntries: List<String> = emptyList()
    @Volatile private var userPhraseEntries: List<String> = emptyList()
    @Volatile private var userDictionaryEnabled: Boolean = true
    @Volatile private var suggestionCount: Int = KeyboardPrefs.DEFAULT_SUGGESTION_COUNT
    @Volatile private var personalLearningData: PersonalLearningEngine.LearningData = PersonalLearningEngine.LearningData()
    // Manual correction tracking (session-only, not persisted)
    private var pendingManualCorrectionFrom: String? = null
    private var pendingManualCorrectionMs = 0L
    private var isNextKeyFirstAfterSpaceCommit = false
    private var firstKeyAfterSpaceWasBackspace = false
    // Arrow-key double-tap timing for word-jump.
    private var lastArrowLeftMs = 0L
    private var lastArrowRightMs = 0L
    private var speechEngine: SpeechEngine? = null
    private var transcribing = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val suggestionRefreshRunnable = Runnable { refreshSuggestionBar() }
    // Re-reads the text-before-cursor shadow off the hot path (breaker-protected) after
    // an external edit / cursor move invalidated it.
    private val contextReseedRunnable = Runnable { reseedInputContext() }
    // Suggestion/spell/autocorrect computation (suggestionsFor + splitRunTogetherWords)
    // is heavy and was running on the UI thread per keystroke, stalling typing — badly
    // in fields with slow InputConnection IPC like Telegram. Compute it on a single
    // worker thread and post results back. A monotonic request id (touched only on the
    // main thread) drops stale results so out-of-order completions can't flicker.
    private val suggestionExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val suggestionExecutorClosed = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var suggestionRequestSeq = 0L
    private var suggestionViewActive = false
    private var lastSuggestionPrefix: String? = null
    private var lastSuggestionReusable = false
    private var lastSuggestionResult: List<String> = emptyList()
    private var lastProofreadSuggestions: Map<String, ProofreadSuggestion> = emptyMap()
    private val proofreadSuggestionBridge by lazy {
        val commonWords = assets.open("common_english_words.txt").bufferedReader().useLines { it.toList() }
        val broadWords = assets.open("english_suggestions.txt").bufferedReader().useLines { it.toList() }
        val lexicon = rankedProofreadWords(COMMON_AUTOCORRECT_WORDS, commonWords, broadWords)
        ProofreadSuggestionBridge(ProofreadEngine(RavenRuleRegistry.create(includeFallbackSpelling = false),
            stripSpellChecker(lexicon)))
    }
    // Empty trie: only the core's curated typo table can produce an edit. Same tokenizer,
    // casing, host protections and cursor-relative bridge, independent of assets and grammar rules.
    private val exactTypoBridge by lazy {
        ProofreadSuggestionBridge(ProofreadEngine(emptyList(), stripSpellChecker(emptyList())))
    }

    private fun stripSpellChecker(words: List<String>) = LexiconSpellChecker(words,
        maxSuggestions = KeyboardPrefs.MAX_SUGGESTION_COUNT,
        suppressSpelling = { word, exact ->
            customDictionaryEntries.any { it.equals(word, ignoreCase = true) } ||
                userPhraseEntries.any { it.equals(word, ignoreCase = true) } ||
                if (exact == null) UserWordLearningEngine.isTrusted(learnedUserWords, word)
                else isPersonallyRejected(word, exact)
        })
    // Current selection range, tracked from onUpdateSelection so backspace can act
    // on a selected range without an extra (slow, in Termux) text read.
    private var selectionStart = 0
    private var selectionEnd = 0
    // Double-tap timing for the "delete whole selection" gesture when the
    // double-tap-delete-word setting is off (single presses route only to onKey).
    private var lastSelectionBackspaceMs = 0L
    @Volatile private var cachesWarmStarted = false
    @Volatile private var cachesWarmComplete = false
    private val keyboardPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KeyboardPrefs.ADAPTIVE || key == KeyboardPrefs.RESET_GENERATION || key == null) {
            learnedUserWords = KeyboardPrefs.getLearnedUserWords(this)
            personalLearningData = KeyboardPrefs.getPersonalLearning(this)
            pendingManualCorrectionFrom = null
            suppressAutocorrectForWord = null
            lastAutocorrect = null
            clearSuggestionSession()
            if (suggestionViewActive) refreshSuggestionBarSoon()
        }
        applyKeyboardPrefs()
    }
    private val clipboardChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        // Capture clipboard changes in real time while the keyboard is active so the
        // clipboard panel and toolbar preview update immediately when the user copies.
        // Skipped automatically inside captureSystemClipboard() when in a password field.
        captureSystemClipboard()
        if (::keyboardView.isInitialized) refreshClipboardPanel()
    }

    override fun onCreate() {
        @Suppress("DEPRECATION")
        enableHardwareAcceleration()
        super.onCreate()
        AccessibilityContextStore.onChanged = {
            mainHandler.post { updateSideDockContextText() }
        }
        CalibrationStore.load(this, touchModel)
        vibrator = resolveVibrator()
        audioManager = getSystemService(AUDIO_SERVICE) as? AudioManager
        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        KeyboardPrefs.registerChangeListener(this, keyboardPrefsListener)
        learnedUserWords = KeyboardPrefs.getLearnedUserWords(this)
        customDictionaryEntries = KeyboardPrefs.getCustomDictionaryEntries(this)
        userPhraseEntries = UserPhraseStore.getEntries(this)
        userDictionaryEnabled = UserPhraseStore.isEnabled(this)
        suggestionCount = KeyboardPrefs.getSuggestionCount(this)
        personalLearningData = KeyboardPrefs.getPersonalLearning(this)
        warmCachesOnce()
        runStartupMaintenance()
    }

    /**
     * Once-per-process upkeep that keeps learned data stores from growing without
     * bound over weeks of use: decay idle dictionary words and drop expired clips.
     * Off the main thread (prefs/file I/O); refreshes the in-memory learned-word
     * map afterwards so the decay takes effect this session.
     */
    private fun runStartupMaintenance() {
        Thread {
            runCatching { ClipboardStore.pruneExpired(this) }
        }.start()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Android is signalling memory pressure — drop every rebuildable cache so we
        // hand back heap instead of risking an OOM on the next keyboard appearance.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) MemoryMonitor.dropAllCaches()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        MemoryMonitor.dropAllCaches()
    }

    override fun onDestroy() {
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = false
        AccessibilityContextStore.onChanged = null
        dismissComposers()
        hideCursorLensPopup()
        speechEngine?.cancel()
        speechEngine = null
        accessibilityTone?.release()
        accessibilityTone = null
        keywordSoundPlayer?.release()
        keywordSoundPlayer = null
        KeyboardPrefs.unregisterChangeListener(this, keyboardPrefsListener)
        runCatching {
            clipboardManager?.removePrimaryClipChangedListener(clipboardChangedListener)
        }
        mainHandler.removeCallbacks(suggestionRefreshRunnable)
        suggestionExecutorClosed.set(true)
        suggestionExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = false
        keyboardView = KeyboardView(this).apply {
            speechProcessing = transcribing
            keyListener = this@DriftKeyIME
            toolbarListener = this@DriftKeyIME
            cursorControlListener = this@DriftKeyIME
            touchModel = this@DriftKeyIME.touchModel
            keyboardHeightDp = KeyboardPrefs.getHeightDp(this@DriftKeyIME)
            landscapeFullScreen = KeyboardPrefs.isLandscapeFullScreen(this@DriftKeyIME)
            shiftTapAction = KeyboardPrefs.getShiftTapAction(this@DriftKeyIME)
            shiftDoubleTapAction = KeyboardPrefs.getShiftDoubleTapAction(this@DriftKeyIME)
            shiftHoldAction = KeyboardPrefs.getShiftHoldAction(this@DriftKeyIME)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(this@DriftKeyIME)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(this@DriftKeyIME)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(this@DriftKeyIME)
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(this@DriftKeyIME)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(this@DriftKeyIME)
            holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(this@DriftKeyIME)
            customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this@DriftKeyIME)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(this@DriftKeyIME)
            showArrowRow = KeyboardPrefs.isArrowRowEnabled(this@DriftKeyIME)
            showToolbar = KeyboardPrefs.isActionBarEnabled(this@DriftKeyIME)
            showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(this@DriftKeyIME)
            showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(this@DriftKeyIME)
            terminalCtrlKeyEnabled = KeyboardPrefs.isTerminalCtrlKeyEnabled(this@DriftKeyIME)
            terminalSymbolsKeyEnabled = KeyboardPrefs.isTerminalSymbolsKeyEnabled(this@DriftKeyIME)
            terminalCommands = KeyboardPrefs.getTerminalCommands(this@DriftKeyIME)
            showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(this@DriftKeyIME)
            scrollingText = KeyboardPrefs.getScrollingTextRowText(this@DriftKeyIME)
            scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(this@DriftKeyIME)
            scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(this@DriftKeyIME).toFloat()
            scrollingTextColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(this@DriftKeyIME))
            scrollingTextBackgroundColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(this@DriftKeyIME))
            scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(this@DriftKeyIME)
            scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(this@DriftKeyIME)
            emojiFavorites = KeyboardPrefs.getEmojiFavorites(this@DriftKeyIME)
            layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(this@DriftKeyIME)
            actionBarPages = KeyboardPrefs.getActionBarPages(this@DriftKeyIME)
            clipboardButtonPreviewEnabled = KeyboardPrefs.isActionBarClipboardPreviewEnabled(this@DriftKeyIME)
            latestClipboardPreview = ClipboardStore.load(this@DriftKeyIME).firstOrNull()?.text.orEmpty()
            symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(this@DriftKeyIME) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(this@DriftKeyIME)
            removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(this@DriftKeyIME)

            scrollableSymbolsOrientation = KeyboardPrefs.getScrollableSymbolsOrientation(this@DriftKeyIME)
            panelAnimation = KeyboardPrefs.getPanelAnimation(this@DriftKeyIME)
            scrollableSymbolsAllSymbols = KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(this@DriftKeyIME)
            holdDeleteEnabled = KeyboardPrefs.isHoldDeleteEnabled(this@DriftKeyIME)
            longPressDelayMs = KeyboardPrefs.getLongPressDelayMs(this@DriftKeyIME).toLong()
            writerCommitDelayMs = KeyboardPrefs.getWriterCommitDelayMs(this@DriftKeyIME).toLong()
            enterLongPressBehavior = KeyboardPrefs.getEnterLongPressBehavior(this@DriftKeyIME)
            keyboardTheme = KeyboardThemeStore.load(this@DriftKeyIME)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(this@DriftKeyIME)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(this@DriftKeyIME)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(this@DriftKeyIME)
            settingsSpacebarHoldEnabled = KeyboardPrefs.isSpacebarSettingsHoldEnabled(this@DriftKeyIME)
            spacebarHintIconsEnabled = KeyboardPrefs.isSpacebarHintIconsEnabled(this@DriftKeyIME)
            symbolKeyEmojiLongPressEnabled = KeyboardPrefs.isSymbolKeyEmojiLongPressEnabled(this@DriftKeyIME)
            speechToTextSpacebarSectionEnabled = KeyboardPrefs.isSpeechToTextEnabled(this@DriftKeyIME) &&
                KeyboardPrefs.isSpacebarMicSectionEnabled(this@DriftKeyIME) &&
                !isPasswordInput()
            doubleSpacePeriod = KeyboardPrefs.isDoubleSpacePeriodEnabled(this@DriftKeyIME)
            webPanelPeriodHoldEnabled = KeyboardPrefs.isWebPanelPeriodHoldEnabled(this@DriftKeyIME)
            cursorLensEnabled = KeyboardPrefs.isCursorLensEnabled(this@DriftKeyIME)
            cursorLensTextSizeSp = KeyboardPrefs.getCursorLensTextSizeSp(this@DriftKeyIME)
            cursorLensTopOffsetDp = KeyboardPrefs.getCursorLensTopOffsetDp(this@DriftKeyIME)
            cursorDragStepDp = KeyboardPrefs.getCursorDragStepDp(this@DriftKeyIME)
            magnetKeysEnabled = KeyboardPrefs.isMagnetKeysEnabled(this@DriftKeyIME)
            magnetStrength = KeyboardPrefs.getMagnetStrength(this@DriftKeyIME)
            debugMode = DebugPrefs.isDebugMode(this@DriftKeyIME)
            showDebugOverlay = DebugPrefs.isCalibrationOverlayEnabled(this@DriftKeyIME)
            showTouchDots = DebugPrefs.areTouchesShown(this@DriftKeyIME)
            interactionLogEnabled = DebugPrefs.isInteractionLogEnabled(this@DriftKeyIME)
            rgbEffectSpeed = KeyboardPrefs.getRgbEffectSpeed(this@DriftKeyIME)
            effectFrameDelayMs = KeyboardPrefs.effectAnimationFrameDelayMs(this@DriftKeyIME)
            suggestionBarEnabled = KeyboardPrefs.isSuggestionBarEnabled(this@DriftKeyIME)
            suggestionBarAlwaysShown = true
            suggestions = emptyList()
            gestureTypingEnabled = KeyboardPrefs.isGestureTypingEnabled(this@DriftKeyIME)
            boardSymbolGesturesEnabled = KeyboardPrefs.areBoardSymbolGesturesEnabled(this@DriftKeyIME)
            gestureTrailEnabled = KeyboardPrefs.isGestureTrailEnabled(this@DriftKeyIME)
            fireTrail = KeyboardPrefs.fireTrail(this@DriftKeyIME)
            glitchTrail = KeyboardPrefs.glitchTrail(this@DriftKeyIME)
            penumbraTrail = KeyboardPrefs.penumbraTrail(this@DriftKeyIME)
            gestureTrailColor = KeyboardPrefs.getGestureTrailColor(this@DriftKeyIME)
            gestureTrailSizeDp = KeyboardPrefs.getGestureTrailSizeDp(this@DriftKeyIME)
            gestureTrailOpacity = KeyboardPrefs.getGestureTrailOpacity(this@DriftKeyIME)
            onGestureCapture = { capture -> handleGestureCapture(capture) }
            setBottomSafeInsetPx(navigationBarHeightPx())
            setOnApplyWindowInsetsListener { _, insets ->
                setBottomSafeInsetPx(resolveBottomSystemInsetPx(insets))
                insets
            }
        }
        keyboardView.requestApplyInsets()
        val initialTheme = KeyboardThemeStore.load(this)
        applyNavigationBarTheme(initialTheme)
        mirrorInputView = TextView(this).apply {
            textSize = 15f
            hint = "Mirror input…"
            gravity = Gravity.CENTER_VERTICAL
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.START
            setPadding(dp(14), dp(8), dp(14), dp(8))
            applyMirrorInputTheme(initialTheme)
        }
        val wrapper: LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            addView(mirrorInputView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(8)
                rightMargin = dp(8)
                topMargin = dp(6)
                bottomMargin = dp(6)
            })
            addView(com.tmwrath.evokb.keyboard.VideoHost(this@DriftKeyIME).apply {
                addView(keyboardView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        updateMirrorInputVisibility()
        updateMirrorInputField()
        inputWrapper = wrapper
        val companion = SideDockCompanionView(this).apply {
            visibility = View.GONE
        }
        sideDockCompanion = companion
        val host = SideDockHostView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            addView(wrapper, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(companion, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        // The touchable region must track the panel: refresh window insets whenever the
        // wrapper's laid-out rect changes (dock enter/leave, width change, fold, rotate).
        wrapper.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (l != oldL || t != oldT || r != oldR || b != oldB) {
                window?.window?.decorView?.requestApplyInsets()
            }
        }
        sideDockHost = host
        updateSideDockState()
        return host
    }

    /**
     * Never use the legacy fullscreen "extract mode". By default InputMethodService
     * returns true in landscape, which overlays an ExtractEditText on the host app and
     * round-trips text through getExtractedText/setExtractedText + selection callbacks.
     * Apps with heavily customized editors (e.g. Telegram's EditTextCaption with length
     * filters and multiline/caption logic) become unstable or crash under that sync.
     * Gboard and the AOSP keyboard both disable it for the same reason; we edit the real
     * field directly via the InputConnection instead. (BUG-005)
     */
    override fun onEvaluateFullscreenMode(): Boolean = false

    // ---- Landscape Side Dock (Experimental) ----------------------------------------
    //
    // Android has no official side-IME API. The dock keeps the normal bottom-attached,
    // full-width IME window and makes the input view a full-height transparent host
    // (SideDockHostView) whose only child — the mirror+keyboard wrapper — is laid out
    // as a tall panel on one screen edge. onComputeInsets() then reports:
    //   * contentTopInsets = visibleTopInsets = window height → the app is NOT
    //     vertically resized/panned (no vertical occlusion is reported), and
    //   * touchableInsets = TOUCHABLE_INSETS_REGION with the panel rect → touches
    //     outside the panel pass through to the app underneath.
    // Both behaviors are the same public-API pattern floating keyboards use; they may
    // vary by app/OEM, so the dock is Experimental with layered fallbacks: an
    // always-visible collapse control on the panel (persists Standard mode), plus
    // automatic reversion to the standard keyboard in portrait, in too-small windows,
    // and while TalkBack touch exploration is active.

    /** Current window size, fold/rotation aware: WindowMetrics on API 30+, display
     *  metrics as the legacy fallback. Never hardcodes a resolution. */
    private fun currentWindowSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    /**
     * The landscape mode that should actually be applied right now: the saved preference
     * downgraded to Standard whenever the dock would be unsafe or unusable.
     */
    private fun effectiveLandscapeMode(): Int {
        val preferred = KeyboardPrefs.getLandscapeKeyboardMode(this)
        if (preferred == KeyboardPrefs.LANDSCAPE_MODE_STANDARD) return preferred
        val (w, h) = currentWindowSize()
        if (w <= h) return KeyboardPrefs.LANDSCAPE_MODE_STANDARD // portrait
        val density = resources.displayMetrics.density
        val panelW = w * KeyboardPrefs.getSideDockWidthPct(this) / 100f
        val panelTooSmall = panelW < 220f * density
        val appSideTooSmall = (w - panelW) < 160f * density
        val tooShort = h < 240f * density
        if (panelTooSmall || appSideTooSmall || tooShort) return KeyboardPrefs.LANDSCAPE_MODE_STANDARD
        // TalkBack touch exploration over a mostly-transparent full-height IME window is
        // unvalidated; keep those users on the standard keyboard.
        val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if (am != null && am.isEnabled && am.isTouchExplorationEnabled) {
            return KeyboardPrefs.LANDSCAPE_MODE_STANDARD
        }
        return preferred
    }

    /** Re-evaluates and applies the dock state to the host container and keyboard view. */
    private fun updateSideDockState() {
        val host = sideDockHost ?: return
        if (!::keyboardView.isInitialized) return
        val mode = effectiveLandscapeMode()
        host.dockWidthFraction = KeyboardPrefs.getSideDockWidthPct(this) / 100f
        host.dockMode = when (mode) {
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT -> SideDockHostView.DOCK_RIGHT
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT -> SideDockHostView.DOCK_LEFT
            else -> SideDockHostView.DOCK_NONE
        }
        keyboardView.sideDockActive = host.dockActive

        // Let KeyboardView consume the full remaining panel height in dock mode. In
        // standard mode restore the historical wrap-content measurement exactly.
        val videoHost = keyboardView.parent as? com.tmwrath.evokb.keyboard.VideoHost
        (videoHost?.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
            params.height = if (host.dockActive) 0 else LinearLayout.LayoutParams.WRAP_CONTENT
            params.weight = if (host.dockActive) 1f else 0f
            videoHost.layoutParams = params
        }
        updateMirrorInputVisibility()
        updateSideDockCompanionIdentity()
        updateMirrorInputField()
        host.requestLayout()
        window?.window?.decorView?.requestApplyInsets()
    }

    private fun updateSideDockCompanionIdentity() {
        val companion = sideDockCompanion ?: return
        val active = sideDockHost?.dockActive == true
        companion.visibility = if (active) View.VISIBLE else View.GONE
        if (!active) return

        val theme = KeyboardThemeStore.load(this)
        val style = theme.globalKeyStyle
        val surface = theme.keyboardBackgroundColor ?: Color.parseColor("#FF121317")
        val card = style.fillColor ?: Color.parseColor("#FF1D1F25")
        val text = style.textColor ?: Color.WHITE
        val accent = style.borderColor ?: Color.parseColor("#FF8BE9C4")
        companion.applyColors(surface, card, text, accent)

        if (isPasswordInput()) {
            AccessibilityContextStore.setExpectedPackage(null)
            companion.setApp(null, "Protected field")
            companion.setAppContextText("")
            companion.setMirrorText("", protected = true)
            return
        }
        val packageName = currentInputEditorInfo?.packageName
        AccessibilityContextStore.setExpectedPackage(packageName)
        val appInfo = packageName?.let { runCatching { packageManager.getApplicationInfo(it, 0) }.getOrNull() }
        val label = appInfo?.let { runCatching { packageManager.getApplicationLabel(it) }.getOrNull() }
        val icon = appInfo?.let { runCatching { packageManager.getApplicationIcon(it) }.getOrNull() }
        companion.setApp(icon, label ?: packageName ?: "Current app")
        updateSideDockContextText()
    }

    private fun updateSideDockContextText() {
        val companion = sideDockCompanion ?: return
        val packageName = currentInputEditorInfo?.packageName
        if (sideDockHost?.dockActive != true || isPasswordInput() || packageName.isNullOrBlank()) {
            companion.setAppContextText("")
            return
        }
        companion.setAppContextText(AccessibilityContextStore.textFor(packageName))
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // The IME window is rebuilt on rotation; a composer still holding the old anchor
        // token would leak or throw BadTokenException.
        dismissComposers()
        sideDockCaptureGeneration++
        sideDockHost?.alpha = 1f
        updateSideDockState()
        currentInputEditorInfo?.packageName?.let {
            AccessibilityContextStore.setExpectedPackage(it)
            EvoKbContextAccessibilityService.requestTextContext(it)
        }
        mainHandler.postDelayed({ updateSideDockContextText() }, 100L)
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val host = sideDockHost ?: return
        if (!host.dockActive) return
        val wrapper = inputWrapper ?: return
        val decor = window?.window?.decorView ?: return
        val decorH = decor.height
        if (decorH <= 0 || !wrapper.isLaidOut || wrapper.width <= 0 || wrapper.height <= 0) {
            // Not laid out yet — keep the framework's conservative defaults rather than
            // publishing an empty/stale touchable region.
            return
        }
        val loc = IntArray(2)
        wrapper.getLocationInWindow(loc)
        val left = loc[0].coerceAtLeast(0)
        val top = loc[1].coerceAtLeast(0)
        val right = (loc[0] + wrapper.width).coerceAtMost(decor.width)
        val bottom = (loc[1] + wrapper.height).coerceAtMost(decorH)
        if (right <= left || bottom <= top) return
        // Side Dock now owns both halves of the IME surface: the keyboard panel and the
        // companion mirror editor. Keep the host app from receiving ambiguous touches
        // through either surface while still reporting no vertical resize.
        outInsets.contentTopInsets = decorH
        outInsets.visibleTopInsets = decorH
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(0, 0, decor.width, decorH)
    }

    override fun onSideDockCollapse() {
        // Persist Standard so the user can never be trapped in the dock; re-enable
        // lives in Settings → Layout → Landscape keyboard mode.
        KeyboardPrefs.setLandscapeKeyboardMode(this, KeyboardPrefs.LANDSCAPE_MODE_STANDARD)
        updateSideDockState()
    }

    override fun onSideDockMoveSide() {
        val flipped = when (KeyboardPrefs.getLandscapeKeyboardMode(this)) {
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT -> KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT -> KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT
            else -> return
        }
        KeyboardPrefs.setLandscapeKeyboardMode(this, flipped)
        updateSideDockState()
    }

    private fun refreshSideDockTextContext(info: EditorInfo?) {
        val host = sideDockHost ?: return
        val packageName = info?.packageName
        host.alpha = 1f
        sideDockCaptureGeneration++
        if (!host.dockActive || packageName.isNullOrBlank() || isPasswordInput()) {
            sideDockCompanion?.setAppContextText("")
            return
        }
        AccessibilityContextStore.setExpectedPackage(packageName)
        EvoKbContextAccessibilityService.requestTextContext(packageName)
        mainHandler.postDelayed({ updateSideDockContextText() }, 80L)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        if (::keyboardView.isInitialized) keyboardView.cancelPanelMotion()
        super.onStartInputView(info, restarting)
        if (cachesWarmComplete && KeyboardPrefs.adaptiveLearning(this) &&
            lastCleanDay != UserWordLearningEngine.dayOf(System.currentTimeMillis())) Thread { cleanLearning() }.start()
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = true
        if (!restarting && ::keyboardView.isInitialized) {
            keyboardView.clearTrailEffects()
            keyboardView.dismissEmojiSearch()
        }
        clearSuggestionSession()
        suggestionViewActive = true
        selectionStart = info?.initialSelStart ?: -1
        selectionEnd = info?.initialSelEnd ?: -1
        AccessibilityContextStore.setExpectedPackage(
            info?.packageName?.takeUnless { isPasswordInput() }
        )
        speechEngine?.cancel()
        // New editor: drop the typing-context shadow and reseed it off the hot path.
        resetInputContext()
        if (isPasswordInput()) {
            speechEngine?.cancel()
            if (::keyboardView.isInitialized) keyboardView.speechListening = false
        }
        // Proactive memory defense: if the heap is near the ceiling, shed in-memory
        // caches before we load anything new, and skip non-essential work this focus.
        // applyKeyboardPrefs() always runs — the keyboard must still render correctly.
        val pressure = MemoryMonitor.pressure()
        if (pressure == MemoryMonitor.Pressure.CRITICAL) MemoryMonitor.freeMemoryIfNeeded()
        // Reload clipboard but NOT calibration — calibration is loaded once on IME create
        // and reloaded explicitly after calibration completes, not on every field focus (BUG: OOM)
        if (pressure != MemoryMonitor.Pressure.CRITICAL) captureSystemClipboard()
        if (::keyboardView.isInitialized) {
            // KeyboardThemeStore.load() is already called inside applyKeyboardPrefs(), so don't
            // duplicate the theme file I/O + JSON parse here.
            applyKeyboardPrefs()
            keyboardView.uriOrientedEditor = isUriOrientedField()
            updateSideDockState()
            refreshSideDockTextContext(info)
            refreshClipboardPanelFromLoaded()
            updateNumberPadForField(restarting)
        }
        if (pressure != MemoryMonitor.Pressure.CRITICAL) warmCachesOnce()
        // Seed the shadow once the editor has settled (breaker-protected, smart fields only).
        if (smartTypingField()) mainHandler.post(contextReseedRunnable)
    }

    /** Identity of the last field we auto-evaluated, so a true restart of the *same*
     *  field doesn't snap a manual layer choice back, while every genuinely new field
     *  is re-evaluated. We key off field identity rather than the framework's
     *  `restarting` flag, which many apps set even on the first focus. */
    private var lastNumberPadFieldKey: String? = null

    /**
     * Auto-open rule for the Number Pad: when a genuinely new field starts, switch to
     * the pad for numeric/phone fields (if the setting is on) and back to letters for
     * text fields. A re-start of the same field is ignored so a manual layer choice is
     * not snapped back while the user is still typing.
     */
    private fun updateNumberPadForField(@Suppress("UNUSED_PARAMETER") restarting: Boolean) {
        val info = currentInputEditorInfo
        val fieldKey = info?.let { "${it.packageName}|${it.fieldId}|${it.inputType}" }
        val sameField = fieldKey != null && fieldKey == lastNumberPadFieldKey
        lastNumberPadFieldKey = fieldKey
        if (sameField) return
        val autoOpen = KeyboardPrefs.isNumberPadAutoOpenEnabled(this)
        // Posted so it runs after applyKeyboardPrefs() has pushed numberPadStyle and
        // the rest of the per-field config onto the keyboard view.
        keyboardView.post {
            if (!::keyboardView.isInitialized) return@post
            if (autoOpen && isNumericField()) {
                keyboardView.enterNumberPadMode()
            } else {
                keyboardView.exitNumberPadMode()
            }
        }
    }

    /**
     * True for URL/URI-style fields. Contextual metadata only — unlike the number pad, the
     * Web Panel must never open by itself for these fields; it opens solely from a period
     * long press, and only when the user turned that hold on (see WebPanelPolicy).
     */
    private fun isUriOrientedField(): Boolean {
        val inputType = currentInputEditorInfo?.inputType ?: return false
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT -> true
            else -> false
        }
    }

    /** True for fields that expect numbers: number, phone, and date/time pickers. */
    private fun isNumericField(): Boolean {
        val inputType = currentInputEditorInfo?.inputType ?: return false
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME -> true
            else -> false
        }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selectionStart = newSelStart
        selectionEnd = newSelEnd
        // Keep the typing-context shadow honest. If the cursor landed exactly where our
        // own last edit predicted, trust the shadow; any other move (manual cursor
        // placement, external edit, selection) means it is stale, so drop it and reseed
        // off the hot path rather than ever reading the app on the touch thread.
        val collapsed = newSelStart == newSelEnd
        val matchesOurEdit = collapsed && predictedCursor >= 0 && newSelEnd == predictedCursor
        if (matchesOurEdit) {
            predictedCursor = newSelEnd
        } else {
            invalidateInputContext()
        }
        updateMirrorInputField()
        refreshSuggestionBarSoon()
    }

    private fun updateMirrorInputVisibility() {
        // Side Dock has its own large companion editor; never duplicate the compact
        // mirror above the keyboard there. Outside the dock preserve the user setting.
        mirrorInputView?.visibility = if (
            sideDockHost?.dockActive == true || !KeyboardPrefs.isMirrorInputFieldEnabled(this)
        ) View.GONE else View.VISIBLE
    }

    private fun TextView.applyMirrorInputTheme(theme: com.tmwrath.evokb.theme.KeyboardTheme) {
        val style = theme.globalKeyStyle
        val bg = style.fillColor ?: theme.keyboardBackgroundColor ?: Color.parseColor("#FF171717")
        val text = style.textColor ?: Color.WHITE
        val border = style.borderColor ?: Color.parseColor("#FF2F2F2F")
        setTextColor(text)
        setHintTextColor(text and 0x88FFFFFF.toInt())
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(bg)
            setStroke(dp(1), border)
        }
    }

    private fun applyNavigationBarTheme(theme: com.tmwrath.evokb.theme.KeyboardTheme) {
        val navColor = theme.keyboardBackgroundColor ?: Color.parseColor("#FF171717")
        val imeWindow = window?.window ?: return
        imeWindow.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        imeWindow.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            imeWindow.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            imeWindow.setDecorFitsSystemWindows(false)
            imeWindow.insetsController?.setSystemBarsAppearance(
                if (isLightColor(navColor)) WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0,
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            val decor = imeWindow.decorView
            val edgeToEdgeFlags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            val lightNavFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isLightColor(navColor)) {
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                0
            }
            val clearLightNavFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
            var systemUi = decor.systemUiVisibility or edgeToEdgeFlags
            systemUi = if (lightNavFlag != 0) {
                systemUi or lightNavFlag
            } else {
                systemUi and clearLightNavFlag.inv()
            }
            decor.systemUiVisibility = systemUi
        }
    }

    private fun isLightColor(color: Int): Boolean {
        val r = Color.red(color) / 255.0
        val g = Color.green(color) / 255.0
        val b = Color.blue(color) / 255.0
        val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luminance > 0.58
    }

    private fun updateMirrorInputField() {
        val dockMirrorActive = sideDockHost?.dockActive == true
        val compactMirrorActive = KeyboardPrefs.isMirrorInputFieldEnabled(this)
        // Keep synchronous InputConnection reads disabled unless one of the two mirror
        // surfaces is visible. Reads remain bounded for terminal/large-document safety.
        if (!dockMirrorActive && !compactMirrorActive) return
        if (isPasswordInput()) {
            mirrorInputView?.text = ""
            sideDockCompanion?.setMirrorText("", protected = true)
            return
        }
        if (!smartReadsAllowed()) return
        val text = runCatching {
            val ic = currentInputConnection ?: return
            val before = guardedTextBeforeCursor(ic, MIRROR_INPUT_BEFORE_CHARS).orEmpty()
            val after = ic.getTextAfterCursor(MIRROR_INPUT_AFTER_CHARS, 0)?.toString().orEmpty()
            before + after
        }.getOrDefault("")
        if (compactMirrorActive) mirrorInputView?.text = text
        if (dockMirrorActive) sideDockCompanion?.setMirrorText(text)
    }

    private fun applyKeyboardPrefs() {
        customDictionaryEntries = KeyboardPrefs.getCustomDictionaryEntries(this)
        userPhraseEntries = UserPhraseStore.getEntries(this)
        userDictionaryEnabled = UserPhraseStore.isEnabled(this)
        suggestionCount = KeyboardPrefs.getSuggestionCount(this)
        invalidateSuggestionCache()
        if (!::keyboardView.isInitialized) return
        keyboardView.suggestionMaxShown = suggestionCount
        keyboardView.post {
          // Collapse the 70+ property invalidations below into ONE deferred repaint
          // (one scene-cache bitmap alloc instead of a storm). See KeyboardView.batchInvalidates.
          keyboardView.batchInvalidates {
            val rowGapDp = KeyboardPrefs.getRowGapDp(this)
            keyboardView.keyboardHeightDp = KeyboardPrefs.getHeightDp(this)
            keyboardView.landscapeFullScreen = KeyboardPrefs.isLandscapeFullScreen(this)
            keyboardView.shiftTapAction = KeyboardPrefs.getShiftTapAction(this)
            keyboardView.shiftDoubleTapAction = KeyboardPrefs.getShiftDoubleTapAction(this)
            keyboardView.shiftHoldAction = KeyboardPrefs.getShiftHoldAction(this)
            keyboardView.keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(this)
            keyboardView.keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(this)
            keyboardView.keyRowGapDp = rowGapDp
            keyboardView.keyTouchExpansionDp = KeyboardPrefs.getKeyTouchExpansionDp(this)
            keyboardView.adaptiveTouchExpansionEnabled = KeyboardPrefs.isAdaptiveTouchExpansionEnabled(this)
            keyboardView.showNumberRow = KeyboardPrefs.isNumberRowEnabled(this)
            keyboardView.showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(this)
            keyboardView.holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(this)
            keyboardView.customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this)
            keyboardView.widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(this)
            keyboardView.numberPadStyle = KeyboardPrefs.getNumberPadStyle(this)
            keyboardView.showArrowRow = KeyboardPrefs.isArrowRowEnabled(this)
            keyboardView.showToolbar = KeyboardPrefs.isActionBarEnabled(this)
            keyboardView.showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(this)
            keyboardView.showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(this)
            keyboardView.terminalCtrlKeyEnabled = KeyboardPrefs.isTerminalCtrlKeyEnabled(this)
            keyboardView.terminalSymbolsKeyEnabled = KeyboardPrefs.isTerminalSymbolsKeyEnabled(this)
            keyboardView.terminalCommands = KeyboardPrefs.getTerminalCommands(this)
            keyboardView.showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(this)
            keyboardView.scrollingText = KeyboardPrefs.getScrollingTextRowText(this)
            keyboardView.scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(this)
            keyboardView.scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(this).toFloat()
            keyboardView.scrollingTextColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(this))
            keyboardView.scrollingTextBackgroundColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(this))
            keyboardView.scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(this)
            keyboardView.scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(this)
            keyboardView.emojiFavorites = KeyboardPrefs.getEmojiFavorites(this)
            keyboardView.layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(this)
            keyboardView.actionBarPages = KeyboardPrefs.getActionBarPages(this)
            keyboardView.clipboardButtonPreviewEnabled = KeyboardPrefs.isActionBarClipboardPreviewEnabled(this)
            keyboardView.latestClipboardPreview = cachedClipboardItems.firstOrNull()?.text.orEmpty()
            keyboardView.symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(this) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(this)
            keyboardView.removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(this)

            keyboardView.scrollableSymbolsOrientation = KeyboardPrefs.getScrollableSymbolsOrientation(this)
            keyboardView.panelAnimation = KeyboardPrefs.getPanelAnimation(this)
            keyboardView.scrollableSymbolsAllSymbols = KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(this)
            keyboardView.holdDeleteEnabled = KeyboardPrefs.isHoldDeleteEnabled(this)
            keyboardView.longPressDelayMs = KeyboardPrefs.getLongPressDelayMs(this).toLong()
            keyboardView.writerCommitDelayMs = KeyboardPrefs.getWriterCommitDelayMs(this).toLong()
            val activeTheme = KeyboardThemeStore.load(this)
            keyboardView.keyboardTheme = activeTheme
            applyNavigationBarTheme(activeTheme)
            mirrorInputView?.applyMirrorInputTheme(activeTheme)
            updateMirrorInputVisibility()
            keyboardView.spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(this)
            keyboardView.spacebarCustomText = KeyboardPrefs.getSpacebarText(this)
            keyboardView.spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(this)
            keyboardView.settingsSpacebarHoldEnabled = KeyboardPrefs.isSpacebarSettingsHoldEnabled(this)
            keyboardView.spacebarHintIconsEnabled = KeyboardPrefs.isSpacebarHintIconsEnabled(this)
            keyboardView.symbolKeyEmojiLongPressEnabled = KeyboardPrefs.isSymbolKeyEmojiLongPressEnabled(this)
            keyboardView.speechToTextSpacebarSectionEnabled = KeyboardPrefs.isSpeechToTextEnabled(this) &&
                KeyboardPrefs.isSpacebarMicSectionEnabled(this) &&
                !isPasswordInput()
            keyboardView.doubleSpacePeriod = KeyboardPrefs.isDoubleSpacePeriodEnabled(this)
            keyboardView.webPanelPeriodHoldEnabled = KeyboardPrefs.isWebPanelPeriodHoldEnabled(this)
            keyboardView.cursorLensEnabled = KeyboardPrefs.isCursorLensEnabled(this)
            keyboardView.cursorLensTextSizeSp = KeyboardPrefs.getCursorLensTextSizeSp(this)
            keyboardView.cursorLensTopOffsetDp = KeyboardPrefs.getCursorLensTopOffsetDp(this)
            keyboardView.cursorDragStepDp = KeyboardPrefs.getCursorDragStepDp(this)
            keyboardView.magnetKeysEnabled = KeyboardPrefs.isMagnetKeysEnabled(this)
            keyboardView.magnetStrength = KeyboardPrefs.getMagnetStrength(this)
            keyboardView.debugMode = DebugPrefs.isDebugMode(this)
            keyboardView.showDebugOverlay = DebugPrefs.isCalibrationOverlayEnabled(this)
            keyboardView.showTouchDots = DebugPrefs.areTouchesShown(this)
            keyboardView.interactionLogEnabled = DebugPrefs.isInteractionLogEnabled(this)
            keyboardView.interactionLoggingSuppressed = isPasswordInput()
            keyboardView.rgbEffectSpeed = KeyboardPrefs.getRgbEffectSpeed(this)
            keyboardView.effectFrameDelayMs = KeyboardPrefs.effectAnimationFrameDelayMs(this)
            keyboardView.gestureTypingEnabled = KeyboardPrefs.isGestureTypingEnabled(this)
            keyboardView.boardSymbolGesturesEnabled = KeyboardPrefs.areBoardSymbolGesturesEnabled(this)
            keyboardView.gestureTrailEnabled = KeyboardPrefs.isGestureTrailEnabled(this)
            keyboardView.fireTrail = KeyboardPrefs.fireTrail(this)
            keyboardView.glitchTrail = KeyboardPrefs.glitchTrail(this)
            keyboardView.penumbraTrail = KeyboardPrefs.penumbraTrail(this)
            keyboardView.gestureTrailColor = KeyboardPrefs.getGestureTrailColor(this)
            keyboardView.suggestionBarEnabled = KeyboardPrefs.isSuggestionBarEnabled(this)
            keyboardView.suggestionBarAlwaysShown = true
            refreshSuggestionBarSoon()
            keyboardView.gestureTrailSizeDp = KeyboardPrefs.getGestureTrailSizeDp(this)
            keyboardView.gestureTrailOpacity = KeyboardPrefs.getGestureTrailOpacity(this)
          }
            // Settings changes (mode/width) arrive through the prefs listener → here.
            updateSideDockState()
            keyboardView.forceLayout()
            keyboardView.requestLayout()
            keyboardView.invalidate()
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = true
        // Watch the clipboard for real-time updates only while the keyboard is visible.
        runCatching {
            clipboardManager?.addPrimaryClipChangedListener(clipboardChangedListener)
        }
        captureSystemClipboard()
        if (::keyboardView.isInitialized) refreshClipboardPanel()
    }

    override fun onWindowHidden() {
        if (::keyboardView.isInitialized) keyboardView.cancelPanelMotion()
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = false
        // Stop monitoring the clipboard when the keyboard is hidden — no background watching.
        runCatching {
            clipboardManager?.removePrimaryClipChangedListener(clipboardChangedListener)
        }
        // Tear down the floating composers so their windows aren't leaked.
        dismissComposers()
        super.onWindowHidden()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (::keyboardView.isInitialized) keyboardView.videoAllowed = false
        suggestionViewActive = false
        clearSuggestionSession()
        speechEngine?.cancel()
        hideCursorLensPopup()
        pendingManualCorrectionFrom = null
        suppressAutocorrectForWord = null
        lastAutocorrect = null
        resetInputContext()
        // Always return to the main letters page when the keyboard closes/hides.
        if (::keyboardView.isInitialized) {
            keyboardView.resetToLetters()
            keyboardView.cancelPanelMotion()
        }
        super.onFinishInputView(finishingInput)
    }

    private fun handleGestureCapture(capture: GestureTrainingCapture) {
        Thread {
            if (isPasswordInput()) return@Thread
            // 1) Geometric dictionary decoder is primary: it reliably reads common words
            // straight off the swept path (no training needed). The trained model's
            // confidence is noisy with few samples and was hijacking common swipes
            // (e.g. committing "enough" for a "you" swipe), so it no longer wins by default.
            SwipeDecoder.ensureLoaded(this)
            val dwells = capture.rawLetterVisits.map { it.dwellMs }
            val decoded = SwipeDecoder.decode(capture.rawLettersVisited, dwells, limit = 1).firstOrNull()
            if (decoded != null) {
                commitGestureWord(decoded, capture, train = false)
                return@Thread
            }
            // 2) Fall back to the trained personal model only when the dictionary decoder
            // has no answer (out-of-vocabulary or genuinely ambiguous paths).
            val top = GestureTrainingStore.predictFromCapture(this, capture, limit = 3).firstOrNull()
            if (top != null && top.confidence >= GESTURE_COMMIT_CONFIDENCE) {
                commitGestureWord(top.word, capture, train = true, predictedConfidence = top.confidence, sampleCount = top.sampleCount)
            }
        }.start()
    }

    private fun commitGestureWord(
        word: String,
        capture: GestureTrainingCapture,
        train: Boolean,
        predictedConfidence: Int = 0,
        sampleCount: Int = 0
    ) {
        if (!isInputViewShown) return
        val shouldAutoTrain = train &&
            KeyboardPrefs.isGestureAutoTrainEnabled(this) &&
            predictedConfidence >= GESTURE_AUTO_TRAIN_CONFIDENCE &&
            sampleCount >= GESTURE_AUTO_TRAIN_MIN_SAMPLES
        mainHandler.post {
            lastSpaceTapMs = 0L
            // While a floating composer is open the gesture word belongs to its draft,
            // not the host field (and is never auto-trained from there).
            noteComposer?.let { if (it.isShowing) { it.appendString("$word "); return@post } }
            dictionaryComposer?.let { if (it.isShowing) { it.appendString("$word "); return@post } }
            val committed = currentInputConnection?.commitText("$word ", 1) == true
            if (committed) onContextCommitted("$word ")
            if (committed && shouldAutoTrain) {
                Thread { GestureTrainingStore.saveSample(this, capture, word, markUsed = false) }.start()
            }
        }
    }

    private fun maybePlayAccessibilityKeywordSound(ic: InputConnection) {
        // Enter is on the touch path; only use the trusted shadow, never a blocking read.
        val beforeCursor = hotPathContext() ?: return
        KeywordSoundStore.matchRule(this, beforeCursor)?.let { playKeywordSound(it) }
    }

    private fun playKeywordSound(rule: KeywordSoundStore.Rule) {
        runCatching {
            keywordSoundPlayer?.release()
            keywordSoundPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@DriftKeyIME, Uri.parse(rule.uri))
                setOnPreparedListener { player -> player.start() }
                setOnCompletionListener { player ->
                    player.release()
                    if (keywordSoundPlayer === player) keywordSoundPlayer = null
                }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    if (keywordSoundPlayer === player) keywordSoundPlayer = null
                    true
                }
                prepareAsync()
            }
        }.onFailure {
            val tone = accessibilityTone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 70).also { accessibilityTone = it }
            tone.startTone(ToneGenerator.TONE_PROP_NACK, 140)
        }
    }

    override fun onEmojiSelected(emoji: String) {
        playKeyFeedback()
        noteComposer?.let { if (it.isShowing) { it.appendString(emoji); return } }
        dictionaryComposer?.let { if (it.isShowing) { it.appendString(emoji); return } }
        currentInputConnection?.commitText(emoji, 1)
        refreshSuggestionBarSoon()
    }

    override fun onKey(key: Char): Boolean {
        playKeyFeedback()
        return handleKey(key)
    }

    override fun onRepeatedKey(key: Char): Boolean = handleKey(key)

    /**
     * Word Case Cycle shift action: cycle the case of the word at the cursor
     * (lowercase → Capitalized → UPPERCASE → lowercase). Invoked by KeyboardView when the
     * user's chosen shift action is "word_case_cycle".
     */
    override fun onCycleWordCase(): Boolean {
        val ic = currentInputConnection ?: return false
        if (!smartTypingField()) return false
        val ctx = hotPathContext() ?: return false
        if (ctx.isEmpty() || ctx.lastOrNull()?.isLetter() != true) return false

        // Find the word ending at the cursor.
        var wordStart = ctx.length
        while (wordStart > 0 && ctx[wordStart - 1].isLetter()) wordStart--
        val word = ctx.substring(wordStart)
        if (word.isEmpty()) return false

        val cycled = when {
            word.all { it.isUpperCase() } -> word.lowercase()
            word.first().isUpperCase() -> word.uppercase()
            else -> word.replaceFirstChar { it.uppercaseChar() }
        }
        ic.deleteSurroundingText(word.length, 0)
        ic.commitText(cycled, 1)
        inputContextBefore = ctx.substring(0, wordStart) + cycled
        refreshSuggestionBarSoon()
        return true
    }

    private fun handleKey(key: Char): Boolean {
        noteComposer?.let { if (it.isShowing) return handleComposerKey(it, key) }
        dictionaryComposer?.let { if (it.isShowing) return handleDictionaryComposerKey(it, key) }
        val ic = currentInputConnection ?: return false
        return when (key) {
            KeyboardView.KEY_BACKSPACE -> handleBackspaceKey(ic)
            KeyboardView.KEY_ENTER -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                lastSpaceTapMs = 0L
                maybePlayAccessibilityKeywordSound(ic)
                when (KeyboardPrefs.getEnterPressBehavior(this)) {
                    KeyboardPrefs.ENTER_LONG_PRESS_NEWLINE -> ic.commitText("\n", 1).also { onContextCommitted("\n"); refreshSuggestionBarSoon(); updateMirrorInputField() }
                    KeyboardPrefs.ENTER_LONG_PRESS_OFF -> true
                    else -> performSendAction(ic)
                }
            }
            KeyboardView.KEY_NEWLINE -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                lastSpaceTapMs = 0L
                maybePlayAccessibilityKeywordSound(ic)
                ic.commitText("\n", 1).also { onContextCommitted("\n"); refreshSuggestionBarSoon(); updateMirrorInputField() }
            }
            KeyboardView.KEY_INDENT -> handleIndent(ic)
            KeyboardView.KEY_SYM -> true /* symbol layer handled visually in KeyboardView */
            KeyboardView.KEY_ARROW_LEFT -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                val now = SystemClock.uptimeMillis()
                if (KeyboardPrefs.isArrowDoubleTapWordJumpEnabled(this) && now - lastArrowLeftMs <= ARROW_DOUBLE_TAP_MS) {
                    lastArrowLeftMs = 0L
                    sendDpadKeyWithCtrl(KeyEvent.KEYCODE_DPAD_LEFT)
                } else {
                    lastArrowLeftMs = now
                    sendDpadKey(KeyEvent.KEYCODE_DPAD_LEFT)
                }
            }
            KeyboardView.KEY_ARROW_UP -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                sendDpadKey(KeyEvent.KEYCODE_DPAD_UP)
            }
            KeyboardView.KEY_ARROW_DOWN -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                sendDpadKey(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            KeyboardView.KEY_ARROW_RIGHT -> {
                isNextKeyFirstAfterSpaceCommit = false
                pendingManualCorrectionFrom = null
                val now = SystemClock.uptimeMillis()
                if (KeyboardPrefs.isArrowDoubleTapWordJumpEnabled(this) && now - lastArrowRightMs <= ARROW_DOUBLE_TAP_MS) {
                    lastArrowRightMs = 0L
                    sendDpadKeyWithCtrl(KeyEvent.KEYCODE_DPAD_RIGHT)
                } else {
                    lastArrowRightMs = now
                    sendDpadKey(KeyEvent.KEYCODE_DPAD_RIGHT)
                }
            }
            ' ' -> handleSpace(ic)
            else -> {
                isNextKeyFirstAfterSpaceCommit = false
                lastSpaceTapMs = 0L
                lastAutocorrect = null
                suppressAutocorrectForWord = null
                val text = textForTypedKey(ic, key)
                ic.commitText(text, 1).also {
                    onContextCommitted(text)
                    refreshSuggestionBarSoon(); updateMirrorInputField()
                }
            }
        }
    }

    override fun onDeleteLastWord() {
        playKeyFeedback()
        noteComposer?.let { if (it.isShowing) { it.backspace(); return } }
        dictionaryComposer?.let { if (it.isShowing) { it.backspace(); return } }
        val ic = currentInputConnection ?: return

        // Double-tap backspace over a selection: clear the whole range, or just
        // nibble the last word if the double-tap-clear option is off.
        if (hasActiveSelection()) {
            when {
                !KeyboardPrefs.isSelectionBackspaceEnabled(this) -> deleteWholeSelection(ic)
                KeyboardPrefs.isSelectionBackspaceDoubleClearEnabled(this) -> deleteWholeSelection(ic)
                else -> deleteLastWordOfSelection(ic)
            }
            return
        }

        // In a terminal, word-delete via getTextBeforeCursor/deleteSurroundingText is
        // slow and unreliable; collapse the double-tap to a single backspace key event
        // so every tap still registers one delete.
        if (isTerminalLikeField()) {
            sendBackspaceKeyEvent()
            return
        }

        // Find the last word boundary from the trusted shadow only — no blocking read on
        // this double-tap touch path. Without trusted context, degrade to a single delete.
        val textBeforeCursor = hotPathContext() ?: run {
            val deleted = ic.deleteSurroundingText(1, 0)
            if (deleted) {
                onContextDeleted(1)
                refreshSuggestionBarSoon()
            }
            Log.d(TAG_INPUT_SAFETY, "word-delete: no trusted context; deleted one char instead")
            return
        }

        // Find the last word boundary
        var deleteCount = 0
        var i = textBeforeCursor.length - 1

        // Skip trailing whitespace
        while (i >= 0 && textBeforeCursor[i].isWhitespace()) {
            deleteCount++
            i--
        }

        // Delete the last word (non-whitespace)
        while (i >= 0 && !textBeforeCursor[i].isWhitespace()) {
            deleteCount++
            i--
        }

        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
            onContextDeleted(deleteCount)
            refreshSuggestionBarSoon()
        }
    }

    private fun hasActiveSelection(): Boolean = selectionStart in 0 until selectionEnd

    /**
     * Backspace over a selected range. A single press deletes the last word of the
     * selection (keeping the rest selected so repeated presses keep nibbling); a fast
     * double press deletes the whole selection. Returns true if a selection was handled.
     */
    private fun handleSelectionBackspace(ic: InputConnection): Boolean {
        if (!hasActiveSelection()) return false
        // Feature off: fall back to the standard "backspace clears the selection".
        if (!KeyboardPrefs.isSelectionBackspaceEnabled(this)) {
            deleteWholeSelection(ic)
            return true
        }
        val doubleClearEnabled = KeyboardPrefs.isSelectionBackspaceDoubleClearEnabled(this)
        val now = System.currentTimeMillis()
        val doubleTap = doubleClearEnabled && now - lastSelectionBackspaceMs <= SELECTION_BACKSPACE_DOUBLE_TAP_MS
        lastSelectionBackspaceMs = now
        if (doubleTap) deleteWholeSelection(ic) else deleteLastWordOfSelection(ic)
        return true
    }

    private fun deleteWholeSelection(ic: InputConnection) {
        ic.beginBatchEdit()
        // commitText("") replaces the selected range with nothing.
        ic.commitText("", 1)
        ic.endBatchEdit()
        lastSelectionBackspaceMs = 0L
        refreshSuggestionBarSoon()
    }

    private fun deleteLastWordOfSelection(ic: InputConnection) {
        val selected = ic.getSelectedText(0)?.toString()
        if (selected.isNullOrEmpty()) {
            // Couldn't read the selection text; fall back to clearing it.
            deleteWholeSelection(ic)
            return
        }
        val start = selectionStart
        val remainder = selected.dropLastWordInRange()
        ic.beginBatchEdit()
        ic.commitText(remainder, 1)
        // Re-select the remaining range so another press keeps eating words and a
        // quick double press clears the rest.
        ic.setSelection(start, start + remainder.length)
        ic.endBatchEdit()
        // commitText collapses the selection momentarily; keep our cached range in
        // sync until onUpdateSelection lands so a fast follow-up press still sees it.
        selectionStart = start
        selectionEnd = start + remainder.length
        refreshSuggestionBarSoon()
    }

    /** Drop the trailing word (and the whitespace separating it) from a selected range. */
    private fun String.dropLastWordInRange(): String {
        var i = length - 1
        while (i >= 0 && this[i].isWhitespace()) i--
        while (i >= 0 && !this[i].isWhitespace()) i--
        while (i >= 0 && this[i].isWhitespace()) i--
        return substring(0, i + 1)
    }

    override fun onSuggestionSelected(suggestion: String) {
        playKeyFeedback()
        // Suggestions reflect the host field, not the draft, so ignore them while composing.
        if (noteComposerActive() || dictionaryComposerActive()) return
        if (!canOfferSuggestions() || suggestion !in lastSuggestionResult || selectionStart != selectionEnd) return
        val ic = currentInputConnection ?: return
        lastProofreadSuggestions[suggestion]?.let { proofread ->
            // The label can outlive the snapshot during the refresh debounce. Never delete
            // by an old cursor-relative count, even when the replacement looks plausible.
            val before = if (smartReadsAllowed()) guardedTextBeforeCursor(ic, INPUT_CONTEXT_MAX_CHARS) else null
            if (before == null || before != lastSuggestionPrefix) {
                invalidateInputContext()
                clearSuggestionSession()
                refreshSuggestionBarSoon()
                return
            }
            ic.beginBatchEdit()
            val applied = try {
                ic.deleteSurroundingText(proofread.deleteBeforeCursor, 0) && ic.commitText(proofread.replacement, 1)
            } finally {
                ic.endBatchEdit()
            }
            if (!applied) {
                invalidateInputContext()
                clearSuggestionSession()
                refreshSuggestionBarSoon()
                return
            }
            onContextReplaced(proofread.deleteBeforeCursor, proofread.replacement)
            invalidateSuggestionCache()
            refreshSuggestionBarSoon()
            return
        }
        val rawCurrentWord = rawWordBeforeCursor(ic)
        val currentWord = rawCurrentWord.lowercase()
        val committedSuggestion = preserveLeadingCapitalization(rawCurrentWord, suggestion)
        ic.beginBatchEdit()
        if (currentWord.isNotBlank()) ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText(committedSuggestion + " ", 1)
        ic.endBatchEdit()
        // Keep the shadow in sync with this replacement so the next space/edit stays fast.
        onContextReplaced(currentWord.length, committedSuggestion + " ")
        if (currentWord.isNotBlank() && currentWord != committedSuggestion.lowercase()) {
            lastAutocorrect = LastAutocorrect(original = rawCurrentWord, replacement = committedSuggestion)
        }
        recordLearnedWord(committedSuggestion.substringAfterLast(' '))
        // Record suggestion-tap correction for personal learning
        if (currentWord.isNotBlank() && isSafeForLearning()) {
            val normWord = PersonalLearningEngine.normalize(currentWord)
            val normSugg = PersonalLearningEngine.normalize(committedSuggestion)
            if (normWord.length >= 2 && normSugg.length >= 2 && normWord != normSugg) {
                personalLearningData = PersonalLearningEngine.recordCandidate(
                    personalLearningData, normWord, normSugg
                )
                KeyboardPrefs.savePersonalLearning(this, personalLearningData)
            }
        }
        // Suggestion tap is an explicit commit — reset manual correction tracking
        pendingManualCorrectionFrom = null
        isNextKeyFirstAfterSpaceCommit = false
        firstKeyAfterSpaceWasBackspace = false
        updateMirrorInputField()
        lastSpaceTapMs = System.currentTimeMillis()
        refreshSuggestionBarSoon()
    }

    private fun canOfferSuggestions() = suggestionViewActive && smartTypingField() &&
        KeyboardPrefs.isSuggestionBarEnabled(this)

    private fun clearSuggestionSession() {
        ++suggestionRequestSeq
        mainHandler.removeCallbacks(suggestionRefreshRunnable)
        lastSuggestionPrefix = null
        lastSuggestionResult = emptyList()
        lastProofreadSuggestions = emptyMap()
        if (::keyboardView.isInitialized) {
            keyboardView.suggestionIndicators = emptyMap()
            keyboardView.suggestions = emptyList()
        }
    }

    private fun refreshSuggestionBar() {
        if (!::keyboardView.isInitialized || !canOfferSuggestions()) {
            clearSuggestionSession()
            return
        }
        // Read one bounded context snapshot on the main thread. Both word and grammar
        // suggestions consume that immutable snapshot on the worker below.
        val context = currentInputConnection?.let {
            trustedOrGuardedBefore(it, INPUT_CONTEXT_MAX_CHARS)
        } ?: run {
            clearSuggestionSession()
            return
        }
        val maxShown = keyboardView.suggestionMaxShown
        // A cursor-only onUpdateSelection (no text change) leaves the context unchanged —
        // reuse the last result with no recompute and no extra invalidate. The cache is
        // cleared whenever suggestion inputs change (learning, dictionary edits, input
        // start) via invalidateSuggestionCache().
        val seq = ++suggestionRequestSeq
        if (lastSuggestionReusable && context == lastSuggestionPrefix) {
            keyboardView.suggestions = lastSuggestionResult
            return
        }
        if (suggestionExecutorClosed.get()) return
        runCatching {
            suggestionExecutor.execute {
            // During a fast burst, queued requests pile up — skip the heavy compute for
            // any that a newer keystroke has already superseded, so only the latest runs.
            if (seq != suggestionRequestSeq) return@execute
            val (result, grammarByLabel, reusable) = routeSuggestionRow(context, maxShown,
                { text, limit -> proofreadSuggestionBridge.suggestionsFor(text, limit) },
                { text, limit -> exactTypoBridge.suggestionsFor(text, limit) }, ::suggestionsFor)
            mainHandler.post {
                // Only the newest in-flight request may apply its result.
                if (seq != suggestionRequestSeq || !::keyboardView.isInitialized) return@post
                if (!canOfferSuggestions()) {
                    clearSuggestionSession()
                    return@post
                }
                lastSuggestionPrefix = context
                lastSuggestionReusable = reusable
                lastSuggestionResult = result
                lastProofreadSuggestions = grammarByLabel
                keyboardView.suggestionIndicators = grammarByLabel.mapValues { (_, item) ->
                    when (item.severity) {
                        Severity.ERROR -> Color.rgb(239, 68, 68)
                        Severity.WARNING -> Color.rgb(245, 158, 11)
                        Severity.HINT -> Color.rgb(59, 130, 246)
                    }
                }
                keyboardView.suggestions = result
            }
        }
        }
    }

    // Drop the prefix->suggestions fast-path cache whenever the data that feeds
    // suggestionsFor changes, so the next refresh recomputes instead of reusing a
    // now-stale result. Called at word-boundary/settings events, never per keystroke.
    private fun invalidateSuggestionCache() {
        ++suggestionRequestSeq // In-flight rows may have used the old dictionary policy.
        lastSuggestionPrefix = null
    }

    private fun refreshSuggestionBarSoon() {
        mainHandler.removeCallbacks(suggestionRefreshRunnable)
        mainHandler.postDelayed(suggestionRefreshRunnable, SUGGESTION_REFRESH_DEBOUNCE_MS)
    }

    private fun suspectWord(word: String): Boolean = word in DIRECT_AUTOCORRECT_OVERRIDES ||
        PersonalCorrectionEngine.autocorrectCandidate(word) != null ||
        (word !in suggestionWordSet && UserWordLearningEngine.likelyTypo(word, commonAutocorrectRank.keys))

    @Volatile private var lastCleanDay = -1
    private fun cleanLearning() {
        if (!KeyboardPrefs.adaptiveLearning(this)) return
        lastCleanDay = UserWordLearningEngine.dayOf(System.currentTimeMillis())
        KeyboardPrefs.pruneLearnedUserWords(this, ::suspectWord) {
            learnedUserWords = KeyboardPrefs.getLearnedUserWords(this)
            invalidateSuggestionCache()
        }
    }

    private fun recordLearnedWord(rawWord: String) {
        val normalized = UserWordLearningEngine.normalizeWord(rawWord)
        if (normalized.length !in 2..24 || !isSafeForLearning()) return
        if (!KeyboardPrefs.adaptiveLearning(this) || !rawWord.all { it.isLetter() } || suspectWord(normalized)) return
        learnedUserWords = KeyboardPrefs.recordLearnedUserWord(this, normalized)
        invalidateSuggestionCache()
    }

    private fun isSafeForLearning(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return allowsSuggestionContext(info.inputType, info.imeOptions) &&
            info.inputType and InputType.TYPE_MASK_VARIATION != InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
    }

    // ---------------------------------------------------------------------------
    // InputConnection safety: cached typing context + slow-read circuit breaker.
    // Responsive typing is mandatory; smart features are best-effort. The touch /
    // keypress path must never block on a synchronous app read, so it uses only the
    // shadow maintained from EvoKB's own commits (see TAG_INPUT_SAFETY).
    // ---------------------------------------------------------------------------

    /** Fields where smart behavior (autocorrect/learning/auto-cap/suggestions) runs. */
    private fun smartTypingField(): Boolean = currentInputEditorInfo?.let {
        allowsSuggestionContext(it.inputType, it.imeOptions)
    } ?: false

    /** True unless the breaker is open after a recent slow/failed read. */
    private fun smartReadsAllowed(): Boolean = SystemClock.uptimeMillis() >= icSlowUntilMs

    /**
     * The trusted text-before-cursor shadow, or null when smart behavior must be
     * skipped (unsafe field or no trusted context). Never performs an app read, so it
     * is safe to call from the touch/keypress path.
     */
    private fun hotPathContext(): String? {
        if (!smartTypingField()) return null
        if (!inputContextValid) return null
        return inputContextBefore
    }

    /**
     * Off-hot-path surrounding-text read, timed and guarded by the circuit breaker.
     * A slow or failing read trips the breaker so EvoKB stops issuing synchronous smart
     * reads to this editor for a cooldown. Returns null when the read failed.
     */
    private fun guardedTextBeforeCursor(ic: InputConnection, maxChars: Int): String? {
        val start = SystemClock.uptimeMillis()
        val result = runCatching { ic.getTextBeforeCursor(maxChars, 0)?.toString() }.getOrNull()
        val elapsed = SystemClock.uptimeMillis() - start
        if (result == null || elapsed >= IC_SLOW_READ_MS) {
            icSlowUntilMs = SystemClock.uptimeMillis() + IC_SLOW_COOLDOWN_MS
            Log.w(
                TAG_INPUT_SAFETY,
                "slow/failed getTextBeforeCursor: ${elapsed}ms failed=${result == null}; " +
                    "pausing synchronous smart reads for ${IC_SLOW_COOLDOWN_MS}ms"
            )
        }
        return result
    }

    private fun resetInputContext() {
        inputContextBefore = ""
        inputContextValid = false
        suppressAutoCapForNextKey = false
        predictedCursor = -1
        mainHandler.removeCallbacks(contextReseedRunnable)
    }

    /** Record literal text EvoKB just committed into the shadow. */
    private fun onContextCommitted(text: String) {
        if (text.isEmpty() || !inputContextValid) return
        inputContextBefore = (inputContextBefore + text).takeLast(INPUT_CONTEXT_MAX_CHARS)
        if (predictedCursor >= 0) predictedCursor += text.length
    }

    /** Record a backspace/delete of [count] chars EvoKB just performed. */
    private fun onContextDeleted(count: Int) {
        if (count <= 0) return
        inputContextBefore = inputContextBefore.dropLast(count)
        if (predictedCursor >= 0) predictedCursor = (predictedCursor - count).coerceAtLeast(0)
    }

    /** Record an autocorrect that replaced the last [originalLen] chars with [replacement]. */
    private fun onContextReplaced(originalLen: Int, replacement: String) {
        if (!inputContextValid) return
        inputContextBefore = (inputContextBefore.dropLast(originalLen) + replacement)
            .takeLast(INPUT_CONTEXT_MAX_CHARS)
        if (predictedCursor >= 0) predictedCursor += replacement.length - originalLen
    }

    /** Mark the shadow stale (external edit) and schedule an off-hot-path reseed. */
    private fun invalidateInputContext() {
        inputContextValid = false
        mainHandler.removeCallbacks(contextReseedRunnable)
        mainHandler.post(contextReseedRunnable)
    }

    private fun reseedInputContext() {
        if (!smartTypingField()) { inputContextValid = false; return }
        if (!smartReadsAllowed()) {
            // Breaker open: retry once the cooldown ends instead of leaving smart typing
            // off for the rest of the field if the app later recovers.
            inputContextValid = false
            val wait = (icSlowUntilMs - SystemClock.uptimeMillis()).coerceIn(0L, IC_SLOW_COOLDOWN_MS)
            mainHandler.removeCallbacks(contextReseedRunnable)
            mainHandler.postDelayed(contextReseedRunnable, wait + 50L)
            return
        }
        val ic = currentInputConnection ?: return
        val before = guardedTextBeforeCursor(ic, INPUT_CONTEXT_MAX_CHARS) ?: run {
            inputContextValid = false
            return
        }
        inputContextBefore = before
        inputContextValid = true
        predictedCursor = selectionEnd
        Log.d(TAG_INPUT_SAFETY, "context reseeded (${before.length} chars cached)")
    }

    private fun rawWordFromContext(before: String): String =
        before.takeLastWhile { it.isLetter() || it == '\'' }

    /**
     * Trusted shadow when valid, otherwise a breaker-guarded app read. Null when the
     * breaker is open or the read fails. Off-hot-path callers (suggestion refresh,
     * suggestion/correction taps) use this so they never block uncontrolled.
     */
    private fun trustedOrGuardedBefore(ic: InputConnection, maxChars: Int): String? {
        return readEligibleContext(smartTypingField(), { if (inputContextValid) inputContextBefore else null }) {
            if (smartReadsAllowed()) guardedTextBeforeCursor(ic, maxChars) else null
        }
    }

    private fun currentWordBeforeCursor(ic: InputConnection): String {
        val before = trustedOrGuardedBefore(ic, 32) ?: return ""
        return before.takeLastWhile { it.isLetter() || it == '\'' }.lowercase()
    }

    private fun currentTokenBeforeCursor(ic: InputConnection): String {
        val before = trustedOrGuardedBefore(ic, 96) ?: return ""
        return before.takeLastWhile { ch -> !ch.isWhitespace() && !ch.isISOControl() }
            .trim { it in setOf(',', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}', '"') }
    }

    private fun suggestionsFor(prefix: String): List<String> {
        val rawPrefix = prefix.trim()
        val limit = suggestionCount.coerceIn(KeyboardPrefs.MIN_SUGGESTION_COUNT, KeyboardPrefs.MAX_SUGGESTION_COUNT)
        val phraseSuggestions = if (userDictionaryEnabled)
            UserPhraseStore.matchesFor(rawPrefix, userPhraseEntries, limit)
        else emptyList()
        val customSuggestions = customDictionaryEntries.asSequence()
            .filter { entry ->
                rawPrefix.isNotBlank() &&
                    entry.length > rawPrefix.length &&
                    entry.startsWith(rawPrefix, ignoreCase = true)
            }
            .take(limit)
            .toList()
        val clean = prefix.lowercase().filter { it in 'a'..'z' }
        if (clean.isEmpty()) {
            return (phraseSuggestions.asSequence() + customSuggestions.asSequence())
                .distinctBy { it.lowercase() }
                .take(limit)
                .toList()
        }
        val words = if (clean.length >= 3) {
            suggestionTriBuckets[clean.take(3)] ?: suggestionBuckets[clean.take(2)] ?: FALLBACK_SUGGESTION_WORDS
        } else if (clean.length == 2) {
            suggestionBuckets[clean.take(2)] ?: suggestionUniBuckets[clean.take(1)] ?: FALLBACK_SUGGESTION_WORDS
        } else {
            suggestionUniBuckets[clean.take(1)] ?: FALLBACK_SUGGESTION_WORDS
        }
        val starterSuggestions = if (clean.length == 1) SINGLE_LETTER_SUGGESTIONS[clean].orEmpty() else emptyList()
        val learnedSuggestions = UserWordLearningEngine.suggestionsFor(clean, learnedUserWords, limit)
        return (phraseSuggestions.asSequence() + customSuggestions.asSequence() + learnedSuggestions.asSequence() +
            starterSuggestions.asSequence() + words.asSequence())
            .filter { suggestion ->
                val normalized = suggestion.lowercase().filter { it in 'a'..'z' }
                !isPersonallyRejected(clean, suggestion) &&
                    (suggestion in phraseSuggestions || normalized == clean ||
                        (normalized.length > clean.length && normalized.startsWith(clean)))
            }
            .distinctBy { it.lowercase() }
            .take(limit)
            .toList()
    }

    private fun warmCachesOnce() {
        if (cachesWarmComplete || cachesWarmStarted) return
        cachesWarmStarted = true
        Thread {
            runCatching { GestureTrainingStore.warmPredictionCache(this) }
            runCatching { SwipeDecoder.ensureLoaded(this) }
            val words = loadSuggestionWords()
            suggestionWords = words
            suggestionWordSet = words.toHashSet()
            suggestionUniBuckets = words.groupBy { it.take(1) }
            suggestionBuckets = words.groupBy { it.take(2) }
            suggestionTriBuckets = words.asSequence().filter { it.length >= 3 }.groupBy { it.take(3) }
            suggestionLengthBuckets = words.groupBy { it.length }
            // Build the autocorrect target ranking from the frequency-ordered suggestion
            // vocabulary so autocorrect can target common AND somewhat-common words, not just
            // the small hardcoded list. Cap the target vocabulary so rare/long-tail words
            // don't become false-correction magnets; the scorer (edit distance + QWERTY key
            // distance + edge/position match) still gates every candidate.
            val rankedTargets = LinkedHashMap<String, Int>(AUTOCORRECT_TARGET_VOCAB_CAP)
            COMMON_AUTOCORRECT_WORDS.forEach { w -> rankedTargets.putIfAbsent(w, rankedTargets.size) }
            for (w in words) {
                if (rankedTargets.size >= AUTOCORRECT_TARGET_VOCAB_CAP) break
                if (w.length in 2..18) rankedTargets.putIfAbsent(w, rankedTargets.size)
            }
            commonAutocorrectRank = rankedTargets
            cachesWarmComplete = true
            cleanLearning()

        }.start()
    }

    private fun loadSuggestionWords(): List<String> = runCatching {
        val out = LinkedHashSet<String>(MAX_SUGGESTION_WORDS)
        val prefixCounts = mutableMapOf<String, Int>()

        fun addBalanced(word: String, force: Boolean = false) {
            if (word.length !in 2..18) return
            val prefix = word.take(2)
            val count = prefixCounts[prefix] ?: 0
            if (!force && count >= MAX_SUGGESTION_WORDS_PER_PREFIX) return
            if (out.add(word)) prefixCounts[prefix] = count + 1
        }

        FALLBACK_SUGGESTION_WORDS.forEach { addBalanced(it, force = true) }
        COMMON_COMPLETION_WORDS.forEach { addBalanced(it, force = true) }
        DIRECT_AUTOCORRECT_OVERRIDES.values.forEach { addBalanced(it.lowercase().filter { ch -> ch in 'a'..'z' }, force = true) }
        runCatching {
            assets.open("common_english_words.txt").bufferedReader().useLines { lines ->
                for (line in lines) {
                    val cleaned = line.trim().lowercase().filter { ch -> ch in 'a'..'z' }
                    addBalanced(cleaned, force = true)
                    if (out.size >= MAX_SUGGESTION_WORDS) return@useLines
                }
            }
        }
        assets.open("english_suggestions.txt").bufferedReader().useLines { lines ->
            for (line in lines) {
                val cleaned = line.trim().lowercase().filter { ch -> ch in 'a'..'z' }
                addBalanced(cleaned)
                if (out.size >= MAX_SUGGESTION_WORDS) break
            }
        }
        out.toList()
    }.getOrDefault(FALLBACK_SUGGESTION_WORDS)

    // Single backspace path for the main key and the action-bar button. The action bar used to call
    // deleteSurroundingText(1, 0) directly, which silently does nothing in web number/PIN/phone
    // fields (they report success while ignoring the edit) and skipped autocorrect-undo,
    // selection-delete, and sentence-caps bookkeeping.
    private fun handleBackspaceKey(ic: InputConnection): Boolean {
        if (isNextKeyFirstAfterSpaceCommit) firstKeyAfterSpaceWasBackspace = true
        isNextKeyFirstAfterSpaceCommit = false
        lastSpaceTapMs = 0L
        if (handleSelectionBackspace(ic)) return true
        if (isTerminalLikeField()) return sendBackspaceKeyEvent()
        // Numeric/phone/datetime fields — including web number inputs (e.g. OpenRouter's
        // money field) — often report deleteSurroundingText() as succeeding (returns true)
        // while the underlying web input ignores it, so backspace silently does nothing.
        // Send a hardware-style KEYCODE_DEL key event instead; these fields honor it.
        if (isNumericField()) return sendBackspaceKeyEvent()
        // Detect backspacing a capital letter at start of sentence — let next key be lowercase.
        val ctxBeforeDelete = hotPathContext().orEmpty()
        val charBeingDeleted = if (ctxBeforeDelete.isNotEmpty()) ctxBeforeDelete.lastOrNull() else null
        if (charBeingDeleted != null && charBeingDeleted.isUpperCase()) {
            val afterDelete = ctxBeforeDelete.dropLast(1)
            val trimmed = afterDelete.trimEnd()
            if (trimmed.isEmpty() || trimmed.lastOrNull() in setOf('.', '!', '?')) {
                suppressAutoCapForNextKey = true
            }
        }
        return undoLastAutocorrect(ic) || ic.deleteSurroundingText(1, 0).also {
            onContextDeleted(1)
            refreshSuggestionBarSoon()
        } || sendBackspaceKeyEvent()
    }

    // Single indent path for both the KEY_INDENT sentinel and the action-bar button, so
    // correction/space state stays identical no matter which surface committed the tab.
    private fun handleIndent(ic: InputConnection): Boolean {
        isNextKeyFirstAfterSpaceCommit = false
        pendingManualCorrectionFrom = null
        lastSpaceTapMs = 0L
        return ic.commitText("\t", 1).also { onContextCommitted("\t"); refreshSuggestionBarSoon(); updateMirrorInputField() }
    }

    private fun handleSpace(ic: InputConnection): Boolean {
        val now = System.currentTimeMillis()
        // Fast, safe path: no trusted context (unsafe field, stale shadow, or the
        // editor's InputConnection has been slow). Commit the literal space immediately
        // without reading the app, and skip autocorrect/period/learning for this press.
        // Missing one autocorrect is acceptable; blocking the touch thread is not.
        val ctx = hotPathContext() ?: run {
            val committed = ic.commitText(" ", 1)
            onContextCommitted(" ")
            lastSpaceTapMs = now
            isNextKeyFirstAfterSpaceCommit = true
            firstKeyAfterSpaceWasBackspace = false
            pendingManualCorrectionFrom = null
            updateMirrorInputField()
            refreshSuggestionBarSoon()
            Log.d(TAG_INPUT_SAFETY, "fast-space: no trusted context; skipped autocorrect/learning")
            return committed
        }

        val previousCharWasSpace = ctx.lastOrNull() == ' '
        val insideDoubleTapWindow = now - lastSpaceTapMs <= DOUBLE_SPACE_PERIOD_TIMEOUT_MS
        val shouldInsertPeriod = KeyboardPrefs.isDoubleSpacePeriodEnabled(this) &&
            (previousCharWasSpace || insideDoubleTapWindow)
        if (shouldInsertPeriod) {
            val endPunctuation = when {
                QuestionDetector.shouldEndWithQuestionMark(ctx) -> "? "
                QuestionDetector.shouldInsertCommaAfterGreeting(ctx) -> ", "
                else -> ". "
            }
            // Batch so the editor reports a single cursor update for the two-op edit,
            // which keeps the typing-context shadow's prediction in sync.
            ic.beginBatchEdit()
            val deleted = ic.deleteSurroundingText(1, 0)
            onContextDeleted(1)
            val committed = ic.commitText(endPunctuation, 1)
            onContextCommitted(endPunctuation)
            ic.endBatchEdit()
            updateMirrorInputField()
            lastSpaceTapMs = 0L
            pendingManualCorrectionFrom = null
            isNextKeyFirstAfterSpaceCommit = false
            firstKeyAfterSpaceWasBackspace = false
            refreshSuggestionBarSoon()
            return deleted || committed
        } else {
            val rawBeforeSpace = rawWordFromContext(ctx)
            // Batch the optional autocorrect (delete+commit) with the space commit so the
            // editor sends one cursor update for the whole press, keeping the shadow's
            // predicted cursor aligned and avoiding a needless reseed.
            ic.beginBatchEdit()
            val corrected = maybeAutocorrectBeforeSpace(ic, ctx)
            val committed = ic.commitText(" ", 1)
            onContextCommitted(" ")
            ic.endBatchEdit()
            // Automatic replacements are not user confirmations.
            if (committed && !corrected) recordLearnedWord(rawBeforeSpace)
            updateMirrorInputField()
            lastSpaceTapMs = now
            // Manual correction v1: detect "type word → backspace immediately → type similar word"
            if (committed && !corrected && isSafeForLearning() && KeyboardPrefs.adaptiveLearning(this)) {
                val normRaw = PersonalLearningEngine.normalize(rawBeforeSpace)
                val prev = pendingManualCorrectionFrom
                if (prev != null && firstKeyAfterSpaceWasBackspace &&
                    now - pendingManualCorrectionMs < MANUAL_CORRECTION_WINDOW_MS &&
                    normRaw.length >= 2 && normRaw != prev &&
                    PersonalLearningEngine.wordsAreSimilar(prev, normRaw)) {
                    personalLearningData = PersonalLearningEngine.recordCandidate(
                        personalLearningData, prev, normRaw
                    )
                    KeyboardPrefs.savePersonalLearning(this, personalLearningData)
                }
                pendingManualCorrectionFrom = normRaw.takeIf { it.length >= 2 }
                pendingManualCorrectionMs = now
            } else {
                pendingManualCorrectionFrom = null
            }
            isNextKeyFirstAfterSpaceCommit = true
            firstKeyAfterSpaceWasBackspace = false
            refreshSuggestionBarSoon()
            return corrected || committed
        }
    }

    // After backspacing a capital letter at start of sentence, let next keystroke be lowercase.
    private var suppressAutoCapForNextKey = false

    private fun textForTypedKey(ic: InputConnection, key: Char): String {
        if (suppressAutoCapForNextKey) {
            suppressAutoCapForNextKey = false
            return key.toString()
        }
        if (!smartTypingField() || !KeyboardPrefs.isSentenceCapitalizationEnabled(this) || !key.isLetter()) {
            return key.toString()
        }
        // Auto-capitalization needs the text before the cursor. Prefer the trusted shadow;
        // when it's momentarily invalid — e.g. right after a backspace deletes the first word
        // of a sentence, before the off-hot-path reseed runs — fall back to a breaker-guarded
        // read so auto-caps still re-engages at the sentence start. The breaker keeps a slow
        // app from blocking; if it's open we skip auto-cap rather than risk it.
        val ctx = trustedOrGuardedBefore(ic, AUTO_CAP_CONTEXT_CHARS) ?: return key.toString()
        return if (shouldCapitalize(ctx)) key.uppercaseChar().toString() else key.toString()
    }

    private fun shouldCapitalize(textBeforeCursor: String): Boolean {
        if (textBeforeCursor.isEmpty()) return true
        if (textBeforeCursor.isBlank()) return true

        val lastChar = textBeforeCursor.lastOrNull() ?: return true
        if (lastChar in setOf('.', '!', '?')) {
            // No space after punctuation usually means an email/domain/filename/abbreviation,
            // e.g. "name@example.com" or "v1.2". Do not capitalize immediately after it.
            return false
        }

        if (!lastChar.isWhitespace()) return false

        val beforeWhitespace = textBeforeCursor.trimEnd()
        if (beforeWhitespace.isEmpty()) return true
        return beforeWhitespace.lastOrNull() in setOf('.', '!', '?')
    }

    // [before] is the trusted text-before-cursor shadow supplied by the caller, so this
    // performs no synchronous app read on the space hot path.
    private fun maybeAutocorrectBeforeSpace(ic: InputConnection, before: String): Boolean {
        if (!KeyboardPrefs.isAutocorrectEnabled(this) || isPasswordInput()) return false
        val rawCurrent = rawWordFromContext(before)
        val current = rawCurrent.lowercase().filter { it in 'a'..'z' }
        val hasOnlyFirstLetterCapitalized = rawCurrent.firstOrNull()?.isUpperCase() == true && rawCurrent.drop(1).none { it.isUpperCase() }
        if (rawCurrent.length != current.length || (rawCurrent.any { it.isUpperCase() } && !hasOnlyFirstLetterCapitalized)) return false
        val suppressed = suppressAutocorrectForWord
        if (suppressed != null) {
            if (suppressed == current) {
                suppressAutocorrectForWord = null
                return false
            }
            suppressAutocorrectForWord = null
        }
        if (current.length < 2) return false
        val previousWord = previousWordFromContext(before, rawCurrent)
        val candidate = spellingCandidates(current, previousWord).firstOrNull() ?: return false
        val replacement = preserveLeadingCapitalization(rawCurrent, candidate)
        return commitAutocorrection(ic, rawCurrent, replacement)
    }

    private fun isPersonallyRejected(original: String, replacement: String): Boolean =
        PersonalLearningEngine.isRejected(
            personalLearningData,
            original.lowercase().filter { it in 'a'..'z' },
            replacement.lowercase().filter { it in 'a'..'z' }
        )

    private fun commitAutocorrection(ic: InputConnection, original: String, replacement: String): Boolean {
        val changed = ic.deleteSurroundingText(original.length, 0) && ic.commitText(replacement, 1)
        if (changed) {
            onContextReplaced(original.length, replacement)
            lastAutocorrect = LastAutocorrect(original = original, replacement = replacement)
        }
        return changed
    }

    private fun undoLastAutocorrect(ic: InputConnection): Boolean {
        val correction = lastAutocorrect ?: return false
        val expected = correction.replacement + " "
        // Verify against the trusted shadow only — no synchronous app read on the
        // backspace touch path. If the shadow is unavailable or doesn't end with the
        // correction, fall through to a normal backspace.
        val before = hotPathContext()
        if (before == null || !before.endsWith(expected)) {
            lastAutocorrect = null
            return false
        }
        ic.beginBatchEdit()
        val undone = ic.deleteSurroundingText(expected.length, 0) && ic.commitText(correction.original, 1)
        ic.endBatchEdit()
        if (undone) onContextReplaced(expected.length, correction.original)
        lastAutocorrect = null
        if (undone) {
            suppressAutocorrectForWord = correction.original.lowercase().filter { it in 'a'..'z' }
            if (isSafeForLearning() && KeyboardPrefs.adaptiveLearning(this)) {
                personalLearningData = PersonalLearningEngine.recordRejection(
                    personalLearningData, correction.original, correction.replacement
                )
                KeyboardPrefs.savePersonalLearning(this, personalLearningData)
            }
            // Reset manual correction tracking — undo is a different flow
            pendingManualCorrectionFrom = null
            isNextKeyFirstAfterSpaceCommit = false
            firstKeyAfterSpaceWasBackspace = false
            updateMirrorInputField()
            refreshSuggestionBarSoon()
        }
        return undone
    }

    private fun preserveLeadingCapitalization(original: String, replacement: String): String {
        if (replacement.isEmpty() || original.firstOrNull()?.isUpperCase() != true) return replacement
        return replacement.replaceFirstChar { it.uppercaseChar() }
    }

    private fun isPasswordInput(): Boolean {
        val inputType = currentInputEditorInfo?.inputType ?: return false
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        // Text password variations (password, visible password, web password)…
        if (klass == InputType.TYPE_CLASS_TEXT && variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        ) return true
        // …and numeric PIN / password fields, which are just as sensitive. Without this they'd
        // otherwise be eligible for learning and interaction logging.
        return klass == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun rawWordBeforeCursor(ic: InputConnection): String {
        val before = trustedOrGuardedBefore(ic, 32) ?: return ""
        return before.takeLastWhile { it.isLetter() || it == '\'' }
    }

    private fun previousWordFromContext(before: String, currentRawWord: String): String? {
        val preceding = before.dropLast(currentRawWord.length).trimEnd()
        return preceding.takeLastWhile { it.isLetter() || it == '\'' }
            .lowercase()
            .filter { it in 'a'..'z' }
            .takeIf { it.isNotEmpty() }
    }

    private fun autocorrectCandidate(word: String): String? {
        return AutocorrectEngine.candidate(
            word = word,
            suggestionLengthBuckets = suggestionLengthBuckets,
            rankedCommonWords = commonAutocorrectRank,
            commonAutocorrectWords = COMMON_AUTOCORRECT_WORDS,
            protectedWords = suggestionWordSet
        )
    }

    private fun spellingCandidates(word: String, previousWord: String? = null): List<String> {
        val clean = word.lowercase().filter { it in 'a'..'z' }
        if (clean.length < 2 || clean in suggestionWordSet || clean in COMMON_AUTOCORRECT_WORDS) return emptyList()

        val direct = sequenceOf(
            DIRECT_AUTOCORRECT_OVERRIDES[clean],
            UserWordLearningEngine.autocorrectCandidate(clean, learnedUserWords),
            PersonalCorrectionEngine.autocorrectCandidate(clean),
            PersonalLearningEngine.suggestionFor(personalLearningData, clean)
        ).filterNotNull()
        val ranked = AutocorrectEngine.candidates(
            word = clean,
            suggestionLengthBuckets = suggestionLengthBuckets,
            rankedCommonWords = commonAutocorrectRank,
            commonAutocorrectWords = COMMON_AUTOCORRECT_WORDS,
            protectedWords = suggestionWordSet,
            previousWord = previousWord,
            contextualRanks = COMMON_NEXT_WORD_RANKS[previousWord].orEmpty(),
            limit = MAX_SUGGESTIONS_SHOWN
        ).asSequence()

        val splitFallback = sequence {
            // A normal spelling candidate wins over a speculative two-word split.
            if (direct.none() && ranked.none() && clean != "speech") {
                SpellCorrectionEngine.splitRunTogetherWords(clean, suggestionWordSet, ::autocorrectCandidate)
                    ?.replacement?.let { yield(it) }
            }
        }
        return (direct + ranked + splitFallback)
            .filterNot { candidate -> isPersonallyRejected(clean, candidate) }
            .distinctBy { it.lowercase() }
            .take(MAX_SUGGESTIONS_SHOWN)
            .toList()
    }

    private fun autocorrectCandidateComparator(rankedCommonWords: Map<String, Int>, input: String): Comparator<Pair<String, Int>> {
        return compareBy<Pair<String, Int>> { it.second }
            .thenByDescending { edgeMatchScore(input, it.first) }
            .thenByDescending { samePositionMatches(input, it.first) }
            .thenByDescending { commonLetterCount(input, it.first) }
            .thenBy { rankedCommonWords[it.first] ?: Int.MAX_VALUE }
            .thenBy { it.first.length }
    }

    private fun edgeMatchScore(input: String, candidate: String): Int {
        var score = 0
        if (input.firstOrNull() == candidate.firstOrNull()) score += 3
        if (input.lastOrNull() == candidate.lastOrNull()) score += 2
        return score
    }

    private fun samePositionMatches(input: String, candidate: String): Int =
        input.indices.count { index -> candidate.getOrNull(index) == input[index] }

    private fun commonLetterCount(input: String, candidate: String): Int {
        val counts = mutableMapOf<Char, Int>()
        candidate.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        var total = 0
        input.forEach { ch ->
            val count = counts[ch] ?: 0
            if (count > 0) {
                total += 1
                counts[ch] = count - 1
            }
        }
        return total
    }

    private fun isAutocorrectShapeAllowed(input: String, candidate: String): Boolean {
        if (isLikelyTransposition(input, candidate)) return true
        if (input.length <= 3) {
            return candidate.length == input.length && input.firstOrNull() == candidate.firstOrNull() && input.lastOrNull() == candidate.lastOrNull()
        }
        if (candidate.length == input.length && input.length >= 4) {
            val inputFirst = input.firstOrNull()
            val candidateFirst = candidate.firstOrNull()
            val inputLast = input.lastOrNull()
            val candidateLast = candidate.lastOrNull()
            val firstLooksTypedNearby = inputFirst == candidateFirst || areNearbyKeys(inputFirst, candidateFirst)
            val lastLooksTypedNearby = inputLast == candidateLast || areNearbyKeys(inputLast, candidateLast)
            return firstLooksTypedNearby && lastLooksTypedNearby
        }
        if (input.firstOrNull() != candidate.firstOrNull()) return false
        return true
    }

    private fun isLikelyTransposition(a: String, b: String): Boolean {
        if (a.length != b.length || a.length < 3) return false
        val diffs = a.indices.filter { a[it] != b[it] }
        return diffs.size == 2 && diffs[1] == diffs[0] + 1 && a[diffs[0]] == b[diffs[1]] && a[diffs[1]] == b[diffs[0]]
    }

    private fun areNearbyKeys(a: Char?, b: Char?): Boolean {
        if (a == null || b == null) return false
        return (qwertyKeyDistance(a, b) ?: return false) <= NEAR_KEY_DISTANCE
    }

    private fun adjacentTypoScoreAtMost(input: String, candidate: String, maxScore: Int): Int {
        if (input.length != candidate.length) return maxScore + 1
        if (isLikelyTransposition(input, candidate)) return 1
        var score = 0
        var nearbyMistakes = 0
        for (i in input.indices) {
            val a = input[i]
            val b = candidate[i]
            if (a == b) continue
            val keyDistance = qwertyKeyDistance(a, b) ?: return maxScore + 1
            score += when {
                keyDistance <= NEAR_KEY_DISTANCE -> 1
                keyDistance <= EXTENDED_NEAR_KEY_DISTANCE -> 2
                else -> return maxScore + 1
            }
            nearbyMistakes += 1
            if (score > maxScore) return maxScore + 1
        }
        return if (nearbyMistakes > 0) score else maxScore + 1
    }

    private fun qwertyKeyDistance(a: Char, b: Char): Float? {
        val ac = KEY_COORDS[a] ?: return null
        val bc = KEY_COORDS[b] ?: return null
        val dx = ac.first - bc.first
        val dy = ac.second - bc.second
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun editDistanceAtMost(a: String, b: String, maxDistance: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    curr[j] = minOf(curr[j], prev[j - 2] + 1)
                }
                rowMin = minOf(rowMin, curr[j])
            }
            if (rowMin > maxDistance) return maxDistance + 1
            for (j in prev.indices) prev[j] = curr[j]
        }
        return prev[b.length]
    }

    private fun performSendAction(ic: InputConnection): Boolean {
        // Enter/send may submit and clear the field or move the cursor; the shadow can no
        // longer be trusted, so invalidate and reseed off the hot path.
        invalidateInputContext()
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_UNSPECIFIED
        if (info?.actionId != null && info.actionId != 0 && ic.performEditorAction(info.actionId)) return true
        if (action != EditorInfo.IME_ACTION_UNSPECIFIED && action != EditorInfo.IME_ACTION_NONE && ic.performEditorAction(action)) return true
        if (ic.performEditorAction(EditorInfo.IME_ACTION_SEND)) return true
        if (ic.performEditorAction(EditorInfo.IME_ACTION_DONE)) return true
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        return down || up
    }

    private fun sendDpadKey(keyCode: Int): Boolean {
        val ic = currentInputConnection ?: return false
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return down || up
    }

    /**
     * Send a DPAD key with Ctrl meta state so the target app jumps by word
     * (Ctrl+Left/Right is the standard word-jump shortcut).
     */
    private fun sendDpadKeyWithCtrl(keyCode: Int): Boolean {
        val ic = currentInputConnection ?: return false
        val now = System.currentTimeMillis()
        val down = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, KeyEvent.META_CTRL_ON))
        val up = ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, KeyEvent.META_CTRL_ON))
        return down || up
    }

    /**
     * Terminals (Termux, etc.) declare TYPE_NULL: they don't support rich editing,
     * so getTextBeforeCursor / deleteSurroundingText are slow IPC round-trips that
     * drop or lag under fast input. For these fields the IME contract is to send raw
     * key events instead — which is also far faster, fixing the "fast backspace stops
     * responding" problem.
     */
    private fun isTerminalLikeField(): Boolean =
        currentInputEditorInfo?.inputType == InputType.TYPE_NULL

    private fun sendBackspaceKeyEvent(): Boolean {
        val ic = currentInputConnection ?: return false
        val down = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        val up = ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        return down || up
    }

    override fun onCursorLensChanged(context: KeyboardView.CursorLensContext?, anchorX: Float) {
        val enabled = KeyboardPrefs.isCursorLensEnabled(this)
        if (!enabled || context == null || !::keyboardView.isInitialized) {
            Log.d("EvoKBCursorLens", "hide/skip changed enabled=$enabled context=${context != null} keyboardInit=${::keyboardView.isInitialized}")
            hideCursorLensPopup()
            return
        }
        Log.d("EvoKBCursorLens", "show changed before=${context.before.length} after=${context.after.length} anchorX=$anchorX")
        showCursorLensPopup(context, anchorX)
    }

    override fun onCursorLensHidden() {
        hideCursorLensPopup()
    }

    private fun showCursorLensPopup(context: KeyboardView.CursorLensContext, @Suppress("UNUSED_PARAMETER") anchorX: Float) {
        val density = resources.displayMetrics.density
        val textView = cursorLensTextView ?: TextView(this).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            includeFontPadding = false
            val horizontal = (18f * density).toInt()
            val vertical = (12f * density).toInt()
            setPadding(horizontal, vertical, horizontal, vertical)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F61A2030"))
                cornerRadius = 18f * density
                setStroke((1.2f * density).toInt().coerceAtLeast(1), Color.parseColor("#887DD3FC"))
            }
        }.also { cursorLensTextView = it }

        val beforeRaw = context.before.takeLast(10).replace("\n", "↵")
        val afterRaw = context.after.take(10).replace("\n", "↵")
        val before = if (beforeRaw.isBlank()) "·" else beforeRaw
        val after = if (afterRaw.isBlank()) "·" else afterRaw
        textView.text = "$before│$after"
        textView.textSize = KeyboardPrefs.getCursorLensTextSizeSp(this).toFloat()

        textView.measure(
            View.MeasureSpec.makeMeasureSpec((resources.displayMetrics.widthPixels - 16f * density).toInt(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val popupWidth = textView.measuredWidth.coerceAtLeast((112f * density).toInt())
        val popupHeight = textView.measuredHeight.coerceAtLeast((48f * density).toInt())
        val popup = cursorLensPopup ?: PopupWindow(textView, popupWidth, popupHeight, false).apply {
            isClippingEnabled = false
            isOutsideTouchable = false
            elevation = 10f * density
        }.also { cursorLensPopup = it }
        popup.width = popupWidth
        popup.height = popupHeight

        val screenWidth = resources.displayMetrics.widthPixels
        // Keep the lens stable instead of chasing the thumb. A centered fixed bubble
        // makes precision editing easier because the reference point does not move.
        val x = ((screenWidth - popupWidth) / 2f)
            .toInt()
            .coerceIn((6f * density).toInt(), screenWidth - popupWidth - (6f * density).toInt())
        // y is distance from the bottom of the screen. Keyboard height puts the popup
        // above the IME; the user setting becomes the air gap above DriftKey.
        val y = keyboardView.height + (KeyboardPrefs.getCursorLensTopOffsetDp(this) * density).toInt()
        if (popup.isShowing) {
            popup.update(x, y, popupWidth, popupHeight)
        } else {
            popup.showAtLocation(keyboardView, Gravity.BOTTOM or Gravity.START, x, y)
        }
    }

    private fun hideCursorLensPopup() {
        cursorLensPopup?.dismiss()
    }

    override fun onCursorLensRequested(): KeyboardView.CursorLensContext? {
        if (isPasswordInput()) return null
        return currentInputConnection?.cursorLensContext()
    }

    override fun onCursorDrag(deltaChars: Int): KeyboardView.CursorLensContext? {
        if (isPasswordInput()) return null
        if (deltaChars == 0) return currentInputConnection?.cursorLensContext()
        lastSpaceTapMs = 0L
        val ic = currentInputConnection ?: return null
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val textLength = extracted.text?.length ?: 0
            val anchor = extracted.selectionEnd.coerceIn(0, textLength)
            val newPosition = (anchor + deltaChars).coerceIn(0, textLength)
            if (ic.setSelection(newPosition, newPosition)) {
                return ic.cursorLensContext()
            }
        }
        val keyCode = if (deltaChars < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(deltaChars).coerceAtMost(12)) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        return ic.cursorLensContext()
    }

    override fun onCursorLineMove(deltaLines: Int): KeyboardView.CursorLensContext? {
        if (isPasswordInput()) return null
        val ic = currentInputConnection ?: return null
        if (deltaLines == 0) return ic.cursorLensContext()
        lastSpaceTapMs = 0L
        // No column info in the extracted text, so line moves always go through key events
        // (mirrors the char-move fallback, same 12-per-call cap).
        val keyCode = if (deltaLines < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
        repeat(kotlin.math.abs(deltaLines).coerceAtMost(12)) { sendDpadKey(keyCode) }
        return ic.cursorLensContext()
    }

    override fun onCursorEdge(home: Boolean): KeyboardView.CursorLensContext? {
        if (isPasswordInput()) return null
        val ic = currentInputConnection ?: return null
        sendDpadKey(if (home) KeyEvent.KEYCODE_MOVE_HOME else KeyEvent.KEYCODE_MOVE_END)
        return ic.cursorLensContext()
    }

    private fun InputConnection.cursorLensContext(): KeyboardView.CursorLensContext? {
        val extracted = getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val text = extracted.text?.toString().orEmpty()
            val pos = extracted.selectionEnd.coerceIn(0, text.length)
            return KeyboardView.CursorLensContext(
                before = text.substring(0, pos),
                after = text.substring(pos),
                position = pos,
                total = text.length
            )
        }
        val before = getTextBeforeCursor(24, 0)?.toString().orEmpty()
        val after = getTextAfterCursor(24, 0)?.toString().orEmpty()
        return KeyboardView.CursorLensContext(before = before, after = after)
    }

    override fun onClipboardRequested() {
        captureSystemClipboard()
        refreshClipboardPanel()
        keyboardView.openClipboardPanel()
    }

    override fun onClipboardPreviewPaste() {
        captureSystemClipboard()
        val item = ClipboardStore.load(this).firstOrNull() ?: return
        playKeyFeedback()
        currentInputConnection?.commitText(item.text, 1)
        refreshSuggestionBarSoon()
    }

    override fun onSettingsRequested() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onClipboardItemSelected(id: String) {
        val item = ClipboardStore.load(this).firstOrNull { it.id == id } ?: return
        currentInputConnection?.commitText(item.text, 1)
        keyboardView.closeClipboardPanel()
    }

    override fun onClipboardItemDelete(id: String) {
        keyboardView.setClipboardItems(ClipboardStore.delete(this, id).toClipboardUiItems())
    }

    override fun onClipboardItemPinToggle(id: String) {
        keyboardView.setClipboardItems(ClipboardStore.togglePinned(this, id).toClipboardUiItems())
    }

    /**
     * Long press on a clipboard entry offers to convert it into a note. Conversion is one-way
     * and otherwise silent, so it confirms first — the same contract as the settings app's
     * `ClipboardSettingsController.confirmConvertToNote`. An IME has no host window token for
     * an AlertDialog, so the confirmation is the in-window card the dictionary composer uses.
     * The clip is never consumed, pinned or not.
     */
    override fun onClipboardItemSaveAsNote(id: String) {
        val clip = ClipboardStore.load(this).firstOrNull { it.id == id } ?: return
        val host = inputWrapper ?: return
        // Close the panel so the keys (and the card above them) are visible; both outcomes
        // reopen it, matching the dictionary composer's flow.
        keyboardView.closeClipboardPanel()
        clipToNoteConfirm?.dismissWithoutSaving()
        clipToNoteConfirm = ClipToNoteConfirmCard(
            context = this,
            host = host,
            keyboard = keyboardView,
            themeColors = keyboardView.resolvePanelThemeColors(),
            request = ClipToNoteRequest(clipId = clip.id, clipText = clip.text),
            onConfirm = { body ->
                clipToNoteConfirm = null
                NotesStore.add(this, title = "", body = body)
                keyboardView.setNotesItems(NotesStore.load(this).toNotesUiItems())
                Toast.makeText(this, "Saved to Notes", Toast.LENGTH_SHORT).show()
                reopenClipboardPanel()
            },
            onCancel = {
                clipToNoteConfirm = null
                reopenClipboardPanel()
            }
        ).also { it.show() }
    }

    private fun reopenClipboardPanel() {
        refreshClipboardPanel()
        keyboardView.openClipboardPanel()
    }

    override fun onNotesRequested() {
        keyboardView.setNotesItems(NotesStore.load(this).toNotesUiItems())
        keyboardView.openNotesPanel()
    }

    override fun onNoteItemSelected(id: String) {
        val note = NotesStore.getById(this, id) ?: return
        if (note.body.isBlank()) return
        playKeyFeedback()
        currentInputConnection?.commitText(note.body, 1)
        keyboardView.closeNotesPanel()
        refreshSuggestionBarSoon()
    }

    override fun onNoteItemDelete(id: String) {
        keyboardView.setNotesItems(NotesStore.delete(this, id).toNotesUiItems())
    }

    override fun onNotesManageRequested() {
        keyboardView.closeNotesPanel()
        // Notes lives in the settings app as a normal section; open it on that tab.
        openSettingsTab(MainActivity.TAB_NOTES)
    }

    /**
     * Opens the settings app on a specific section.
     *
     * NEW_TASK is required from a service context. CLEAR_TOP|SINGLE_TOP make Android
     * deliver the intent to an already-running MainActivity (onNewIntent → tab switch)
     * instead of silently dropping it when the settings task exists — with NEW_TASK
     * alone the old task is brought forward as-is and EXTRA_OPEN_TAB never arrives.
     */
    private fun openSettingsTab(tab: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(MainActivity.EXTRA_OPEN_TAB, tab)
        })
    }

    override fun onNoteCreateRequested() {
        // Close the notes list so the keys are visible, then float the composer above them.
        keyboardView.closeNotesPanel()
        noteComposer?.dismiss()
        noteComposer = NoteComposerPopup(
            context = this,
            anchor = keyboardView,
            themeColors = keyboardView.resolvePanelThemeColors(),
            onSave = { title, body ->
                if (title.isNotBlank() || body.isNotBlank()) {
                    NotesStore.add(this, title, body)
                }
                noteComposer = null
                keyboardView.setNotesItems(NotesStore.load(this).toNotesUiItems())
                keyboardView.openNotesPanel()
            },
            onCancel = {
                noteComposer = null
                keyboardView.openNotesPanel()
            }
        ).also { it.show() }
    }

    override fun onDictionaryAddRequested() {
        playKeyFeedback()
        keyboardView.closeDictionaryPanel()
        dictionaryComposer?.dismiss()
        // The composer is hosted inside the input view (above the keys), so it needs the
        // mirror+keyboard wrapper — see DictionaryComposerPopup's KDoc for why it is not
        // a PopupWindow like the note composer.
        val host = inputWrapper
        Log.d("EvoKBDictionary", "composer requested host=${host != null}")
        if (host == null) return
        dictionaryComposer = DictionaryComposerPopup(
            context = this,
            host = host,
            keyboard = keyboardView,
            themeColors = keyboardView.resolvePanelThemeColors(),
            onSave = { phrase ->
                if (phrase.isNotBlank()) UserPhraseStore.addEntry(this, phrase)
                dictionaryComposer = null
                userPhraseEntries = UserPhraseStore.getEntries(this)
                invalidateSuggestionCache()
                refreshSuggestionBarSoon()
                keyboardView.setDictionaryItems(userPhraseEntries)
                keyboardView.openDictionaryPanel()
            },
            onCancel = {
                dictionaryComposer = null
                keyboardView.openDictionaryPanel()
            }
        ).also { it.show() }
    }

    override fun onDictionaryEntrySelected(entry: String) {
        if (entry.isBlank()) return
        playKeyFeedback()
        keyboardView.closeDictionaryPanel()
        val ic = currentInputConnection ?: return
        ic.commitText("$entry ", 1)
        onContextCommitted("$entry ")
        refreshSuggestionBarSoon()
        updateMirrorInputField()
    }

    private fun noteComposerActive(): Boolean = noteComposer?.isShowing == true

    private fun dictionaryComposerActive(): Boolean = dictionaryComposer?.isShowing == true

    /** Tears down the composers and the clip→note prompt so nothing leaks across IME teardown. */
    private fun dismissComposers() {
        noteComposer?.dismiss()
        noteComposer = null
        dictionaryComposer?.dismiss()
        dictionaryComposer = null
        // Tearing the card down is not an answer to the prompt, so it must not save.
        clipToNoteConfirm?.dismissWithoutSaving()
        clipToNoteConfirm = null
    }

    private fun handleDictionaryComposerKey(composer: DictionaryComposerPopup, key: Char): Boolean {
        when (key) {
            KeyboardView.KEY_BACKSPACE -> composer.backspace()
            KeyboardView.KEY_ENTER, KeyboardView.KEY_NEWLINE -> composer.newline()
            KeyboardView.KEY_SYM -> { /* symbol layer is handled visually in KeyboardView */ }
            KeyboardView.KEY_ARROW_LEFT, KeyboardView.KEY_ARROW_RIGHT,
            KeyboardView.KEY_ARROW_UP, KeyboardView.KEY_ARROW_DOWN -> { /* no cursor nav in the draft */ }
            ' ' -> composer.space()
            else -> composer.append(key)
        }
        return true
    }

    /** Routes a resolved keystroke into the floating note composer instead of the host field. */
    private fun handleComposerKey(composer: NoteComposerPopup, key: Char): Boolean {
        when (key) {
            KeyboardView.KEY_BACKSPACE -> composer.backspace()
            KeyboardView.KEY_ENTER, KeyboardView.KEY_NEWLINE -> composer.newline()
            KeyboardView.KEY_SYM -> { /* symbol layer is handled visually in KeyboardView */ }
            KeyboardView.KEY_ARROW_LEFT, KeyboardView.KEY_ARROW_RIGHT,
            KeyboardView.KEY_ARROW_UP, KeyboardView.KEY_ARROW_DOWN -> { /* no cursor nav in the draft */ }
            ' ' -> composer.space()
            else -> composer.append(key)
        }
        return true
    }

    override fun onDebugOverlayToggle(enabled: Boolean) {
        DebugPrefs.setCalibrationOverlayEnabled(this, enabled)
        keyboardView.showDebugOverlay = enabled
    }

    override fun onDebugTouchesToggle(enabled: Boolean) {
        DebugPrefs.setShowTouches(this, enabled)
        keyboardView.showTouchDots = enabled
    }

    override fun onDoubleSpacePeriodToggle(enabled: Boolean) {
        KeyboardPrefs.setDoubleSpacePeriodEnabled(this, enabled)
        keyboardView.doubleSpacePeriod = enabled
    }

    override fun onInteractionLogToggle(enabled: Boolean) {
        DebugPrefs.setInteractionLogEnabled(this, enabled)
        if (enabled) {
            InteractionLogStore.start(this)
        } else {
            InteractionLogStore.stop(this)
        }
        keyboardView.interactionLogEnabled = enabled
    }

    override fun onFixLastCorrectionRequested() {
        playKeyFeedback()
        if (!smartTypingField()) return
        val ic = currentInputConnection ?: return
        if (undoLastAutocorrect(ic)) {
            Toast.makeText(this, "Correction undone", Toast.LENGTH_SHORT).show()
            updateMirrorInputField()
            refreshSuggestionBarSoon()
            return
        }
        val rawCurrent = currentTokenBeforeCursor(ic).ifBlank { rawWordBeforeCursor(ic) }
        val current = rawCurrent.lowercase().filter { it in 'a'..'z' }
        val badSuggestion = suggestionsFor(rawCurrent.ifBlank { current }).firstOrNull { suggestion ->
            val normalized = suggestion.lowercase().filter { ch -> ch in 'a'..'z' }
            normalized.isNotBlank() && normalized != current
        }
        if (current.isNotBlank() && badSuggestion != null && isSafeForLearning()) {
            if (KeyboardPrefs.adaptiveLearning(this)) {
                personalLearningData = PersonalLearningEngine.recordRejection(personalLearningData, current, badSuggestion)
                KeyboardPrefs.savePersonalLearning(this, personalLearningData)
            }
            suppressAutocorrectForWord = current
            Toast.makeText(this, "Suggestion dismissed", Toast.LENGTH_SHORT).show()
            refreshSuggestionBarSoon()
        } else if (rawCurrent.length in 2..80 && isSafeForLearning()) {
            customDictionaryEntries = KeyboardPrefs.addCustomDictionaryEntry(this, rawCurrent)
            Toast.makeText(this, "Entry added to dictionary", Toast.LENGTH_SHORT).show()
            refreshSuggestionBarSoon()
        } else {
            Toast.makeText(this, "No word or entry to add", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActionBarButton(action: String) {
        playKeyFeedback()
        if (action == KeyboardPrefs.ACTION_DICTIONARY) {
            // Populate before opening, like Notes: without this the panel always opens
            // empty because setDictionaryItems otherwise only runs after a save.
            userPhraseEntries = UserPhraseStore.getEntries(this)
            keyboardView.setDictionaryItems(userPhraseEntries)
            keyboardView.openDictionaryPanel()
            return
        }
        // Parity fallback: KeyboardView routes the action-bar ⌫/Enter buttons through
        // fireKey (the main-key path) before this listener runs, so these branches only
        // serve other dispatch sources. handleKey keeps them composer-aware and identical
        // to the main keys — never raw deleteSurroundingText/performSendAction, which
        // skipped the backspace ladder and the Enter behavior pref.
        if (action == KeyboardPrefs.ACTION_BACKSPACE) {
            handleKey(KeyboardView.KEY_BACKSPACE)
            return
        }
        if (action == KeyboardPrefs.ACTION_ENTER) {
            handleKey(KeyboardView.KEY_ENTER)
            return
        }
        val ic = currentInputConnection ?: return
        when (action) {
            KeyboardPrefs.ACTION_SPACE -> handleSpace(ic)
            KeyboardPrefs.ACTION_INDENT -> handleIndent(ic)
            KeyboardPrefs.ACTION_CALCULATOR -> keyboardView.openCalculatorPanel()
            KeyboardPrefs.ACTION_SPEECH_TO_TEXT -> toggleSpeechToText()
            KeyboardPrefs.ACTION_WRITER -> keyboardView.openWriterPanel()
        }
    }

    private fun toggleSpeechToText() {
        if (isPasswordInput()) {
            Toast.makeText(this, "Speech input is blocked in password fields", Toast.LENGTH_SHORT).show()
            return
        }
        if (!KeyboardPrefs.isSpeechToTextEnabled(this)) {
            Toast.makeText(this, "Speech to text is disabled in EvoKB settings", Toast.LENGTH_SHORT).show()
            return
        }
        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            Toast.makeText(this, "Enable microphone permission in EvoKB settings first", Toast.LENGTH_LONG).show()
            onSettingsRequested()
            return
        }
        val engine = speechEngine ?: WhistleSpeechEngine(this, object : SpeechEngine.Listener {
            override fun onResult(transcript: String) {
                // Local engine delivers only current-session results on the main thread.
                commitSpeechTranscript(transcript)
            }

            override fun onError(code: Int) {
                mainHandler.post {
                    Toast.makeText(this@DriftKeyIME, "Speech input stopped ($code)", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onListeningStarted() {
                mainHandler.post {
                    if (::keyboardView.isInitialized) keyboardView.speechListening = true
                    Toast.makeText(this@DriftKeyIME, "Listening…", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onProcessingChanged(active: Boolean) {
                transcribing = active
                if (::keyboardView.isInitialized) keyboardView.speechProcessing = active
            }

            override fun onListeningStopped() {
                mainHandler.post {
                    if (::keyboardView.isInitialized) keyboardView.speechListening = false
                }
            }

            override fun onRmsChanged(rmsDb: Float) {
                mainHandler.post {
                    if (::keyboardView.isInitialized) keyboardView.pushSpeechAmplitude(rmsDb)
                }
            }
        }).also { speechEngine = it }
        if (engine.isListening()) {
            engine.stopListening()
        } else {
            engine.startListening()
        }
    }

    private fun commitSpeechTranscript(rawTranscript: String) {
        if (isPasswordInput()) {
            Toast.makeText(this, "Speech input is blocked in password fields", Toast.LENGTH_SHORT).show()
            return
        }
        val transcript = SpeechPostProcessor.process(this, rawTranscript).trim()
        if (transcript.isBlank()) return
        val ic = currentInputConnection ?: return
        val before = trustedOrGuardedBefore(ic, 2).orEmpty()
        val prefix = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText(prefix + transcript, 1)
        lastSpaceTapMs = 0L
        lastAutocorrect = null
        suppressAutocorrectForWord = null
        // A dictated transcript is a large external-style insertion; reseed the shadow.
        invalidateInputContext()
        refreshSuggestionBarSoon()
        updateMirrorInputField()
    }

    override fun onCalculatorResultSelected(result: String) {
        playKeyFeedback()
        currentInputConnection?.commitText(result, 1)
    }

    private fun captureSystemClipboard() {
        if (isPasswordInput()) {
            if (::keyboardView.isInitialized) keyboardView.latestClipboardPreview = ""
            cachedClipboardItems = emptyList()
            return
        }
        val manager = clipboardManager ?: getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        // Guard the clipboard read — under heap pressure getPrimaryClip can OOM and crash
        // the entire keyboard. Better to skip the capture than take down the IME.
        val clip = try { manager.primaryClip?.takeIf { it.itemCount > 0 } } catch (oom: OutOfMemoryError) {
            android.util.Log.w("DriftKeyIME", "clipboard read OOM, skipping", oom)
            null
        } catch (t: Throwable) {
            android.util.Log.w("DriftKeyIME", "clipboard read failed: ${t.message}")
            null
        }
        // Respect a source app flagging the copy as sensitive (passwords, OTP codes — Android 13+):
        // never persist those into clipboard history. The key is honored on all API levels.
        val sensitive = clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
        val text = if (sensitive) "" else clip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val items = if (text.isNotBlank()) ClipboardStore.add(this, text) else ClipboardStore.load(this)
        // Cache the loaded items so applyKeyboardPrefs/refreshClipboardPanelFromLoaded don't have
        // to re-parse the JSON store. This was previously parsing up to 120KB of JSON 2–3x per
        // field focus and contributing to OOM under heap pressure.
        cachedClipboardItems = items
        if (::keyboardView.isInitialized) keyboardView.latestClipboardPreview = items.firstOrNull()?.text.orEmpty()
    }

    private fun refreshClipboardPanelFromLoaded() {
        val items = cachedClipboardItems
        if (::keyboardView.isInitialized) {
            keyboardView.latestClipboardPreview = items.firstOrNull()?.text.orEmpty()
            keyboardView.setClipboardItems(items.toClipboardUiItems())
        }
    }

    private fun refreshClipboardPanel() {
        val items = ClipboardStore.load(this)
        keyboardView.latestClipboardPreview = items.firstOrNull()?.text.orEmpty()
        keyboardView.setClipboardItems(items.toClipboardUiItems())
    }

    private fun List<ClipboardStore.ClipItem>.toClipboardUiItems(): List<KeyboardView.ClipboardUiItem> = map {
        KeyboardView.ClipboardUiItem(id = it.id, text = it.text, pinned = it.pinned)
    }

    private fun List<NotesStore.Note>.toNotesUiItems(): List<KeyboardView.NotesUiItem> = map { note ->
        KeyboardView.NotesUiItem(
            id = note.id,
            title = note.displayTitle(),
            preview = note.body.replace(Regex("\\s+"), " ").trim()
        )
    }

    private fun playKeyFeedback() {
        if (KeyboardPrefs.isSoundOnKeypressEnabled(this)) {
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.35f)
        }

        if (!KeyboardPrefs.isVibrateOnKeypressEnabled(this)) return
        val strength = KeyboardPrefs.getVibrationStrength(this)
        if (strength <= 0) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val durationMs = (8L + (strength * 0.12f).toLong()).coerceIn(8L, 20L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amplitude = (35 + strength * 2.2f).toInt().coerceIn(1, 255)
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(durationMs)
        }
    }

    private fun resolveVibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(VIBRATOR_SERVICE) as? Vibrator
    }

    private fun resolveBottomSystemInsetPx(insets: WindowInsets): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Trust the platform's navigation-bar bottom inset exactly. In landscape
            // three-button navigation the nav bar sits on the right edge, so a bottom
            // inset of 0 is valid and must NOT be replaced with a fabricated
            // navigation_bar_height — doing so reserved a fake bottom strip and left
            // the black gap under the Side Dock row stack.
            return insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        }
        // Pre-R has no reliable per-side inset query; keep the historical fallback so
        // a missing/under-reported bottom inset still reserves nav-bar space.
        @Suppress("DEPRECATION")
        val legacyBottom = insets.systemWindowInsetBottom
        return if (legacyBottom > 0) legacyBottom else navigationBarHeightPx()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun navigationBarHeightPx(): Int {
        val resourceId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resourceId > 0) resources.getDimensionPixelSize(resourceId) else 0
    }

}
