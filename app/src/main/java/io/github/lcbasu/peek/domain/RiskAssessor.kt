package io.github.lcbasu.peek.domain

/** Pill colours in the mocks: clear (green), look (amber), stop (red). */
enum class Severity { CLEAR, LOOK, STOP }

/** The five usual red flags, plus a honeypot flag when CoinGecko reports one. */
enum class FactKind { HONEYPOT, LIQUIDITY, FREEZE, MINT, HOLDERS, FLOW }

/**
 * One plain sentence on the sheet.
 * @property emphasis a substring of [text] set in bold, as in the mocks.
 * @property source the CoinGecko field behind it, shown in small mono type.
 */
data class Fact(
    val kind: FactKind,
    val severity: Severity,
    val text: String,
    val emphasis: String?,
    val source: String,
    /** A few words for Home rows: "Thin pool", "can freeze". */
    val short: String,
)

data class Assessment(
    val facts: List<Fact>,
) {
    val flags: List<Fact> get() = facts.filter { it.severity != Severity.CLEAR }
    val flagCount: Int get() = flags.size

    val severity: Severity
        get() = facts.maxOfOrNull { it.severity } ?: Severity.CLEAR

    /** "4 things to know" or "Nothing unusual". */
    val headline: String
        get() =
            when (flagCount) {
                0 -> "Nothing unusual"
                1 -> "1 thing to know"
                else -> "$flagCount things to know"
            }

    val subline: String
        get() =
            if (flagCount == 0) {
                "None of the five usual red flags. Not a promise."
            } else {
                "Peek doesn't say buy or sell. It says what's true."
            }

    /** "Clear", "1 flag", "4 flags". */
    val pill: String
        get() =
            when (flagCount) {
                0 -> "Clear"
                1 -> "1 flag"
                else -> "$flagCount flags"
            }

    /** Home row line: the flags if any, else what is reassuring. "Thin pool · can freeze · can print". */
    val summary: String
        get() {
            val parts = (flags.ifEmpty { facts.filter { it.kind in REASSURING } }).map { it.short }
            return parts.take(MAX_SUMMARY_PARTS).joinToString(" · ").replaceFirstChar { it.uppercase() }
        }

    private companion object {
        const val MAX_SUMMARY_PARTS = 3
        val REASSURING = setOf(FactKind.LIQUIDITY, FactKind.MINT)
    }
}

/** Turns a [TokenReport] into plain facts. Thresholds are named and documented, never inline. */
object RiskAssessor {
    /** Selling the quoted size moves the price at least this much: the pool is thin. */
    const val THIN_POOL_DROP = 0.02

    /** Top 10 wallets holding at least this share: concentrated. */
    const val CONCENTRATED_TOP10_PERCENT = 40.0

    /** Top 10 wallets holding at least this share: they can move the price at will. */
    const val CAPTURED_TOP10_PERCENT = 80.0

    /** Sellers more than this many times buyers in the last hour: heavy selling. */
    const val SELL_PRESSURE_RATIO = 2.0

    /** Below this many trades an hour, a buy/sell ratio means nothing. */
    const val MIN_TRADES_FOR_RATIO = 10L

    fun assess(report: TokenReport): Assessment =
        Assessment(
            listOfNotNull(
                honeypot(report.honeypot),
                report.pool?.let { liquidity(it) },
                freeze(report.freezeAuthority),
                mint(report.mintAuthority),
                report.holders?.let { holders(it) },
                report.pool?.let { flow(it.tradesH1.fromTokenSide(it.tokenIsBase)) },
            ),
        )

    private fun honeypot(value: Honeypot): Fact? =
        if (value != Honeypot.YES) {
            null
        } else {
            Fact(
                FactKind.HONEYPOT,
                Severity.STOP,
                "Buying works, but selling may be blocked.",
                "selling may be blocked",
                "is_honeypot true",
                "may not sell",
            )
        }

    fun liquidity(pool: PoolSnapshot): Fact {
        val sell = PoolMath.referenceSellUsd(pool.reserveUsd)
        val drop = PoolMath.priceDrop(pool.reserveUsd, sell)
        val depth = Format.usdCompact(pool.reserveUsd)
        val source = "reserve_in_usd ${Format.count(pool.reserveUsd.toLong())} · ${pool.dexName}"
        val sellText = Format.usdWhole(sell)
        val percent = Format.percentOf(drop)
        return if (drop >= THIN_POOL_DROP) {
            Fact(
                FactKind.LIQUIDITY,
                Severity.STOP,
                "Thin pool: $depth. Selling $sellText drops the price $percent.",
                depth,
                source,
                "thin pool",
            )
        } else {
            Fact(
                FactKind.LIQUIDITY,
                Severity.CLEAR,
                "Deep pool: $depth. Selling $sellText moves the price $percent.",
                depth,
                source,
                "deep pool",
            )
        }
    }

    private fun freeze(authority: Authority): Fact =
        when (authority) {
            Authority.ACTIVE ->
                Fact(
                    FactKind.FREEZE,
                    Severity.STOP,
                    "The issuer can freeze your tokens.",
                    "can freeze",
                    "freeze_authority yes",
                    "can freeze",
                )
            Authority.NONE ->
                Fact(
                    FactKind.FREEZE,
                    Severity.CLEAR,
                    "No one can freeze your tokens.",
                    null,
                    "freeze_authority no",
                    "no freeze key",
                )
            Authority.UNKNOWN ->
                Fact(
                    FactKind.FREEZE,
                    Severity.LOOK,
                    "Peek couldn't confirm whether the issuer can freeze tokens.",
                    "couldn't confirm",
                    "freeze_authority unknown",
                    "freeze key unknown",
                )
        }

    private fun mint(authority: Authority): Fact =
        when (authority) {
            Authority.ACTIVE ->
                Fact(
                    FactKind.MINT,
                    Severity.STOP,
                    "The issuer can print more.",
                    "can print more",
                    "mint_authority yes",
                    "can print",
                )
            Authority.NONE ->
                Fact(FactKind.MINT, Severity.CLEAR, "No one can print more.", null, "mint_authority no", "fixed supply")
            Authority.UNKNOWN ->
                Fact(
                    FactKind.MINT,
                    Severity.LOOK,
                    "Peek couldn't confirm whether more can be printed.",
                    "couldn't confirm",
                    "mint_authority unknown",
                    "mint key unknown",
                )
        }

    private fun holders(summary: HolderSummary): Fact? {
        val top10 = summary.top10Percent ?: return null
        val share = Format.wholePercent(top10)
        val source = "holders.distribution_percentage.top_10 $top10"
        val short = "top 10 hold $share"
        val largest = summary.largest?.let { " One holds ${Format.wholePercent(it.percent)}." }.orEmpty()
        return when {
            top10 >= CAPTURED_TOP10_PERCENT ->
                Fact(FactKind.HOLDERS, Severity.STOP, "10 wallets hold $share.$largest", share, source, short)
            top10 >= CONCENTRATED_TOP10_PERCENT ->
                Fact(FactKind.HOLDERS, Severity.LOOK, "10 wallets hold $share.$largest", share, source, short)
            else -> {
                val across = summary.count?.let { ", across ${Format.count(it)} holders" }.orEmpty()
                Fact(FactKind.HOLDERS, Severity.CLEAR, "10 wallets hold $share$across.", null, source, "spread out")
            }
        }
    }

    fun flow(counts: TradeCounts): Fact {
        val source = "transactions.h1 sells ${Format.count(counts.sells)} · buys ${Format.count(counts.buys)}"
        val (severity, text) =
            when {
                counts.total < MIN_TRADES_FOR_RATIO ->
                    Severity.CLEAR to "Barely any trades this hour."
                counts.buys == 0L ->
                    Severity.LOOK to "Only sellers this hour: ${Format.count(counts.sells)} sells, no buys."
                counts.sells == 0L ->
                    Severity.CLEAR to "Only buyers this hour: ${Format.count(counts.buys)} buys, no sells."
                counts.sells > SELL_PRESSURE_RATIO * counts.buys ->
                    Severity.LOOK to "Sellers outnumber buyers ${ratio(counts.sells, counts.buys)} to 1 this hour."
                counts.buys > SELL_PRESSURE_RATIO * counts.sells ->
                    Severity.CLEAR to "Buyers outnumber sellers ${ratio(counts.buys, counts.sells)} to 1 this hour."
                else -> Severity.CLEAR to "Buyers and sellers about even this hour."
            }
        val short = if (severity == Severity.LOOK) "heavy selling" else "steady trading"
        val emphasis =
            when {
                severity != Severity.LOOK -> null
                counts.buys == 0L -> "Only sellers"
                else -> "${ratio(counts.sells, counts.buys)} to 1"
            }
        return Fact(FactKind.FLOW, severity, text, emphasis, source, short)
    }

    /** Whole-number ratio, "3" for 126:41. Both sides are non-zero here. */
    private fun ratio(
        larger: Long,
        smaller: Long,
    ): String = Math.round(larger.toDouble() / smaller).toString()
}
