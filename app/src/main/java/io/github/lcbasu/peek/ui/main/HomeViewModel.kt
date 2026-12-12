package io.github.lcbasu.peek.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lcbasu.peek.check.CheckEvent
import io.github.lcbasu.peek.check.CheckOutcome
import io.github.lcbasu.peek.check.TokenChecker
import io.github.lcbasu.peek.core.AddressHint
import io.github.lcbasu.peek.core.CheckTarget
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.TokenDataSource
import io.github.lcbasu.peek.data.solana.ChainReader
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.history.HistoryGrouping
import io.github.lcbasu.peek.history.HistoryStore
import io.github.lcbasu.peek.history.WeekStats
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.Clock
import io.github.lcbasu.peek.ui.sheet.SheetCopy
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One token the wallet holds, rated by the same checks as the sheet (mock 13). */
data class HoldingRow(
    val mint: SolanaAddress,
    val symbol: String,
    val amount: Double,
    val valueUsd: Double,
    /** "Thin pool · can freeze · can print"; null until rated. */
    val summary: String?,
    val pill: String?,
    val severity: Severity?,
    val flagCount: Int = 0,
)

/** Prices shown under the list: "SKR $0.0180 · SOL $205.0". */
data class Ticker(
    val symbol: String,
    val priceUsd: Double,
)

sealed interface HomeState {
    data object Loading : HomeState

    /** Signed out: no holdings, just the weekly stats and the way to sign in. */
    data class SignedOut(
        val week: WeekStats,
        val tickers: List<Ticker>,
    ) : HomeState

    data class Holdings(
        val rows: List<HoldingRow>,
        val totalUsd: Double,
        val week: WeekStats,
        val tickers: List<Ticker>,
    ) : HomeState {
        val flagged: Int get() = rows.count { it.flagCount > 0 }
    }

    data class Failed(
        val message: String,
    ) : HomeState
}

/**
 * Home: the signed-in wallet's tokens, valued with CoinGecko prices and rated one by one with the
 * same checker (and cache) as the sheet. Dust and NFTs are left out.
 */
class HomeViewModel(
    private val chain: ChainReader,
    private val data: TokenDataSource,
    private val checker: TokenChecker,
    private val history: HistoryStore,
    private val clock: Clock,
) : ViewModel() {
    private val state = MutableStateFlow<HomeState>(HomeState.Loading)
    val home: StateFlow<HomeState> = state.asStateFlow()
    private var job: Job? = null

    fun load(owner: SolanaAddress?) {
        job?.cancel()
        state.value = HomeState.Loading
        job =
            viewModelScope.launch {
                history.load()
                try {
                    if (owner == null) showSignedOut() else showHoldings(owner)
                } catch (e: ApiException) {
                    state.value = HomeState.Failed(message(e.error))
                }
            }
    }

    private suspend fun showSignedOut() {
        state.value = HomeState.SignedOut(week(), tickers(data.tokenPrices(listOf(SOL, SKR))))
    }

    private suspend fun showHoldings(owner: SolanaAddress) {
        val holdings = chain.holdings(owner)
        val mints = holdings.tokens.map { it.mint }
        val prices = data.tokenPrices((mints + SOL + SKR).distinct())
        val solRow =
            prices[SOL.value]?.takeIf { holdings.sol > 0 }?.let { price ->
                HoldingRow(SOL, "SOL", holdings.sol, holdings.sol * price, "Native coin", "Clear", Severity.CLEAR)
            }
        val tokenRows =
            holdings.tokens
                .mapNotNull { balance ->
                    val price = prices[balance.mint.value] ?: return@mapNotNull null
                    val value = balance.amount * price
                    if (value < MIN_ROW_USD) return@mapNotNull null
                    HoldingRow(balance.mint, balance.mint.short, balance.amount, value, null, null, null)
                }.sortedByDescending { it.valueUsd }
                .take(MAX_ROWS)
        var rows = listOfNotNull(solRow) + tokenRows
        publish(rows, prices)
        for (row in tokenRows) {
            val rated = rate(row) ?: continue
            rows = rows.map { if (it.mint == row.mint) rated else it }
            publish(rows, prices)
        }
    }

    /** Runs the full check for one holding; a failed check leaves the row unrated, not the page. */
    private suspend fun rate(row: HoldingRow): HoldingRow? {
        val finished =
            checker
                .check(CheckTarget.Address(row.mint, AddressHint.MINT))
                .filterIsInstance<CheckEvent.Finished>()
                .first()
        val ready = finished.outcome as? CheckOutcome.Ready ?: return null
        val assessment = ready.assessment
        val clearLabel = KNOWN_CLEAR_LABELS[row.mint.value]
        return row.copy(
            symbol = ready.report.token.symbol,
            summary = if (assessment.flagCount == 0 && clearLabel != null) clearLabel else assessment.summary,
            pill = assessment.pill,
            severity = assessment.severity,
            flagCount = assessment.flagCount,
        )
    }

    private fun publish(
        rows: List<HoldingRow>,
        prices: Map<String, Double>,
    ) {
        state.value = HomeState.Holdings(rows, rows.sumOf { it.valueUsd }, week(), tickers(prices))
    }

    private fun week(): WeekStats = HistoryGrouping.weekStats(history.entries.value, clock.nowMillis())

    private fun tickers(prices: Map<String, Double>): List<Ticker> =
        listOfNotNull(
            prices[SKR.value]?.let { Ticker("SKR", it) },
            prices[SOL.value]?.let { Ticker("SOL", it) },
        )

    private fun message(error: ApiError): String =
        when (error) {
            ApiError.Offline -> "You're offline. Your tokens will show when you reconnect."
            is ApiError.RateLimited -> "CoinGecko is busy. Pull to refresh in ${error.retryAfterSeconds} s."
            else -> SheetCopy.problem(error)
        }

    companion object {
        /** Holdings worth less than this are dust and left off the list. */
        const val MIN_ROW_USD = 1.0

        /** Rated rows; each costs one check, so the list stops here. */
        const val MAX_ROWS = 12

        private const val WRAPPED_SOL_MINT = "So11111111111111111111111111111111111111112"
        private const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
        val SOL: SolanaAddress = requireNotNull(SolanaAddress.parseOrNull(WRAPPED_SOL_MINT))
        val SKR: SolanaAddress = requireNotNull(SolanaAddress.parseOrNull(SKR_MINT))
        private val KNOWN_CLEAR_LABELS = mapOf(SKR.value to "Seeker token")
    }
}
