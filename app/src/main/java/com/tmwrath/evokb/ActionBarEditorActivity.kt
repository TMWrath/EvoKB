package com.tmwrath.evokb

import android.app.AlertDialog
import android.graphics.Color
import com.tmwrath.evokb.ui.DkUi
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.setPadding

class ActionBarEditorActivity : AppCompatActivity() {
    private lateinit var pagesContainer: LinearLayout
    private lateinit var pageSummary: TextView
    private var pages: MutableList<KeyboardPrefs.ActionBarPage> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pages = KeyboardPrefs.getActionBarPages(this).toMutableList()

        val density = resources.displayMetrics.density
        val scroll = ScrollView(this).apply {
            id = View.generateViewId()
            setBackgroundResource(R.drawable.dk_bg_modern)
            clipToPadding = false
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt())
        }
        scroll.addView(root)
        setContentView(scroll)
        applySystemBarPadding(scroll.id, applyTop = true, applyBottom = true)

        root.addView(Button(this).apply {
            text = getString(R.string.btn_back)
            isAllCaps = false
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundResource(R.drawable.dk_button_secondary)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (8 * density).toInt() })

        root.addView(TextView(this).apply {
            text = "Action Bar Editor"
            setTextColor(DkUi.TEXT_PRIMARY)
            textSize = 32f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (18 * density).toInt(), 0, 0)
            layoutParams = lp
        })
        root.addView(TextView(this).apply {
            text = "Build pages of quick buttons, move them around, and decide whether Clipboard shows a tiny preview of your latest copied text. Local-only, because obviously."
            setTextColor(DkUi.TEXT_SECONDARY)
            textSize = 14f
            setLineSpacing(0f, 1.3f)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (8 * density).toInt(), 0, 0)
            layoutParams = lp
        })

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * density).toInt())
            setBackgroundResource(R.drawable.dk_card_inner)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (18 * density).toInt(), 0, 0)
            layoutParams = lp
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply {
                    text = "Clipboard preview button"
                    setTextColor(DkUi.TEXT_PRIMARY)
                    textSize = 14f
                })
                addView(TextView(context).apply {
                    text = "Splits the Clipboard pill: tap the Clip side to open the clipboard, or tap the copied-text preview to paste it. Shortened if it gets chunky."
                    setTextColor(DkUi.TEXT_SECONDARY)
                    textSize = 11f
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(SwitchCompat(context).apply {
                isChecked = KeyboardPrefs.isActionBarClipboardPreviewEnabled(this@ActionBarEditorActivity)
                setOnCheckedChangeListener { _, checked ->
                    KeyboardPrefs.setActionBarClipboardPreviewEnabled(this@ActionBarEditorActivity, checked)
                }
            })
        })

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (14 * density).toInt(), 0, 0)
            layoutParams = lp
        }
        controls.addView(Button(this).apply {
            text = "+ Page"
            isAllCaps = false
            setOnClickListener {
                if (pages.size < KeyboardPrefs.MAX_ACTION_BAR_PAGES) {
                    pages.add(KeyboardPrefs.ActionBarPage(listOf(KeyboardPrefs.ActionBarButton(KeyboardPrefs.ACTION_CLIPBOARD))))
                    saveAndRender()
                }
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        controls.addView(Button(this).apply {
            text = "Reset"
            isAllCaps = false
            setOnClickListener {
                pages = KeyboardPrefs.DEFAULT_ACTION_BAR_PAGES.map { page ->
                    KeyboardPrefs.ActionBarPage(page.map { KeyboardPrefs.ActionBarButton(it) })
                }.toMutableList()
                saveAndRender()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(controls)

        pageSummary = TextView(this).apply {
            setTextColor(DkUi.TEXT_SECONDARY)
            textSize = 12f
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (10 * density).toInt(), 0, 0)
            layoutParams = lp
        }
        root.addView(pageSummary)

        pagesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (10 * density).toInt(), 0, 0)
            layoutParams = lp
        }
        root.addView(pagesContainer)
        renderPages()
    }

    override fun onResume() {
        super.onResume()
        pages = KeyboardPrefs.getActionBarPages(this).toMutableList()
        if (::pagesContainer.isInitialized) renderPages()
    }

    private fun renderPages() {
        val density = resources.displayMetrics.density
        pagesContainer.removeAllViews()
        pageSummary.text = "${pages.size} page${if (pages.size == 1) "" else "s"}. Put ‹ and › on a page if you want to switch pages from the keyboard."
        pages.forEachIndexed { pageIndex, page ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * density).toInt())
                setBackgroundResource(R.drawable.dk_card_inner)
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.setMargins(0, 0, 0, (12 * density).toInt())
                layoutParams = lp
            }
            val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            header.addView(TextView(this).apply {
                text = "Page ${pageIndex + 1}"
                setTextColor(DkUi.TEXT_PRIMARY)
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            header.addView(Button(this).apply {
                text = "+ Button"
                isAllCaps = false
                setOnClickListener { showAddButtonDialog(pageIndex) }
            })
            if (pages.size > 1) {
                header.addView(Button(this).apply {
                    text = "Delete"
                    isAllCaps = false
                    setOnClickListener {
                        pages.removeAt(pageIndex)
                        saveAndRender()
                    }
                })
            }
            card.addView(header)

            page.buttons.forEachIndexed { buttonIndex, button ->
                card.addView(actionRow(pageIndex, buttonIndex, button.action))
            }
            pagesContainer.addView(card)
        }
    }

    private fun actionRow(pageIndex: Int, buttonIndex: Int, action: String): View {
        val density = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * density).toInt())
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, (8 * density).toInt(), 0, 0)
            layoutParams = lp
            addView(TextView(context).apply {
                text = KeyboardPrefs.actionBarButtonName(action)
                setTextColor(DkUi.TEXT_PRIMARY)
                textSize = 14f
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(context).apply {
                text = "↑"
                isEnabled = buttonIndex > 0
                setOnClickListener { moveButton(pageIndex, buttonIndex, buttonIndex - 1) }
            })
            addView(Button(context).apply {
                text = "↓"
                isEnabled = buttonIndex < pages[pageIndex].buttons.lastIndex
                setOnClickListener { moveButton(pageIndex, buttonIndex, buttonIndex + 1) }
            })
            addView(Button(context).apply {
                text = "×"
                setOnClickListener { removeButton(pageIndex, buttonIndex) }
            })
        }
    }

    private fun showAddButtonDialog(pageIndex: Int) {
        val labels = KeyboardPrefs.AVAILABLE_ACTION_BAR_BUTTONS.map { KeyboardPrefs.actionBarButtonName(it) }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add action button")
            .setItems(labels) { _, which ->
                val current = pages[pageIndex].buttons.toMutableList()
                if (current.size < KeyboardPrefs.MAX_ACTION_BAR_BUTTONS_PER_PAGE) {
                    current.add(KeyboardPrefs.ActionBarButton(KeyboardPrefs.AVAILABLE_ACTION_BAR_BUTTONS[which]))
                    pages[pageIndex] = KeyboardPrefs.ActionBarPage(current)
                    saveAndRender()
                }
            }
            .show()
    }

    private fun moveButton(pageIndex: Int, from: Int, to: Int) {
        val current = pages[pageIndex].buttons.toMutableList()
        if (from !in current.indices || to !in current.indices) return
        val item = current.removeAt(from)
        current.add(to, item)
        pages[pageIndex] = KeyboardPrefs.ActionBarPage(current)
        saveAndRender()
    }

    private fun removeButton(pageIndex: Int, buttonIndex: Int) {
        val current = pages[pageIndex].buttons.toMutableList()
        if (current.size <= 1) return
        current.removeAt(buttonIndex)
        pages[pageIndex] = KeyboardPrefs.ActionBarPage(current)
        saveAndRender()
    }

    private fun saveAndRender() {
        KeyboardPrefs.setActionBarPages(this, pages)
        pages = KeyboardPrefs.getActionBarPages(this).toMutableList()
        renderPages()
    }
}
