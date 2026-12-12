package io.github.lcbasu.peek.ui.sheet

import io.github.lcbasu.peek.check.NotATokenReason
import io.github.lcbasu.peek.domain.Format
import io.github.lcbasu.peek.domain.HolderSummary
import io.github.lcbasu.peek.domain.PoolSnapshot
import io.github.lcbasu.peek.domain.RiskAssessor
import io.github.lcbasu.peek.domain.TokenReport
import io.github.lcbasu.peek.net.ApiError
import kotlin.math.roundToInt

/** Sheet sentences that are not facts. One place, so tests can pin them. */
object SheetCopy {
    /** "Pool 3 h old · 1,284 holders · score 21/100", leaving out what is unknown. */
    fun meta(
        report: TokenReport,
        nowMillis: Long,
    ): String =
        listOfNotNull(
            report.pool?.createdAtMillis?.let { "Pool ${Format.age(nowMillis - it)} old" },
            report.holders?.count?.let { "${Format.count(it)} holders" },
            report.gtScore?.let { "score ${it.roundToInt()}/100" },
        ).joinToString(" · ")

    /** Why card, mock 17: "Of the top 10: pools and exchanges 31%, people 29%"; null when no pool is labelled. */
    fun topTenSplit(holders: HolderSummary): String? {
        val top10 = holders.top10Percent ?: return null
        val pooled = holders.pooledPercent
        if (pooled < RiskAssessor.MIN_POOLED_SHOWN_PERCENT) return null
        return "Of the top 10: pools and exchanges ${Format.wholePercent(pooled)}, " +
            "people ${Format.wholePercentLeft(top10, pooled)}"
    }

    /** "Largest: dUqY…hwEU 22.0%", "Largest owner: …" once pools are left out, with CoinGecko's label if any. */
    fun largest(holders: HolderSummary): String? {
        val top = holders.largest ?: return null
        val short = "${top.address.take(SHORT_SIDE)}…${top.address.takeLast(SHORT_SIDE)}"
        val label = top.label?.let { " · $it" }.orEmpty()
        val title = if (holders.top.any { it.pooled }) "Largest owner" else "Largest"
        return "$title: $short ${Format.onePlacePercent(top.percent)}$label"
    }

    /** "−12.4% 1h" when the hour is known, else "+2.1% 24h"; null when CoinGecko gave neither. */
    fun change(pool: PoolSnapshot?): Pair<String, Boolean>? {
        val hour = pool?.priceChangeH1
        val day = pool?.priceChangeH24
        return when {
            hour != null -> "${Format.change(hour)} 1h" to (hour < 0)
            day != null -> "${Format.change(day)} 24h" to (day < 0)
            else -> null
        }
    }

    /** The Why header pill, mock 17: "4 flags", "1 flag", "No flags" (a bare "0" read as a glitch). */
    fun flags(count: Int): String =
        when (count) {
            0 -> "No flags"
            1 -> "1 flag"
            else -> "$count flags"
        }

    /** "CoinGecko is busy. Showing the check from 41 s ago. Retrying in 19 s." */
    fun stale(banner: StaleBanner): String =
        "CoinGecko is busy. Showing the check from ${Format.shortAge(banner.ageMillis)} ago. " +
            "Retrying in ${banner.secondsLeft} s."

    /** "Check again in 30 s", then "Check again". */
    fun checkAgain(secondsLeft: Int): String = if (secondsLeft > 0) "Check again in $secondsLeft s" else "Check again"

    fun problem(error: ApiError): String =
        when (error) {
            ApiError.NotConfigured ->
                "This build of Peek has no data source. Set peek.workerUrl in local.properties and rebuild."
            ApiError.Unauthorized ->
                "CoinGecko refused Peek's key. The Worker's CG_API_KEY needs checking."
            ApiError.PlanRestricted ->
                "This check needs a CoinGecko plan Peek's key doesn't have."
            ApiError.Timeout, is ApiError.Network, is ApiError.Server ->
                "CoinGecko didn't answer. Try again in a moment."
            is ApiError.Malformed ->
                "CoinGecko sent something Peek couldn't read. Try again in a moment."
            else -> "Something went wrong. Try again in a moment."
        }

    fun unreadable(reason: Unreadable): Pair<String, String> =
        when (reason) {
            Unreadable.EMPTY ->
                "Nothing to check." to "Select a Solana token address or a \$ticker, then tap Peek."
            Unreadable.EVM_ADDRESS ->
                "That's an Ethereum-style address." to
                    "Peek checks Solana tokens. Solana addresses never start with 0x."
            Unreadable.NOTHING_FOUND ->
                "No token address in that text." to
                    "Select the address itself (32 to 44 letters and numbers) or a \$ticker."
            Unreadable.CLIPBOARD_EMPTY ->
                "Your clipboard has no address." to "Copy a Solana token address, then tap the Peek tile again."
        }

    fun notToken(reason: NotATokenReason): Pair<String, String> =
        when (reason) {
            NotATokenReason.EMPTY_ADDRESS ->
                "Nothing lives at this address." to
                    "No account exists here on Solana mainnet. Check you copied all of it."
            NotATokenReason.PROGRAM ->
                "That's a program, not a token." to "Peek checks token addresses. This one is code deployed on Solana."
            NotATokenReason.UNKNOWN_ACCOUNT ->
                "That isn't a token Peek can find." to
                    "It's not a token mint, and CoinGecko knows no pool at this address."
        }

    private const val SHORT_SIDE = 4
}
