package com.tmwrath.evokb.theme

/**
 * Small synchronized cache for hot rendering paths whose keys are three already-existing values.
 *
 * A linear scan is intentional: the cache stays tiny, avoids allocating a composite key on every
 * lookup, and uses identity for the third component so object-backed fallbacks remain distinct.
 */
internal class BoundedResolutionCache<A, B, C : Any, V : Any>(
    private val maxEntries: Int
) {
    private data class Entry<A, B, C, V>(
        val first: A,
        val second: B,
        val third: C,
        val value: V
    )

    private val entries = mutableListOf<Entry<A, B, C, V>>()

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    @Synchronized
    fun getOrPut(first: A, second: B, third: C, loader: () -> V): V {
        entries.firstOrNull { entry ->
            entry.first == first && entry.second == second && entry.third === third
        }?.let { return it.value }

        val value = loader()
        if (entries.size == maxEntries) entries.removeAt(0)
        entries += Entry(first, second, third, value)
        return value
    }
}
