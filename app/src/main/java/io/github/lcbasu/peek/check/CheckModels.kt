package io.github.lcbasu.peek.check

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.domain.Assessment
import io.github.lcbasu.peek.domain.TokenReport
import io.github.lcbasu.peek.net.ApiError

/** The calls the loading sheet ticks off as they land: "info ✓ pools ✓ holders… trades…". */
enum class CheckStep(
    val label: String,
) {
    INFO("info"),
    POOLS("pools"),
    HOLDERS("holders"),
    TRADES("trades"),
}

sealed interface CheckEvent {
    /** The check knows which token it is checking. */
    data class Checking(
        val token: SolanaAddress,
    ) : CheckEvent

    data class StepDone(
        val step: CheckStep,
    ) : CheckEvent

    data class Finished(
        val outcome: CheckOutcome,
    ) : CheckEvent
}

/** The last good answer, shown while CoinGecko rate-limits us. */
data class Staleness(
    val ageMillis: Long,
    val retryAfterSeconds: Long,
)

/** A token matching a $ticker, for the pick list. */
data class TickerOption(
    val address: SolanaAddress,
    val name: String,
    val symbol: String,
    val reserveUsd: Double,
    val poolCreatedAtMillis: Long?,
    /** The address also appears in the text the user sent. */
    val matchesText: Boolean,
)

enum class NotATokenReason { EMPTY_ADDRESS, PROGRAM, UNKNOWN_ACCOUNT }

/** Every way a check ends; each has its own sheet. */
sealed interface CheckOutcome {
    data class Ready(
        val report: TokenReport,
        val assessment: Assessment,
        val elapsedMillis: Long,
        val stale: Staleness? = null,
    ) : CheckOutcome

    data class PickToken(
        val symbol: String,
        val options: List<TickerOption>,
    ) : CheckOutcome

    data class IsWallet(
        val address: SolanaAddress,
    ) : CheckOutcome

    data class NotAToken(
        val address: SolanaAddress?,
        val reason: NotATokenReason,
    ) : CheckOutcome

    /** A mint CoinGecko has no pool for yet: brand new, or never traded. */
    data class NotIndexed(
        val token: SolanaAddress,
    ) : CheckOutcome

    data class NoSuchTicker(
        val symbol: String,
    ) : CheckOutcome

    data class Failed(
        val error: ApiError,
        val token: SolanaAddress?,
    ) : CheckOutcome
}
