package io.github.lcbasu.peek.ui.sheet

import io.github.lcbasu.peek.check.CheckStep
import io.github.lcbasu.peek.check.TokenChecker
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.data.solana.AccountKind
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryVerdict
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.FakeClock
import io.github.lcbasu.peek.testing.FakeChain
import io.github.lcbasu.peek.testing.FakeTokenData
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.MainDispatcherRule
import io.github.lcbasu.peek.testing.MemoryHistoryStore
import io.github.lcbasu.peek.wallet.MemorySessionStore
import io.github.lcbasu.peek.wallet.WalletSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class SheetViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val data = FakeTokenData()
    private val chain = FakeChain()
    private val clock = FakeClock(Fixtures.NOW_MILLIS)
    private val history = MemoryHistoryStore()
    private val sessions = MemorySessionStore()

    private val vm by lazy {
        SheetViewModel(TokenChecker(data, chain, clock), history, sessions, chain, clock, ZoneId.of("UTC"))
    }

    private fun telegram(text: String) = SheetInput(text, CheckSource.TEXT_MENU, "Telegram")

    @Test
    fun `selected address shows loading, then the risky result`() =
        runTest(main.dispatcher) {
            val gate = CompletableDeferred<Unit>()
            data.serveMoon()
            val pools = data.pools
            data.pools = {
                gate.await()
                pools(it)
            }
            vm.start(telegram("CA ${Fixtures.MOON}"))
            runCurrent()
            val loading = vm.screen.value as SheetScreen.Loading
            assertEquals("Checking token…", loading.title)
            assertEquals("7xKp…pump · Solana", loading.subtitle)
            assertTrue(CheckStep.INFO in loading.done)
            assertFalse(CheckStep.POOLS in loading.done)
            gate.complete(Unit)
            runCurrent()
            val result = vm.screen.value as SheetScreen.Result
            assertEquals(5, result.ready.assessment.flagCount)
            assertNull(result.stale)
        }

    @Test
    fun `a finished check lands in history with its source app`() =
        runTest(main.dispatcher) {
            data.serveMoon()
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            val entry = history.entries.value.single()
            assertEquals("Telegram", entry.sourceApp)
            assertEquals(5, entry.flagCount)
        }

    @Test
    fun `signed in with a balance offers the position`() =
        runTest(main.dispatcher) {
            data.serveMoon()
            sessions.save(WalletSession(Fixtures.WALLET, "token", 0))
            chain.balances[Fixtures.MOON.value] = 1_200_000.0
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            val result = vm.screen.value as SheetScreen.Result
            assertEquals(492.0, result.position!!.worthUsd, 0.01)
            vm.openPosition()
            val holding = vm.screen.value as SheetScreen.Holding
            assertEquals(Fixtures.WALLET, holding.owner)
            assertTrue(vm.back())
            assertTrue(vm.screen.value is SheetScreen.Result)
            assertFalse(vm.back())
        }

    @Test
    fun `signed out never asks the chain for a balance`() =
        runTest(main.dispatcher) {
            data.serveMoon()
            chain.failWith = null
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            assertNull((vm.screen.value as SheetScreen.Result).position)
            vm.openPosition()
            assertTrue(vm.screen.value is SheetScreen.Result)
        }

    @Test
    fun `why loads its evidence`() =
        runTest(main.dispatcher) {
            data.serveMoon()
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            vm.openWhy()
            runCurrent()
            val why = vm.screen.value as SheetScreen.Why
            assertEquals(12, why.evidence!!.candles.size)
        }

    @Test
    fun `a wallet address shows the wallet sheet`() =
        runTest(main.dispatcher) {
            chain.kind = { AccountKind.Wallet }
            vm.start(telegram(Fixtures.WALLET.value))
            runCurrent()
            assertEquals(SheetScreen.Wallet(Fixtures.WALLET), vm.screen.value)
        }

    @Test
    fun `too new counts down from thirty and is remembered as not indexed`() =
        runTest(main.dispatcher) {
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            assertEquals(SheetScreen.TooNew(Fixtures.MOON, 30), vm.screen.value)
            advanceTimeBy(10_001)
            assertEquals(SheetScreen.TooNew(Fixtures.MOON, 20), vm.screen.value)
            assertEquals(HistoryVerdict.NOT_INDEXED, history.entries.value.single().verdict)
        }

    @Test
    fun `rate limited with nothing cached counts down, then retries`() =
        runTest(main.dispatcher) {
            data.info = { throw ApiException(ApiError.RateLimited(3)) }
            data.pools = { throw ApiException(ApiError.RateLimited(3)) }
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            assertEquals(SheetScreen.Busy(3), vm.screen.value)
            data.serveMoon()
            advanceTimeBy(3_001)
            runCurrent()
            assertTrue(vm.screen.value is SheetScreen.Result)
        }

    @Test
    fun `rate limited with an older answer shows it with a banner`() =
        runTest(main.dispatcher) {
            data.serveMoon()
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            clock.advance(41_000 + 60_000)
            data.pools = { throw ApiException(ApiError.RateLimited(19)) }
            vm.retry()
            runCurrent()
            val result = vm.screen.value as SheetScreen.Result
            assertEquals(StaleBanner(ageMillis = 101_000, secondsLeft = 19), result.stale)
            advanceTimeBy(1_001)
            assertEquals(18, (vm.screen.value as SheetScreen.Result).stale!!.secondsLeft)
            // Let the scheduled retry succeed so no countdown outlives the test.
            data.serveMoon()
        }

    @Test
    fun `offline shows the last check of that token from history`() =
        runTest(main.dispatcher) {
            val yesterday = Fixtures.NOW_MILLIS - (11 * 3_600_000L + 55 * 60_000L + 44_000L)
            history.record(
                HistoryEntry(
                    address = Fixtures.MOON.value,
                    name = "Moon Cat",
                    symbol = "MOON",
                    source = CheckSource.TEXT_MENU,
                    checkedAtMillis = yesterday,
                    verdict = HistoryVerdict.CHECKED,
                    flagCount = 2,
                ),
            )
            chain.failWith = ApiError.Offline
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            val offline = vm.screen.value as SheetScreen.Offline
            assertEquals("MOON", offline.last?.symbol)
            assertEquals("Yesterday 21:17", offline.lastSeen)
        }

    @Test
    fun `offline with no history still explains itself`() =
        runTest(main.dispatcher) {
            chain.failWith = ApiError.Offline
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            assertEquals(SheetScreen.Offline(null, null), vm.screen.value)
        }

    @Test
    fun `a ticker with several tokens shows the pick list, and picking checks it`() =
        runTest(main.dispatcher) {
            data.search = { Fixtures.coinGecko("search_moon.json") }
            vm.start(telegram("\$MOON next 100x"))
            runCurrent()
            val pick = vm.screen.value as SheetScreen.Pick
            assertEquals(3, pick.options.size)
            data.serveMoon()
            vm.pick(pick.options.first { it.address == Fixtures.MOON })
            runCurrent()
            assertTrue(vm.screen.value is SheetScreen.Result)
        }

    @Test
    fun `text without an address says what to select`() =
        runTest(main.dispatcher) {
            vm.start(telegram("is LP actually burned? checking"))
            assertEquals(SheetScreen.NoAddress(Unreadable.NOTHING_FOUND), vm.screen.value)
            vm.start(telegram("0xdac17f958d2ee523a2206206994597c13d831ec7"))
            assertEquals(SheetScreen.NoAddress(Unreadable.EVM_ADDRESS), vm.screen.value)
            vm.clipboardEmpty()
            assertEquals(SheetScreen.NoAddress(Unreadable.CLIPBOARD_EMPTY), vm.screen.value)
        }

    @Test
    fun `a misconfigured build says how to fix it`() =
        runTest(main.dispatcher) {
            data.info = { throw ApiException(ApiError.NotConfigured) }
            data.pools = { throw ApiException(ApiError.NotConfigured) }
            vm.start(telegram(Fixtures.MOON.value))
            runCurrent()
            val problem = vm.screen.value as SheetScreen.Problem
            assertTrue(problem.message.contains("peek.workerUrl"))
        }
}
