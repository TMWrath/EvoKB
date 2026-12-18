package com.tmwrath.evokb

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContextWrapper
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.data.ClipboardStore
import com.tmwrath.evokb.data.NotesStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Binds the Clipboard settings section: a management list of captured clips with
 * copy / pin / unpin / delete. Shares [ClipboardStore] with the in-keyboard clipboard
 * panel, so pins and deletes made here show up on the keyboard and vice versa.
 * Pure management — clips are captured automatically, so there is no create button
 * and no text editing. The list re-renders on [refresh] (tab select / onResume).
 */
class ClipboardSettingsController(
    private val activity: AppCompatActivity
) : ContextWrapper(activity) {

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)

    private val density get() = resources.displayMetrics.density

    private val stamp = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())

    private var starred = false
    fun showingStars() = starred

    fun bind() {
        val groups = findViewById<LinearLayout>(R.id.clip_groups)
        listOf("Unstarred", "Starred").forEachIndexed { index, label ->
            groups.addView(TextView(activity).apply {
                text = label; textSize = 13f; setTypeface(typeface, Typeface.BOLD); isFocusable = true
                setOnClickListener { (activity as MainActivity).toolsPage.endSelection(); starred = index == 1; refresh() }
            }, LinearLayout.LayoutParams(-2,-2).apply { if (index > 0) marginStart = (8 * density).toInt() })
        }
        refresh()
    }

    fun refresh() {
        val list = findViewById<LinearLayout>(R.id.clipboard_list)
        list.removeAllViews()
        val groups = findViewById<LinearLayout>(R.id.clip_groups)
        for (i in 0 until groups.childCount) (groups.getChildAt(i) as TextView).apply {
            isSelected = (i == 1) == starred
            setBackgroundResource(if (isSelected) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
            setTextColor(getColor(if (isSelected) R.color.dk_text_primary else R.color.dk_text_secondary))
        }
        val clips = ClipboardStore.load(this).filter { it.pinned == starred }
        findViewById<TextView>(R.id.tv_clipboard_empty).text = if (starred) "No starred clips yet." else "No unstarred clips yet."
        findViewById<TextView>(R.id.tv_clipboard_empty).visibility =
            if (clips.isEmpty()) View.VISIBLE else View.GONE
        clips.forEach { clip -> list.addView((activity as MainActivity).toolsPage.row(2, clip.id, buildCard(clip))) }
    }

    private fun buildCard(clip: ClipboardStore.ClipItem): View {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.dk_card_inner)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
            isClickable = true
            setOnClickListener { copyToClipboard(clip) }
            setOnLongClickListener { showClipMenu(clip); true }
        }
        card.addView(TextView(activity).apply {
            text = clip.text
            setTextColor(getColor(R.color.dk_text_primary))
            textSize = 14f
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        card.addView(TextView(activity).apply {
            text = if (clip.pinned) "★ Starred · ${stamp.format(Date(clip.lastUsed))}"
            else stamp.format(Date(clip.lastUsed))
            setTextColor(getColor(R.color.dk_text_secondary))
            textSize = 11f
            if (clip.pinned) setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * density).toInt() }
        })
        return card
    }

    private fun copyToClipboard(clip: ClipboardStore.ClipItem) {
        val manager = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("EvoKB clip", clip.text))
        ClipboardStore.markUsed(this, clip.id)
        // Android 13+ shows its own system copy overlay; avoid a duplicate toast there.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(activity, "Copied — ready to paste", Toast.LENGTH_SHORT).show()
        }
        refresh()
    }

    /**
     * Long-press menu. Delete is omitted for pinned clips because [ClipboardStore.delete]
     * refuses to remove them — showing a dead item would just look broken.
     */
    private fun showClipMenu(clip: ClipboardStore.ClipItem) {
        val actions = buildList<Pair<String, () -> Unit>> {
            add("Copy" to { copyToClipboard(clip) })
            add((if (clip.pinned) "Unstar" else "Star") to {
                ClipboardStore.togglePinned(this@ClipboardSettingsController, clip.id)
                refresh()
            })
            add("Convert to note" to { confirmConvertToNote(clip) })
            if (!clip.pinned) add("Delete" to { confirmDelete(clip) })
        }
        AlertDialog.Builder(activity)
            .setTitle(menuTitle(clip))
            .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
                actions.getOrNull(which)?.second?.invoke()
            }
            .show()
    }

    /**
     * Conversion is one-way and silent otherwise, so confirm first — the same shape as
     * [confirmDelete]. Cancel does nothing; the clip is kept either way.
     */
    private fun confirmConvertToNote(clip: ClipboardStore.ClipItem) {
        AlertDialog.Builder(activity)
            .setTitle("Add to notes?")
            .setMessage("\"${menuTitle(clip)}\" will be saved as a new note. The clip stays in your clipboard.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add to notes") { _, _ -> convertToNote(clip) }
            .show()
    }

    /**
     * Saves the clip's text as a new note, matching the keyboard panel's long-press
     * conversion (`DriftKeyIME.onClipboardItemSaveAsNote`): body-only note, clip kept.
     */
    private fun convertToNote(clip: ClipboardStore.ClipItem) {
        NotesStore.add(this, title = "", body = clip.text)
        Toast.makeText(activity, "Saved to Notes", Toast.LENGTH_SHORT).show()
    }

    private fun confirmDelete(clip: ClipboardStore.ClipItem) {
        AlertDialog.Builder(activity)
            .setTitle("Delete clip?")
            .setMessage("\"${menuTitle(clip)}\" will be permanently removed.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                ClipboardStore.delete(this, clip.id)
                refresh()
            }
            .show()
    }

    private fun menuTitle(clip: ClipboardStore.ClipItem): String =
        if (clip.text.length <= 40) clip.text else clip.text.take(40) + "…"
}
