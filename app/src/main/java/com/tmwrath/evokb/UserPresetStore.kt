package com.tmwrath.evokb

import android.content.Context
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.json.JSONArray
import org.json.JSONObject

/** Separate libraries. Until first edit, project the original setups into both
 * lists without rewriting the legacy data. Same names in opposite lists are independent. */
object UserPresetStore {
    enum class Kind(val label: String) { LAYOUT("layout"), THEME("theme") }
    data class UserPreset(val name: String, val kind: Kind, val data: JSONObject)
    private val visualKeys = setOf("scrollingTextRowTextColor", "scrollingTextRowBackgroundColor",
        "scrollingTextRowEffect", "glitchTrail", "penumbraTrail", "fireTrail", "gestureTrailEnabled",
        "gestureTrailColor", "gestureTrailSizeDp", "gestureTrailOpacity", "rgbEffectSpeed", "effectAnimationMode")
    private fun prefs(c: Context) = c.getSharedPreferences("evokb_user_presets",Context.MODE_PRIVATE)
    private fun part(src: JSONObject, visual: Boolean) = JSONObject().apply {
        src.keys().forEach { if ((it in visualKeys) == visual) put(it, src.get(it)) }
    }
    fun previewLayout(c: Context, layout: JSONObject, visuals: JSONObject = KeyboardPrefs.exportLayoutJson(c)) =
        part(layout,false).apply { visualKeys.forEach { if (visuals.has(it)) put(it, visuals.get(it)) } }

    fun list(c: Context, kind: Kind): List<UserPreset> {
        val p = prefs(c)
        val raw = p.getString(kind.label,null) ?: p.getString("presets",null) ?: return emptyList()
        return runCatching { decode(JSONArray(raw),kind) }.getOrDefault(emptyList())
    }
    private fun decode(array: JSONArray, kind: Kind) = (0 until array.length()).mapNotNull { i ->
        val row = array.optJSONObject(i) ?: return@mapNotNull null
        val name = row.optString("name").trim().take(40)
        val payload = row.optJSONObject(kind.label) ?: return@mapNotNull null
        if (name.isBlank() || payload.length()==0) return@mapNotNull null
        val data = if (kind == Kind.LAYOUT) part(payload,false) else {
            row.optJSONObject("layout")?.let { payload.put("presetVisuals",part(it,true)) }
            payload
        }
        if (data.length()==0) null else UserPreset(name,kind,data)
    }
    private fun encode(items: List<UserPreset>) = JSONArray().apply {
        items.forEach { put(JSONObject().put("name",it.name).put(it.kind.label,it.data)) }
    }
    private fun persist(c: Context,kind: Kind,items: List<UserPreset>) {
        prefs(c).edit().putString(kind.label,encode(items).toString()).apply()
    }
    fun saveCurrent(c: Context,name: String,kind: Kind) {
        val clean = name.trim().take(40)
        require(clean.isNotEmpty())
        val layout = KeyboardPrefs.exportLayoutJson(c)
        val data = if (kind == Kind.LAYOUT) part(layout,false) else KeyboardThemeStore.exportJson(c)
            .put("presetVisuals",part(layout,true))
        merge(c,kind,listOf(UserPreset(clean,kind,data)))
    }
    fun delete(c: Context,item: UserPreset) = persist(c,item.kind,list(c,item.kind).filterNot { it.name.equals(item.name,true) })
    fun export(items: List<UserPreset>) = JSONObject().put("format","evokb_user_presets")
        .put("version",2).put("presets",encode(items))
    fun import(c: Context,json: JSONObject,kind: Kind): Int {
        if (json.optString("format") != "evokb_user_presets") return 0
        val rows = json.optJSONArray("presets") ?: return 0
        val items = decode(rows,kind).distinctBy { it.name.lowercase() }
        if (items.isNotEmpty()) merge(c,kind,items)
        return items.size
    }
    private fun merge(c: Context,kind: Kind,items: List<UserPreset>) {
        val names = items.map { it.name.lowercase() }.toSet()
        val merged = list(c,kind).filterNot { it.name.lowercase() in names } + items
        require(merged.size <= 50) { "Up to 50 saved ${kind.label}s. Delete one first." }
        persist(c,kind,merged)
    }
    fun apply(c: Context,item: UserPreset) {
        if (item.kind == Kind.LAYOUT) KeyboardPrefs.importLayoutJson(c,previewLayout(c,item.data))
        else {
            KeyboardThemeStore.importJson(c,item.data)
            item.data.optJSONObject("presetVisuals")?.let { KeyboardPrefs.importVisuals(c,part(it,true)) }
        }
    }
}
