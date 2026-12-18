package com.tmwrath.evokb

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.tmwrath.evokb.theme.FontStore
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DriftKeyConfigStore {
    private const val CONFIG_KIND = "evokb_config"
    private const val CONFIG_VERSION = 1
    private val fileFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    fun exportConfig(context: Context): String {
        val themeJson = KeyboardThemeStore.exportJson(context)
        val fontBundle = exportReferencedFonts(themeJson)
        return JSONObject().apply {
        put("kind", CONFIG_KIND)
        put("version", CONFIG_VERSION)
        put("name", "EvoKB Export")
            put("theme", themeJson)
            if (fontBundle.length() > 0) put("themeFonts", fontBundle)
        put("layout", KeyboardPrefs.exportLayoutJson(context))
        put("userDictionary", UserPhraseStore.exportJson(context))
        }.toString(2)
    }

    fun exportLayout(context: Context): String = JSONObject().apply {
        put("kind", CONFIG_KIND)
        put("version", CONFIG_VERSION)
        put("name", "EvoKB Layout")
        put("layout", KeyboardPrefs.exportLayoutJson(context))
    }.toString(2)

    fun exportTheme(context: Context): String {
        val themeJson = KeyboardThemeStore.exportJson(context)
        val fontBundle = exportReferencedFonts(themeJson)
        return JSONObject().apply {
            put("kind", CONFIG_KIND)
            put("version", CONFIG_VERSION)
            put("name", "EvoKB Theme")
            put("theme", themeJson)
            if (fontBundle.length() > 0) put("themeFonts", fontBundle)
        }.toString(2)
    }

    fun exportConfigToDocuments(context: Context): String {
        val stamp = fileFormat.format(Date())
        val fileName = "evokb-config-$stamp.json"
        val body = exportConfig(context) + "\n"
        val publicPath = writeToPublicDocuments(context, fileName, body)
        if (publicPath != null) return publicPath

        val dir = File(context.filesDir, "config-exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(body)
        return file.absolutePath
    }

    private fun writeToPublicDocuments(context: Context, fileName: String, body: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val relativeDir = "${Environment.DIRECTORY_DOCUMENTS}/EvoKB"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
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

    fun importConfig(context: Context, jsonText: String) {
        val root = JSONObject(jsonText)
        when {
            root.has("theme") || root.has("layout") -> {
                root.optJSONObject("theme")?.let { theme ->
                    restoreImportedFonts(context, root.optJSONArray("themeFonts"), theme)
                    KeyboardThemeStore.importJson(context, theme)
                }
                root.optJSONObject("layout")?.let { KeyboardPrefs.importLayoutJson(context, it) }
                root.optJSONObject("userDictionary")?.let { UserPhraseStore.importJson(context, it) }
            }
            root.has("perKeyStyles") || root.has("globalKeyStyle") -> {
                // Theme-only import for hand-authored or exported theme JSON.
                restoreImportedFonts(context, root.optJSONArray("themeFonts"), root)
                KeyboardThemeStore.importJson(context, root)
            }
            else -> throw IllegalArgumentException("Not an EvoKB theme/layout config")
        }
    }

    private fun exportReferencedFonts(themeJson: JSONObject): JSONArray {
        val paths = linkedSetOf<String>()
        collectFontPaths(themeJson, paths)
        val fonts = JSONArray()
        var totalBytes = 0L
        paths.forEach { path ->
            val file = File(path)
            val size = if (file.exists() && file.isFile) file.length() else 0L
            if (size in 1..MAX_EMBEDDED_FONT_BYTES && totalBytes + size <= MAX_TOTAL_EMBEDDED_FONT_BYTES) {
                totalBytes += size
                fonts.put(JSONObject().apply {
                    put("path", path)
                    put("name", file.name)
                    put("dataBase64", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                })
            }
        }
        return fonts
    }

    private fun collectFontPaths(value: Any?, out: MutableSet<String>) {
        when (value) {
            is JSONObject -> {
                val fontFamily = value.optString("fontFamily", "")
                FontStore.pathFromStoredValue(fontFamily)?.let(out::add)
                val keys = value.keys()
                while (keys.hasNext()) collectFontPaths(value.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until value.length()) collectFontPaths(value.opt(i), out)
        }
    }

    private fun restoreImportedFonts(context: Context, fontArray: JSONArray?, themeJson: JSONObject) {
        if (fontArray == null) return
        val pathMap = mutableMapOf<String, String>()
        for (i in 0 until fontArray.length()) {
            val obj = fontArray.optJSONObject(i) ?: continue
            val oldPath = obj.optString("path", "")
            val name = obj.optString("name", "imported_font.ttf")
            val encoded = obj.optString("dataBase64", "")
            if (oldPath.isBlank() || encoded.isBlank()) continue
            val bytes = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull() ?: continue
            if (bytes.isEmpty() || bytes.size.toLong() > MAX_EMBEDDED_FONT_BYTES) continue
            val imported = FontStore.importFontBytes(context, name, bytes)
            pathMap[oldPath] = imported.path
        }
        if (pathMap.isNotEmpty()) rewriteFontPaths(themeJson, pathMap)
    }

    private fun rewriteFontPaths(value: Any?, pathMap: Map<String, String>) {
        when (value) {
            is JSONObject -> {
                val fontFamily = value.optString("fontFamily", "")
                val oldPath = FontStore.pathFromStoredValue(fontFamily)
                val newPath = oldPath?.let(pathMap::get)
                if (newPath != null) value.put("fontFamily", FontStore.storedValueFor(newPath))
                val keys = value.keys()
                while (keys.hasNext()) rewriteFontPaths(value.opt(keys.next()), pathMap)
            }
            is JSONArray -> for (i in 0 until value.length()) rewriteFontPaths(value.opt(i), pathMap)
        }
    }

    private const val MAX_EMBEDDED_FONT_BYTES = 2_000_000L
    private const val MAX_TOTAL_EMBEDDED_FONT_BYTES = 10_000_000L

}
