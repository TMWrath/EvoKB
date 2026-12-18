package com.tmwrath.evokb

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.*

import org.json.JSONArray

internal object CalcHistory {
    private fun prefs(c: Context) = c.getSharedPreferences("calculator_history", Context.MODE_PRIVATE)
    fun rows(c: Context): List<String> {
        val array = JSONArray(prefs(c).getString("entries", "[]"))
        return List(array.length()) { array.getString(it) }
    }
    fun remove(c: Context, snapshot: List<String>, indexes: Set<Int>): Boolean {
        if (rows(c) != snapshot) return false
        prefs(c).edit().putString("entries", JSONArray(snapshot.filterIndexed { i, _ -> i !in indexes }).toString()).apply()
        return true
    }
    fun add(c: Context, expression: String, result: String) {
        val line = "$expression = $result"
        val old = rows(c)
        if (old.firstOrNull() != line) prefs(c).edit().putString("entries", JSONArray(listOf(line) + old.take(99)).toString()).apply()
    }
}

internal class ToolsPage(private val a: Activity, private val refreshNotes: () -> Unit, private val refreshClipboard: () -> Unit, private val refreshDictionary: () -> Unit, private val showingStars: () -> Boolean) {
    private val tabs: LinearLayout = a.findViewById(R.id.tools_tabs)
    private val body: LinearLayout = a.findViewById(R.id.tools_body)
    private val dict: View = a.findViewById(R.id.section_dictionary)
    private var selected = 0

    private var selecting = false
    private val checked = mutableSetOf<String>()
    private var history = emptyList<String>()
    fun endSelection() { selecting = false; checked.clear() }
    fun row(page: Int, key: String, content: View): View {
        if (!selecting || page != selected) return content
        fun disableActions(v: View) {
            v.isClickable = false; v.isLongClickable = false; v.isFocusable = false
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) disableActions(v.getChildAt(i))
        }
        disableActions(content)
        val box = CheckBox(a).apply {
            contentDescription = "Select item"; isChecked = key in checked
            setOnCheckedChangeListener { _, on -> if (on) checked.add(key) else checked.remove(key) }
        }
        return LinearLayout(a).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL; addView(box); addView(content,LinearLayout.LayoutParams(0,-2,1f)); setOnClickListener { box.toggle() }
        }
    }
    private fun keys(): List<String> = when(selected) {
        0 -> UserPhraseStore.getEntries(a).toList()
        1 -> com.tmwrath.evokb.data.NotesStore.load(a).map { it.id }
        2 -> com.tmwrath.evokb.data.ClipboardStore.load(a).filterNot { it.pinned }.map { it.id }
        else -> history.indices.map { it.toString() }
    }
    private fun confirmDelete() {
        val ids = checked.toSet(); val page = selected
        androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Delete ${ids.size} selected?").setMessage("This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete") { _, _ ->
            when(page) {
                0 -> ids.forEach { UserPhraseStore.removeEntry(a,it) }
                1 -> ids.forEach { com.tmwrath.evokb.data.NotesStore.delete(a,it) }
                2 -> ids.forEach { com.tmwrath.evokb.data.ClipboardStore.delete(a,it) }
                else -> if (!CalcHistory.remove(a,history,ids.map { it.toInt() }.toSet())) Toast.makeText(a,"History changed. Select again.",Toast.LENGTH_SHORT).show()
            }; endSelection(); show()
        }.show()
    }
    fun show() {
        a.findViewById<View>(R.id.tools_menu).setOnClickListener { anchor -> PopupMenu(a,anchor).apply {
            if (!selecting) menu.add("Select multiple").isEnabled = !(selected == 2 && showingStars())
            else {
                if (checked.isNotEmpty()) menu.add("Delete (${checked.size})")
                menu.add("Select all"); menu.add("Clear selection"); menu.add("Done")
            }
            setOnMenuItemClickListener { item ->
                when(item.title.toString()) {
                    "Select multiple" -> { history = CalcHistory.rows(a); selecting = true; this@ToolsPage.show() }
                    "Select all" -> { checked.addAll(keys()); this@ToolsPage.show() }
                    "Clear selection" -> { checked.clear(); this@ToolsPage.show() }
                    "Done" -> { endSelection(); this@ToolsPage.show() }
                    else -> confirmDelete()
                }; true
            }; show()
        } }
        if (selected == 0) refreshDictionary()
        tabs.removeAllViews(); body.removeAllViews()
        listOf("Dictionary", "Notes", "Clipboard", "Calculator History").forEachIndexed { i, label ->
            val active = i == selected
            val tab = TextView(a).apply {
                text = label; textSize = 13f; isSingleLine = true
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setBackgroundResource(if (active) R.drawable.dk_tab_selected else R.drawable.dk_tab_unselected)
                setTextColor(a.getColor(if (active) R.color.dk_text_primary else R.color.dk_text_secondary))
                isSelected = active; isFocusable = true
                setOnClickListener { endSelection(); selected = i; show() }
            }
            tabs.addView(tab, LinearLayout.LayoutParams(-2, -2).apply {
                if (i > 0) marginStart = (8 * a.resources.displayMetrics.density + .5f).toInt()
            })
        }
        dict.visibility = if (selected == 0) View.VISIBLE else View.GONE
        a.findViewById<View>(R.id.section_notes).visibility = if (selected == 1) View.VISIBLE else View.GONE
        if (selected == 1) refreshNotes()
        a.findViewById<View>(R.id.section_clipboard).visibility = if (selected == 2) View.VISIBLE else View.GONE
        if (selected == 2) refreshClipboard()
        if (selected == 3) {
            val rows = if (selecting) history else CalcHistory.rows(a)
            if (rows.isEmpty()) body.addView(TextView(a).apply { text = "No calculations yet." })
            rows.forEachIndexed { i, line -> body.addView(row(3,i.toString(),TextView(a).apply { text = line; textSize = 18f; setPadding(12,12,12,12) })) }
        }
    }
}
