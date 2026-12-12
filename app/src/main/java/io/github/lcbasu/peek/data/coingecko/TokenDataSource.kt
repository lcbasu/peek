package io.github.lcbasu.peek.data.coingecko

import io.github.lcbasu.peek.core.SolanaAddress

/** The CoinGecko onchain calls Peek makes; [CoinGeckoClient] in the app, fakes in tests. */
interface TokenDataSource {
    suspend fun tokenInfo(token: SolanaAddress): TokenInfoResponse

    suspend fun tokenPools(token: SolanaAddress): PoolListResponse

    suspend fun pool(address: String): PoolResponse

    suspend fun topHolders(token: SolanaAddress): TopHoldersResponse

    suspend fun trades(
        pool: String,
        token: SolanaAddress,
    ): TradesResponse

    suspend fun hourlyCandles(
        pool: String,
        token: SolanaAddress,
        hours: Int,
    ): OhlcvResponse

    suspend fun searchPools(query: String): PoolListResponse

    suspend fun tokenPrices(tokens: List<SolanaAddress>): Map<String, Double>
}
