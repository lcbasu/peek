package io.github.lcbasu.peek.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RetryPolicyTest {
    private val policy = RetryPolicy(maxAttempts = 3, baseDelayMillis = 300, maxDelayMillis = 1_000)

    @Test
    fun `transient errors retry until the attempt budget is spent`() {
        assertTrue(policy.shouldRetry(ApiError.Timeout, attempt = 1))
        assertTrue(policy.shouldRetry(ApiError.Timeout, attempt = 2))
        assertFalse(policy.shouldRetry(ApiError.Timeout, attempt = 3))
    }

    @Test
    fun `permanent errors never retry`() {
        assertFalse(policy.shouldRetry(ApiError.NotFound, attempt = 1))
        assertFalse(policy.shouldRetry(ApiError.RateLimited(10), attempt = 1))
    }

    @Test
    fun `delay doubles, stays within half to full ceiling, and is capped`() {
        val random = Random(42)
        repeat(50) {
            assertTrue(policy.delayMillis(1, random) in 150L..300L)
            assertTrue(policy.delayMillis(2, random) in 300L..600L)
            assertTrue(policy.delayMillis(3, random) in 500L..1_000L)
            assertTrue(policy.delayMillis(30, random) in 500L..1_000L)
        }
    }

    @Test
    fun `same seed gives the same delays`() {
        assertEquals(policy.delayMillis(2, Random(7)), policy.delayMillis(2, Random(7)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `zero attempts is rejected`() {
        RetryPolicy(maxAttempts = 0)
    }
}
