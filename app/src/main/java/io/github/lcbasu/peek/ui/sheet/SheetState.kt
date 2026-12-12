package io.github.lcbasu.peek.ui.sheet

import io.github.lcbasu.peek.check.CheckOutcome
import io.github.lcbasu.peek.check.CheckStep
import io.github.lcbasu.peek.check.NotATokenReason
import io.github.lcbasu.peek.check.TickerOption
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.domain.Evidence
import io.github.lcbasu.peek.domain.Position
import io.github.lcbasu.peek.history.HistoryEntry

/** What another app sent us, and from where. */
data class SheetInput(
    val text: String?,
    val source: CheckSource,
    val sourceApp: String? = null,
)

/** Why there is nothing to check in the text. */
enum class Unreadable { EMPTY, EVM_ADDRESS, NOTHING_FOUND, CLIPBOARD_EMPTY }

/** "CoinGecko is busy. Showing the check from 41 s ago. Retrying in 19 s." */
data class StaleBanner(
    val ageMillis: Long,
    val secondsLeft: Int,
)

/** Every screen the sheet can show (mocks 15 to 28). */
sealed interface SheetScreen {
    data class Loading(
        val title: String,
        val subtitle: String,
        val done: Set<CheckStep>,
        val elapsedMillis: Long,
    ) : SheetScreen

    data class Result(
        val ready: CheckOutcome.Ready,
        val position: Position? = null,
        val stale: StaleBanner? = null,
    ) : SheetScreen

    data class Why(
        val result: Result,
        val evidence: Evidence?,
    ) : SheetScreen

    data class Holding(
        val result: Result,
        val position: Position,
        val owner: SolanaAddress,
    ) : SheetScreen

    data class Pick(
        val symbol: String,
        val options: List<TickerOption>,
    ) : SheetScreen

    data class Wallet(
        val address: SolanaAddress,
    ) : SheetScreen

    data class NotToken(
        val address: SolanaAddress?,
        val reason: NotATokenReason,
    ) : SheetScreen

    data class TooNew(
        val token: SolanaAddress,
        val secondsLeft: Int,
    ) : SheetScreen

    /** Rate-limited with no earlier answer to show. */
    data class Busy(
        val secondsLeft: Int,
    ) : SheetScreen

    data class Offline(
        val last: HistoryEntry?,
        val lastSeen: String?,
    ) : SheetScreen

    data class NoAddress(
        val reason: Unreadable,
    ) : SheetScreen

    data class NoTicker(
        val symbol: String,
    ) : SheetScreen

    /** Anything else, with a sentence that says what to do. */
    data class Problem(
        val message: String,
    ) : SheetScreen
}

/** What the sheet's buttons do; the activity wires these to the view model and the system. */
data class SheetActions(
    val close: () -> Unit,
    val retry: () -> Unit,
    val why: () -> Unit,
    val position: () -> Unit,
    val back: () -> Unit,
    val pick: (TickerOption) -> Unit,
    val copy: (String) -> Unit,
)
