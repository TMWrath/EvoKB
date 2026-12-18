package com.tmwrath.evokb

import android.content.ContextWrapper
import android.net.Uri
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.tmwrath.evokb.gesture.GestureTrainingStore
import com.tmwrath.evokb.handwriting.HandwritingStore
import com.tmwrath.evokb.speech.RhotacismTrainingStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Owns the Config-section import/export controls that were split out of the
 * trainers and the combined config: layout-only, theme-only, and the three
 * trainer sample sets (gesture, handwriting, rhotacism).
 *
 * The full theme+layout "Config" import/export remains wired by
 * [LayoutSettingsController]; this controller only adds the split rows.
 */
class ConfigSettingsController(
    private val activity: AppCompatActivity,
    private val importLauncher: ActivityResultLauncher<Array<String>>,
    private val exportJsonLauncher: ActivityResultLauncher<String>,
    private val exportZipLauncher: ActivityResultLauncher<String>,
    private val onConfigChanged: () -> Unit
) : ContextWrapper(activity) {

    private enum class Kind { LAYOUT, INPUTS, THEME, DICTIONARY, NOTES, EVERYTHING, GESTURE, HANDWRITING, RHOTACISM }

    /** The categories backed by the unified raw-prefs ConfigBackup serializer. */
    private val backupType = mapOf(
        Kind.LAYOUT to ConfigBackup.Type.LAYOUT,
        Kind.INPUTS to ConfigBackup.Type.INPUTS,
        Kind.THEME to ConfigBackup.Type.THEME,
        Kind.DICTIONARY to ConfigBackup.Type.DICTIONARY,
        Kind.NOTES to ConfigBackup.Type.NOTES,
        Kind.EVERYTHING to ConfigBackup.Type.EVERYTHING
    )

    private var pendingImportKind: Kind? = null
    private var pendingExportKind: Kind? = null

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewById(id: Int): T = activity.findViewById(id)

    private val stamp: String get() = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    fun bind() {
        findViewById<Button>(R.id.btn_import_layout).setOnClickListener { startImport(Kind.LAYOUT) }
        findViewById<Button>(R.id.btn_export_layout).setOnClickListener { startExport(Kind.LAYOUT) }
        findViewById<Button>(R.id.btn_import_inputs).setOnClickListener { startImport(Kind.INPUTS) }
        findViewById<Button>(R.id.btn_export_inputs).setOnClickListener { startExport(Kind.INPUTS) }
        findViewById<Button>(R.id.btn_import_theme_config).setOnClickListener { startImport(Kind.THEME) }
        findViewById<Button>(R.id.btn_export_theme_config).setOnClickListener { startExport(Kind.THEME) }
        findViewById<Button>(R.id.btn_import_dictionary).setOnClickListener { startImport(Kind.DICTIONARY) }
        findViewById<Button>(R.id.btn_export_dictionary).setOnClickListener { startExport(Kind.DICTIONARY) }
        findViewById<Button>(R.id.btn_import_notes).setOnClickListener { startImport(Kind.NOTES) }
        findViewById<Button>(R.id.btn_export_notes).setOnClickListener { startExport(Kind.NOTES) }
        findViewById<Button>(R.id.btn_import_everything).setOnClickListener { startImport(Kind.EVERYTHING) }
        findViewById<Button>(R.id.btn_export_everything).setOnClickListener { startExport(Kind.EVERYTHING) }
        findViewById<Button>(R.id.btn_import_gesture_samples).setOnClickListener { startImport(Kind.GESTURE) }
        findViewById<Button>(R.id.btn_export_gesture_samples).setOnClickListener { startExport(Kind.GESTURE) }
        findViewById<Button>(R.id.btn_import_handwriting_samples).setOnClickListener { startImport(Kind.HANDWRITING) }
        findViewById<Button>(R.id.btn_export_handwriting_samples).setOnClickListener { startExport(Kind.HANDWRITING) }
        findViewById<Button>(R.id.btn_import_rhotacism_samples).setOnClickListener { startImport(Kind.RHOTACISM) }
        findViewById<Button>(R.id.btn_export_rhotacism_samples).setOnClickListener { startExport(Kind.RHOTACISM) }
    }

    // ----- launch -----

    private fun startImport(kind: Kind) {
        pendingImportKind = kind
        importLauncher.launch(
            arrayOf("application/json", "application/zip", "text/*", "application/octet-stream", "*/*")
        )
    }

    private fun startExport(kind: Kind) {
        if (kind == Kind.GESTURE && GestureTrainingStore.sampleCount(this) == 0) {
            toast("No gesture samples to export yet.")
            return
        }
        if (kind == Kind.HANDWRITING && HandwritingStore.sampleCount(this) == 0) {
            toast("No handwriting samples to export yet.")
            return
        }
        if (kind == Kind.RHOTACISM && RhotacismTrainingStore.sampleCount(this) == 0) {
            toast("No pronunciation samples to export yet.")
            return
        }
        pendingExportKind = kind
        when (kind) {
            Kind.LAYOUT, Kind.INPUTS, Kind.THEME, Kind.DICTIONARY, Kind.NOTES, Kind.EVERYTHING ->
                exportJsonLauncher.launch(ConfigBackup.fileName(backupType.getValue(kind), stamp))
            Kind.GESTURE -> exportJsonLauncher.launch(GestureTrainingStore.defaultExportFileName())
            Kind.HANDWRITING -> exportJsonLauncher.launch(HandwritingStore.defaultExportFileName())
            Kind.RHOTACISM -> exportZipLauncher.launch("evokb-rhotacism-samples-$stamp.zip")
        }
    }

    // ----- results (called from MainActivity launchers) -----

    fun handleImportResult(uri: Uri?) {
        val kind = pendingImportKind
        pendingImportKind = null
        if (uri == null || kind == null) return
        when (kind) {
            Kind.LAYOUT, Kind.INPUTS, Kind.THEME, Kind.DICTIONARY, Kind.NOTES -> importBackup(uri, backupType.getValue(kind))
            Kind.EVERYTHING -> confirmRestore(uri)
            Kind.GESTURE -> askMergeOrReplace("gesture samples") { replace -> importGesture(uri, replace) }
            Kind.HANDWRITING -> askMergeOrReplace("handwriting samples") { replace -> importHandwriting(uri, replace) }
            Kind.RHOTACISM -> importRhotacism(uri)
        }
    }

    fun handleJsonExportResult(uri: Uri?) {
        val kind = pendingExportKind
        pendingExportKind = null
        if (uri == null || kind == null) return
        val (text, label) = when (kind) {
            Kind.LAYOUT, Kind.INPUTS, Kind.THEME, Kind.DICTIONARY, Kind.NOTES, Kind.EVERYTHING ->
                ConfigBackup.export(this, backupType.getValue(kind)) to "${kind.name.lowercase().replaceFirstChar { it.uppercase() }} exported"
            Kind.GESTURE -> GestureTrainingStore.exportSamplesText(this) to "Gesture samples exported"
            Kind.HANDWRITING -> HandwritingStore.exportSamplesText(this) to "Handwriting samples exported"
            Kind.RHOTACISM -> return // rhotacism uses the zip launcher
        }
        writeTextTo(uri, text, label)
    }

    fun handleZipExportResult(uri: Uri?) {
        val kind = pendingExportKind
        pendingExportKind = null
        if (uri == null || kind != Kind.RHOTACISM) return
        runCatching {
            contentResolver.openOutputStream(uri)?.use { RhotacismTrainingStore.exportZip(this, it) }
                ?: error("Could not write file")
        }.onSuccess { toast("Rhotacism samples exported") }
            .onFailure { error -> toast("Export failed: ${error.message ?: "could not write file"}") }
    }

    // ----- unified backup import (settings / theme / dictionary / everything) -----

    private fun confirmRestore(uri: Uri) {
        AlertDialog.Builder(activity)
            .setTitle("Restore everything")
            .setMessage("This replaces your current settings, theme, dictionary, and training data with the backup. Continue?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore") { _, _ -> importBackup(uri, ConfigBackup.Type.EVERYTHING) }
            .show()
    }

    private fun importBackup(uri: Uri, expected: ConfigBackup.Type) {
        runCatching {
            val text = readText(uri)
            ConfigBackup.import(this, text)
        }.onSuccess { result ->
            val mismatch = result.type != null && result.type != expected.id
            val label = result.type ?: expected.id
            toast(
                if (mismatch) "Imported a $label backup (${result.prefs} settings)"
                else "Imported $label: ${result.prefs} settings" + if (result.files > 0) " + ${result.files} files" else ""
            )
            onConfigChanged()
        }.onFailure { error ->
            toast("Import failed: ${error.message ?: "invalid backup file"}")
        }
    }

    // ----- import helpers -----

    private fun importGesture(uri: Uri, replace: Boolean) {
        toast("Import started. Large files may take a few minutes.")
        Thread {
            val result = runCatching {
                GestureTrainingStore.importSamplesFromUri(this, contentResolver, uri, replace)
            }
            activity.runOnUiThread {
                result.onSuccess { imported ->
                    toast(if (imported > 0) "Imported $imported gesture samples." else "No valid gesture samples found.")
                }.onFailure { error ->
                    toast("Import failed: ${error.message ?: "invalid sample file"}")
                }
            }
        }.start()
    }

    private fun importHandwriting(uri: Uri, replace: Boolean) {
        runCatching {
            val text = readText(uri)
            HandwritingStore.importSamplesText(this, text, replace)
        }.onSuccess { count ->
            toast(if (count > 0) "Imported $count handwriting samples." else "No valid samples found.")
        }.onFailure { error ->
            toast("Import failed: ${error.message ?: "invalid sample file"}")
        }
    }

    private fun importRhotacism(uri: Uri) {
        runCatching {
            contentResolver.openInputStream(uri)?.buffered()?.use { input ->
                input.mark(4)
                val sig = ByteArray(2)
                val read = input.read(sig)
                input.reset()
                val isZip = read == 2 && sig[0] == 0x50.toByte() && sig[1] == 0x4B.toByte()
                if (isZip) {
                    val count = RhotacismTrainingStore.importZip(this, input)
                    "Restored $count pronunciation samples."
                } else {
                    RhotacismTrainingStore.saveImportedProfile(this, input.bufferedReader().readText())
                    "Pronunciation profile imported."
                }
            } ?: error("Could not read file")
        }.onSuccess { message ->
            toast(message)
        }.onFailure { error ->
            toast("Import failed: ${error.message ?: "invalid file"}")
        }
    }

    // ----- shared -----

    private fun askMergeOrReplace(what: String, onChoice: (replace: Boolean) -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle("Import $what")
            .setMessage("Merge with existing $what, or replace all saved $what?")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Replace") { _, _ -> onChoice(true) }
            .setPositiveButton("Merge") { _, _ -> onChoice(false) }
            .show()
    }

    private fun readText(uri: Uri): String =
        contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Could not read file")

    private fun writeTextTo(uri: Uri, text: String, successMsg: String) {
        runCatching {
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                ?: error("Could not write file")
        }.onSuccess {
            toast(successMsg)
        }.onFailure { error ->
            toast("Export failed: ${error.message ?: "could not write file"}")
        }
    }

    private fun toast(msg: String) = Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
}
