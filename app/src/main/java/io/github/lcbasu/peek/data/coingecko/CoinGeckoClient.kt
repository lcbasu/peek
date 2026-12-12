package io.github.lcbasu.peek.data.coingecko

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.HttpExecutor
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** Typed calls to CoinGecko's onchain endpoints for Solana. One method per endpoint, no logic. */
class CoinGeckoClient(
    private val config: CoinGeckoConfig,
    private val http: HttpExecutor,
    private val json: Json = PeekJson,
) : TokenDataSource {
    override suspend fun tokenInfo(token: SolanaAddress): TokenInfoResponse = get("$TOKENS/$token/info")

    /** Pools that trade [token], biggest by volume and liquidity first, with their tokens and DEX. */
    override suspend fun tokenPools(token: SolanaAddress): PoolListResponse =
        get("$TOKENS/$token/pools", mapOf(INCLUDE to INCLUDE_ALL))

    override suspend fun pool(address: String): PoolResponse = get("$POOLS/$address", mapOf(INCLUDE to INCLUDE_ALL))

    override suspend fun topHolders(token: SolanaAddress): TopHoldersResponse =
        get("$TOKENS/$token/top_holders", mapOf("holders" to TOP_HOLDERS_COUNT.toString()))

    /** The last day of trades in [pool], with buy/sell relative to [token]. */
    override suspend fun trades(
        pool: String,
        token: SolanaAddress,
    ): TradesResponse = get("$POOLS/$pool/trades", mapOf("token" to token.value, "trading_period" to "1d"))

    /** Hourly candles for the last [hours], priced in USD for [token]. */
    override suspend fun hourlyCandles(
        pool: String,
        token: SolanaAddress,
        hours: Int,
    ): OhlcvResponse =
        get(
            "$POOLS/$pool/ohlcv/hour",
            mapOf("aggregate" to "1", "limit" to hours.toString(), "currency" to "usd", "token" to token.value),
        )

    /** Pools matching a symbol, name or (case-insensitive) address, Solana only. */
    override suspend fun searchPools(query: String): PoolListResponse =
        get("onchain/search/pools", mapOf("query" to query, "network" to NETWORK, INCLUDE to INCLUDE_ALL))

    /** USD prices keyed by address; tokens CoinGecko does not price are absent. */
    override suspend fun tokenPrices(tokens: List<SolanaAddress>): Map<String, Double> =
        tokens
            .distinct()
            .chunked(MAX_PRICE_ADDRESSES)
            .flatMap { chunk ->
                val response: SimplePriceResponse =
                    get("onchain/simple/networks/$NETWORK/token_price/${chunk.joinToString(",")}")
                response.data.attributes.tokenPrices.mapNotNull { (address, price) ->
                    price.decimal()?.let { address to it }
                }
            }.toMap()

    private suspend inline fun <reified T> get(
        path: String,
        query: Map<String, String> = emptyMap(),
    ): T {
        val body = http.execute(request(path, query)).body
        return try {
            json.decodeFromString<T>(body)
        } catch (e: SerializationException) {
            throw ApiException(ApiError.Malformed(e.message ?: "unexpected JSON"), e)
        } catch (e: IllegalArgumentException) {
            throw ApiException(ApiError.Malformed(e.message ?: "unexpected JSON"), e)
        }
    }

    private fun request(
        path: String,
        query: Map<String, String>,
    ): Request {
        val url = buildUrl(path, query)
        val builder = Request.Builder().url(url).header("Accept", "application/json")
        if (config.keyHeader.isNotBlank() && config.apiKey.isNotBlank()) {
            builder.header(config.keyHeader, config.apiKey)
        }
        return builder.build()
    }

    private fun buildUrl(
        path: String,
        query: Map<String, String>,
    ): HttpUrl {
        val base =
            config.baseUrl.takeIf { config.isConfigured }?.toHttpUrlOrNull()
                ?: throw ApiException(ApiError.NotConfigured)
        val builder = base.newBuilder().addPathSegments(path)
        query.forEach { (name, value) -> builder.addQueryParameter(name, value) }
        return builder.build()
    }

    companion object {
        const val NETWORK = "solana"
        private const val TOKENS = "onchain/networks/$NETWORK/tokens"
        private const val POOLS = "onchain/networks/$NETWORK/pools"
        private const val INCLUDE = "include"
        private const val INCLUDE_ALL = "base_token,quote_token,dex"
        const val TOP_HOLDERS_COUNT = 10
        const val CANDLE_HOURS = 24

        /** Addresses per simple-price call; the documented cap on the lowest paid tier. */
        const val MAX_PRICE_ADDRESSES = 30
    }
}
