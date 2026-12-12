package io.github.lcbasu.peek.domain

/** Buys and sells in one hour of the Why view's bar chart, oldest hour first. */
data class FlowBucket(
    val hoursAgo: Int,
    val buys: Int,
    val sells: Int,
)

/** One point on the "if you sell now" curve: sell size against price drop (0 to 1). */
data class ImpactPoint(
    val sellUsd: Double,
    val drop: Double,
)

/** The charts behind the sheet's sentences. */
data class Evidence(
    val candles: List<Candle>,
    val peakUsd: Double?,
    val nowUsd: Double?,
    val impact: List<ImpactPoint>,
    val flow: List<FlowBucket>,
)

object EvidenceBuilder {
    const val FLOW_HOURS = 6
    private const val MILLIS_PER_HOUR = 3_600_000L

    /** Sell sizes from $50 up to a tenth of the pool, doubling: enough points for a smooth curve. */
    private const val FIRST_SELL_USD = 50.0
    private const val LAST_SELL_SHARE = 0.10
    private const val MAX_IMPACT_POINTS = 16

    fun build(
        report: TokenReport,
        candles: List<Candle>,
        nowMillis: Long,
    ): Evidence =
        Evidence(
            candles = candles,
            peakUsd = candles.maxOfOrNull { it.high },
            nowUsd = report.priceUsd ?: candles.lastOrNull()?.close,
            impact = report.pool?.let { impactCurve(it.reserveUsd) }.orEmpty(),
            flow = hourlyFlow(report.trades, nowMillis),
        )

    fun impactCurve(reserveUsd: Double): List<ImpactPoint> {
        if (reserveUsd <= 0.0) return emptyList()
        val last = reserveUsd * LAST_SELL_SHARE
        return generateSequence(FIRST_SELL_USD) { it * 2 }
            .takeWhile { it <= last }
            .take(MAX_IMPACT_POINTS)
            .map { ImpactPoint(it, PoolMath.priceDrop(reserveUsd, it)) }
            .toList()
    }

    /** Trades of the last [FLOW_HOURS] hours, bucketed by hour; trades in the future are ignored. */
    fun hourlyFlow(
        trades: List<Trade>,
        nowMillis: Long,
    ): List<FlowBucket> {
        val byHour =
            trades
                .filter { it.atMillis <= nowMillis }
                .groupBy { ((nowMillis - it.atMillis) / MILLIS_PER_HOUR).toInt() }
        return (FLOW_HOURS - 1 downTo 0).map { hour ->
            val inHour = byHour[hour].orEmpty()
            FlowBucket(
                hoursAgo = hour,
                buys = inHour.count { it.kind == TradeKind.BUY },
                sells = inHour.count { it.kind == TradeKind.SELL },
            )
        }
    }
}
