package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.SampleReports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvidenceTest {
    private val hour = 3_600_000L

    @Test
    fun `trades are bucketed by hour, oldest first`() {
        val now = Fixtures.NOW_MILLIS
        val trades =
            listOf(
                Trade(now - 10_000, TradeKind.SELL, 10.0),
                Trade(now - 20_000, TradeKind.BUY, 10.0),
                Trade(now - 2 * hour - 1, TradeKind.SELL, 10.0),
                Trade(now - 7 * hour, TradeKind.SELL, 10.0),
                Trade(now + hour, TradeKind.BUY, 10.0),
            )
        val flow = EvidenceBuilder.hourlyFlow(trades, now)
        assertEquals(listOf(5, 4, 3, 2, 1, 0), flow.map { it.hoursAgo })
        assertEquals(FlowBucket(0, buys = 1, sells = 1), flow.last())
        assertEquals(FlowBucket(2, buys = 0, sells = 1), flow[3])
        assertEquals(3, flow.sumOf { it.buys + it.sells })
    }

    @Test
    fun `impact curve rises with sell size and stops at a tenth of the pool`() {
        val curve = EvidenceBuilder.impactCurve(9_412.0)
        assertEquals(listOf(50.0, 100.0, 200.0, 400.0, 800.0), curve.map { it.sellUsd })
        assertTrue(curve.zipWithNext().all { (a, b) -> b.drop > a.drop })
        assertEquals(emptyList<ImpactPoint>(), EvidenceBuilder.impactCurve(0.0))
    }

    @Test
    fun `evidence takes peak from candles and now from the report`() {
        val candles = listOf(Candle(1, high = 0.00083, close = 0.0008), Candle(2, high = 0.0005, close = 0.00041))
        val evidence = EvidenceBuilder.build(SampleReports.moon, candles, Fixtures.NOW_MILLIS)
        assertEquals(0.00083, evidence.peakUsd!!, 1e-12)
        assertEquals(0.00041, evidence.nowUsd!!, 1e-12)
        assertEquals(EvidenceBuilder.FLOW_HOURS, evidence.flow.size)
    }
}
