package com.tmwrath.evokb

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.KeyboardTheme
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.json.JSONObject

/**
 * Presets page: a System tab of built-in presets and a User tab of the user's
 * own saved setups. Previews are derived directly from each preset's actual
 * layout payload so they always match what applying the preset will do.
 */
class PresetSettingsController(private val activity: AppCompatActivity) {
    private class SandboxKeyListener : KeyboardView.KeyListener {
        override fun onKey(key: Char): Boolean = true
        override fun onEmojiSelected(emoji: String) = Unit
        override fun onSuggestionSelected(suggestion: String) = Unit
    }

    private data class PreviewSettings(
        val suggestionBar: Boolean,
        val gestureTyping: Boolean,
        val gestureTrail: Boolean,
        val cursorLens: Boolean,
        val holdDelete: Boolean,
        val numberRow: Boolean,
        val arrowRow: Boolean,
        val actionBar: Boolean,
        val emojiBar: Boolean,
        val terminalBar: Boolean,
        val scrollingTextRow: Boolean,
        val autocorrect: Boolean,
        val speechToText: Boolean,
        val scrollableSymbols: Boolean,
        val holdLettersForSymbols: Boolean,
        val doubleSpacePunctuation: Boolean,
        val magnetKeys: Boolean,
        val sound: Boolean,
        val vibrate: Boolean
    )

    private val settingsPresets = PresetCatalog.settingsPresets()
    private val themePresets = PresetCatalog.themePresets()
    private lateinit var cardList: LinearLayout
    private lateinit var systemContent: View
    private lateinit var userContent: View
    private lateinit var userList: LinearLayout
    private lateinit var userEmpty: View
    private lateinit var systemTab: TextView
    private lateinit var userTab: TextView
    private lateinit var themeSelectButton: Button
    private var selectedPreset: PresetCatalog.SettingsPreset = settingsPresets.first()
    private val previewThemeByPreset = mutableMapOf<String, KeyboardTheme>()
    private var userTabSelected = false
    private var presetPendingExport: UserPresetStore.UserPreset? = null
    private val exportUserPresetLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val preset = presetPendingExport
        presetPendingExport = null
        if (uri != null && preset != null) exportUserPresetTo(uri, preset)
    }

    private val exportAllPresetsLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> if (uri != null) exportAllPresetsTo(uri) }

    private val importPresetsLauncher = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) importPresetsFrom(uri) }

    // Theme-only share/import. Uses the canonical ConfigBackup THEME payload (theme prefs + fonts),
    // so files interchange with the Config screen's theme export and import never touches layout.
    private val exportThemeLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> if (uri != null) exportThemeTo(uri) }

    private val importThemeLauncher = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) importThemeFrom(uri) }

    fun bind() {
        cardList = activity.findViewById(R.id.preset_card_list)
        systemContent = activity.findViewById(R.id.preset_system_content)
        userContent = activity.findViewById(R.id.preset_user_content)
        userList = activity.findViewById(R.id.preset_user_list)
        userEmpty = activity.findViewById(R.id.preset_user_empty)
        systemTab = activity.findViewById(R.id.btn_preset_tab_system)
        userTab = activity.findViewById(R.id.btn_preset_tab_user)
        themeSelectButton = activity.findViewById(R.id.btn_preset_theme_select)
        themeSelectButton.setOnClickListener { showThemePresetSheet(selectedPreset) }
        systemTab.setOnClickListener { selectTab(showUser = false) }
        userTab.setOnClickListener { selectTab(showUser = true) }
        activity.findViewById<Button>(R.id.btn_save_user_preset).setOnClickListener { promptSaveUserPreset() }
        activity.findViewById<Button>(R.id.btn_import_user_preset).setOnClickListener {
            importPresetsLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream", "*/*"))
        }
        activity.findViewById<Button>(R.id.btn_export_all_user_presets).setOnClickListener {
            if (UserPresetStore.list(activity).isEmpty()) {
                Toast.makeText(activity, "No saved setups to export.", Toast.LENGTH_SHORT).show()
            } else {
                exportAllPresetsLauncher.launch("evokb-presets-all.json")
            }
        }
        renderCards()
        renderUser()
        selectTab(userTabSelected)
    }

    fun refresh() {
        if (!::cardList.isInitialized) return
        renderCards()
        renderUser()
    }

    private fun selectTab(showUser: Boolean) {
        userTabSelected = showUser
        systemContent.visibility = if (showUser) View.GONE else View.VISIBLE
        userContent.visibility = if (showUser) View.VISIBLE else View.GONE
        systemTab.setBackgroundResource(if (showUser) R.drawable.dk_tab_unselected else R.drawable.dk_tab_selected)
        systemTab.setTextColor(activity.getColor(if (showUser) R.color.dk_text_secondary else R.color.dk_text_primary))
        userTab.setBackgroundResource(if (showUser) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
        userTab.setTextColor(activity.getColor(if (showUser) R.color.dk_text_primary else R.color.dk_text_secondary))
        if (showUser) renderUser()
        themeSelectButton.visibility = if (showUser) View.GONE else View.VISIBLE
    }

    // ---------- System presets ----------

    private fun renderCards() {
        cardList.removeAllViews()
        settingsPresets.forEach { preset ->
            val layout = systemLayout(preset.name)
            cardList.addView(
                createPresetCard(
                    title = preset.name,
                    description = preset.description,
                    layout = layout,
                    theme = previewThemeFor(preset.name),
                    onCardClick = {
                        selectedPreset = preset
                        renderCards()
                    },
                    onApply = { applySystemPreset(preset) },
                    onExport = null,
                    onDelete = null,
                    selected = preset.name == selectedPreset.name && !userTabSelected
                )
            )
        }
    }

    private fun systemLayout(name: String): JSONObject = when (name) {
        "Basic" -> PresetPayloads.basic()
        "Advanced" -> PresetPayloads.advanced()
        "Programmer" -> PresetPayloads.programmer()
        "Writer" -> PresetPayloads.writer()
        "Showcase" -> PresetPayloads.showcase()
        else -> PresetPayloads.blankSlate()
    }

    private fun applySystemPreset(preset: PresetCatalog.SettingsPreset) {
        preset.apply(activity)
        KeyboardThemeStore.save(activity, previewThemeFor(preset.name))
        selectedPreset = preset
        renderCards()
        Toast.makeText(activity, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
    }

    // ---------- User presets ----------

    private fun renderUser() {
        userList.removeAllViews()
        val presets = UserPresetStore.list(activity)
        userEmpty.visibility = if (presets.isEmpty()) View.VISIBLE else View.GONE
        presets.forEach { preset ->
            userList.addView(
                createPresetCard(
                    title = preset.name,
                    description = "Your saved setup.",
                    layout = preset.layout,
                    theme = userPresetTheme(preset),
                    onCardClick = null,
                    onApply = { applyUserPreset(preset) },
                    onExport = { exportUserPreset(preset) },
                    onDelete = { confirmDeleteUserPreset(preset) },
                    selected = false
                )
            )
        }
    }

    private fun userPresetTheme(preset: UserPresetStore.UserPreset): KeyboardTheme =
        runCatching { KeyboardThemeStore.themeFromJson(preset.theme) }.getOrDefault(KeyboardThemeStore.load(activity))

    private fun promptSaveUserPreset() {
        val input = EditText(activity).apply {
            hint = "Setup name"
            setText("My Setup")
            setSelection(text.length)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(activity)
            .setTitle("Save current setup")
            .setMessage("Give this setup a name so you can restore its layout, features, and theme later.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isBlank()) {
                    Toast.makeText(activity, "Enter a name.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                UserPresetStore.saveCurrent(activity, name)
                renderUser()
                Toast.makeText(activity, "Saved \"$name\"", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun applyUserPreset(preset: UserPresetStore.UserPreset) {
        UserPresetStore.apply(activity, preset)
        Toast.makeText(activity, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
    }

    private fun exportUserPreset(preset: UserPresetStore.UserPreset) {
        presetPendingExport = preset
        val fileName = preset.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "preset" }
        exportUserPresetLauncher.launch("evokb-preset-$fileName.json")
    }

    private fun exportUserPresetTo(uri: Uri, preset: UserPresetStore.UserPreset) {
        runCatching {
            val json = UserPresetStore.exportPresetJson(preset).toString(2)
            activity.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open destination")
        }.onSuccess {
            Toast.makeText(activity, "Exported \"${preset.name}\".", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(activity, "Preset export failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportAllPresetsTo(uri: Uri) {
        runCatching {
            val json = UserPresetStore.exportJson(activity).toString(2)
            activity.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: error("Could not open destination")
        }.onSuccess {
            Toast.makeText(activity, "All setups exported.", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(activity, "Preset export failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun importPresetsFrom(uri: Uri) {
        runCatching {
            val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read file")
            UserPresetStore.import(activity, JSONObject(text))
        }.onSuccess { count ->
            if (count > 0) {
                Toast.makeText(activity, "Imported $count preset${if (count == 1) "" else "s"}.", Toast.LENGTH_SHORT).show()
                renderUser()
            } else {
                Toast.makeText(activity, "That file isn't a valid preset export.", Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            Toast.makeText(activity, "Preset import failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDeleteUserPreset(preset: UserPresetStore.UserPreset) {
        AlertDialog.Builder(activity)
            .setTitle("Delete \"${preset.name}\"?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                UserPresetStore.delete(activity, preset.name)
                renderUser()
            }
            .show()
    }

    // ---------- Shared card ----------

    private fun createPresetCard(
        title: String,
        description: String,
        layout: JSONObject,
        theme: KeyboardTheme,
        onCardClick: (() -> Unit)?,
        onApply: () -> Unit,
        onExport: (() -> Unit)?,
        onDelete: (() -> Unit)?,
        selected: Boolean
    ): View {
        val settings = previewSettingsFromLayout(layout)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(5)
                topMargin = dp(5)
            }
            if (onCardClick != null) setOnClickListener { onCardClick() }
            addView(TextView(activity).apply {
                text = title
                setTextColor(activity.getColor(if (selected) R.color.dk_accent else R.color.dk_text_primary))
                textSize = 18f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(activity).apply {
                text = description
                setTextColor(activity.getColor(R.color.dk_text_secondary))
                textSize = 13f
                setPadding(0, dp(4), 0, dp(10))
                setLineSpacing(0f, 1.25f)
            })
            addView(createPreview(title, settings, theme, layout, heightDp = 250))
            addView(TextView(activity).apply {
                text = summaryFor(settings)
                setTextColor(activity.getColor(R.color.dk_accent))
                textSize = 12f
                setPadding(0, dp(8), 0, 0)
            })
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
                addView(Button(activity).apply {
                    text = "Apply $title"
                    isAllCaps = false
                    setTextColor(activity.getColor(R.color.dk_text_primary))
                    background = activity.getDrawable(R.drawable.dk_button_primary)
                    setOnClickListener { onApply() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (onExport != null) {
                    addView(Button(activity).apply {
                        text = "Export"
                        isAllCaps = false
                        setTextColor(activity.getColor(R.color.dk_text_primary))
                        background = activity.getDrawable(R.drawable.dk_button_secondary)
                        setOnClickListener { onExport() }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
                }
                if (onDelete != null) {
                    addView(Button(activity).apply {
                        text = "Delete"
                        isAllCaps = false
                        setTextColor(activity.getColor(R.color.dk_text_primary))
                        background = activity.getDrawable(R.drawable.dk_button_danger)
                        setOnClickListener { onDelete() }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
                }
            })
        }
    }

    private fun createPreview(
        name: String,
        settings: PreviewSettings,
        theme: KeyboardTheme,
        layout: JSONObject,
        heightDp: Int
    ): KeyboardView {
        // Preset previews are sized per card from the blocks they actually show.
        // KeyboardView measures from keyboardHeightDp + enabled optional rows, so
        // keep the preview keyboard block just large enough for the 4 QWERTY rows
        // instead of using a one-size full IME height for every preset.
        val previewKeyHeightDp = layout.optInt("keyVisualHeightDp", 42).coerceIn(34, 52)
        val previewRowGapDp = layout.optInt("keyRowGapDp", 5).coerceIn(2, 10)
        val previewTextSizeSp = layout.optInt("keyTextSizeSp", 16).coerceIn(12, 22)
        val mainKeyboardDp = (previewKeyHeightDp + previewRowGapDp) * 4
        val enabledRowsDp =
            (if (settings.actionBar) 42 else 0) +
                (if (settings.suggestionBar) 42 else 0) +
                (if (settings.emojiBar) 48 else 0) +
                (if (settings.terminalBar) 48 else 0) +
                (if (settings.scrollingTextRow) 38 else 0) +
                (if (settings.numberRow) 44 else 0) +
                (if (settings.arrowRow) 54 else 0)
        val previewPaddingDp = when {
            settings.actionBar || settings.numberRow || settings.arrowRow -> 28
            settings.suggestionBar -> 22
            else -> 18
        }
        val previewHeightDp = mainKeyboardDp + enabledRowsDp + previewPaddingDp
        return KeyboardView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(previewHeightDp))
            keyboardHeightDp = mainKeyboardDp
            setBottomSafeInsetPx(dp(previewPaddingDp))
            keyVisualHeightDp = previewKeyHeightDp
            keyTextSizeSp = previewTextSizeSp
            keyRowGapDp = previewRowGapDp
            keyboardTheme = theme
            keyListener = SandboxKeyListener()
            // Honor the preset's saved block order so the preview stacks rows
            // (number row above/below keyboard, etc.) the same way the preset
            // applies them. Without this the preview falls back to the default
            // order and shows the number row on top regardless of the preset.
            layout.optJSONArray("layoutBlockOrder")?.let { arr ->
                val order = (0 until arr.length()).mapNotNull { arr.optString(it, null) }
                    .filter { it in KeyboardPrefs.DEFAULT_BLOCK_ORDER }
                if (order.isNotEmpty()) {
                    layoutBlockOrder = (order + KeyboardPrefs.DEFAULT_BLOCK_ORDER)
                        .distinct().filter { it in KeyboardPrefs.DEFAULT_BLOCK_ORDER }
                }
            }
        suggestionBarEnabled = settings.suggestionBar
        suggestionBarAlwaysShown = settings.suggestionBar
        suggestions = if (settings.suggestionBar) listOf("hello", "help", "helium") else emptyList()
        gestureTypingEnabled = settings.gestureTyping
        gestureTrailEnabled = settings.gestureTrail
        showNumberRow = settings.numberRow
        showNumberRowSymbolHints = layout.optBoolean("numberRowSymbolHintsEnabled", false)
        widerSpacebar = layout.optBoolean("widerSpacebarEnabled", false)
        showToolbar = settings.actionBar
        showEmojiBar = settings.emojiBar
        showTerminalBar = settings.terminalBar
        showArrowRow = settings.arrowRow
        showScrollingTextRow = settings.scrollingTextRow
        scrollingText = layout.optString("scrollingTextRowText", name)

            spacebarCustomTextEnabled = layout.optBoolean("spacebarTextEnabled", true)
            spacebarCustomText = layout.optString("spacebarText", name)
            // Preview cards should advertise cursor-lens as enabled in the summary,
            // but the miniature keyboard itself must stay passive; otherwise card
            // touches can leave an oversized lens overlay inside the preview.
            cursorLensEnabled = false
            holdDeleteEnabled = settings.holdDelete
        themeEditorMode = false
        isEnabled = true
        isClickable = true
            isFocusable = false
        }
    }

    private fun previewSettingsFromLayout(j: JSONObject) = PreviewSettings(
        suggestionBar = j.optBoolean("suggestionBarEnabled", false),
        gestureTyping = j.optBoolean("gestureTypingEnabled", false),
        gestureTrail = j.optBoolean("gestureTrailEnabled", false),
        cursorLens = j.optBoolean("cursorLensEnabled", false),
        holdDelete = j.optBoolean("holdDeleteEnabled", false),
        numberRow = j.optBoolean("numberRowEnabled", false),
        arrowRow = j.optBoolean("arrowRowEnabled", false),
        actionBar = j.optBoolean("actionBarEnabled", false),
        emojiBar = j.optBoolean("emojiBarEnabled", false),
        terminalBar = j.optBoolean("terminalBarEnabled", false),
        scrollingTextRow = j.optBoolean("scrollingTextRowEnabled", false),
        autocorrect = j.optBoolean("autocorrectEnabled", false),
        speechToText = j.optBoolean("speechToTextEnabled", false),
        scrollableSymbols = j.optBoolean("scrollableSymbolsEnabled", false),
        holdLettersForSymbols = j.optBoolean("holdLettersForSymbols", false),
        doubleSpacePunctuation = j.optBoolean("doubleSpacePeriodEnabled", false),
        magnetKeys = j.optBoolean("magnetKeysEnabled", false),
        sound = j.optBoolean("soundOnKeypress", false),
        vibrate = j.optBoolean("vibrateOnKeypress", false)
    )

    private fun showThemePresetSheet(preset: PresetCatalog.SettingsPreset) {
        val dialog = BottomSheetDialog(activity)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(18))
        }
        content.addView(TextView(activity).apply {
            text = "Themes"
            setTextColor(activity.getColor(R.color.dk_text_primary))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(4))
        })
        content.addView(TextView(activity).apply {
            text = "Tap to preview on every card. Long-press to apply just that theme to your keyboard — your layout stays the same."
            setTextColor(activity.getColor(R.color.dk_text_secondary))
            textSize = 13f
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, 0, dp(12))
        })
        themePresets.forEach { themePreset ->
            content.addView(createThemePresetRow(preset, themePreset))
        }
        // Theme-only share / import: moves just colors/effects/fonts/borders, never the layout.
        content.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            addView(Button(activity).apply {
                text = "Share theme"
                isAllCaps = false
                setTextColor(activity.getColor(R.color.dk_text_primary))
                background = activity.getDrawable(R.drawable.dk_button_secondary)
                setOnClickListener {
                    dialog.dismiss()
                    exportThemeLauncher.launch("evokb-theme.json")
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(activity).apply {
                text = "Import theme"
                isAllCaps = false
                setTextColor(activity.getColor(R.color.dk_text_primary))
                background = activity.getDrawable(R.drawable.dk_button_secondary)
                setOnClickListener {
                    dialog.dismiss()
                    importThemeLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream", "*/*"))
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
        })
        dialog.setContentView(ScrollView(activity).apply { addView(content) })
        dialog.setOnShowListener {
            dialog.window?.let { window ->
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setDimAmount(0f)
            }
        }
        dialog.show()
    }

    private fun createThemePresetRow(
        settingsPreset: PresetCatalog.SettingsPreset,
        themePreset: PresetCatalog.ThemePreset
    ): View {
        val bg = themePreset.theme.keyboardBackgroundColor ?: Color.WHITE
        val text = themePreset.theme.globalKeyStyle.textColor ?: readableTextColorFor(bg)
        val border = themePreset.theme.globalKeyStyle.borderColor ?: activity.getColor(R.color.dk_accent)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(bg)
                setStroke(dp(1), border)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener {
                settingsPresets.forEach { preset ->
                    previewThemeByPreset[preset.name] = themePreset.theme
                }
                renderCards()
            }
            // Long-press = "I like how that looks, keep my layout": apply the theme only.
            setOnLongClickListener { applyThemeOnly(themePreset, it); true }
            addView(TextView(activity).apply {
                this.text = "○ ${themePreset.name}"
                setTextColor(text)
                textSize = 18f
            })
            addView(TextView(activity).apply {
                this.text = themePreset.description
                setTextColor(text)
                alpha = 0.88f
                textSize = 14f
                setPadding(0, dp(6), 0, 0)
            })
        }
    }

    /**
     * Long-press path: apply ONLY the theme (colors, effects, fonts, borders) to the keyboard and
     * leave the current layout preset — rows, spacing, numpad, action bar — untouched. The keyboard
     * reads this on its next show via KeyboardThemeStore.load. Previews are synced so the cards match.
     */
    private fun applyThemeOnly(themePreset: PresetCatalog.ThemePreset, anchor: View) {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        KeyboardThemeStore.save(activity, themePreset.theme)
        settingsPresets.forEach { previewThemeByPreset[it.name] = themePreset.theme }
        renderCards()
        Toast.makeText(activity, "Applied ${themePreset.name} theme — layout unchanged", Toast.LENGTH_SHORT).show()
    }

    private fun exportThemeTo(uri: Uri) {
        runCatching {
            val json = ConfigBackup.export(activity, ConfigBackup.Type.THEME)
            activity.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open destination")
        }.onSuccess {
            Toast.makeText(activity, "Theme exported.", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(activity, "Theme export failed.", Toast.LENGTH_SHORT).show()
        }
    }

    /** Import a theme-only file. Refuses anything that isn't a THEME backup, so a layout/everything
     *  file can never sneak in and overwrite the user's layout through the theme button. */
    private fun importThemeFrom(uri: Uri) {
        runCatching {
            val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read file")
            val fileType = runCatching { JSONObject(text).optString("type", "") }.getOrDefault("")
            require(fileType == ConfigBackup.Type.THEME.id) {
                if (fileType.isBlank()) "Not a theme file." else "That's a \"$fileType\" backup, not a theme."
            }
            ConfigBackup.import(activity, text)
        }.onSuccess {
            val applied = KeyboardThemeStore.load(activity)
            settingsPresets.forEach { previewThemeByPreset[it.name] = applied }
            renderCards()
            Toast.makeText(activity, "Theme imported — layout unchanged.", Toast.LENGTH_SHORT).show()
        }.onFailure { e ->
            Toast.makeText(activity, e.message ?: "Theme import failed.", Toast.LENGTH_LONG).show()
        }
    }

    private fun previewThemeFor(presetName: String): KeyboardTheme =
        previewThemeByPreset[presetName] ?: KeyboardThemeStore.load(activity)

    private fun summaryFor(settings: PreviewSettings): String {
        val enabled = buildList {
            if (settings.suggestionBar) add("Suggestions")
            if (settings.gestureTyping) add("Swipe")
            if (settings.gestureTrail) add("Swipe Trail")
            if (settings.autocorrect) add("Autocorrect")
            if (settings.speechToText) add("STT")
            if (settings.numberRow) add("Number Row")
            if (settings.arrowRow) add("Arrow Row")
            if (settings.actionBar) add("Action Bar")
            if (settings.emojiBar) add("Emoji Bar")
            if (settings.terminalBar) add("Terminal Bar")
            if (settings.scrollingTextRow) add("Scrolling Text")
            if (settings.scrollableSymbols) add("Scrollable Symbols")
            if (settings.holdLettersForSymbols) add("Hold Symbols")
            if (settings.doubleSpacePunctuation) add("Double Space")
            if (settings.magnetKeys) add("Magnet Keys")
            if (settings.cursorLens) add("Cursor Lens")
            if (settings.holdDelete) add("Hold Delete")
            if (settings.sound) add("Sound")
            if (settings.vibrate) add("Vibrate")
        }
        return if (enabled.isEmpty()) "Optional helpers off" else enabled.joinToString("  •  ")
    }

    private fun readableTextColorFor(background: Int): Int {
        val r = Color.red(background) / 255.0
        val g = Color.green(background) / 255.0
        val b = Color.blue(background) / 255.0
        val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return if (luminance > 0.55) Color.parseColor("#FF111827") else Color.WHITE
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}
