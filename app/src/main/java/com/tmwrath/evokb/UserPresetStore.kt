package com.tmwrath.evokb

import android.content.Context
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * User-created presets: a named snapshot of the current keyboard layout settings
 * plus the current theme, so the user can save setups and swap between them.
 * Stored in its own SharedPreferences file.
 */
object UserPresetStore {
    private const val PREFS = "evokb_user_presets"
    private const val KEY = "presets"
    private const val MAX = 50
    private const val MAX_NAME = 40

    data class UserPreset(val name: String, val layout: JSONObject, val theme: JSONObject)

    fun list(context: Context): List<UserPreset> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("name").trim()
                if (name.isBlank()) return@mapNotNull null
                UserPreset(
                    name = name,
                    layout = o.optJSONObject("layout") ?: JSONObject(),
                    theme = o.optJSONObject("theme") ?: JSONObject()
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Saves the current layout + theme under [name] (replacing any same-named preset). */
    fun saveCurrent(context: Context, name: String): List<UserPreset> {
        val clean = name.trim().take(MAX_NAME)
        if (clean.isBlank()) return list(context)
        val snapshot = UserPreset(
            name = clean,
            layout = KeyboardPrefs.exportLayoutJson(context),
            theme = KeyboardThemeStore.exportJson(context)
        )
        val updated = list(context).filterNot { it.name.equals(clean, ignoreCase = true) } + snapshot
        persist(context, updated.takeLast(MAX))
        return list(context)
    }

    fun delete(context: Context, name: String): List<UserPreset> {
        persist(context, list(context).filterNot { it.name.equals(name.trim(), ignoreCase = true) })
        return list(context)
    }

    fun exportJson(context: Context): JSONObject = JSONObject().apply {
        put("format", "evokb_user_presets")
        put("version", 1)
        put("presets", presetsToJson(list(context)))
    }

    /** Exports a single preset using the same envelope as [exportJson], for per-preset export. */
    fun exportPresetJson(preset: UserPreset): JSONObject = JSONObject().apply {
        put("format", "evokb_user_presets")
        put("version", 1)
        put("presets", presetsToJson(listOf(preset)))
    }

    /**
     * Imports presets from an exported envelope (single-preset or bulk — same format) and
     * merges them into the saved list, replacing any same-named presets. Returns how many
     * were imported, or 0 if the file isn't a valid preset export.
     */
    fun import(context: Context, json: JSONObject): Int {
        if (json.optString("format") != "evokb_user_presets") return 0
        val arr = json.optJSONArray("presets") ?: return 0
        val incoming = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim().take(MAX_NAME)
            if (name.isBlank()) return@mapNotNull null
            UserPreset(name, o.optJSONObject("layout") ?: JSONObject(), o.optJSONObject("theme") ?: JSONObject())
        }
        if (incoming.isEmpty()) return 0
        val incomingNames = incoming.map { it.name.lowercase() }.toSet()
        val merged = list(context).filterNot { it.name.lowercase() in incomingNames } + incoming
        persist(context, merged.takeLast(MAX))
        return incoming.size
    }

    /** Applies a user preset to the live keyboard (layout + theme). */
    fun apply(context: Context, preset: UserPreset) {
        KeyboardPrefs.importLayoutJson(context, preset.layout)
        if (preset.theme.length() > 0) KeyboardThemeStore.importJson(context, preset.theme)
    }

    private fun persist(context: Context, presets: List<UserPreset>) {
        prefs(context).edit().putString(KEY, presetsToJson(presets).toString()).apply()
    }

    private fun presetsToJson(presets: List<UserPreset>): JSONArray {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("layout", p.layout)
                put("theme", p.theme)
            })
        }
        return arr
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
