package io.github.lcbasu.peek.net

/** A value read from cache, with how old it is. */
data class Cached<V>(
    val value: V,
    val ageMillis: Long,
)

/**
 * Bounded, least-recently-used, in-memory cache. Entries are kept until evicted so a caller can
 * ask for "fresh" (young enough) or "anything" (stale fallback while rate-limited).
 */
class TtlCache<K : Any, V : Any>(
    private val maxEntries: Int,
    private val clock: Clock,
) {
    private class Entry<V>(
        val value: V,
        val storedAtMillis: Long,
    )

    private val entries =
        object : LinkedHashMap<K, Entry<V>>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean = size > maxEntries
        }

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    @Synchronized
    fun put(
        key: K,
        value: V,
    ) {
        entries[key] = Entry(value, clock.nowMillis())
    }

    /** The entry if it is at most [maxAgeMillis] old, else null (the stale entry stays). */
    @Synchronized
    fun get(
        key: K,
        maxAgeMillis: Long,
    ): Cached<V>? {
        val entry = entries[key] ?: return null
        val age = (clock.nowMillis() - entry.storedAtMillis).coerceAtLeast(0)
        return if (age <= maxAgeMillis) Cached(entry.value, age) else null
    }

    @Synchronized
    fun clear() = entries.clear()

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
    }
}
