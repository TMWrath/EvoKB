package com.tmwrath.evokb

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.ui.DkUi
import com.tmwrath.evokb.data.CalibrationPhrases
import com.tmwrath.evokb.data.CalibrationStore
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.model.TouchModel
import com.tmwrath.evokb.theme.KeyboardThemeStore

class CalibrationActivity : AppCompatActivity(), KeyboardView.CalibrationTapListener {

    private lateinit var progressText: TextView
    private lateinit var phraseText: TextView
    private lateinit var completeText: TextView
    private lateinit var keyboardView: KeyboardView
    private lateinit var actionButton: Button

    private val touchModel = TouchModel()
    private var phraseIndex = 0
    private var charIndex = 0
    private var awaitingSentenceReview = false
    private var calibrationComplete = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calibration)
        applySystemBarPadding(R.id.calibration_root, applyTop = true, applyBottom = true)

        progressText = findViewById(R.id.tv_progress)
        phraseText = findViewById(R.id.tv_phrase)
        completeText = findViewById(R.id.tv_complete)
        keyboardView = findViewById(R.id.keyboard_view)
        actionButton = findViewById(R.id.btn_action)

        // Load existing calibration so this run appends to it rather than replacing it
        CalibrationStore.load(this, touchModel)

        keyboardView.calibrationMode = true
        keyboardView.touchModel = touchModel
        keyboardView.keyboardHeightDp = KeyboardPrefs.getHeightDp(this)
        keyboardView.keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(this)
        keyboardView.keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(this)
        keyboardView.keyRowGapDp = KeyboardPrefs.getRowGapDp(this)
        keyboardView.showNumberRow = KeyboardPrefs.isNumberRowEnabled(this)
        keyboardView.showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(this)
        keyboardView.holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(this)
        keyboardView.widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(this)
        keyboardView.showArrowRow = KeyboardPrefs.isArrowRowEnabled(this)
        keyboardView.showToolbar = KeyboardPrefs.isActionBarEnabled(this)
        keyboardView.showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(this)
        keyboardView.showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(this)
        keyboardView.terminalCommands = KeyboardPrefs.getTerminalCommands(this)
        keyboardView.showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(this)
        keyboardView.scrollingText = KeyboardPrefs.getScrollingTextRowText(this)
        keyboardView.scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(this)
        keyboardView.scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(this).toFloat()
        keyboardView.scrollingTextColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(this))
        keyboardView.scrollingTextBackgroundColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(this))
        keyboardView.scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(this)
        keyboardView.scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(this)
        keyboardView.layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(this)
        keyboardView.actionBarPages = KeyboardPrefs.getActionBarPages(this)
        keyboardView.clipboardButtonPreviewEnabled = KeyboardPrefs.isActionBarClipboardPreviewEnabled(this)
        keyboardView.latestClipboardPreview = "Clipboard preview"
        keyboardView.removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(this)
        keyboardView.symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(this) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(this)

        keyboardView.scrollableSymbolsOrientation = KeyboardPrefs.getScrollableSymbolsOrientation(this)
        keyboardView.scrollableSymbolsAllSymbols = KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(this)
        keyboardView.keyboardTheme = KeyboardThemeStore.load(this)
        keyboardView.spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(this)
        keyboardView.spacebarCustomText = KeyboardPrefs.getSpacebarText(this)
        keyboardView.settingsSpacebarHoldEnabled = KeyboardPrefs.isSpacebarSettingsHoldEnabled(this)
        keyboardView.spacebarHintIconsEnabled = KeyboardPrefs.isSpacebarHintIconsEnabled(this)
        keyboardView.speechToTextSpacebarSectionEnabled = KeyboardPrefs.isSpeechToTextEnabled(this) && KeyboardPrefs.isSpacebarMicSectionEnabled(this)
        keyboardView.symbolKeyEmojiLongPressEnabled = KeyboardPrefs.isSymbolKeyEmojiLongPressEnabled(this)
        keyboardView.webPanelPeriodHoldEnabled = KeyboardPrefs.isWebPanelPeriodHoldEnabled(this)
        keyboardView.spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(this)
        keyboardView.magnetKeysEnabled = KeyboardPrefs.isMagnetKeysEnabled(this)
        keyboardView.magnetStrength = KeyboardPrefs.getMagnetStrength(this)
        keyboardView.calibrationTapListener = this
        actionButton.setOnClickListener { handleActionButton() }

        showCurrentTarget()
    }

    override fun onCalibrationTap(
        tappedKey: Char,
        tapX: Float,
        tapY: Float,
        visualCenterX: Float,
        visualCenterY: Float
    ) {
        if (awaitingSentenceReview || calibrationComplete) return
        val target = currentTarget() ?: return
        val normalizedTarget = target.lowercaseChar()
        if (normalizedTarget == ' ') {
            recordAndAdvance(' ', tapX, tapY)
            return
        }
        if (!normalizedTarget.isLetter()) {
            advanceTarget()
            return
        }

        // Calibration records where the finger landed for the intended letter. If the user
        // taps the wrong visual key, still use the intended key and actual tap coordinates;
        // that is the whole point of learning their drift.
        recordAndAdvance(normalizedTarget, tapX, tapY)
    }

    private fun recordAndAdvance(target: Char, tapX: Float, tapY: Float) {
        val center = keyboardView.getKeyVisualCenter(target) ?: return
        touchModel.recordTap(target, tapX, tapY, center.x, center.y)
        advanceTarget()
    }

    private fun advanceTarget() {
        charIndex++
        skipUnsupportedTargets()
        val phrase = CalibrationPhrases.PHRASES.getOrNull(phraseIndex)
        if (phrase == null || charIndex >= phrase.length) {
            showSentenceReview()
        } else {
            showCurrentTarget()
        }
    }

    private fun skipUnsupportedTargets() {
        val phrase = CalibrationPhrases.PHRASES.getOrNull(phraseIndex) ?: return
        while (charIndex < phrase.length) {
            val c = phrase[charIndex].lowercaseChar()
            if (c == ' ' || c.isLetter()) return
            charIndex++
        }
    }

    private fun showCurrentTarget() {
        skipUnsupportedTargets()
        val phrase = CalibrationPhrases.PHRASES[phraseIndex]
        awaitingSentenceReview = false
        calibrationComplete = false
        progressText.text = getString(
            R.string.calibration_progress,
            phraseIndex + 1,
            CalibrationPhrases.PHRASES.size
        )
        phraseText.text = highlightedPhraseText(phrase, charIndex)
        keyboardView.highlightKey = null
        keyboardView.debugMode = false
        keyboardView.showDebugOverlay = false
        completeText.visibility = View.GONE
        actionButton.setText(R.string.btn_skip)
    }

    private fun highlightedPhraseText(phrase: String, index: Int): SpannableString {
        val span = SpannableString(phrase)
        if (index in phrase.indices) {
            val end = index + 1
            span.setSpan(BackgroundColorSpan(DkUi.ACCENT), index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            span.setSpan(ForegroundColorSpan(Color.BLACK), index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            span.setSpan(StyleSpan(Typeface.BOLD), index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return span
    }

    private fun currentTarget(): Char? {
        if (phraseIndex !in CalibrationPhrases.PHRASES.indices) return null
        val phrase = CalibrationPhrases.PHRASES[phraseIndex]
        return phrase.getOrNull(charIndex)
    }

    private fun showSentenceReview() {
        CalibrationStore.save(this, touchModel)
        awaitingSentenceReview = true
        val finishedPhraseNumber = phraseIndex + 1
        val isLastPhrase = finishedPhraseNumber >= CalibrationPhrases.PHRASES.size
        progressText.text = getString(R.string.calibration_sentence_complete, finishedPhraseNumber)
        phraseText.text = CalibrationPhrases.PHRASES[phraseIndex]
        completeText.visibility = View.VISIBLE
        val prompt = if (isLastPhrase) {
            getString(R.string.calibration_review_prompt_finish)
        } else {
            getString(R.string.calibration_review_prompt_continue)
        }
        completeText.text = touchModel.getCalibrationSummary(keyboardView.getKeyBoundsSnapshot()) + "\n" + prompt
        keyboardView.highlightKey = null
        keyboardView.debugMode = true
        keyboardView.showDebugOverlay = true
        keyboardView.invalidate()
        actionButton.text = if (isLastPhrase) getString(R.string.btn_finish) else getString(R.string.btn_continue)
    }

    private fun handleActionButton() {
        when {
            calibrationComplete -> finish()
            awaitingSentenceReview && phraseIndex >= CalibrationPhrases.PHRASES.lastIndex -> finish()
            awaitingSentenceReview -> continueAfterSentenceReview()
            else -> finish()
        }
    }

    private fun continueAfterSentenceReview() {
        phraseIndex++
        charIndex = 0
        awaitingSentenceReview = false
        if (phraseIndex >= CalibrationPhrases.PHRASES.size) {
            showComplete()
        } else {
            showCurrentTarget()
        }
    }

    private fun showComplete() {
        calibrationComplete = true
        awaitingSentenceReview = false
        phraseText.text = getString(R.string.calibration_complete)
        completeText.visibility = View.VISIBLE
        completeText.text = touchModel.getCalibrationSummary(keyboardView.getKeyBoundsSnapshot())
        keyboardView.highlightKey = null
        keyboardView.debugMode = true
        keyboardView.showDebugOverlay = true
        actionButton.setText(R.string.btn_finish)
    }
}
