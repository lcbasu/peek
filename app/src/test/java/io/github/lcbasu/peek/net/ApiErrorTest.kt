package io.github.lcbasu.peek.net

import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ApiErrorTest {
    private val none = headersOf()

    @Test
    fun `success codes are not errors`() {
        assertNull(ApiError.fromStatus(200, none))
        assertNull(ApiError.fromStatus(304, none))
    }

    @Test
    fun `each status maps to its own error`() {
        assertEquals(ApiError.Unauthorized, ApiError.fromStatus(401, none))
        assertEquals(ApiError.PlanRestricted, ApiError.fromStatus(403, none))
        assertEquals(ApiError.NotFound, ApiError.fromStatus(404, none))
        assertEquals(ApiError.Timeout, ApiError.fromStatus(408, none))
        assertEquals(ApiError.BadRequest(400), ApiError.fromStatus(400, none))
        assertEquals(ApiError.Server(503), ApiError.fromStatus(503, none))
    }

    @Test
    fun `429 reads Retry-After seconds`() {
        assertEquals(ApiError.RateLimited(19), ApiError.fromStatus(429, headersOf("Retry-After", "19")))
    }

    @Test
    fun `429 without a usable Retry-After falls back to the default`() {
        val expected = ApiError.RateLimited(ApiError.DEFAULT_RETRY_AFTER_SECONDS)
        assertEquals(expected, ApiError.fromStatus(429, none))
        assertEquals(expected, ApiError.fromStatus(429, headersOf("Retry-After", "Wed, 21 Oct 2026 07:28:00 GMT")))
    }

    @Test
    fun `Retry-After is clamped to a sane range`() {
        assertEquals(1L, ApiError.retryAfterSeconds("0"))
        assertEquals(300L, ApiError.retryAfterSeconds("86400"))
    }

    @Test
    fun `io failures map to offline, timeout or network`() {
        assertEquals(ApiError.Offline, ApiError.fromIo(UnknownHostException("api")))
        assertEquals(ApiError.Offline, ApiError.fromIo(ConnectException("refused")))
        assertEquals(ApiError.Timeout, ApiError.fromIo(SocketTimeoutException("read")))
        assertEquals(ApiError.Network("reset"), ApiError.fromIo(IOException("reset")))
    }

    @Test
    fun `only timeouts, network and server errors are transient`() {
        assertTrue(ApiError.Timeout.isTransient)
        assertTrue(ApiError.Server(500).isTransient)
        assertTrue(ApiError.Network("x").isTransient)
        assertFalse(ApiError.RateLimited(5).isTransient)
        assertFalse(ApiError.Offline.isTransient)
        assertFalse(ApiError.NotFound.isTransient)
        assertFalse(ApiError.Unauthorized.isTransient)
    }
}
