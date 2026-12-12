package io.github.lcbasu.peek.ui.sheet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lcbasu.peek.check.CheckEvent
import io.github.lcbasu.peek.check.CheckOutcome
import io.github.lcbasu.peek.check.TickerOption
import io.github.lcbasu.peek.check.TokenChecker
import io.github.lcbasu.peek.core.AddressHint
import io.github.lcbasu.peek.core.CheckTarget
import io.github.lcbasu.peek.core.InputParser
import io.github.lcbasu.peek.core.ParsedInput
import io.github.lcbasu.peek.data.solana.ChainReader
import io.github.lcbasu.peek.domain.Position
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryGrouping
import io.github.lcbasu.peek.history.HistoryStore
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.Clock
import io.github.lcbasu.peek.wallet.SessionStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Drives the sheet: one check at a time, its loading ticks, every outcome screen, the Why and
 * position sub-screens, and the countdowns for "too new" and "rate-limited".
 */
class SheetViewModel(
    private val checker: TokenChecker,
    private val history: HistoryStore,
    private val sessions: SessionStore,
    private val chain: ChainReader,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {
    private val state = MutableStateFlow<SheetScreen>(SheetScreen.NoAddress(Unreadable.EMPTY))
    val screen: StateFlow<SheetScreen> = state.asStateFlow()

    private var input: SheetInput? = null
    private var target: CheckTarget? = null
    private var checkJob: Job? = null
    private var timerJob: Job? = null
    private var sideJob: Job? = null

    /** Reads [newInput] and starts a check, or says why there is nothing to check. */
    fun start(newInput: SheetInput) {
        input = newInput
        when (val parsed = InputParser.parse(newInput.text)) {
            is ParsedInput.Found -> run(parsed.target)
            ParsedInput.Empty -> show(SheetScreen.NoAddress(Unreadable.EMPTY))
            ParsedInput.EvmAddress -> show(SheetScreen.NoAddress(Unreadable.EVM_ADDRESS))
            ParsedInput.NothingToCheck -> show(SheetScreen.NoAddress(Unreadable.NOTHING_FOUND))
        }
    }

    /** The Quick Settings tile found nothing on the clipboard. */
    fun clipboardEmpty() = show(SheetScreen.NoAddress(Unreadable.CLIPBOARD_EMPTY))

    fun pick(option: TickerOption) = run(CheckTarget.Address(option.address, AddressHint.MINT))

    fun retry() {
        target?.let { run(it) }
    }

    fun openWhy() {
        val result = currentResult() ?: return
        show(SheetScreen.Why(result, evidence = null))
        sideJob?.cancel()
        sideJob =
            viewModelScope.launch {
                val evidence = checker.evidence(result.ready.report)
                if (state.value is SheetScreen.Why) state.value = SheetScreen.Why(result, evidence)
            }
    }

    fun openPosition() {
        val result = currentResult() ?: return
        val position = result.position ?: return
        val owner = sessions.session.value?.address ?: return
        show(SheetScreen.Holding(result, position, owner))
    }

    /** Back from a sub-screen to the result; false when the sheet should close instead. */
    fun back(): Boolean {
        val current = state.value
        val result =
            when (current) {
                is SheetScreen.Why -> current.result
                is SheetScreen.Holding -> current.result
                else -> return false
            }
        show(result)
        return true
    }

    private fun currentResult(): SheetScreen.Result? =
        when (val current = state.value) {
            is SheetScreen.Result -> current
            is SheetScreen.Why -> current.result
            is SheetScreen.Holding -> current.result
            else -> null
        }

    private fun show(screen: SheetScreen) {
        if (screen !is SheetScreen.Why) sideJob?.cancel()
        state.value = screen
    }

    private fun run(newTarget: CheckTarget) {
        target = newTarget
        checkJob?.cancel()
        timerJob?.cancel()
        val started = clock.nowMillis()
        show(SheetScreen.Loading(loadingTitle(newTarget), loadingSubtitle(newTarget), emptySet(), 0))
        checkJob =
            viewModelScope.launch {
                checker.check(newTarget).collect { event -> onEvent(event, started) }
            }
    }

    private fun onEvent(
        event: CheckEvent,
        started: Long,
    ) {
        val loading = state.value as? SheetScreen.Loading
        val elapsed = clock.nowMillis() - started
        when (event) {
            is CheckEvent.Checking ->
                loading?.let {
                    state.value = it.copy(subtitle = "${event.token.short} · Solana", elapsedMillis = elapsed)
                }
            is CheckEvent.StepDone ->
                loading?.let { state.value = it.copy(done = it.done + event.step, elapsedMillis = elapsed) }
            is CheckEvent.Finished -> finish(event.outcome)
        }
    }

    private fun finish(outcome: CheckOutcome) {
        record(outcome)
        when (outcome) {
            is CheckOutcome.Ready -> showReady(outcome)
            is CheckOutcome.PickToken -> show(SheetScreen.Pick(outcome.symbol, outcome.options))
            is CheckOutcome.IsWallet -> show(SheetScreen.Wallet(outcome.address))
            is CheckOutcome.NotAToken -> show(SheetScreen.NotToken(outcome.address, outcome.reason))
            is CheckOutcome.NoSuchTicker -> show(SheetScreen.NoTicker(outcome.symbol))
            is CheckOutcome.NotIndexed -> {
                show(SheetScreen.TooNew(outcome.token, TOO_NEW_WAIT_SECONDS))
                countdown(TOO_NEW_WAIT_SECONDS) { left ->
                    (state.value as? SheetScreen.TooNew)?.let { state.value = it.copy(secondsLeft = left) }
                }
            }
            is CheckOutcome.Failed -> showFailure(outcome)
        }
    }

    private fun showReady(ready: CheckOutcome.Ready) {
        val stale = ready.stale
        if (stale == null) {
            show(SheetScreen.Result(ready))
            loadPosition(ready)
            return
        }
        val seconds = stale.retryAfterSeconds.toInt()
        show(SheetScreen.Result(ready, stale = StaleBanner(stale.ageMillis, seconds)))
        countdown(seconds, onDone = { retry() }) { left ->
            val current = state.value as? SheetScreen.Result
            if (current?.stale != null) state.value = current.copy(stale = current.stale.copy(secondsLeft = left))
        }
    }

    private fun showFailure(failed: CheckOutcome.Failed) {
        when (val error = failed.error) {
            ApiError.Offline -> {
                val token = failed.token ?: (target as? CheckTarget.Address)?.address
                val last = token?.let { history.latestFor(it.value) }
                show(SheetScreen.Offline(last, last?.let { lastSeen(it) }))
            }
            is ApiError.RateLimited -> {
                val seconds = error.retryAfterSeconds.toInt()
                show(SheetScreen.Busy(seconds))
                countdown(seconds, onDone = { retry() }) { left ->
                    if (state.value is SheetScreen.Busy) state.value = SheetScreen.Busy(left)
                }
            }
            else -> show(SheetScreen.Problem(SheetCopy.problem(error)))
        }
    }

    private fun lastSeen(entry: HistoryEntry): String =
        HistoryGrouping.whenChecked(entry.checkedAtMillis, clock.nowMillis(), zone)

    /** Signed in: read the balance and offer "You hold …". A failed read just hides the button. */
    private fun loadPosition(ready: CheckOutcome.Ready) {
        val owner = sessions.session.value?.address ?: return
        sideJob?.cancel()
        sideJob =
            viewModelScope.launch {
                val amount =
                    try {
                        chain.tokenBalance(owner, ready.report.token.address)
                    } catch (ignored: ApiException) {
                        return@launch
                    }
                val position = Position.of(amount, ready.report) ?: return@launch
                val current = state.value as? SheetScreen.Result
                if (current?.ready == ready) state.value = current.copy(position = position)
            }
    }

    private fun record(outcome: CheckOutcome) {
        if (outcome is CheckOutcome.Ready && outcome.stale != null) return
        val source = input ?: return
        val entry = HistoryEntry.from(outcome, source.source, source.sourceApp, clock.nowMillis()) ?: return
        viewModelScope.launch { history.record(entry) }
    }

    private fun countdown(
        seconds: Int,
        onDone: () -> Unit = {},
        onTick: (Int) -> Unit,
    ) {
        timerJob?.cancel()
        timerJob =
            viewModelScope.launch {
                var left = seconds
                while (left > 0) {
                    delay(SECOND_MILLIS)
                    left--
                    onTick(left)
                }
                onDone()
            }
    }

    private fun loadingTitle(target: CheckTarget): String =
        when (target) {
            is CheckTarget.Ticker -> "Finding \$${target.symbol}…"
            else -> "Checking token…"
        }

    private fun loadingSubtitle(target: CheckTarget): String =
        when (target) {
            is CheckTarget.Address -> "${target.address.short} · Solana"
            is CheckTarget.CaseFoldedAddress -> "Solana pool link"
            is CheckTarget.Ticker -> "Solana"
        }

    companion object {
        /** Mock 21: "Check again in 30 s". */
        const val TOO_NEW_WAIT_SECONDS = 30
        private const val SECOND_MILLIS = 1_000L
    }
}
