package com.tmwrath.evokb

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures uncaught exceptions to app-private files so a tester can send them to us.
 *
 * The handler is installed once from [EvoKbApp.onCreate], which runs when the process starts — and the
 * keyboard service ([DriftKeyIME]) and the settings activities all share that one process, so this
 * catches IME crashes too (which are otherwise very hard to get a logcat for on a tester's device).
 *
 * Flow for the tester: a crash writes a report file; the next time they open the DriftKey app,
 * MainActivity sees an unseen report and offers to send it (or they tap "Send crash report" under
 * About ▸ Diagnostics any time).
 */
object CrashReporter {

    private const val DIR = "crash_logs"
    private const val MAX_FILES = 25
    private const val PREFS = "crash_reporter"
    private const val KEY_LAST_SEEN = "last_seen_ts"

    /** Install the global uncaught-exception handler. Chains to any previously-set handler. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Never let reporting mask or swallow the original crash.
            try { writeReport(app, thread, throwable) } catch (_: Throwable) { }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun dir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    /** Saved reports, newest first. */
    fun reports(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun reportCount(context: Context): Int = reports(context).size

    private fun writeReport(context: Context, thread: Thread, t: Throwable) {
        val d = dir(context)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        File(d, "crash_$stamp.txt").writeText(buildReport(context, thread, t))
        prune(d)
    }

    private fun prune(d: File) {
        val files = d.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(MAX_FILES).forEach { runCatching { it.delete() } }
    }

    /** Human-readable report: when, app version, device/OS, crashing thread, full stack trace. */
    fun buildReport(context: Context, thread: Thread, t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        val (vName, vCode) = versionInfo(context)
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        return buildString {
            appendLine("==== EvoKB / DriftKey crash report ====")
            appendLine("Time:        $time")
            appendLine("App version: $vName ($vCode)")
            appendLine("Android:     ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device:      ${Build.MANUFACTURER} ${Build.MODEL} [${Build.DEVICE}]")
            appendLine("Thread:      ${thread.name}")
            appendLine("=======================================")
            appendLine()
            append(sw.toString())
        }
    }

    private fun versionInfo(context: Context): Pair<String, Long> = try {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        (pi.versionName ?: "?") to code
    } catch (_: Throwable) {
        "?" to 0L
    }

    /** Concatenated text of the most recent [limit] reports — used as the email body. */
    fun combinedText(context: Context, limit: Int = Int.MAX_VALUE): String {
        val files = reports(context).take(limit)
        if (files.isEmpty()) return "No crash reports recorded."
        return files.joinToString("\n\n\n") { runCatching { it.readText() }.getOrDefault("(unreadable report)") }
    }

    /** True if there is a report newer than the last one the user was shown. */
    fun hasUnseen(context: Context): Boolean {
        val newest = reports(context).firstOrNull()?.lastModified() ?: return false
        return newest > prefs(context).getLong(KEY_LAST_SEEN, 0L)
    }

    /** Mark current reports as "seen" so we don't keep nagging on every launch. */
    fun markSeen(context: Context) {
        val newest = reports(context).firstOrNull()?.lastModified() ?: System.currentTimeMillis()
        prefs(context).edit().putLong(KEY_LAST_SEEN, newest).apply()
    }

    fun clear(context: Context) {
        reports(context).forEach { runCatching { it.delete() } }
    }

    /** Collects the current logcat buffer for this app process (all levels). */
    fun collectLogcat(context: Context): String {
        return try {
            val pid = android.os.Process.myPid()
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "threadtime", "--pid=$pid"))
            val text = process.inputStream.bufferedReader().readText()
            process.waitFor()
            if (text.isBlank()) "(logcat returned no output for pid $pid)" else text
        } catch (t: Throwable) {
            "(failed to collect logcat: " + t.message + ")"
        }
    }

    /**
     * A share chooser for crash reports and logcat: full text inline (EXTRA_TEXT) plus the newest report file
     * attached via FileProvider. Always returns an intent (collects logcat even if no crash files exist).
     */
    fun shareIntent(context: Context): Intent? {
        val files = reports(context)
        val (vName, vCode) = versionInfo(context)
        val body = buildString {
            if (files.isNotEmpty()) {
                appendLine("==== Saved crash reports ====")
                appendLine()
                append(combinedText(context))
                appendLine()
                appendLine()
            }
            appendLine("==== Current logcat (all levels, this process) ====")
            appendLine()
            append(collectLogcat(context))
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf("t.m.wrath@tmwrath.com"))
            putExtra(Intent.EXTRA_SUBJECT, "EvoKB crash report — v$vName ($vCode)")
            putExtra(Intent.EXTRA_TEXT, body)
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", files.first())
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return Intent.createChooser(send, "Send crash report")
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
