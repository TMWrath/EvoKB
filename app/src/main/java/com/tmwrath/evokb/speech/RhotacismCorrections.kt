package com.tmwrath.evokb.speech

import android.content.Context
import org.json.JSONObject

/**
 * User-taught rhotacism / STT corrections that feed the live keyboard.
 *
 * The [RhotacismTrainerActivity] collects audio samples for offline model
 * tuning, but the corrections you teach here apply immediately on-device:
 * each entry is a `heard -> intended` token mapping that [SpeechPostProcessor]
 * merges on top of its built-in map. This is the on-device "learning" loop —
 * no server round-trip required.
 */
object RhotacismCorrections {
    private const val PREFS = "evokb_rhotacism_corrections"
    private const val KEY_MAP = "corrections_json"

    /** Returns all user corrections as a lowercase-keyed map. */
    fun all(context: Context): Map<String, String> {
        val raw = prefs(context).getString(KEY_MAP, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key -> put(key.lowercase(), obj.optString(key)) }
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * Adds or updates a correction. [heard] is the misheard token (single word,
     * lowercased internally); [intended] is what it should become. Returns the
     * new total count.
     */
    fun add(context: Context, heard: String, intended: String): Int {
        val key = heard.trim().lowercase()
        val value = intended.trim()
        require(key.isNotBlank()) { "Enter the misheard word." }
        require(value.isNotBlank()) { "Enter what it should be." }
        require(!key.contains(' ')) { "Use a single word for the misheard token." }
        val obj = currentJson(context)
        obj.put(key, value)
        write(context, obj)
        return obj.length()
    }

    fun remove(context: Context, heard: String) {
        val obj = currentJson(context)
        obj.remove(heard.trim().lowercase())
        write(context, obj)
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_MAP).apply()
    }

    fun count(context: Context): Int = all(context).size

    private fun currentJson(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(KEY_MAP, "{}")!!) }
            .getOrDefault(JSONObject())

    private fun write(context: Context, obj: JSONObject) {
        prefs(context).edit().putString(KEY_MAP, obj.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
