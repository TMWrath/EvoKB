package com.tmwrath.evokb.theme

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.util.zip.ZipInputStream

object FontStore {
    data class ImportedFont(val name: String, val path: String)

    private const val PREFS = "driftkey_theme_fonts"
    private const val KEY_FONTS = "fonts_json"
    const val FILE_PREFIX = "file:"

    fun list(context: Context): List<ImportedFont> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_FONTS, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val path = obj.optString("path").takeIf { it.isNotBlank() } ?: continue
                    if (File(path).exists()) add(ImportedFont(name, path))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun importFonts(context: Context, uri: Uri, displayName: String): List<ImportedFont> {
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        return if (displayName.endsWith(".zip", ignoreCase = true) || mimeType.contains("zip", ignoreCase = true)) {
            importFontZip(context, uri)
        } else {
            listOf(importFont(context, uri, displayName))
        }
    }

    fun importFont(context: Context, uri: Uri, displayName: String): ImportedFont {
        val dir = File(context.filesDir, "theme_fonts").apply { mkdirs() }
        val outFile = uniqueFile(dir, safeFontFileName(displayName))
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Unable to open font file" }
            outFile.outputStream().use { output -> input.copyTo(output) }
        }
        val font = ImportedFont(outFile.nameWithoutExtension, outFile.absolutePath)
        val updated = (list(context).filterNot { it.path == font.path } + font)
        saveList(context, updated)
        return font
    }

    fun importFontBytes(context: Context, displayName: String, bytes: ByteArray): ImportedFont {
        val dir = File(context.filesDir, "theme_fonts").apply { mkdirs() }
        val safeName = safeFontFileName(displayName)
        val baseName = safeName.substringBeforeLast('.', safeName).ifBlank { "imported_font" }
        list(context).firstOrNull { it.name == baseName && File(it.path).exists() }?.let { return it }
        val outFile = uniqueFile(dir, safeName)
        outFile.writeBytes(bytes)
        val font = ImportedFont(outFile.nameWithoutExtension, outFile.absolutePath)
        val updated = (list(context).filterNot { it.name == font.name } + font)
        saveList(context, updated)
        return font
    }

    private fun importFontZip(context: Context, uri: Uri): List<ImportedFont> {
        val dir = File(context.filesDir, "theme_fonts").apply { mkdirs() }
        val imported = mutableListOf<ImportedFont>()
        context.contentResolver.openInputStream(uri).use { rawInput ->
            requireNotNull(rawInput) { "Unable to open zip file" }
            ZipInputStream(rawInput.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    try {
                        if (!entry.isDirectory) {
                            val safeName = safeFontFileName(entry.name)
                            if (isFontFileName(safeName)) {
                                val outFile = uniqueFile(dir, safeName)
                                outFile.outputStream().use { output -> zip.copyTo(output) }
                                imported += ImportedFont(outFile.nameWithoutExtension, outFile.absolutePath)
                            }
                        }
                    } finally {
                        zip.closeEntry()
                    }
                }
            }
        }
        require(imported.isNotEmpty()) { "Zip did not contain .ttf or .otf fonts" }
        val existing = list(context)
        val updated = (existing.filterNot { old -> imported.any { it.path == old.path } } + imported)
        saveList(context, updated)
        return imported
    }

    private fun saveList(context: Context, fonts: List<ImportedFont>) {
        val arr = JSONArray()
        fonts.forEach { font ->
            arr.put(org.json.JSONObject().apply {
                put("name", font.name)
                put("path", font.path)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FONTS, arr.toString())
            .apply()
    }

    private fun safeFontFileName(name: String): String {
        val cleaned = name
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringAfterLast(':')
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .ifBlank { "imported_font.ttf" }
        return if (isFontFileName(cleaned)) cleaned else "$cleaned.ttf"
    }

    private fun isFontFileName(name: String): Boolean =
        name.endsWith(".ttf", ignoreCase = true) || name.endsWith(".otf", ignoreCase = true)

    private fun uniqueFile(dir: File, name: String): File {
        val base = name.substringBeforeLast('.', name).ifBlank { "imported_font" }
        val ext = name.substringAfterLast('.', "ttf").lowercase()
        var candidate = File(dir, "$base.$ext")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index.$ext")
            index++
        }
        return candidate
    }

    fun storedValueFor(path: String): String = FILE_PREFIX + path
    fun pathFromStoredValue(value: String): String? = value.takeIf { it.startsWith(FILE_PREFIX) }?.removePrefix(FILE_PREFIX)
}
