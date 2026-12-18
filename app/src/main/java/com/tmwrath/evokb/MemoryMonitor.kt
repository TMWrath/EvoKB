package com.tmwrath.evokb

import com.tmwrath.evokb.data.ClipboardStore
import com.tmwrath.evokb.data.NotesStore
import com.tmwrath.evokb.gesture.GestureTrainingStore

/**
 * Cheap, allocation-free heap watchdog. The IME calls [pressure] on the hot path
 * (field focus, cache warming, scene-cache allocation) to decide how much work is
 * safe to do, and [freeMemoryIfNeeded] to dump in-memory caches before Android
 * OOM-kills us.
 *
 * Thresholds are deliberately conservative: dropping a cache only costs a re-read
 * from disk, while hitting the ceiling crashes the keyboard mid-keystroke. We'd
 * rather shed a cache early than gamble on the next allocation succeeding.
 */
object MemoryMonitor {
    enum class Pressure { NORMAL, MODERATE, HIGH, CRITICAL }

    private val runtime: Runtime = Runtime.getRuntime()

    /** Fraction of the max heap currently in use, 0f..1f. */
    fun usedFraction(): Float {
        val max = runtime.maxMemory()
        if (max <= 0L) return 0f
        val used = runtime.totalMemory() - runtime.freeMemory()
        return (used.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun pressure(): Pressure {
        val pct = usedFraction() * 100f
        return when {
            pct > 90f -> Pressure.CRITICAL
            pct > 75f -> Pressure.HIGH
            pct > 60f -> Pressure.MODERATE
            else -> Pressure.NORMAL
        }
    }

    /** True when we have comfortable headroom for non-essential cache loads. */
    fun hasHeadroom(): Boolean = pressure() == Pressure.NORMAL || pressure() == Pressure.MODERATE

    /**
     * If we're near the ceiling, drop every in-memory cache so the next round of
     * keyboard work starts from a clean heap. Caches lazily refill from disk, so the
     * only cost is a one-off re-read. Returns true if it actually shed caches.
     */
    fun freeMemoryIfNeeded(): Boolean {
        if (pressure() != Pressure.CRITICAL) return false
        dropAllCaches()
        // A hint, not a command — but under genuine pressure the collector usually
        // acts on it, and the alternative is an OOM a few allocations from now.
        System.gc()
        return true
    }

    /** Unconditionally drop all store caches. Used by onTrimMemory / onLowMemory. */
    fun dropAllCaches() {
        runCatching { ClipboardStore.clearCache() }
        runCatching { GestureTrainingStore.clearCache() }
        runCatching { NotesStore.clearCache() }
    }
}
