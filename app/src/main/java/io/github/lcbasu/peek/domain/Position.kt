package io.github.lcbasu.peek.domain

/** What the signed-in wallet holds of a token, and what selling it all would return. */
data class Position(
    val amount: Double,
    val worthUsd: Double,
    /** Null when there is no pool to sell into. */
    val exitUsd: Double?,
) {
    /** What the pool's depth costs on a full exit; zero or more. */
    val slippageUsd: Double? get() = exitUsd?.let { (worthUsd - it).coerceAtLeast(0.0) }

    companion object {
        /** A loss under this share of the holding is "about the same", not "pool too thin". */
        const val THIN_EXIT_SHARE = 0.02

        fun of(
            amount: Double,
            report: TokenReport,
        ): Position? {
            val price = report.priceUsd ?: return null
            if (amount <= 0.0) return null
            val worth = amount * price
            val exit = report.pool?.let { PoolMath.exitValue(it.reserveUsd, worth) }
            return Position(amount, worth, exit)
        }
    }

    /** "pool too thin: −$47" when the exit loses more than [THIN_EXIT_SHARE], else "close to its worth". */
    val exitNote: String?
        get() {
            val loss = slippageUsd ?: return null
            return if (loss > worthUsd * THIN_EXIT_SHARE) {
                "pool too thin: −${Format.usdCompact(loss)}"
            } else {
                "close to its worth"
            }
        }
}
