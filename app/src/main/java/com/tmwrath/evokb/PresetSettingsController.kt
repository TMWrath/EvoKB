package com.tmwrath.evokb

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.KeyboardTheme
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.json.JSONObject

import com.tmwrath.evokb.UserPresetStore.Kind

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
        val fireTrail: Boolean,
        val glitchTrail: Boolean,
        val penumbraTrail: Boolean,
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
    private var kind = Kind.LAYOUT
    private val userSelected = mutableSetOf<Kind>()
    private var pendingImport = Kind.LAYOUT
    private var pendingAll = Kind.LAYOUT
    private var presetPendingExport: UserPresetStore.UserPreset? = null
    private var selectedLayout: String? = null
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
        activity.findViewById<View>(R.id.btn_preset_tab_layout).setOnClickListener { kind = Kind.LAYOUT; refresh() }
        activity.findViewById<View>(R.id.btn_preset_tab_theme).setOnClickListener { kind = Kind.THEME; refresh() }
        systemTab.setOnClickListener { userSelected.remove(kind); refresh() }
        userTab.setOnClickListener { userSelected.add(kind); refresh() }
        activity.findViewById<Button>(R.id.btn_save_user_preset).setOnClickListener { promptSaveUserPreset() }
        activity.findViewById<Button>(R.id.btn_import_user_preset).setOnClickListener {
            pendingImport = kind
            importPresetsLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream", "*/*"))
        }
        activity.findViewById<Button>(R.id.btn_export_all_user_presets).setOnClickListener {
            if (UserPresetStore.list(activity,kind).isEmpty()) {
                Toast.makeText(activity, "No saved ${kind.label}s to export.", Toast.LENGTH_SHORT).show()
            } else {
                pendingAll = kind
                exportAllPresetsLauncher.launch("evokb-${kind.label}s-all.json")
            }
        }
        refresh()
    }

    fun refresh() {
        if (!::cardList.isInitialized) return
        val user = kind in userSelected
        fun mark(tab: TextView, selected: Boolean) {
            tab.isSelected = selected
            if (tab is Button) {
                tab.alpha = if (selected) 1f else .72f
                return
            }
            tab.setBackgroundResource(if (selected) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
            tab.setTextColor(activity.getColor(if (selected) R.color.dk_text_primary else R.color.dk_text_secondary))
        }
        mark(activity.findViewById(R.id.btn_preset_tab_layout),kind == Kind.LAYOUT)
        mark(activity.findViewById(R.id.btn_preset_tab_theme),kind == Kind.THEME)
        activity.findViewById<TextView>(R.id.preset_heading).setText(
            if (kind == Kind.LAYOUT) R.string.preset_layout_heading else R.string.preset_theme_heading)
        mark(systemTab,!user)
        mark(userTab,user)
        systemContent.visibility = if (user) View.GONE else View.VISIBLE
        userContent.visibility = if (user) View.VISIBLE else View.GONE
        cardList.removeAllViews()
        userList.removeAllViews()
        if (user) renderUser() else renderCards()
    }

    private fun renderCards() {
        val current = KeyboardPrefs.exportLayoutJson(activity)
        val active = KeyboardThemeStore.load(activity)
        if (kind == Kind.LAYOUT) {
            settingsPresets.forEach { preset ->
                val layout = UserPresetStore.previewLayout(activity,systemLayout(preset.name),current)
                cardList.addView(createPresetCard(preset.name,preset.description,layout,active,null,{
                    UserPresetStore.apply(activity,UserPresetStore.UserPreset(preset.name,Kind.LAYOUT,layout))
                    selectedLayout = preset.name
                    applied(preset.name)
                },null,null,selectedLayout == preset.name))
            }
            return
        }
        themePresets.forEach { preset ->
            cardList.addView(createPresetCard(preset.name,preset.description,current,preset.theme,null,{
                KeyboardThemeStore.save(activity,preset.theme)
                applied(preset.name)
            },null,null,active.id == preset.theme.id))
        }
    }

    private fun applied(name: String) {
        refresh()
        Toast.makeText(activity, "Applied $name · ${if (kind == Kind.THEME) "Layout" else "Theme"} unchanged",Toast.LENGTH_SHORT).show()
    }

    private fun systemLayout(name: String): JSONObject = when (name) {
        "Basic" -> PresetPayloads.basic()
        "Advanced" -> PresetPayloads.advanced()
        "Programmer" -> PresetPayloads.programmer()
        "Writer" -> PresetPayloads.writer()
        "Showcase" -> PresetPayloads.showcase()
        else -> PresetPayloads.blankSlate()
    }

    private fun renderUser() {
        val label = kind.label
        activity.findViewById<Button>(R.id.btn_save_user_preset).text = "Save current $label"
        activity.findViewById<Button>(R.id.btn_import_user_preset).text = "Import ${label}s"
        (userEmpty as TextView).text = "No saved ${label}s yet."
        val presets = UserPresetStore.list(activity,kind)
        userEmpty.visibility = if (presets.isEmpty()) View.VISIBLE else View.GONE
        if (kind == Kind.THEME) {
            val row = LinearLayout(activity)
            fun action(title: String, click: () -> Unit) {
                row.addView(Button(activity).apply {
                    text = title; isAllCaps = false
                    setBackgroundResource(R.drawable.dk_button_secondary)
                    setOnClickListener { click() }
                },LinearLayout.LayoutParams(0,-2,1f).apply { if (row.childCount > 0) marginStart = dp(8) })
            }
            action("Share active theme") { exportThemeLauncher.launch("evokb-theme.json") }
            action("Load theme file") { importThemeLauncher.launch(arrayOf("application/json","text/*","*/*")) }
            userList.addView(row, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(14) })
        }
        val current = KeyboardPrefs.exportLayoutJson(activity)
        val active = KeyboardThemeStore.load(activity)
        presets.forEach { preset ->
            val layout = if (kind == Kind.LAYOUT) UserPresetStore.previewLayout(activity,preset.data,current)
                else UserPresetStore.previewLayout(activity,current,preset.data.optJSONObject("presetVisuals") ?: current)
            val theme = if (kind == Kind.LAYOUT) active else KeyboardThemeStore.themeFromJson(preset.data)
            userList.addView(createPresetCard(preset.name,"Saved $label",
                layout,theme,null,{
                    UserPresetStore.apply(activity,preset)
                    if (kind == Kind.LAYOUT) selectedLayout = null
                    applied(preset.name)
                },{ exportUserPreset(preset) },{ confirmDeleteUserPreset(preset) },false))
        }
    }

    private fun promptSaveUserPreset() {
        val input = EditText(activity).apply {
            hint = "${kind.label.replaceFirstChar { it.uppercase() }} name"
            filters = arrayOf(android.text.InputFilter.LengthFilter(40))
            setText("My ${kind.label}")
            setSelection(text.length)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(activity)
            .setTitle("Save current ${kind.label}")
            .setMessage("A matching name replaces only the saved ${kind.label}.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isBlank()) {
                    Toast.makeText(activity, "Enter a name.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                runCatching { UserPresetStore.saveCurrent(activity,name,kind) }.onFailure {
                    Toast.makeText(activity,it.message,Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                refresh()
                Toast.makeText(activity,"Saved $name",Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun exportUserPreset(preset: UserPresetStore.UserPreset) {
        presetPendingExport = preset
        val fileName = preset.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "preset" }
        exportUserPresetLauncher.launch("evokb-preset-$fileName.json")
    }

    private fun exportUserPresetTo(uri: Uri, preset: UserPresetStore.UserPreset) {
        runCatching {
            val json = UserPresetStore.export(listOf(preset)).toString(2)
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
            val json = UserPresetStore.export(UserPresetStore.list(activity,pendingAll)).toString(2)
            activity.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: error("Could not open destination")
        }.onSuccess {
            Toast.makeText(activity, "All ${pendingAll.label}s exported.", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(activity, "Preset export failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun importPresetsFrom(uri: Uri) {
        runCatching {
            val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read file")
            UserPresetStore.import(activity, JSONObject(text), pendingImport)
        }.onSuccess { count ->
            if (count > 0) {
                Toast.makeText(activity, "Imported $count preset${if (count == 1) "" else "s"}.", Toast.LENGTH_SHORT).show()
                refresh()
            } else {
                Toast.makeText(activity, "No ${pendingImport.label} presets in that file.", Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            Toast.makeText(activity, "Preset import failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDeleteUserPreset(preset: UserPresetStore.UserPreset) {
        AlertDialog.Builder(activity)
            .setTitle("Delete ${preset.kind.label} \"${preset.name}\"?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                UserPresetStore.delete(activity, preset)
                refresh()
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
            setBackgroundResource(R.drawable.dk_card_inner)
            setPadding(dp(14),dp(14),dp(14),dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            if (onCardClick != null) setOnClickListener { onCardClick() }
            addView(TextView(activity).apply {
                text = title
                setTextColor(activity.getColor(if (selected) R.color.dk_accent else R.color.dk_text_primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(activity).apply {
                text = description
                setTextColor(activity.getColor(R.color.dk_text_secondary))
                textSize = 12f
                setPadding(0, dp(4), 0, dp(10))
                setLineSpacing(0f, 1.25f)
            })
            addView(createPreview(title, settings, theme, layout, heightDp = 250))
            if (kind == Kind.LAYOUT) addView(TextView(activity).apply {
                text = summaryFor(settings)
                setTextColor(activity.getColor(R.color.dk_accent))
                textSize = 12f
                setPadding(0, dp(8), 0, 0)
            })
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
                addView(Button(activity).apply {
                    text = if (onExport == null) "Apply $title" else "Apply"
                    contentDescription = "Apply $title"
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
        val previewKeyHeightDp = layout.optInt("keyVisualHeightDp",layout.optInt("keyHeightDp",42)).coerceIn(34, 52)
        val previewRowGapDp = layout.optInt("keyRowGapDp",layout.optInt("rowGapDp",5)).coerceIn(2, 10)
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
        fireTrail = settings.fireTrail
        glitchTrail = settings.glitchTrail
        penumbraTrail = settings.penumbraTrail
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
        fireTrail = j.optBoolean("fireTrail", false),
        glitchTrail = j.optBoolean("glitchTrail", false),
        penumbraTrail = j.optBoolean("penumbraTrail", false),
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
            refresh()
            Toast.makeText(activity, "Theme imported — layout unchanged.", Toast.LENGTH_SHORT).show()
        }.onFailure { e ->
            Toast.makeText(activity, e.message ?: "Theme import failed.", Toast.LENGTH_LONG).show()
        }
    }

    private fun summaryFor(settings: PreviewSettings): String {
        val enabled = buildList {
            if (settings.suggestionBar) add("Suggestions")
            if (settings.gestureTyping) add("Swipe")
            if (settings.gestureTrail) add(if (settings.fireTrail) "Fire Trail" else if (settings.penumbraTrail) "Penumbra Trail" else if (settings.glitchTrail) "Glitch Trail" else "Swipe Trail")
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

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}