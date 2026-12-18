package com.tmwrath.evokb

import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Typeface
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.data.NotesStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Binds the Notes settings section: the saved-notes list with create / edit / rename / delete.
 * Shares [NotesStore] with the in-keyboard notes panel, so notes created here show up for
 * quick paste on the keyboard and vice versa. Creating and editing a note opens
 * [NoteEditorActivity]; the list re-renders on [refresh] (tab select / onResume).
 */
class NotesSettingsController(
    private val activity: AppCompatActivity
) : ContextWrapper(activity) {

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)

    private val density get() = resources.displayMetrics.density

    private val stamp = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
    private val whitespace = Regex("\\s+")

    fun bind() {
        findViewById<Button>(R.id.btn_new_note).setOnClickListener { openEditor(null) }
        refresh()
    }

    fun refresh() {
        val list = findViewById<LinearLayout>(R.id.notes_list)
        list.removeAllViews()
        val notes = NotesStore.load(this)
        findViewById<TextView>(R.id.tv_notes_empty).visibility =
            if (notes.isEmpty()) View.VISIBLE else View.GONE
        notes.forEach { note -> list.addView((activity as MainActivity).toolsPage.row(1, note.id, buildCard(note))) }
    }

    private fun buildCard(note: NotesStore.Note): View {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.dk_card_inner)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
            isClickable = true
            setOnClickListener { openEditor(note.id) }
            setOnLongClickListener { showNoteMenu(note); true }
        }
        card.addView(TextView(activity).apply {
            text = note.displayTitle()
            setTextColor(getColor(R.color.dk_text_primary))
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val preview = note.body.replace(whitespace, " ").trim()
        if (preview.isNotBlank()) {
            card.addView(TextView(activity).apply {
                text = preview
                setTextColor(getColor(R.color.dk_text_secondary))
                textSize = 13f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
            })
        }
        card.addView(TextView(activity).apply {
            text = stamp.format(Date(note.modifiedAt))
            setTextColor(getColor(R.color.dk_text_secondary))
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * density).toInt() }
        })
        return card
    }

    private fun openEditor(id: String?) {
        activity.startActivity(Intent(activity, NoteEditorActivity::class.java).apply {
            if (id != null) putExtra(NoteEditorActivity.EXTRA_NOTE_ID, id)
        })
    }

    private fun showNoteMenu(note: NotesStore.Note) {
        AlertDialog.Builder(activity)
            .setTitle(note.displayTitle())
            .setItems(arrayOf("Edit", "Rename", "Delete")) { _, which ->
                when (which) {
                    0 -> openEditor(note.id)
                    1 -> showRenameDialog(note)
                    2 -> confirmDelete(note)
                }
            }
            .show()
    }

    private fun showRenameDialog(note: NotesStore.Note) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(note.title)
            setSelection(text.length)
        }
        AlertDialog.Builder(activity)
            .setTitle("Rename note")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                // Re-fetch by id: the captured `note` may be stale (edited via the keyboard's
                // panel in multi-window) or deleted; using its body here would overwrite the
                // newer body or resurrect a deleted note.
                val current = NotesStore.getById(this, note.id)
                if (current == null) {
                    Toast.makeText(activity, "Note no longer exists", Toast.LENGTH_SHORT).show()
                } else {
                    NotesStore.update(this, note.id, input.text.toString(), current.body)
                }
                refresh()
            }
            .show()
    }

    private fun confirmDelete(note: NotesStore.Note) {
        AlertDialog.Builder(activity)
            .setTitle("Delete note?")
            .setMessage("\"${note.displayTitle()}\" will be permanently removed.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                NotesStore.delete(this, note.id)
                refresh()
            }
            .show()
    }
}
