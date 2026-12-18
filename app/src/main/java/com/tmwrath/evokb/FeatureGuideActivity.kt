package com.tmwrath.evokb

import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/** A scrollable, read-only guide to everything EvoKB can do. Opened from the About section. */
class FeatureGuideActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun dp(v: Float) = (v * d).toInt()

        val primary = ContextCompat.getColor(this, R.color.dk_text_primary)
        val secondary = ContextCompat.getColor(this, R.color.dk_text_secondary)
        val accent = ContextCompat.getColor(this, R.color.dk_accent)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(16f), dp(20f), dp(28f))
        }

        content.addView(Button(this).apply {
            text = getString(R.string.btn_back)
            isAllCaps = false
            setTextColor(primary)
            setBackgroundResource(R.drawable.dk_button_secondary)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        content.addView(TextView(this).apply {
            text = "EvoKB Feature Guide"
            setTextColor(primary)
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(14f), 0, dp(2f))
        })
        content.addView(TextView(this).apply {
            text = "Everything EvoKB can do, and where to find it."
            setTextColor(secondary)
            textSize = 14f
        })

        fun section(title: String, body: String) {
            content.addView(TextView(this).apply {
                text = title
                setTextColor(accent)
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(20f), 0, dp(5f))
            })
            content.addView(TextView(this).apply {
                text = body
                setTextColor(primary)
                textSize = 14f
                setLineSpacing(0f, 1.32f)
            })
        }

        section(
            "Adaptive typing & touch  ·  Adaptive tab",
            "• Calibration: type the sample phrases and EvoKB learns where your thumbs naturally land.\n" +
                "• Magnet Keys: pulls near-miss taps to the closest safe key. Strength: Gentle, Normal, Strong, Wild.\n" +
                "• Space Assist: at Strong/Wild, low taps on B/V/N/M/C are reclaimed for Space (fixes \"whenbtyping\").\n" +
                "• Touch Accuracy: Adaptive Touch Expansion plus a Key Touch Sensitivity slider grow invisible hit areas without changing how keys look."
        )
        section(
            "Suggestions & corrections  ·  Layout + Dictionary tabs",
            "• Suggestion bar: tappable word predictions while typing.\n" +
                "• Suggestions shown: choose how many fit the bar (3–6).\n" +
                "• Autocorrect: replaces close typos when you press space.\n" +
                "• Auto-learn: remembers words you type and ranks them higher.\n" +
                "• User Dictionary: your own quick-access words and phrases, surfaced when you type something close to them. Manage them in the Dictionary menu."
        )
        section(
            "Gesture typing — Swipe to Text  ·  Input tab",
            "• Swipe across letters to turn the gesture into a word.\n" +
                "• Swipe to Text Lab: record and test your own swipe samples; auto-train accepted swipes.\n" +
                "• Import/export your samples from the Config menu."
        )
        section(
            "Voice typing  ·  spacebar",
            "• Hold the right (mic) side of the spacebar to dictate with your device's speech service.\n" +
                "• A live waveform appears in the spacebar while listening.\n" +
                "• Waveform color follows Adaptive Colors, or set it in Theme → spacebar settings."
        )
        section(
            "Handwriting & pronunciation  ·  Adaptive → Trainers",
            "• Writer: write letters and have them recognized into text; train the glyphs in the Writer trainer.\n" +
                "• Pronunciation trainer: record labeled speech samples to tune speech recognition for your voice.\n" +
                "• Trainer data import/export lives in the Config menu."
        )
        section(
            "Layout & keys  ·  Layout tab",
            "• Size: keyboard height, key height, key text size, and row spacing.\n" +
                "• Rows: number row, arrow row, and a wider spacebar.\n" +
                "• Bars: configurable action bar, emoji bar, terminal bar, and a scrolling text row.\n" +
                "• Typing helpers: double-space punctuation and hold-to-repeat backspace."
        )
        section(
            "Spacebar powers",
            "• Cursor Lens: drag the spacebar to move the cursor with a zoom preview.\n" +
                "• Hold the left side for quick settings; hold the right side for the mic.\n" +
                "• Custom spacebar text and a scrolling banner."
        )
        section(
            "Symbols & emoji",
            "• Symbols page (123) with a scrollable symbol panel.\n" +
                "• Long-press letters/keys for quick symbols.\n" +
                "• Emoji picker and panel, plus an emoji bar with your favorites."
        )
        section(
            "Themes & looks  ·  Theme tab",
            "• Adaptive Colors derive a matched palette, or take full manual control.\n" +
                "• Per-key colors, borders/backgrounds, fonts, text styles, and key effects.\n" +
                "• Background image with blur and overlay.\n" +
                "• Custom spacebar text/size, voice waveform color, and gesture trail style."
        )
        section(
            "Presets  ·  Presets menu",
            "• Apply curated layout/feature and theme combinations with one tap."
        )
        section(
            "Calculator",
            "• A built-in calculator panel evaluates expressions locally and inserts the result into your text."
        )
        section(
            "Backup — import & export  ·  Config menu",
            "• Full Config bundles theme, layout, and your dictionary in one file.\n" +
                "• Or move layout, theme, and trainer data separately.\n" +
                "• Everything stays local and offline."
        )
        section(
            "Privacy",
            "• EvoKB requests no internet permission for typed data — customization, learning, and adaptation happen on-device.\n" +
                "• Voice typing uses your device's own speech service while the mic is active."
        )

        setContentView(ScrollView(this).apply {
            setBackgroundResource(R.drawable.dk_bg_modern)
            isFillViewport = true
            addView(content)
        })
        applySystemBarPadding(android.R.id.content, applyTop = true, applyBottom = true)
    }
}
