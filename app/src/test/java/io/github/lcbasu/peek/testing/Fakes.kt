package io.github.lcbasu.peek.testing

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.OhlcvResponse
import io.github.lcbasu.peek.data.coingecko.PoolListResponse
import io.github.lcbasu.peek.data.coingecko.PoolResponse
import io.github.lcbasu.peek.data.coingecko.TokenDataSource
import io.github.lcbasu.peek.data.coingecko.TokenInfoResponse
import io.github.lcbasu.peek.data.coingecko.TopHoldersResponse
import io.github.lcbasu.peek.data.coingecko.TradesResponse
import io.github.lcbasu.peek.data.solana.AccountKind
import io.github.lcbasu.peek.data.solana.ChainReader
import io.github.lcbasu.peek.data.solana.Holdings
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException

private fun missing(): Nothing = throw ApiException(ApiError.NotFound)

/** CoinGecko stand-in: every endpoint 404s until a test sets it. Records each call. */
class FakeTokenData : TokenDataSource {
    val calls = mutableListOf<String>()

    private suspend fun <T> record(
        name: String,
        block: suspend () -> T,
    ): T {
        calls += name
        return block()
    }

    var info: suspend (SolanaAddress) -> TokenInfoResponse = { missing() }
    var pools: suspend (SolanaAddress) -> PoolListResponse = { missing() }
    var poolLookup: suspend (String) -> PoolResponse = { missing() }
    var holders: suspend (SolanaAddress) -> TopHoldersResponse = { missing() }
    var tradeList: suspend (String) -> TradesResponse = { missing() }
    var candles: suspend (String) -> OhlcvResponse = { missing() }
    var search: suspend (String) -> PoolListResponse = { PoolListResponse() }
    var prices: suspend (List<SolanaAddress>) -> Map<String, Double> = { emptyMap() }

    override suspend fun tokenInfo(token: SolanaAddress): TokenInfoResponse = record("info") { info(token) }

    override suspend fun tokenPools(token: SolanaAddress): PoolListResponse = record("pools") { pools(token) }

    override suspend fun pool(address: String): PoolResponse = record("pool") { poolLookup(address) }

    override suspend fun topHolders(token: SolanaAddress): TopHoldersResponse =
        record("holders") { holders(token) }

    override suspend fun trades(
        pool: String,
        token: SolanaAddress,
    ): TradesResponse = record("trades") { tradeList(pool) }

    override suspend fun hourlyCandles(
        pool: String,
        token: SolanaAddress,
        hours: Int,
    ): OhlcvResponse = record("candles") { candles(pool) }

    override suspend fun searchPools(query: String): PoolListResponse = record("search") { search(query) }

    override suspend fun tokenPrices(tokens: List<SolanaAddress>): Map<String, Double> =
        record("prices") { prices(tokens) }

    /** Serves MOON exactly as the fixtures describe it. */
    fun serveMoon(): FakeTokenData =
        apply {
            info = { Fixtures.coinGecko("token_info_moon.json") }
            pools = { Fixtures.coinGecko("pools_moon.json") }
            holders = { Fixtures.coinGecko("top_holders_moon.json") }
            tradeList = { Fixtures.coinGecko("trades_moon.json") }
            candles = { Fixtures.coinGecko("ohlcv_moon.json") }
        }

    fun serveKite(): FakeTokenData =
        apply {
            info = { Fixtures.coinGecko("token_info_kite.json") }
            pools = { Fixtures.coinGecko("pools_kite.json") }
        }
}

/** Chain stand-in: every address is a mint unless a test says otherwise. */
class FakeChain : ChainReader {
    var kind: suspend (SolanaAddress) -> AccountKind = { AccountKind.Mint }
    var holdingsOf: suspend (SolanaAddress) -> Holdings = { Holdings(0.0, emptyList()) }
    var balances: MutableMap<String, Double> = mutableMapOf()
    var genesis: List<SolanaAddress> = emptyList()
    var failWith: ApiError? = null

    private fun maybeFail() = failWith?.let { throw ApiException(it) }

    override suspend fun accountKind(address: SolanaAddress): AccountKind {
        maybeFail()
        return kind(address)
    }

    override suspend fun holdings(owner: SolanaAddress): Holdings {
        maybeFail()
        return holdingsOf(owner)
    }

    override suspend fun tokenBalance(
        owner: SolanaAddress,
        mint: SolanaAddress,
    ): Double {
        maybeFail()
        return balances[mint.value] ?: 0.0
    }

    override suspend fun genesisTokenMints(owner: SolanaAddress): List<SolanaAddress> {
        maybeFail()
        return genesis
    }
}
