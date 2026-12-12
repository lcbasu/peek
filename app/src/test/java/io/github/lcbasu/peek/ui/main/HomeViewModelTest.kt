package io.github.lcbasu.peek.ui.main

import io.github.lcbasu.peek.check.TokenChecker
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.solana.Holdings
import io.github.lcbasu.peek.data.solana.TokenBalance
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.FakeClock
import io.github.lcbasu.peek.testing.FakeChain
import io.github.lcbasu.peek.testing.FakeTokenData
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.MainDispatcherRule
import io.github.lcbasu.peek.testing.MemoryHistoryStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chain = FakeChain()
    private val data = FakeTokenData()
    private val clock = FakeClock(Fixtures.NOW_MILLIS)
    private val vm by lazy {
        HomeViewModel(chain, data, TokenChecker(data, chain, clock), MemoryHistoryStore(), clock)
    }
    private val dust = Fixtures.FROG

    private fun serveWallet() {
        chain.holdingsOf = {
            Holdings(
                sol = 24.9,
                tokens =
                    listOf(
                        TokenBalance(Fixtures.MOON, 1_200_000.0, 6),
                        TokenBalance(HomeViewModel.SKR, 18_400.0, 6),
                        TokenBalance(dust, 3.0, 6),
                    ),
            )
        }
        data.prices = {
            mapOf(
                HomeViewModel.SOL.value to 205.0,
                HomeViewModel.SKR.value to 0.018,
                Fixtures.MOON.value to 0.00041,
                dust.value to 0.01,
            )
        }
        data.info = { onlyMoon(it) { Fixtures.coinGecko("token_info_moon.json") } }
        data.pools = { onlyMoon(it) { Fixtures.coinGecko("pools_moon.json") } }
    }

    private fun <T> onlyMoon(
        token: SolanaAddress,
        fixture: () -> T,
    ): T = if (token == Fixtures.MOON) fixture() else throw ApiException(ApiError.NotFound)

    @Test
    fun `holdings are valued, sorted, rated, and dust is left out`() =
        runTest {
            serveWallet()
            vm.load(Fixtures.WALLET)
            val home = vm.home.value as HomeState.Holdings
            assertEquals(listOf("SOL", "MOON", HomeViewModel.SKR.short), home.rows.map { it.symbol })
            assertEquals(5_104.5 + 492.0 + 331.2, home.totalUsd, 0.01)
            val moon = home.rows[1]
            assertEquals("Thin pool · can freeze · can print", moon.summary)
            assertEquals(Severity.STOP, moon.severity)
            assertEquals(1, home.flagged)
            assertEquals(listOf("SKR", "SOL"), home.tickers.map { it.symbol })
        }

    @Test
    fun `a token that cannot be checked stays listed, unrated`() =
        runTest {
            serveWallet()
            vm.load(Fixtures.WALLET)
            val skr = (vm.home.value as HomeState.Holdings).rows.last()
            assertNull(skr.pill)
            assertEquals(331.2, skr.valueUsd, 0.01)
        }

    @Test
    fun `signed out shows prices and the weekly stats`() =
        runTest {
            data.prices = { mapOf(HomeViewModel.SOL.value to 205.0) }
            vm.load(null)
            val home = vm.home.value as HomeState.SignedOut
            assertEquals(listOf("SOL"), home.tickers.map { it.symbol })
            assertEquals(0, home.week.tokensChecked)
        }

    @Test
    fun `offline says so in plain words`() =
        runTest {
            chain.failWith = ApiError.Offline
            vm.load(Fixtures.WALLET)
            val failed = vm.home.value as HomeState.Failed
            assertTrue(failed.message.startsWith("You're offline."))
        }
}
