package com.tmwrath.evokb

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InteractionLogStore {
    private const val PREFS_NAME = "driftkey_prefs"
    private const val KEY_LAST_LOG_PATH = "debug_interaction_last_log_path"
    private const val MAX_SESSION_LINES = 20000

    private val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val fileFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val lock = Any()
    private var active = false
    private var startedAtMs = 0L
    private var lines = mutableListOf<String>()

    fun isRecording(): Boolean = synchronized(lock) { active }

    fun start(context: Context) {
        synchronized(lock) {
            active = true
            startedAtMs = System.currentTimeMillis()
            lines = mutableListOf()
            lines.add("EvoKB Interaction Log")
            lines.add("Started: ${timestampFormat.format(Date(startedAtMs))}")
            lines.add("Format: timestamp | +elapsedMs | source | interacted | keyHit | visual->output | centerDistance | prevDistance/angle/direction | typed")
            lines.add("---")
        }
        setLatestPath(context, "Recording…")
    }

    fun record(context: Context, entry: String) {
        synchronized(lock) {
            if (!active) {
                if (!DebugPrefs.isInteractionLogEnabled(context)) return
                active = true
                startedAtMs = System.currentTimeMillis()
                lines = mutableListOf()
                lines.add("EvoKB Interaction Log")
                lines.add("Started: ${timestampFormat.format(Date(startedAtMs))} (auto-started by IME)")
                lines.add("Format: timestamp | +elapsedMs | source | interacted | keyHit | visual->output | centerDistance | prevDistance/angle/direction | typed")
                lines.add("---")
            }
            val now = System.currentTimeMillis()
            val elapsed = now - startedAtMs
            lines.add("${timestampFormat.format(Date(now))} | +${elapsed}ms | $entry")
            if (lines.size > MAX_SESSION_LINES) {
                val header = lines.take(4)
                val tail = lines.takeLast(MAX_SESSION_LINES - header.size)
                lines = (header + "[trimmed: session exceeded $MAX_SESSION_LINES lines]" + tail).toMutableList()
            }
        }
    }

    fun stop(context: Context): File? {
        val snapshot: List<String>
        val start: Long
        synchronized(lock) {
            if (!active && lines.isEmpty()) return null
            val now = System.currentTimeMillis()
            lines.add("---")
            lines.add("Stopped: ${timestampFormat.format(Date(now))}")
            lines.add("Duration: ${now - startedAtMs}ms")
            snapshot = lines.toList()
            start = startedAtMs
            active = false
            startedAtMs = 0L
            lines = mutableListOf()
        }
        val stamp = if (start > 0L) fileFormat.format(Date(start)) else fileFormat.format(Date())
        val fileName = "evokb-interaction-$stamp.txt"
        val body = snapshot.joinToString(separator = "\n") + "\n"
        val publicPath = writeToPublicDocuments(context, fileName, body)
        if (publicPath != null) {
            setLatestPath(context, publicPath)
            return null
        }

        val dir = File(context.filesDir, "interaction-logs").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(body)
        setLatestPath(context, file.absolutePath)
        return file
    }

    private fun writeToPublicDocuments(context: Context, fileName: String, body: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val relativeDir = "${Environment.DIRECTORY_DOCUMENTS}/EvoKB"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return null
            resolver.openOutputStream(uri)?.use { stream ->
                stream.write(body.toByteArray(Charsets.UTF_8))
            } ?: return null
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "$relativeDir/$fileName"
        }.getOrNull()
    }

    fun latestPath(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_LOG_PATH, "No interaction log saved yet.") ?: "No interaction log saved yet."

    private fun setLatestPath(context: Context, path: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_LOG_PATH, path).apply()
    }
}
