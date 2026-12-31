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
import com.tmwrath.evokb.speech.AcousticProfile
import com.tmwrath.evokb.speech.AcousticTraining

class RhotacismTrainerActivity : AppCompatActivity() {

    private var training: AcousticTraining? = null
    private lateinit var acousticStatus: TextView
    private lateinit var progress: TextView
    private lateinit var target: TextView
    private lateinit var status: TextView
    private var currentPairIndex: Int = 0
    private val newPractice = listOf(
        "reading", "writing", "arithmetic", "Reading, writing and arithmetic.",
        "I'm reading a book.", "I'm writing a letter.", "Let's practice arithmetic.",
        "reading", "writing", "arithmetic"
    )
    private val prompts = newPractice + listOf("room", "worm", "room", "worm", "work", "walk", "work", "walk") +
        RhotacismTrainingStore.defaultPairs.flatMap { it.prompts }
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

    private lateinit var primary: Button
    private lateinit var secondary: Button
    private lateinit var more: Button
    private lateinit var options: LinearLayout
    private lateinit var editLabel: Button
    private lateinit var bar: android.widget.ProgressBar
    private val prefs by lazy { getSharedPreferences("trainer_screen", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (density * value).toInt()
        fun params(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(26))
        }
        fun label(parent: LinearLayout, value: String, size: Int, top: Int) = TextView(this).apply {
            text = value
            textSize = size.toFloat()
            gravity = Gravity.CENTER
            setTextColor(if (size >= 20) -1 else 0xFFBBC5D2.toInt())
            parent.addView(this, params(top))
        }
        fun action(parent: LinearLayout, title: String, solid: Boolean = false, click: () -> Unit) = Button(this).apply {
            text = title
            isAllCaps = false
            minHeight = dp(50)
            textSize = if (solid) 18f else 15f
            setTextColor(if (solid) 0xFF101924.toInt() else 0xFFBCD9FF.toInt())
            if (solid) {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(0xFFB1D5FF.toInt())
                }
            } else setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { click() }
            parent.addView(this, params(if (solid) 16 else 2))
        }
        action(root, "‹ Back") { finish() }.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        label(root, "R sound practice", 23, 4)
        progress = label(root, "", 14, 12)
        bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = prompts.size
            progressTintList = android.content.res.ColorStateList.valueOf(0xFFB1D5FF.toInt())
            root.addView(this, params(8))
        }
        status = label(root, "", 16, 34).apply { accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE }
        target = label(root, "", 36, 10).apply {
            setPadding(dp(12), dp(20), dp(12), dp(20))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xFF141A22.toInt())
            }
        }
        editLabel = action(root, "I said something else") {
            val input = EditText(this).apply { hint = "What did you say?"; setText(target.text); selectAll() }
            AlertDialog.Builder(this).setTitle("What did you say?").setView(input)
                .setPositiveButton("Use this") { _, _ ->
                    val phrase = input.text.toString().trim().take(240)
                    if (phrase.isNotEmpty()) target.text = phrase
                }.setNegativeButton("Cancel", null).show()
        }
        primary = action(root, "Record", true) {
            if (!isRecording && currentAudioFile != null) saveSample() else toggleRecording()
        }
        secondary = action(root, "Skip") {
            if (currentAudioFile == null) nextPrompt() else {
                currentAudioFile?.delete()
                currentAudioFile = null
                refreshUi()
                toggleRecording()
            }
        }
        acousticStatus = label(root, "", 14, 12)
        more = action(root, "More options") {
            val expand = options.visibility != android.view.View.VISIBLE
            options.visibility = if (expand) android.view.View.VISIBLE else android.view.View.GONE
            more.text = if (expand) "Fewer options" else "More options"
        }
        options = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
            root.addView(this, params(4))
        }
        label(options, "Recordings stay on this device. Practice uses up to 24 short recordings, favoring a mix of words and phrases.", 14, 8)
        action(options, "Saved recordings") { showSampleBrowserDialog() }
        action(options, "Update voice profile") { train() }
        action(options, "Start prompts over") { resetPrompts() }
        action(options, "Teach a correction") { showTeachCorrectionDialog() }
        action(options, "Saved corrections") { showCustomCorrectionsDialog() }
        action(options, "Test text corrections") { runTestPrediction() }
        action(options, "Remove voice profile") {
            AlertDialog.Builder(this).setTitle("Remove your voice profile?")
                .setMessage("Your recordings will stay here. You can update your profile again later.")
                .setPositiveButton("Remove") { _, _ -> AcousticProfile.clear(this); refreshUi() }
                .setNegativeButton("Cancel", null).show()
        }.setTextColor(0xFFFFB4AB.toInt())
        action(options, "Delete all recordings") { confirmResetAll() }.setTextColor(0xFFFFB4AB.toInt())
        setContentView(ScrollView(this).apply { setBackgroundColor(0xFF080A0D.toInt()); addView(root) })
        applySystemBarPadding(android.R.id.content, applyTop = true, applyBottom = true)
        // Introduce the new practice once, then resume the previous course position.
        if (!prefs.contains("practice_v2")) {
            val resume = prefs.getInt("prompt", 0).coerceIn(0, prompts.size - newPractice.size - 1)
            prefs.edit().putBoolean("practice_v2", true).putInt("resume", resume).putInt("prompt", 0).apply()
        }
        currentPairIndex = prefs.getInt("prompt", 0).coerceIn(prompts.indices)
        advanceToNextPrompt()
    }

    private fun advanceToNextPrompt() {
        if (currentPairIndex >= prompts.size) currentPairIndex = 0
        prefs.edit().putInt("prompt", currentPairIndex).apply()
        target.text = prompts[currentPairIndex]
        refreshUi()
    }

    private fun refreshUi() {
        val busy = training != null
        val review = !isRecording && currentAudioFile != null
        val idle = !busy && !isRecording && !review
        fun android.view.View.show(visible: Boolean) {
            visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        }
        progress.text = "Prompt ${currentPairIndex + 1} of ${prompts.size}"
        bar.progress = currentPairIndex + 1
        status.text = when {
            isRecording -> "Listening…"
            review -> "Is this what you said?"
            busy -> "Updating your voice profile…"
            else -> "Tap Record, then read this aloud"
        }
        primary.text = when {
            isRecording -> "Stop"
            review -> "Save & next"
            busy -> "Updating…"
            else -> "Record"
        }
        primary.isEnabled = !busy
        primary.alpha = if (busy) 0.55f else 1f
        secondary.show(!busy && !isRecording)
        secondary.text = if (review) "Try again" else "Skip"
        editLabel.show(review)
        more.show(idle)
        if (!idle) {
            options.show(false)
            more.text = "More options"
        }
        acousticStatus.show(idle)
        acousticStatus.text = when {
            AcousticProfile.count(this) > 0 -> "Your voice profile is ready."
            RhotacismTrainingStore.sampleCount(this) > 0 -> "Use More options to update your voice profile."
            else -> "Your recordings stay on this device."
        }
    }

    private fun train() {
        if (training != null || isRecording || currentAudioFile != null) return
        val job = AcousticTraining(this) { count ->
            training = null
            refreshUi()
            if (count == 0) acousticStatus.text = "Couldn’t update your profile. Try a short, clear recording."
        }
        training = job
        refreshUi()
        try { job.start() } catch (_: Exception) {
            job.close()
            training = null
            refreshUi()
            acousticStatus.text = "Couldn’t update your profile. Try again in More options."
        }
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
            refreshUi()
        } catch (e: Exception) {
            Log.e("RhotacismTrainer", "Failed to start recording", e)
            currentAudioFile?.delete()
            currentAudioFile = null
            refreshUi()
            status.text = "Couldn’t start recording. Try again."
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
            refreshUi()
        } else {
            currentAudioFile?.delete()
            currentAudioFile = null
            refreshUi()
            status.text = "Recording was too short — tap Record and try again."
        }
    }

    private fun saveSample() {
        if (isRecording || training != null) {
            Toast.makeText(this, "Finish recording or training first", Toast.LENGTH_SHORT).show()
            return
        }
        val finalTranscript = target.text.toString().trim()
        val audioFile = currentAudioFile
        if (audioFile == null || !audioFile.exists() || audioFile.length() == 0L) {
            Toast.makeText(this, "No audio recorded yet. Tap Record first.", Toast.LENGTH_LONG).show()
            return
        }

        try {
            RhotacismTrainingStore.saveSample(this, audioFile, finalTranscript)
            currentAudioFile = null
            nextPrompt()
            train()
        } catch (e: Exception) {
            Log.e("RhotacismTrainer", "Failed to save sample", e)
            Toast.makeText(this, "Failed to save: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun nextPrompt() {
        currentPairIndex++
        if (currentPairIndex == newPractice.size) {
            currentPairIndex += prefs.getInt("resume", 0)
            prefs.edit().remove("resume").apply()
        }
        advanceToNextPrompt()
    }

    private fun resetPrompts() {
        prefs.edit().remove("resume").apply()
        currentPairIndex = 0
        advanceToNextPrompt()
        Toast.makeText(this, "Prompt list reset", Toast.LENGTH_SHORT).show()
    }

    private fun runTestPrediction() {
        val input = EditText(this).apply {
            hint = "Type a misheard phrase to test..."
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
                        if (samples.size > 1) train()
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

    override fun onStop() {
        if (isRecording) stopRecording()
        super.onStop()
    }

    override fun onDestroy() {
        currentAudioFile?.delete()
        training?.close()
        super.onDestroy()
        // Clean up recorder if still active
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) { }
        mediaRecorder?.release()
        mediaRecorder = null
    }
}
