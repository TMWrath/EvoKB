package com.tmwrath.evokb.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BoundedResolutionCacheTest {
    @Test
    fun repeatedResolutionOfSameTripletLoadsOnlyOnce() {
        var loadCount = 0
        val fallback = Any()
        val cache = BoundedResolutionCache<String, Int, Any, Any>(maxEntries = 4)

        val first = cache.getOrPut("file:/font.ttf", 1, fallback) {
            loadCount++
            Any()
        }
        val second = cache.getOrPut("file:/font.ttf", 1, fallback) {
            loadCount++
            Any()
        }

        assertSame(first, second)
        assertEquals(1, loadCount)
    }

    @Test
    fun cacheEvictsOldestEntryWhenBoundIsReached() {
        var loadCount = 0
        val cache = BoundedResolutionCache<String, Int, Any, String>(maxEntries = 2)
        val firstFallback = Any()

        cache.getOrPut("first", 0, firstFallback) { "first-${++loadCount}" }
        cache.getOrPut("second", 0, Any()) { "second-${++loadCount}" }
        cache.getOrPut("third", 0, Any()) { "third-${++loadCount}" }
        val reloaded = cache.getOrPut("first", 0, firstFallback) { "first-${++loadCount}" }

        assertEquals("first-4", reloaded)
        assertEquals(4, loadCount)
    }
}
