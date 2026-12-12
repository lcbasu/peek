package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.HoldersDto
import io.github.lcbasu.peek.data.coingecko.IncludedDto
import io.github.lcbasu.peek.data.coingecko.OhlcvResponse
import io.github.lcbasu.peek.data.coingecko.PoolDto
import io.github.lcbasu.peek.data.coingecko.TokenInfoAttributes
import io.github.lcbasu.peek.data.coingecko.TopHoldersResponse
import io.github.lcbasu.peek.data.coingecko.TradesResponse
import io.github.lcbasu.peek.data.coingecko.decimal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant

/** CoinGecko wire shapes to Peek's domain. Pure; every function tolerates missing fields. */
object ReportMapper {
    private const val ID_PREFIX = "solana_"
    private const val SECONDS_TO_MILLIS = 1_000L

    /** wSOL, USDC, USDT: the side of a pool that is the money, not the token being checked. */
    val QUOTE_MINTS =
        setOf(
            "So11111111111111111111111111111111111111112",
            "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v",
            "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB",
        )

    fun authority(raw: String?): Authority =
        when {
            raw.isNullOrBlank() -> Authority.UNKNOWN
            raw.equals("no", ignoreCase = true) -> Authority.NONE
            // "yes", or an authority address on older responses.
            else -> Authority.ACTIVE
        }

    fun honeypot(raw: JsonElement?): Honeypot =
        when ((raw as? JsonPrimitive)?.booleanOrNull) {
            true -> Honeypot.YES
            false -> Honeypot.NO
            null -> Honeypot.UNKNOWN
        }

    fun holders(
        dto: HoldersDto?,
        top: TopHoldersResponse?,
    ): HolderSummary? {
        val bands = dto?.distributionPercentage.orEmpty().mapNotNull { (key, value) -> band(key, value) }
        val ranked =
            top
                ?.data
                ?.attributes
                ?.holders
                .orEmpty()
                .filter { it.rank in 1..TOP_RANKS }
                .sortedBy { it.rank }
                .mapNotNull { holder ->
                    holder.percentage.decimal()?.let {
                        TopHolder(holder.address, it, holder.label, pooled(holder.label))
                    }
                }
        if (dto == null && ranked.isEmpty()) return null
        return HolderSummary(
            count = dto?.count,
            top10Percent = bands.firstOrNull { it.label == TOP_10 }?.percent,
            bands = bands.sortedBy { bandOrder(it.label) },
            top = ranked,
        )
    }

    /**
     * True when a top_holders label names a pool, exchange or program account rather than an owner.
     * CoinGecko labels liquidity pools "LP"; other labels, such as "Wallet 3" or a social handle, are owners.
     * Matched on whole words, case-insensitively, so "LP" matches but "Help" does not.
     */
    fun pooled(label: String?): Boolean =
        label
            ?.lowercase()
            ?.split(LABEL_WORD_BREAK)
            ?.any { it in POOL_LABEL_WORDS }
            ?: false

    /** "top_10" → "Top 10", "11_20" → "11–20", "rest" → "Rest". Unknown shapes are kept, readable. */
    private fun band(
        key: String,
        value: JsonPrimitive,
    ): HolderBand? {
        val percent = value.decimal() ?: return null
        val label =
            when {
                key == "top_10" -> TOP_10
                key == "rest" -> REST
                key.contains('_') -> key.replace('_', '–')
                else -> key.replaceFirstChar { it.uppercase() }
            }
        return HolderBand(label, percent)
    }

    private fun bandOrder(label: String): Int =
        when (label) {
            TOP_10 -> 0
            REST -> Int.MAX_VALUE
            else -> label.substringBefore('–').toIntOrNull() ?: (Int.MAX_VALUE - 1)
        }

    /** The token on the non-money side of [pool]: the one a DexScreener pair link is about. */
    fun tokenOfPool(pool: PoolDto): SolanaAddress? {
        val base = addressOf(pool.relationships?.baseToken?.data?.id)
        val quote = addressOf(pool.relationships?.quoteToken?.data?.id)
        val baseIsMoney = base != null && base.value in QUOTE_MINTS
        val quoteIsToken = quote != null && quote.value !in QUOTE_MINTS
        return if (baseIsMoney && quoteIsToken) quote else base
    }

    /** "solana_<address>" → address; null for anything else. */
    fun addressOf(id: String?): SolanaAddress? =
        id?.takeIf { it.startsWith(ID_PREFIX) }?.removePrefix(ID_PREFIX)?.let { SolanaAddress.parseOrNull(it) }

    fun dexName(
        pool: PoolDto,
        included: List<IncludedDto>,
    ): String {
        val id = pool.relationships?.dex?.data?.id ?: return "DEX"
        return included.firstOrNull { it.type == "dex" && it.id == id }?.attributes?.name ?: id
    }

    fun snapshot(
        pool: PoolDto,
        included: List<IncludedDto>,
        token: SolanaAddress,
    ): PoolSnapshot {
        val attributes = pool.attributes
        // Without relationships the pool came from the token's own pool list, where it is the base.
        val tokenIsBase = pool.relationships?.baseToken?.data?.id?.let { it == ID_PREFIX + token.value } ?: true
        val price =
            attributes.tokenPriceUsd.decimal()
                ?: if (tokenIsBase) attributes.baseTokenPriceUsd.decimal() else attributes.quoteTokenPriceUsd.decimal()
        fun counts(window: String) =
            attributes.transactions[window]?.let { TradeCounts(it.buys, it.sells) } ?: TradeCounts.NONE
        return PoolSnapshot(
            address = attributes.address,
            dexName = dexName(pool, included),
            reserveUsd = attributes.reserveInUsd.decimal() ?: 0.0,
            createdAtMillis = parseTime(attributes.poolCreatedAt),
            tokenIsBase = tokenIsBase,
            priceUsd = price,
            priceChangeH1 = if (tokenIsBase) attributes.priceChangePercentage["h1"].decimal() else null,
            priceChangeH24 = if (tokenIsBase) attributes.priceChangePercentage["h24"].decimal() else null,
            tradesH1 = counts("h1"),
            tradesH6 = counts("h6"),
            tradesH24 = counts("h24"),
        )
    }

    /** The deepest pool: the one a real exit would go through. */
    fun deepest(
        pools: List<PoolDto>,
        included: List<IncludedDto>,
        token: SolanaAddress,
    ): PoolSnapshot? = pools.map { snapshot(it, included, token) }.maxByOrNull { it.reserveUsd }

    fun identity(
        token: SolanaAddress,
        info: TokenInfoAttributes?,
        included: List<IncludedDto>,
    ): TokenIdentity {
        val fallback = included.firstOrNull { it.id == ID_PREFIX + token.value }?.attributes
        val symbol = info?.symbol ?: fallback?.symbol ?: token.short
        return TokenIdentity(
            address = token,
            name = info?.name ?: fallback?.name ?: symbol,
            symbol = symbol.uppercase(),
            imageUrl = info?.imageUrl ?: fallback?.imageUrl,
        )
    }

    fun trades(response: TradesResponse?): List<Trade> =
        response?.data.orEmpty().mapNotNull { dto ->
            val at = parseTime(dto.attributes.blockTimestamp) ?: return@mapNotNull null
            val kind =
                when (dto.attributes.kind.lowercase()) {
                    "buy" -> TradeKind.BUY
                    "sell" -> TradeKind.SELL
                    else -> return@mapNotNull null
                }
            Trade(at, kind, dto.attributes.volumeInUsd.decimal() ?: 0.0)
        }

    /** Oldest first, for drawing. Rows that are not [time, open, high, low, close, volume] are skipped. */
    fun candles(response: OhlcvResponse?): List<Candle> =
        response
            ?.data
            ?.attributes
            ?.ohlcvList
            .orEmpty()
            .filter { it.size >= OHLCV_FIELDS }
            .map { row ->
                Candle(
                    atMillis = row[OHLCV_TIME].toLong() * SECONDS_TO_MILLIS,
                    high = row[OHLCV_HIGH],
                    close = row[OHLCV_CLOSE],
                )
            }
            .sortedBy { it.atMillis }

    /** ISO-8601 instant to epoch millis; null when absent or unparseable. */
    fun parseTime(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

    /** top_holders ranks that make up the "Top 10" band. */
    private const val TOP_RANKS = 10
    private val LABEL_WORD_BREAK = Regex("[^a-z0-9]+")

    /** Label words that mark custody by a pool, AMM, exchange or program, never one person. */
    private val POOL_LABEL_WORDS =
        setOf(
            "lp", "pool", "pools", "amm", "liquidity", "vault", "program", "exchange", "cex", "dex",
            "raydium", "orca", "whirlpool", "meteora", "pumpswap", "phoenix", "openbook", "lifinity",
            "binance", "coinbase", "kraken", "okx", "bybit", "bitget", "kucoin", "mexc", "htx", "upbit",
        )
    private const val TOP_10 = "Top 10"
    private const val REST = "Rest"
    private const val OHLCV_FIELDS = 6
    private const val OHLCV_TIME = 0
    private const val OHLCV_HIGH = 2
    private const val OHLCV_CLOSE = 4
}
