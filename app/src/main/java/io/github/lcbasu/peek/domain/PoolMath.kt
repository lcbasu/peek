package io.github.lcbasu.peek.domain

/**
 * Constant-product (x·y=k) estimates from a pool's total USD reserve, split evenly per side.
 * Fees and concentrated-liquidity ranges are ignored, so these are estimates, labelled as such.
 */
object PoolMath {
    /** Sell sizes Peek quotes, smallest first. */
    val SELL_LADDER_USD = listOf(100.0, 200.0, 500.0, 1_000.0)

    /** The quoted sell is the largest ladder step at most this share of the pool. */
    const val REFERENCE_SELL_SHARE = 0.025

    /** Fraction (0 to 1) the price falls when [sellUsd] of the token is sold into the pool. */
    fun priceDrop(
        reserveUsd: Double,
        sellUsd: Double,
    ): Double {
        val side = reserveUsd / 2
        if (side <= 0.0) return 1.0
        if (sellUsd <= 0.0) return 0.0
        val ratio = side / (side + sellUsd)
        return 1 - ratio * ratio
    }

    /** USD received for selling [holdingUsd] worth (at today's price) in one go: R·x/(R+x). */
    fun exitValue(
        reserveUsd: Double,
        holdingUsd: Double,
    ): Double {
        val side = reserveUsd / 2
        if (side <= 0.0 || holdingUsd <= 0.0) return 0.0
        return side * holdingUsd / (side + holdingUsd)
    }

    /** A sell size that means something for this pool: $200 for a $9.4k pool, $1,000 for $4.2M. */
    fun referenceSellUsd(reserveUsd: Double): Double =
        SELL_LADDER_USD.lastOrNull { it <= reserveUsd * REFERENCE_SELL_SHARE } ?: SELL_LADDER_USD.first()
}
