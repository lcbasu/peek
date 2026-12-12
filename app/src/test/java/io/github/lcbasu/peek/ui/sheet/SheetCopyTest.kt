package io.github.lcbasu.peek.ui.sheet

import io.github.lcbasu.peek.check.NotATokenReason
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.SampleReports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetCopyTest {
    @Test
    fun `meta line reads like the mock`() {
        val meta = SheetCopy.meta(SampleReports.moon, Fixtures.NOW_MILLIS)
        assertEquals("Pool 3 h old · 1,284 holders · score 21/100", meta)
    }

    @Test
    fun `meta leaves out what is unknown`() {
        val report = SampleReports.moon.copy(holders = null, gtScore = null)
        assertEquals("Pool 3 h old", SheetCopy.meta(report, Fixtures.NOW_MILLIS))
    }

    @Test
    fun `why card splits the top 10 into pools and people, and names the largest owner`() {
        val wsol = SampleReports.wsolHolders
        assertEquals("Of the top 10: pools and exchanges 31%, people 29%", SheetCopy.topTenSplit(wsol))
        assertEquals("Largest owner: AVzP…QK49 8.9%", SheetCopy.largest(wsol))
    }

    @Test
    fun `why card without labelled pools keeps the plain largest line`() {
        val moon = SampleReports.moon.holders!!
        assertNull(SheetCopy.topTenSplit(moon))
        assertEquals("Largest: dUqY…hwEU 22.0%", SheetCopy.largest(moon))
    }

    @Test
    fun `price change prefers the hour, falls back to the day`() {
        assertEquals("−12.4% 1h" to true, SheetCopy.change(SampleReports.moon.pool))
        val dayOnly = SampleReports.moon.pool!!.copy(priceChangeH1 = null, priceChangeH24 = 2.1)
        assertEquals("+2.1% 24h" to false, SheetCopy.change(dayOnly))
        assertNull(SheetCopy.change(SampleReports.kite.pool))
    }

    @Test
    fun `why pill names the flags instead of a bare number`() {
        assertEquals("No flags", SheetCopy.flags(0))
        assertEquals("1 flag", SheetCopy.flags(1))
        assertEquals("4 flags", SheetCopy.flags(4))
    }

    @Test
    fun `stale banner and countdown copy`() {
        assertEquals(
            "CoinGecko is busy. Showing the check from 41 s ago. Retrying in 19 s.",
            SheetCopy.stale(StaleBanner(41_000, 19)),
        )
        assertEquals("Check again in 30 s", SheetCopy.checkAgain(30))
        assertEquals("Check again", SheetCopy.checkAgain(0))
    }

    @Test
    fun `every problem says what to do`() {
        listOf(
            ApiError.NotConfigured,
            ApiError.Unauthorized,
            ApiError.PlanRestricted,
            ApiError.Timeout,
            ApiError.Server(500),
            ApiError.Malformed("x"),
            ApiError.BadRequest(400),
        ).forEach { assertTrue(it.toString(), SheetCopy.problem(it).isNotBlank()) }
    }

    @Test
    fun `every not-a-token reason has a title and a reason`() {
        NotATokenReason.entries.forEach { reason ->
            val (title, body) = SheetCopy.notToken(reason)
            assertTrue(title.endsWith("."))
            assertTrue(body.isNotBlank())
        }
        Unreadable.entries.forEach { assertTrue(SheetCopy.unreadable(it).first.isNotBlank()) }
    }
}
