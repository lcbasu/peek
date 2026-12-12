package io.github.lcbasu.peek.net

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class HttpExecutorTest {
    private val server = MockWebServer()
    private val sleeps = mutableListOf<Long>()
    private val executor =
        HttpExecutor(
            client = OkHttpClient(),
            retry = RetryPolicy(maxAttempts = 3, baseDelayMillis = 100, maxDelayMillis = 400),
            random = Random(1),
            sleep = { sleeps += it },
        )

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun request() = Request.Builder().url(server.url("/x")).build()

    private fun respond(
        code: Int,
        body: String = "",
        vararg headers: Pair<String, String>,
    ) {
        val builder = MockResponse.Builder().code(code).body(body)
        headers.forEach { (name, value) -> builder.addHeader(name, value) }
        server.enqueue(builder.build())
    }

    private suspend fun failure(): ApiError =
        try {
            executor.execute(request())
            fail("expected an ApiException")
            error("unreachable")
        } catch (e: ApiException) {
            e.error
        }

    @Test
    fun `success returns the body`() =
        runTest {
            respond(200, """{"ok":true}""")
            assertEquals("""{"ok":true}""", executor.execute(request()).body)
            assertEquals(0, sleeps.size)
        }

    @Test
    fun `server errors are retried with backoff, then succeed`() =
        runTest {
            respond(503)
            respond(500)
            respond(200, "done")
            assertEquals("done", executor.execute(request()).body)
            assertEquals(3, server.requestCount)
            assertEquals(2, sleeps.size)
        }

    @Test
    fun `server errors give up after the attempt budget`() =
        runTest {
            repeat(3) { respond(502) }
            assertEquals(ApiError.Server(502), failure())
            assertEquals(3, server.requestCount)
        }

    @Test
    fun `429 is surfaced at once with its Retry-After`() =
        runTest {
            respond(429, "", "Retry-After" to "19")
            assertEquals(ApiError.RateLimited(19), failure())
            assertEquals(1, server.requestCount)
            assertEquals(0, sleeps.size)
        }

    @Test
    fun `404 is not retried`() =
        runTest {
            respond(404)
            assertEquals(ApiError.NotFound, failure())
            assertEquals(1, server.requestCount)
        }

    @Test
    fun `401 says the key is wrong`() =
        runTest {
            respond(401)
            assertEquals(ApiError.Unauthorized, failure())
        }

    @Test
    fun `a dead server reads as offline`() =
        runTest {
            val url = server.url("/x")
            server.close()
            val error =
                try {
                    executor.execute(Request.Builder().url(url).build())
                    error("unreachable")
                } catch (e: ApiException) {
                    e.error
                }
            assertEquals(ApiError.Offline, error)
        }
}
