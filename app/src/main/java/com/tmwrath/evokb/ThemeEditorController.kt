package com.tmwrath.evokb

import com.tmwrath.evokb.theme.ThemeSection
import com.tmwrath.evokb.keyboard.PanelAnimation
import com.tmwrath.evokb.theme.splitPanels
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.widget.SwitchCompat
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.ColorPickerView
import com.tmwrath.evokb.theme.EffectColors
import com.tmwrath.evokb.theme.FontStore
import com.tmwrath.evokb.theme.KeyStyle
import com.tmwrath.evokb.theme.KeyThemeTokens
import com.tmwrath.evokb.theme.KeyboardTheme
import com.tmwrath.evokb.theme.KeyboardThemeStore
import com.tmwrath.evokb.theme.resolveTypeface
import com.tmwrath.evokb.theme.toThemeColorString
import com.tmwrath.evokb.ui.DkUi
import kotlin.math.roundToInt

class ThemeEditorController(
    private val activity: AppCompatActivity,
    private val fontImportLauncher: ActivityResultLauncher<Array<String>>,
    private val backgroundImageLauncher: ActivityResultLauncher<Array<String>>,
    private val videoLauncher: ActivityResultLauncher<Array<String>>
) : android.content.ContextWrapper(activity) {

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)
    private val layoutInflater get() = activity.layoutInflater
    private val editorPalette get() = (activity as MainActivity).editorPalette
    private val evokbSymbolsTypeface: Typeface by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { Typeface.createFromAsset(activity.assets, "fonts/evokb_symbols.ttf") }
            .getOrElse { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    }
    private val evokbSymbolsRegularTypeface: Typeface by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { Typeface.createFromAsset(activity.assets, "fonts/evokb_symbols_regular.ttf") }
            .getOrElse { evokbSymbolsTypeface }
    }
    private var videoRequest = 0

    private fun selectVideo(source: String?) {
        videoRequest++
        theme = theme.copy(enabled = true, keyboardVideo = source)
        saveThemeAndRefresh()
        refreshKeyboardBackgroundValue()
    }

    fun importVideo(uri: Uri) {
        val request = ++videoRequest
        val before = theme
        Toast.makeText(activity, R.string.video_loading, Toast.LENGTH_SHORT).show()
        kotlin.concurrent.thread(name = "EvoKB clip import") {
            val tmp = runCatching {
                require(uri.scheme == "content")
                val file = java.io.File.createTempFile("clip", ".tmp", noBackupFilesDir)
                try {
                    contentResolver.openInputStream(uri)!!.use { input ->
                        file.outputStream().use { out ->
                            val buffer = ByteArray(65536)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 100L * 1024 * 1024)
                                out.write(buffer, 0, count)
                            }
                        }
                    }
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.path)
                        val w = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toLong()
                        val h = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toLong()
                        require(w > 0 && h > 0 && w * h <= 1920L * 1080)
                        requireNotNull(retriever.getFrameAtTime(0)).recycle()
                    } finally { retriever.release() }
                    file
                } catch (ex: Throwable) { file.delete(); throw ex }
            }.getOrNull()
            activity.runOnUiThread {
                if (activity.isDestroyed || activity.isFinishing || request != videoRequest || before != theme) {
                    tmp?.delete()
                } else if (tmp != null && tmp.renameTo(java.io.File(noBackupFilesDir, "background.mp4"))) {
                    selectVideo("local:" + java.util.UUID.randomUUID())
                } else {
                    tmp?.delete()
                    Toast.makeText(activity, R.string.video_invalid, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun handleBackgroundImageResult(uri: Uri?) {
        uri ?: return
        if (theme.adaptiveColorsEnabled) {
            Toast.makeText(this, R.string.theme_background_disabled_adaptive, Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val draft = theme.copy(
            enabled = true,
            keyboardVideo = null,
            keyboardBackgroundImageUri = uri.toString(),
            keyboardBackgroundImageScale = 1.0f,
            keyboardBackgroundImageOffsetX = 0.5f,
            keyboardBackgroundImageOffsetY = 0.5f
        )
        showBackgroundImageEditor(draft)
    }

    private fun showBackgroundImageEditor(initialDraft: KeyboardTheme) {
        var draft = initialDraft
        var applied = false
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val previewView = KeyboardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(360)
            )
            themeEditorMode = true
            keyboardHeightDp = KeyboardPrefs.getHeightDp(activity)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(activity)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(activity)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(activity)
            suggestionBarEnabled = true
            suggestionBarAlwaysShown = true
            suggestions = listOf("crop", "resize", "preview")
            showToolbar = KeyboardPrefs.isActionBarEnabled(activity)
            showEmojiBar = false
            showTerminalBar = false
            showScrollingTextRow = false
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(activity)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(activity)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(activity)
            showArrowRow = KeyboardPrefs.isArrowRowEnabled(activity)
            symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(activity) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(activity)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
            rgbEffectSpeed = KeyboardPrefs.getRgbEffectSpeed(activity)
            keyboardTheme = draft
        }
        container.addView(previewView)

        val hint = TextView(this).apply {
            text = getString(R.string.theme_background_editor_hint)
            setTextColor(DkUi.TEXT_SECONDARY)
            textSize = 12f
            setPadding(0, dp(10), 0, dp(4))
        }
        container.addView(hint)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(controls)

        fun updatePreview(next: KeyboardTheme) {
            draft = next
            previewView.keyboardTheme = draft
            previewView.invalidate()
        }

        fun addSlider(label: String, valueText: (Int) -> String, max: Int, initial: Int, livePreview: Boolean = true, onChanged: (Int) -> KeyboardTheme) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            val title = TextView(this).apply {
                text = label
                setTextColor(DkUi.TEXT_PRIMARY)
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val value = TextView(this).apply {
                text = valueText(initial)
                setTextColor(DkUi.TEXT_SECONDARY)
                textSize = 12f
            }
            row.addView(title)
            row.addView(value)
            controls.addView(row)
            controls.addView(SeekBar(this).apply {
                this.max = max
                progress = initial.coerceIn(0, max)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        value.text = valueText(progress)
                        val next = onChanged(progress)
                        if (livePreview) {
                            updatePreview(next)
                        } else {
                            draft = next
                        }
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        updatePreview(onChanged(seekBar?.progress ?: progress))
                    }
                })
            })
        }

        addSlider(
            getString(R.string.theme_background_image_scale_label),
            { "${(50 + it).coerceIn(50, 300)}%" },
            max = 250,
            initial = ((draft.keyboardBackgroundImageScale.coerceIn(0.5f, 3.0f) - 0.5f) * 100f).roundToInt()
        ) { progress -> draft.copy(keyboardBackgroundImageScale = (0.5f + progress / 100f).coerceIn(0.5f, 3.0f)) }

        addSlider(
            getString(R.string.theme_background_image_offset_x_label),
            { "$it%" },
            max = 100,
            initial = (draft.keyboardBackgroundImageOffsetX.coerceIn(0f, 1f) * 100f).roundToInt()
        ) { progress -> draft.copy(keyboardBackgroundImageOffsetX = (progress / 100f).coerceIn(0f, 1f)) }

        addSlider(
            getString(R.string.theme_background_image_offset_y_label),
            { "$it%" },
            max = 100,
            initial = (draft.keyboardBackgroundImageOffsetY.coerceIn(0f, 1f) * 100f).roundToInt()
        ) { progress -> draft.copy(keyboardBackgroundImageOffsetY = (progress / 100f).coerceIn(0f, 1f)) }

        addSlider(
            getString(R.string.theme_background_blur_label),
            { "$it" },
            max = 25,
            initial = draft.keyboardBackgroundImageBlur.coerceIn(0, 25),
            livePreview = true
        ) { progress -> draft.copy(keyboardBackgroundImageBlur = progress.coerceIn(0, 25)) }

        val overlayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(2))
        }
        val overlayLabel = TextView(this).apply {
            text = getString(R.string.theme_background_overlay_color_label)
            setTextColor(DkUi.TEXT_PRIMARY)
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val overlayButton = Button(this).apply {
            text = draft.keyboardBackgroundOverlayColor?.toThemeColorString() ?: getString(R.string.theme_color_default)
            setOnClickListener {
                showColorPicker(getString(R.string.theme_background_overlay_color_label), draft.keyboardBackgroundOverlayColor) { color ->
                    draft = draft.copy(keyboardBackgroundOverlayColor = color)
                    text = color?.toThemeColorString() ?: getString(R.string.theme_color_default)
                    updatePreview(draft)
                }
            }
        }
        overlayRow.addView(overlayLabel)
        overlayRow.addView(overlayButton)
        controls.addView(overlayRow)

        addSlider(
            getString(R.string.theme_background_overlay_opacity_label),
            { "$it%" },
            max = 100,
            initial = draft.keyboardBackgroundOverlayOpacity.coerceIn(0, 100)
        ) { progress -> draft.copy(keyboardBackgroundOverlayOpacity = progress.coerceIn(0, 100)) }

        val dialog = editorDialog(activity,editorPalette,getString(R.string.theme_background_editor_title),
            container,R.string.theme_background_editor_apply) {
            applied = true
            theme = draft
            saveThemeAndRefresh()
            refreshKeyboardBackgroundValue()
            refreshSelectedControls()
            Toast.makeText(this, R.string.theme_background_image_selected, Toast.LENGTH_SHORT).show()
        }
        dialog.setOnDismissListener {
            previewView.clearBackgroundImageCache()
            if (!applied && initialDraft.keyboardBackgroundImageUri != theme.keyboardBackgroundImageUri) {
                runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(initialDraft.keyboardBackgroundImageUri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }

        dialog.show()
    }

    fun handleFontImportResult(uri: Uri?) {
        uri ?: return
        runCatching {
            val fonts = FontStore.importFonts(this, uri, displayNameForUri(uri))
            val firstFont = fonts.first()
            val stored = FontStore.storedValueFor(firstFont.path)
            if (importFontForGlobal) {
                setGlobalFont(stored)
            } else {
                updateSelectedStyle { it.copy(fontFamily = stored) }
                refreshSelectedControls()
            }
            val message = if (fonts.size == 1) {
                if (importFontForGlobal) getString(R.string.theme_global_font_applied, firstFont.name) else getString(R.string.theme_font_imported, firstFont.name)
            } else {
                if (importFontForGlobal) "Imported ${fonts.size} fonts. Applied ${firstFont.name} globally." else "Imported ${fonts.size} fonts. Applied ${firstFont.name}."
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, R.string.theme_font_import_failed, Toast.LENGTH_SHORT).show()
        }.also {
            importFontForGlobal = false
        }
    }

    private lateinit var preview: KeyboardView
    private lateinit var optionsPanel: LinearLayout
    private lateinit var selectedLabel: TextView
    private lateinit var tokenLabel: TextView
    private lateinit var scrollingTextThemeContainer: LinearLayout
    private lateinit var holdSymbolThemeContainer: LinearLayout
    private lateinit var keyboardBackgroundValue: TextView
    private lateinit var keyHintColorValue: TextView
    private lateinit var cursorLensColorValue: TextView
    private lateinit var allKeyFillValue: TextView
    private lateinit var allKeyBorderValue: TextView
    private lateinit var allKeyBorderWidthSeek: SeekBar
    private lateinit var allKeyBorderWidthValue: TextView
    private lateinit var allKeyTextColorValue: TextView
    private lateinit var allKeyPressedValue: TextView
    private lateinit var symbolKeyPickerContainer: View
    private lateinit var symbolKeyScroll: ScrollView
    private lateinit var symbolKeyGrid: GridLayout
    private lateinit var globalFontValue: TextView
    private lateinit var spacebarTextContainer: View
    private lateinit var spacebarTextSwitch: SwitchCompat
    private lateinit var spacebarTextInput: EditText
    private lateinit var spacebarTextSizeSeek: SeekBar
    private lateinit var spacebarTextSizeValue: TextView
    private lateinit var spacebarFeedbackColorValue: TextView
    private lateinit var spacebarWaveformColorValue: TextView
    private lateinit var suggestionBarBackgroundContainer: LinearLayout
    private lateinit var suggestionBarBackgroundValue: TextView
    private lateinit var actionBarBackgroundContainer: LinearLayout
    private lateinit var actionBarBackgroundValue: TextView
    private lateinit var emojiBarBackgroundContainer: LinearLayout
    private lateinit var emojiBarBackgroundValue: TextView
    private lateinit var numberRowBackgroundContainer: LinearLayout
    private lateinit var numberRowBackgroundValue: TextView
    private lateinit var arrowRowBackgroundContainer: LinearLayout
    private lateinit var arrowRowBackgroundValue: TextView
    private lateinit var scrollingTextRowBackgroundContainer: LinearLayout
    private lateinit var scrollingTextRowBackgroundValue: TextView
    private lateinit var fillValue: TextView
    private lateinit var pressedValue: TextView
    private lateinit var textValue: TextView
    private lateinit var borderValue: TextView
    private lateinit var borderSeek: SeekBar
    private lateinit var borderWidthValue: TextView
    private lateinit var fontSizeSeek: SeekBar
    private lateinit var fontSizeValue: TextView
    private lateinit var letterSpacingSeek: SeekBar
    private lateinit var letterSpacingValue: TextView
    private lateinit var fontValue: TextView
    private lateinit var keyBordersSwitch: SwitchCompat
    private lateinit var globalKeyCaps3dSwitch: SwitchCompat
    private lateinit var horrorKeyEffectSwitch: SwitchCompat
    private lateinit var aresKeyEffectSwitch: SwitchCompat
    private lateinit var signalLossKeyEffectSwitch: SwitchCompat
    private lateinit var encryptedKeyEffectSwitch: SwitchCompat
    private lateinit var rgbKeyEffectSwitch: SwitchCompat
    private lateinit var rgbSpeedSeek: SeekBar
    private lateinit var rgbSpeedValue: TextView
    private lateinit var rgbSpeedDesc: TextView
    private lateinit var livingKeyEffectSwitch: SwitchCompat
    private lateinit var breathingSwitch: SwitchCompat
    private lateinit var breathingSpeed: SeekBar
    private lateinit var penumbraKeyEffectSwitch: SwitchCompat
    private lateinit var keyCaps3dSwitch: SwitchCompat
    private lateinit var boldSwitch: SwitchCompat
    private lateinit var italicSwitch: SwitchCompat

    private var theme: KeyboardTheme = KeyboardTheme.default()
    private var selectedToken: String? = null
    private var suppressControlEvents = false
    private var importFontForGlobal = false

    fun bind() {
        preview = findViewById(R.id.theme_editor_keyboard_preview)
        optionsPanel = findViewById(R.id.theme_editor_options_panel)
        selectedLabel = findViewById(R.id.tv_theme_editor_selected_key)
        tokenLabel = findViewById(R.id.tv_theme_editor_token)
        keyboardBackgroundValue = findViewById(R.id.tv_theme_keyboard_background_value)
        keyHintColorValue = findViewById(R.id.tv_theme_key_hint_color_value)
        cursorLensColorValue = findViewById(R.id.tv_theme_cursor_lens_color_value)
        allKeyFillValue = findViewById(R.id.tv_theme_all_key_fill_value)
        allKeyBorderValue = findViewById(R.id.tv_theme_all_key_border_value)
        allKeyBorderWidthSeek = findViewById(R.id.seek_theme_all_key_border_width)
        allKeyBorderWidthValue = findViewById(R.id.tv_theme_all_key_border_width_value)
        allKeyTextColorValue = findViewById(R.id.tv_theme_all_key_text_color_value)
        allKeyPressedValue = findViewById(R.id.tv_theme_all_key_pressed_value)
        symbolKeyPickerContainer = findViewById(R.id.theme_symbol_key_picker_container)
        symbolKeyScroll = findViewById(R.id.theme_symbol_key_scroll)
        symbolKeyGrid = findViewById(R.id.theme_symbol_key_grid)
        globalFontValue = findViewById(R.id.tv_theme_global_font_value)
        spacebarTextContainer = findViewById(R.id.theme_spacebar_text_container)
        spacebarTextSwitch = findViewById(R.id.sw_theme_spacebar_text_enabled)
        spacebarTextInput = findViewById(R.id.et_theme_spacebar_text)
        spacebarTextSizeSeek = findViewById(R.id.seek_theme_spacebar_text_size)
        spacebarTextSizeValue = findViewById(R.id.tv_theme_spacebar_text_size_value)
        spacebarFeedbackColorValue = findViewById(R.id.tv_theme_spacebar_feedback_color_value)
        spacebarWaveformColorValue = findViewById(R.id.tv_theme_spacebar_waveform_color_value)
        suggestionBarBackgroundContainer = findViewById(R.id.theme_suggestion_bar_background_container)
        suggestionBarBackgroundValue = findViewById(R.id.tv_theme_suggestion_bar_background_value)
        actionBarBackgroundContainer = findViewById(R.id.theme_action_bar_background_container)
        actionBarBackgroundValue = findViewById(R.id.tv_theme_action_bar_background_value)
        emojiBarBackgroundContainer = findViewById(R.id.theme_emoji_bar_background_container)
        emojiBarBackgroundValue = findViewById(R.id.tv_theme_emoji_bar_background_value)
        numberRowBackgroundContainer = findViewById(R.id.theme_number_row_background_container)
        numberRowBackgroundValue = findViewById(R.id.tv_theme_number_row_background_value)
        arrowRowBackgroundContainer = findViewById(R.id.theme_arrow_row_background_container)
        arrowRowBackgroundValue = findViewById(R.id.tv_theme_arrow_row_background_value)
        scrollingTextRowBackgroundContainer = findViewById(R.id.theme_scrolling_text_row_background_container)
        scrollingTextRowBackgroundValue = findViewById(R.id.tv_theme_scrolling_text_row_background_value)
        fillValue = findViewById(R.id.tv_theme_fill_color_value)
        pressedValue = findViewById(R.id.tv_theme_pressed_color_value)
        textValue = findViewById(R.id.tv_theme_text_color_value)
        borderValue = findViewById(R.id.tv_theme_border_color_value)
        borderSeek = findViewById(R.id.seek_theme_border_width)
        borderWidthValue = findViewById(R.id.tv_theme_border_width_value)
        fontSizeSeek = findViewById(R.id.seek_theme_font_size)
        fontSizeValue = findViewById(R.id.tv_theme_font_size_value)
        letterSpacingSeek = findViewById(R.id.seek_theme_letter_spacing)
        letterSpacingValue = findViewById(R.id.tv_theme_letter_spacing_value)
        fontValue = findViewById(R.id.tv_theme_font_value)
        keyBordersSwitch = findViewById(R.id.sw_theme_key_borders)
        globalKeyCaps3dSwitch = findViewById(R.id.sw_theme_global_key_caps_3d)
        horrorKeyEffectSwitch = findViewById(R.id.sw_theme_horror_key_effect)
        aresKeyEffectSwitch = findViewById(R.id.sw_theme_ares_key_effect)
        signalLossKeyEffectSwitch = findViewById(R.id.sw_theme_signal_loss_key_effect)
        encryptedKeyEffectSwitch = findViewById(R.id.sw_theme_encrypted_key_effect)
        rgbKeyEffectSwitch = findViewById(R.id.sw_theme_rgb_key_effect)
        rgbSpeedSeek = findViewById(R.id.seek_theme_rgb_speed)
        rgbSpeedValue = findViewById(R.id.tv_theme_rgb_speed_value)
        rgbSpeedDesc = findViewById(R.id.tv_theme_rgb_speed_desc)
        livingKeyEffectSwitch = findViewById(R.id.sw_theme_living_key_effect)
        breathingSwitch = findViewById(R.id.sw_theme_breathing_key_effect)
        breathingSpeed = findViewById(R.id.breathing_speed)
        penumbraKeyEffectSwitch = findViewById(R.id.sw_theme_penumbra_key_effect)
        keyCaps3dSwitch = findViewById(R.id.sw_theme_key_caps_3d)
        boldSwitch = findViewById(R.id.sw_theme_bold)
        italicSwitch = findViewById(R.id.sw_theme_italic)

        borderSeek.max = 8
        allKeyBorderWidthSeek.max = 8
        fontSizeSeek.max = 30 // 0 = default, 1..30 -> 10sp..39sp
        letterSpacingSeek.max = 51 // 0 = default, 1..51 -> -0.10em..+0.40em
        spacebarTextSizeSeek.max = KeyboardPrefs.MAX_SPACEBAR_TEXT_SIZE_SP - KeyboardPrefs.MIN_SPACEBAR_TEXT_SIZE_SP
        rgbSpeedSeek.max = KeyboardPrefs.MAX_RGB_EFFECT_SPEED - KeyboardPrefs.MIN_RGB_EFFECT_SPEED
        setupGestureTrailUi()
        setupThemeSectionTabs()

        theme = KeyboardThemeStore.load(this).splitPanels()
        spacebarTextSwitch.isChecked = KeyboardPrefs.isSpacebarTextEnabled(this)
        spacebarTextInput.setText(KeyboardPrefs.getSpacebarText(this))
        refreshSpacebarTextSizeControl()
        keyBordersSwitch.isChecked = theme.globalKeyStyle.fillColor?.let { Color.alpha(it) > 0 } == true
        globalKeyCaps3dSwitch.isChecked = false
        horrorKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS
        aresKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS
        signalLossKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
        encryptedKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ENCRYPTED_KEYS
        rgbKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        refreshRgbSpeedUi()
        livingKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        penumbraKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_PENUMBRA_KEYS
        refreshBreathing()
        refreshKeyboardBackgroundValue()
        refreshAllKeyFillValue()
        refreshAllKeyBorderValue()
        refreshAllKeyTextColorValue()
        refreshAllKeyPressedValue()
        refreshKeyHintColorValue()
        refreshCursorLensColorValue()
        refreshGlobalFontValue()
        setupPreview()
        clearPreviewSelection()
        setupSymbolPanelKeyPicker()
        setupControls()
        setupEffectColorControls()
        scrollingTextThemeContainer = createScrollingTextThemePanel()
        optionsPanel.addView(scrollingTextThemeContainer)
        holdSymbolThemeContainer = createHoldSymbolThemePanel()
        optionsPanel.addView(holdSymbolThemeContainer)

        findViewById<Button>(R.id.btn_theme_clear_key).setOnClickListener {
            val token = selectedToken ?: return@setOnClickListener
            val tokensToRemove = mutableSetOf(token)
            if (token == KeyThemeTokens.SPACE) {
                tokensToRemove += KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK
                tokensToRemove += KeyThemeTokens.SPACEBAR_WAVEFORM
            }
            holdPopupTargetFromToken(token)?.let { tokensToRemove += it.holdToken }
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { tokensToRemove.forEach { remove(it) } }
            )
            if (token == KeyThemeTokens.SPACE) {
                KeyboardPrefs.setSpacebarTextEnabled(this, KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_ENABLED)
                KeyboardPrefs.setSpacebarText(this, KeyboardPrefs.DEFAULT_SPACEBAR_TEXT)
                KeyboardPrefs.setSpacebarTextSizeSp(this, KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_SIZE_SP)
                suppressControlEvents = true
                spacebarTextSwitch.isChecked = KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_ENABLED
                spacebarTextInput.setText(KeyboardPrefs.DEFAULT_SPACEBAR_TEXT)
                suppressControlEvents = false
                refreshSpacebarTextSizeControl()
                preview.spacebarCustomTextEnabled = KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_ENABLED
                preview.spacebarCustomText = KeyboardPrefs.DEFAULT_SPACEBAR_TEXT
                preview.spacebarCustomTextSizeSp = KeyboardPrefs.DEFAULT_SPACEBAR_TEXT_SIZE_SP
            }
            saveThemeAndRefresh()
            loadStyleIntoControls(token)
            Toast.makeText(this, R.string.theme_key_cleared, Toast.LENGTH_SHORT).show()
        }
    }

    fun resetThemeSettings() {
        KeyboardThemeStore.reset(activity)
        KeyboardPrefs.resetThemeAppearance(activity)
        theme = KeyboardTheme.default()
        selectedToken = null
        optionsPanel.visibility = View.GONE
        spacebarTextContainer.visibility = View.GONE
        if (::suggestionBarBackgroundContainer.isInitialized) suggestionBarBackgroundContainer.visibility = View.GONE
        if (::actionBarBackgroundContainer.isInitialized) actionBarBackgroundContainer.visibility = View.GONE
        if (::emojiBarBackgroundContainer.isInitialized) emojiBarBackgroundContainer.visibility = View.GONE
        if (::numberRowBackgroundContainer.isInitialized) numberRowBackgroundContainer.visibility = View.GONE
        if (::arrowRowBackgroundContainer.isInitialized) arrowRowBackgroundContainer.visibility = View.GONE
        if (::scrollingTextRowBackgroundContainer.isInitialized) scrollingTextRowBackgroundContainer.visibility = View.GONE
        selectedLabel.setText(R.string.theme_editor_no_selection)
        preview.selectedThemeToken = null
        preview.spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(activity)
        preview.spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
        preview.spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
        refreshPreviewScrollingText()
        preview.keyboardTheme = theme
        suppressControlEvents = true
        spacebarTextSwitch.isChecked = KeyboardPrefs.isSpacebarTextEnabled(activity)
        spacebarTextInput.setText(KeyboardPrefs.getSpacebarText(activity))
        refreshSpacebarTextSizeControl()
        keyBordersSwitch.isChecked = theme.globalKeyStyle.fillColor?.let { Color.alpha(it) > 0 } == true
        globalKeyCaps3dSwitch.isChecked = false
        horrorKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS
        aresKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS
        signalLossKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
        encryptedKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ENCRYPTED_KEYS
        rgbKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        refreshRgbSpeedUi()
        findViewById<RadioGroup>(R.id.group_effect_animation).check(R.id.radio_effect_animation_balanced)
        preview.effectFrameDelayMs = KeyboardPrefs.effectAnimationFrameDelayMs(activity)
        livingKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        penumbraKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_PENUMBRA_KEYS
        refreshBreathing()
        refreshKeyboardBackgroundValue()
        refreshAllKeyFillValue()
        refreshAllKeyBorderValue()
        refreshAllKeyTextColorValue()
        refreshAllKeyPressedValue()
        refreshKeyHintColorValue()
        refreshCursorLensColorValue()
        refreshGlobalFontValue()
        refreshGestureTrailUi()
        refreshPreviewScrollingText()
        if (::scrollingTextThemeContainer.isInitialized) {
            (scrollingTextThemeContainer.parent as? LinearLayout)?.removeView(scrollingTextThemeContainer)
            scrollingTextThemeContainer = createScrollingTextThemePanel()
            optionsPanel.addView(scrollingTextThemeContainer)
        }
        if (::holdSymbolThemeContainer.isInitialized) {
            (holdSymbolThemeContainer.parent as? LinearLayout)?.removeView(holdSymbolThemeContainer)
            holdSymbolThemeContainer = createHoldSymbolThemePanel()
            optionsPanel.addView(holdSymbolThemeContainer)
        }
        suppressControlEvents = false
        if (showingGlobal) renderSection(null) else currentSection?.let { renderSection(it) }
        Toast.makeText(activity, R.string.theme_all_reset, Toast.LENGTH_SHORT).show()
    }

    fun clearPreviewSelection() {
        selectedToken = null
        preview.selectedThemeToken = null
        selectedLabel.setText(R.string.theme_editor_no_selection)
        tokenLabel.text = ""
        optionsPanel.visibility = View.GONE
        spacebarTextContainer.visibility = View.GONE
        if (::suggestionBarBackgroundContainer.isInitialized) suggestionBarBackgroundContainer.visibility = View.GONE
        if (::actionBarBackgroundContainer.isInitialized) actionBarBackgroundContainer.visibility = View.GONE
        if (::emojiBarBackgroundContainer.isInitialized) emojiBarBackgroundContainer.visibility = View.GONE
        if (::numberRowBackgroundContainer.isInitialized) numberRowBackgroundContainer.visibility = View.GONE
        if (::arrowRowBackgroundContainer.isInitialized) arrowRowBackgroundContainer.visibility = View.GONE
        if (::scrollingTextRowBackgroundContainer.isInitialized) scrollingTextRowBackgroundContainer.visibility = View.GONE
        if (::scrollingTextThemeContainer.isInitialized) scrollingTextThemeContainer.visibility = View.GONE
        if (::holdSymbolThemeContainer.isInitialized) holdSymbolThemeContainer.visibility = View.GONE
        preview.invalidate()
    }

    private fun setupPreview() {
        preview.apply {
            themeEditorMode = true
            selectedThemeToken = null
            keyboardHeightDp = KeyboardPrefs.getHeightDp(activity)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(activity)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(activity)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(activity)
            suggestionBarEnabled = true
            suggestionBarAlwaysShown = true
            suggestions = listOf("hello", "help", "helium")
            showToolbar = KeyboardPrefs.isActionBarEnabled(activity)
            showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(activity)
            showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(activity)
            terminalCommands = KeyboardPrefs.getTerminalCommands(activity)
            showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(activity)
            scrollingText = KeyboardPrefs.getScrollingTextRowText(activity)
            scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(activity)
            scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(activity).toFloat()
            scrollingTextColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(activity))
            scrollingTextBackgroundColor = android.graphics.Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(activity))
            scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(activity)
            scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(activity)
            emojiFavorites = KeyboardPrefs.getEmojiFavorites(activity)
            layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(activity)
            actionBarPages = KeyboardPrefs.getActionBarPages(activity)
            clipboardButtonPreviewEnabled = KeyboardPrefs.isActionBarClipboardPreviewEnabled(activity)
            latestClipboardPreview = "Clipboard preview"
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(activity)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(activity)
            holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(activity)
            customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(activity)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(activity)
            showArrowRow = KeyboardPrefs.isArrowRowEnabled(activity)
            symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(activity) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(activity)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
            rgbEffectSpeed = KeyboardPrefs.getRgbEffectSpeed(activity)
            effectFrameDelayMs = KeyboardPrefs.effectAnimationFrameDelayMs(activity)
            keyboardTheme = theme
            themeSelectionListener = { token, label ->
                if (!theme.adaptiveColorsEnabled) {
                    selectedToken = token
                    selectedLabel.text = getString(R.string.theme_editor_selected, label)
                    tokenLabel.text = getString(R.string.theme_token_value, token)
                    optionsPanel.visibility = View.VISIBLE
                    scrollToThemeSection()
                    loadStyleIntoControls(token)
                } else {
                    // Adaptive mode locks per-key preview editing. KeyboardView briefly
                    // selects the tapped token before notifying us, so explicitly clear
                    // the visual highlight and keep the options panel closed.
                    selectedToken = null
                    preview.selectedThemeToken = null
                    selectedLabel.setText(R.string.theme_editor_no_selection)
                    tokenLabel.text = ""
                    optionsPanel.visibility = View.GONE
                    spacebarTextContainer.visibility = View.GONE
                    if (::suggestionBarBackgroundContainer.isInitialized) suggestionBarBackgroundContainer.visibility = View.GONE
                    if (::actionBarBackgroundContainer.isInitialized) actionBarBackgroundContainer.visibility = View.GONE
                    if (::emojiBarBackgroundContainer.isInitialized) emojiBarBackgroundContainer.visibility = View.GONE
                    if (::numberRowBackgroundContainer.isInitialized) numberRowBackgroundContainer.visibility = View.GONE
                    if (::arrowRowBackgroundContainer.isInitialized) arrowRowBackgroundContainer.visibility = View.GONE
                    if (::scrollingTextRowBackgroundContainer.isInitialized) scrollingTextRowBackgroundContainer.visibility = View.GONE
                    if (::scrollingTextThemeContainer.isInitialized) scrollingTextThemeContainer.visibility = View.GONE
                }
            }
        }
    }

    private fun setupSymbolPanelKeyPicker() {
        symbolKeyGrid.removeAllViews()
        symbolPanelThemeSymbols().forEach { symbol ->
            symbolKeyGrid.addView(symbolThemeButton(symbol))
        }
        symbolKeyScroll.isNestedScrollingEnabled = true
        symbolKeyScroll.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> view.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        refreshSymbolKeyPickerEnabled()
        refreshSymbolPanelKeyPreviews()
    }

    private fun symbolThemeButton(symbol: String): Button = Button(this).apply {
        tag = symbol
        text = symbol
        minWidth = 0
        minHeight = 0
        minimumWidth = 0
        minimumHeight = 0
        setPadding(dp(6), dp(4), dp(6), dp(4))
        isAllCaps = false
        layoutParams = GridLayout.LayoutParams().apply {
            width = 0
            height = dp(42)
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        applySymbolButtonPreview(this, symbol)
        setOnClickListener {
            if (theme.adaptiveColorsEnabled) {
                preview.selectedThemeToken = null
                Toast.makeText(this@ThemeEditorController, R.string.theme_background_disabled_adaptive, Toast.LENGTH_SHORT).show()
            } else {
                val token = KeyThemeTokens.symbol(symbol)
                preview.selectedThemeToken = token
                preview.themeSelectionListener?.invoke(token, symbol)
            }
        }
    }

    private fun symbolPanelThemeSymbols(): List<String> = KeyboardView.allKeyboardSymbolsForTheme()

    private fun resolveThemeSymbolTypeface(symbol: String, fallback: Typeface): Typeface = when {
        symbol.codePoints().toArray().any { it in 0x2190..0x21FF } -> evokbSymbolsRegularTypeface
        symbol.isNotBlank() -> evokbSymbolsTypeface
        else -> fallback
    }

    private fun refreshSymbolPanelKeyPreviews() {
        if (!::symbolKeyGrid.isInitialized) return
        for (i in 0 until symbolKeyGrid.childCount) {
            val button = symbolKeyGrid.getChildAt(i) as? Button ?: continue
            val symbol = button.tag as? String ?: button.text?.toString().orEmpty()
            applySymbolButtonPreview(button, symbol)
        }
    }

    private fun applySymbolButtonPreview(button: Button, symbol: String) {
        val token = KeyThemeTokens.symbol(symbol)
        val keyboardBg = theme.keyboardBackgroundColor ?: Color.parseColor("#FF101010")
        val style = (theme.perKeyStyles[token] ?: KeyStyle()).mergedWith(theme.styleFor(ThemeSection.SYMBOLS.token))
        val defaultFill = if (theme.adaptiveColorsEnabled) adaptiveKeyFillPreview(keyboardBg) else theme.globalKeyStyle.fillColor ?: Color.parseColor("#FF151515")
        val fill = style.fillColor ?: defaultFill
        val borderColor = style.borderColor ?: if (isDarkColor(fill)) Color.parseColor("#44FFFFFF") else Color.parseColor("#33000000")
        val borderWidthDp = (style.borderWidthDp ?: 1f).coerceAtLeast(0f)
        button.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(fill)
            if (borderWidthDp > 0f) setStroke(dp(borderWidthDp.roundToInt().coerceAtLeast(1)), borderColor)
        }
        button.setTextColor(style.textColor ?: if (isDarkColor(fill)) Color.WHITE else Color.parseColor("#FF111827"))
        button.textSize = style.fontSizeSp ?: 16f
        button.typeface = resolveThemeSymbolTypeface(symbol, style.resolveTypeface(Typeface.DEFAULT_BOLD))
        button.letterSpacing = style.letterSpacingEm ?: 0f
    }

    private fun adaptiveKeyFillPreview(background: Int): Int = if (isDarkColor(background)) {
        Color.parseColor("#FF171717")
    } else {
        Color.parseColor("#FFEFF1F5")
    }

    private fun refreshSymbolKeyPickerEnabled() {
        if (!::symbolKeyPickerContainer.isInitialized) return
        val enabled = !theme.adaptiveColorsEnabled
        symbolKeyPickerContainer.alpha = if (enabled) 1f else 0.45f
        setEnabledRecursive(symbolKeyPickerContainer, enabled)
    }

    private fun setEnabledRecursive(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) setEnabledRecursive(view.getChildAt(i), enabled)
        }
    }

    private fun setupControls() {

        findViewById<Button>(R.id.btn_pick_suggestion_bar_background).setOnClickListener {
            val current = theme.perKeyStyles[KeyThemeTokens.SUGGESTION_BAR_BACKGROUND] ?: KeyStyle()
            showColorPicker("Suggestion bar background", current.fillColor, allowAlpha = true) { color ->
                theme = theme.copy(
                    enabled = true,
                    perKeyStyles = theme.perKeyStyles.toMutableMap().apply {
                        put(KeyThemeTokens.SUGGESTION_BAR_BACKGROUND, current.copy(fillColor = color))
                    }
                )
                saveThemeAndRefresh()
                refreshSuggestionBarBackgroundValue()
            }
        }

        findViewById<Button>(R.id.btn_clear_suggestion_bar_background).setOnClickListener {
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(KeyThemeTokens.SUGGESTION_BAR_BACKGROUND) }
            )
            saveThemeAndRefresh()
            refreshSuggestionBarBackgroundValue()
        }

        findViewById<Button>(R.id.btn_pick_cursor_lens_color).setOnClickListener {
            showColorPicker(getString(R.string.theme_cursor_lens_color_label), theme.cursorLensColor, allowAlpha = true) { color ->
                theme = theme.copy(enabled = true, cursorLensColor = color)
                saveThemeAndRefresh()
                refreshCursorLensColorValue()
            }
        }

        findViewById<Button>(R.id.btn_clear_cursor_lens_color).setOnClickListener {
            theme = theme.copy(enabled = true, cursorLensColor = null)
            saveThemeAndRefresh()
            refreshCursorLensColorValue()
        }

        findViewById<Button>(R.id.btn_pick_action_bar_background).setOnClickListener {
            val current = theme.perKeyStyles[KeyThemeTokens.ACTION_BAR_BACKGROUND] ?: KeyStyle()
            showColorPicker("Action bar background", current.fillColor, allowAlpha = true) { color ->
                theme = theme.copy(
                    enabled = true,
                    perKeyStyles = theme.perKeyStyles.toMutableMap().apply {
                        put(KeyThemeTokens.ACTION_BAR_BACKGROUND, current.copy(fillColor = color))
                    }
                )
                saveThemeAndRefresh()
                refreshActionBarBackgroundValue()
            }
        }

        findViewById<Button>(R.id.btn_clear_action_bar_background).setOnClickListener {
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(KeyThemeTokens.ACTION_BAR_BACKGROUND) }
            )
            saveThemeAndRefresh()
            refreshActionBarBackgroundValue()
        }

        findViewById<Button>(R.id.btn_pick_emoji_bar_background).setOnClickListener {
            updateRowBackgroundColor(KeyThemeTokens.EMOJI_BAR_BACKGROUND, "Emoji bar background")
        }

        findViewById<Button>(R.id.btn_clear_emoji_bar_background).setOnClickListener {
            clearRowBackgroundColor(KeyThemeTokens.EMOJI_BAR_BACKGROUND)
            refreshEmojiBarBackgroundValue()
        }

        findViewById<Button>(R.id.btn_pick_number_row_background).setOnClickListener {
            updateRowBackgroundColor(KeyThemeTokens.NUMBER_ROW_BACKGROUND, "Number row background")
        }

        findViewById<Button>(R.id.btn_clear_number_row_background).setOnClickListener {
            clearRowBackgroundColor(KeyThemeTokens.NUMBER_ROW_BACKGROUND)
            refreshNumberRowBackgroundValue()
        }

        findViewById<Button>(R.id.btn_pick_arrow_row_background).setOnClickListener {
            updateRowBackgroundColor(KeyThemeTokens.ARROW_ROW_BACKGROUND, "Arrow row background")
        }

        findViewById<Button>(R.id.btn_clear_arrow_row_background).setOnClickListener {
            clearRowBackgroundColor(KeyThemeTokens.ARROW_ROW_BACKGROUND)
            refreshArrowRowBackgroundValue()
        }

        findViewById<Button>(R.id.btn_pick_scrolling_text_row_background).setOnClickListener {
            updateRowBackgroundColor(KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND, "Scrolling text row background")
        }

        findViewById<Button>(R.id.btn_clear_scrolling_text_row_background).setOnClickListener {
            clearRowBackgroundColor(KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND)
            refreshScrollingTextRowBackgroundValue()
        }

        spacebarTextSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            KeyboardPrefs.setSpacebarTextEnabled(this, checked)
            preview.spacebarCustomTextEnabled = checked
        }

        spacebarTextInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (suppressControlEvents) return
                val value = s?.toString().orEmpty()
                KeyboardPrefs.setSpacebarText(activity, value)
                preview.spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
                preview.spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        spacebarTextSizeSeek.setOnSeekBarChangeListener(simpleSeekListener {
            if (suppressControlEvents) return@simpleSeekListener
            val size = KeyboardPrefs.MIN_SPACEBAR_TEXT_SIZE_SP + spacebarTextSizeSeek.progress
            KeyboardPrefs.setSpacebarTextSizeSp(activity, size)
            preview.spacebarCustomTextSizeSp = size
            refreshSpacebarTextSizeControl()
        })

        findViewById<Button>(R.id.btn_pick_spacebar_feedback_color).setOnClickListener {
            val token = KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK
            val current = theme.perKeyStyles[token] ?: KeyStyle()
            showColorPicker("Spacebar hold feedback", current.fillColor, allowAlpha = true) { color ->
                val next = current.copy(fillColor = color, pressedFillColor = color)
                theme = theme.copy(
                    enabled = true,
                    perKeyStyles = theme.perKeyStyles.toMutableMap().apply { put(token, next) }
                )
                saveThemeAndRefresh()
                refreshSpacebarFeedbackColorValue()
            }
        }

        findViewById<Button>(R.id.btn_clear_spacebar_feedback_color).setOnClickListener {
            val token = KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(token) }
            )
            saveThemeAndRefresh()
            refreshSpacebarFeedbackColorValue()
        }

        findViewById<Button>(R.id.btn_pick_spacebar_waveform_color).setOnClickListener {
            val token = KeyThemeTokens.SPACEBAR_WAVEFORM
            val current = theme.perKeyStyles[token] ?: KeyStyle()
            showColorPicker("Voice waveform", current.fillColor, allowAlpha = true) { color ->
                val next = current.copy(fillColor = color)
                theme = theme.copy(
                    enabled = true,
                    perKeyStyles = theme.perKeyStyles.toMutableMap().apply { put(token, next) }
                )
                saveThemeAndRefresh()
                refreshSpacebarWaveformColorValue()
                flashWaveformPreview()
            }
        }

        findViewById<Button>(R.id.btn_clear_spacebar_waveform_color).setOnClickListener {
            val token = KeyThemeTokens.SPACEBAR_WAVEFORM
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(token) }
            )
            saveThemeAndRefresh()
            refreshSpacebarWaveformColorValue()
            flashWaveformPreview()
        }


        findViewById<Button>(R.id.btn_pick_keyboard_background).setOnClickListener {
            showColorPicker(getString(R.string.theme_keyboard_background_label), theme.keyboardBackgroundColor?.let { Color.rgb(Color.red(it), Color.green(it), Color.blue(it)) }, allowAlpha = false) { color ->
                val pickedColor = color ?: Color.WHITE
                val opaqueColor = Color.rgb(Color.red(pickedColor), Color.green(pickedColor), Color.blue(pickedColor))
                theme = theme.copy(enabled = true, keyboardVideo = null, keyboardBackgroundColor = opaqueColor)
                saveThemeAndRefresh()
                refreshKeyboardBackgroundValue()
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_all_key_fill).setOnClickListener {
            // Alpha allowed: this fill is what shows the key background, so a
            // transparent pick (or Clear) means floating letters.
            showColorPicker(getString(R.string.theme_all_key_fill_label), theme.globalKeyStyle.fillColor, allowAlpha = true) { color ->
                theme = theme.copy(
                    enabled = true,
                    globalKeyStyle = theme.globalKeyStyle.copy(fillColor = color ?: Color.TRANSPARENT),
                    perKeyStyles = stylesInheritingAllKeyFill(theme.perKeyStyles)
                )
                saveThemeAndRefresh()
                refreshAllKeyFillValue()
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_all_key_border).setOnClickListener {
            showColorPicker(getString(R.string.theme_all_key_border_label), theme.globalKeyStyle.borderColor, allowAlpha = true) { color ->
                // Picking a color with no width yet defaults to a 1dp outline so it
                // shows immediately; clearing the color leaves the width untouched.
                val width = if (color != null) (theme.globalKeyStyle.borderWidthDp ?: 1f) else theme.globalKeyStyle.borderWidthDp
                theme = theme.copy(
                    enabled = true,
                    globalKeyStyle = theme.globalKeyStyle.copy(borderColor = color, borderWidthDp = width),
                    perKeyStyles = stylesInheritingAllKeyBorder(theme.perKeyStyles)
                )
                saveThemeAndRefresh()
                refreshAllKeyBorderValue()
                refreshSelectedControls()
            }
        }
        allKeyBorderWidthSeek.setOnSeekBarChangeListener(simpleSeekListener {
            if (suppressControlEvents) return@simpleSeekListener
            theme = theme.copy(
                enabled = true,
                globalKeyStyle = theme.globalKeyStyle.copy(
                    borderWidthDp = allKeyBorderWidthSeek.progress.takeIf { it > 0 }?.toFloat()
                ),
                perKeyStyles = stylesInheritingAllKeyBorder(theme.perKeyStyles)
            )
            saveThemeAndRefresh()
            refreshAllKeyBorderValue()
            refreshSelectedControls()
        })
        findViewById<Button>(R.id.btn_pick_all_key_text_color).setOnClickListener {
            // Null/Clear = Auto (adapts to the keyboard background); a pick sets an
            // explicit color for every key and clears per-key text overrides.
            showColorPicker(getString(R.string.theme_all_key_text_color_label), theme.globalKeyStyle.textColor) { color ->
                theme = theme.copy(
                    enabled = true,
                    globalKeyStyle = theme.globalKeyStyle.copy(textColor = color),
                    perKeyStyles = stylesInheritingAllKeyText(theme.perKeyStyles)
                )
                saveThemeAndRefresh()
                refreshAllKeyTextColorValue()
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_all_key_pressed).setOnClickListener {
            // Color shown while a key is held. Clearing it falls back to the built-in
            // press feedback; per-key pressed overrides are reset so the whole keyboard follows.
            showColorPicker(getString(R.string.theme_all_key_pressed_label), theme.globalKeyStyle.pressedFillColor, allowAlpha = true) { color ->
                theme = theme.copy(
                    enabled = true,
                    globalKeyStyle = theme.globalKeyStyle.copy(pressedFillColor = color),
                    perKeyStyles = stylesInheritingAllKeyPressed(theme.perKeyStyles)
                )
                saveThemeAndRefresh()
                refreshAllKeyPressedValue()
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_beast_video).setOnClickListener { selectVideo("beast") }
        findViewById<Button>(R.id.btn_pick_video).setOnClickListener { videoLauncher.launch(arrayOf("video/*")) }
        findViewById<Button>(R.id.btn_stop_video).setOnClickListener { selectVideo(null) }
        findViewById<Button>(R.id.btn_pick_keyboard_background_image).setOnClickListener {
            if (theme.adaptiveColorsEnabled) {
                Toast.makeText(this, R.string.theme_background_disabled_adaptive, Toast.LENGTH_SHORT).show()
            } else {
                backgroundImageLauncher.launch(arrayOf("image/*"))
            }
        }
        findViewById<Button>(R.id.btn_clear_keyboard_background_image).setOnClickListener {
            if (!theme.adaptiveColorsEnabled) {
                theme = theme.copy(enabled = true, keyboardBackgroundImageUri = null)
                saveThemeAndRefresh(); refreshKeyboardBackgroundValue()
            }
        }
        findViewById<Button>(R.id.btn_readjust_keyboard_background_image).setOnClickListener {
            if (theme.adaptiveColorsEnabled) {
                Toast.makeText(this, R.string.theme_background_disabled_adaptive, Toast.LENGTH_SHORT).show()
            } else if (!theme.keyboardBackgroundImageUri.isNullOrBlank()) {
                showBackgroundImageEditor(theme.copy(keyboardVideo = null))
            }
        }

        findViewById<Button>(R.id.btn_pick_key_hint_color).setOnClickListener {
            showColorPicker(getString(R.string.theme_key_hint_color_label), theme.keyHintColor) { color ->
                theme = theme.copy(enabled = true, keyHintColor = color)
                saveThemeAndRefresh()
                refreshKeyHintColorValue()
            }
        }

        keyBordersSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            // Convenience shortcut: the key background is driven by the fill color, so
            // this just sets every key's fill — a readable keycap fill when ON, fully
            // transparent (floating letters) when OFF — and clears per-key fill
            // overrides so the whole keyboard follows. Fine-tune via All Key Background
            // Fill or per-key Fill color.
            val fill = if (checked) adaptiveKeyFillPreview(theme.keyboardBackgroundColor ?: Color.WHITE) else Color.TRANSPARENT
            theme = theme.copy(
                enabled = true,
                showKeyBackgrounds = checked,
                globalKeyStyle = theme.globalKeyStyle.copy(fillColor = fill),
                perKeyStyles = stylesInheritingAllKeyFill(theme.perKeyStyles)
            )
            saveThemeAndRefresh()
            refreshAllKeyFillValue()
            refreshSelectedControls()
        }

        globalKeyCaps3dSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            theme = theme.copy(
                enabled = true,
                globalKeyStyle = theme.globalKeyStyle
            )
            saveThemeAndRefresh()
            refreshSelectedControls()
        }

        horrorKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_BLOOD_KEYS else KeyboardTheme.EFFECT_NONE)
        }

        aresKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_ARES_KEYS else KeyboardTheme.EFFECT_NONE)
        }

        signalLossKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS else KeyboardTheme.EFFECT_NONE)
        }

        encryptedKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_ENCRYPTED_KEYS else KeyboardTheme.EFFECT_NONE)
        }

        rgbKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_RGB_KEYS else KeyboardTheme.EFFECT_NONE)
            refreshRgbSpeedUi()
        }

        rgbSpeedSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || suppressControlEvents) return
                val speed = KeyboardPrefs.MIN_RGB_EFFECT_SPEED + progress
                KeyboardPrefs.setRgbEffectSpeed(this@ThemeEditorController, speed)
                preview.rgbEffectSpeed = speed
                updateRgbSpeedLabel(speed)
                preview.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<View>(R.id.breathing_row).setOnClickListener { breathingSwitch.performClick() }
        breathingSwitch.setOnCheckedChangeListener { _, checked ->
            if (!suppressControlEvents) setKeyEffect(if (checked) KeyboardTheme.EFFECT_BREATHING else KeyboardTheme.EFFECT_NONE)
        }
        breathingSpeed.setOnSeekBarChangeListener(simpleSeekListener {
            if (!suppressControlEvents && theme.breathingSpeed != breathingSpeed.progress + 1) {
                theme = theme.copy(breathingSpeed = breathingSpeed.progress + 1)
                saveThemeAndRefresh()
            }
        })
        findViewById<android.view.View>(R.id.penumbra_row).setOnClickListener { penumbraKeyEffectSwitch.performClick() }
        penumbraKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (!suppressControlEvents) setKeyEffect(if (checked) KeyboardTheme.EFFECT_PENUMBRA_KEYS else KeyboardTheme.EFFECT_NONE)
        }
        livingKeyEffectSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            setKeyEffect(if (checked) KeyboardTheme.EFFECT_LIVING_KEYS else KeyboardTheme.EFFECT_NONE)
        }

        val effectAnimationGroup = findViewById<RadioGroup>(R.id.group_effect_animation)
        effectAnimationGroup.check(
            when (KeyboardPrefs.getEffectAnimationMode(this)) {
                KeyboardPrefs.EFFECT_ANIMATION_SMOOTH -> R.id.radio_effect_animation_smooth
                KeyboardPrefs.EFFECT_ANIMATION_POWER_SAVER -> R.id.radio_effect_animation_saver
                else -> R.id.radio_effect_animation_balanced
            }
        )
        effectAnimationGroup.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.radio_effect_animation_smooth -> KeyboardPrefs.EFFECT_ANIMATION_SMOOTH
                R.id.radio_effect_animation_saver -> KeyboardPrefs.EFFECT_ANIMATION_POWER_SAVER
                else -> KeyboardPrefs.EFFECT_ANIMATION_BALANCED
            }
            KeyboardPrefs.setEffectAnimationMode(this, mode)
            preview.effectFrameDelayMs = KeyboardPrefs.effectAnimationFrameDelayMs(this)
            preview.invalidate()
        }

        keyCaps3dSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressControlEvents) return@setOnCheckedChangeListener
            updateSelectedStyle { it }
            refreshSelectedControls()
        }

        findViewById<Button>(R.id.btn_pick_fill_color).setOnClickListener {
            showColorPicker(getString(R.string.theme_option_fill_color), selectedStyle().fillColor) { color ->
                updateSelectedStyle { it.copy(fillColor = color, pressedFillColor = color?.let(::adjustPressedColor)) }
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_pressed_color).setOnClickListener {
            // Color shown while this key is held. Clearing it inherits the All Key
            // Pressed Color (or the built-in feedback when that's unset too).
            showColorPicker(getString(R.string.theme_option_pressed_color), selectedStyle().pressedFillColor, allowAlpha = true) { color ->
                updateSelectedStyle { it.copy(pressedFillColor = color) }
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_text_color).setOnClickListener {
            showColorPicker(getString(R.string.theme_option_text_color), selectedStyle().textColor) { color ->
                updateSelectedStyle { it.copy(textColor = color) }
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_pick_border_color).setOnClickListener {
            showColorPicker(getString(R.string.theme_option_border_color), selectedStyle().borderColor) { color ->
                // Picking a color with no width yet defaults to a 1dp outline so it
                // shows immediately (borders draw regardless of key backgrounds now).
                updateSelectedStyle {
                    it.copy(
                        borderColor = color,
                        borderWidthDp = if (color != null) (it.borderWidthDp ?: 1f) else it.borderWidthDp
                    )
                }
                refreshSelectedControls()
            }
        }
        findViewById<Button>(R.id.btn_select_font).setOnClickListener { showFontSelector() }
        findViewById<Button>(R.id.btn_import_font).setOnClickListener {
            importFontForGlobal = false
            fontImportLauncher.launch(arrayOf("font/*", "application/zip", "application/x-zip-compressed", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream"))
        }
        findViewById<Button>(R.id.btn_clear_font).setOnClickListener {
            updateSelectedStyle { it.copy(fontFamily = null) }
            refreshSelectedControls()
        }
        findViewById<Button>(R.id.btn_select_global_font).setOnClickListener { showGlobalFontSelector() }
        findViewById<Button>(R.id.btn_import_global_font).setOnClickListener {
            importFontForGlobal = true
            fontImportLauncher.launch(arrayOf("font/*", "application/zip", "application/x-zip-compressed", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream"))
        }
        findViewById<Button>(R.id.btn_clear_global_font).setOnClickListener {
            setGlobalFont(null)
            Toast.makeText(this, R.string.theme_global_font_cleared, Toast.LENGTH_SHORT).show()
        }

        borderSeek.setOnSeekBarChangeListener(simpleSeekListener {
            if (suppressControlEvents) return@simpleSeekListener
            updateSelectedStyle { it.copy(borderWidthDp = borderSeek.progress.takeIf { width -> width > 0 }?.toFloat()) }
            refreshSelectedControls()
        })

        fontSizeSeek.setOnSeekBarChangeListener(simpleSeekListener {
            if (suppressControlEvents) return@simpleSeekListener
            updateSelectedStyle { it.copy(fontSizeSp = fontSizeSeek.progress.takeIf { size -> size > 0 }?.let { size -> (size + 9).toFloat() }) }
            refreshSelectedControls()
        })

        letterSpacingSeek.setOnSeekBarChangeListener(simpleSeekListener {
            if (suppressControlEvents) return@simpleSeekListener
            updateSelectedStyle { it.copy(letterSpacingEm = letterSpacingSeek.progress.takeIf { spacing -> spacing > 0 }?.let { spacing -> (spacing - 11) / 100f }) }
            refreshSelectedControls()
        })

        boldSwitch.setOnCheckedChangeListener { _, _ -> updateFontStyleFromSwitches() }
        italicSwitch.setOnCheckedChangeListener { _, _ -> updateFontStyleFromSwitches() }
    }


    private fun createScrollingTextThemePanel(): LinearLayout {
        val density = resources.displayMetrics.density
        fun styleSecondaryButton(button: Button) {
            button.isAllCaps = false
            button.setTextColor(getColor(R.color.dk_text_primary))
            button.setBackgroundResource(R.drawable.dk_button_secondary)
        }
        fun label(text: String, size: Float = 13f, primary: Boolean = true) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(getColor(if (primary) R.color.dk_text_primary else R.color.dk_text_secondary))
        }
        fun currentColorValue(pref: String): Int = runCatching { Color.parseColor(pref) }.getOrDefault(Color.WHITE)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, (16 * density).toInt(), 0, 0)
        }
        panel.addView(label("Scrolling Text Row Settings", 14f, true))
        panel.addView(label("Activation stays in Layout. These controls only change how the row looks and moves.", 11f, false))

        val textEdit = EditText(this).apply {
            setText(KeyboardPrefs.getScrollingTextRowText(activity))
            setSingleLine(true)
            setTextColor(getColor(R.color.dk_text_primary))
            setHintTextColor(getColor(R.color.dk_text_secondary))
            hint = "Scrolling message"
            setBackgroundResource(R.drawable.dk_input_modern)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (suppressControlEvents) return
                    KeyboardPrefs.setScrollingTextRowText(activity, s?.toString().orEmpty())
                    refreshPreviewScrollingText()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        panel.addView(textEdit)

        val continuousRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, (10*density).toInt(), 0, 0) }
        continuousRow.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Continuous", 13f, true))
            addView(label("Repeat the text into a seamless marquee.", 11f, false))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        continuousRow.addView(SwitchCompat(this).apply {
            isChecked = KeyboardPrefs.isScrollingTextRowContinuous(activity)
            setOnCheckedChangeListener { _, checked ->
                if (suppressControlEvents) return@setOnCheckedChangeListener
                KeyboardPrefs.setScrollingTextRowContinuous(activity, checked)
                refreshPreviewScrollingText()
            }
        })
        panel.addView(continuousRow)

        fun addSlider(title: String, min: Int, max: Int, value: Int, suffix: String = "", onChange: (Int) -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, (10*density).toInt(), 0, 0) }
            val valueLabel = label("$title: $value$suffix", 12f, false)
            row.addView(valueLabel)
            row.addView(SeekBar(this).apply {
                this.max = max - min
                progress = value - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser || suppressControlEvents) return
                        val v = min + progress
                        valueLabel.text = "$title: $v$suffix"
                        onChange(v)
                        refreshPreviewScrollingText()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            })
            panel.addView(row)
        }
        addSlider("Scroll Speed", KeyboardPrefs.MIN_SCROLLING_TEXT_ROW_SPEED, KeyboardPrefs.MAX_SCROLLING_TEXT_ROW_SPEED, KeyboardPrefs.getScrollingTextRowSpeed(activity)) {
            KeyboardPrefs.setScrollingTextRowSpeed(activity, it)
        }
        addSlider("Text Size", KeyboardPrefs.MIN_SCROLLING_TEXT_ROW_TEXT_SIZE, KeyboardPrefs.MAX_SCROLLING_TEXT_ROW_TEXT_SIZE, KeyboardPrefs.getScrollingTextRowTextSize(activity), "sp") {
            KeyboardPrefs.setScrollingTextRowTextSize(activity, it)
            refreshPreviewScrollingText()
            if (theme.perKeyStyles[ThemeSection.SCROLLING.token]?.fontSizeSp != null) {
                editSection(ThemeSection.SCROLLING) { style -> style.copy(fontSizeSp = null) }
            }
        }



        val effectRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, (10*density).toInt(), 0, 0) }
        effectRow.addView(label("Effect", 12f, false), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        effectRow.addView(Button(this).apply {
            text = KeyboardPrefs.getScrollingTextRowEffect(activity)
            styleSecondaryButton(this)
            setOnClickListener {
                val effects = KeyboardPrefs.SCROLLING_TEXT_EFFECTS.toTypedArray()
                AlertDialog.Builder(activity)
                    .setTitle("Scrolling text effect")
                    .setItems(effects) { _, which ->
                        KeyboardPrefs.setScrollingTextRowEffect(activity, effects[which])
                        text = effects[which]
                        refreshPreviewScrollingText()
                    }
                    .show()
            }
        })
        panel.addView(effectRow)
        return panel
    }

    private fun createHoldSymbolThemePanel(): LinearLayout {
        fun styleSecondaryButton(button: Button) {
            button.isAllCaps = false
            button.setTextColor(getColor(R.color.dk_text_primary))
            button.setBackgroundResource(R.drawable.dk_button_secondary)
        }
        fun label(text: String, size: Float = 13f, primary: Boolean = true) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(getColor(if (primary) R.color.dk_text_primary else R.color.dk_text_secondary))
        }
        fun selectedTarget(): HoldPopupTarget? = holdPopupTargetFromToken(selectedToken)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(16), 0, 0)
            addView(label("Hold Symbol Theme", 14f, true))
            addView(label("Style this key’s long-press symbol popup separately. Adaptive Colors still controls it when Adaptive is enabled.", 11f, false))
            fun updateHoldStyle(target: HoldPopupTarget, mutator: (KeyStyle) -> KeyStyle) {
                val base = theme.perKeyStyles[target.holdToken] ?: KeyStyle()
                theme = theme.copy(
                    enabled = true,
                    adaptiveColorsEnabled = false,
                    perKeyStyles = theme.perKeyStyles.toMutableMap().apply { put(target.holdToken, mutator(base)) }
                )
                selectedToken = target.baseToken
                preview.selectedThemeToken = target.baseToken
                selectedLabel.text = getString(R.string.theme_editor_selected, target.name)
                tokenLabel.text = getString(R.string.theme_token_value, target.baseToken)
                saveThemeAndRefresh()
                loadStyleIntoControls(target.baseToken)
            }

            fun addPopupColorRow(title: String, currentColor: (KeyStyle) -> Int?, mutate: KeyStyle.(Int?) -> KeyStyle) {
                addView(TextView(this@ThemeEditorController).apply {
                    text = title
                    textSize = 13f
                    setTextColor(getColor(R.color.dk_text_primary))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

                val row = LinearLayout(this@ThemeEditorController).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, 0)
                }
                val value = TextView(this@ThemeEditorController).apply {
                    val token = selectedTarget()?.holdToken
                    applyColorLabel(this, token?.let { currentColor(theme.perKeyStyles[it] ?: KeyStyle()) })
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), 0, dp(12), 0)
                    textSize = 13f
                }
                row.addView(value, LinearLayout.LayoutParams(0, dp(40), 1f))
                row.addView(Button(this@ThemeEditorController).apply {
                    text = getString(R.string.theme_pick_color)
                    styleSecondaryButton(this)
                    setOnClickListener {
                        val target = selectedTarget() ?: return@setOnClickListener
                        val current = currentColor(theme.perKeyStyles[target.holdToken] ?: KeyStyle())
                        showColorPicker("${target.name} $title", current) { color ->
                            updateHoldStyle(target) { it.mutate(color) }
                            applyColorLabel(value, color)
                        }
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
                addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }

            addPopupColorRow("Popup fill color", { it.fillColor }) { color ->
                copy(fillColor = color, pressedFillColor = color?.let(::adjustPressedColor))
            }
            addPopupColorRow("Popup selected color", { it.pressedFillColor }) { color ->
                copy(pressedFillColor = color)
            }
            addPopupColorRow("Popup text color", { it.textColor }) { color ->
                copy(textColor = color)
            }
            addPopupColorRow("Popup border color", { it.borderColor }) { color ->
                copy(borderColor = color, borderWidthDp = borderWidthDp ?: 1f)
            }
            addView(LinearLayout(this@ThemeEditorController).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
                addView(Button(this@ThemeEditorController).apply {
                    text = "Use full key controls"
                    styleSecondaryButton(this)
                    setOnClickListener {
                        val target = selectedTarget() ?: return@setOnClickListener
                        selectedToken = target.holdToken
                        preview.selectedThemeToken = target.baseToken
                        selectedLabel.text = "Editing: ${target.name} hold popup"
                        tokenLabel.text = getString(R.string.theme_token_value, target.holdToken)
                        optionsPanel.visibility = View.VISIBLE
                        scrollToThemeSection()
                        loadStyleIntoControls(target.holdToken)
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(Button(this@ThemeEditorController).apply {
                    text = "Clear hold theme"
                    styleSecondaryButton(this)
                    setOnClickListener {
                        val target = selectedTarget() ?: return@setOnClickListener
                        theme = theme.copy(enabled = true, perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(target.holdToken) })
                        saveThemeAndRefresh()
                        selectedToken = target.baseToken
                        preview.selectedThemeToken = target.baseToken
                        selectedLabel.text = getString(R.string.theme_editor_selected, target.name)
                        tokenLabel.text = getString(R.string.theme_token_value, target.baseToken)
                        loadStyleIntoControls(target.baseToken)
                        Toast.makeText(this@ThemeEditorController, "Cleared ${target.name} hold popup theme", Toast.LENGTH_SHORT).show()
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
            })
        }
    }


    fun refreshPreviewFromPrefs() {
        if (!::preview.isInitialized) return
        theme = KeyboardThemeStore.load(activity).splitPanels()
        if (showingGlobal) renderSection(null) else currentSection?.let { renderSection(it) }
        preview.apply {
            keyboardHeightDp = KeyboardPrefs.getHeightDp(activity)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(activity)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(activity)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(activity)
            suggestionBarEnabled = true
            suggestionBarAlwaysShown = true
            suggestions = listOf("hello", "help", "helium")
            showToolbar = KeyboardPrefs.isActionBarEnabled(activity)
            showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(activity)
            showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(activity)
            showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(activity)
            layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(activity)
            actionBarPages = KeyboardPrefs.getActionBarPages(activity)
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(activity)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(activity)
            holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(activity)
            customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(activity)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(activity)
            showArrowRow = KeyboardPrefs.isArrowRowEnabled(activity)
            symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(activity) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(activity)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
            terminalCommands = KeyboardPrefs.getTerminalCommands(activity)
            emojiFavorites = KeyboardPrefs.getEmojiFavorites(activity)
            keyboardTheme = theme
        }
        refreshPreviewScrollingText()
        preview.forceLayout()
        preview.requestLayout()
        preview.invalidate()
    }

    private fun refreshPreviewScrollingText() {
        if (!::preview.isInitialized) return
        preview.showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(activity)
        preview.layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(activity)
        preview.scrollingText = KeyboardPrefs.getScrollingTextRowText(activity)
        preview.scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(activity)
        preview.scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(activity).toFloat()
        preview.scrollingTextColor = Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(activity))
        preview.scrollingTextBackgroundColor = Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(activity))
        preview.scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(activity)
        preview.scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(activity)
        preview.forceLayout()
        preview.requestLayout()
        preview.invalidate()
    }


    private var refreshingTrail = false

    fun refreshGestureTrailUi() {
        val gestureEnabled = KeyboardPrefs.isGestureTypingEnabled(this)
        val trailEnabled = gestureEnabled && KeyboardPrefs.isGestureTrailEnabled(this)
        val fire = trailEnabled && KeyboardPrefs.fireTrail(this)
        refreshingTrail = true
        try {
            findViewById<SwitchCompat>(R.id.sw_glitch_trail).isChecked = trailEnabled && KeyboardPrefs.glitchTrail(this)
            findViewById<SwitchCompat>(R.id.sw_penumbra_trail).isChecked = trailEnabled && KeyboardPrefs.penumbraTrail(this)
            findViewById<SwitchCompat>(R.id.sw_fire_trail).isChecked = fire
            findViewById<SwitchCompat>(R.id.sw_gesture_trail_enabled).isChecked = trailEnabled
        } finally { refreshingTrail = false }
        findViewById<android.view.View>(R.id.trail_color_card).visibility =
            if (fire || (trailEnabled && KeyboardPrefs.penumbraTrail(this))) android.view.View.GONE else android.view.View.VISIBLE
        findViewById<Button>(R.id.btn_pick_gesture_trail_color).isEnabled = gestureEnabled && trailEnabled
        findViewById<TextView>(R.id.tv_gesture_trail_color).isEnabled = gestureEnabled && trailEnabled
        findViewById<SeekBar>(R.id.seek_gesture_trail_size).apply {
            progress = KeyboardPrefs.getGestureTrailSizeDp(this@ThemeEditorController) - KeyboardPrefs.MIN_GESTURE_TRAIL_SIZE_DP
            isEnabled = gestureEnabled && trailEnabled
        }
        findViewById<SeekBar>(R.id.seek_gesture_trail_opacity).apply {
            progress = KeyboardPrefs.getGestureTrailOpacity(this@ThemeEditorController) - KeyboardPrefs.MIN_GESTURE_TRAIL_OPACITY
            isEnabled = gestureEnabled && trailEnabled
        }
        updateGestureTrailLabels()
    }

    private fun setupGestureTrailUi() {
        // Refreshing a preset must never opt the user into swipe typing.
        var syncingTrail = false
        val fire = findViewById<SwitchCompat>(R.id.sw_fire_trail)
        val trail = findViewById<SwitchCompat>(R.id.sw_gesture_trail_enabled)
        fun enableSwipe() {
            KeyboardPrefs.setGestureTypingEnabled(this, true)
            findViewById<SwitchCompat>(R.id.sw_gesture_typing).isChecked = true
        }
        val selectEffect = android.widget.CompoundButton.OnCheckedChangeListener { button, enabled ->
            if (refreshingTrail || syncingTrail) return@OnCheckedChangeListener
            syncingTrail = true
            try {
                if (button.id == R.id.sw_glitch_trail) KeyboardPrefs.setGlitchTrail(this, enabled)
                else if (button.id == R.id.sw_penumbra_trail) KeyboardPrefs.setPenumbraTrail(this, enabled)
                else KeyboardPrefs.setFireTrail(this, enabled)
                if (enabled) {
                    KeyboardPrefs.setGestureTrailEnabled(this, true)
                    enableSwipe()
                }
                refreshGestureTrailUi()
            } finally { syncingTrail = false }
        }
        fire.setOnCheckedChangeListener(selectEffect)
        findViewById<SwitchCompat>(R.id.sw_glitch_trail).setOnCheckedChangeListener(selectEffect)
        findViewById<SwitchCompat>(R.id.sw_penumbra_trail).setOnCheckedChangeListener(selectEffect)
        trail.setOnCheckedChangeListener { _, enabled ->
            if (refreshingTrail || syncingTrail) return@setOnCheckedChangeListener
            KeyboardPrefs.setGestureTrailEnabled(this, enabled)
            if (enabled) enableSwipe()
            refreshGestureTrailUi()
        }
        findViewById<Button>(R.id.btn_pick_gesture_trail_color).setOnClickListener {
            showColorPicker("Gesture trail color", KeyboardPrefs.getGestureTrailColor(this)) { color ->
                color ?: return@showColorPicker
                KeyboardPrefs.setGestureTrailColor(this, color)
                refreshGestureTrailUi()
            }
        }
        findViewById<SeekBar>(R.id.seek_gesture_trail_size).apply {
            max = KeyboardPrefs.MAX_GESTURE_TRAIL_SIZE_DP - KeyboardPrefs.MIN_GESTURE_TRAIL_SIZE_DP
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = KeyboardPrefs.MIN_GESTURE_TRAIL_SIZE_DP + progress
                    KeyboardPrefs.setGestureTrailSizeDp(this@ThemeEditorController, value)
                    updateGestureTrailLabels()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        findViewById<SeekBar>(R.id.seek_gesture_trail_opacity).apply {
            max = KeyboardPrefs.MAX_GESTURE_TRAIL_OPACITY - KeyboardPrefs.MIN_GESTURE_TRAIL_OPACITY
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = KeyboardPrefs.MIN_GESTURE_TRAIL_OPACITY + progress
                    KeyboardPrefs.setGestureTrailOpacity(this@ThemeEditorController, value)
                    updateGestureTrailLabels()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        refreshGestureTrailUi()
    }

    private fun updateGestureTrailLabels() {
        val color = KeyboardPrefs.getGestureTrailColor(this)
        val colorText = color.toThemeColorString()
        findViewById<TextView>(R.id.tv_gesture_trail_color).apply {
            text = getString(R.string.gesture_trail_color_value, colorText)
            setBackgroundColor(color)
            setTextColor(if (isDarkColor(color)) Color.WHITE else Color.parseColor("#FF111827"))
        }
        findViewById<TextView>(R.id.tv_gesture_trail_size_value).text = getString(R.string.gesture_trail_size_value, KeyboardPrefs.getGestureTrailSizeDp(this))
        findViewById<TextView>(R.id.tv_gesture_trail_opacity_value).text = getString(R.string.gesture_trail_opacity_value, KeyboardPrefs.getGestureTrailOpacity(this))
    }

    private fun isDarkColor(color: Int): Boolean {
        val r = color ushr 16 and 0xFF
        val g = color ushr 8 and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) < 150
    }


    private fun refreshBreathing() {
        val active = theme.keyEffect == KeyboardTheme.EFFECT_BREATHING
        breathingSwitch.isChecked = active
        breathingSpeed.progress = theme.breathingSpeed - 1
        breathingSpeed.visibility = if (active) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.breathing_label).apply {
            visibility = breathingSpeed.visibility
            text = getString(R.string.breath_value, theme.breathingSpeed)
        }
    }

    private fun refreshRgbSpeedUi() {
        val speed = KeyboardPrefs.getRgbEffectSpeed(this)
        rgbSpeedSeek.progress = speed - KeyboardPrefs.MIN_RGB_EFFECT_SPEED
        val enabled = theme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        rgbSpeedSeek.isEnabled = enabled
        rgbSpeedValue.isEnabled = enabled
        rgbSpeedDesc.isEnabled = enabled
        rgbSpeedSeek.alpha = if (enabled) 1f else 0.45f
        rgbSpeedValue.alpha = if (enabled) 1f else 0.55f
        rgbSpeedDesc.alpha = if (enabled) 1f else 0.55f
        preview.rgbEffectSpeed = speed
        updateRgbSpeedLabel(speed)
    }

    private fun updateRgbSpeedLabel(speed: Int) {
        rgbSpeedValue.text = getString(R.string.theme_rgb_speed_value, speed.coerceIn(KeyboardPrefs.MIN_RGB_EFFECT_SPEED, KeyboardPrefs.MAX_RGB_EFFECT_SPEED))
    }

    private fun showColorPicker(title: String, current: Int?, allowAlpha: Boolean = true, onPicked: (Int?) -> Unit) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_color_picker, null)
        val picker = dialogView.findViewById<ColorPickerView>(R.id.color_picker_view)
        val swatch = dialogView.findViewById<TextView>(R.id.color_picker_current_swatch)
        val hexInput = dialogView.findViewById<EditText>(R.id.color_picker_hex_input)
        val alphaSeek = dialogView.findViewById<SeekBar>(R.id.color_picker_alpha_seek)
        val alphaValue = dialogView.findViewById<TextView>(R.id.color_picker_alpha_value)
        val clearButton = dialogView.findViewById<Button>(R.id.color_picker_clear_button)
        val presets = dialogView.findViewById<LinearLayout>(R.id.color_picker_presets)

        var selectedColor = if (allowAlpha) current ?: Color.parseColor("#FFD33333") else (current ?: Color.parseColor("#FFD33333")).let { Color.rgb(Color.red(it), Color.green(it), Color.blue(it)) }
        var suppressHexEvents = false
        var suppressAlphaEvents = false

        fun withAlpha(rgbColor: Int, alpha: Int = Color.alpha(selectedColor)): Int =
            if (allowAlpha) (alpha.coerceIn(0, 255) shl 24) or (rgbColor and 0x00FFFFFF) else Color.rgb(Color.red(rgbColor), Color.green(rgbColor), Color.blue(rgbColor))

        fun updateAlphaUi(alpha: Int) {
            val percent = ((alpha.coerceIn(0, 255) / 255f) * 100f).roundToInt().coerceIn(0, 100)
            suppressAlphaEvents = true
            alphaSeek.progress = percent
            alphaValue.text = "$percent%"
            suppressAlphaEvents = false
        }

        fun refresh(color: Int, updateHex: Boolean = true, updatePicker: Boolean = false, updateAlpha: Boolean = true) {
            selectedColor = color
            val opacityPercent = ((Color.alpha(color).coerceIn(0, 255) / 255f) * 100f).roundToInt().coerceIn(0, 100)
            swatch.setBackgroundColor(if (Color.alpha(color) == 0) Color.parseColor("#FF374151") else color)
            swatch.text = if (Color.alpha(color) < 255) "$opacityPercent%" else ""
            swatch.gravity = Gravity.CENTER
            val shown = ColorUtils.compositeColors((swatch.background as android.graphics.drawable.ColorDrawable).color,editorPalette.drawer)
            swatch.setTextColor(if (ColorUtils.calculateContrast(Color.WHITE,shown) >= 4.5) Color.WHITE else Color.BLACK)
            if (updateHex) {
                suppressHexEvents = true
                hexInput.setText(if (allowAlpha) color.toThemeColorString() else "#" + color.toThemeColorString().drop(3))
                hexInput.setSelection(hexInput.text?.length ?: 0)
                suppressHexEvents = false
            }
            if (updatePicker) picker.setColor(color)
            if (updateAlpha) updateAlphaUi(Color.alpha(color))
        }

        fun parseHex(value: String): Int? = runCatching {
            val trimmed = value.trim()
            when {
                trimmed.matches(Regex("#[0-9A-Fa-f]{6}")) -> withAlpha(Color.parseColor(trimmed))
                trimmed.matches(Regex("#[0-9A-Fa-f]{8}")) -> if (allowAlpha) Color.parseColor(trimmed) else Color.parseColor("#" + trimmed.drop(3))
                else -> null
            }
        }.getOrNull()

        picker.setColor(selectedColor)
        alphaSeek.max = 100
        if (!allowAlpha) (alphaSeek.parent as? View)?.visibility = View.GONE
        refresh(selectedColor)
        picker.onColorChanged = { color -> refresh(withAlpha(color), updateAlpha = false) }
        alphaSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressAlphaEvents) return
                val alpha = ((progress.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
                alphaValue.text = "$progress%"
                refresh(withAlpha(selectedColor, alpha), updatePicker = false, updateAlpha = false)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (suppressHexEvents) return
                val parsed = parseHex(s?.toString().orEmpty()) ?: return
                refresh(parsed, updateHex = false, updatePicker = true, updateAlpha = true)
            }
        })

        val presetColors = listOf(
            Color.BLACK, Color.WHITE, Color.parseColor("#FFE53935"), Color.parseColor("#FFF59E0B"),
            Color.YELLOW, Color.parseColor("#FF7ED957"), Color.parseColor("#FF1D75BD"), Color.parseColor("#FF8A2BE2")
        ) + if (allowAlpha) listOf(Color.TRANSPARENT) else emptyList()
        val size = dp(38)
        val gap = (6 * resources.displayMetrics.density).toInt()
        presetColors.forEach { color ->
            val button = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, size, 1f).apply { if (color != presetColors.last()) marginEnd = gap }
                foreground = GradientDrawable().apply { setStroke(dp(1),editorPalette.edge) }
                setBackgroundColor(if (Color.alpha(color) == 0) Color.parseColor("#FF374151") else color)
                text = if (Color.alpha(color) == 0) "0%" else ""
                gravity = Gravity.CENTER
                setTextColor(DkUi.TEXT_PRIMARY)
                setOnClickListener {
                    val next = if (Color.alpha(color) == 0) Color.TRANSPARENT else withAlpha(color)
                    picker.setColor(if (Color.alpha(next) == 0) Color.BLACK else next)
                    refresh(next)
                }
            }
            presets.addView(button)
        }

        val dialog = editorDialog(activity,editorPalette,title,dialogView,android.R.string.ok) {
            onPicked(selectedColor)
        }
        clearButton.setOnClickListener {
            onPicked(null)
            dialog.dismiss()
        }
        dialog.show()

    }

    private fun showFontSelector() {
        val imported = FontStore.list(this)
        val options = mutableListOf<Pair<String, String?>>()
        options += getString(R.string.theme_font_default) to null
        options += "Sans" to "sans"
        options += "Serif" to "serif"
        options += "Monospace" to "monospace"
        imported.forEach { options += it.name to FontStore.storedValueFor(it.path) }

        AlertDialog.Builder(this)
            .setTitle(R.string.theme_select_font)
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                updateSelectedStyle { it.copy(fontFamily = options[which].second) }
                refreshSelectedControls()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showGlobalFontSelector() {
        val imported = FontStore.list(this)
        val options = mutableListOf<Pair<String, String?>>()
        options += getString(R.string.theme_font_default) to null
        options += "Sans" to "sans"
        options += "Serif" to "serif"
        options += "Monospace" to "monospace"
        imported.forEach { options += it.name to FontStore.storedValueFor(it.path) }

        AlertDialog.Builder(this)
            .setTitle(R.string.theme_select_font)
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                setGlobalFont(options[which].second)
                Toast.makeText(this, getString(R.string.theme_global_font_applied, options[which].first), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun setGlobalFont(fontFamily: String?) {
        theme = theme.copy(
            globalKeyStyle = theme.globalKeyStyle.copy(fontFamily = fontFamily)
        )
        saveThemeAndRefresh()
        refreshGlobalFontValue()
        selectedToken?.let { loadStyleIntoControls(it) }
    }

    private fun refreshGlobalFontValue() {
        if (::globalFontValue.isInitialized) {
            globalFontValue.text = fontLabel(theme.globalKeyStyle.fontFamily)
        }
    }

    private fun loadStyleIntoControls(token: String) {
        suppressControlEvents = true
        val style = theme.perKeyStyles[token] ?: KeyStyle()
        keyCaps3dSwitch.isChecked = false
        spacebarTextContainer.visibility = if (token == KeyThemeTokens.SPACE) View.VISIBLE else View.GONE
        refreshSpacebarTextSizeControl()
        refreshSpacebarFeedbackColorValue()
        refreshSpacebarWaveformColorValue()
        if (::scrollingTextThemeContainer.isInitialized) {
            scrollingTextThemeContainer.visibility = if (token == KeyThemeTokens.SCROLLING_TEXT_ROW) View.VISIBLE else View.GONE
        }
        if (::suggestionBarBackgroundContainer.isInitialized) {
            suggestionBarBackgroundContainer.visibility = if (token == KeyThemeTokens.SUGGESTION_BAR) View.VISIBLE else View.GONE
        }
        if (::actionBarBackgroundContainer.isInitialized) {
            actionBarBackgroundContainer.visibility = if (token == KeyThemeTokens.ACTION_BAR) View.VISIBLE else View.GONE
        }
        if (::emojiBarBackgroundContainer.isInitialized) {
            emojiBarBackgroundContainer.visibility = if (token == KeyThemeTokens.EMOJI_BAR) View.VISIBLE else View.GONE
        }
        if (::numberRowBackgroundContainer.isInitialized) {
            numberRowBackgroundContainer.visibility = if (token == KeyThemeTokens.NUMBER_ROW) View.VISIBLE else View.GONE
        }
        if (::arrowRowBackgroundContainer.isInitialized) {
            arrowRowBackgroundContainer.visibility = if (token == KeyThemeTokens.ARROW_ROW) View.VISIBLE else View.GONE
        }
        refreshSuggestionBarBackgroundValue()
        refreshActionBarBackgroundValue()
        refreshEmojiBarBackgroundValue()
        refreshNumberRowBackgroundValue()
        refreshArrowRowBackgroundValue()
        refreshScrollingTextRowBackgroundValue()
        if (::holdSymbolThemeContainer.isInitialized) {
            holdSymbolThemeContainer.visibility = if (holdPopupTargetFromToken(token) != null) View.VISIBLE else View.GONE
        }
        applyColorLabel(fillValue, style.fillColor)
        applyColorLabel(pressedValue, style.pressedFillColor)
        applyColorLabel(textValue, style.textColor)
        applyColorLabel(borderValue, style.borderColor)
        borderSeek.progress = style.borderWidthDp?.toInt()?.coerceIn(0, 8) ?: 0
        borderWidthValue.text = borderWidthLabel(borderSeek.progress)
        val fontProgress = style.fontSizeSp?.let { (it.toInt() - 9).coerceIn(1, 30) } ?: 0
        fontSizeSeek.progress = fontProgress
        fontSizeValue.text = fontSizeLabel(fontProgress)
        val letterSpacingProgress = style.letterSpacingEm?.let { ((it * 100f).toInt() + 11).coerceIn(1, 51) } ?: 0
        letterSpacingSeek.progress = letterSpacingProgress
        letterSpacingValue.text = letterSpacingLabel(letterSpacingProgress)
        fontValue.text = fontLabel(style.fontFamily)
        val fontStyle = style.fontStyle ?: Typeface.NORMAL
        boldSwitch.isChecked = fontStyle == Typeface.BOLD || fontStyle == Typeface.BOLD_ITALIC
        italicSwitch.isChecked = fontStyle == Typeface.ITALIC || fontStyle == Typeface.BOLD_ITALIC
        suppressControlEvents = false
    }

    private fun selectThemeToken(token: String, label: String) {
        if (theme.adaptiveColorsEnabled) {
            selectedToken = null
            preview.selectedThemeToken = null
            selectedLabel.setText(R.string.theme_editor_no_selection)
            tokenLabel.text = ""
            optionsPanel.visibility = View.GONE
            spacebarTextContainer.visibility = View.GONE
            if (::suggestionBarBackgroundContainer.isInitialized) suggestionBarBackgroundContainer.visibility = View.GONE
            if (::actionBarBackgroundContainer.isInitialized) actionBarBackgroundContainer.visibility = View.GONE
            if (::emojiBarBackgroundContainer.isInitialized) emojiBarBackgroundContainer.visibility = View.GONE
            if (::numberRowBackgroundContainer.isInitialized) numberRowBackgroundContainer.visibility = View.GONE
            if (::arrowRowBackgroundContainer.isInitialized) arrowRowBackgroundContainer.visibility = View.GONE
            if (::scrollingTextRowBackgroundContainer.isInitialized) scrollingTextRowBackgroundContainer.visibility = View.GONE
            if (::scrollingTextThemeContainer.isInitialized) scrollingTextThemeContainer.visibility = View.GONE
            Toast.makeText(this, R.string.theme_background_disabled_adaptive, Toast.LENGTH_SHORT).show()
            return
        }
        selectedToken = token
        preview.selectedThemeToken = token
        selectedLabel.text = getString(R.string.theme_editor_selected, label)
        tokenLabel.text = getString(R.string.theme_token_value, token)
        optionsPanel.visibility = View.VISIBLE
        scrollToThemeSection()
        loadStyleIntoControls(token)
    }

    private fun scrollToThemeSection() {
        val scrollView = activity.findViewById<android.widget.ScrollView>(R.id.main_content_scroll)
            ?: return
        optionsPanel.post {
            // Walk up from optionsPanel to the ScrollView's direct child, summing y offsets
            var y = 0
            var view: View = optionsPanel
            val content = scrollView.getChildAt(0) ?: return@post
            while (view !== content) {
                y += view.top
                view = (view.parent as? View) ?: break
            }
            scrollView.smoothScrollTo(0, y)
        }
    }

    private fun refreshSelectedControls() {
        selectedToken?.let(::loadStyleIntoControls)
        refreshSymbolKeyPickerEnabled()
        refreshSymbolPanelKeyPreviews()
    }


    private fun refreshSpacebarTextSizeControl() {
        if (!::spacebarTextSizeSeek.isInitialized || !::spacebarTextSizeValue.isInitialized) return
        val size = KeyboardPrefs.getSpacebarTextSizeSp(activity)
        val progress = (size - KeyboardPrefs.MIN_SPACEBAR_TEXT_SIZE_SP)
            .coerceIn(0, KeyboardPrefs.MAX_SPACEBAR_TEXT_SIZE_SP - KeyboardPrefs.MIN_SPACEBAR_TEXT_SIZE_SP)
        if (spacebarTextSizeSeek.progress != progress) spacebarTextSizeSeek.progress = progress
        spacebarTextSizeValue.text = getString(R.string.theme_spacebar_text_size_value, size)
    }

    private fun refreshSpacebarFeedbackColorValue() {
        if (!::spacebarFeedbackColorValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.SPACEBAR_SECTION_FEEDBACK]
        applyColorLabel(spacebarFeedbackColorValue, style?.fillColor)
    }

    private fun refreshSpacebarWaveformColorValue() {
        if (!::spacebarWaveformColorValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.SPACEBAR_WAVEFORM]
        applyColorLabel(spacebarWaveformColorValue, style?.fillColor)
    }

    /** Briefly shows a sample waveform on the preview spacebar so the chosen color is visible. */
    private fun flashWaveformPreview() {
        if (!::preview.isInitialized) return
        preview.speechWaveformDemo = true
        preview.postDelayed({ preview.speechWaveformDemo = false }, 2600L)
    }

    private fun refreshSuggestionBarBackgroundValue() {
        if (!::suggestionBarBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.SUGGESTION_BAR_BACKGROUND]
        applyColorLabel(suggestionBarBackgroundValue, style?.fillColor)
    }

    private fun refreshCursorLensColorValue() {
        if (!::cursorLensColorValue.isInitialized) return
        applyColorLabel(cursorLensColorValue, theme.cursorLensColor)
    }

    private fun refreshActionBarBackgroundValue() {
        if (!::actionBarBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.ACTION_BAR_BACKGROUND]
        applyColorLabel(actionBarBackgroundValue, style?.fillColor)
    }

    private fun refreshEmojiBarBackgroundValue() {
        if (!::emojiBarBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.EMOJI_BAR_BACKGROUND]
        applyColorLabel(emojiBarBackgroundValue, style?.fillColor)
    }

    private fun refreshNumberRowBackgroundValue() {
        if (!::numberRowBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.NUMBER_ROW_BACKGROUND]
        applyColorLabel(numberRowBackgroundValue, style?.fillColor)
    }

    private fun refreshArrowRowBackgroundValue() {
        if (!::arrowRowBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.ARROW_ROW_BACKGROUND]
        applyColorLabel(arrowRowBackgroundValue, style?.fillColor)
    }

    private fun refreshScrollingTextRowBackgroundValue() {
        if (!::scrollingTextRowBackgroundValue.isInitialized) return
        val style = theme.perKeyStyles[KeyThemeTokens.SCROLLING_TEXT_ROW_BACKGROUND]
        applyColorLabel(scrollingTextRowBackgroundValue, style?.fillColor)
    }

    private fun updateRowBackgroundColor(token: String, label: String) {
        val current = theme.perKeyStyles[token] ?: KeyStyle()
        showColorPicker(label, current.fillColor, allowAlpha = true) { color ->
            theme = theme.copy(
                enabled = true,
                perKeyStyles = theme.perKeyStyles.toMutableMap().apply { put(token, current.copy(fillColor = color)) }
            )
            saveThemeAndRefresh()
            refreshEmojiBarBackgroundValue()
            refreshNumberRowBackgroundValue()
            refreshArrowRowBackgroundValue()
            refreshScrollingTextRowBackgroundValue()
        }
    }

    private fun clearRowBackgroundColor(token: String) {
        theme = theme.copy(
            enabled = true,
            perKeyStyles = theme.perKeyStyles.toMutableMap().apply { remove(token) }
        )
        saveThemeAndRefresh()
    }

    private fun updateFontStyleFromSwitches() {
        if (suppressControlEvents) return
        updateSelectedStyle { it.copy(fontStyle = resolveFontStyle()) }
        refreshSelectedControls()
    }

    private fun selectedStyle(): KeyStyle = selectedToken?.let { theme.perKeyStyles[it] } ?: KeyStyle()

    private fun letterFromThemeToken(token: String?): Char? = when {
        token != null && token.startsWith("letter_") && token.length == "letter_x".length -> token.lastOrNull()
        token != null && token.startsWith("hold_symbol_") && token.length == "hold_symbol_x".length -> token.lastOrNull()
        else -> null
    }?.takeIf { it in 'a'..'z' }

    /** A key whose long-press popup can be themed separately: letters, comma, period, number row. */
    private data class HoldPopupTarget(val holdToken: String, val baseToken: String, val name: String)

    private fun holdPopupTargetFromToken(token: String?): HoldPopupTarget? {
        letterFromThemeToken(token)?.let { letter ->
            return HoldPopupTarget(KeyThemeTokens.holdSymbol(letter), KeyThemeTokens.letter(letter), letter.uppercaseChar().toString())
        }
        return when (token) {
            KeyThemeTokens.COMMA, KeyThemeTokens.HOLD_SYMBOL_COMMA ->
                HoldPopupTarget(KeyThemeTokens.HOLD_SYMBOL_COMMA, KeyThemeTokens.COMMA, "Comma")
            KeyThemeTokens.PERIOD, KeyThemeTokens.HOLD_SYMBOL_PERIOD ->
                HoldPopupTarget(KeyThemeTokens.HOLD_SYMBOL_PERIOD, KeyThemeTokens.PERIOD, "Period")
            KeyThemeTokens.NUMBER_ROW, KeyThemeTokens.HOLD_SYMBOL_NUMBER_ROW ->
                HoldPopupTarget(KeyThemeTokens.HOLD_SYMBOL_NUMBER_ROW, KeyThemeTokens.NUMBER_ROW, "Number Row")
            else -> null
        }
    }

    private fun updateSelectedStyle(mutator: (KeyStyle) -> KeyStyle) {
        val token = selectedToken ?: return
        val current = theme.perKeyStyles[token] ?: KeyStyle()
        theme = theme.copy(
            enabled = true,
            perKeyStyles = theme.perKeyStyles.toMutableMap().apply { put(token, mutator(current)) }
        )
        saveThemeAndRefresh()
    }

    private fun resolveFontStyle(): Int? {
        val bold = boldSwitch.isChecked
        val italic = italicSwitch.isChecked
        return when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> null
        }
    }

    /**
     * The global "All Key Background Fill" is meant to be the default fill for every
     * key-shaped surface, not only letter keys. Adaptive/manual mode can leave group
     * styles behind for special keys and rows; clear only their fill values so they
     * inherit the new global fill while preserving text, border, font, and any
     * unrelated per-token customizations. Individual letter/digit/symbol overrides
     * are left intact.
     */
    /** Tokens that should follow the keyboard-wide "all keys" fill/border instead of
     *  keeping their own per-key override. */
    private val allKeyInheritTokens = setOf(
        KeyThemeTokens.SHIFT,
        KeyThemeTokens.BACKSPACE,
        KeyThemeTokens.ENTER,
        KeyThemeTokens.SYMBOLS,
        KeyThemeTokens.SPACE,
        KeyThemeTokens.COMMA,
        KeyThemeTokens.PERIOD,
        KeyThemeTokens.ARROW_LEFT,
        KeyThemeTokens.ARROW_UP,
        KeyThemeTokens.ARROW_DOWN,
        KeyThemeTokens.ARROW_RIGHT,
    )

    private fun stylesInheritingAllKeyFill(styles: Map<String, KeyStyle>): Map<String, KeyStyle> =
        styles.mapValues { (token, style) ->
            if (token in allKeyInheritTokens) style.copy(fillColor = null, pressedFillColor = null) else style
        }

    private fun stylesInheritingAllKeyPressed(styles: Map<String, KeyStyle>): Map<String, KeyStyle> =
        styles.mapValues { (token, style) ->
            if (token in allKeyInheritTokens) style.copy(pressedFillColor = null) else style
        }

    private fun stylesInheritingAllKeyBorder(styles: Map<String, KeyStyle>): Map<String, KeyStyle> =
        styles.mapValues { (token, style) ->
            if (token in allKeyInheritTokens) style.copy(borderColor = null, borderWidthDp = null) else style
        }

    private fun stylesInheritingAllKeyText(styles: Map<String, KeyStyle>): Map<String, KeyStyle> =
        styles.mapValues { (token, style) ->
            if (token in allKeyInheritTokens) style.copy(textColor = null) else style
        }

    private fun freezeAdaptiveColorsIntoManualTheme(): KeyboardTheme {
        val s = preview.snapshotAdaptiveColors()
        // Bake exactly what adaptive was showing so nothing shifts when it turns off.
        // borderColor stays null so the auto key border keeps deriving from fill/bg.
        val frozenGlobal = theme.globalKeyStyle.copy(
            fillColor = s.keyFillColor,
            pressedFillColor = s.pressedFillColor,
            textColor = s.textColor,
            borderColor = null
        )
        // Special keys and bar buttons share the slightly raised "special" fill.
        val specialStyle = KeyStyle(
            fillColor = s.specialFillColor,
            pressedFillColor = s.pressedFillColor,
            textColor = s.specialTextColor,
            borderColor = null
        )
        // Bar/row backgrounds match the keyboard background.
        val barBackgroundStyle = KeyStyle(fillColor = s.barBackgroundColor)

        val specialTokens = listOf(
            KeyThemeTokens.SHIFT, KeyThemeTokens.BACKSPACE, KeyThemeTokens.ENTER,
            KeyThemeTokens.SYMBOLS, KeyThemeTokens.SPACE, KeyThemeTokens.COMMA, KeyThemeTokens.PERIOD,
            KeyThemeTokens.ARROW_LEFT, KeyThemeTokens.ARROW_UP, KeyThemeTokens.ARROW_DOWN, KeyThemeTokens.ARROW_RIGHT,
            KeyThemeTokens.ACTION_BAR, KeyThemeTokens.SUGGESTION_BAR, KeyThemeTokens.NUMBER_ROW,
            KeyThemeTokens.EMOJI_BAR, KeyThemeTokens.TERMINAL_BAR, KeyThemeTokens.PANEL_ACTION
        )
        val backgroundTokens = listOf(
            KeyThemeTokens.ACTION_BAR_BACKGROUND, KeyThemeTokens.SUGGESTION_BAR_BACKGROUND,
            KeyThemeTokens.EMOJI_BAR_BACKGROUND, KeyThemeTokens.NUMBER_ROW_BACKGROUND,
            KeyThemeTokens.ARROW_ROW_BACKGROUND, KeyThemeTokens.ARROW_ROW,
            KeyThemeTokens.SCROLLING_TEXT_ROW, KeyThemeTokens.PANEL_SURFACE, KeyThemeTokens.PANEL_ROW
        )
        val frozen = theme.perKeyStyles.toMutableMap()
        specialTokens.forEach { frozen[it] = specialStyle }
        backgroundTokens.forEach { frozen[it] = barBackgroundStyle }

        return theme.copy(
            enabled = true,
            adaptiveColorsEnabled = false,
            keyHintColor = s.hintColor,
            panelRowColor = s.panelRowColor,
            globalKeyStyle = frozenGlobal,
            perKeyStyles = frozen
        )
    }


    private var currentSection: ThemeSection? = null
    private var lastRow = ThemeSection.SUGGESTIONS
    private var lastPanel: ThemeSection? = null
    private var showingGlobal = false
    private var mainPage = R.id.btn_theme_main_colors
    private val mainPages = mapOf(
        R.id.btn_theme_main_colors to R.id.theme_tab_basics_content,
        R.id.btn_theme_tab_style to R.id.theme_tab_style_content,
        R.id.btn_theme_tab_trail to R.id.theme_tab_trail_content,
        R.id.btn_theme_tab_effects to R.id.theme_tab_effects_content
    )

    private fun markTab(tab: TextView, active: Boolean) {
        tab.isSelected = active
        tab.setBackgroundResource(if (active) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
        tab.setTextColor(getColor(if (active) R.color.dk_text_primary else R.color.dk_text_secondary))
    }

    private fun setupThemeSectionTabs() {
        findViewById<View>(R.id.btn_theme_tab_basics).setOnClickListener { showSection(null) }
        findViewById<View>(R.id.btn_theme_tab_rows).setOnClickListener { showSection(lastRow) }
        findViewById<View>(R.id.btn_theme_tab_panels).setOnClickListener { showSection(lastPanel, global = lastPanel == null) }
        mainPages.keys.forEach { id -> findViewById<View>(id).setOnClickListener {
            mainPage = id
            showSection(null)
        } }
        showSection(null)
    }

    private fun showSection(section: ThemeSection?, global: Boolean = false) {
        val panels = global || section?.panel == true
        val changed = (showingGlobal || currentSection?.panel == true) != panels ||
            (currentSection?.panel == false) != (section?.panel == false)
        showingGlobal = global
        if (global) lastPanel = null
        currentSection = section
        if (section != null) {
            if (section.panel) lastPanel = section else lastRow = section
        }
        val symbols = section == ThemeSection.SYMBOLS
        val main = section == null && !global
        if (selectedToken?.startsWith("symbol_") != symbols || section != null && !symbols) clearPreviewSelection()
        markTab(findViewById(R.id.btn_theme_tab_basics), main)
        markTab(findViewById(R.id.btn_theme_tab_rows), section?.panel == false)
        markTab(findViewById(R.id.btn_theme_tab_panels), panels)
        fun visible(id: Int, yes: Boolean) { findViewById<View>(id).visibility = if (yes) View.VISIBLE else View.GONE }
        visible(R.id.theme_main_sections, main)
        visible(R.id.theme_scope_scroll, !main)
        visible(R.id.theme_scope_content, !main)
        visible(R.id.theme_key_title, !symbols)
        visible(R.id.theme_key_help, !symbols)
        visible(R.id.theme_symbol_key_picker_container, symbols)
        mainPages.forEach { (id, body) ->
            markTab(findViewById(id), mainPage == id)
            visible(body, main && mainPage == id || symbols && id == R.id.btn_theme_tab_style)
        }
        if (main) return
        val tabs = findViewById<LinearLayout>(R.id.theme_scope_tabs)
        if (changed || tabs.childCount == 0) {
            tabs.removeAllViews()
            val scopes = mutableListOf<ThemeSection?>()
            if (panels) scopes.add(null)
            scopes.addAll(ThemeSection.values().filter { it.panel == panels })
            for (item in scopes) {
                tabs.addView(TextView(activity).apply {
                    tag = item
                    text = item?.label ?: "Global"
                    textSize = 13f
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setOnClickListener { showSection(item, global = item == null) }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            }
        }
        for (index in 0 until tabs.childCount) {
            val tab = tabs.getChildAt(index) as TextView
            markTab(tab, tab.tag == section)
            if (tab.tag == section) tab.post {
                val rail = findViewById<android.widget.HorizontalScrollView>(R.id.theme_scope_scroll)
                if (currentSection == section && showingGlobal == global) rail.scrollTo((tab.left + tab.width/2 - rail.width/2).coerceAtLeast(0), 0)
            }
        }
        renderSection(section)
    }

    private fun editSection(section: ThemeSection, background: Boolean = false, edit: (KeyStyle) -> KeyStyle) {
        val key = if (background) section.background else section.token
        val styles = theme.perKeyStyles.toMutableMap()
        val next = edit(styles[key] ?: KeyStyle())
        if (next == KeyStyle()) styles.remove(key) else styles[key] = next
        theme = theme.copy(enabled = true, perKeyStyles = styles)
        saveThemeAndRefresh()
        if (section == ThemeSection.SYMBOLS) refreshSymbolPanelKeyPreviews()
        renderSection(section)
    }

    private fun addMotionDropdown(card: LinearLayout, section: ThemeSection?) {
        val names = activity.resources.getStringArray(R.array.panel_animation_names)
        val key = section?.token ?: "global"
        val modes = theme.panelAnimations
        val global = modes["global"]?.let { PanelAnimation.parse(it) } ?: KeyboardPrefs.getPanelAnimation(activity)
        val selected = if (section == null) global else modes[key]?.let { PanelAnimation.parse(it) }
        val options = LinearLayout(activity).apply {
            tag = "motion-options"
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        fun row() = TextView(activity).apply {
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setTextColor(DkUi.TEXT_PRIMARY)
            setBackgroundResource(R.drawable.dk_tab_unselected)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        card.addView(TextView(activity).apply {
            setText(R.string.panel_animation_title)
            setTextColor(DkUi.TEXT_SECONDARY)
            textSize = 13f
            setPadding(0,dp(10),0,dp(6))
        })
        val value = selected?.let { names[it.ordinal] } ?: "Use global · ${names[global.ordinal]}"
        val selector = row().apply {
            tag = "motion-selector"
            text = "$value   ▾"
            setTextColor(DkUi.ACCENT)
            setOnClickListener {
                val expand = options.visibility != View.VISIBLE
                options.visibility = if (expand) View.VISIBLE else View.GONE
                text = value + if (expand) "   ▴" else "   ▾"
                isSelected = expand
            }
        }
        card.addView(selector, LinearLayout.LayoutParams(-1,-2))
        val choices = mutableListOf<PanelAnimation?>()
        if (section != null) choices.add(null)
        choices.addAll(PanelAnimation.values())
        for (choice in choices) {
            options.addView(row().apply {
                text = choice?.let { names[it.ordinal] } ?: "Use global"
                markTab(this, choice == selected)
                setPadding(dp(14),dp(8),dp(14),dp(8))
                setOnClickListener {
                    options.visibility = View.GONE
                    val updated = if (choice == null) modes - key else modes + (key to choice.name)
                    theme = theme.copy(panelAnimations = updated)
                    KeyboardThemeStore.save(activity, theme)
                    preview.keyboardTheme = theme
                    renderSection(section)
                }
            }, LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(3) })
        }
        card.addView(options, LinearLayout.LayoutParams(-1,-2))
        if (section == null) card.addView(TextView(activity).apply {
            text = "Applies to every panel set to Use global. Closing plays the animation in reverse."
            textSize = 12f; setTextColor(DkUi.TEXT_SECONDARY); setPadding(0,dp(8),0,0)
        })
    }

    private fun renderSection(section: ThemeSection?) {
        val card = findViewById<LinearLayout>(R.id.theme_scope_content)
        card.removeAllViews()
        card.setPadding(dp(12), dp(12), dp(12), dp(12))
        card.background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(DkUi.SURFACE) }
        if (section == null) {
            card.addView(TextView(activity).apply {
                text = "Global"; textSize = 16f; setTypeface(typeface, Typeface.BOLD)
                setTextColor(DkUi.TEXT_PRIMARY)
            })
            addMotionDropdown(card, null)
            return
        }
        val local = theme.perKeyStyles[section.token] ?: KeyStyle()
        val surface = theme.perKeyStyles[section.background]?.fillColor
        val defaults = theme.globalKeyStyle
        fun label(title: String, size: Float = 14f) = TextView(activity).apply {
            text = title
            textSize = size
            setTextColor(DkUi.TEXT_PRIMARY)
        }
        card.addView(label(section.label, 16f).apply { setTypeface(typeface, Typeface.BOLD) })
        card.addView(label("Inherited values follow Main Keyboard. Tap a setting to customize it.", 12f).apply {
            setTextColor(DkUi.TEXT_SECONDARY); setPadding(0, dp(4), 0, dp(8))
        })
        if (section.panel) addMotionDropdown(card, section)
        fun setting(title: String, value: String, custom: Boolean, swatch: Int?, reset: () -> Unit, open: () -> Unit) {
            val row = LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(64)
            }
            val details = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(60)
                setOnClickListener { open() }
                addView(label(title))
                addView(label((if (custom) "Custom" else "Inherited") + " · " + value, 12f).apply {
                    setTextColor(if (custom) DkUi.ACCENT else DkUi.TEXT_SECONDARY)
                })
            }
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            if (swatch != null) row.addView(View(activity).apply {
                background = GradientDrawable().apply {
                    setColor(swatch); cornerRadius = dp(8).toFloat(); setStroke(dp(1), DkUi.TEXT_SECONDARY)
                }
                setOnClickListener { open() }
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
            if (custom) row.addView(label("Reset", 13f).apply {
                contentDescription = "Reset $title to Main Keyboard"
                gravity = Gravity.CENTER; minimumHeight = dp(48); minimumWidth = dp(56)
                setTextColor(DkUi.ACCENT); setOnClickListener { reset() }
            })
            card.addView(row)
        }
        fun color(title: String, custom: Int?, parent: Int?, set: (Int?) -> Unit) {
            val active = custom ?: parent
            val value = when {
                active == null -> "Auto"
                Color.alpha(active) == 0 -> "Transparent"
                else -> active.toThemeColorString()
            }
            setting(title, value, custom != null, active, { set(null) }) {
                showColorPicker(title, active, allowAlpha = true) { set(it) }
            }
        }
        color("Background", surface, theme.keyboardBackgroundColor) { c ->
            editSection(section, true) { it.copy(fillColor = c) }
        }
        val buttons = section != ThemeSection.SCROLLING
        if (buttons) {
            color("Button fill", local.fillColor, defaults.fillColor) { c -> editSection(section) { it.copy(fillColor = c) } }
            if (section in listOf(ThemeSection.NUMBERS, ThemeSection.ARROWS, ThemeSection.ACTIONS,
                    ThemeSection.TERMINAL_ROW, ThemeSection.CALCULATOR, ThemeSection.SYMBOLS, ThemeSection.EMOJI, ThemeSection.NOTES,
                    ThemeSection.TERMINAL_SYMBOLS, ThemeSection.WRITER)) {
                color("Pressed fill", local.pressedFillColor, defaults.pressedFillColor) { c -> editSection(section) { it.copy(pressedFillColor = c) } }
            }
        }
        color(if (buttons) "Text & icons" else "Text", local.textColor, defaults.textColor) { c -> editSection(section) { it.copy(textColor = c) } }
        if (buttons) {
            color("Border", local.borderColor, defaults.borderColor) { c -> editSection(section) { it.copy(borderColor = c) } }
            val width = local.borderWidthDp ?: defaults.borderWidthDp
            setting("Border width", width?.let { "${it.toInt()} dp" } ?: "Auto", local.borderWidthDp != null, null,
                { editSection(section) { it.copy(borderWidthDp = null) } }) {
                AlertDialog.Builder(activity).setTitle("Border width").setItems((0..8).map { "$it dp" }.toTypedArray()) { _, i ->
                    editSection(section) { it.copy(borderWidthDp = i.toFloat()) }
                }.show()
            }
        }
        setting("Font", fontLabel(local.fontFamily ?: defaults.fontFamily), local.fontFamily != null, null,
            { editSection(section) { it.copy(fontFamily = null) } }) {
            val fonts = listOf("Sans" to "sans", "Serif" to "serif", "Monospace" to "monospace") +
                FontStore.list(activity).map { it.name to FontStore.storedValueFor(it.path) }
            AlertDialog.Builder(activity).setTitle("Font").setItems(fonts.map { it.first }.toTypedArray()) { _, i ->
                editSection(section) { it.copy(fontFamily = fonts[i].second) }
            }.show()
        }
        if (local != KeyStyle() || surface != null) {
            card.addView(Button(activity).apply {
                text = "Reset ${section.label} to Main"; isAllCaps = false
                setBackgroundResource(R.drawable.dk_button_secondary); setTextColor(DkUi.TEXT_PRIMARY)
                setOnClickListener {
                    theme = theme.copy(perKeyStyles = theme.perKeyStyles - section.background)
                    editSection(section) { KeyStyle() }
                }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        if (section == ThemeSection.SCROLLING) {
            (scrollingTextThemeContainer.parent as? LinearLayout)?.removeView(scrollingTextThemeContainer)
            card.addView(scrollingTextThemeContainer)
            scrollingTextThemeContainer.visibility = View.VISIBLE
        }
    }
    private fun saveThemeAndRefresh() {
        KeyboardThemeStore.save(this, theme)
        preview.keyboardTheme = theme
        suppressControlEvents = true
        horrorKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS
        aresKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS
        signalLossKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
        encryptedKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ENCRYPTED_KEYS
        rgbKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        refreshRgbSpeedUi()
        livingKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        penumbraKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_PENUMBRA_KEYS
        refreshBreathing()
        suppressControlEvents = false
        refreshScrollingTextRowBackgroundValue()
        refreshEffectColorControls()
    }

    private fun refreshKeyboardBackgroundValue() {
        val imageUri = theme.keyboardBackgroundImageUri?.takeIf { it.isNotBlank() }
        if (imageUri == null) {
            // Unchanged keyboard background (the default color) reads as "Default".
            val c = theme.keyboardBackgroundColor
            if (c == null || c == KeyboardTheme.default().keyboardBackgroundColor) {
                keyboardBackgroundValue.text = getString(R.string.theme_color_default)
                keyboardBackgroundValue.setBackgroundColor(Color.TRANSPARENT)
                keyboardBackgroundValue.setTextColor(DkUi.TEXT_PRIMARY)
            } else {
                applyColorLabel(keyboardBackgroundValue, c)
            }
        } else {
            keyboardBackgroundValue.text = runCatching { displayNameForUri(Uri.parse(imageUri)) }
                .getOrElse { Uri.parse(imageUri).lastPathSegment ?: "Background image" }
            keyboardBackgroundValue.setBackgroundColor(Color.TRANSPARENT)
            keyboardBackgroundValue.setTextColor(DkUi.TEXT_PRIMARY)
        }
        val backgroundControlsEnabled = !theme.adaptiveColorsEnabled
        findViewById<Button>(R.id.btn_beast_video).isEnabled = backgroundControlsEnabled
        findViewById<Button>(R.id.btn_pick_video).isEnabled = backgroundControlsEnabled
        findViewById<Button>(R.id.btn_stop_video).isEnabled = theme.keyboardVideo != null
        if (theme.keyboardVideo != null && backgroundControlsEnabled) {
            keyboardBackgroundValue.setBackgroundColor(Color.TRANSPARENT)
            keyboardBackgroundValue.setTextColor(DkUi.TEXT_PRIMARY)
            keyboardBackgroundValue.setText(if (theme.keyboardVideo == "beast") R.string.video_beast else R.string.video_local)
        }
        runCatching { findViewById<Button>(R.id.btn_pick_keyboard_background_image).isEnabled = backgroundControlsEnabled }
        runCatching { findViewById<Button>(R.id.btn_clear_keyboard_background_image).isEnabled = backgroundControlsEnabled }
        runCatching { findViewById<Button>(R.id.btn_readjust_keyboard_background_image).apply { visibility = if (imageUri != null) View.VISIBLE else View.GONE; isEnabled = backgroundControlsEnabled && imageUri != null } }
    }

    private fun refreshAllKeyFillValue() {
        applyColorLabel(allKeyFillValue, theme.globalKeyStyle.fillColor)
    }

    private fun refreshAllKeyPressedValue() {
        if (!::allKeyPressedValue.isInitialized) return
        applyColorLabel(allKeyPressedValue, theme.globalKeyStyle.pressedFillColor)
    }

    private fun refreshAllKeyTextColorValue() {
        if (!::allKeyTextColorValue.isInitialized) return
        val color = theme.globalKeyStyle.textColor
        allKeyTextColorValue.text = color?.toThemeColorString() ?: "Auto"
        allKeyTextColorValue.setBackgroundColor(color ?: Color.TRANSPARENT)
        allKeyTextColorValue.setTextColor(when {
            color == null -> DkUi.TEXT_PRIMARY
            isDark(color) -> Color.WHITE
            else -> Color.parseColor("#FF111827")
        })
    }

    private fun refreshAllKeyBorderValue() {
        if (!::allKeyBorderValue.isInitialized) return
        applyColorLabel(allKeyBorderValue, theme.globalKeyStyle.borderColor)
        suppressControlEvents = true
        allKeyBorderWidthSeek.progress = theme.globalKeyStyle.borderWidthDp?.toInt()?.coerceIn(0, 8) ?: 0
        suppressControlEvents = false
        allKeyBorderWidthValue.text = if (allKeyBorderWidthSeek.progress == 0) {
            getString(R.string.theme_all_key_border_width_zero)
        } else {
            getString(R.string.theme_border_width_value, allKeyBorderWidthSeek.progress)
        }
    }

    private fun setKeyEffect(effect: String) {
        theme = theme.copy(enabled = true, keyEffect = effect)
        saveThemeAndRefresh()
        // Update all effect switches to reflect the new state
        suppressControlEvents = true
        horrorKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_BLOOD_KEYS
        aresKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ARES_KEYS
        signalLossKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
        encryptedKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_ENCRYPTED_KEYS
        rgbKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_RGB_KEYS
        livingKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_LIVING_KEYS
        penumbraKeyEffectSwitch.isChecked = theme.keyEffect == KeyboardTheme.EFFECT_PENUMBRA_KEYS
        refreshBreathing()
        suppressControlEvents = false
        refreshEffectColorControls()
    }

    /** One customizable color slot of a key effect, wired to a row in the Effect Colors card. */
    private class EffectColorSlot(
        val effect: String,
        val title: String,
        val get: (EffectColors) -> Int?,
        val set: (EffectColors, Int?) -> EffectColors
    )

    /** A built row: which effect it belongs to, its container view, and a closure to refresh its swatch. */
    private class EffectColorRowUi(val effect: String, val group: View, val refreshSwatch: () -> Unit)

    private lateinit var effectColorsContainer: LinearLayout
    private lateinit var effectColorsEmptyHint: TextView
    private val effectColorRows = mutableListOf<EffectColorRowUi>()

    /**
     * Builds the per-effect color rows once. Each row reuses the shared [showColorPicker] idiom and
     * writes into [theme].effectColors, then [saveThemeAndRefresh] persists and re-renders the live
     * preview. Rows are revealed per selected effect by [refreshEffectColorControls]; nothing here
     * duplicates the color-picker screen.
     */
    private fun setupEffectColorControls() {
        effectColorsContainer = findViewById(R.id.ll_theme_effect_colors)
        effectColorsContainer.removeAllViews()
        effectColorRows.clear()

        fun styleSecondaryButton(button: Button) {
            button.isAllCaps = false
            button.setTextColor(getColor(R.color.dk_text_primary))
            button.setBackgroundResource(R.drawable.dk_button_secondary)
        }

        effectColorsEmptyHint = TextView(this).apply {
            text = getString(R.string.theme_effect_colors_hint)
            textSize = 12f
            setTextColor(getColor(R.color.dk_text_secondary))
        }
        effectColorsContainer.addView(effectColorsEmptyHint)

        val slots = listOf(
            EffectColorSlot(KeyboardTheme.EFFECT_BREATHING, getString(R.string.breath_color), { it.breathing }) { ec, c -> ec.copy(breathing = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_BLOOD_KEYS, "Blood color", { it.blood }) { ec, c -> ec.copy(blood = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_ARES_KEYS, "Ares color", { it.ares }) { ec, c -> ec.copy(ares = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS, "Left split color", { it.signalLossLeft }) { ec, c -> ec.copy(signalLossLeft = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS, "Right split color", { it.signalLossRight }) { ec, c -> ec.copy(signalLossRight = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS, "Highlight color", { it.signalLossSlice }) { ec, c -> ec.copy(signalLossSlice = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_RGB_KEYS, "Cycle color A", { it.rgbColorA }) { ec, c -> ec.copy(rgbColorA = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_RGB_KEYS, "Cycle color B", { it.rgbColorB }) { ec, c -> ec.copy(rgbColorB = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_ENCRYPTED_KEYS, "Cipher text color", { it.encrypted }) { ec, c -> ec.copy(encrypted = c) },
            EffectColorSlot(KeyboardTheme.EFFECT_LIVING_KEYS, "Living color", { it.living }) { ec, c -> ec.copy(living = c) }
        )

        for (slot in slots) {
            val group = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            group.addView(TextView(this).apply {
                text = slot.title
                textSize = 13f
                setTextColor(getColor(R.color.dk_text_primary))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, 0)
            }
            val value = TextView(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(12), 0)
                textSize = 13f
            }
            applyColorLabel(value, slot.get(theme.effectColors))
            row.addView(value, LinearLayout.LayoutParams(0, dp(40), 1f))
            row.addView(Button(this).apply {
                text = getString(R.string.theme_pick_color)
                styleSecondaryButton(this)
                setOnClickListener {
                    // Custom effect colors are opaque tints; alpha is not meaningful for them.
                    showColorPicker(slot.title, slot.get(theme.effectColors), allowAlpha = false) { color ->
                        theme = theme.copy(enabled = true, effectColors = slot.set(theme.effectColors, color))
                        saveThemeAndRefresh()
                        applyColorLabel(value, color)
                        preview.invalidate()
                    }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
            group.addView(row)
            effectColorsContainer.addView(group)
            effectColorRows.add(EffectColorRowUi(slot.effect, group) { applyColorLabel(value, slot.get(theme.effectColors)) })
        }
        refreshEffectColorControls()
    }

    /** Reveals only the color rows for the currently selected effect and refreshes their swatches. */
    private fun refreshEffectColorControls() {
        if (!::effectColorsContainer.isInitialized) return
        var anyVisible = false
        for (row in effectColorRows) {
            val visible = row.effect == theme.keyEffect
            row.group.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible) {
                row.refreshSwatch()
                anyVisible = true
            }
        }
        effectColorsEmptyHint.visibility = if (anyVisible) View.GONE else View.VISIBLE
    }

    private fun refreshKeyHintColorValue() {
        val color = theme.keyHintColor
        keyHintColorValue.text = color?.toThemeColorString() ?: "Auto"
        keyHintColorValue.setBackgroundColor(color ?: Color.TRANSPARENT)
        keyHintColorValue.setTextColor(when {
            color == null -> DkUi.TEXT_PRIMARY
            isDark(color) -> Color.WHITE
            else -> Color.parseColor("#FF111827")
        })
    }


    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun applyColorLabel(label: TextView, color: Int?) {
        // A fully-transparent value means "not set" (inherits / floating), so show it
        // as Default rather than a raw #00…… code.
        val unset = color == null || Color.alpha(color) == 0
        label.text = if (unset) getString(R.string.theme_color_default) else color!!.toThemeColorString()
        label.setBackgroundColor(if (unset) Color.TRANSPARENT else color!!)
        label.setTextColor(when {
            unset -> DkUi.TEXT_PRIMARY
            isDark(color!!) -> Color.WHITE
            else -> Color.parseColor("#FF111827")
        })
    }

    private fun borderWidthLabel(progress: Int): String = if (progress == 0) {
        getString(R.string.theme_border_width_zero)
    } else {
        getString(R.string.theme_border_width_value, progress)
    }

    private fun fontSizeLabel(progress: Int): String = if (progress == 0) {
        getString(R.string.theme_font_size_default)
    } else {
        getString(R.string.theme_font_size_value, progress + 9)
    }

    private fun letterSpacingLabel(progress: Int): String = if (progress == 0) {
        getString(R.string.theme_letter_spacing_default)
    } else {
        getString(R.string.theme_letter_spacing_value, (progress - 11) / 100f)
    }

    private fun fontLabel(value: String?): String {
        if (value.isNullOrBlank()) return getString(R.string.theme_font_default)
        val path = FontStore.pathFromStoredValue(value)
        if (path != null) return FontStore.list(this).firstOrNull { it.path == path }?.name ?: path.substringAfterLast('/')
        return value
    }

    private fun displayNameForUri(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null).use { cursor ->
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment ?: "imported_font.ttf"
    }

    private fun isDark(color: Int): Boolean {
        val r = color ushr 16 and 0xFF
        val g = color ushr 8 and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) < 150
    }

    private fun adjustPressedColor(color: Int): Int {
        val alpha = color ushr 24 and 0xFF
        val red = ((color ushr 16 and 0xFF) * 0.90f).toInt().coerceIn(0, 255)
        val green = ((color ushr 8 and 0xFF) * 0.90f).toInt().coerceIn(0, 255)
        val blue = ((color and 0xFF) * 0.90f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun simpleSeekListener(onChanged: () -> Unit): SeekBar.OnSeekBarChangeListener =
        object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = onChanged()
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        }
}
