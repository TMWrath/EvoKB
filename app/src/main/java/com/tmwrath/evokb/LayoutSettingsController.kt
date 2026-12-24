package com.tmwrath.evokb


import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.setPadding
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.KeyboardThemeStore

class LayoutSettingsController(
    private val activity: AppCompatActivity,
    private val configImportLauncher: ActivityResultLauncher<Array<String>>,
    private val configExportLauncher: ActivityResultLauncher<String>,
    private val recreateHost: () -> Unit = { activity.recreate() }
) : android.content.ContextWrapper(activity) {

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)
    private val layoutInflater get() = activity.layoutInflater

    fun handleConfigImportResult(uri: Uri?) {
        if (uri != null) importConfigFromUri(uri)
    }

    fun handleConfigExportResult(uri: Uri?) {
        if (uri != null) exportConfigToUri(uri)
    }


    private var refreshingSizingControls = false
    private var pendingConfigExportText: String? = null


    private fun setupLayoutSectionTabs() {
        val size = findViewById<View>(R.id.layout_tab_size_content)
        val blocks = findViewById<View>(R.id.layout_blocks_controls_card)
        val buttons = findViewById<View>(R.id.layout_tab_buttons_content)
        val tabs = listOf(
            findViewById<Button>(R.id.btn_layout_tab_size) to size,
            findViewById<Button>(R.id.btn_layout_tab_blocks) to blocks,
            findViewById<Button>(R.id.btn_layout_tab_buttons) to buttons,
        )

        fun show(target: View) {
            tabs.forEach { (button, section) ->
                val selected = section == target
                section.visibility = if (selected) View.VISIBLE else View.GONE
                button.isSelected = selected
                button.alpha = if (selected) 1f else 0.72f
            }
        }

        tabs.forEach { (button, section) -> button.setOnClickListener { show(section) } }
        show(size)
    }

    fun bind() {
        setupLayoutSectionTabs()
        val heightLabel = findViewById<TextView>(R.id.tv_keyboard_height_value)
        val heightSeek = findViewById<SeekBar>(R.id.seek_keyboard_height)
        val keyHeightLabel = findViewById<TextView>(R.id.tv_key_height_value)
        val keyHeightSeek = findViewById<SeekBar>(R.id.seek_key_height)
        val keyTextSizeLabel = findViewById<TextView>(R.id.tv_key_text_size_value)
        val keyTextSizeSeek = findViewById<SeekBar>(R.id.seek_key_text_size)
        val rowGapLabel = findViewById<TextView>(R.id.tv_row_gap_value)
        val rowGapSeek = findViewById<SeekBar>(R.id.seek_row_gap)

        heightSeek.max = KeyboardPrefs.MAX_HEIGHT_DP - KeyboardPrefs.MIN_HEIGHT_DP
        keyHeightSeek.max = KeyboardPrefs.MAX_KEY_HEIGHT_DP - KeyboardPrefs.MIN_KEY_HEIGHT_DP
        keyTextSizeSeek.max = KeyboardPrefs.MAX_KEY_TEXT_SIZE_SP - KeyboardPrefs.MIN_KEY_TEXT_SIZE_SP
        rowGapSeek.max = KeyboardPrefs.MAX_ROW_GAP_DP - KeyboardPrefs.MIN_ROW_GAP_DP
        refreshSizingControls(heightLabel, heightSeek, keyHeightLabel, keyHeightSeek, keyTextSizeLabel, keyTextSizeSeek, rowGapLabel, rowGapSeek)
        configureSuggestionBarLayoutControls()
        configureBlockEditorPreview()

        heightSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (refreshingSizingControls) return
                val requestedHeightDp = KeyboardPrefs.MIN_HEIGHT_DP + progress
                KeyboardPrefs.setHeightDp(activity, heightAtLeastRequired(requestedHeightDp))
                refreshSizingControls(heightLabel, heightSeek, keyHeightLabel, keyHeightSeek, keyTextSizeLabel, keyTextSizeSeek, rowGapLabel, rowGapSeek)
                configureBlockEditorPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        keyHeightSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (refreshingSizingControls) return
                KeyboardPrefs.setKeyHeightDp(activity, KeyboardPrefs.MIN_KEY_HEIGHT_DP + progress)
                raiseKeyboardHeightIfNeeded()
                refreshSizingControls(heightLabel, heightSeek, keyHeightLabel, keyHeightSeek, keyTextSizeLabel, keyTextSizeSeek, rowGapLabel, rowGapSeek)
                configureBlockEditorPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        keyTextSizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (refreshingSizingControls) return
                KeyboardPrefs.setKeyTextSizeSp(activity, KeyboardPrefs.MIN_KEY_TEXT_SIZE_SP + progress)
                refreshSizingControls(heightLabel, heightSeek, keyHeightLabel, keyHeightSeek, keyTextSizeLabel, keyTextSizeSeek, rowGapLabel, rowGapSeek)
                configureBlockEditorPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        rowGapSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (refreshingSizingControls) return
                KeyboardPrefs.setRowGapDp(activity, KeyboardPrefs.MIN_ROW_GAP_DP + progress)
                raiseKeyboardHeightIfNeeded()
                refreshSizingControls(heightLabel, heightSeek, keyHeightLabel, keyHeightSeek, keyTextSizeLabel, keyTextSizeSeek, rowGapLabel, rowGapSeek)
                configureBlockEditorPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val suggestionBarSwitch = findViewById<SwitchCompat>(R.id.sw_suggestion_bar)
        suggestionBarSwitch.apply {
            isChecked = KeyboardPrefs.isSuggestionBarEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setSuggestionBarEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        val suggestionCountLabel = findViewById<TextView>(R.id.tv_suggestion_count_value)
        val suggestionCountSeek = findViewById<SeekBar>(R.id.seek_suggestion_count)
        suggestionCountSeek.max = KeyboardPrefs.MAX_SUGGESTION_COUNT - KeyboardPrefs.MIN_SUGGESTION_COUNT
        refreshSuggestionCountControls(suggestionCountLabel, suggestionCountSeek)
        suggestionCountSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                KeyboardPrefs.setSuggestionCount(activity, KeyboardPrefs.MIN_SUGGESTION_COUNT + progress)
                refreshSuggestionCountControls(suggestionCountLabel, suggestionCountSeek)
                configureBlockEditorPreview()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<SwitchCompat>(R.id.sw_number_row).apply {
            isChecked = KeyboardPrefs.isNumberRowEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setNumberRowEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        findViewById<SwitchCompat>(R.id.sw_number_row_symbol_hints).apply {
            isChecked = KeyboardPrefs.areNumberRowSymbolHintsEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setNumberRowSymbolHintsEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        findViewById<SwitchCompat>(R.id.sw_hold_letters_for_symbols).apply {
            isChecked = KeyboardPrefs.isHoldLettersForSymbolsEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setHoldLettersForSymbolsEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        findViewById<SwitchCompat>(R.id.sw_wider_spacebar).apply {
            isChecked = KeyboardPrefs.isWiderSpacebarEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setWiderSpacebarEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        findViewById<SwitchCompat>(R.id.sw_double_space_period).apply {
            isChecked = KeyboardPrefs.isDoubleSpacePeriodEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setDoubleSpacePeriodEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        val scrollableSymbolsOrientationGroup = findViewById<RadioGroup>(R.id.group_scrollable_symbols_orientation)
        val scrollableSymbolsAllContainer = findViewById<LinearLayout>(R.id.scrollable_symbols_all_container)
        val scrollableSymbolsAllSwitch = findViewById<SwitchCompat>(R.id.sw_scrollable_symbols_all)
        fun refreshScrollableSymbolControls() {
            val allSymbolsEnabled = KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(activity)
            if (scrollableSymbolsAllSwitch.isChecked != allSymbolsEnabled) scrollableSymbolsAllSwitch.isChecked = allSymbolsEnabled
            val target = when (KeyboardPrefs.getScrollableSymbolsOrientation(activity)) {
                KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL -> R.id.radio_scrollable_symbols_vertical
                else -> R.id.radio_scrollable_symbols_horizontal
            }
            if (scrollableSymbolsOrientationGroup.checkedRadioButtonId != target) {
                scrollableSymbolsOrientationGroup.check(target)
            }
        }

        scrollableSymbolsAllSwitch.setOnCheckedChangeListener { _, isChecked ->
            KeyboardPrefs.setScrollableSymbolsAllSymbolsEnabled(activity, isChecked)
            refreshScrollableSymbolControls()
            configureBlockEditorPreview()
        }
        scrollableSymbolsOrientationGroup.setOnCheckedChangeListener { _, checkedId ->
            KeyboardPrefs.setScrollableSymbolsOrientation(
                activity,
                if (checkedId == R.id.radio_scrollable_symbols_vertical) KeyboardPrefs.SCROLLABLE_SYMBOLS_VERTICAL else KeyboardPrefs.SCROLLABLE_SYMBOLS_HORIZONTAL
            )
            configureBlockEditorPreview()
        }
        refreshScrollableSymbolControls()


        bindCursorLensControls()

        findViewById<SwitchCompat>(R.id.sw_arrow_row).apply {
            isChecked = KeyboardPrefs.isArrowRowEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setArrowRowEnabled(activity, isChecked)
                configureBlockEditorPreview()
            }
        }

        val numpadStyleGroup = findViewById<RadioGroup>(R.id.group_numpad_style)
        val numpadStyleTarget = when (KeyboardPrefs.getNumberPadStyle(activity)) {
            KeyboardPrefs.NUMPAD_STYLE_PHONE -> R.id.radio_numpad_phone
            else -> R.id.radio_numpad_calculator
        }
        if (numpadStyleGroup.checkedRadioButtonId != numpadStyleTarget) {
            numpadStyleGroup.check(numpadStyleTarget)
        }
        numpadStyleGroup.setOnCheckedChangeListener { _, checkedId ->
            KeyboardPrefs.setNumberPadStyle(
                activity,
                if (checkedId == R.id.radio_numpad_phone) KeyboardPrefs.NUMPAD_STYLE_PHONE else KeyboardPrefs.NUMPAD_STYLE_CALCULATOR
            )
        }
        findViewById<SwitchCompat>(R.id.sw_numpad_auto_open).apply {
            isChecked = KeyboardPrefs.isNumberPadAutoOpenEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setNumberPadAutoOpenEnabled(activity, isChecked)
            }
        }

        findViewById<SwitchCompat>(R.id.sw_landscape_full_screen).apply {
            isChecked = KeyboardPrefs.isLandscapeFullScreen(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setLandscapeFullScreen(activity, isChecked)
            }
        }

        bindLandscapeModeControls()

        val emojiFavoritesContainer = findViewById<LinearLayout>(R.id.emoji_favorites_container)
        val emojiFavoritesEdit = findViewById<EditText>(R.id.edit_emoji_favorites)
        val terminalCommandsContainer = findViewById<LinearLayout>(R.id.terminal_commands_container)
        val terminalCommandsEdit = findViewById<EditText>(R.id.edit_terminal_commands)
        fun refreshTerminalCommandControls() {
            val enabled = KeyboardPrefs.isTerminalBarEnabled(activity)
            terminalCommandsContainer.visibility = if (enabled) View.VISIBLE else View.GONE
            terminalCommandsContainer.alpha = if (enabled) 1f else 0.45f
            val text = KeyboardPrefs.getTerminalCommands(activity).joinToString("\n")
            if (terminalCommandsEdit.text.toString() != text) terminalCommandsEdit.setText(text)
        }
        terminalCommandsEdit.setText(KeyboardPrefs.getTerminalCommands(this).joinToString("\n"))
        terminalCommandsEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                KeyboardPrefs.setTerminalCommands(activity, s?.toString().orEmpty())
                configureBlockEditorPreview()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        fun refreshEmojiFavoritesControls() {
            val enabled = KeyboardPrefs.isEmojiBarEnabled(activity)
            emojiFavoritesContainer.visibility = if (enabled) View.VISIBLE else View.GONE
            emojiFavoritesContainer.alpha = if (enabled) 1f else 0.45f
            val favoriteText = KeyboardPrefs.getEmojiFavorites(activity).joinToString(" ")
            if (emojiFavoritesEdit.text.toString() != favoriteText) emojiFavoritesEdit.setText(favoriteText)
        }
        emojiFavoritesEdit.setText(KeyboardPrefs.getEmojiFavorites(activity).joinToString(" "))
        emojiFavoritesEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                KeyboardPrefs.setEmojiFavorites(activity, s?.toString().orEmpty())
                configureBlockEditorPreview()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        findViewById<SwitchCompat>(R.id.sw_emoji_bar).apply {
            isChecked = KeyboardPrefs.isEmojiBarEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setEmojiBarEnabled(activity, isChecked)
                refreshEmojiFavoritesControls()
                configureBlockEditorPreview()
            }
        }
        findViewById<SwitchCompat>(R.id.sw_terminal_bar).apply {
            isChecked = KeyboardPrefs.isTerminalBarEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setTerminalBarEnabled(activity, isChecked)
                refreshTerminalCommandControls()
                configureBlockEditorPreview()
            }
        }
        refreshEmojiFavoritesControls()
        refreshTerminalCommandControls()
        addScrollingTextRowControls()

        findViewById<Button>(R.id.btn_action_bar_editor).setOnClickListener {
            startActivity(Intent(this, ActionBarEditorActivity::class.java))
        }
        val actionBarSwitch = findViewById<SwitchCompat>(R.id.sw_action_bar)
        val symbolSwitchesToolbarSwitch = findViewById<SwitchCompat>(R.id.sw_symbol_switches_toolbar)
        val removeSymbolKeyContainer = findViewById<LinearLayout>(R.id.remove_symbol_key_container)
        val removeSymbolKeySwitch = findViewById<SwitchCompat>(R.id.sw_remove_symbol_key_toolbar)

        fun refreshActionBarDependentControls() {
            val actionBarEnabled = KeyboardPrefs.isActionBarEnabled(activity)
            if (actionBarSwitch.isChecked != actionBarEnabled) actionBarSwitch.isChecked = actionBarEnabled
            symbolSwitchesToolbarSwitch.isEnabled = actionBarEnabled
            symbolSwitchesToolbarSwitch.alpha = if (actionBarEnabled) 1f else 0.45f
            val symbolSwitchesEnabled = actionBarEnabled && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            if (symbolSwitchesToolbarSwitch.isChecked != symbolSwitchesEnabled) symbolSwitchesToolbarSwitch.isChecked = symbolSwitchesEnabled
            removeSymbolKeyContainer.visibility = if (symbolSwitchesEnabled) View.VISIBLE else View.GONE
            removeSymbolKeySwitch.isEnabled = symbolSwitchesEnabled
            removeSymbolKeySwitch.alpha = if (symbolSwitchesEnabled) 1f else 0.45f
            val removeSymbolKeyEnabled = symbolSwitchesEnabled && KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)
            if (removeSymbolKeySwitch.isChecked != removeSymbolKeyEnabled) removeSymbolKeySwitch.isChecked = removeSymbolKeyEnabled
        }

        actionBarSwitch.apply {
            isChecked = KeyboardPrefs.isActionBarEnabled(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setActionBarEnabled(activity, isChecked)
                if (!isChecked) {
                    KeyboardPrefs.setSymbolSwitchesInToolbarEnabled(activity, false)
                    KeyboardPrefs.setRemoveSymbolKeyWhenInToolbar(activity, false)
                }
                refreshActionBarDependentControls()
                configureBlockEditorPreview()
            }
        }

        symbolSwitchesToolbarSwitch.apply {
            isChecked = KeyboardPrefs.isActionBarEnabled(activity) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            isEnabled = KeyboardPrefs.isActionBarEnabled(activity)
            alpha = if (isEnabled) 1f else 0.45f
            setOnCheckedChangeListener { _, isChecked ->
                val enabled = isChecked && KeyboardPrefs.isActionBarEnabled(activity)
                KeyboardPrefs.setSymbolSwitchesInToolbarEnabled(activity, enabled)
                if (enabled) {
                    askWhetherToRemoveKeyboardSymbolKey()
                } else {
                    KeyboardPrefs.setRemoveSymbolKeyWhenInToolbar(activity, false)
                }
                refreshActionBarDependentControls()
                configureBlockEditorPreview()
            }
        }
        removeSymbolKeySwitch.apply {
            isChecked = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)
            setOnCheckedChangeListener { _, isChecked ->
                KeyboardPrefs.setRemoveSymbolKeyWhenInToolbar(activity, isChecked && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity))
                refreshActionBarDependentControls()
                configureBlockEditorPreview()
            }
        }
        refreshActionBarDependentControls()
    }

    private fun refreshLandscapeModeControls() {
        val modeGroup = findViewById<RadioGroup>(R.id.group_landscape_mode)
        val widthContainer = findViewById<LinearLayout>(R.id.side_dock_width_container)
        val widthLabel = findViewById<TextView>(R.id.tv_side_dock_width_value)
        val widthSeek = findViewById<SeekBar>(R.id.seek_side_dock_width)
        val schematic = findViewById<SideDockSchematicView>(R.id.side_dock_schematic)
        val mode = KeyboardPrefs.getLandscapeKeyboardMode(activity)
        val target = when (mode) {
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT -> R.id.radio_landscape_dock_right
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT -> R.id.radio_landscape_dock_left
            else -> R.id.radio_landscape_standard
        }
        if (modeGroup.checkedRadioButtonId != target) modeGroup.check(target)
        val pct = KeyboardPrefs.getSideDockWidthPct(activity)
        widthLabel.text = activity.getString(R.string.side_dock_width_value, pct)
        val progress = pct - KeyboardPrefs.MIN_SIDE_DOCK_WIDTH_PCT
        if (widthSeek.progress != progress) widthSeek.progress = progress
        widthContainer.visibility =
            if (mode != KeyboardPrefs.LANDSCAPE_MODE_STANDARD) View.VISIBLE else View.GONE
        // Local schematic only — this does NOT touch the full KeyboardView preview.
        schematic.mode = when (mode) {
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT -> SideDockSchematicView.Mode.DOCK_RIGHT
            KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT -> SideDockSchematicView.Mode.DOCK_LEFT
            else -> SideDockSchematicView.Mode.STANDARD
        }
        schematic.widthPct = pct
    }

    private fun bindLandscapeModeControls() {
        val modeGroup = findViewById<RadioGroup>(R.id.group_landscape_mode)
        val widthSeek = findViewById<SeekBar>(R.id.seek_side_dock_width)
        widthSeek.max = KeyboardPrefs.MAX_SIDE_DOCK_WIDTH_PCT - KeyboardPrefs.MIN_SIDE_DOCK_WIDTH_PCT
        refreshLandscapeModeControls()
        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.radio_landscape_dock_right -> KeyboardPrefs.LANDSCAPE_MODE_DOCK_RIGHT
                R.id.radio_landscape_dock_left -> KeyboardPrefs.LANDSCAPE_MODE_DOCK_LEFT
                else -> KeyboardPrefs.LANDSCAPE_MODE_STANDARD
            }
            KeyboardPrefs.setLandscapeKeyboardMode(activity, mode)
            // Update only the local schematic; the full KeyboardView preview is left untouched.
            refreshLandscapeModeControls()
        }
        widthSeek.setOnSeekBarChangeListener(simpleSeek { progress ->
            KeyboardPrefs.setSideDockWidthPct(activity, KeyboardPrefs.MIN_SIDE_DOCK_WIDTH_PCT + progress)
            // Update only the local schematic; the full KeyboardView preview is left untouched.
            refreshLandscapeModeControls()
        })
    }

    private fun importConfigFromUri(uri: Uri) {
        runCatching {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read config")
            DriftKeyConfigStore.importConfig(this, text)
        }.onSuccess {
            Toast.makeText(this, "EvoKB config imported", Toast.LENGTH_SHORT).show()
            refreshAfterConfigChange()
        }.onFailure { error ->
            Toast.makeText(this, "Import failed: ${error.message ?: "invalid config"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportConfigToUri(uri: Uri) {
        val text = pendingConfigExportText ?: DriftKeyConfigStore.exportConfig(this)
        runCatching {
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                ?: error("Could not write config")
        }.onSuccess {
            Toast.makeText(this, "EvoKB config exported", Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
            Toast.makeText(this, "Export failed: ${error.message ?: "could not write file"}", Toast.LENGTH_LONG).show()
        }
        pendingConfigExportText = null
    }

    private fun exportConfigToDocuments() {
        runCatching {
            DriftKeyConfigStore.exportConfigToDocuments(this)
        }.onSuccess { path ->
            Toast.makeText(this, "Config exported to $path", Toast.LENGTH_LONG).show()
        }.onFailure { error ->
            Toast.makeText(this, "Export failed: ${error.message ?: "could not write file"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshAfterConfigChange() {
        recreateHost()
    }

    private fun askWhetherToRemoveKeyboardSymbolKey() {
        AlertDialog.Builder(this)
            .setTitle("Remove keyboard symbol key?")
            .setMessage("Symbol switching is now available in the Action Bar. Do you want to remove the 123/ABC key from the keyboard too, so the bottom row gets more room?\n\nChoose No if you want both places.")
            .setPositiveButton("Yes, remove it") { _, _ ->
                KeyboardPrefs.setRemoveSymbolKeyWhenInToolbar(this, true)
                configureBlockEditorPreview()
            }
            .setNegativeButton("No, keep both") { _, _ ->
                KeyboardPrefs.setRemoveSymbolKeyWhenInToolbar(this, false)
                configureBlockEditorPreview()
            }
            .show()
    }

    fun refresh() {
        refreshSizingControls(
            findViewById(R.id.tv_keyboard_height_value),
            findViewById(R.id.seek_keyboard_height),
            findViewById(R.id.tv_key_height_value),
            findViewById(R.id.seek_key_height),
            findViewById(R.id.tv_key_text_size_value),
            findViewById(R.id.seek_key_text_size),
            findViewById(R.id.tv_row_gap_value),
            findViewById(R.id.seek_row_gap)
        )
        refreshSuggestionCountControls(findViewById(R.id.tv_suggestion_count_value), findViewById(R.id.seek_suggestion_count))
        findViewById<SwitchCompat>(R.id.sw_suggestion_bar).isChecked = KeyboardPrefs.isSuggestionBarEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_landscape_full_screen).isChecked = KeyboardPrefs.isLandscapeFullScreen(this)
        refreshLandscapeModeControls()
        findViewById<SwitchCompat>(R.id.sw_number_row).isChecked = KeyboardPrefs.isNumberRowEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_number_row_symbol_hints).isChecked = KeyboardPrefs.areNumberRowSymbolHintsEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_wider_spacebar).isChecked = KeyboardPrefs.isWiderSpacebarEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_double_space_period).isChecked = KeyboardPrefs.isDoubleSpacePeriodEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_arrow_row).isChecked = KeyboardPrefs.isArrowRowEnabled(this)
        val emojiBarEnabled = KeyboardPrefs.isEmojiBarEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_emoji_bar).isChecked = emojiBarEnabled
        findViewById<LinearLayout>(R.id.emoji_favorites_container).visibility = if (emojiBarEnabled) View.VISIBLE else View.GONE
        findViewById<EditText>(R.id.edit_emoji_favorites).setText(KeyboardPrefs.getEmojiFavorites(this).joinToString(" "))
        findViewById<SwitchCompat>(R.id.sw_terminal_bar).isChecked = false
        findViewById<LinearLayout>(R.id.terminal_commands_container).visibility = View.GONE
        findViewById<EditText>(R.id.edit_terminal_commands).setText(KeyboardPrefs.getTerminalCommands(this).joinToString("\n"))
        val actionBarEnabled = KeyboardPrefs.isActionBarEnabled(this)
        findViewById<SwitchCompat>(R.id.sw_action_bar).isChecked = actionBarEnabled
        findViewById<SwitchCompat>(R.id.sw_symbol_switches_toolbar).apply {
            isChecked = actionBarEnabled && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            isEnabled = actionBarEnabled
            alpha = if (actionBarEnabled) 1f else 0.45f
        }
        configureBlockEditorPreview()
    }

    fun resetLayoutSettings() {
        val resetSaved = KeyboardPrefs.resetLayout(activity)
        refresh()
        Toast.makeText(
            activity,
            if (resetSaved) R.string.layout_all_reset else R.string.layout_reset_failed,
            Toast.LENGTH_SHORT
        ).show()
    }


    private fun bindCursorLensControls() {
        val enabledSwitch = findViewById<SwitchCompat>(R.id.sw_cursor_lens)
        val mirrorSwitch = findViewById<SwitchCompat>(R.id.sw_mirror_input_field)
        val terminalCtrlSwitch = findViewById<SwitchCompat>(R.id.sw_terminal_ctrl_key)
        val terminalSymbolsSwitch = findViewById<SwitchCompat>(R.id.sw_terminal_symbols_key)
        val options = findViewById<LinearLayout>(R.id.cursor_lens_options_container)
        val sizeLabel = findViewById<TextView>(R.id.tv_cursor_lens_size_value)
        val sizeSeek = findViewById<SeekBar>(R.id.seek_cursor_lens_size)
        val offsetLabel = findViewById<TextView>(R.id.tv_cursor_lens_offset_value)
        val offsetSeek = findViewById<SeekBar>(R.id.seek_cursor_lens_offset)
        val speedLabel = findViewById<TextView>(R.id.tv_cursor_drag_step_value)
        val speedSeek = findViewById<SeekBar>(R.id.seek_cursor_drag_step)

        fun refresh() {
            val enabled = KeyboardPrefs.isCursorLensEnabled(activity)
            if (enabledSwitch.isChecked != enabled) enabledSwitch.isChecked = enabled
            val mirrorEnabled = KeyboardPrefs.isMirrorInputFieldEnabled(activity)
            if (mirrorSwitch.isChecked != mirrorEnabled) mirrorSwitch.isChecked = mirrorEnabled
            val terminalCtrlEnabled = KeyboardPrefs.isTerminalCtrlKeyEnabled(activity)
            if (terminalCtrlSwitch.isChecked != terminalCtrlEnabled) terminalCtrlSwitch.isChecked = terminalCtrlEnabled
            val terminalSymbolsEnabled = KeyboardPrefs.isTerminalSymbolsKeyEnabled(activity)
            if (terminalSymbolsSwitch.isChecked != terminalSymbolsEnabled) terminalSymbolsSwitch.isChecked = terminalSymbolsEnabled
            options.visibility = if (enabled) View.VISIBLE else View.GONE
            val textSize = KeyboardPrefs.getCursorLensTextSizeSp(activity)
            val offset = KeyboardPrefs.getCursorLensTopOffsetDp(activity)
            val step = KeyboardPrefs.getCursorDragStepDp(activity)
            sizeLabel.text = "${textSize}sp"
            offsetLabel.text = "${offset}dp"
            speedLabel.text = when {
                step <= 10 -> "Fast"
                step >= 24 -> "Slow"
                else -> "Normal"
            } + " (${step}dp/char)"
            sizeSeek.progress = textSize - KeyboardPrefs.MIN_CURSOR_LENS_TEXT_SIZE_SP
            offsetSeek.progress = offset - KeyboardPrefs.MIN_CURSOR_LENS_TOP_OFFSET_DP
            speedSeek.progress = step - KeyboardPrefs.MIN_CURSOR_DRAG_STEP_DP
        }

        sizeSeek.max = KeyboardPrefs.MAX_CURSOR_LENS_TEXT_SIZE_SP - KeyboardPrefs.MIN_CURSOR_LENS_TEXT_SIZE_SP
        offsetSeek.max = KeyboardPrefs.MAX_CURSOR_LENS_TOP_OFFSET_DP - KeyboardPrefs.MIN_CURSOR_LENS_TOP_OFFSET_DP
        speedSeek.max = KeyboardPrefs.MAX_CURSOR_DRAG_STEP_DP - KeyboardPrefs.MIN_CURSOR_DRAG_STEP_DP
        refresh()

        enabledSwitch.setOnCheckedChangeListener { _, isChecked ->
            KeyboardPrefs.setCursorLensEnabled(activity, isChecked)
            refresh()
            configureBlockEditorPreview()
        }
        mirrorSwitch.setOnCheckedChangeListener { _, isChecked ->
            KeyboardPrefs.setMirrorInputFieldEnabled(activity, isChecked)
            refresh()
            configureBlockEditorPreview()
        }
        terminalCtrlSwitch.setOnCheckedChangeListener { _, isChecked ->
            KeyboardPrefs.setTerminalCtrlKeyEnabled(activity, isChecked)
            refresh()
            configureBlockEditorPreview()
        }
        terminalSymbolsSwitch.setOnCheckedChangeListener { _, isChecked ->
            KeyboardPrefs.setTerminalSymbolsKeyEnabled(activity, isChecked)
            refresh()
            configureBlockEditorPreview()
        }
        sizeSeek.setOnSeekBarChangeListener(simpleSeek { progress ->
            KeyboardPrefs.setCursorLensTextSizeSp(activity, KeyboardPrefs.MIN_CURSOR_LENS_TEXT_SIZE_SP + progress)
            refresh()
            configureBlockEditorPreview()
        })
        offsetSeek.setOnSeekBarChangeListener(simpleSeek { progress ->
            KeyboardPrefs.setCursorLensTopOffsetDp(activity, KeyboardPrefs.MIN_CURSOR_LENS_TOP_OFFSET_DP + progress)
            refresh()
            configureBlockEditorPreview()
        })
        speedSeek.setOnSeekBarChangeListener(simpleSeek { progress ->
            KeyboardPrefs.setCursorDragStepDp(activity, KeyboardPrefs.MIN_CURSOR_DRAG_STEP_DP + progress)
            refresh()
            configureBlockEditorPreview()
        })
    }

    private fun simpleSeek(onChanged: (Int) -> Unit): SeekBar.OnSeekBarChangeListener {
        return object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) onChanged(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        }
    }

    private fun addScrollingTextRowControls() {
        val root = findViewById<LinearLayout>(R.id.layout_blocks_controls_card) ?: return
        if (root.findViewWithTag<View>("scrolling_text_controls") != null) return
        val density = resources.displayMetrics.density
        fun label(text: String, size: Float = 14f, primary: Boolean = true) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.parseColor(if (primary) "#FFEFF6FF" else "#FF9CA3AF"))
        }
        val row = LinearLayout(this).apply {
            tag = "scrolling_text_controls"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, (14 * density).toInt(), 0, 0)
            }
        }
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Scrolling Text Row", 14f, true))
            addView(label("Turns the marquee block on/off. Appearance lives in Theme.", 11f, false).apply {
                setPadding(0, (2 * density).toInt(), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(SwitchCompat(this).apply {
            isChecked = KeyboardPrefs.isScrollingTextRowEnabled(activity)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins((12 * density).toInt(), 0, 0, 0)
            }
            setOnCheckedChangeListener { _, checked ->
                KeyboardPrefs.setScrollingTextRowEnabled(activity, checked)
                configureBlockEditorPreview()
            }
        })
        root.addView(row, root.childCount.coerceAtLeast(0))
    }


    private fun configureSuggestionBarLayoutControls() = Unit

    private fun refreshSuggestionCountControls(label: TextView, seek: SeekBar) {
        val count = KeyboardPrefs.getSuggestionCount(activity)
        val progress = count - KeyboardPrefs.MIN_SUGGESTION_COUNT
        if (seek.progress != progress) seek.progress = progress
        label.text = activity.getString(R.string.suggestion_count_value, count)
    }

    private fun configureBlockEditorPreview() {
        val preview = findViewById<KeyboardView>(R.id.layout_block_editor_preview)
        preview.apply {
            keyboardHeightDp = KeyboardPrefs.getHeightDp(activity)
            keyVisualHeightDp = KeyboardPrefs.getKeyHeightDp(activity)
            keyTextSizeSp = KeyboardPrefs.getKeyTextSizeSp(activity)
            keyRowGapDp = KeyboardPrefs.getRowGapDp(activity)
            keyTouchExpansionDp = KeyboardPrefs.getKeyTouchExpansionDp(activity)
            adaptiveTouchExpansionEnabled = KeyboardPrefs.isAdaptiveTouchExpansionEnabled(activity)
            suggestionBarEnabled = KeyboardPrefs.isSuggestionBarEnabled(activity)
            suggestionBarAlwaysShown = true
            suggestionMaxShown = KeyboardPrefs.getSuggestionCount(activity)
            suggestions = listOf("hello", "help", "helium", "hello there", "helpful", "hey")
            showToolbar = KeyboardPrefs.isActionBarEnabled(activity)
            showEmojiBar = KeyboardPrefs.isEmojiBarEnabled(activity)
            showTerminalBar = KeyboardPrefs.isTerminalBarEnabled(activity)
            terminalCommands = KeyboardPrefs.getTerminalCommands(activity)
            showScrollingTextRow = KeyboardPrefs.isScrollingTextRowEnabled(activity)
            scrollingText = KeyboardPrefs.getScrollingTextRowText(activity)
            scrollingTextSpeed = KeyboardPrefs.getScrollingTextRowSpeed(activity)
            scrollingTextSizeSp = KeyboardPrefs.getScrollingTextRowTextSize(activity).toFloat()
            scrollingTextColor = Color.parseColor(KeyboardPrefs.getScrollingTextRowTextColor(activity))
            scrollingTextBackgroundColor = Color.parseColor(KeyboardPrefs.getScrollingTextRowBackgroundColor(activity))
            scrollingTextEffect = KeyboardPrefs.getScrollingTextRowEffect(activity)
            scrollingTextContinuous = KeyboardPrefs.isScrollingTextRowContinuous(activity)
            emojiFavorites = KeyboardPrefs.getEmojiFavorites(activity)
            showNumberRow = KeyboardPrefs.isNumberRowEnabled(activity)
            showNumberRowSymbolHints = KeyboardPrefs.areNumberRowSymbolHintsEnabled(activity)
            widerSpacebar = KeyboardPrefs.isWiderSpacebarEnabled(activity)
            showArrowRow = KeyboardPrefs.isArrowRowEnabled(activity)
            layoutBlockOrder = KeyboardPrefs.getLayoutBlockOrder(activity)
            actionBarPages = KeyboardPrefs.getActionBarPages(activity)
            clipboardButtonPreviewEnabled = KeyboardPrefs.isActionBarClipboardPreviewEnabled(activity)
            latestClipboardPreview = "Last copied text preview"
            symbolSwitchesInToolbar = KeyboardPrefs.isActionBarEnabled(activity) && KeyboardPrefs.areSymbolSwitchesInToolbarEnabled(activity)
            removeSymbolKeyWhenInToolbar = KeyboardPrefs.shouldRemoveSymbolKeyWhenInToolbar(activity)

            scrollableSymbolsOrientation = KeyboardPrefs.getScrollableSymbolsOrientation(activity)
            panelAnimation = KeyboardPrefs.getPanelAnimation(activity)
            scrollableSymbolsAllSymbols = KeyboardPrefs.isScrollableSymbolsAllSymbolsEnabled(activity)
            spacebarCustomTextEnabled = KeyboardPrefs.isSpacebarTextEnabled(activity)
            spacebarCustomText = KeyboardPrefs.getSpacebarText(activity)
            spacebarCustomTextSizeSp = KeyboardPrefs.getSpacebarTextSizeSp(activity)
            cursorLensEnabled = KeyboardPrefs.isCursorLensEnabled(activity)
            cursorLensTextSizeSp = KeyboardPrefs.getCursorLensTextSizeSp(activity)
            cursorLensTopOffsetDp = KeyboardPrefs.getCursorLensTopOffsetDp(activity)
            cursorDragStepDp = KeyboardPrefs.getCursorDragStepDp(activity)
            keyboardTheme = KeyboardThemeStore.load(activity)
            themeEditorMode = false
            selectedThemeToken = null
            layoutBlockEditorMode = true
            layoutBlockOrderChangeListener = { order ->
                KeyboardPrefs.setLayoutBlockOrder(activity, order)
            }
            isEnabled = true
        }
        // Side Dock proportions are intentionally NOT applied to this full preview.
        // They are demonstrated locally by the SideDockSchematicView in Layout > General
        // (see refreshLandscapeModeControls); the real dock is runtime-only.
    }

    private fun refreshSizingControls(
        heightLabel: TextView,
        heightSeek: SeekBar,
        keyHeightLabel: TextView,
        keyHeightSeek: SeekBar,
        keyTextSizeLabel: TextView,
        keyTextSizeSeek: SeekBar,
        rowGapLabel: TextView,
        rowGapSeek: SeekBar
    ) {
        val heightDp = KeyboardPrefs.getHeightDp(this)
        val keyHeightDp = KeyboardPrefs.getKeyHeightDp(this)
        val rowGapDp = KeyboardPrefs.getRowGapDp(this)

        refreshingSizingControls = true
        try {
            val heightProgress = heightDp - KeyboardPrefs.MIN_HEIGHT_DP
            if (heightSeek.progress != heightProgress) heightSeek.progress = heightProgress
            val keyHeightProgress = keyHeightDp - KeyboardPrefs.MIN_KEY_HEIGHT_DP
            if (keyHeightSeek.progress != keyHeightProgress) keyHeightSeek.progress = keyHeightProgress
            val rowGapProgress = rowGapDp - KeyboardPrefs.MIN_ROW_GAP_DP
            if (rowGapSeek.progress != rowGapProgress) rowGapSeek.progress = rowGapProgress
        } finally {
            refreshingSizingControls = false
        }

        heightLabel.text = getString(R.string.keyboard_height_value, heightDp)
        keyHeightLabel.text = getString(R.string.key_height_value, keyHeightDp)
        rowGapLabel.text = getString(R.string.row_gap_value, rowGapDp)
    }

    private fun requiredKeyboardHeightDp(): Int {
        return ((KeyboardPrefs.getKeyHeightDp(this) + KeyboardPrefs.getRowGapDp(this)) * 4)
            .coerceIn(KeyboardPrefs.MIN_HEIGHT_DP, KeyboardPrefs.MAX_HEIGHT_DP)
    }

    private fun heightAtLeastRequired(requestedHeightDp: Int): Int {
        return maxOf(requestedHeightDp, requiredKeyboardHeightDp())
            .coerceIn(KeyboardPrefs.MIN_HEIGHT_DP, KeyboardPrefs.MAX_HEIGHT_DP)
    }

    private fun raiseKeyboardHeightIfNeeded() {
        val currentHeightDp = KeyboardPrefs.getHeightDp(this)
        val requiredHeightDp = requiredKeyboardHeightDp()
        if (currentHeightDp < requiredHeightDp) {
            KeyboardPrefs.setHeightDp(this, requiredHeightDp)
        }
    }
}
