package com.tmwrath.evokb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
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
import androidx.core.content.ContextCompat
import com.tmwrath.evokb.speech.RhotacismCorrections
import com.tmwrath.evokb.speech.RhotacismTrainingStore
import com.tmwrath.evokb.speech.SpeechPostProcessor
import java.io.File

class RhotacismTrainerActivity : AppCompatActivity() {
    
    private lateinit var progress: TextView
    private lateinit var target: TextView
    private lateinit var status: TextView
    private lateinit var transcriptEdit: EditText
    private lateinit var sampleBrowser: TextView
    private var currentPairIndex: Int = 0
    private var isRecording: Boolean = false
    private var mediaRecorder: MediaRecorder? = null
    private var currentAudioFile: File? = null
    
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            startRecording()
        } else {
            Toast.makeText(this, "Microphone permission required to record samples", Toast.LENGTH_LONG).show()
            status.text = "Permission denied."
        }
    }
    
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
            text = "Rhotacism Trainer"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
        })
        
        // 2. Description/intro text
        root.addView(TextView(this).apply {
            text = "Train the AI to recognize your pronunciation of difficult word pairs. Record yourself saying each prompt, then save the sample with your transcript."
            textSize = 13f
            setTextColor(0xFFB6B6B6.toInt())
            setPadding(0, (8 * d).toInt(), 0, (10 * d).toInt())
        })
        
        // 3. Status bar
        progress = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFB6B6B6.toInt())
        }
        root.addView(progress)
        
        // 4. Target prompt display
        target = TextView(this).apply {
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, (12 * d).toInt(), 0, (8 * d).toInt())
        }
        root.addView(target)
        
        // 5. Transcript input
        transcriptEdit = EditText(this).apply {
            hint = "Type what you said..."
            textSize = 16f
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        }
        root.addView(transcriptEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() })
        
        // 6. Feedback message
        status = TextView(this).apply {
            text = "No recording yet."
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFEFF6FF.toInt())
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        }
        root.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() })
        
        // 7. Action buttons
        root.addView(Button(this).apply {
            text = "Record Sample"
            applyLabButtonStyle(primary = true)
            setOnClickListener { toggleRecording() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Save Sample"
            applyLabButtonStyle()
            setOnClickListener { saveSample() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Skip Prompt"
            applyLabButtonStyle()
            setOnClickListener { nextPrompt() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        
        root.addView(Button(this).apply {
            text = "Reset Used Prompts"
            applyLabButtonStyle()
            setOnClickListener { resetPrompts() }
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

        root.addView(Button(this).apply {
            text = "Teach Correction"
            applyLabButtonStyle()
            setOnClickListener { showTeachCorrectionDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })

        root.addView(Button(this).apply {
            text = "View Custom Corrections"
            applyLabButtonStyle()
            setOnClickListener { showCustomCorrectionsDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        
        // 9. Sample Browser section
        root.addView(TextView(this).apply {
            text = "Sample Browser"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, (18 * d).toInt(), 0, (4 * d).toInt())
        })
        
        // Sample counts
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
        advanceToNextPrompt()
    }
    
    private fun Button.applyLabButtonStyle(primary: Boolean = false): Button {
        isAllCaps = false
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundResource(if (primary) R.drawable.dk_button_primary else R.drawable.dk_button_secondary)
        return this
    }
    
    private fun advanceToNextPrompt() {
        val pairs = RhotacismTrainingStore.defaultPairs
        if (currentPairIndex >= pairs.size) currentPairIndex = 0
        val pair = pairs[currentPairIndex]
        target.text = pair.prompts.firstOrNull() ?: "No prompt"
        refreshUi()
    }
    
    private fun refreshUi() {
        val count = RhotacismTrainingStore.sampleCount(this)
        val pairs = RhotacismTrainingStore.defaultPairs
        val custom = RhotacismCorrections.count(this)
        progress.text = "Samples saved: $count - Prompts used: $currentPairIndex/${pairs.size} - Live corrections: $custom"
        
        // Update sample browser (matching Swipe Trainer format)
        val text = if (count == 0) {
            "No saved samples yet."
        } else {
            "Total samples: $count"
        }
        sampleBrowser.text = text
    }
    
    private fun toggleRecording() {
        if (isRecording) {
            stopRecording()
        } else {
            // Check for permission
            when {
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) 
                    == PackageManager.PERMISSION_GRANTED -> {
                    startRecording()
                }
                else -> {
                    requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }
    
    private fun startRecording() {
        if (isRecording) return
        
        currentAudioFile = RhotacismTrainingStore.newSampleFile(this)
        
        try {
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            
            mediaRecorder?.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(currentAudioFile?.absolutePath)
                prepare()
                start()
            }
            
            isRecording = true
            status.text = "Recording... Tap Record again to stop."
            Log.d("RhotacismTrainer", "Started recording to ${currentAudioFile?.absolutePath}")
        } catch (e: Exception) {
            Log.e("RhotacismTrainer", "Failed to start recording", e)
            status.text = "Recording failed: ${e.message}"
            Toast.makeText(this, "Failed to start recording", Toast.LENGTH_LONG).show()
            mediaRecorder?.release()
            mediaRecorder = null
        }
    }
    
    private fun stopRecording() {
        if (!isRecording) return

        // MediaRecorder.stop() throws on sub-second/empty recordings and leaves a 0-length file
        // behind. Don't tell the user that saved — clean up and ask them to try again.
        val stopped = try {
            mediaRecorder?.stop()
            Log.d("RhotacismTrainer", "Stopped recording")
            true
        } catch (e: Exception) {
            Log.e("RhotacismTrainer", "Error stopping recording", e)
            false
        }

        mediaRecorder?.release()
        mediaRecorder = null
        isRecording = false
        if (stopped && currentAudioFile?.takeIf { it.exists() && it.length() > 0L } != null) {
            status.text = "Recording saved. Type what you said (or edit), then Save Sample."
        } else {
            currentAudioFile?.delete()
            currentAudioFile = null
            status.text = "Recording was too short — tap Record and try again."
        }
    }
    
    private fun saveSample() {
        val transcript = transcriptEdit.text.toString().trim()
        
        // If no transcript and we have a current audio file, use the target prompt as default
        val finalTranscript = if (transcript.isBlank()) {
            val pairs = RhotacismTrainingStore.defaultPairs
            val pair = pairs.getOrNull(currentPairIndex)
            pair?.prompts?.firstOrNull()
        } else {
            transcript
        }
        
        if (finalTranscript.isNullOrBlank()) {
            Toast.makeText(this, "Please type what you said first", Toast.LENGTH_SHORT).show()
            return
        }
        
        val audioFile = currentAudioFile
        if (audioFile == null || !audioFile.exists() || audioFile.length() == 0L) {
            Toast.makeText(this, "No audio recorded yet. Tap Record first.", Toast.LENGTH_LONG).show()
            return
        }
        
        try {
            val count = RhotacismTrainingStore.saveSample(this, audioFile, finalTranscript)
            Toast.makeText(this, "Sample #$count saved: \"$finalTranscript\"", Toast.LENGTH_SHORT).show()
            // Transcript content stays out of logcat: CrashReporter.collectLogcat() bundles this
            // process's logcat into shareable crash-report emails, so logging what the user spoke
            // would leak training phrases into those reports.
            Log.d("RhotacismTrainer", "Saved sample #$count (${finalTranscript.length} chars)")
            
            // Clear for next sample
            currentAudioFile = null
            transcriptEdit.text?.clear()
            nextPrompt()
            refreshUi()
        } catch (e: Exception) {
            Log.e("RhotacismTrainer", "Failed to save sample", e)
            Toast.makeText(this, "Failed to save: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun nextPrompt() {
        currentPairIndex++
        advanceToNextPrompt()
    }
    
    private fun resetPrompts() {
        currentPairIndex = 0
        advanceToNextPrompt()
        Toast.makeText(this, "Prompt list reset", Toast.LENGTH_SHORT).show()
    }
    
    private fun runTestPrediction() {
        val input = EditText(this).apply {
            hint = "Type a misheard phrase to test..."
            setText(transcriptEdit.text?.toString().orEmpty())
        }
        AlertDialog.Builder(this)
            .setTitle("Test Prediction")
            .setMessage("Enter text as it might be misheard. The same correction engine used by the keyboard will run on it.")
            .setView(input)
            .setPositiveButton("Run") { _, _ ->
                val raw = input.text.toString().trim()
                if (raw.isBlank()) {
                    Toast.makeText(this, "Type something to test", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val corrected = SpeechPostProcessor.process(this, raw)
                val changed = corrected != raw
                AlertDialog.Builder(this)
                    .setTitle(if (changed) "Corrected" else "No change")
                    .setMessage("Heard:\n$raw\n\nResult:\n$corrected")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTeachCorrectionDialog() {
        val d = resources.displayMetrics.density
        val heardEdit = EditText(this).apply { hint = "Misheard word (e.g. willy)" }
        val intendedEdit = EditText(this).apply { hint = "Should be (e.g. really)" }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
            addView(heardEdit)
            addView(intendedEdit)
        }
        AlertDialog.Builder(this)
            .setTitle("Teach Correction")
            .setMessage("This applies to the keyboard immediately — single word in, single word out.")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                try {
                    val total = RhotacismCorrections.add(
                        this,
                        heardEdit.text.toString(),
                        intendedEdit.text.toString()
                    )
                    Toast.makeText(this, "Saved. $total custom corrections active.", Toast.LENGTH_SHORT).show()
                    refreshUi()
                } catch (e: Exception) {
                    Toast.makeText(this, e.message ?: "Could not save", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCustomCorrectionsDialog() {
        val corrections = RhotacismCorrections.all(this).toList()
        if (corrections.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Custom Corrections")
                .setMessage("None yet. Use \"Teach Correction\" to add one.")
                .setNegativeButton("Close", null)
                .show()
            return
        }
        val items = corrections.map { (heard, intended) -> "$heard → $intended" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Custom Corrections (${corrections.size})")
            .setItems(items) { _, which ->
                val (heard, intended) = corrections[which]
                AlertDialog.Builder(this)
                    .setTitle("$heard → $intended")
                    .setPositiveButton("Delete") { _, _ ->
                        RhotacismCorrections.remove(this, heard)
                        refreshUi()
                        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Back") { _, _ -> showCustomCorrectionsDialog() }
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }
    
    private fun showSampleBrowserDialog() {
        val samples = RhotacismTrainingStore.getAllSamples(this)
        if (samples.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Samples")
                .setMessage("No saved samples yet.")
                .setNegativeButton("Close", null)
                .show()
            return
        }
        
        val items = samples.mapIndexed { index, sample ->
            "#${index + 1}: ${sample.transcript.take(50)}${if (sample.transcript.length > 50) "..." else ""}"
        }.toTypedArray()
        
        AlertDialog.Builder(this)
            .setTitle("Samples (${samples.size} total)")
            .setItems(items) { _, which ->
                val sample = samples[which]
                AlertDialog.Builder(this)
                    .setTitle("Sample #${which + 1}")
                    .setMessage("Transcript: ${sample.transcript}\n\nFile: ${sample.audioFile}\nCreated: ${sample.createdAt}")
                    .setPositiveButton("Delete") { _, _ ->
                        RhotacismTrainingStore.deleteSample(this, which)
                        refreshUi()
                        Toast.makeText(this, "Sample deleted", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Close") { dialog, _ ->
                        // Show list again after this closes
                        showSampleBrowserDialog()
                    }
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }
    
    private fun confirmResetAll() {
        AlertDialog.Builder(this)
            .setTitle("Reset all samples?")
            .setMessage("This will delete all recorded audio and transcripts.")
            .setPositiveButton("Reset") { _, _ ->
                RhotacismTrainingStore.clearSamples(this)
                refreshUi()
                Toast.makeText(this, "All samples cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Clean up recorder if still active
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) { }
        mediaRecorder?.release()
        mediaRecorder = null
    }
}