package com.tmwrath.evokb

import android.Manifest
import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.graphics.Color
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.drawerlayout.widget.DrawerLayout
import android.provider.OpenableColumns
import com.tmwrath.evokb.data.CalibrationStore
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.keyboard.WebPanelPolicy
import com.tmwrath.evokb.speech.RhotacismTrainingStore
import java.io.File

class MainActivity : AppCompatActivity() {

    internal val toolsPage by lazy { ToolsPage(this, { notesSettingsController.refresh() }, { clipboardSettingsController.refresh() }, { dictionarySettingsController.refresh() }, { clipboardSettingsController.showingStars() }) }
    private fun bindAbout() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<TextView>(R.id.about_version).text = getString(R.string.about_version, version)
        fun asset(path: String) = assets.open(path).bufferedReader().use { it.readText() }
        fun disclosure(buttonId: Int, bodyId: Int, load: () -> CharSequence) {
            val button = findViewById<Button>(buttonId)
            val body = findViewById<TextView>(bodyId)
            val title = button.text
            button.setOnClickListener {
                val opening = body.visibility != View.VISIBLE
                if (opening && body.text.isEmpty()) body.text = load()
                body.visibility = if (opening) View.VISIBLE else View.GONE
                button.text = if (opening) getString(R.string.about_hide, title) else title
            }
        }
        disclosure(R.id.about_notice, R.id.about_notice_body) {
            asset("voice/ATTRIBUTION.txt") + "\n\n" + asset("voice/NOTICE")
        }
        disclosure(R.id.about_apache, R.id.about_apache_body) { asset("voice/licenses/model-Apache-2.0.txt") }
        disclosure(R.id.about_credits, R.id.about_credits_body) { getText(R.string.about_credits_text) }
        disclosure(R.id.about_font, R.id.about_font_body) { asset("fonts/OFL-NotoSansSymbols2.txt") }
        disclosure(R.id.about_unicode, R.id.about_unicode_body) { asset("licenses/Unicode.txt") }
        disclosure(R.id.about_scowl, R.id.about_scowl_body) { asset("licenses/SCOWL.txt") }
    }

    private enum class SettingsTab { Setup, Presets, Test, Input, Layout, Theme, Feedback, Config, Dictionary, Notes, Clipboard, About, Dev }

    companion object {
        /** Optional intent extra: name of a [SettingsTab] to open on launch (used by the IME's "manage notes"). */
        const val EXTRA_OPEN_TAB = "open_tab"

        /** [EXTRA_OPEN_TAB] value for the Notes section, for callers outside this class. */
        const val TAB_NOTES = "Notes"

        /** [EXTRA_OPEN_TAB] value for the Dictionary section (action-bar Dictionary button). */
        const val TAB_DICTIONARY = "Dictionary"
    }

    private fun applyOpenTabExtra(intent: Intent?) {
        val name = intent?.getStringExtra(EXTRA_OPEN_TAB) ?: return
        runCatching { SettingsTab.valueOf(name) }.getOrNull()?.let { selectSettingsTab(it) }
    }

    /**
     * Replaces [recreate] after config imports: finishes the current activity and starts a
     * completely fresh one so stale switch-state from [android.app.Activity.onSaveInstanceState]
     * can't be restored and overwrite the newly-imported SharedPreferences values.
     */
    private fun freshRestart() {
        finish()
        startActivity(Intent(this, MainActivity::class.java))
    }

    // Strong reference required: SharedPreferences holds listeners weakly.
    // Debounced: seekbars write prefs on every tick and the refresh reloads the theme.
    private lateinit var settingsAppearance: SettingsAppearance
    internal val editorPalette get() = settingsAppearance.palette
    private val inputPreviewRefreshRunnable = Runnable {
        refreshInputActionPreview()
        settingsAppearance.refresh()
    }
    private val inputPreviewPrefsListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            window.decorView.removeCallbacks(inputPreviewRefreshRunnable)
            window.decorView.postDelayed(inputPreviewRefreshRunnable, 80L)
        }

    private lateinit var tabViews: Map<SettingsTab, TextView>
    private lateinit var sectionViews: Map<SettingsTab, View>
    private lateinit var layoutSettingsController: LayoutSettingsController
    private lateinit var themeEditorController: ThemeEditorController
    private lateinit var presetSettingsController: PresetSettingsController
    private lateinit var configSettingsController: ConfigSettingsController
    private lateinit var dictionarySettingsController: DictionarySettingsController
    private lateinit var notesSettingsController: NotesSettingsController
    private lateinit var clipboardSettingsController: ClipboardSettingsController
    private var currentSettingsTab: SettingsTab = SettingsTab.Input
    private var currentInputPreviewKey: Char? = null
    private var inputPreviewBuffer: StringBuilder? = null
    private var pendingKeywordSoundUri: Uri? = null
    private var pendingKeywordSoundLabel: String = ""
    private var setupWizardAutoLaunched = false
    private var defaultImeObserver: ContentObserver? = null

    private val configImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        layoutSettingsController.handleConfigImportResult(uri)
    }

    private val configExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        layoutSettingsController.handleConfigExportResult(uri)
    }

    private val configDataImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        configSettingsController.handleImportResult(uri)
    }

    private val configDataExportJsonLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        configSettingsController.handleJsonExportResult(uri)
    }

    private val configDataExportZipLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        configSettingsController.handleZipExportResult(uri)
    }

    private val fontImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        themeEditorController.handleFontImportResult(uri)
    }

    private val videoLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) themeEditorController.importVideo(uri)
    }

    private val backgroundImageLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        themeEditorController.handleBackgroundImageResult(uri)
    }

    private val keywordSoundLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)
        }
        pendingKeywordSoundUri = uri
        pendingKeywordSoundLabel = displayNameForUri(uri)
        findViewById<TextView>(R.id.tv_keyword_sound_selected).text = pendingKeywordSoundLabel
    }

    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Toast.makeText(
            this,
            if (granted) "Microphone permission enabled for EvoKB voice input" else "Microphone permission denied",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<Button>(R.id.check_updates).setOnClickListener {
            // The IME has no Internet permission. Only hand off the fixed project ID.
            val companion = Intent().setClassName("com.tmwrath.tmw", "com.tmwrath.tmw.UpdateActivity")
                .putExtra("project", "com.tmwrath.evokb")
            runCatching { startActivity(companion) }.onFailure {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/TMWrath/EvoKB/releases"))) }.onFailure {
                    Toast.makeText(this, "Install T.M. Wrath or a browser to check for updates.", Toast.LENGTH_LONG).show()
                }
            }
        }
        enableImmersiveMode()
        applySystemBarPadding(R.id.drawer_layout, applyTop = true, applyBottom = true)
        applySystemBarPadding(R.id.nav_drawer, applyTop = true, applyBottom = true)
        setupSettingsTabs()
        applyOpenTabExtra(intent)
        layoutSettingsController = LayoutSettingsController(
            this,
            configImportLauncher,
            configExportLauncher,
            recreateHost = { freshRestart() }
        ).also { it.bind() }
        themeEditorController = ThemeEditorController(this, fontImportLauncher, backgroundImageLauncher, videoLauncher).also { it.bind() }
        presetSettingsController = PresetSettingsController(this).also { it.bind() }
        configSettingsController = ConfigSettingsController(
            this,
            configDataImportLauncher,
            configDataExportJsonLauncher,
            configDataExportZipLauncher,
            onConfigChanged = { freshRestart() }
        ).also { it.bind() }
        dictionarySettingsController = DictionarySettingsController(this).also { it.bind() }
        notesSettingsController = NotesSettingsController(this).also { it.bind() }
        clipboardSettingsController = ClipboardSettingsController(this).also { it.bind() }
        setupActiveTabResetButton()
        setupCrashReportCard()
        maybePromptCrashReport()

        findViewById<Button>(R.id.btn_enable_keyboard).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<Button>(R.id.btn_switch_input).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        findViewById<Button>(R.id.btn_calibrate_drawer)?.setOnClickListener {
            startActivity(Intent(this, CalibrationActivity::class.java))
        }

        findViewById<Button>(R.id.btn_open_setup_wizard).setOnClickListener {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        bindAbout()
        findViewById<Button>(R.id.btn_open_feature_guide).setOnClickListener {
            startActivity(Intent(this, FeatureGuideActivity::class.java))
        }

        settingsAppearance = SettingsAppearance(findViewById(R.id.drawer_layout))
        settingsAppearance.refresh()
        setupInputActionPreview()
        // Keep the Input preview live: any keyboard pref or theme change repaints it.
        KeyboardPrefs.registerChangeListener(this, inputPreviewPrefsListener)
        com.tmwrath.evokb.theme.KeyboardThemeStore.registerChangeListener(this, inputPreviewPrefsListener)

        findViewById<Button>(R.id.btn_gesture_lab).setOnClickListener {
            startActivity(Intent(this, GestureLabActivity::class.java))
        }

        findViewById<Button>(R.id.btn_writer_trainer).setOnClickListener {
            startActivity(Intent(this, WriterTrainerActivity::class.java))
        }
        findViewById<Button>(R.id.btn_rhotacism_trainer).setOnClickListener {
            startActivity(Intent(this, RhotacismTrainerActivity::class.java))
        }

        val etTestInput = findViewById<EditText>(R.id.et_test_input)

        findViewById<SwitchCompat>(R.id.sw_magnet_keys).apply {
            isChecked = KeyboardPrefs.isMagnetKeysEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setMagnetKeysEnabled(this@MainActivity, isChecked)
                refreshMagnetStrengthUi()
            }
        }

        findViewById<SwitchCompat>(R.id.sw_autocorrect).apply {
            isChecked = KeyboardPrefs.isAutocorrectEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setAutocorrectEnabled(this@MainActivity, isChecked)
            }
        }

        findViewById<SwitchCompat>(R.id.sw_sentence_caps).apply {
            isChecked = KeyboardPrefs.isSentenceCapitalizationEnabled(this@MainActivity)

            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setSentenceCapitalizationEnabled(this@MainActivity, isChecked)
            }
        }

        findViewById<SwitchCompat>(R.id.sw_gesture_typing).apply {
            isChecked = KeyboardPrefs.isGestureTypingEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setGestureTypingEnabled(this@MainActivity, isChecked)
                themeEditorController.refreshGestureTrailUi()
            }
        }


        findViewById<SwitchCompat>(R.id.sw_arrow_word_jump).apply {
            isChecked = KeyboardPrefs.isArrowDoubleTapWordJumpEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setArrowDoubleTapWordJumpEnabled(this@MainActivity, isChecked)
            }
        }

        run {
            val label = findViewById<TextView>(R.id.tv_long_press_delay_value)
            val seek = findViewById<SeekBar>(R.id.seek_long_press_delay)
            fun refresh(delay: Int) { label.text = getString(R.string.long_press_delay_label, delay) }
            seek.max = (KeyboardPrefs.MAX_LONG_PRESS_DELAY_MS - KeyboardPrefs.MIN_LONG_PRESS_DELAY_MS) / 25
            seek.progress = (KeyboardPrefs.getLongPressDelayMs(this) - KeyboardPrefs.MIN_LONG_PRESS_DELAY_MS) / 25
            refresh(KeyboardPrefs.getLongPressDelayMs(this))
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val delay = KeyboardPrefs.MIN_LONG_PRESS_DELAY_MS + progress * 25
                    KeyboardPrefs.setLongPressDelayMs(this@MainActivity, delay)
                    refresh(delay)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }

        run {
            val label = findViewById<TextView>(R.id.tv_writer_commit_delay_value)
            val seek = findViewById<SeekBar>(R.id.seek_writer_commit_delay)
            fun refresh(delay: Int) { label.text = getString(R.string.writer_commit_delay_label, delay) }
            seek.max = (KeyboardPrefs.MAX_WRITER_COMMIT_DELAY_MS - KeyboardPrefs.MIN_WRITER_COMMIT_DELAY_MS) / 50
            seek.progress = (KeyboardPrefs.getWriterCommitDelayMs(this) - KeyboardPrefs.MIN_WRITER_COMMIT_DELAY_MS) / 50
            refresh(KeyboardPrefs.getWriterCommitDelayMs(this))
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val delay = KeyboardPrefs.MIN_WRITER_COMMIT_DELAY_MS + progress * 50
                    KeyboardPrefs.setWriterCommitDelayMs(this@MainActivity, delay)
                    refresh(delay)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }

        findViewById<SwitchCompat>(R.id.sw_speech_to_text).apply {
            isChecked = KeyboardPrefs.isSpeechToTextEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setSpeechToTextEnabled(this@MainActivity, isChecked)
            }
        }
        findViewById<SwitchCompat>(R.id.sw_trainer).apply {
            isChecked = KeyboardPrefs.trainerEnabled(this@MainActivity)
            val open = this@MainActivity.findViewById<Button>(R.id.btn_rhotacism_trainer)
            open.visibility = if (isChecked) android.view.View.VISIBLE else android.view.View.GONE
            setOnCheckedChangeListener { _, checked ->
                KeyboardPrefs.setTrainerEnabled(this@MainActivity, checked)
                open.visibility = if (checked) android.view.View.VISIBLE else android.view.View.GONE
            }
        }
        findViewById<Button>(R.id.btn_request_mic_permission).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Microphone permission is already enabled", Toast.LENGTH_SHORT).show()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        bindEnterLongPressBehaviorSpinner()

        val touchExpansionLabel = findViewById<TextView>(R.id.tv_key_touch_expansion_value)
        val touchExpansionSeek = findViewById<SeekBar>(R.id.seek_key_touch_expansion)
        findViewById<AccuracyPreviewView>(R.id.preview_key_touch_expansion).mode = AccuracyPreviewView.PreviewMode.KeyHitbox
        findViewById<AccuracyPreviewView>(R.id.preview_adaptive_touch_expansion).mode = AccuracyPreviewView.PreviewMode.AdaptiveTouch
        findViewById<AccuracyPreviewView>(R.id.preview_spacebar_reach).mode = AccuracyPreviewView.PreviewMode.SpacebarReach
        touchExpansionSeek.max = KeyboardPrefs.MAX_KEY_TOUCH_EXPANSION_DP - KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP
        refreshTouchExpansionControls(touchExpansionLabel, touchExpansionSeek)
        touchExpansionSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                KeyboardPrefs.setKeyTouchExpansionDp(this@MainActivity, KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP + progress)
                refreshTouchExpansionControls(touchExpansionLabel, touchExpansionSeek)
                refreshAccuracyPreviews()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<SwitchCompat>(R.id.sw_adaptive_touch_expansion).apply {
            isChecked = KeyboardPrefs.isAdaptiveTouchExpansionEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setAdaptiveTouchExpansionEnabled(this@MainActivity, isChecked)
                refreshAccuracyPreviews()
            }
        }
        val magnetStrengthLabel = findViewById<TextView>(R.id.tv_magnet_strength_value)
        val magnetStrengthSeek = findViewById<SeekBar>(R.id.seek_magnet_strength)
        magnetStrengthSeek.max = KeyboardPrefs.MAX_MAGNET_STRENGTH - KeyboardPrefs.MIN_MAGNET_STRENGTH
        magnetStrengthSeek.progress = KeyboardPrefs.getMagnetStrength(this) - KeyboardPrefs.MIN_MAGNET_STRENGTH
        updateMagnetStrengthLabel(magnetStrengthLabel, KeyboardPrefs.getMagnetStrength(this))
        magnetStrengthSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val strength = KeyboardPrefs.MIN_MAGNET_STRENGTH + progress
                KeyboardPrefs.setMagnetStrength(this@MainActivity, strength)
                updateMagnetStrengthLabel(magnetStrengthLabel, strength)
                refreshAccuracyPreviews()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<SwitchCompat>(R.id.sw_debug_mode).setOnCheckedChangeListener { _, isChecked ->
            DebugPrefs.setDebugMode(this, isChecked)
        }

        findViewById<SwitchCompat>(R.id.sw_debug_show_touches).apply {
            isChecked = DebugPrefs.areTouchesShown(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                DebugPrefs.setShowTouches(this@MainActivity, isChecked)
            }
        }

        findViewById<SwitchCompat>(R.id.sw_debug_overlay).apply {
            isChecked = DebugPrefs.isCalibrationOverlayEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                DebugPrefs.setCalibrationOverlayEnabled(this@MainActivity, isChecked)
            }
        }

        findViewById<Button>(R.id.btn_debug_interaction_log).setOnClickListener {
            toggleInteractionLogRecording()
        }
        updateInteractionLogUi()

        val vibrationLabel = findViewById<TextView>(R.id.tv_vibration_strength_value)
        val vibrationSeek = findViewById<SeekBar>(R.id.seek_vibration_strength)
        vibrationSeek.max = KeyboardPrefs.MAX_VIBRATION_STRENGTH - KeyboardPrefs.MIN_VIBRATION_STRENGTH
        vibrationSeek.progress = KeyboardPrefs.getVibrationStrength(this) - KeyboardPrefs.MIN_VIBRATION_STRENGTH
        updateVibrationStrengthLabel(vibrationLabel, KeyboardPrefs.getVibrationStrength(this))
        vibrationSeek.isEnabled = KeyboardPrefs.isVibrateOnKeypressEnabled(this)
        vibrationSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val strength = KeyboardPrefs.MIN_VIBRATION_STRENGTH + progress
                KeyboardPrefs.setVibrationStrength(this@MainActivity, strength)
                updateVibrationStrengthLabel(vibrationLabel, strength)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<SwitchCompat>(R.id.sw_vibrate_on_keypress).apply {
            isChecked = KeyboardPrefs.isVibrateOnKeypressEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setVibrateOnKeypressEnabled(this@MainActivity, isChecked)
                vibrationSeek.isEnabled = isChecked
            }
        }

        findViewById<SwitchCompat>(R.id.sw_sound_on_keypress).apply {
            isChecked = KeyboardPrefs.isSoundOnKeypressEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setSoundOnKeypressEnabled(this@MainActivity, isChecked)
            }
        }

        findViewById<SwitchCompat>(R.id.sw_hold_delete).apply {
            isChecked = KeyboardPrefs.isHoldDeleteEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setHoldDeleteEnabled(this@MainActivity, isChecked)
            }
        }


        findViewById<Button>(R.id.btn_test_keyboard).setOnClickListener {
            etTestInput.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etTestInput, InputMethodManager.SHOW_IMPLICIT)
        }

        bindKeywordSoundPanel()

        setupDefaultImeObserver()
        maybeAutoLaunchSetupWizard(savedInstanceState)
    }

    private fun maybeAutoLaunchSetupWizard(savedInstanceState: Bundle?) {
        if (savedInstanceState != null || setupWizardAutoLaunched) return
        findViewById<View>(R.id.drawer_layout).post {
            if (setupWizardAutoLaunched) return@post
            if (!isEvolutionKeyboardEnabled() || !isEvolutionKeyboardDefault()) {
                setupWizardAutoLaunched = true
                startActivity(Intent(this, SetupWizardActivity::class.java))
            }
        }
    }

    private fun refreshInputControls() {
        findViewById<SwitchCompat>(R.id.sw_autocorrect).isChecked = KeyboardPrefs.isAutocorrectEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_sentence_caps).isChecked = KeyboardPrefs.isSentenceCapitalizationEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_arrow_word_jump).isChecked = KeyboardPrefs.isArrowDoubleTapWordJumpEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_speech_to_text).isChecked = KeyboardPrefs.isSpeechToTextEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_trainer).isChecked = KeyboardPrefs.trainerEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_double_space_period).isChecked = KeyboardPrefs.isDoubleSpacePeriodEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_hold_delete).isChecked = KeyboardPrefs.isHoldDeleteEnabled(this)

        val longPressDelay = KeyboardPrefs.getLongPressDelayMs(this)
        findViewById<TextView>(R.id.tv_long_press_delay_value).text = getString(R.string.long_press_delay_label, longPressDelay)
        findViewById<SeekBar>(R.id.seek_long_press_delay).progress =
            (longPressDelay - KeyboardPrefs.MIN_LONG_PRESS_DELAY_MS) / 25

        val writerCommitDelay = KeyboardPrefs.getWriterCommitDelayMs(this)
        findViewById<TextView>(R.id.tv_writer_commit_delay_value).text = getString(R.string.writer_commit_delay_label, writerCommitDelay)
        findViewById<SeekBar>(R.id.seek_writer_commit_delay).progress =
            (writerCommitDelay - KeyboardPrefs.MIN_WRITER_COMMIT_DELAY_MS) / 50

        findViewById<Spinner>(R.id.sp_enter_long_press_behavior).setSelection(
            KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS.indexOf(KeyboardPrefs.getEnterLongPressBehavior(this)).coerceAtLeast(0),
            false
        )
        refreshInputActionPreview()
        currentInputPreviewKey?.let { key ->
            inputPreviewBuffer?.let { buffer -> showInputPreviewKeyPanel(key, buffer) }
        }
    }

    override fun onResume() {
        super.onResume()
        settingsAppearance.refresh()
        updateCalibrationStatus()
        refreshInputActionPreview()
        findViewById<SwitchCompat>(R.id.sw_debug_mode).isChecked = DebugPrefs.isDebugMode(this)
        findViewById<SwitchCompat>(R.id.sw_debug_show_touches).isChecked = DebugPrefs.areTouchesShown(this)
        findViewById<SwitchCompat>(R.id.sw_debug_overlay).isChecked = DebugPrefs.isCalibrationOverlayEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_magnet_keys).isChecked = KeyboardPrefs.isMagnetKeysEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_autocorrect).isChecked = KeyboardPrefs.isAutocorrectEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_gesture_typing).isChecked = KeyboardPrefs.isGestureTypingEnabled(this)
        findViewById<Spinner>(R.id.sp_enter_long_press_behavior).setSelection(KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS.indexOf(KeyboardPrefs.getEnterLongPressBehavior(this)).coerceAtLeast(0), false)
        refreshTouchExpansionControls(findViewById(R.id.tv_key_touch_expansion_value), findViewById(R.id.seek_key_touch_expansion))
        findViewById<SwitchCompat>(R.id.sw_adaptive_touch_expansion).isChecked = KeyboardPrefs.isAdaptiveTouchExpansionEnabled(this)
        themeEditorController.refreshGestureTrailUi()
        refreshMagnetStrengthUi()
        updateInteractionLogUi()
        findViewById<SwitchCompat>(R.id.sw_vibrate_on_keypress).isChecked = KeyboardPrefs.isVibrateOnKeypressEnabled(this)
        findViewById<SeekBar>(R.id.seek_vibration_strength).isEnabled = KeyboardPrefs.isVibrateOnKeypressEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_sound_on_keypress).isChecked = KeyboardPrefs.isSoundOnKeypressEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_hold_delete).isChecked = KeyboardPrefs.isHoldDeleteEnabled(this)
        updateKeyboardSetupButtons()
        updateSetupWizard()
        refreshKeywordSoundRules()
        if (::layoutSettingsController.isInitialized) layoutSettingsController.refresh()
        if (::themeEditorController.isInitialized) themeEditorController.refreshPreviewFromPrefs()
        if (::presetSettingsController.isInitialized) presetSettingsController.refresh()
        // Notes can change while we're paused (NoteEditorActivity, the keyboard's composer).
        if (::notesSettingsController.isInitialized) notesSettingsController.refresh()
        // Clips can change while we're paused (copies captured by the keyboard).
        if (::clipboardSettingsController.isInitialized) clipboardSettingsController.refresh()
        refreshSupporterCard()
    }

    // ---- Crash reporting (so a tester can send us logs) ----------------------------------------

    private var crashStatusView: TextView? = null

    /** If a crash was recorded since the user last saw this prompt, offer to send it on app open. */
    private fun maybePromptCrashReport() {
        if (!CrashReporter.hasUnseen(this)) return
        val count = CrashReporter.reportCount(this)
        CrashReporter.markSeen(this)
        AlertDialog.Builder(this)
            .setTitle("DriftKey crashed")
            .setMessage(
                "DriftKey ran into a problem recently. Send the crash report so we can fix it?\n\n" +
                    "$count report${if (count == 1) "" else "s"} saved on this device."
            )
            .setPositiveButton("Send report") { _, _ -> sendCrashReport() }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun sendCrashReport() {
        val intent = CrashReporter.shareIntent(this)
        // Always returns an intent now — collects logcat even if no crash files exist
        startActivity(intent)
    }

    /** Builds a "Diagnostics" card in the Dev tab with Send / Clear crash-report actions. */
    private fun setupCrashReportCard() {
        val container = findViewById<LinearLayout>(R.id.section_dev) ?: return
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            runCatching { setBackgroundResource(R.drawable.dk_card_inner) }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }

        card.addView(TextView(this).apply {
            text = "Diagnostics"
            textSize = 12f
            setAllCaps(true)
            runCatching { setTextColor(ContextCompat.getColor(context, R.color.dk_text_secondary)) }
        })

        val status = TextView(this).apply {
            textSize = 14f
            runCatching { setTextColor(ContextCompat.getColor(context, R.color.dk_text_primary)) }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        crashStatusView = status
        card.addView(status)

        card.addView(Button(this).apply {
            text = "Send crash report"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { sendCrashReport() }
        })

        card.addView(Button(this).apply {
            text = "Test crash report"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                Toast.makeText(this@MainActivity, "Simulating crash now...", Toast.LENGTH_SHORT).show()
                Thread {
                    throw RuntimeException("EvoKB test crash - this verifies crash reporting works")
                }.start()
            }
        })

        card.addView(Button(this).apply {
            text = "Clear crash reports"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                CrashReporter.clear(this@MainActivity)
                refreshCrashStatus()
                Toast.makeText(this@MainActivity, "Crash reports cleared", Toast.LENGTH_SHORT).show()
            }
        })

        container.addView(card)
        refreshCrashStatus()
    }

    private fun refreshCrashStatus() {
        val n = CrashReporter.reportCount(this)
        crashStatusView?.text =
            if (n == 0) "No saved crash reports. Tap Send to collect logcat and email it."
            else "$n crash report${if (n == 1) "" else "s"} saved. Tap Send to email logs to the developer."
    }

    /**
     * Updates the "Support EvoKB" card in the About tab from [SupporterKeyDetector]. Called from
     * onResume so returning from the Play listing (after an install/purchase) reflects immediately.
     * EvoKB stays fully free — this only toggles a thank-you message; no feature is gated.
     */
    private fun refreshSupporterCard() {
        val status = findViewById<TextView>(R.id.tv_support_status)
        val action = findViewById<Button>(R.id.btn_supporter_action)
        when (SupporterKeyDetector.status(this)) {
            SupporterKeyDetector.Status.ACTIVE -> {
                status.setText(R.string.support_status_active)
                action.visibility = View.GONE
            }
            SupporterKeyDetector.Status.UNVERIFIED -> {
                status.setText(R.string.support_status_unverified)
                action.visibility = View.VISIBLE
                action.setText(R.string.support_get_key_button)
                action.setOnClickListener { openSupporterKeyListing() }
            }
            SupporterKeyDetector.Status.NOT_INSTALLED -> {
                status.setText(R.string.support_intro)
                action.visibility = View.VISIBLE
                action.setText(R.string.support_get_key_button)
                action.setOnClickListener { openSupporterKeyListing() }
            }
        }
    }

    /** Opens the Supporter Key Play listing, falling back to the browser if Play isn't available. */
    private fun openSupporterKeyListing() {
        val id = SupporterKeyDetector.SUPPORTER_PACKAGE
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
        runCatching { startActivity(market) }
            .onFailure { runCatching { startActivity(web) } }
    }



    private fun bindEnterLongPressBehaviorSpinner() {
        val behaviors = KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS
        val labels = behaviors.map { KeyboardPrefs.enterLongPressBehaviorLabel(it) }
        val spinner = findViewById<Spinner>(R.id.sp_enter_long_press_behavior)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val current = KeyboardPrefs.getEnterLongPressBehavior(this)
        spinner.setSelection(behaviors.indexOf(current).coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                KeyboardPrefs.setEnterLongPressBehavior(
                    this@MainActivity,
                    behaviors.getOrElse(position) { KeyboardPrefs.DEFAULT_ENTER_LONG_PRESS_BEHAVIOR }
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun bindKeywordSoundPanel() {
        findViewById<Button>(R.id.btn_pick_keyword_sound).setOnClickListener {
            keywordSoundLauncher.launch(arrayOf("audio/*"))
        }
        findViewById<Button>(R.id.btn_add_keyword_sound).setOnClickListener {
            val trigger = findViewById<EditText>(R.id.et_keyword_trigger).text?.toString().orEmpty()
            val uri = pendingKeywordSoundUri
            if (trigger.isBlank()) {
                Toast.makeText(this, "Type a trigger word first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (uri == null) {
                Toast.makeText(this, "Pick an audio file for that trigger.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (KeywordSoundStore.addRule(this, trigger, uri.toString(), pendingKeywordSoundLabel)) {
                findViewById<EditText>(R.id.et_keyword_trigger).text?.clear()
                pendingKeywordSoundUri = null
                pendingKeywordSoundLabel = ""
                findViewById<TextView>(R.id.tv_keyword_sound_selected).text = "No audio selected"
                refreshKeywordSoundRules()
                Toast.makeText(this, "Keyword sound saved.", Toast.LENGTH_SHORT).show()
            }
        }
        refreshKeywordSoundRules()
    }

    private fun refreshKeywordSoundRules() {
        val list = findViewById<LinearLayout>(R.id.keyword_sound_rules_list) ?: return
        list.removeAllViews()
        val rules = KeywordSoundStore.getRules(this)
        if (rules.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No keyword sounds yet. Add one above, then type the word and press Enter."
                textSize = 12f
                setTextColor(getColor(R.color.dk_text_secondary))
            })
            return
        }
        rules.forEach { rule ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, 8, 0, 8)
            }
            row.addView(TextView(this).apply {
                text = "${rule.trigger} → ${rule.label}"
                textSize = 13f
                setTextColor(getColor(R.color.dk_text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(Button(this).apply {
                text = "Delete"
                isAllCaps = false
                setTextColor(getColor(R.color.dk_text_primary))
                setBackgroundResource(R.drawable.dk_button_danger)
                setOnClickListener {
                    KeywordSoundStore.removeRule(this@MainActivity, rule.trigger)
                    refreshKeywordSoundRules()
                }
            })
            list.addView(row)
        }
    }

    private fun displayNameForUri(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor: Cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index).orEmpty().ifBlank { "Custom audio" }
            }
        }
        return uri.lastPathSegment ?: "Custom audio"
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Re-assert immersive mode after losing focus (dialogs, IME picker, etc.) so the
        // bars don't stick around once we come back.
        if (hasFocus) enableImmersiveMode()
    }

    /** Full sticky immersive: hide status + navigation bars; swipe reveals them transiently. */
    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private val primaryTabs = setOf(SettingsTab.Input, SettingsTab.Layout, SettingsTab.Theme)
    private var primaryOptionsExpanded = false
    private var primaryOptionsOriginalParent: ViewGroup? = null
    private var primaryOptionsOriginalIndex: Int = -1
    private var primaryOptionsOverlay: FrameLayout? = null
    private val secondaryTabTitles = mapOf(
        SettingsTab.Setup    to "Setup",
        SettingsTab.Presets  to "Presets",
        SettingsTab.Test     to "Test",
        SettingsTab.Feedback to "Feedback",
        SettingsTab.Config   to "Config",
        SettingsTab.Dictionary to "Tools",
        SettingsTab.Notes    to "Notes",
        SettingsTab.Clipboard to "Clipboard",
        SettingsTab.About    to "About",
        SettingsTab.Dev      to "Dev"
    )

    private fun setupSettingsTabs() {
        tabViews = mapOf(
            SettingsTab.Setup    to findViewById(R.id.tab_setup),
            SettingsTab.Presets  to findViewById(R.id.tab_presets),
            SettingsTab.Test     to findViewById(R.id.tab_test),
            SettingsTab.Input    to findViewById(R.id.tab_input),
            SettingsTab.Layout   to findViewById(R.id.tab_layout),
            SettingsTab.Theme    to findViewById(R.id.tab_theme),
            SettingsTab.Feedback to findViewById(R.id.tab_feedback),
            SettingsTab.Config   to findViewById(R.id.tab_config),
            SettingsTab.Dictionary to findViewById(R.id.tab_dictionary),
            SettingsTab.Notes    to findViewById(R.id.tab_notes),
            SettingsTab.Clipboard to findViewById(R.id.tab_clipboard),
            SettingsTab.About    to findViewById(R.id.tab_about),
            SettingsTab.Dev      to findViewById(R.id.tab_dev)
        )
        sectionViews = mapOf(
            SettingsTab.Setup    to findViewById(R.id.section_setup),
            SettingsTab.Presets  to findViewById(R.id.section_presets),
            SettingsTab.Test     to findViewById(R.id.section_test),
            SettingsTab.Input    to findViewById(R.id.section_input),
            SettingsTab.Layout   to findViewById(R.id.section_layout),
            SettingsTab.Theme    to findViewById(R.id.section_theme),
            SettingsTab.Feedback to findViewById(R.id.section_feedback),
            SettingsTab.Config   to findViewById(R.id.section_config),
            SettingsTab.Dictionary to findViewById(R.id.section_tools),


            SettingsTab.About    to findViewById(R.id.section_about),
            SettingsTab.Dev      to findViewById(R.id.section_dev)
        )

        // Primary tab clicks
        tabViews.forEach { (tab, view) -> view.setOnClickListener { selectSettingsTab(tab) } }

        // Hamburger → open drawer
        val drawer = findViewById<DrawerLayout>(R.id.drawer_layout)
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: android.view.View) {
                super.onDrawerOpened(drawerView)
                updateKeyboardSetupButtons()
            }
        })
        findViewById<android.widget.ImageButton>(R.id.btn_hamburger).setOnClickListener {
            drawer.openDrawer(GravityCompat.START)
        }

        // Back button → return to Input
        findViewById<android.widget.ImageButton>(R.id.btn_back_to_primary).setOnClickListener {
            selectSettingsTab(SettingsTab.Input)
        }

        // Settings live inline on one page now — no slide-out, so hide the ☰ handle.
        findViewById<Button>(R.id.btn_primary_options_drawer).visibility = View.GONE

        // Drawer "Input / Layout / Theme" button → back to primary
        findViewById<android.view.View>(R.id.drawer_item_customize).setOnClickListener {
            drawer.closeDrawers()
            selectSettingsTab(SettingsTab.Input)
        }

        // Drawer item clicks → secondary tabs
        mapOf(
            R.id.drawer_item_setup    to SettingsTab.Setup,
            R.id.drawer_item_presets  to SettingsTab.Presets,
            R.id.drawer_item_test     to SettingsTab.Test,
            R.id.drawer_item_feedback to SettingsTab.Feedback,
            R.id.drawer_item_config   to SettingsTab.Config,
            R.id.drawer_item_tools to SettingsTab.Dictionary,

            R.id.drawer_item_about    to SettingsTab.About,
            R.id.drawer_item_dev      to SettingsTab.Dev
        ).forEach { (id, tab) ->
            findViewById<TextView>(id).setOnClickListener {
                drawer.closeDrawers()
                selectSettingsTab(tab)
            }
        }

        selectSettingsTab(SettingsTab.Input)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyOpenTabExtra(intent)
    }

    private fun updatePrimaryOptionsDrawerVisibility(tab: SettingsTab = currentSettingsTab) {
        // One-page layout: the settings panel always sits inline directly below the
        // preview — no slide-out overlay, no preview centering.
        findViewById<Button>(R.id.btn_primary_options_drawer).visibility = View.GONE
        val optionsPanel = findViewById<View>(R.id.main_content_scroll)
        closePrimaryOptionsOverlay(optionsPanel)
        optionsPanel.visibility = View.VISIBLE
        findViewById<View>(R.id.preview_container).translationY = 0f
    }

    private fun openPrimaryOptionsOverlay(root: ViewGroup, optionsPanel: View) {
        if (primaryOptionsOverlay != null) return
        val parent = optionsPanel.parent as? ViewGroup ?: return
        primaryOptionsOriginalParent = parent
        primaryOptionsOriginalIndex = parent.indexOfChild(optionsPanel)
        parent.removeView(optionsPanel)

        val overlay = FrameLayout(this).apply {
            id = View.generateViewId()
            setBackgroundColor(Color.BLACK)
            elevation = 56f
            alpha = 0f
        }
        root.addView(overlay, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Inset the overlay so option content isn't clipped by the status/nav bars
        // or hidden behind the close handle on the right edge.
        val insets = root.rootWindowInsets
        val topInset = insets?.systemWindowInsetTop ?: dp(24)
        val bottomInset = insets?.systemWindowInsetBottom ?: 0
        overlay.setPadding(dp(16), topInset + dp(12), dp(56), bottomInset + dp(12))
        overlay.clipToPadding = true

        optionsPanel.translationX = resources.displayMetrics.widthPixels.toFloat()
        optionsPanel.translationY = 0f
        optionsPanel.visibility = View.VISIBLE
        optionsPanel.setBackgroundColor(Color.BLACK)
        overlay.addView(optionsPanel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        overlay.addView(Button(this).apply {
            text = "›"
            isAllCaps = false
            textSize = 22f
            setTextColor(getColor(R.color.dk_text_primary))
            background = getDrawable(R.drawable.dk_button_secondary)
            setOnClickListener {
                primaryOptionsExpanded = false
                updatePrimaryOptionsDrawerVisibility(currentSettingsTab)
            }
        }, FrameLayout.LayoutParams(dp(48), dp(96), android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL))

        primaryOptionsOverlay = overlay
        overlay.animate().alpha(1f).setDuration(120L).start()
        optionsPanel.animate().translationX(0f).setDuration(180L).start()
    }

    private fun closePrimaryOptionsOverlay(optionsPanel: View) {
        val overlay = primaryOptionsOverlay
        val originalParent = primaryOptionsOriginalParent
        if (overlay == null || originalParent == null) {
            optionsPanel.translationX = 0f
            optionsPanel.translationY = 0f
            return
        }
        overlay.removeView(optionsPanel)
        optionsPanel.translationX = 0f
        optionsPanel.translationY = 0f
        val safeIndex = primaryOptionsOriginalIndex.coerceIn(0, originalParent.childCount)
        originalParent.addView(optionsPanel, safeIndex)
        (overlay.parent as? ViewGroup)?.removeView(overlay)
        primaryOptionsOverlay = null
        primaryOptionsOriginalParent = null
        primaryOptionsOriginalIndex = -1
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun setupActiveTabResetButton() {
        findViewById<android.widget.ImageButton>(R.id.btn_tab_reset).setOnClickListener {
            confirmActiveTabReset(currentSettingsTab)
        }
        updateActiveTabResetButton(currentSettingsTab)
    }

    /**
     * Reset is scoped to the current tab only (not a global reset) and is destructive, so
     * always confirm first (spec §1). The dialog names the section being reset.
     */
    private fun confirmActiveTabReset(tab: SettingsTab) {
        val sectionName = when (tab) {
            SettingsTab.Input -> getString(R.string.tab_input)
            SettingsTab.Layout -> getString(R.string.tab_layout)
            SettingsTab.Theme -> getString(R.string.tab_theme)
            else -> return
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.reset_confirm_title, sectionName))
            .setMessage(getString(R.string.reset_confirm_message, sectionName))
            .setNegativeButton(R.string.reset_confirm_cancel, null)
            .setPositiveButton(R.string.reset_confirm_confirm) { _, _ -> performActiveTabReset(tab) }
            .show()
    }

    private fun performActiveTabReset(tab: SettingsTab) {
        when (tab) {
            SettingsTab.Input -> resetInputSettings()
            SettingsTab.Layout -> {
                layoutSettingsController.resetLayoutSettings()
                // Magnet controls are owned by MainActivity, not LayoutSettingsController
                findViewById<SwitchCompat>(R.id.sw_magnet_keys).isChecked = KeyboardPrefs.isMagnetKeysEnabled(this)
                refreshMagnetStrengthUi()
            }
            SettingsTab.Theme -> themeEditorController.resetThemeSettings()
            else -> Unit
        }
    }

    private fun updateActiveTabResetButton(tab: SettingsTab) {
        // The reset icon sits in the tab bar and only applies to the primary sections.
        findViewById<android.widget.ImageButton>(R.id.btn_tab_reset).visibility =
            if (tab in primaryTabs) View.VISIBLE else View.GONE
    }

    private fun resetInputSettings() {
        val resetSaved = KeyboardPrefs.resetInput(this)
        refreshInputControls()
        if (::layoutSettingsController.isInitialized) layoutSettingsController.refresh()
        Toast.makeText(
            this,
            if (resetSaved) R.string.input_all_reset else R.string.input_reset_failed,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun selectSettingsTab(selected: SettingsTab) {
        if (selected != SettingsTab.Dictionary) toolsPage.endSelection()
        val previousTab = currentSettingsTab
        currentSettingsTab = selected
        if (selected != previousTab && selected in primaryTabs) {
            primaryOptionsExpanded = false
        }
        val isPrimary = selected in primaryTabs

        // Show/hide section content
        sectionViews.forEach { (tab, view) ->
            view.visibility = if (tab == selected) View.VISIBLE else View.GONE
        }
        // Setup wizard card shown alongside section_setup
        findViewById<View>(R.id.setup_wizard_card).visibility =
            if (selected == SettingsTab.Setup) View.VISIBLE else View.GONE

        // Preview container: visible for primary tabs only
        val previewContainer = findViewById<View>(R.id.preview_container)
        val previewToggle = findViewById<android.widget.Button>(R.id.toggle_keyboard_preview)
        val uiPrefs = getPreferences(MODE_PRIVATE)
        fun renderPreview(shown: Boolean) {
            previewToggle.visibility = if (isPrimary) View.VISIBLE else View.GONE
            previewContainer.visibility = if (isPrimary && shown) View.VISIBLE else View.GONE
            findViewById<View>(R.id.layout_block_editor_title).visibility = previewContainer.visibility
            findViewById<View>(R.id.layout_block_editor_desc).visibility = previewContainer.visibility
            previewToggle.setText(if (shown) R.string.hide_keyboard_preview else R.string.show_keyboard_preview)
        }
        renderPreview(uiPrefs.getBoolean("settings_preview_visible", true))
        previewToggle.setOnClickListener {
            val shown = previewContainer.visibility != View.VISIBLE
            uiPrefs.edit().putBoolean("settings_preview_visible", shown).apply()
            renderPreview(shown)
        }
        updatePrimaryOptionsDrawerVisibility(selected)

        // Tab strip (tabs + reset icon): visible for primary tabs only
        findViewById<View>(R.id.settings_tab_bar).visibility =
            if (isPrimary) View.VISIBLE else View.GONE

        // Secondary nav bar (back button): visible for secondary tabs only
        val secondaryNavBar = findViewById<View>(R.id.secondary_nav_bar)
        secondaryNavBar.visibility = if (!isPrimary) View.VISIBLE else View.GONE
        if (!isPrimary) {
            findViewById<TextView>(R.id.tv_secondary_section_title).text =
                secondaryTabTitles[selected] ?: ""
        }

        // Which keyboard view to show in preview
        if (isPrimary) {
            val inputKb  = findViewById<View>(R.id.input_action_preview_keyboard)
            val layoutKb = findViewById<View>(R.id.layout_block_editor_preview)
            val themeKb  = findViewById<View>(R.id.theme_editor_keyboard_preview)
            inputKb.visibility  = if (selected == SettingsTab.Input)  View.VISIBLE else View.GONE
            layoutKb.visibility = if (selected == SettingsTab.Layout) View.VISIBLE else View.GONE
            themeKb.visibility  = if (selected == SettingsTab.Theme)  View.VISIBLE else View.GONE
            updateActiveTabResetButton(selected)
        }

        // Highlight only the visible (primary) tabs
        tabViews.filter { it.key in primaryTabs }.forEach { (tab, view) ->
            val isSelected = tab == selected
            view.setBackgroundResource(if (isSelected) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
            view.setTextColor(getColor(if (isSelected) R.color.dk_text_primary else R.color.dk_text_secondary))
        }

        // Controller refresh callbacks
        if (selected == SettingsTab.Theme && ::themeEditorController.isInitialized) {
            themeEditorController.refreshPreviewFromPrefs()
            themeEditorController.clearPreviewSelection()
        }
        if (selected == SettingsTab.Layout && ::layoutSettingsController.isInitialized) {
            layoutSettingsController.refresh()
        }
        if (selected == SettingsTab.Presets && ::presetSettingsController.isInitialized) {
            presetSettingsController.refresh()
        }
        if (selected == SettingsTab.Dictionary && ::dictionarySettingsController.isInitialized) {
            dictionarySettingsController.refresh()
            toolsPage.show()
        }
        if (selected == SettingsTab.Notes && ::notesSettingsController.isInitialized) {
            notesSettingsController.refresh()
        }
        if (selected == SettingsTab.Clipboard && ::clipboardSettingsController.isInitialized) {
            clipboardSettingsController.refresh()
        }
        if (selected == SettingsTab.Input) {
            refreshInputActionPreview()
        }
    }

    private fun refreshMagnetStrengthUi() {
        val enabled = KeyboardPrefs.isMagnetKeysEnabled(this)
        val strength = KeyboardPrefs.getMagnetStrength(this)
        findViewById<SeekBar>(R.id.seek_magnet_strength).apply {
            progress = strength - KeyboardPrefs.MIN_MAGNET_STRENGTH
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.45f
        }
        findViewById<TextView>(R.id.tv_magnet_strength_value).apply {
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.55f
            updateMagnetStrengthLabel(this, strength)
        }
        refreshAccuracyPreviews()
    }

    private fun refreshTouchExpansionControls(label: TextView, seekBar: SeekBar) {
        val expansion = KeyboardPrefs.getKeyTouchExpansionDp(this)
        seekBar.progress = expansion - KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP
        label.text = "${expansion}dp"
    }

    private fun updateMagnetStrengthLabel(label: TextView, strength: Int) {
        label.text = "${KeyboardPrefs.magnetStrengthName(strength)} (${strength.coerceIn(KeyboardPrefs.MIN_MAGNET_STRENGTH, KeyboardPrefs.MAX_MAGNET_STRENGTH) + 1}/4)"
    }

    private fun refreshAccuracyPreviews() {
        val magnetRange = (KeyboardPrefs.MAX_MAGNET_STRENGTH - KeyboardPrefs.MIN_MAGNET_STRENGTH).coerceAtLeast(1)
        val magnetValue = (KeyboardPrefs.getMagnetStrength(this) - KeyboardPrefs.MIN_MAGNET_STRENGTH).toFloat() / magnetRange.toFloat()
        val touchRange = (KeyboardPrefs.MAX_KEY_TOUCH_EXPANSION_DP - KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP).coerceAtLeast(1)
        val touchValue = (KeyboardPrefs.getKeyTouchExpansionDp(this) - KeyboardPrefs.MIN_KEY_TOUCH_EXPANSION_DP).toFloat() / touchRange.toFloat()
        val magnetEnabled = KeyboardPrefs.isMagnetKeysEnabled(this)
        val adaptiveEnabled = KeyboardPrefs.isAdaptiveTouchExpansionEnabled(this)

        findViewById<AccuracyPreviewView>(R.id.preview_spacebar_reach).apply {
            mode = AccuracyPreviewView.PreviewMode.SpacebarReach
            value = magnetValue
            enabledPreview = magnetEnabled
        }
        findViewById<AccuracyPreviewView>(R.id.preview_key_touch_expansion).apply {
            mode = AccuracyPreviewView.PreviewMode.KeyHitbox
            value = touchValue
            enabledPreview = true
        }
        findViewById<AccuracyPreviewView>(R.id.preview_adaptive_touch_expansion).apply {
            mode = AccuracyPreviewView.PreviewMode.AdaptiveTouch
            value = touchValue
            enabledPreview = adaptiveEnabled
        }
    }

    private fun updateVibrationStrengthLabel(label: TextView, strength: Int) {
        val value = when (strength) {
            0 -> getString(R.string.vibration_strength_off)
            in 1..34 -> getString(R.string.vibration_strength_light)
            in 35..74 -> getString(R.string.vibration_strength_default)
            else -> getString(R.string.vibration_strength_strong)
        }
        label.text = getString(R.string.vibration_strength_value, value, strength)
    }

    private fun toggleInteractionLogRecording() {
        val nextEnabled = !DebugPrefs.isInteractionLogEnabled(this)
        DebugPrefs.setInteractionLogEnabled(this, nextEnabled)
        if (nextEnabled) {
            InteractionLogStore.start(this)
            Toast.makeText(this, R.string.debug_interaction_log_started, Toast.LENGTH_SHORT).show()
        } else {
            InteractionLogStore.stop(this)
            Toast.makeText(this, R.string.debug_interaction_log_saved, Toast.LENGTH_SHORT).show()
        }
        updateInteractionLogUi()
    }

    private fun updateInteractionLogUi() {
        val recording = DebugPrefs.isInteractionLogEnabled(this)
        findViewById<Button>(R.id.btn_debug_interaction_log).setText(
            if (recording) R.string.debug_interaction_log_stop else R.string.debug_interaction_log_start
        )
        findViewById<TextView>(R.id.tv_debug_interaction_log_path).text =
            if (recording) getString(R.string.debug_interaction_log_recording)
            else getString(R.string.debug_interaction_log_latest, InteractionLogStore.latestPath(this))
    }

    override fun onDestroy() {
        KeyboardPrefs.unregisterChangeListener(this, inputPreviewPrefsListener)
        com.tmwrath.evokb.theme.KeyboardThemeStore.unregisterChangeListener(this, inputPreviewPrefsListener)
        window.decorView.removeCallbacks(inputPreviewRefreshRunnable)
        if (::settingsAppearance.isInitialized) settingsAppearance.close()
        super.onDestroy()
    }

    private fun updateCalibrationStatus() {
        val calibrated = CalibrationStore.exists(this)
        findViewById<Button>(R.id.btn_calibrate_drawer)?.setText(
            if (calibrated) R.string.btn_calibrate_again else R.string.btn_calibrate
        )
    }


    private fun updateKeyboardSetupButtons() {
        val enabled = isEvolutionKeyboardEnabled()
        val default = isEvolutionKeyboardDefault()
        findViewById<Button>(R.id.btn_enable_keyboard).visibility = if (enabled) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.btn_switch_input).visibility = if (default) View.GONE else View.VISIBLE
    }

    private fun setupDefaultImeObserver() {
        defaultImeObserver?.let {
            contentResolver.unregisterContentObserver(it)
        }
        defaultImeObserver = object : ContentObserver(Handler()) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                updateKeyboardSetupButtons()
            }
        }
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
            false,
            defaultImeObserver!!
        )
    }

    private fun setupInputActionPreview() {
        val preview = findViewById<KeyboardView>(R.id.input_action_preview_keyboard)
        val buffer = StringBuilder()
        inputPreviewBuffer = buffer

        preview.apply {
            suggestionBarEnabled = false
            showToolbar = false
            showArrowRow = false
            showEmojiBar = false
            showTerminalBar = false
            symbolSwitchesInToolbar = false
            removeSymbolKeyWhenInToolbar = false
            actionPreviewMode = true
            keyListener = object : KeyboardView.KeyListener {
                override fun onKey(key: Char): Boolean {
                    currentInputPreviewKey = key
                    preview.actionPreviewSelectedKey = key
                    showInputPreviewKeyPanel(key, buffer)
                    return true
                }
            }
        }
        refreshInputActionPreview()
    }

    /** Re-applies live prefs + theme so the Input preview matches the real keyboard. */
    private fun refreshInputActionPreview() {
        val preview = findViewById<KeyboardView>(R.id.input_action_preview_keyboard)
        preview.apply {
            keyboardHeightDp = KeyboardPrefs.getHeightDp(this@MainActivity)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(this@MainActivity)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(this@MainActivity)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(this@MainActivity)
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(this@MainActivity)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(this@MainActivity)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(this@MainActivity)
            terminalCtrlKeyEnabled = KeyboardPrefs.isTerminalCtrlKeyEnabled(this@MainActivity)
            holdLettersForSymbolsEnabled = KeyboardPrefs.isHoldLettersForSymbolsEnabled(this@MainActivity)
            customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this@MainActivity)
            settingsSpacebarHoldEnabled = KeyboardPrefs.isSpacebarSettingsHoldEnabled(this@MainActivity)
            spacebarHintIconsEnabled = KeyboardPrefs.isSpacebarHintIconsEnabled(this@MainActivity)
            speechToTextSpacebarSectionEnabled = KeyboardPrefs.isSpeechToTextEnabled(this@MainActivity) && KeyboardPrefs.isSpacebarMicSectionEnabled(this@MainActivity)
            symbolKeyEmojiLongPressEnabled = KeyboardPrefs.isSymbolKeyEmojiLongPressEnabled(this@MainActivity)
            webPanelPeriodHoldEnabled = KeyboardPrefs.isWebPanelPeriodHoldEnabled(this@MainActivity)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(this@MainActivity)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(this@MainActivity)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(this@MainActivity)
            cursorLensEnabled = KeyboardPrefs.isCursorLensEnabled(this@MainActivity)
            keyboardTheme = com.tmwrath.evokb.theme.KeyboardThemeStore.load(this@MainActivity)
            requestLayout()
            invalidate()
        }
    }

    private fun showInputPreviewKeyPanel(key: Char, buffer: StringBuilder) {
        val panel = findViewById<LinearLayout>(R.id.input_action_key_panel)
        val title = findViewById<TextView>(R.id.tv_input_action_key_panel_title)
        val desc = findViewById<TextView>(R.id.tv_input_action_key_panel_desc)
        val section = findViewById<TextView>(R.id.tv_input_action_key_panel_section)
        val help = findViewById<TextView>(R.id.tv_input_action_key_panel_help)
        val buttons = findViewById<LinearLayout>(R.id.input_action_key_panel_buttons)
        panel.visibility = View.VISIBLE
        buttons.removeAllViews()

        if (key == WebPanelPolicy.TRIGGER_KEY) {
            // This belongs to the period key's own Key Actions panel, alongside its other
            // key-specific behaviors. It is opt-in; when off, '.' keeps its normal hold menu.
            val webPanelRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val webPanelLabelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val webPanelLabel = TextView(this).apply {
                text = "Web Panel on hold"
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val webPanelDescription = TextView(this).apply {
                text = "Hold . to open URL and web-address tools. When off, . keeps its normal hold behavior."
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            webPanelLabelColumn.addView(webPanelLabel)
            webPanelLabelColumn.addView(webPanelDescription)
            val webPanelSwitch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isWebPanelPeriodHoldEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setWebPanelPeriodHoldEnabled(this@MainActivity, checked)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.webPanelPeriodHoldEnabled = checked
                }
            }
            webPanelRow.addView(webPanelLabelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            webPanelRow.addView(webPanelSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(webPanelRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        fun keyName(): String = when (key) {
            KeyboardView.KEY_BACKSPACE -> "Backspace"
            KeyboardView.KEY_ENTER -> "Enter"
            KeyboardView.KEY_SHIFT -> "Shift"
            KeyboardView.KEY_SYM -> "Symbol"
            KeyboardView.KEY_TERMINAL_CTRL -> "Terminal Ctrl"
            ' ' -> "Spacebar"
            else -> "Key '${key.lowercaseChar()}'"
        }

        fun performDefaultAction() {
            val action = when (key) {
                KeyboardView.KEY_BACKSPACE -> {
                    if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.lastIndex)
                    "Backspace"
                }
                KeyboardView.KEY_ENTER -> {
                    buffer.append('\n')
                    "Enter/newline"
                }
                KeyboardView.KEY_SHIFT -> "Shift preview"
                KeyboardView.KEY_SYM -> "Symbol toggle preview"
                KeyboardView.KEY_TERMINAL_CTRL -> "Terminal Ctrl preview"
                ' ' -> {
                    buffer.append(' ')
                    "Space"
                }
                else -> {
                    buffer.append(key)
                    "Key '$key'"
                }
            }
        }

        fun addButton(label: String, onClick: () -> Unit) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { onClick() }
            }
            buttons.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = if (buttons.childCount == 0) 0 else 8 })
        }

        fun keyToken(): String = when (key) {
            KeyboardView.KEY_BACKSPACE -> "action_backspace"
            KeyboardView.KEY_ENTER -> "action_enter"
            KeyboardView.KEY_SHIFT -> "action_shift"
            KeyboardView.KEY_SYM -> "action_symbol_toggle"
            KeyboardView.KEY_TERMINAL_CTRL -> "action_terminal_ctrl"
            ' ' -> "action_spacebar"
            else -> "letter_${key.lowercaseChar()}"
        }

        title.text = "Editing: ${keyName().removePrefix("Key '").removeSuffix("'").uppercase()}"
        desc.text = "Token: ${keyToken()}"
        section.text = when {
            key == KeyboardView.KEY_ENTER -> "Enter Key Actions"
            key == KeyboardView.KEY_BACKSPACE -> "Delete Key Actions"
            key == KeyboardView.KEY_SHIFT -> "Shift Key Actions"
            key == KeyboardView.KEY_SYM -> "Symbol Key Actions"
            key == ' ' -> "Spacebar Actions"
            key.isLetter() -> "Letter Hold Actions"
            else -> "Key Actions / Behavior"
        }
        help.text = when {
            key == KeyboardView.KEY_ENTER -> "Choose what pressing Enter should do. This belongs on the Enter key because it changes that key’s behavior."
            key == KeyboardView.KEY_BACKSPACE -> "Delete-specific behavior lives here because it changes what holding Backspace does."
            key == KeyboardView.KEY_SHIFT -> "Shift preview tapping only opens this menu. It does not toggle caps in the Input preview."
            key == KeyboardView.KEY_SYM -> "Symbol preview tapping only opens this menu. It does not switch the Input preview into symbols."
            key == ' ' -> "Toggle Spacebar behavior here. Changing it updates the main Input setting automatically."
            key.isLetter() && KeyboardPrefs.isHoldLettersForSymbolsEnabled(this) -> "Customize what long-press ${key.lowercaseChar()} inserts. Changing it creates an individual override for this key."
            key.isLetter() -> "Enable Hold letters for symbols to customize this letter’s long-press symbols."
            else -> "Tap an option below to change this key’s input behavior."
        }

        if (key == KeyboardView.KEY_BACKSPACE) {
            fun makeRow(labelText: String, descText: String, checked: Boolean, onChange: (Boolean) -> Unit): Pair<LinearLayout, SwitchCompat> {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(this).apply {
                    text = labelText
                    setTextColor(getColor(R.color.dk_text_primary))
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                col.addView(TextView(this).apply {
                    text = descText
                    setTextColor(getColor(R.color.dk_text_secondary))
                    textSize = 12f
                })
                val sw = SwitchCompat(this).apply {
                    isChecked = checked
                    setOnCheckedChangeListener { _, c -> onChange(c) }
                }
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(sw, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 24 })
                return row to sw
            }

            // Hold-to-repeat
            val (holdRow, _) = makeRow(
                getString(R.string.hold_delete_label),
                getString(R.string.hold_delete_desc),
                KeyboardPrefs.isHoldDeleteEnabled(this)
            ) { checked ->
                KeyboardPrefs.setHoldDeleteEnabled(this, checked)
                findViewById<SwitchCompat>(R.id.sw_hold_delete)?.isChecked = checked
            }
            buttons.addView(holdRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            // Divider
            buttons.addView(View(this).apply {
                setBackgroundColor(getColor(R.color.dk_divider))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { topMargin = 16; bottomMargin = 16 })

            // Double-tap to delete word + sensitivity slider
            val sensitivityBlock = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (KeyboardPrefs.isDoubleTapDeleteWordEnabled(this@MainActivity)) View.VISIBLE else View.GONE
            }
            val sensitivityLabel = TextView(this).apply {
                val ms = KeyboardPrefs.getDoubleTapDeleteSensitivityMs(this@MainActivity)
                text = getString(R.string.double_tap_delete_sensitivity_label, ms)
                setTextColor(getColor(R.color.dk_accent))
                textSize = 13f
            }
            val sensitivitySeek = SeekBar(this).apply {
                max = KeyboardPrefs.MAX_DOUBLE_TAP_DELETE_SENSITIVITY_MS - KeyboardPrefs.MIN_DOUBLE_TAP_DELETE_SENSITIVITY_MS
                progress = KeyboardPrefs.getDoubleTapDeleteSensitivityMs(this@MainActivity) - KeyboardPrefs.MIN_DOUBLE_TAP_DELETE_SENSITIVITY_MS
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) {
                            val ms = p + KeyboardPrefs.MIN_DOUBLE_TAP_DELETE_SENSITIVITY_MS
                            sensitivityLabel.text = getString(R.string.double_tap_delete_sensitivity_label, ms)
                            KeyboardPrefs.setDoubleTapDeleteSensitivityMs(this@MainActivity, ms)
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            val sensitivityDesc = TextView(this).apply {
                text = getString(R.string.double_tap_delete_sensitivity_desc)
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 11f
            }
            sensitivityBlock.addView(sensitivityLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })
            sensitivityBlock.addView(sensitivitySeek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 8 })
            sensitivityBlock.addView(sensitivityDesc, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 4 })

            val (dtRow, _) = makeRow(
                getString(R.string.double_tap_delete_label),
                getString(R.string.double_tap_delete_desc),
                KeyboardPrefs.isDoubleTapDeleteWordEnabled(this)
            ) { checked ->
                KeyboardPrefs.setDoubleTapDeleteWordEnabled(this, checked)
                sensitivityBlock.visibility = if (checked) View.VISIBLE else View.GONE
            }
            buttons.addView(dtRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            buttons.addView(sensitivityBlock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            // Divider
            buttons.addView(View(this).apply {
                setBackgroundColor(getColor(R.color.dk_divider))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { topMargin = 16; bottomMargin = 16 })

            // Smart selection backspace (delete last word of selection) + double-tap-to-clear sub-toggle
            val (doubleClearRow, _) = makeRow(
                getString(R.string.selection_backspace_double_clear_label),
                getString(R.string.selection_backspace_double_clear_desc),
                KeyboardPrefs.isSelectionBackspaceDoubleClearEnabled(this)
            ) { checked ->
                KeyboardPrefs.setSelectionBackspaceDoubleClearEnabled(this, checked)
            }
            doubleClearRow.visibility = if (KeyboardPrefs.isSelectionBackspaceEnabled(this)) View.VISIBLE else View.GONE

            val (selectionRow, _) = makeRow(
                getString(R.string.selection_backspace_label),
                getString(R.string.selection_backspace_desc),
                KeyboardPrefs.isSelectionBackspaceEnabled(this)
            ) { checked ->
                KeyboardPrefs.setSelectionBackspaceEnabled(this, checked)
                doubleClearRow.visibility = if (checked) View.VISIBLE else View.GONE
            }
            buttons.addView(selectionRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            buttons.addView(doubleClearRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        if (key == ' ') {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val labelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val label = TextView(this).apply {
                text = getString(R.string.double_space_period_label)
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val description = TextView(this).apply {
                text = getString(R.string.double_space_period_desc)
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            labelColumn.addView(label)
            labelColumn.addView(description)
            val switch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isDoubleSpacePeriodEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setDoubleSpacePeriodEnabled(this@MainActivity, checked)
                    findViewById<SwitchCompat>(R.id.sw_double_space_period)?.isChecked = checked
                }
            }
            row.addView(labelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(switch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val lensRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val lensLabelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val lensLabel = TextView(this).apply {
                text = "Middle Space Cursor Lens"
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val lensDescription = TextView(this).apply {
                text = "Use the middle third of Space for cursor lens dragging."
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            lensLabelColumn.addView(lensLabel)
            lensLabelColumn.addView(lensDescription)
            val lensSwitch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isCursorLensEnabled(this@MainActivity) ||
                    KeyboardPrefs.isSpacebarCursorLensSectionEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setCursorLensEnabled(this@MainActivity, checked)
                    KeyboardPrefs.setSpacebarCursorLensSectionEnabled(this@MainActivity, checked)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.cursorLensEnabled = checked
                }
            }
            lensRow.addView(lensLabelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            lensRow.addView(lensSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(lensRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })

            val settingsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val settingsLabelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val settingsLabel = TextView(this).apply {
                text = "Left Space Settings Hold"
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val settingsDescription = TextView(this).apply {
                text = "Show a Set hint on Space and hold the left third to open EvoKB settings. Taps still type Space."
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            settingsLabelColumn.addView(settingsLabel)
            settingsLabelColumn.addView(settingsDescription)
            val settingsSwitch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isSpacebarSettingsHoldEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setSpacebarSettingsHoldEnabled(this@MainActivity, checked)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.settingsSpacebarHoldEnabled = checked
                }
            }
            settingsRow.addView(settingsLabelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            settingsRow.addView(settingsSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(settingsRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })

            val micRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val micLabelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val micLabel = TextView(this).apply {
                text = "Right Space Mic Hold"
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val micDescription = TextView(this).apply {
                text = "Show a Mic hint on Space and hold the right third to start speech input. Taps still type Space."
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            micLabelColumn.addView(micLabel)
            micLabelColumn.addView(micDescription)
            val micSwitch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isSpacebarMicSectionEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setSpacebarMicSectionEnabled(this@MainActivity, checked)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.speechToTextSpacebarSectionEnabled = checked && KeyboardPrefs.isSpeechToTextEnabled(this@MainActivity)
                }
            }
            micRow.addView(micLabelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            micRow.addView(micSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(micRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })

            val hintStyleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val hintStyleLabelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val hintStyleLabel = TextView(this).apply {
                text = "Spacebar Hint Icons"
                setTextColor(getColor(R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val hintStyleDescription = TextView(this).apply {
                text = "On: show ⚙ and 🎤 icons for the settings/mic holds. Off: show \"Set\" and \"Mic\" text instead."
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 12f
            }
            hintStyleLabelColumn.addView(hintStyleLabel)
            hintStyleLabelColumn.addView(hintStyleDescription)
            val hintStyleSwitch = SwitchCompat(this).apply {
                isChecked = KeyboardPrefs.isSpacebarHintIconsEnabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setSpacebarHintIconsEnabled(this@MainActivity, checked)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.spacebarHintIconsEnabled = checked
                }
            }
            hintStyleRow.addView(hintStyleLabelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            hintStyleRow.addView(hintStyleSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
            buttons.addView(hintStyleRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })
        }

        if (key == KeyboardView.KEY_SYM) {
            fun addSymbolSwitchRow(titleText: String, descText: String, checked: Boolean, onChange: (Boolean) -> Unit) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                val labelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val label = TextView(this).apply {
                    text = titleText
                    setTextColor(getColor(R.color.dk_text_primary))
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val description = TextView(this).apply {
                    text = descText
                    setTextColor(getColor(R.color.dk_text_secondary))
                    textSize = 12f
                }
                labelColumn.addView(label)
                labelColumn.addView(description)
                val switch = SwitchCompat(this).apply {
                    isChecked = checked
                    setOnCheckedChangeListener { _, newValue -> onChange(newValue) }
                }
                row.addView(labelColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(switch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12 })
                buttons.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = if (buttons.childCount == 0) 0 else 12 })
            }

            addSymbolSwitchRow(
                "Symbol Hold Emoji",
                "Show a small emoji hint on the Symbol key and hold it to open the emoji panel. Taps still toggle symbols.",
                KeyboardPrefs.isSymbolKeyEmojiLongPressEnabled(this)
            ) { checked ->
                KeyboardPrefs.setSymbolKeyEmojiLongPressEnabled(this, checked)
                findViewById<KeyboardView>(R.id.input_action_preview_keyboard)?.symbolKeyEmojiLongPressEnabled = checked
            }



            addSymbolSwitchRow(
                getString(R.string.scrollable_symbols_all_label),
                getString(R.string.scrollable_symbols_all_desc),
                KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(this)
            ) { checked ->
                KeyboardPrefs.setScrollableSymbolsAllSymbolsEnabled(this, checked)
                findViewById<SwitchCompat>(R.id.sw_scrollable_symbols_all)?.isChecked = checked
            }

            val orientationGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
            val horizontal = RadioButton(this).apply {
                text = getString(R.string.scrollable_symbols_horizontal)
                id = View.generateViewId()
            }
            val vertical = RadioButton(this).apply {
                text = getString(R.string.scrollable_symbols_vertical)
                id = View.generateViewId()
            }
            orientationGroup.addView(horizontal, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
            orientationGroup.addView(vertical, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
            orientationGroup.check(if (KeyboardPrefs.getScrollableSymbolsOrientation(this) == KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL) vertical.id else horizontal.id)
            orientationGroup.setOnCheckedChangeListener { _, checkedId ->
                val orientation = if (checkedId == vertical.id) KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL else KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL
                KeyboardPrefs.setScrollableSymbolsOrientation(this, orientation)
                findViewById<RadioGroup>(R.id.group_scrollable_symbols_orientation)?.check(
                    if (orientation == KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL) R.id.radio_scrollable_symbols_vertical else R.id.radio_scrollable_symbols_horizontal
                )
            }
            buttons.addView(orientationGroup, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })
        }

        if (key == KeyboardView.KEY_ENTER) {
            fun addEnterBehaviorSpinner(titleText: String, descText: String, current: String, onChange: (String) -> Unit) {
                val label = TextView(this).apply {
                    text = titleText
                    setTextColor(getColor(R.color.dk_text_primary))
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val description = TextView(this).apply {
                    text = descText
                    setTextColor(getColor(R.color.dk_text_secondary))
                    textSize = 12f
                }
                val behaviors = KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS
                val spinner = Spinner(this).apply {
                    adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, behaviors.map { KeyboardPrefs.enterLongPressBehaviorLabel(it) }).also {
                        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
                    setSelection(behaviors.indexOf(current).coerceAtLeast(0), false)
                    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                            onChange(behaviors.getOrElse(position) { current })
                        }
                        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                    }
                }
                buttons.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = if (buttons.childCount == 0) 0 else 12 })
                buttons.addView(description, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 3 })
                buttons.addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 8 })
            }

            addEnterBehaviorSpinner(
                "Enter key press action",
                "Choose what happens when you tap Enter.",
                KeyboardPrefs.getEnterPressBehavior(this)
            ) { behavior ->
                KeyboardPrefs.setEnterPressBehavior(this, behavior)
            }

            addEnterBehaviorSpinner(
                "Enter key hold behavior",
                "Choose what happens when you press and hold Enter.",
                KeyboardPrefs.getEnterLongPressBehavior(this)
            ) { behavior ->
                KeyboardPrefs.setEnterLongPressBehavior(this, behavior)
                findViewById<Spinner>(R.id.sp_enter_long_press_behavior)?.setSelection(KeyboardPrefs.ENTER_LONG_PRESS_BEHAVIORS.indexOf(behavior).coerceAtLeast(0), false)
            }
        }

        if (key == KeyboardView.KEY_SHIFT) {
            fun addShiftActionSpinner(titleText: String, descText: String, current: String, onChange: (String) -> Unit) {
                val label = TextView(this).apply {
                    text = titleText
                    setTextColor(getColor(R.color.dk_text_primary))
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val description = TextView(this).apply {
                    text = descText
                    setTextColor(getColor(R.color.dk_text_secondary))
                    textSize = 12f
                }
                val actions = KeyboardPrefs.SHIFT_ACTIONS
                val spinner = Spinner(this).apply {
                    adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, actions.map { KeyboardPrefs.shiftActionLabel(it) }).also {
                        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
                    setSelection(actions.indexOf(current).coerceAtLeast(0), false)
                    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                            onChange(actions.getOrElse(position) { current })
                        }
                        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                    }
                }
                buttons.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = if (buttons.childCount == 0) 0 else 12 })
                buttons.addView(description, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 3 })
                buttons.addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 8 })
            }

            addShiftActionSpinner(
                "Tap action",
                "What a single shift tap does.",
                KeyboardPrefs.getShiftTapAction(this)
            ) { KeyboardPrefs.setShiftTapAction(this, it) }

            addShiftActionSpinner(
                "Double-tap action",
                "What a quick double tap of shift does.",
                KeyboardPrefs.getShiftDoubleTapAction(this)
            ) { KeyboardPrefs.setShiftDoubleTapAction(this, it) }

            addShiftActionSpinner(
                "Hold action",
                "What pressing and holding shift does.",
                KeyboardPrefs.getShiftHoldAction(this)
            ) { KeyboardPrefs.setShiftHoldAction(this, it) }
        }

        if (key.isLetter() && KeyboardPrefs.isHoldLettersForSymbolsEnabled(this)) {
            addButton("Set hold symbols") { showInlineHoldSymbolEditor(key, buffer) }
            if (KeyboardPrefs.getCustomHoldSymbols(this).containsKey(key.lowercaseChar())) {
                addButton("Clear custom hold symbols") {
                    KeyboardPrefs.clearCustomHoldSymbol(this, key)
                    findViewById<KeyboardView>(R.id.input_action_preview_keyboard).customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this)
                    showInputPreviewKeyPanel(key, buffer)
                }
            }
        }

    }

    private fun showInlineHoldSymbolEditor(key: Char, buffer: StringBuilder) {
        val cleanKey = key.lowercaseChar()
        val panel = findViewById<LinearLayout>(R.id.input_action_key_panel)
        val title = findViewById<TextView>(R.id.tv_input_action_key_panel_title)
        val desc = findViewById<TextView>(R.id.tv_input_action_key_panel_desc)
        val section = findViewById<TextView>(R.id.tv_input_action_key_panel_section)
        val help = findViewById<TextView>(R.id.tv_input_action_key_panel_help)
        val buttons = findViewById<LinearLayout>(R.id.input_action_key_panel_buttons)
        panel.visibility = View.VISIBLE
        buttons.removeAllViews()
        title.text = "Editing: ${cleanKey.uppercaseChar()}"
        desc.text = "Token: letter_$cleanKey"
        section.text = "Hold Symbols Override"
        help.text = "Type the symbol or symbols this letter should use when held. The first symbol is used now; extra symbols are saved for the future picker."

        val input = EditText(this).apply {
            setText(KeyboardPrefs.getCustomHoldSymbols(this@MainActivity)[cleanKey].orEmpty())
            hint = "Symbols for hold, e.g. @#&"
            setSingleLine(true)
        }
        buttons.addView(input, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        fun addButton(label: String, onClick: () -> Unit) {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { onClick() }
            }
            buttons.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 })
        }

        addButton("Save hold symbols") {
            KeyboardPrefs.setCustomHoldSymbol(this, cleanKey, input.text?.toString().orEmpty())
            findViewById<KeyboardView>(R.id.input_action_preview_keyboard).customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this)
            showInputPreviewKeyPanel(key, buffer)
        }
        addButton("Clear hold symbols") {
            KeyboardPrefs.clearCustomHoldSymbol(this, cleanKey)
            findViewById<KeyboardView>(R.id.input_action_preview_keyboard).customHoldSymbols = KeyboardPrefs.getCustomHoldSymbols(this)
            showInputPreviewKeyPanel(key, buffer)
        }
        addButton("Back to ${cleanKey} actions") { showInputPreviewKeyPanel(key, buffer) }
    }

    private fun updateSetupWizard() {
        val enabled = isEvolutionKeyboardEnabled()
        val default = isEvolutionKeyboardDefault()
        val calibrated = CalibrationStore.exists(this)
        styleSetupStep(R.id.tv_setup_step_enable, enabled)
        styleSetupStep(R.id.tv_setup_step_switch, default)
        styleSetupStep(R.id.tv_setup_step_calibrate, calibrated)
        styleSetupStep(R.id.tv_setup_step_test, default)
    }

    private fun styleSetupStep(viewId: Int, done: Boolean) {
        findViewById<TextView>(viewId).apply {
            alpha = if (done) 0.62f else 1f
            setTextColor(getColor(if (done) R.color.dk_accent else R.color.dk_text_primary))
            text = text.toString().removePrefix("✓ ").let { if (done) "✓ $it" else it }
        }
    }

    private fun isEvolutionKeyboardEnabled(): Boolean {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { info ->
            info.packageName == packageName && info.serviceName == DriftKeyIME::class.java.name
        }
    }

    private fun isEvolutionKeyboardDefault(): Boolean = runCatching {
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore(';')
            ?.let { flattened ->
                val serviceSuffix = "/${DriftKeyIME::class.java.name}"
                flattened == "${packageName}/${DriftKeyIME::class.java.name}" ||
                    flattened.endsWith(serviceSuffix) ||
                    flattened.startsWith("${packageName}/")
            } == true
    }.getOrDefault(false)
}
