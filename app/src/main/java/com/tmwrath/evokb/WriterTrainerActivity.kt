package com.tmwrath.evokb

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.handwriting.HandwritingPoint
import com.tmwrath.evokb.handwriting.HandwritingStore
import com.tmwrath.evokb.handwriting.HandwritingStroke
import kotlin.math.hypot

/**
 * Writer training lab: walks the alphabet (lowercase then uppercase) and saves
 * handwriting samples per character, mirroring the swipe-to-text Gesture Lab.
 */
class WriterTrainerActivity : AppCompatActivity() {

    private lateinit var pad: WriterTrainerPadView
    private lateinit var target: TextView
    private lateinit var progress: TextView
    private lateinit var status: TextView
    private lateinit var sampleBrowser: TextView
    private var currentChar: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBarPadding(android.R.id.content, applyTop = true, applyBottom = true)
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            setBackgroundColor(0xFF050505.toInt())
        }

        // 0. Back navigation
        root.addView(Button(this).apply {
            text = getString(R.string.btn_back)
            isAllCaps = false
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundResource(R.drawable.dk_button_secondary)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (8 * d).toInt() })

        // 1. Title at top
        root.addView(TextView(this).apply {
            text = "Writer Trainer"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
        })
        
        // 2. Description/intro text below title
        root.addView(TextView(this).apply {
            text = "Write each letter in the box the way you naturally write it. EvoKB learns your handwriting from these samples — letters are trained in pairs (Aa, Bb, Cc…). Or write any character and use \"Save as…\" to tell the trainer what it is."
            textSize = 13f
            setTextColor(0xFFB6B6B6.toInt())
            setPadding(0, (8 * d).toInt(), 0, (10 * d).toInt())
        })
        
        // 3. Status bar - 'Samples saved: X - Letters trained: Y/26'
        progress = TextView(this).apply { 
            textSize = 13f
            setTextColor(0xFFB6B6B6.toInt())
        }
        root.addView(progress)
        
        // 4. Large centered target character
        target = TextView(this).apply {
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, (12 * d).toInt(), 0, (8 * d).toInt())
        }
        root.addView(target)
        
        // 5. Writing canvas (WriterTrainerPadView)
        pad = WriterTrainerPadView(this)
        root.addView(pad, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (260 * d).toInt()).apply { topMargin = (12 * d).toInt() })
        
        // 7. Feedback message below canvas
        status = TextView(this).apply {
            text = "No writing captured yet."
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        }
        root.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() })
        
        // 7. Action buttons stacked vertically (matching Swipe Trainer style)
        root.addView(Button(this).apply {
            text = "Save Writing For Target Letter"
            applyLabButtonStyle(primary = true)
            setOnClickListener { saveSample() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Save Writing As Manual Letter"
            applyLabButtonStyle()
            setOnClickListener { saveSampleAs() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })

        root.addView(Button(this).apply {
            text = "Save Writing As Word"
            applyLabButtonStyle()
            setOnClickListener { saveWordSample() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Skip Letter"
            applyLabButtonStyle()
            setOnClickListener { skipChar() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        
        root.addView(Button(this).apply {
            // Opens the "Redo which letter?" picker (deletes one letter's samples so it can be
            // retrained) — it never reset the used-letter list, so don't label it that way.
            text = "Redo A Letter"
            applyLabButtonStyle()
            setOnClickListener { redoCurrentChar() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })

        // 8. Test Mode section
        root.addView(TextView(this).apply {
            text = "Test Mode"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, (18 * d).toInt(), 0, (4 * d).toInt())
        })
        
        root.addView(Button(this).apply {
            text = "Run Test Prediction"
            applyLabButtonStyle(primary = true)
            setOnClickListener { runTestPrediction() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })

        // 9. Sample Browser section
        root.addView(TextView(this).apply {
            text = "Sample Browser"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, (18 * d).toInt(), 0, (4 * d).toInt())
        })
        
        // Letter sample counts (matching Swipe Trainer format)
        sampleBrowser = TextView(this).apply {
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        root.addView(sampleBrowser)
        
        root.addView(Button(this).apply {
            text = "View / Delete Samples"
            applyLabButtonStyle()
            setOnClickListener { showSampleBrowserDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Reset All"
            applyLabButtonStyle()
            setOnClickListener { confirmResetAll() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })

        setContentView(ScrollView(this).apply { addView(root) })
        advanceToNextChar()
    }

    private fun Button.applyLabButtonStyle(primary: Boolean = false): Button {
        isAllCaps = false
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundResource(if (primary) R.drawable.dk_button_primary else R.drawable.dk_button_secondary)
        return this
    }

    private fun advanceToNextChar() {
        currentChar = HandwritingStore.nextCharNeedingSamples(this) ?: currentChar
        refreshUi()
    }

    private fun refreshUi() {
        val counts = HandwritingStore.sampleCountsByChar(this)
        val trained = HandwritingStore.TRAINING_CHARS.count { (counts[it] ?: 0) >= HandwritingStore.TARGET_SAMPLES_PER_CHAR }
        val total = HandwritingStore.TRAINING_CHARS.size
        val next = HandwritingStore.nextCharNeedingSamples(this)
        progress.text = "Samples saved: ${HandwritingStore.sampleCount(this)} - Letters trained: $trained/$total"
        
        // Update letter grid
        updateLetterGrid(counts)
        
        if (next == null) {
            target.text = "✓ All letters trained"
            target.textSize = 24f
            currentChar = null
            status.text = "All letters are trained. Use 'Reset Used Letters' to start again or 'Save as...' for manual training."
        } else {
            currentChar = next
            target.textSize = 30f
            val have = counts[next] ?: 0
            target.text = next
            status.text = "Sample ${have + 1} of ${HandwritingStore.TARGET_SAMPLES_PER_CHAR} for ${caseLabel(next)}"
        }
    }
    
    private fun updateSampleBrowser(counts: Map<String, Int>) {
        // Match Swipe Trainer's Sample Browser format: simple text list like "A: 3 samples"
        val trainingChars = HandwritingStore.TRAINING_CHARS
        val targetSamples = HandwritingStore.TARGET_SAMPLES_PER_CHAR
        
        val text = if (counts.isEmpty()) {
            "No saved samples yet."
        } else {
            // Format exactly like Swipe Trainer: "A: 3 samples"
            trainingChars.take(52).joinToString("\n") { char ->
                val count = counts[char] ?: 0
                "$char: $count sample${if (count != 1) "s" else ""}"
            }
        }
        sampleBrowser.text = text
    }
    
    private fun updateLetterGrid(counts: Map<String, Int>) {
        // Deprecated - now using updateSampleBrowser
        updateSampleBrowser(counts)
    }

    private fun caseLabel(char: String): String = when {
        char.firstOrNull()?.isUpperCase() == true -> "UPPERCASE \"$char\""
        char.firstOrNull()?.isLowerCase() == true -> "lowercase \"$char\""
        else -> "\"$char\""
    }

    private fun saveSample() {
        val char = currentChar
        if (char == null) {
            Toast.makeText(this, "All letters are trained — use 'Reset Used Letters' to retrain or 'Save as...' for manual training", Toast.LENGTH_SHORT).show()
            return
        }
        val strokes = pad.strokes()
        if (strokes.sumOf { it.size } < 4) {
            Toast.makeText(this, "Write the letter first", Toast.LENGTH_SHORT).show()
            return
        }
        if (HandwritingStore.saveSample(this, char, strokes)) {
            Toast.makeText(this, "Saved '$char'.", Toast.LENGTH_SHORT).show()
            pad.clear()
            status.text = "Saved. Next letter loaded."
            advanceToNextChar()
        } else {
            Toast.makeText(this, "Could not save sample", Toast.LENGTH_SHORT).show()
        }
    }

    /** Manual training: the user draws anything and names the character themselves. */
    private fun saveSampleAs() {
        val strokes = pad.strokes()
        if (strokes.sumOf { it.size } < 4) {
            Toast.makeText(this, "Write on the canvas first.", Toast.LENGTH_SHORT).show()
            return
        }
        val d = resources.displayMetrics.density
        val input = EditText(this).apply {
            hint = "Character to label this writing"
            filters = arrayOf(InputFilter.LengthFilter(1))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Save writing as character")
            .setMessage("Enter the character this writing was meant to be. This adds a labeled sample without changing the target character.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val char = input.text?.toString()?.trim().orEmpty().take(1)
                if (char.isBlank()) {
                    input.error = "Enter a character"
                    return@setOnClickListener
                }
                if (HandwritingStore.saveSample(this, char, strokes)) {
                    Toast.makeText(this, "Saved manual sample for '$char'.", Toast.LENGTH_SHORT).show()
                    pad.clear()
                    status.text = "Manual sample saved for '$char'. Target letter stayed the same."
                    refreshUi()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this, "Could not save manual sample.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }

    /**
     * Word training: the user writes a whole word and types what it is. The ink
     * is segmented into letters and each is stored as a labeled sample, so one
     * pass trains several letters in natural handwriting (with real letter
     * spacing and connecting motion) instead of isolated characters.
     */
    private fun saveWordSample() {
        val strokes = pad.strokes()
        if (strokes.sumOf { it.size } < 4) {
            Toast.makeText(this, "Write a word on the canvas first.", Toast.LENGTH_SHORT).show()
            return
        }
        val d = resources.displayMetrics.density
        val input = EditText(this).apply {
            hint = "The word you wrote"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Save writing as word")
            .setMessage("Type the word you wrote. Each letter is saved separately, so write with clear gaps between letters.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val word = input.text?.toString()?.trim().orEmpty()
                if (word.isBlank()) {
                    input.error = "Enter the word"
                    return@setOnClickListener
                }
                val result = HandwritingStore.saveWordSample(this, word, strokes)
                if (result.matched) {
                    Toast.makeText(this, "Saved ${result.saved} letters from \"$word\".", Toast.LENGTH_SHORT).show()
                    pad.clear()
                    status.text = "Saved ${result.saved} letters from \"$word\". Target letter stayed the same."
                    refreshUi()
                    dialog.dismiss()
                } else {
                    input.error = "Found ${result.glyphCount} letter shapes but \"$word\" has ${result.expected}. " +
                        "Rewrite with clearer spacing between letters."
                }
            }
        }
        dialog.show()
    }

    private fun skipChar() {
        val current = currentChar ?: return
        val order = HandwritingStore.TRAINING_CHARS
        val counts = HandwritingStore.sampleCountsByChar(this)
        val start = order.indexOf(current)
        val next = (1..order.size).map { order[(start + it) % order.size] }
            .firstOrNull { (counts[it] ?: 0) < HandwritingStore.TARGET_SAMPLES_PER_CHAR }
        currentChar = next ?: current
        pad.clear()
        status.text = "Skipped to next letter."
        refreshUiKeeping(currentChar)
    }

    private fun refreshUiKeeping(char: String?) {
        val counts = HandwritingStore.sampleCountsByChar(this)
        val trained = HandwritingStore.TRAINING_CHARS.count { (counts[it] ?: 0) >= HandwritingStore.TARGET_SAMPLES_PER_CHAR }
        progress.text = "Samples saved: ${HandwritingStore.sampleCount(this)} - Letters trained: $trained/${HandwritingStore.TRAINING_CHARS.size}"
        
        // Update letter grid
        updateLetterGrid(counts)
        
        if (char == null) {
            refreshUi()
            return
        }
        target.textSize = 30f
        target.text = char
        status.text = "Sample ${(counts[char] ?: 0) + 1} of ${HandwritingStore.TARGET_SAMPLES_PER_CHAR} for ${caseLabel(char)}"
    }

    private fun redoCurrentChar() {
        val items = HandwritingStore.TRAINING_CHARS.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Redo which letter?")
            .setItems(items) { _, which ->
                val char = items[which]
                HandwritingStore.deleteSamplesForChar(this, char)
                currentChar = char
                pad.clear()
                refreshUiKeeping(char)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmResetAll() {
        AlertDialog.Builder(this)
            .setTitle("Reset Writer training?")
            .setMessage("This deletes every saved handwriting sample.")
            .setPositiveButton("Reset") { _, _ ->
                HandwritingStore.resetSamples(this)
                pad.clear()
                advanceToNextChar()
                Toast.makeText(this, "Writer training reset", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runTestPrediction() {
        val strokes = pad.strokes()
        if (strokes.sumOf { it.size } < 4) {
            status.text = "Write on the canvas first to test prediction."
            return
        }
        // The same matcher the live keyboard uses. recognizeWord handles both a
        // single letter and multi-letter ink (it falls back to single-char).
        val predictions = HandwritingStore.recognizeWord(this, strokes, limit = 5)
        if (predictions.isEmpty()) {
            status.text = "No match found. Try writing more clearly or train a few samples first."
            return
        }
        status.text = buildString {
            append("Prediction: ")
            append(predictions.joinToString("  ") { "${it.text} (${it.confidence}%)" })
        }
    }

    private fun showSampleBrowserDialog() {
        val counts = HandwritingStore.sampleCountsByChar(this)
        if (counts.isEmpty()) {
            Toast.makeText(this, "No samples saved yet.", Toast.LENGTH_SHORT).show()
            return
        }
        
        val d = resources.displayMetrics.density
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        
        lateinit var dialog: AlertDialog
        HandwritingStore.TRAINING_CHARS.forEach { char ->
            val count = counts[char] ?: 0
            if (count > 0) {
                list.addView(sampleRow(char, count) { dialog.dismiss() })
            }
        }
        
        dialog = AlertDialog.Builder(this)
            .setTitle("Saved handwriting samples")
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton("Close", null)
            .show()
    }

    private fun sampleRow(char: String, count: Int, afterDelete: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6 * d).toInt(), 0, (8 * d).toInt())
            
            addView(TextView(context).apply {
                text = "$char: $count sample${if (count == 1) "" else "s"}"
                textSize = 13f
                setTextColor(0xFFEFF6FF.toInt())
            })
            
            addView(Button(context).apply {
                text = "Delete all $char samples"
                isAllCaps = false
                setOnClickListener {
                    HandwritingStore.deleteSamplesForChar(this@WriterTrainerActivity, char)
                    Toast.makeText(this@WriterTrainerActivity, "Deleted all $char samples.", Toast.LENGTH_SHORT).show()
                    refreshUi()
                    afterDelete()
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })
        }
    }

}

/** Simple ink pad used by the Writer trainer to capture multi-stroke samples. */
class WriterTrainerPadView(context: Context) : View(context) {

    private val strokes = mutableListOf<MutableList<HandwritingPoint>>()
    private var activeStroke: MutableList<HandwritingPoint>? = null
    private var startMs = 0L
    private val path = Path()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF101216.toInt() }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A2F38.toInt()
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7DD3FC.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5f * resources.displayMetrics.density
    }

    fun strokes(): List<HandwritingStroke> = strokes.map { it.toList() }

    fun clear() {
        strokes.clear()
        activeStroke = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(r, 14f * d, 14f * d, bgPaint)
        canvas.drawLine(14f * d, height / 2f, width - 14f * d, height / 2f, guidePaint)
        fun drawStroke(stroke: List<HandwritingPoint>) {
            if (stroke.size < 2) return
            path.rewind()
            path.moveTo(stroke[0].x, stroke[0].y)
            for (i in 1 until stroke.size) path.lineTo(stroke[i].x, stroke[i].y)
            canvas.drawPath(path, inkPaint)
        }
        strokes.forEach { drawStroke(it) }
        activeStroke?.let { drawStroke(it) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (strokes.isEmpty()) startMs = event.eventTime
                activeStroke = mutableListOf(HandwritingPoint(event.x, event.y, event.eventTime - startMs))
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val stroke = activeStroke ?: return true
                val last = stroke.last()
                if (hypot(event.x - last.x, event.y - last.y) >= 1.5f) {
                    stroke.add(HandwritingPoint(event.x, event.y, event.eventTime - startMs))
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                activeStroke?.let { if (it.size >= 2) strokes.add(it) }
                activeStroke = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
