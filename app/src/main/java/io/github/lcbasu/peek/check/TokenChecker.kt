package io.github.lcbasu.peek.check

import io.github.lcbasu.peek.core.AddressHint
import io.github.lcbasu.peek.core.CheckTarget
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.PoolListResponse
import io.github.lcbasu.peek.data.coingecko.TokenDataSource
import io.github.lcbasu.peek.data.solana.AccountKind
import io.github.lcbasu.peek.data.solana.ChainReader
import io.github.lcbasu.peek.domain.Evidence
import io.github.lcbasu.peek.domain.EvidenceBuilder
import io.github.lcbasu.peek.domain.ReportMapper
import io.github.lcbasu.peek.domain.RiskAssessor
import io.github.lcbasu.peek.domain.TokenReport
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.Clock
import io.github.lcbasu.peek.net.TtlCache
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

/**
 * Runs one check end to end: works out which token the user meant, asks CoinGecko in parallel,
 * and ends with exactly one [CheckOutcome]. Reports are cached per token: fresh for [FRESH_MILLIS],
 * and kept as a stale fallback for [STALE_MAX_MILLIS] while CoinGecko rate-limits us.
 */
class TokenChecker(
    private val data: TokenDataSource,
    private val chain: ChainReader,
    private val clock: Clock,
    private val cache: TtlCache<String, TokenReport> = TtlCache(CACHE_ENTRIES, clock),
) {
    fun check(target: CheckTarget): Flow<CheckEvent> =
        channelFlow {
            val started = clock.nowMillis()
            var token: SolanaAddress? = null
            val outcome =
                try {
                    when (val resolution = resolve(target)) {
                        is Resolution.Done -> resolution.outcome
                        is Resolution.Token -> {
                            token = resolution.mint
                            send(CheckEvent.Checking(resolution.mint))
                            checkToken(resolution.mint, started)
                        }
                    }
                } catch (e: ApiException) {
                    failure(e.error, token, started)
                }
            send(CheckEvent.Finished(outcome))
        }

    /** The cached report for [token], if any, however old. */
    fun lastKnown(token: SolanaAddress): TokenReport? = cache.get(token.value, Long.MAX_VALUE)?.value

    /** Charts for the Why view. Candles are optional: without them the price chart is hidden. */
    suspend fun evidence(report: TokenReport): Evidence {
        val pool = report.pool
        val candles =
            pool?.let {
                optional { data.hourlyCandles(it.address, report.token.address, CANDLE_HOURS) }
            }
        return EvidenceBuilder.build(report, ReportMapper.candles(candles), clock.nowMillis())
    }

    private sealed interface Resolution {
        data class Token(
            val mint: SolanaAddress,
        ) : Resolution

        data class Done(
            val outcome: CheckOutcome,
        ) : Resolution
    }

    private suspend fun resolve(target: CheckTarget): Resolution =
        when (target) {
            is CheckTarget.Address -> resolveAddress(target.address, target.hint)
            is CheckTarget.CaseFoldedAddress -> resolveFolded(target.folded)
            is CheckTarget.Ticker -> resolveTicker(target)
        }

    private suspend fun resolveAddress(
        address: SolanaAddress,
        hint: AddressHint,
    ): Resolution {
        if (hint == AddressHint.POOL) return tokenOfPool(address)
        return when (val kind = accountKindOrNull(address)) {
            null, AccountKind.Mint -> Resolution.Token(address)
            AccountKind.Wallet -> Resolution.Done(CheckOutcome.IsWallet(address))
            is AccountKind.TokenAccount -> Resolution.Token(kind.mint)
            AccountKind.Program -> Resolution.Done(CheckOutcome.NotAToken(address, NotATokenReason.PROGRAM))
            is AccountKind.ProgramOwned -> tokenOfPool(address)
            AccountKind.Missing ->
                if (hint == AddressHint.MINT) {
                    Resolution.Token(address)
                } else {
                    Resolution.Done(CheckOutcome.NotAToken(address, NotATokenReason.EMPTY_ADDRESS))
                }
        }
    }

    /**
     * What the address is on chain. RPC trouble other than being offline must not block a check,
     * so it falls back to asking CoinGecko directly.
     */
    private suspend fun accountKindOrNull(address: SolanaAddress): AccountKind? =
        try {
            chain.accountKind(address)
        } catch (e: ApiException) {
            if (e.error == ApiError.Offline) throw e
            null
        }

    private suspend fun tokenOfPool(address: SolanaAddress): Resolution {
        val pool =
            try {
                data.pool(address.value).data
            } catch (e: ApiException) {
                if (e.error != ApiError.NotFound) throw e
                return Resolution.Done(CheckOutcome.NotAToken(address, NotATokenReason.UNKNOWN_ACCOUNT))
            }
        val token = ReportMapper.tokenOfPool(pool)
        return if (token != null) {
            Resolution.Token(token)
        } else {
            Resolution.Done(CheckOutcome.NotAToken(address, NotATokenReason.UNKNOWN_ACCOUNT))
        }
    }

    /** A lower-cased address from a DexScreener link: CoinGecko's search ignores case. */
    private suspend fun resolveFolded(folded: String): Resolution {
        val result = data.searchPools(folded)
        val pool = result.data.firstOrNull { it.attributes.address.equals(folded, ignoreCase = true) }
        val token =
            pool?.let { ReportMapper.tokenOfPool(it) }
                ?: result.data
                    .flatMap { pool ->
                        val links = pool.relationships
                        listOfNotNull(links?.baseToken?.data?.id, links?.quoteToken?.data?.id)
                    }
                    .mapNotNull { ReportMapper.addressOf(it) }
                    .firstOrNull { it.value.equals(folded, ignoreCase = true) }
        return token?.let { Resolution.Token(it) }
            ?: Resolution.Done(CheckOutcome.NotAToken(null, NotATokenReason.UNKNOWN_ACCOUNT))
    }

    private suspend fun resolveTicker(target: CheckTarget.Ticker): Resolution {
        val options = tickerOptions(target, data.searchPools(target.symbol))
        return when (options.size) {
            0 -> Resolution.Done(CheckOutcome.NoSuchTicker(target.symbol))
            1 -> Resolution.Token(options.single().address)
            else -> Resolution.Done(CheckOutcome.PickToken(target.symbol, options))
        }
    }

    private suspend fun ProducerScope<CheckEvent>.checkToken(
        mint: SolanaAddress,
        started: Long,
    ): CheckOutcome {
        cache.get(mint.value, FRESH_MILLIS)?.let { return ready(it.value, started) }
        val report = fetchReport(mint) ?: return CheckOutcome.NotIndexed(mint)
        cache.put(mint.value, report)
        return ready(report, started)
    }

    private suspend fun ProducerScope<CheckEvent>.fetchReport(mint: SolanaAddress): TokenReport? =
        coroutineScope {
            val info =
                async {
                    val result = orNullIfNotFound { data.tokenInfo(mint) }
                    send(CheckEvent.StepDone(CheckStep.INFO))
                    result
                }
            val pools =
                async {
                    val result = orNullIfNotFound { data.tokenPools(mint) } ?: EMPTY_POOLS
                    send(CheckEvent.StepDone(CheckStep.POOLS))
                    result
                }
            val holders =
                async {
                    val result = optional { data.topHolders(mint) }
                    send(CheckEvent.StepDone(CheckStep.HOLDERS))
                    result
                }
            val poolList = pools.await()
            val infoAttributes = info.await()?.data?.attributes
            val deepest = ReportMapper.deepest(poolList.data, poolList.included, mint)
            if (deepest == null) {
                holders.cancel()
                return@coroutineScope null
            }
            val trades = optional { data.trades(deepest.address, mint) }
            send(CheckEvent.StepDone(CheckStep.TRADES))
            TokenReport(
                token = ReportMapper.identity(mint, infoAttributes, poolList.included),
                mintAuthority = ReportMapper.authority(infoAttributes?.mintAuthority),
                freezeAuthority = ReportMapper.authority(infoAttributes?.freezeAuthority),
                honeypot = ReportMapper.honeypot(infoAttributes?.isHoneypot),
                holders = ReportMapper.holders(infoAttributes?.holders, holders.await()),
                pool = deepest,
                gtScore = infoAttributes?.gtScore,
                fetchedAtMillis = clock.nowMillis(),
                trades = ReportMapper.trades(trades),
            )
        }

    private fun ready(
        report: TokenReport,
        started: Long,
    ) = CheckOutcome.Ready(report, RiskAssessor.assess(report), clock.nowMillis() - started)

    /** Rate-limited with a stale answer on hand: show it, say how old, and when we retry. */
    private fun failure(
        error: ApiError,
        token: SolanaAddress?,
        started: Long,
    ): CheckOutcome {
        val stale = token?.takeIf { error is ApiError.RateLimited }?.let { cache.get(it.value, STALE_MAX_MILLIS) }
        return if (stale != null && error is ApiError.RateLimited) {
            ready(stale.value, started).copy(stale = Staleness(stale.ageMillis, error.retryAfterSeconds))
        } else {
            CheckOutcome.Failed(error, token)
        }
    }

    private fun tickerOptions(
        target: CheckTarget.Ticker,
        result: PoolListResponse,
    ): List<TickerOption> =
        result.data
            .mapNotNull { pool ->
                val token = ReportMapper.tokenOfPool(pool) ?: return@mapNotNull null
                val identity = ReportMapper.identity(token, null, result.included)
                if (!identity.symbol.equals(target.symbol, ignoreCase = true)) return@mapNotNull null
                val snapshot = ReportMapper.snapshot(pool, result.included, token)
                TickerOption(
                    address = token,
                    name = identity.name,
                    symbol = identity.symbol,
                    reserveUsd = snapshot.reserveUsd,
                    poolCreatedAtMillis = snapshot.createdAtMillis,
                    matchesText = token in target.addressesInText,
                )
            }.groupBy { it.address }
            .map { (_, pools) -> pools.maxBy { it.reserveUsd } }
            .sortedByDescending { it.reserveUsd }

    /** A 404 is an answer ("not indexed"), not a failure. */
    private suspend fun <T> orNullIfNotFound(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: ApiException) {
            if (e.error != ApiError.NotFound) throw e
            null
        }

    /** Extra detail (holders, trades, candles) never fails a check; the sheet shows what it has. */
    private suspend fun <T> optional(block: suspend () -> T): T? =
        try {
            block()
        } catch (ignored: ApiException) {
            null
        }

    companion object {
        /** Matches the Worker's cache: a token re-checked within a minute costs no API call. */
        const val FRESH_MILLIS = 60_000L

        /** Oldest answer Peek will show, marked stale, while rate-limited. */
        const val STALE_MAX_MILLIS = 30 * 60_000L
        const val CACHE_ENTRIES = 64
        const val CANDLE_HOURS = 24
        private val EMPTY_POOLS = PoolListResponse()
    }
}
