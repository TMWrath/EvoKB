package com.tmwrath.evokb.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local notes persistence. Mirrors [ClipboardStore]: everything is a JSON array kept in a
 * single SharedPreferences file, so the unified [com.tmwrath.evokb.ConfigBackup]
 * import/export picks notes up automatically (both as its own category and inside a full
 * "everything" backup). No Room, no extra files — keeps notes round-tripping for free.
 *
 * Both the keyboard (quick paste panel) and the main app (full editor) read/write the
 * same store, so a note created in one place is immediately visible in the other.
 *
 * Failure policy: this store must never silently destroy every note. Corrupt or oversize
 * raw data is snapshotted into [KEY_RECOVERY] before any cleanup; when the serialized set
 * outgrows the storage budget, the newest notes that fit are kept (oldest dropped first)
 * instead of writing an empty array; and a failed save leaves the previously stored data
 * untouched on disk.
 */
object NotesStore {
    data class Note(
        val id: String,
        val title: String,
        val body: String,
        val createdAt: Long,
        val modifiedAt: Long
    ) {
        /** Title if set, otherwise the first non-blank line of the body, otherwise "Untitled". */
        fun displayTitle(): String {
            if (title.isNotBlank()) return title
            val firstLine = body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
            return if (firstLine.isNullOrBlank()) "Untitled note" else firstLine
        }
    }

    const val PREFS = "driftkey_notes_store"
    const val KEY_NOTES = "notes"

    /**
     * Snapshot of the last raw payload that was corrupt or over the storage budget, taken
     * before any cleanup so a bad store is never unrecoverable (rescue via adb / a future
     * recovery UI). Holds one snapshot; a later corruption overwrites it.
     */
    const val KEY_RECOVERY = "notes_recovery"
    const val KEY_RECOVERY_AT = "notes_recovery_at"

    internal const val MAX_NOTES = 500
    internal const val MAX_TITLE_LENGTH = 200
    internal const val MAX_BODY_LENGTH = 50_000
    internal const val MAX_STORED_JSON_CHARS = 4_000_000

    // Raw data larger than this (only possible via an external writer, e.g. an old backup
    // import) isn't worth a salvage parse — snapshot it to the recovery key and start fresh.
    private const val SALVAGE_PARSE_CEILING = MAX_STORED_JSON_CHARS * 3

    fun load(context: Context): List<Note> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_NOTES, "[]") ?: "[]"
        val parsed =
            if (raw.length > SALVAGE_PARSE_CEILING) null
            else runCatching { parseNotes(raw) }.getOrNull()
        if (parsed == null) {
            // Corrupt (or absurdly oversized) data: preserve it, then clear the live key.
            runCatching {
                prefs.edit()
                    .putString(KEY_RECOVERY, raw)
                    .putLong(KEY_RECOVERY_AT, System.currentTimeMillis())
                    .remove(KEY_NOTES)
                    .apply()
            }
            return emptyList()
        }
        if (raw.length > MAX_STORED_JSON_CHARS) {
            // Valid notes that outgrew the budget: snapshot the full payload, then keep
            // only the newest notes that fit and write the trimmed set back.
            runCatching {
                prefs.edit()
                    .putString(KEY_RECOVERY, raw)
                    .putLong(KEY_RECOVERY_AT, System.currentTimeMillis())
                    .apply()
            }
            return save(context, parsed)
        }
        return sort(parsed)
    }

    /**
     * No-op by design: NotesStore deliberately holds no persistent in-memory cache —
     * note bodies are up to 50KB each, so keeping the whole set resident is exactly the
     * heap pressure we want to avoid. load() reads on demand and lets the result be GC'd.
     * Present so [MemoryMonitor] can treat every store uniformly.
     */
    fun clearCache() { /* nothing retained */ }

    fun getById(context: Context, id: String): Note? = load(context).firstOrNull { it.id == id }

    /** Creates a new note and returns it (caller usually reloads the list afterwards). */
    fun add(context: Context, title: String, body: String): Note {
        val now = System.currentTimeMillis()
        val note = Note(
            id = now.toString() + "-" + (0..9999).random(),
            title = title.trim().take(MAX_TITLE_LENGTH),
            body = body.take(MAX_BODY_LENGTH),
            createdAt = now,
            modifiedAt = now
        )
        save(context, listOf(note) + load(context))
        return note
    }

    fun update(context: Context, id: String, title: String, body: String): List<Note> {
        val now = System.currentTimeMillis()
        val updated = load(context).map { note ->
            if (note.id == id) {
                note.copy(
                    title = title.trim().take(MAX_TITLE_LENGTH),
                    body = body.take(MAX_BODY_LENGTH),
                    modifiedAt = now
                )
            } else {
                note
            }
        }
        return save(context, updated)
    }

    fun delete(context: Context, id: String): List<Note> {
        val updated = load(context).filterNot { it.id == id }
        return save(context, updated)
    }

    /**
     * Persists the newest notes that fit within [MAX_NOTES]/[MAX_STORED_JSON_CHARS] and
     * returns exactly what was written. Any failure (including [OutOfMemoryError]) leaves
     * the previously stored data untouched on disk rather than wiping the store.
     */
    private fun save(context: Context, notes: List<Note>): List<Note> {
        return runCatching {
            val (kept, json) = fitAndSerialize(notes)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_NOTES, json).apply()
            kept
        }.getOrElse { sort(notes) }
    }

    // ---- Deterministic serialization core (no Context; unit-tested on the JVM) ----

    /**
     * Parses a raw stored payload. Entries without an id or with both fields blank are
     * skipped; title/body are capped. Throws on malformed JSON (callers decide recovery).
     */
    internal fun parseNotes(raw: String): List<Note> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                val title = obj.optString("title").take(MAX_TITLE_LENGTH)
                val body = obj.optString("body").take(MAX_BODY_LENGTH)
                if (title.isBlank() && body.isBlank()) continue
                add(
                    Note(
                        id = id,
                        title = title,
                        body = body,
                        createdAt = obj.optLong("createdAt", 0L),
                        modifiedAt = obj.optLong("modifiedAt", obj.optLong("createdAt", 0L))
                    )
                )
            }
        }
    }

    /**
     * Sorts newest-first, caps field lengths, then keeps notes in order while the
     * serialized JSON stays within [maxChars] (and at most [MAX_NOTES]). Returns the kept
     * notes plus their JSON, so what callers see always matches what is stored.
     */
    internal fun fitAndSerialize(
        notes: List<Note>,
        maxChars: Int = MAX_STORED_JSON_CHARS
    ): Pair<List<Note>, String> {
        val kept = ArrayList<Note>()
        val parts = ArrayList<String>()
        var length = 2 // "[" + "]"
        for (note in sort(notes).take(MAX_NOTES)) {
            val capped = note.copy(
                title = note.title.take(MAX_TITLE_LENGTH),
                body = note.body.take(MAX_BODY_LENGTH)
            )
            val obj = JSONObject().apply {
                put("id", capped.id)
                put("title", capped.title)
                put("body", capped.body)
                put("createdAt", capped.createdAt)
                put("modifiedAt", capped.modifiedAt)
            }.toString()
            val added = obj.length + if (parts.isEmpty()) 0 else 1 // "," separator
            if (length + added > maxChars) break
            kept.add(capped)
            parts.add(obj)
            length += added
        }
        return kept to parts.joinToString(",", "[", "]")
    }

    /** Most-recently-modified first. */
    private fun sort(notes: List<Note>): List<Note> =
        notes.sortedByDescending { it.modifiedAt }
}
