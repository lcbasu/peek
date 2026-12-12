package io.github.lcbasu.peek.check

import app.cash.turbine.test
import io.github.lcbasu.peek.core.AddressHint
import io.github.lcbasu.peek.core.CheckTarget
import io.github.lcbasu.peek.data.solana.AccountKind
import io.github.lcbasu.peek.domain.FactKind
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.FakeClock
import io.github.lcbasu.peek.testing.FakeChain
import io.github.lcbasu.peek.testing.FakeTokenData
import io.github.lcbasu.peek.testing.Fixtures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenCheckerTest {
    private val data = FakeTokenData()
    private val chain = FakeChain()
    private val clock = FakeClock(Fixtures.NOW_MILLIS)
    private val checker = TokenChecker(data, chain, clock)

    private fun moon() = CheckTarget.Address(Fixtures.MOON)

    private suspend fun Flow<CheckEvent>.outcome(): CheckOutcome =
        (toList().last() as CheckEvent.Finished).outcome

    @Test
    fun `risky token ticks every step and ends ready`() =
        runTest {
            data.serveMoon()
            val events = checker.check(moon()).toList()
            assertEquals(CheckEvent.Checking(Fixtures.MOON), events.first())
            val steps = events.filterIsInstance<CheckEvent.StepDone>().map { it.step }.toSet()
            assertEquals(CheckStep.entries.toSet(), steps)
            val ready = (events.last() as CheckEvent.Finished).outcome as CheckOutcome.Ready
            assertEquals("MOON", ready.report.token.symbol)
            assertEquals(5, ready.assessment.flagCount)
            assertNull(ready.stale)
        }

    @Test
    fun `the finished event is always last`() =
        runTest {
            data.serveKite()
            checker.check(CheckTarget.Address(Fixtures.KITE)).test {
                assertEquals(CheckEvent.Checking(Fixtures.KITE), awaitItem())
                var item = awaitItem()
                while (item is CheckEvent.StepDone) item = awaitItem()
                assertTrue(item is CheckEvent.Finished)
                awaitComplete()
            }
        }

    @Test
    fun `a wallet is called a wallet without asking CoinGecko`() =
        runTest {
            chain.kind = { AccountKind.Wallet }
            val outcome = checker.check(CheckTarget.Address(Fixtures.WALLET)).outcome()
            assertEquals(CheckOutcome.IsWallet(Fixtures.WALLET), outcome)
            assertTrue(data.calls.isEmpty())
        }

    @Test
    fun `a token account is checked as its mint`() =
        runTest {
            data.serveMoon()
            chain.kind = { AccountKind.TokenAccount(Fixtures.MOON) }
            val outcome = checker.check(CheckTarget.Address(Fixtures.WALLET)).outcome() as CheckOutcome.Ready
            assertEquals(Fixtures.MOON, outcome.report.token.address)
        }

    @Test
    fun `a pool address resolves to its token`() =
        runTest {
            data.poolLookup = { Fixtures.coinGecko("pool_frog.json") }
            data.info = { Fixtures.coinGecko("token_info_sparse.json") }
            data.pools = { Fixtures.coinGecko("pools_moon.json") }
            val target = CheckTarget.Address(Fixtures.address(Fixtures.FROG_POOL), AddressHint.POOL)
            val events = checker.check(target).toList()
            assertEquals(CheckEvent.Checking(Fixtures.FROG), events.first())
        }

    @Test
    fun `a program-owned account goes through the pool lookup`() =
        runTest {
            chain.kind = { AccountKind.ProgramOwned("CPMMoo8L3F4NbTegBCKVNunggL7H1ZpdTHKxQB5qKP1C") }
            data.poolLookup = { throw ApiException(ApiError.NotFound) }
            val outcome = checker.check(moon()).outcome()
            assertEquals(CheckOutcome.NotAToken(Fixtures.MOON, NotATokenReason.UNKNOWN_ACCOUNT), outcome)
        }

    @Test
    fun `an empty address is not a token, unless a mint link says it is`() =
        runTest {
            chain.kind = { AccountKind.Missing }
            assertEquals(
                CheckOutcome.NotAToken(Fixtures.MOON, NotATokenReason.EMPTY_ADDRESS),
                checker.check(moon()).outcome(),
            )
            assertEquals(
                CheckOutcome.NotIndexed(Fixtures.MOON),
                checker.check(CheckTarget.Address(Fixtures.MOON, AddressHint.MINT)).outcome(),
            )
        }

    @Test
    fun `a program is not a token`() =
        runTest {
            chain.kind = { AccountKind.Program }
            val outcome = checker.check(moon()).outcome()
            assertEquals(CheckOutcome.NotAToken(Fixtures.MOON, NotATokenReason.PROGRAM), outcome)
        }

    @Test
    fun `no pool yet is not indexed`() =
        runTest {
            data.info = { Fixtures.coinGecko("token_info_moon.json") }
            data.pools = { Fixtures.coinGecko("pools_empty.json") }
            assertEquals(CheckOutcome.NotIndexed(Fixtures.MOON), checker.check(moon()).outcome())
        }

    @Test
    fun `404 everywhere is not indexed, not an error`() =
        runTest {
            assertEquals(CheckOutcome.NotIndexed(Fixtures.MOON), checker.check(moon()).outcome())
        }

    @Test
    fun `rpc trouble does not block a check`() =
        runTest {
            data.serveMoon()
            chain.failWith = ApiError.Server(503)
            assertTrue(checker.check(moon()).outcome() is CheckOutcome.Ready)
        }

    @Test
    fun `offline fails fast with the token it was checking`() =
        runTest {
            chain.failWith = ApiError.Offline
            assertEquals(CheckOutcome.Failed(ApiError.Offline, null), checker.check(moon()).outcome())
            chain.failWith = null
            data.info = { throw ApiException(ApiError.Offline) }
            data.pools = { throw ApiException(ApiError.Offline) }
            assertEquals(CheckOutcome.Failed(ApiError.Offline, Fixtures.MOON), checker.check(moon()).outcome())
        }

    @Test
    fun `rate limited with nothing cached is a failure with the wait`() =
        runTest {
            data.info = { throw ApiException(ApiError.RateLimited(19)) }
            data.pools = { throw ApiException(ApiError.RateLimited(19)) }
            val outcome = checker.check(moon()).outcome()
            assertEquals(CheckOutcome.Failed(ApiError.RateLimited(19), Fixtures.MOON), outcome)
        }

    @Test
    fun `rate limited with an older answer shows it, marked stale`() =
        runTest {
            data.serveMoon()
            checker.check(moon()).outcome()
            clock.advance(61_000)
            data.pools = { throw ApiException(ApiError.RateLimited(19)) }
            val outcome = checker.check(moon()).outcome() as CheckOutcome.Ready
            assertEquals(Staleness(ageMillis = 61_000, retryAfterSeconds = 19), outcome.stale)
            assertEquals("MOON", outcome.report.token.symbol)
        }

    @Test
    fun `a re-check within a minute is served from cache`() =
        runTest {
            data.serveMoon()
            checker.check(moon()).outcome()
            val callsAfterFirst = data.calls.size
            clock.advance(30_000)
            assertTrue(checker.check(moon()).outcome() is CheckOutcome.Ready)
            assertEquals(callsAfterFirst, data.calls.size)
        }

    @Test
    fun `missing top holders still gives a holder fact from token info`() =
        runTest {
            data.serveMoon()
            data.holders = { throw ApiException(ApiError.PlanRestricted) }
            val ready = checker.check(moon()).outcome() as CheckOutcome.Ready
            val holders = ready.assessment.facts.single { it.kind == FactKind.HOLDERS }
            assertEquals("10 wallets hold 61%.", holders.text)
        }

    @Test
    fun `failed trades only empty the Why chart`() =
        runTest {
            data.serveMoon()
            data.tradeList = { throw ApiException(ApiError.Server(500)) }
            val ready = checker.check(moon()).outcome() as CheckOutcome.Ready
            assertTrue(ready.report.trades.isEmpty())
        }

    @Test
    fun `a shared ticker lists every token with that symbol, deepest first`() =
        runTest {
            data.search = { Fixtures.coinGecko("search_moon.json") }
            val target = CheckTarget.Ticker("MOON", addressesInText = setOf(Fixtures.MOON))
            val pick = checker.check(target).outcome() as CheckOutcome.PickToken
            assertEquals("MOON", pick.symbol)
            assertEquals(listOf(Fixtures.MOON_BASE, Fixtures.MOON, Fixtures.MOONSHOT), pick.options.map { it.address })
            assertEquals(212_000.0, pick.options.first().reserveUsd, 0.0)
            assertEquals(listOf(false, true, false), pick.options.map { it.matchesText })
        }

    @Test
    fun `an unknown ticker says so`() =
        runTest {
            data.search = { Fixtures.coinGecko("pools_empty.json") }
            assertEquals(CheckOutcome.NoSuchTicker("ZZZ"), checker.check(CheckTarget.Ticker("ZZZ")).outcome())
        }

    @Test
    fun `a unique ticker goes straight to the check`() =
        runTest {
            data.search = { Fixtures.coinGecko("search_frog_folded.json") }
            data.info = { Fixtures.coinGecko("token_info_sparse.json") }
            data.pools = { Fixtures.coinGecko("pools_moon.json") }
            val events = checker.check(CheckTarget.Ticker("FROG")).toList()
            assertEquals(CheckEvent.Checking(Fixtures.FROG), events.first())
        }

    @Test
    fun `a lower-cased dexscreener pair is matched case-insensitively`() =
        runTest {
            data.search = { Fixtures.coinGecko("search_frog_folded.json") }
            val events = checker.check(CheckTarget.CaseFoldedAddress(Fixtures.FROG_POOL.lowercase())).toList()
            assertEquals(CheckEvent.Checking(Fixtures.FROG), events.first())
        }

    @Test
    fun `an unmatched lower-cased pair is not a token`() =
        runTest {
            data.search = { Fixtures.coinGecko("pools_empty.json") }
            assertEquals(
                CheckOutcome.NotAToken(null, NotATokenReason.UNKNOWN_ACCOUNT),
                checker.check(CheckTarget.CaseFoldedAddress("abc")).outcome(),
            )
        }

    @Test
    fun `evidence works with or without candles`() =
        runTest {
            data.serveMoon()
            val ready = checker.check(moon()).outcome() as CheckOutcome.Ready
            assertEquals(12, checker.evidence(ready.report).candles.size)
            data.candles = { throw ApiException(ApiError.PlanRestricted) }
            assertTrue(checker.evidence(ready.report).candles.isEmpty())
        }

    @Test
    fun `last known answer is available after a check`() =
        runTest {
            data.serveMoon()
            checker.check(moon()).outcome()
            assertEquals("MOON", checker.lastKnown(Fixtures.MOON)?.token?.symbol)
            assertNull(checker.lastKnown(Fixtures.KITE))
        }
}
