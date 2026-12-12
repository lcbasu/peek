package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.core.SolanaAddress

/** Who can still act on a token: from CoinGecko's "yes" / "no" (or an address) per authority. */
enum class Authority { NONE, ACTIVE, UNKNOWN }

enum class Honeypot { YES, NO, UNKNOWN }

data class TokenIdentity(
    val address: SolanaAddress,
    val name: String,
    val symbol: String,
    val imageUrl: String? = null,
)

/** Buys and sells in one window, as counted by CoinGecko for a pool. */
data class TradeCounts(
    val buys: Long,
    val sells: Long,
) {
    val total: Long get() = buys + sells

    /** Seen from the checked token: when it is the pool's quote token, buys and sells swap. */
    fun fromTokenSide(tokenIsBase: Boolean): TradeCounts = if (tokenIsBase) this else TradeCounts(sells, buys)

    companion object {
        val NONE = TradeCounts(0, 0)
    }
}

/** The pool Peek reasons about: the deepest one trading the token. */
data class PoolSnapshot(
    val address: String,
    val dexName: String,
    val reserveUsd: Double,
    val createdAtMillis: Long?,
    val tokenIsBase: Boolean,
    val priceUsd: Double?,
    /** Percent; null when the token is the quote side (CoinGecko reports the base token's change). */
    val priceChangeH1: Double?,
    val priceChangeH24: Double?,
    val tradesH1: TradeCounts,
    val tradesH6: TradeCounts,
    val tradesH24: TradeCounts,
)

data class HolderBand(
    /** "Top 10", "11–20", "Rest". */
    val label: String,
    val percent: Double,
)

data class TopHolder(
    val address: String,
    val percent: Double,
    val label: String?,
    /** CoinGecko's label marks it as a pool, exchange or program vault: tokens it holds are not one owner's. */
    val pooled: Boolean,
)

data class HolderSummary(
    val count: Long?,
    val top10Percent: Double?,
    val bands: List<HolderBand>,
    /** Ranks 1–10 from top_holders, in rank order; empty when that call failed. */
    val top: List<TopHolder>,
) {
    /** The part of the top 10 held by pools, exchanges and program vaults. */
    val pooledPercent: Double get() = top.filter { it.pooled }.sumOf { it.percent }

    /** The part of the top 10 held by people: what concentration is judged on. Never below zero. */
    val peoplePercent: Double? get() = top10Percent?.let { (it - pooledPercent).coerceAtLeast(0.0) }

    /** The largest holder that is not a pool, exchange or vault. */
    val largest: TopHolder? get() = top.firstOrNull { !it.pooled }
}

/** Everything one check learned about a token, before any judgement. */
data class TokenReport(
    val token: TokenIdentity,
    val mintAuthority: Authority,
    val freezeAuthority: Authority,
    val honeypot: Honeypot,
    val holders: HolderSummary?,
    val pool: PoolSnapshot?,
    val gtScore: Double?,
    val fetchedAtMillis: Long,
    /** Trades of the last day, for the Why view; empty when CoinGecko had none or it failed. */
    val trades: List<Trade> = emptyList(),
) {
    val priceUsd: Double? get() = pool?.priceUsd
}

enum class TradeKind { BUY, SELL }

data class Trade(
    val atMillis: Long,
    val kind: TradeKind,
    val volumeUsd: Double,
)

/** One hourly candle, for the Why view's price line. */
data class Candle(
    val atMillis: Long,
    val high: Double,
    val close: Double,
)
