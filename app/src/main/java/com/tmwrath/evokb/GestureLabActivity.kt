package com.tmwrath.evokb

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.gesture.GestureLabView
import com.tmwrath.evokb.gesture.GestureTrainingCapture
import com.tmwrath.evokb.gesture.GestureTrainingRecord
import com.tmwrath.evokb.gesture.GestureTrainingStore

class GestureLabActivity : AppCompatActivity() {
    private var lastCapture: GestureTrainingCapture? = null
    private var currentWord: String? = null
    private lateinit var target: TextView
    private lateinit var summary: TextView
    private lateinit var count: TextView
    private lateinit var sampleBrowser: TextView
    private lateinit var predictionSummary: TextView
    private lateinit var lab: GestureLabView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBarPadding(android.R.id.content, applyTop = true, applyBottom = true)
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16*d).toInt(), (16*d).toInt(), (16*d).toInt(), (16*d).toInt())
            setBackgroundColor(0xFF050505.toInt())
        }
        root.addView(Button(this).apply {
            text = getString(R.string.btn_back)
            isAllCaps = false
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundResource(R.drawable.dk_button_secondary)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (8 * d).toInt() })
        root.addView(TextView(this).apply {
            text = getString(R.string.gesture_lab_title)
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.gesture_lab_intro)
            textSize = 13f
            setTextColor(0xFFB6B6B6.toInt())
            setPadding(0, (8*d).toInt(), 0, (10*d).toInt())
        })
        count = TextView(this).apply { textSize = 13f; setTextColor(0xFFB6B6B6.toInt()) }
        root.addView(count)
        target = TextView(this).apply {
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, (12*d).toInt(), 0, (8*d).toInt())
        }
        root.addView(target)
        lab = GestureLabView(this).apply {
            onCapture = { capture ->
                lastCapture = capture
                summary.text = GestureTrainingStore.summarize(capture)
                predictionSummary.text = "Swipe captured. Tap Run Test Prediction to rank saved samples."
            }
        }
        root.addView(lab, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (260*d).toInt()).apply { topMargin = (12*d).toInt() })
        summary = TextView(this).apply {
            text = "No gesture captured yet."
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12*d).toInt(), (12*d).toInt(), (12*d).toInt(), (12*d).toInt())
        }
        root.addView(summary, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12*d).toInt() })
        root.addView(Button(this).apply {
            text = "Save Swipe For Target Word"
            applyLabButtonStyle(primary = true)
            setOnClickListener { saveSample() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12*d).toInt() })
        root.addView(Button(this).apply {
            text = "Save Swipe As Manual Word"
            applyLabButtonStyle()
            setOnClickListener { saveManualSample() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8*d).toInt() })
        root.addView(Button(this).apply {
            text = "Skip Word"
            applyLabButtonStyle()
            setOnClickListener { nextWord() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8*d).toInt() })
        root.addView(Button(this).apply {
            text = "Reset Used Words"
            applyLabButtonStyle()
            setOnClickListener {
                GestureTrainingStore.resetUsedWords(this@GestureLabActivity)
                Toast.makeText(this@GestureLabActivity, "Word list reset.", Toast.LENGTH_SHORT).show()
                nextWord()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8*d).toInt() })

        root.addView(TextView(this).apply {
            text = "Test Mode"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, (18*d).toInt(), 0, (4*d).toInt())
        })
        predictionSummary = TextView(this).apply {
            text = "Swipe on the canvas, then run prediction. Candidates come only from saved lab samples."
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12*d).toInt(), (8*d).toInt(), (12*d).toInt(), (8*d).toInt())
        }
        root.addView(predictionSummary)
        root.addView(Button(this).apply {
            text = "Run Test Prediction"
            applyLabButtonStyle(primary = true)
            setOnClickListener { runTestPrediction() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4*d).toInt() })

        root.addView(TextView(this).apply {
            text = "Sample Browser"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, (18*d).toInt(), 0, (4*d).toInt())
        })
        sampleBrowser = TextView(this).apply {
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12*d).toInt(), (8*d).toInt(), (12*d).toInt(), (8*d).toInt())
        }
        root.addView(sampleBrowser)
        root.addView(Button(this).apply {
            text = "View / Delete Samples"
            applyLabButtonStyle()
            setOnClickListener { showSampleBrowserDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4*d).toInt() })
        root.addView(Button(this).apply {
            text = "Reset All Samples"
            applyLabButtonStyle()
            setOnClickListener { confirmResetSamples() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8*d).toInt() })
        root.addView(TextView(this).apply {
            text = GestureTrainingStore.samplesPath(this@GestureLabActivity)
            textSize = 11f
            setTextColor(0xFF8F8F8F.toInt())
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8*d).toInt() })
        setContentView(ScrollView(this).apply { addView(root) })
        nextWord()
        refreshSamples()
    }

    private fun Button.applyLabButtonStyle(primary: Boolean = false): Button {
        isAllCaps = false
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundResource(if (primary) R.drawable.dk_button_primary else R.drawable.dk_button_secondary)
        return this
    }

    private fun saveSample() {
        val capture = lastCapture
        val word = currentWord
        when {
            word == null -> Toast.makeText(this, "No target word available.", Toast.LENGTH_SHORT).show()
            capture == null -> Toast.makeText(this, "Swipe the target word first.", Toast.LENGTH_SHORT).show()
            GestureTrainingStore.saveSample(this, capture, word) -> {
                Toast.makeText(this, "Saved '$word'.", Toast.LENGTH_SHORT).show()
                lastCapture = null
                summary.text = "Saved. Next word loaded."
                predictionSummary.text = "Saved sample. Swipe another word to test."
                nextWord()
                refreshSamples()
            }
            else -> Toast.makeText(this, "Could not save sample.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveManualSample() {
        val capture = lastCapture
        if (capture == null) {
            Toast.makeText(this, "Swipe a word on the canvas first.", Toast.LENGTH_SHORT).show()
            return
        }
        val d = resources.displayMetrics.density
        val input = EditText(this).apply {
            hint = "Word to label this swipe"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            setPadding((12*d).toInt(), (8*d).toInt(), (12*d).toInt(), (8*d).toInt())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Save swipe as word")
            .setMessage("Enter the word this swipe was meant to be. This adds a labeled sample without marking the target word as used.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val word = input.text.toString().trim().lowercase().filter { ch -> ch in 'a'..'z' }
                if (word.isBlank()) {
                    input.error = "Enter letters only"
                    return@setOnClickListener
                }
                if (GestureTrainingStore.saveSample(this, capture, word, markUsed = false)) {
                    Toast.makeText(this, "Saved manual sample for '$word'.", Toast.LENGTH_SHORT).show()
                    lastCapture = null
                    summary.text = "Manual sample saved for '$word'. Target word stayed the same."
                    predictionSummary.text = "Saved manual sample. Swipe another word to test."
                    refreshSamples()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this, "Could not save manual sample.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }

    private fun nextWord() {
        currentWord = GestureTrainingStore.nextWord(this)
        lab.targetWord = currentWord
        lastCapture = null
        target.text = currentWord ?: "DONE"
        if (currentWord == null) summary.text = "You finished the word list. Reset used words to start again."
        refreshCount()
    }

    private fun refreshCount() {
        count.text = "Samples saved: ${GestureTrainingStore.sampleCount(this)} · Words used: ${GestureTrainingStore.usedWordCount(this)}/${GestureTrainingStore.trainingWordCount(this)}"
    }

    private fun refreshSamples() {
        Thread {
            val counts = GestureTrainingStore.sampleCountsByWord(this)
            val text = if (counts.isEmpty()) {
                "No saved samples yet."
            } else {
                val shown = counts.entries.take(250).joinToString("\n") { (word, count) -> "$word: $count sample${if (count == 1) "" else "s"}" }
                val remaining = counts.size - 250
                if (remaining > 0) "$shown\n… $remaining more words" else shown
            }
            runOnUiThread {
                sampleBrowser.text = text
                refreshCount()
            }
        }.start()
    }

    private fun runTestPrediction() {
        val capture = lastCapture
        if (capture == null) {
            predictionSummary.text = "Swipe on the canvas first."
            return
        }
        val predictions = GestureTrainingStore.predictFromCapture(this, capture)
        predictionSummary.text = if (predictions.isEmpty()) {
            "No saved samples to compare against yet. Save training swipes first."
        } else {
            predictions.joinToString("\n") { p ->
                "${p.word.padEnd(10)} ${p.confidence}%  score=${"%.3f".format(p.score)}  n=${p.sampleCount}"
            }
        }
    }

    private fun showSampleBrowserDialog() {
        val records = GestureTrainingStore.sampleRecords(this)
        if (records.isEmpty()) {
            Toast.makeText(this, "No samples saved yet.", Toast.LENGTH_SHORT).show()
            return
        }
        val d = resources.displayMetrics.density
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12*d).toInt(), (8*d).toInt(), (12*d).toInt(), (8*d).toInt())
        }
        lateinit var dialog: AlertDialog
        records.asReversed().forEach { record ->
            list.addView(sampleRow(record) { dialog.dismiss() })
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("Saved gesture samples")
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton("Close", null)
            .show()
    }

    private fun sampleRow(record: GestureTrainingRecord, afterDelete: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6*d).toInt(), 0, (8*d).toInt())
            addView(TextView(context).apply {
                text = "#${record.index + 1} ${record.word} · ${record.pointCount} pts · ${record.durationMs}ms · raw=${record.rawLetters.ifBlank { "none" }}"
                textSize = 13f
                setTextColor(0xFFEFF6FF.toInt())
            })
            addView(Button(context).apply {
                text = "Delete this sample"
                isAllCaps = false
                setOnClickListener {
                    if (GestureTrainingStore.deleteSample(this@GestureLabActivity, record.index)) {
                        Toast.makeText(this@GestureLabActivity, "Deleted ${record.word} sample.", Toast.LENGTH_SHORT).show()
                        refreshSamples()
                        afterDelete()
                    } else {
                        Toast.makeText(this@GestureLabActivity, "Could not delete sample.", Toast.LENGTH_SHORT).show()
                    }
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4*d).toInt() })
        }
    }

    private fun confirmResetSamples() {
        AlertDialog.Builder(this)
            .setTitle("Reset all gesture samples?")
            .setMessage("This deletes saved lab samples. It does not touch the live keyboard.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset") { _, _ ->
                if (GestureTrainingStore.resetSamples(this)) {
                    Toast.makeText(this, "Gesture samples reset.", Toast.LENGTH_SHORT).show()
                    refreshSamples()
                } else {
                    Toast.makeText(this, "Could not reset samples.", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}
