package com.tmwrath.evokb.keyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

/**
 * Local-only usage counts backing [SymbolRanker]. Split into a pure, JVM-testable core ([State] with
 * [encode]/[decode]/record/decay/cap) and a thin Android wrapper (this object) that owns the single
 * in-memory [State], SharedPreferences plumbing, and off-hot-path debounced persistence.
 *
 * Hot-path contract:
 * - Counts live entirely in memory; [load] decodes them once at IME `onCreate`.
 * - [record] (called from the successful-commit branch only) does a memory increment plus a debounce
 *   post — no disk I/O and no sorting on the key/draw path.
 * - [snapshot] is read at symbol-layer rebuild / key-up / reopen to feed [SymbolRanker.rank]; the
 *   order the finger is touching is never rebuilt mid-gesture.
 *
 * Backup: stored in its own prefs file ([PREFS]), so it is captured by a full "Everything" backup
 * (which enumerates every prefs file) and excluded from the targeted category exports.
 */
object SymbolUsageStore {

    const val PREFS = "symbol_usage"
    const val KEY_DATA = "data"

    private const val SCHEMA_VERSION = 1

    /** Halve all counts every this many successful commits so stale symbols fade back to default. */
    const val DECAY_INTERVAL = 300L

    /**
     * Pure count model. [events] is the lifetime successful-commit counter driving decay; [counts]
     * maps a committed symbol string to its bounded, decaying use count. No Android dependencies —
     * unit-tested directly.
     */
    class State(
        var events: Long,
        val counts: HashMap<String, Int>
    ) {
        /** Records one successful commit of [symbol]: bump (capped), advance [events], maybe decay. */
        fun record(symbol: String) {
            if (symbol.isEmpty()) return
            counts[symbol] = minOf(SymbolRanker.CAP, (counts[symbol] ?: 0) + 1)
            events++
            if (events % DECAY_INTERVAL == 0L) decay()
        }

        /** Integer halving of every count; keys that fall to 0 are pruned to keep the map small. */
        fun decay() {
            val it = counts.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                val halved = e.value / 2
                if (halved <= 0) it.remove() else e.setValue(halved)
            }
        }

        /** Immutable copy for [SymbolRanker.rank]. */
        fun snapshot(): Map<String, Int> = HashMap(counts)

        companion object {
            fun empty(): State = State(0L, HashMap())
        }
    }

    /** Serializes [state] to versioned JSON. */
    fun encode(state: State): String {
        val countsObj = JSONObject()
        for ((k, v) in state.counts) {
            if (k.isNotEmpty() && v in 1..SymbolRanker.CAP) countsObj.put(k, v)
        }
        return JSONObject()
            .put("v", SCHEMA_VERSION)
            .put("events", state.events)
            .put("counts", countsObj)
            .toString()
    }

    /**
     * Parses persisted JSON with full malformed-input tolerance: a null/blank/corrupt/unknown-version
     * payload yields an empty state, so [SymbolRanker.rank] safely returns the pristine default order
     * and nothing ever throws on the load path.
     */
    fun decode(raw: String?): State {
        if (raw.isNullOrBlank()) return State.empty()
        return try {
            val o = JSONObject(raw)
            if (o.optInt("v", 0) != SCHEMA_VERSION) return State.empty()
            val events = o.optLong("events", 0L).coerceAtLeast(0L)
            val c = o.optJSONObject("counts") ?: JSONObject()
            val m = HashMap<String, Int>()
            val keys = c.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = c.optInt(k, 0)
                if (k.isNotEmpty() && v in 1..SymbolRanker.CAP) m[k] = v
            }
            State(events, m)
        } catch (_: Exception) {
            State.empty()
        }
    }

    // ---- Android wrapper (single in-memory state + debounced persistence) ----

    private const val FLUSH_DEBOUNCE_MS = 2_000L

    @Volatile
    private var state: State = State.empty()
    private var loaded = false
    private var dirty = false
    private var appContext: Context? = null

    private val flushHandler by lazy { Handler(Looper.getMainLooper()) }
    private val flushRunnable = Runnable { flushNow() }

    /** Decodes persisted counts into memory once. Idempotent across repeated IME `onCreate`s. */
    @Synchronized
    fun load(context: Context) {
        appContext = context.applicationContext
        if (loaded) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DATA, null)
        state = decode(raw)
        loaded = true
        dirty = false
    }

    /** Hot-path safe: memory increment plus a debounced flush post. No disk I/O, no sorting. */
    @Synchronized
    fun record(symbol: String) {
        if (symbol.isEmpty()) return
        state.record(symbol)
        dirty = true
        flushHandler.removeCallbacks(flushRunnable)
        flushHandler.postDelayed(flushRunnable, FLUSH_DEBOUNCE_MS)
    }

    /** Immutable snapshot for [SymbolRanker.rank]; safe to call at rebuild / key-up / reopen. */
    @Synchronized
    fun snapshot(): Map<String, Int> = state.snapshot()

    /** Persists pending counts immediately if dirty (debounce fire / `onFinishInput` / `onDestroy`). */
    @Synchronized
    fun flushNow() {
        val ctx = appContext ?: return
        if (!dirty) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DATA, encode(state)).apply()
        dirty = false
    }

    /** Clears all learned counts back to the pristine default order and persists immediately. */
    @Synchronized
    fun reset(context: Context) {
        appContext = context.applicationContext
        state = State.empty()
        loaded = true
        dirty = false
        flushHandler.removeCallbacks(flushRunnable)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DATA).apply()
    }
}
