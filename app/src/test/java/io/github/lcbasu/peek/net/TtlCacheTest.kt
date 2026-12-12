package io.github.lcbasu.peek.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TtlCacheTest {
    private val clock = FakeClock()
    private val cache = TtlCache<String, String>(maxEntries = 2, clock = clock)

    @Test
    fun `fresh entries are returned with their age`() {
        cache.put("a", "1")
        clock.advance(12_000)
        assertEquals(Cached("1", 12_000), cache.get("a", maxAgeMillis = 60_000))
    }

    @Test
    fun `old entries are hidden from fresh reads but kept for stale reads`() {
        cache.put("a", "1")
        clock.advance(61_000)
        assertNull(cache.get("a", maxAgeMillis = 60_000))
        assertEquals(Cached("1", 61_000), cache.get("a", maxAgeMillis = Long.MAX_VALUE))
    }

    @Test
    fun `least recently used entry is evicted first`() {
        cache.put("a", "1")
        cache.put("b", "2")
        cache.get("a", Long.MAX_VALUE)
        cache.put("c", "3")
        assertNull(cache.get("b", Long.MAX_VALUE))
        assertEquals("1", cache.get("a", Long.MAX_VALUE)?.value)
        assertEquals("3", cache.get("c", Long.MAX_VALUE)?.value)
    }

    @Test
    fun `put replaces and restarts the age`() {
        cache.put("a", "1")
        clock.advance(50_000)
        cache.put("a", "2")
        assertEquals(Cached("2", 0), cache.get("a", 60_000))
    }

    @Test
    fun `clock going backwards never gives a negative age`() {
        cache.put("a", "1")
        clock.advance(-5_000)
        assertEquals(0L, cache.get("a", 60_000)?.ageMillis)
    }
}
