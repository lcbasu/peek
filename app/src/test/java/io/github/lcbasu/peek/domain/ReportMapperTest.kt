package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.data.coingecko.HolderDto
import io.github.lcbasu.peek.data.coingecko.OhlcvResponse
import io.github.lcbasu.peek.data.coingecko.PoolListResponse
import io.github.lcbasu.peek.data.coingecko.PoolResponse
import io.github.lcbasu.peek.data.coingecko.TokenInfoResponse
import io.github.lcbasu.peek.data.coingecko.TopHoldersAttributes
import io.github.lcbasu.peek.data.coingecko.TopHoldersData
import io.github.lcbasu.peek.data.coingecko.TopHoldersResponse
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.SampleReports
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportMapperTest {
    @Test
    fun `authority strings map to three explicit states`() {
        assertEquals(Authority.ACTIVE, ReportMapper.authority("yes"))
        assertEquals(Authority.ACTIVE, ReportMapper.authority("9wFFyRfZBsuAha4YcuxcXLKwMxJR43S7fPfQLusDBzvT"))
        assertEquals(Authority.NONE, ReportMapper.authority("no"))
        assertEquals(Authority.NONE, ReportMapper.authority("NO"))
        assertEquals(Authority.UNKNOWN, ReportMapper.authority(null))
        assertEquals(Authority.UNKNOWN, ReportMapper.authority(""))
    }

    @Test
    fun `honeypot is boolean or unknown`() {
        assertEquals(Honeypot.YES, ReportMapper.honeypot(JsonPrimitive(true)))
        assertEquals(Honeypot.NO, ReportMapper.honeypot(JsonPrimitive(false)))
        assertEquals(Honeypot.UNKNOWN, ReportMapper.honeypot(JsonPrimitive("unknown")))
        assertEquals(Honeypot.UNKNOWN, ReportMapper.honeypot(null))
    }

    @Test
    fun `moon report carries identity, pool and holders from the fixtures`() {
        val report = SampleReports.moon
        assertEquals("MOON", report.token.symbol)
        assertEquals("Moon Cat", report.token.name)
        val pool = report.pool!!
        assertEquals(Fixtures.MOON_POOL, pool.address)
        assertEquals("Raydium CPMM", pool.dexName)
        assertEquals(9_412.07, pool.reserveUsd, 0.001)
        assertTrue(pool.tokenIsBase)
        assertEquals(0.00041, pool.priceUsd!!, 1e-12)
        assertEquals(-12.4, pool.priceChangeH1!!, 1e-9)
        assertEquals(TradeCounts(41, 126), pool.tradesH1)
        assertEquals(1_284L, report.holders!!.count)
        assertEquals(22.0, report.holders!!.largest!!.percent, 1e-9)
        assertEquals(18, report.trades.size)
    }

    @Test
    fun `deepest pool wins over the busiest`() {
        // pools_moon.json lists a $9.4k pool and an $812 pool.
        assertEquals(9_412.07, SampleReports.moon.pool!!.reserveUsd, 0.001)
    }

    @Test
    fun `a token on the quote side takes its own price and no base-token change`() {
        val pool = SampleReports.kite.pool!!
        assertFalse(pool.tokenIsBase)
        assertEquals(0.8312, pool.priceUsd!!, 1e-9)
        assertNull(pool.priceChangeH24)
        assertEquals("Orca Whirlpool", pool.dexName)
    }

    @Test
    fun `holder bands are labelled and ordered`() {
        val labels = SampleReports.moon.holders!!.bands.map { it.label }
        assertEquals(listOf("Top 10", "11–20", "21–40", "Rest"), labels)
    }

    @Test
    fun `sparse info with numeric shares and nulls still maps`() {
        val info = Fixtures.coinGecko<TokenInfoResponse>("token_info_sparse.json").data.attributes
        val holders = ReportMapper.holders(info.holders, null)!!
        assertEquals(54.0, holders.top10Percent!!, 0.0)
        assertNull(holders.count)
        assertEquals(Authority.UNKNOWN, ReportMapper.authority(info.mintAuthority))
        assertEquals(Authority.ACTIVE, ReportMapper.authority(info.freezeAuthority))
        val identity = ReportMapper.identity(Fixtures.FROG, info, emptyList())
        assertEquals("FROG", identity.name)
    }

    @Test
    fun `pool, exchange and program labels are pooled, owner labels are not`() {
        listOf("LP", "lp", "Raydium AMM", "Orca Whirlpool", "Binance 2", "Program vault", "Meteora DLMM pool")
            .forEach { assertTrue(it, ReportMapper.pooled(it)) }
        listOf(null, "", "Wallet 3", "\"PoorGoat_\" on Fomo", "Help", "Alpha")
            .forEach { assertFalse(it.toString(), ReportMapper.pooled(it)) }
    }

    @Test
    fun `wrapped SOL top holders keep rank order and mark both LPs`() {
        val holders = SampleReports.wsolHolders
        assertEquals(10, holders.top.size)
        assertEquals("5Q544fKrFoe6tsEbD7S8EmxGTJYAKtTVhAW5Q5pge4j1", holders.top.first().address)
        assertEquals(listOf(0, 9), holders.top.indices.filter { holders.top[it].pooled })
        assertEquals(31.4797, holders.pooledPercent, 1e-9)
        assertEquals(59.5415 - 31.4797, holders.peoplePercent!!, 1e-9)
        assertEquals("AVzP2GeRmqGphJsMxWoqjpUifPpCret7LqWhD8NWQK49", holders.largest!!.address)
    }

    @Test
    fun `only ranks 1 to 10 count, in rank order, whatever order they arrive in`() {
        fun holder(rank: Int) =
            HolderDto(
                rank,
                "addr$rank",
                if (rank ==
                    11
                ) {
                    "LP"
                } else {
                    null
                },
                percentage = JsonPrimitive("1.0"),
            )
        val response = TopHoldersResponse(TopHoldersData(TopHoldersAttributes((11 downTo 1).map { holder(it) })))
        val holders = ReportMapper.holders(null, response)!!
        assertEquals((1..10).map { "addr$it" }, holders.top.map { it.address })
        assertEquals(0.0, holders.pooledPercent, 0.0)
    }

    @Test
    fun `pools larger than the top 10 band never leave a negative people share`() {
        val holders = SampleReports.wsolHolders.copy(top10Percent = 20.0)
        assertEquals(0.0, holders.peoplePercent!!, 0.0)
    }

    @Test
    fun `no holder data at all is null, not an empty summary`() {
        assertNull(ReportMapper.holders(null, null))
    }

    @Test
    fun `a pool resolves to its token, skipping SOL and stablecoins`() {
        val frog = Fixtures.coinGecko<PoolResponse>("pool_frog.json").data
        assertEquals(Fixtures.FROG, ReportMapper.tokenOfPool(frog))
        val kitePool = Fixtures.coinGecko<PoolListResponse>("pools_kite.json").data.single()
        assertEquals(Fixtures.KITE, ReportMapper.tokenOfPool(kitePool))
    }

    @Test
    fun `ids that are not solana addresses are ignored`() {
        assertNull(ReportMapper.addressOf("eth_0xdac17f958d2ee523a2206206994597c13d831ec7"))
        assertNull(ReportMapper.addressOf(null))
        assertEquals(Fixtures.MOON, ReportMapper.addressOf("solana_${Fixtures.MOON}"))
    }

    @Test
    fun `candles come oldest first with high and close`() {
        val candles = ReportMapper.candles(Fixtures.coinGecko<OhlcvResponse>("ohlcv_moon.json"))
        assertEquals(12, candles.size)
        assertTrue(candles.zipWithNext().all { (a, b) -> a.atMillis < b.atMillis })
        assertEquals(0.00041, candles.last().close, 1e-12)
    }

    @Test
    fun `bad timestamps parse to null`() {
        assertNull(ReportMapper.parseTime("yesterday"))
        assertEquals(0L, ReportMapper.parseTime("1970-01-01T00:00:00Z"))
    }
}
