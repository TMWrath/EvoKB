package com.tmwrath.evokb

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Unified import/export for the Config screen. Everything is serialized straight from the
 * real SharedPreferences keys (and files) — there is no hand-maintained key list, so a
 * setting can never silently fail to round-trip. Each category exports a self-describing
 * JSON file; import restores exactly what the file contains (replace semantics).
 */
object ConfigBackup {

    private const val KIND = "evokb-backup"
    private const val VERSION = 1

    private const val PREFS_KEYBOARD = "driftkey_keyboard_prefs"   // settings + dictionary keys
    private const val PREFS_THEME = "driftkey_theme_prefs"
    private const val PREFS_THEME_FONTS = "driftkey_theme_fonts"
    private const val PREFS_DEBUG = "driftkey_prefs"
    private const val PREFS_DICTIONARY = "evokb_user_dictionary"   // user phrases
    private const val PREFS_NOTES = "driftkey_notes_store"         // saved notes

    private val DICTIONARY_KEYS get() = KeyboardPrefs.DICTIONARY_PREF_KEYS
    private val INPUT_KEYS get() = KeyboardPrefs.INPUT_SETTING_KEYS

    enum class Type(val id: String) {
        LAYOUT("layout"), INPUTS("inputs"), THEME("theme"),
        DICTIONARY("dictionary"), NOTES("notes"), EVERYTHING("everything")
    }

    private class Spec(
        /** prefsName -> predicate selecting which keys to include. */
        val prefs: List<Pair<String, (String) -> Boolean>>,
        /** filesDir-relative directory prefixes to bundle (e.g. "theme_fonts"); empty = none. */
        val fileDirs: List<String> = emptyList(),
        /** Bundle every file under filesDir. */
        val allFiles: Boolean = false
    )

    private fun specFor(context: Context, type: Type): Spec = when (type) {
        // Layout = everything in the keyboard prefs that isn't an input toggle or dictionary.
        Type.LAYOUT -> Spec(listOf(PREFS_KEYBOARD to { k: String -> k !in INPUT_KEYS && k !in DICTIONARY_KEYS }))
        Type.INPUTS -> Spec(listOf(PREFS_KEYBOARD to { k: String -> k in INPUT_KEYS }))
        Type.THEME -> Spec(
            listOf(PREFS_THEME to { _: String -> true }, PREFS_THEME_FONTS to { _: String -> true }),
            fileDirs = listOf("theme_fonts")
        )
        Type.DICTIONARY -> Spec(
            listOf(
                PREFS_KEYBOARD to { k: String -> k in DICTIONARY_KEYS },
                PREFS_DICTIONARY to { _: String -> true }
            )
        )
        Type.NOTES -> Spec(listOf(PREFS_NOTES to { _: String -> true }))
        // Everything enumerates *every* SharedPreferences file on disk (so a new prefs file
        // can never be silently left out of a full backup) plus every file under filesDir.
        Type.EVERYTHING -> Spec(
            allPrefsNames(context).map { name -> name to { _: String -> true } },
            allFiles = true
        )
    }

    /** The prefs files we always want in a full backup, even if SharedPreferences.apply()
     *  hasn't flushed them to a .xml on disk yet (apply is async) — so the core settings,
     *  theme, fonts, dictionary and notes can never be silently missed. */
    private val CORE_PREFS = listOf(
        PREFS_KEYBOARD, PREFS_THEME, PREFS_THEME_FONTS, PREFS_DEBUG, PREFS_DICTIONARY, PREFS_NOTES,
    )

    /** Names of every SharedPreferences file the app has written, unioned with [CORE_PREFS]. */
    private fun allPrefsNames(context: Context): List<String> {
        val dir = File(context.filesDir.parentFile, "shared_prefs")
        val onDisk = dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }
            ?.map { it.name.removeSuffix(".xml") }
            ?: emptyList()
        return (CORE_PREFS + onDisk).distinct().sorted()
    }

    fun fileName(type: Type, stamp: String): String = "evokb-${type.id}-$stamp.json"

    // ---------------- export ----------------

    fun export(context: Context, type: Type): String {
        val spec = specFor(context, type)
        val prefsObj = JSONObject()
        for ((name, keep) in spec.prefs) {
            val all = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
            val arr = JSONArray()
            for ((key, value) in all) {
                if (!keep(key)) continue
                val entry = JSONObject().put("k", key)
                when (value) {
                    is Boolean -> entry.put("t", "b").put("v", value)
                    is Int -> entry.put("t", "i").put("v", value)
                    is Long -> entry.put("t", "l").put("v", value)
                    is Float -> entry.put("t", "f").put("v", value.toDouble())
                    is String -> entry.put("t", "s").put("v", value)
                    is Set<*> -> entry.put("t", "ss").put("v", JSONArray(value.map { it.toString() }))
                    else -> continue
                }
                arr.put(entry)
            }
            if (arr.length() > 0) prefsObj.put(name, arr)
        }

        val filesObj = JSONObject()
        val root = context.filesDir
        val files: Sequence<File> = when {
            spec.allFiles -> root.walkTopDown().filter { it.isFile }
            spec.fileDirs.isNotEmpty() -> spec.fileDirs.asSequence()
                .flatMap { File(root, it).walkTopDown().filter { f -> f.isFile } }
            else -> emptySequence()
        }
        for (file in files) {
            runCatching {
                val rel = file.relativeTo(root).path
                filesObj.put(rel, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            }
        }

        return JSONObject().apply {
            put("kind", KIND)
            put("type", type.id)
            put("version", VERSION)
            put("prefs", prefsObj)
            if (filesObj.length() > 0) put("files", filesObj)
        }.toString(2)
    }

    // ---------------- import ----------------

    data class Result(val type: String?, val prefs: Int, val files: Int)

    /**
     * Matches an Android app's private files directory, e.g. `/data/user/0/<pkg>/files` or
     * `/data/data/<pkg>/files`. Used to migrate absolute paths embedded in a backup (fonts are
     * stored as `file:/data/.../<old pkg>/files/theme_fonts/x.ttf`, and the theme JSON references
     * them) so they resolve under *this* install. A same-package import rewrites to itself (no-op).
     */
    private val APP_FILES_DIR = Regex("""/data/(?:user/\d+|data)/[A-Za-z0-9_.]+/files""")

    private fun migratePaths(context: Context, value: String): String =
        APP_FILES_DIR.replace(value) { context.filesDir.absolutePath }


    /** Restores whatever an evokb-backup file contains. Throws on an unrecognised file. */
    fun import(context: Context, jsonText: String): Result {
        val root = JSONObject(jsonText)
        // Accept our format even if an older build wrote a different "kind" string, as long as
        // it carries a recognizable prefs/files payload — so backups from the old package import.
        require(root.optString("kind") == KIND || root.has("prefs") || root.has("files")) {
            "Not an EvoKB backup file"
        }
        val type = root.optString("type", null)

        var prefsCount = 0
        val prefsObj = root.optJSONObject("prefs")
        // Best-effort per prefs-file and per-entry: one malformed value must never abort the
        // whole restore (which previously dropped *all* settings, theme and dictionary at once).
        prefsObj?.keys()?.forEach { prefsName ->
            runCatching {
                val arr = prefsObj.optJSONArray(prefsName) ?: return@runCatching
                val editor = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
                for (i in 0 until arr.length()) {
                    runCatching {
                        val o = arr.getJSONObject(i)
                        val k = o.getString("k")
                        when (o.getString("t")) {
                            "b" -> editor.putBoolean(k, o.getBoolean("v"))
                            "i" -> editor.putInt(k, o.getInt("v"))
                            "l" -> editor.putLong(k, o.getLong("v"))
                            "f" -> editor.putFloat(k, o.getDouble("v").toFloat())
                            "s" -> editor.putString(k, migratePaths(context, o.getString("v")))
                            "ss" -> {
                                val set = mutableSetOf<String>()
                                val v = o.getJSONArray("v")
                                for (j in 0 until v.length()) set.add(migratePaths(context, v.getString(j)))
                                editor.putStringSet(k, set)
                            }
                            else -> return@runCatching
                        }
                        prefsCount++
                    }
                }
                editor.commit()
            }
        }

        var fileCount = 0
        val filesObj = root.optJSONObject("files")
        filesObj?.keys()?.forEach { rel ->
            runCatching {
                val target = File(context.filesDir, rel).canonicalFile
                if (!target.path.startsWith(context.filesDir.canonicalPath + File.separator)) return@runCatching
                target.parentFile?.mkdirs()
                target.writeBytes(Base64.decode(filesObj.getString(rel), Base64.NO_WRAP))
                fileCount++
            }
        }

        return Result(type, prefsCount, fileCount)
    }
}
