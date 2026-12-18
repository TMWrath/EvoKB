package com.tmwrath.evokb.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ClipboardStore {
    data class ClipItem(
        val id: String,
        val text: String,
        val pinned: Boolean,
        val createdAt: Long,
        /** Last time this clip was added or pasted; drives recency eviction and pruneExpired. */
        val lastUsed: Long = createdAt
    )

    private const val PREFS = "driftkey_clipboard_store"
    private const val KEY_ITEMS = "items"
    private const val MAX_ITEMS = 50
    private const val MAX_PINNED_ITEMS = 12
    private const val MAX_TEXT_LENGTH = 2_000
    private const val MAX_STORED_JSON_CHARS = 120_000
    private const val HOT_ITEMS = 5
    private const val EXPIRY_MS = 30L * 24 * 60 * 60 * 1000 // 30 days

    // In-memory mirror of the persisted list. Cheap to rebuild from disk, so the
    // memory watchdog can drop it under pressure (see clearCache / MemoryMonitor).
    @Volatile private var cache: List<ClipItem>? = null

    fun load(context: Context): List<ClipItem> {
        cache?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
        if (raw.length > MAX_STORED_JSON_CHARS) {
            prefs.edit().remove(KEY_ITEMS).apply()
            return emptyList<ClipItem>().also { cache = it }
        }
        return runCatching {
            val arr = JSONArray(raw)
            val loaded = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isBlank()) continue
                    val text = sanitize(obj.optString("text"))
                    if (text.isBlank()) continue
                    val createdAt = obj.optLong("createdAt", 0L)
                    add(
                        ClipItem(
                            id = id,
                            text = text,
                            pinned = obj.optBoolean("pinned", false),
                            createdAt = createdAt,
                            lastUsed = obj.optLong("lastUsed", createdAt)
                        )
                    )
                }
            }
            trim(loaded).also { cache = it }
        }.getOrElse {
            prefs.edit().remove(KEY_ITEMS).apply()
            emptyList<ClipItem>().also { cache = it }
        }
    }

    /** The most recent few clips, for the action-bar preview. Same data as [load], just sliced. */
    fun getHotItems(context: Context): List<ClipItem> = load(context).take(HOT_ITEMS)

    fun add(context: Context, text: String): List<ClipItem> {
        val cleaned = sanitize(text)
        if (cleaned.isBlank()) return load(context)

        val now = System.currentTimeMillis()
        val existing = load(context).toMutableList()
        val duplicate = existing.firstOrNull { it.text == cleaned }
        if (duplicate != null) {
            existing.removeAll { it.id == duplicate.id }
            existing.add(0, duplicate.copy(createdAt = now, lastUsed = now))
        } else {
            existing.add(0, ClipItem(now.toString(), cleaned, pinned = false, createdAt = now, lastUsed = now))
        }
        val updated = trim(existing)
        save(context, updated)
        return updated
    }

    /**
     * Deletes an unpinned clip. Pinned clips are protected: pinning is the user's "keep this"
     * signal, so a delete aimed at a pinned clip is a no-op (unpin it first). Callers get the
     * current list back either way; the UI omits delete affordances for pinned rows.
     */
    fun delete(context: Context, id: String): List<ClipItem> {
        val current = load(context)
        val updated = removeDeletable(current, id)
        if (updated.size == current.size) return current
        save(context, updated)
        return updated
    }

    /** Deletion rule, without a Context so it can be unit-tested: pinned clips survive. */
    internal fun removeDeletable(items: List<ClipItem>, id: String): List<ClipItem> =
        if (items.any { it.id == id && it.pinned }) items else items.filterNot { it.id == id }

    fun togglePinned(context: Context, id: String): List<ClipItem> {
        val updated = trim(load(context).map { item ->
            if (item.id == id) item.copy(pinned = !item.pinned) else item
        })
        save(context, updated)
        return updated
    }

    /** Marks a clip as just-used (e.g. pasted) so recency eviction keeps it around. */
    fun markUsed(context: Context, id: String): List<ClipItem> {
        val now = System.currentTimeMillis()
        val updated = load(context).map { if (it.id == id) it.copy(lastUsed = now) else it }
        save(context, updated)
        return updated
    }

    /**
     * Drops unpinned clips that haven't been used in 30 days. Cheap no-op when nothing
     * is stale, so it's safe to call on app/keyboard start. Returns the surviving list.
     */
    fun pruneExpired(context: Context): List<ClipItem> {
        val cutoff = System.currentTimeMillis() - EXPIRY_MS
        val current = load(context)
        val survivors = current.filter { it.pinned || it.lastUsed >= cutoff }
        if (survivors.size != current.size) save(context, survivors)
        return survivors
    }

    /** Drops the in-memory mirror. Next [load] rebuilds it from disk. */
    fun clearCache() {
        cache = null
    }

    private fun save(context: Context, items: List<ClipItem>) {
        val safeItems = trim(items).map { it.copy(text = sanitize(it.text)) }
        val arr = JSONArray()
        try {
            safeItems.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("pinned", item.pinned)
                    put("createdAt", item.createdAt)
                    put("lastUsed", item.lastUsed)
                })
            }
            val json = arr.toString()
            if (json.length > MAX_STORED_JSON_CHARS) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_ITEMS, JSONArray().toString())
                    .apply()
                cache = emptyList()
                return
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ITEMS, json)
                .apply()
            cache = safeItems
        } catch (_: OutOfMemoryError) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_ITEMS)
                .apply()
            cache = emptyList()
        }
    }

    private fun trim(items: List<ClipItem>): List<ClipItem> {
        val pinned = items.filter { it.pinned }
            .sortedByDescending { it.lastUsed }
            .take(MAX_PINNED_ITEMS)
        // Unpinned clips are evicted oldest-by-recency first, so the freshest survive the cap.
        val unpinned = items.filterNot { it.pinned }
            .sortedByDescending { maxOf(it.lastUsed, it.createdAt) }
            .take((MAX_ITEMS - pinned.size).coerceAtLeast(0))
        // Pinning only protects a clip from cap/expiry eviction; it must not jump the clip
        // to the top of history, so the merged result is ordered by recency alone.
        return (pinned + unpinned).sortedByDescending { maxOf(it.lastUsed, it.createdAt) }
    }

    private fun sanitize(text: String): String = text
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_TEXT_LENGTH)
}
