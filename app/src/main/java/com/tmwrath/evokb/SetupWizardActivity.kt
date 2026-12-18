package com.tmwrath.evokb

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.data.CalibrationStore
import com.tmwrath.evokb.theme.KeyboardThemeStore

class SetupWizardActivity : AppCompatActivity() {
    private data class Step(val title: String, val body: String, val action: String?)

    private var index = 0
    private lateinit var titleView: TextView
    private lateinit var bodyView: TextView
    private lateinit var progressView: TextView
    private lateinit var statusView: TextView
    private lateinit var logoView: ImageView
    private lateinit var testInput: EditText
    private lateinit var backButton: Button
    private lateinit var nextButton: Button
    private lateinit var actionButton: Button

    private val steps by lazy {
        listOf(
            Step(getString(R.string.setup_full_step_welcome_title), getString(R.string.setup_full_step_welcome_body), null),
            Step(getString(R.string.setup_full_step_enable_title), getString(R.string.setup_full_step_enable_body), getString(R.string.btn_enable_keyboard)),
            Step(getString(R.string.setup_full_step_switch_title), getString(R.string.setup_full_step_switch_body), getString(R.string.btn_switch_input)),
            Step(getString(R.string.setup_full_step_calibrate_title), getString(R.string.setup_full_step_calibrate_body), getString(R.string.btn_calibrate)),
            Step(getString(R.string.setup_full_step_customize_test_title), getString(R.string.setup_full_step_customize_test_body), null),
            Step(getString(R.string.setup_full_step_done_title), getString(R.string.setup_full_step_done_body), null)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        render()
    }

    override fun onResume() {
        super.onResume()
        // Auto-advance when the user completes the action for the current step
        // and returns to the wizard (e.g. from the system input-method settings).
        if (index == 1 && isEvolutionKeyboardEnabled()) index++
        else if (index == 2 && isEvolutionKeyboardDefault()) index++
        render()
    }

    private fun buildUi() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val horizontalPadding = dp(24)
        val topBasePadding = dp(36)
        val bottomBasePadding = dp(18)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.dk_background))
            // Horizontal/bottom padding stays on the fixed shell so nav buttons avoid the system nav pill.
            setPadding(horizontalPadding, 0, horizontalPadding, bottomBasePadding + dp(24))
            setOnApplyWindowInsetsListener { view, insets ->
                val navBottom = maxOf(insets.systemWindowInsetBottom, insets.stableInsetBottom)
                view.setPadding(horizontalPadding, 0, horizontalPadding, bottomBasePadding + navBottom)
                insets
            }
        }
        val scrollView = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, topBasePadding, 0, dp(20))
            setOnApplyWindowInsetsListener { view, insets ->
                val statusTop = maxOf(insets.systemWindowInsetTop, insets.stableInsetTop)
                view.setPadding(0, topBasePadding + statusTop, 0, dp(20))
                insets
            }
        }
        progressView = TextView(this).apply {
            textSize = 13f
            setTextColor(getColor(R.color.dk_accent))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        titleView = TextView(this).apply {
            textSize = 26f
            setTextColor(getColor(R.color.dk_text_primary))
            gravity = Gravity.CENTER_HORIZONTAL
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        bodyView = TextView(this).apply {
            textSize = 15f
            setTextColor(getColor(R.color.dk_text_secondary))
            gravity = Gravity.CENTER_HORIZONTAL
            setLineSpacing(0f, 1.25f)
        }
        statusView = TextView(this).apply {
            textSize = 13f
            setTextColor(getColor(R.color.dk_text_primary))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = getDrawable(R.drawable.dk_status_pill)
        }
        logoView = ImageView(this).apply {
            setImageResource(R.drawable.evokb_logo)
            adjustViewBounds = true
            alpha = 0.92f
            visibility = View.GONE
            contentDescription = getString(R.string.app_name)
        }
        testInput = EditText(this).apply {
            hint = getString(R.string.test_input_hint)
            textSize = 18f
            setSingleLine(false)
            minLines = 3
            visibility = View.GONE
            setTextColor(getColor(R.color.dk_text_primary))
            setHintTextColor(getColor(R.color.dk_text_secondary))
        }
        actionButton = Button(this).apply {
            isAllCaps = false
            setTextColor(getColor(R.color.dk_text_primary))
            background = getDrawable(R.drawable.dk_button_primary)
        }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        backButton = Button(this).apply {
            text = getString(R.string.setup_full_back)
            isAllCaps = false
            setTextColor(getColor(R.color.dk_text_primary))
            background = getDrawable(R.drawable.dk_button_secondary)
        }
        nextButton = Button(this).apply {
            isAllCaps = false
            setTextColor(getColor(R.color.dk_text_primary))
            background = getDrawable(R.drawable.dk_button_primary)
        }
        nav.addView(backButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        nav.addView(nextButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
        content.addView(progressView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        content.addView(titleView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        (titleView.layoutParams as LinearLayout.LayoutParams).topMargin = dp(22)
        content.addView(bodyView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        (bodyView.layoutParams as LinearLayout.LayoutParams).topMargin = dp(14)
        content.addView(statusView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        (statusView.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18)
        content.addView(logoView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(210)))
        (logoView.layoutParams as LinearLayout.LayoutParams).topMargin = dp(34)
        content.addView(testInput, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        (testInput.layoutParams as LinearLayout.LayoutParams).topMargin = dp(16)
        content.addView(actionButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        (actionButton.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18)
        scrollView.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(nav, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setContentView(root)

        backButton.setOnClickListener { if (index > 0) { index--; render() } }
        nextButton.setOnClickListener { if (index >= steps.lastIndex) finish() else { index++; render() } }
        actionButton.setOnClickListener { runStepAction() }
    }

    private fun render() {
        val step = steps[index]
        progressView.text = getString(R.string.setup_full_progress, index + 1, steps.size)
        titleView.text = step.title
        bodyView.text = step.body
        statusView.text = setupStatusText()
        val customizePage = index == 4
        actionButton.visibility = if (step.action == null || customizePage) View.GONE else View.VISIBLE
        actionButton.text = step.action.orEmpty()
        logoView.visibility = if (index == 0) View.VISIBLE else View.GONE
        testInput.visibility = if (customizePage) View.VISIBLE else View.GONE
        if (customizePage) keepTestKeyboardOpen()
        backButton.isEnabled = index > 0
        nextButton.text = if (index >= steps.lastIndex) getString(R.string.setup_full_finish) else getString(R.string.setup_full_next)
    }

    private fun keepTestKeyboardOpen() {
        testInput.postDelayed({
            if (testInput.visibility != View.VISIBLE) return@postDelayed
            testInput.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(testInput, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    private fun runStepAction() {
        when (index) {
            1 -> startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            2 -> (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            3 -> startActivity(Intent(this, CalibrationActivity::class.java))
        }
    }

    private fun setupStatusText(): String {
        val enabled = isEvolutionKeyboardEnabled()
        val default = isEvolutionKeyboardDefault()
        val calibrated = CalibrationStore.exists(this)
        return getString(
            R.string.setup_full_status,
            if (enabled) "✓" else "—",
            if (default) "✓" else "—",
            if (calibrated) "✓" else "—"
        )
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
