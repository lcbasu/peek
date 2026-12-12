package io.github.lcbasu.peek.data.coingecko

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.HttpExecutor
import io.github.lcbasu.peek.net.RetryPolicy
import io.github.lcbasu.peek.testing.Fixtures
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CoinGeckoClientTest {
    private val server = MockWebServer()
    private val http = HttpExecutor(OkHttpClient(), RetryPolicy(maxAttempts = 1), sleep = {})

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun client(
        keyHeader: String = "",
        key: String = "",
    ) = CoinGeckoClient(CoinGeckoConfig(server.url("/api/v3").toString(), keyHeader, key), http)

    private fun respond(
        fixture: String,
        code: Int = 200,
    ) = server.enqueue(MockResponse.Builder().code(code).body(Fixtures.read("coingecko/$fixture")).build())

    private suspend fun errorOf(block: suspend () -> Unit): ApiError =
        try {
            block()
            error("expected an ApiException")
        } catch (e: ApiException) {
            e.error
        }

    @Test
    fun `token info hits the documented path and parses`() =
        runTest {
            respond("token_info_moon.json")
            val info = client().tokenInfo(Fixtures.MOON)
            val request = server.takeRequest()
            assertEquals("/api/v3/onchain/networks/solana/tokens/${Fixtures.MOON}/info", request.url.encodedPath)
            assertEquals("yes", info.data.attributes.freezeAuthority)
            assertEquals(1_284L, info.data.attributes.holders?.count)
        }

    @Test
    fun `worker mode sends no key header`() =
        runTest {
            respond("token_info_moon.json")
            client().tokenInfo(Fixtures.MOON)
            val request = server.takeRequest()
            assertNull(request.headers[CoinGeckoConfig.PRO_KEY_HEADER])
            assertNull(request.headers[CoinGeckoConfig.DEMO_KEY_HEADER])
        }

    @Test
    fun `direct debug mode sends the configured key header`() =
        runTest {
            respond("token_info_moon.json")
            client(CoinGeckoConfig.DEMO_KEY_HEADER, "test-key").tokenInfo(Fixtures.MOON)
            assertEquals("test-key", server.takeRequest().headers[CoinGeckoConfig.DEMO_KEY_HEADER])
        }

    @Test
    fun `token pools include tokens and dex`() =
        runTest {
            respond("pools_moon.json")
            val pools = client().tokenPools(Fixtures.MOON)
            val url = server.takeRequest().url
            assertEquals("base_token,quote_token,dex", url.queryParameter("include"))
            assertEquals(2, pools.data.size)
        }

    @Test
    fun `top holders asks for ten`() =
        runTest {
            respond("top_holders_moon.json")
            val holders = client().topHolders(Fixtures.MOON)
            val request = server.takeRequest()
            assertEquals("/api/v3/onchain/networks/solana/tokens/${Fixtures.MOON}/top_holders", request.url.encodedPath)
            assertEquals("10", request.url.queryParameter("holders"))
            assertEquals(10, holders.data.attributes.holders.size)
        }

    @Test
    fun `trades are relative to the checked token`() =
        runTest {
            respond("trades_moon.json")
            client().trades(Fixtures.MOON_POOL, Fixtures.MOON)
            val url = server.takeRequest().url
            assertEquals("/api/v3/onchain/networks/solana/pools/${Fixtures.MOON_POOL}/trades", url.encodedPath)
            assertEquals(Fixtures.MOON.value, url.queryParameter("token"))
        }

    @Test
    fun `hourly candles ask for 24 hours in usd`() =
        runTest {
            respond("ohlcv_moon.json")
            client().hourlyCandles(Fixtures.MOON_POOL, Fixtures.MOON, CoinGeckoClient.CANDLE_HOURS)
            val url = server.takeRequest().url
            assertEquals("/api/v3/onchain/networks/solana/pools/${Fixtures.MOON_POOL}/ohlcv/hour", url.encodedPath)
            assertEquals("24", url.queryParameter("limit"))
            assertEquals("usd", url.queryParameter("currency"))
        }

    @Test
    fun `search is limited to solana`() =
        runTest {
            respond("search_moon.json")
            val result = client().searchPools("MOON")
            val url = server.takeRequest().url
            assertEquals("/api/v3/onchain/search/pools", url.encodedPath)
            assertEquals("solana", url.queryParameter("network"))
            assertEquals("MOON", url.queryParameter("query"))
            assertEquals(5, result.data.size)
        }

    @Test
    fun `prices skip unpriced tokens`() =
        runTest {
            respond("simple_price.json")
            val prices = client().tokenPrices(listOf(Fixtures.SOL_MINT, Fixtures.MOON, Fixtures.FROG))
            assertEquals(205.0, prices.getValue(Fixtures.SOL_MINT.value), 0.0)
            assertNull(prices[Fixtures.FROG.value])
        }

    @Test
    fun `prices are fetched in chunks of thirty`() =
        runTest {
            repeat(2) { respond("simple_price.json") }
            val many = (0 until 31).map { i -> SolanaAddress.fromBytes(ByteArray(32) { b -> (b + i + 1).toByte() }) }
            client().tokenPrices(many)
            assertEquals(2, server.requestCount)
        }

    @Test
    fun `rate limit surfaces as RateLimited`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(429)
                    .addHeader("Retry-After", "19")
                    .body(Fixtures.read("coingecko/error_rate_limited.json"))
                    .build(),
            )
            assertEquals(ApiError.RateLimited(19), errorOf { client().tokenInfo(Fixtures.MOON) })
        }

    @Test
    fun `a missing token is NotFound`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(404).body("""{"errors":[{"status":"404"}]}""").build())
            assertEquals(ApiError.NotFound, errorOf { client().tokenInfo(Fixtures.MOON) })
        }

    @Test
    fun `a body without attributes is Malformed`() =
        runTest {
            respond("malformed_info.json")
            val error = errorOf { client().tokenInfo(Fixtures.MOON) }
            assertEquals(ApiError.Malformed::class, error::class)
        }

    @Test
    fun `an unconfigured build says so instead of calling anything`() =
        runTest {
            val unconfigured = CoinGeckoClient(CoinGeckoConfig(""), http)
            assertEquals(ApiError.NotConfigured, errorOf { unconfigured.tokenInfo(Fixtures.MOON) })
            assertEquals(0, server.requestCount)
        }

    @Test
    fun `config never prints the key`() {
        val text = CoinGeckoConfig("https://x", CoinGeckoConfig.PRO_KEY_HEADER, "secret-value").toString()
        assertEquals(false, text.contains("secret-value"))
    }
}
