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
