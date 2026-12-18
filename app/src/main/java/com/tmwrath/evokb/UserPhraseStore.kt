package com.tmwrath.evokb

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * User-curated dictionary of quick-access words and phrases.
 *
 * Entries surface in the suggestion bar when what the user is typing is "very
 * close" to an entry (prefix match or a small edit distance against the entry
 * or its first word). Tapping the suggestion inserts the full entry.
 *
 * Stored in its own SharedPreferences file so it stays a self-contained,
 * user-owned list independent of the auto-learned custom dictionary.
 */
object UserPhraseStore {
    private const val PREFS = "evokb_user_dictionary"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_ENABLED = "enabled"
    private const val MAX_ENTRIES = 500
    private const val MAX_ENTRY_LEN = 120

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getEntries(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it, null)?.trim()?.ifBlank { null } }
        }.getOrDefault(emptyList())
    }

    /** Adds an entry (deduped, case-insensitive). Returns the updated list. */
    fun addEntry(context: Context, phrase: String): List<String> {
        val clean = phrase.trim().take(MAX_ENTRY_LEN)
        if (clean.isBlank()) return getEntries(context)
        val current = getEntries(context)
        if (current.any { it.equals(clean, ignoreCase = true) }) return current
        val updated = (current + clean).takeLast(MAX_ENTRIES)
        save(context, updated)
        return updated
    }

    /** Removes an entry (case-insensitive). Returns the updated list. */
    fun removeEntry(context: Context, phrase: String): List<String> {
        val updated = getEntries(context).filterNot { it.equals(phrase.trim(), ignoreCase = true) }
        save(context, updated)
        return updated
    }

    fun clear(context: Context) {
        save(context, emptyList())
    }

    /** Serializes the dictionary (enabled flag + entries) for config export. */
    fun exportJson(context: Context): JSONObject = JSONObject().apply {
        put("enabled", isEnabled(context))
        put("entries", JSONArray().apply { getEntries(context).forEach { put(it) } })
    }

    /** Restores the dictionary from a config-export object. Replaces existing entries. */
    fun importJson(context: Context, obj: JSONObject) {
        if (obj.has("enabled")) setEnabled(context, obj.optBoolean("enabled", true))
        obj.optJSONArray("entries")?.let { arr ->
            val entries = (0 until arr.length()).mapNotNull {
                arr.optString(it, null)?.trim()?.ifBlank { null }
            }
            save(context, entries.take(MAX_ENTRIES))
        }
    }

    /**
     * Returns entries that are "very close" to [rawToken], best matches first.
     * Prefix matches on the whole entry rank above prefix matches on the first
     * word, which rank above small edit-distance ("typo close") matches.
     */
    fun matchesFor(rawToken: String, entries: List<String>, max: Int): List<String> {
        val token = rawToken.trim().lowercase()
        if (token.length < 2 || entries.isEmpty()) return emptyList()
        val threshold = if (token.length <= 4) 1 else 2

        // rank: 0 whole-prefix, 1 first-word-prefix, 2 fuzzy; tie-break by score then length
        val scored = ArrayList<Triple<String, Int, Int>>()
        for (entry in entries) {
            val whole = entry.trim().lowercase()
            if (whole.isEmpty() || whole == token) continue
            val firstWord = whole.substringBefore(' ')
            when {
                whole.startsWith(token) -> scored.add(Triple(entry, 0, whole.length - token.length))
                firstWord.startsWith(token) -> scored.add(Triple(entry, 1, firstWord.length - token.length))
                else -> {
                    val d = minOf(
                        editDistanceAtMost(token, firstWord, threshold),
                        editDistanceAtMost(token, whole, threshold)
                    )
                    if (d in 1..threshold) scored.add(Triple(entry, 2, d))
                }
            }
        }
        return scored
            .sortedWith(compareBy({ it.second }, { it.third }, { it.first.length }))
            .map { it.first }
            .distinctBy { it.lowercase() }
            .take(max)
    }

    private fun save(context: Context, entries: List<String>) {
        val arr = JSONArray().apply { entries.forEach { put(it) } }
        prefs(context).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Capped Levenshtein: returns the true distance, or [maxDistance]+1 if it exceeds the cap. */
    private fun editDistanceAtMost(a: String, b: String, maxDistance: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }
}
