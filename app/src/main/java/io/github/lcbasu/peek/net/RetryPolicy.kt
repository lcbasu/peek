package io.github.lcbasu.peek.net

import kotlin.random.Random

/** Exponential backoff with equal jitter, for transient errors only. */
data class RetryPolicy(
    val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    val baseDelayMillis: Long = DEFAULT_BASE_DELAY_MILLIS,
    val maxDelayMillis: Long = DEFAULT_MAX_DELAY_MILLIS,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts must be at least 1" }
        require(baseDelayMillis in 1..maxDelayMillis) { "baseDelayMillis must be in 1..maxDelayMillis" }
    }

    fun shouldRetry(
        error: ApiError,
        attempt: Int,
    ): Boolean = error.isTransient && attempt < maxAttempts

    /** Delay before retry number [attempt] (1-based): half fixed, half random, capped. */
    fun delayMillis(
        attempt: Int,
        random: Random,
    ): Long {
        val shift = (attempt - 1).coerceIn(0, MAX_SHIFT)
        val ceiling = (baseDelayMillis shl shift).coerceAtMost(maxDelayMillis)
        val half = ceiling / 2
        return half + random.nextLong(ceiling - half + 1)
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 3
        const val DEFAULT_BASE_DELAY_MILLIS = 300L
        const val DEFAULT_MAX_DELAY_MILLIS = 3_000L
        private const val MAX_SHIFT = 20
    }
}
