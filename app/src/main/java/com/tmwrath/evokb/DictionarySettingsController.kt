package com.tmwrath.evokb

import android.content.ContextWrapper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

/**
 * Binds the Dictionary settings section: a user-curated list of quick-access
 * words/phrases that surface in the suggestion bar via [UserPhraseStore].
 */
class DictionarySettingsController(
    private val activity: AppCompatActivity
) : ContextWrapper(activity) {

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)

    private val density get() = resources.displayMetrics.density

    fun bind() {
        findViewById<SwitchCompat>(R.id.sw_adaptive_learning).apply {
            isChecked = KeyboardPrefs.adaptiveLearning(activity)
            setOnCheckedChangeListener { _, enabled -> KeyboardPrefs.setAdaptiveLearning(activity, enabled) }
        }
        findViewById<Button>(R.id.review_learning).setOnClickListener {
            val words = KeyboardPrefs.storedWords(activity)
            val model = KeyboardPrefs.storedLearning(activity)
            val items = buildList<String> {
                words.entries.sortedByDescending { it.value }.forEach { add("Word · ${it.key} × ${it.value}") }
                model.pending.forEach { (from, targets) ->
                    targets.forEach { (to, count) -> add("Correction · $from → $to × $count") }
                }
                model.rejected.forEach { add("Temporary undo · ${it.replace(":", " → ")}") }
                if (isEmpty()) add("No learned history")
            }
            AlertDialog.Builder(activity).setTitle("Learned history")
                .setItems(items.toTypedArray(), null).setPositiveButton("Close", null).show()
        }
        findViewById<Button>(R.id.reset_learning).setOnClickListener {
            AlertDialog.Builder(activity).setTitle("Reset adaptive learning?")
                .setMessage("Permanently erase learned words, corrections and undos. Your custom dictionary, phrases and settings stay as they are.")
                .setNegativeButton("Cancel", null).setPositiveButton("Reset") { _, _ ->
                    KeyboardPrefs.resetAdaptiveLearning(activity)
                    Toast.makeText(activity, "Learned history cleared", Toast.LENGTH_SHORT).show()
                }.show()
        }

        findViewById<SwitchCompat>(R.id.sw_user_dictionary).apply {
            isChecked = UserPhraseStore.isEnabled(this@DictionarySettingsController)
            setOnCheckedChangeListener { _, checked ->
                UserPhraseStore.setEnabled(this@DictionarySettingsController, checked)
            }
        }

        val input = findViewById<EditText>(R.id.edit_user_phrase)
        findViewById<Button>(R.id.btn_add_user_phrase).setOnClickListener {
            val phrase = input.text?.toString()?.trim().orEmpty()
            if (phrase.isBlank()) {
                Toast.makeText(activity, "Type a word or phrase to add.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val before = UserPhraseStore.getEntries(this).size
            val after = UserPhraseStore.addEntry(this, phrase).size
            input.text?.clear()
            if (after == before) {
                Toast.makeText(activity, "\"$phrase\" is already in your dictionary.", Toast.LENGTH_SHORT).show()
            }
            refresh()
        }

        findViewById<Button>(R.id.btn_clear_user_phrases).setOnClickListener {
            if (UserPhraseStore.getEntries(this).isEmpty()) {
                Toast.makeText(activity, "Dictionary is already empty.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AlertDialog.Builder(activity)
                .setTitle("Clear dictionary?")
                .setMessage("This removes every saved word and phrase. This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear all") { _, _ ->
                    UserPhraseStore.clear(this)
                    refresh()
                }
                .show()
        }

        refresh()
    }

    fun refresh() {
        findViewById<SwitchCompat>(R.id.sw_user_dictionary).isChecked = UserPhraseStore.isEnabled(this)
        val list = findViewById<LinearLayout>(R.id.user_phrase_list)
        list.removeAllViews()
        val entries = UserPhraseStore.getEntries(this)
        findViewById<TextView>(R.id.tv_user_phrase_empty).visibility =
            if (entries.isEmpty()) View.VISIBLE else View.GONE
        entries.forEach { entry -> list.addView((activity as MainActivity).toolsPage.row(0, entry, buildRow(entry))) }
    }

    private fun buildRow(entry: String): View {
        val pad = (10 * density).toInt()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.dk_card_inner)
        }
        val label = TextView(activity).apply {
            text = entry
            setTextColor(getColor(R.color.dk_text_primary))
            textSize = 15f
        }
        val delete = Button(activity).apply {
            text = "Delete"
            isAllCaps = false
            setTextColor(getColor(R.color.dk_text_primary))
            setBackgroundResource(R.drawable.dk_button_secondary)
            setOnClickListener {
                UserPhraseStore.removeEntry(this@DictionarySettingsController, entry)
                refresh()
            }
        }
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(delete, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = (10 * density).toInt()
        })
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8 * density).toInt()
            })
        }
    }
}
