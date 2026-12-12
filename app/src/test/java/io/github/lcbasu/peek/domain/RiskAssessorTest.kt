package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.SampleReports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RiskAssessorTest {
    private fun textOf(
        assessment: Assessment,
        kind: FactKind,
    ) = assessment.facts.single { it.kind == kind }.text

    @Test
    fun `risky token reads like the mock sheet`() {
        val assessment = RiskAssessor.assess(SampleReports.moon)
        assertEquals("Thin pool: $9.4k. Selling $200 drops the price 8%.", textOf(assessment, FactKind.LIQUIDITY))
        assertEquals("The issuer can freeze your tokens.", textOf(assessment, FactKind.FREEZE))
        assertEquals("The issuer can print more.", textOf(assessment, FactKind.MINT))
        assertEquals("10 wallets hold 61%. One holds 22%.", textOf(assessment, FactKind.HOLDERS))
        assertEquals("Sellers outnumber buyers 3 to 1 this hour.", textOf(assessment, FactKind.FLOW))
        assertEquals(5, assessment.flagCount)
        assertEquals("5 things to know", assessment.headline)
        assertEquals("5 flags", assessment.pill)
        assertEquals(Severity.STOP, assessment.severity)
        assertEquals("Thin pool · can freeze · can print", assessment.summary)
    }

    @Test
    fun `bold words match the mock sheet`() {
        val emphasis = RiskAssessor.assess(SampleReports.moon).facts.associate { it.kind to it.emphasis }
        assertEquals("$9.4k", emphasis[FactKind.LIQUIDITY])
        assertEquals("can freeze", emphasis[FactKind.FREEZE])
        assertEquals("can print more", emphasis[FactKind.MINT])
        assertEquals("61%", emphasis[FactKind.HOLDERS])
        assertEquals("3 to 1", emphasis[FactKind.FLOW])
    }

    @Test
    fun `facts carry their CoinGecko source`() {
        val assessment = RiskAssessor.assess(SampleReports.moon)
        assertEquals(
            "reserve_in_usd 9,412 · Raydium CPMM",
            assessment.facts.single { it.kind == FactKind.LIQUIDITY }.source,
        )
        val flow = assessment.facts.single { it.kind == FactKind.FLOW }
        assertEquals("transactions.h1 sells 126 · buys 41", flow.source)
    }

    @Test
    fun `safe token reads like the mock sheet`() {
        val assessment = RiskAssessor.assess(SampleReports.kite)
        assertEquals("Deep pool: $4.2M. Selling $1,000 moves the price 0.1%.", textOf(assessment, FactKind.LIQUIDITY))
        assertEquals("No one can freeze your tokens.", textOf(assessment, FactKind.FREEZE))
        assertEquals("No one can print more.", textOf(assessment, FactKind.MINT))
        assertEquals("10 wallets hold 18%, across 48,210 holders.", textOf(assessment, FactKind.HOLDERS))
        assertEquals("Buyers and sellers about even this hour.", textOf(assessment, FactKind.FLOW))
        assertEquals("Nothing unusual", assessment.headline)
        assertEquals("None of the five usual red flags. Not a promise.", assessment.subline)
        assertEquals("Clear", assessment.pill)
        assertEquals("Deep pool · fixed supply", assessment.summary)
    }

    @Test
    fun `honeypot leads the list when reported`() {
        val report =
            SampleReports.build(Fixtures.MOON, "token_info_honeypot.json", "pools_moon.json")
        val assessment = RiskAssessor.assess(report)
        assertEquals(FactKind.HONEYPOT, assessment.facts.first().kind)
        assertEquals("10 wallets hold 92%.", textOf(assessment, FactKind.HOLDERS))
        assertEquals(Severity.STOP, assessment.facts.single { it.kind == FactKind.HOLDERS }.severity)
    }

    @Test
    fun `wrapped SOL's pools are not owners, so it raises no holder alarm`() {
        // Regression: the live release read "10 wallets hold 60%. One holds 30%." and flagged it.
        val fact = RiskAssessor.holders(SampleReports.wsolHolders)!!
        assertEquals(Severity.CLEAR, fact.severity)
        assertEquals("10 wallets hold 60%, but 31% of that is pools and exchanges; people hold 29%.", fact.text)
        assertEquals("spread out", fact.short)
        assertNull(fact.emphasis)
        assertEquals("holders.distribution_percentage.top_10 59.5415 · top_holders pools 31.4797", fact.source)
    }

    @Test
    fun `a concentrated token with no labelled pools keeps its alarm`() {
        val fact = RiskAssessor.holders(SampleReports.pumpHolders)!!
        assertEquals(Severity.LOOK, fact.severity)
        assertEquals("10 wallets hold 60%. One holds 28%.", fact.text)
        assertEquals("60%", fact.emphasis)
        assertEquals("top 10 hold 60%", fact.short)
        assertEquals("holders.distribution_percentage.top_10 59.7439", fact.source)
    }

    @Test
    fun `people's share over the line still alarms, naming the largest owner, not the pool`() {
        val fact = RiskAssessor.holders(SampleReports.wsolHolders.copy(top10Percent = 72.0))!!
        assertEquals(Severity.LOOK, fact.severity)
        assertEquals(
            "10 wallets hold 72%, but 31% of that is pools and exchanges; people hold 41%. One holds 9%.",
            fact.text,
        )
        assertEquals("people hold 41%", fact.emphasis)
        assertEquals("people hold 41%", fact.short)
    }

    @Test
    fun `people holding most of the supply is a stop even with a pool in the top 10`() {
        val pump = SampleReports.pumpHolders
        val pooledLast = pump.top.mapIndexed { i, h -> if (i == pump.top.lastIndex) h.copy(pooled = true) else h }
        val fact = RiskAssessor.holders(pump.copy(top10Percent = 95.0, top = pooledLast))!!
        assertEquals(Severity.STOP, fact.severity)
        assertEquals(
            "10 wallets hold 95%, but 2% of that is pools and exchanges; people hold 93%. One holds 28%.",
            fact.text,
        )
    }

    @Test
    fun `people's share decides the band at the exact thresholds`() {
        val pooled = SampleReports.wsolHolders.pooledPercent
        fun severityAt(people: Double) =
            RiskAssessor.holders(
                SampleReports.wsolHolders.copy(
                    top10Percent =
                        people + pooled,
                ),
            )!!.severity
        assertEquals(Severity.CLEAR, severityAt(RiskAssessor.CONCENTRATED_TOP10_PERCENT - 0.01))
        assertEquals(Severity.LOOK, severityAt(RiskAssessor.CONCENTRATED_TOP10_PERCENT))
        assertEquals(Severity.STOP, severityAt(RiskAssessor.CAPTURED_TOP10_PERCENT))
    }

    @Test
    fun `a pool share that rounds to 0 percent goes unmentioned`() {
        val pump = SampleReports.pumpHolders
        val tiny = pump.copy(
            top = pump.top.mapIndexed { i, h ->
                if (i ==
                    9
                ) {
                    h.copy(percent = 0.3, pooled = true)
                } else {
                    h
                }
            },
        )
        assertEquals("10 wallets hold 60%. One holds 28%.", RiskAssessor.holders(tiny)!!.text)
    }

    @Test
    fun `unknown authorities are flagged, not assumed safe`() {
        val report = SampleReports.kite.copy(mintAuthority = Authority.UNKNOWN, freezeAuthority = Authority.UNKNOWN)
        val assessment = RiskAssessor.assess(report)
        assertEquals(2, assessment.flagCount)
        assertEquals(Severity.LOOK, assessment.severity)
    }

    @Test
    fun `no pool and no holders leaves only the authority facts`() {
        val report = SampleReports.kite.copy(pool = null, holders = null)
        assertEquals(listOf(FactKind.FREEZE, FactKind.MINT), RiskAssessor.assess(report).facts.map { it.kind })
    }

    @Test
    fun `one flag reads singular`() {
        val report = SampleReports.kite.copy(freezeAuthority = Authority.ACTIVE)
        val assessment = RiskAssessor.assess(report)
        assertEquals("1 thing to know", assessment.headline)
        assertEquals("1 flag", assessment.pill)
        assertEquals("Can freeze", assessment.summary)
    }

    @Test
    fun `flow covers quiet, one-sided and buyer-led hours`() {
        assertEquals("Barely any trades this hour.", RiskAssessor.flow(TradeCounts(3, 4)).text)
        assertEquals("Only sellers this hour: 12 sells, no buys.", RiskAssessor.flow(TradeCounts(0, 12)).text)
        assertEquals("Only buyers this hour: 12 buys, no sells.", RiskAssessor.flow(TradeCounts(12, 0)).text)
        assertEquals("Buyers outnumber sellers 3 to 1 this hour.", RiskAssessor.flow(TradeCounts(90, 30)).text)
        assertEquals(Severity.LOOK, RiskAssessor.flow(TradeCounts(0, 12)).severity)
        assertNull(RiskAssessor.flow(TradeCounts(90, 30)).emphasis)
    }

    @Test
    fun `exactly twice as many sellers is not yet heavy selling`() {
        assertEquals(Severity.CLEAR, RiskAssessor.flow(TradeCounts(20, 40)).severity)
        assertEquals(Severity.LOOK, RiskAssessor.flow(TradeCounts(20, 41)).severity)
    }
}
