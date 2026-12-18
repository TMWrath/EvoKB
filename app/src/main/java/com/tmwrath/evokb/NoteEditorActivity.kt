package com.tmwrath.evokb

import android.graphics.Typeface
import com.tmwrath.evokb.ui.DkUi
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import com.tmwrath.evokb.data.NotesStore

/**
 * Create or edit a single note. Launched with [EXTRA_NOTE_ID] to edit an existing note,
 * or with no extra to start a blank one. Saves back into [NotesStore].
 *
 * Draft-safety contract:
 * - The explicit Save button is the only path that writes to [NotesStore]; nothing is
 *   auto-committed, so a saved note is never overwritten by accident.
 * - Both EditTexts have stable resource IDs, so Android's view instance-state machinery
 *   preserves an in-progress draft across rotation and background process death.
 * - Leaving with unsaved changes (back arrow or system back) asks "Discard changes?"
 *   instead of silently dropping the draft.
 * - Saving a truly blank new note simply closes the editor (no phantom note); blanking
 *   out an existing note asks for an explicit delete confirmation rather than silently
 *   deleting while claiming "saved".
 */
class NoteEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_NOTE_ID = "note_id"
    }

    private var noteId: String? = null
    private lateinit var titleInput: EditText
    private lateinit var bodyInput: EditText

    // What the editor started from: the stored note's text, or "" for a new note.
    // Used to decide whether leaving would lose anything.
    private var originalTitle: String = ""
    private var originalBody: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noteId = intent.getStringExtra(EXTRA_NOTE_ID)
        val existing = noteId?.let { NotesStore.getById(this, it) }
        // An id that no longer resolves (e.g. deleted elsewhere) falls back to a new note.
        if (existing == null) noteId = null
        originalTitle = existing?.title ?: ""
        originalBody = existing?.body ?: ""

        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            id = R.id.note_editor_root
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.dk_bg_modern)
            setPadding((24 * density).toInt())
        }
        setContentView(root)
        applySystemBarPadding(root.id, applyTop = true, applyBottom = true)

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // Back nav copied from the input page's secondary_nav_bar: borderless arrow + bold title.
        topBar.addView(android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_arrow_back)
            background = borderlessRipple()
            contentDescription = getString(R.string.btn_back)
            setOnClickListener { confirmCloseIfDirty() }
        }, LinearLayout.LayoutParams((36 * density).toInt(), (36 * density).toInt()).apply { marginEnd = (10 * density).toInt() })
        topBar.addView(TextView(this).apply {
            text = if (existing == null) "New note" else "Edit note"
            setTextColor(DkUi.TEXT_PRIMARY)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(Button(this).apply {
            text = "Save"
            isAllCaps = false
            setTextColor(DkUi.TEXT_PRIMARY)
            setBackgroundResource(R.drawable.dk_button_primary)
            setOnClickListener { save() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins((10 * density).toInt(), 0, 0, 0) }
        })
        root.addView(topBar)

        titleInput = EditText(this).apply {
            id = R.id.note_editor_title
            hint = "Title"
            setHintTextColor(DkUi.TEXT_SECONDARY)
            setTextColor(DkUi.TEXT_PRIMARY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(existing?.title ?: "")
            textSize = 18f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, (16 * density).toInt(), 0, 0) }
        }
        root.addView(titleInput)

        bodyInput = EditText(this).apply {
            id = R.id.note_editor_body
            hint = "Start typing your note…"
            setHintTextColor(DkUi.TEXT_SECONDARY)
            setTextColor(DkUi.TEXT_PRIMARY)
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isVerticalScrollBarEnabled = true
            setText(existing?.body ?: "")
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { setMargins(0, (12 * density).toInt(), 0, 0) }
        }
        root.addView(bodyInput)

        if (existing != null) {
            titleInput.requestFocus()
            titleInput.setSelection(titleInput.text.length)
        } else {
            titleInput.requestFocus()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = confirmCloseIfDirty()
        })
    }

    private fun hasUnsavedChanges(): Boolean =
        titleInput.text.toString() != originalTitle || bodyInput.text.toString() != originalBody

    private fun confirmCloseIfDirty() {
        if (!hasUnsavedChanges()) {
            finish()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Discard changes?")
            .setMessage("You have unsaved changes. Discard them?")
            .setNegativeButton("Keep editing", null)
            .setPositiveButton("Discard") { _, _ -> finish() }
            .show()
    }

    private fun save() {
        val title = titleInput.text.toString()
        val body = bodyInput.text.toString()
        val id = noteId
        if (title.isBlank() && body.isBlank()) {
            if (id == null) {
                // Nothing to save; an empty new note is simply discarded.
                finish()
            } else {
                // Blanking out an existing note is a delete, not a save — say so and ask.
                confirmDeleteBlanked(id)
            }
            return
        }
        if (id == null) {
            NotesStore.add(this, title, body)
        } else {
            NotesStore.update(this, id, title, body)
        }
        Toast.makeText(this, "Note saved", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun confirmDeleteBlanked(id: String) {
        AlertDialog.Builder(this)
            .setTitle("Delete note?")
            .setMessage("The note is now empty. Saving it empty deletes it permanently.")
            .setNegativeButton("Keep editing", null)
            .setPositiveButton("Delete") { _, _ ->
                NotesStore.delete(this, id)
                Toast.makeText(this, "Note deleted", Toast.LENGTH_SHORT).show()
                finish()
            }
            .show()
    }
}
