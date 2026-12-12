package io.github.lcbasu.peek.history

import io.github.lcbasu.peek.check.CheckOutcome
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.domain.Authority
import io.github.lcbasu.peek.domain.Severity
import kotlinx.serialization.Serializable

/** What a past check found, as History and the offline sheet show it. */
enum class HistoryVerdict { CHECKED, NOT_INDEXED }

/** One token's latest check, kept on this phone only. */
@Serializable
data class HistoryEntry(
    val address: String,
    val name: String,
    val symbol: String,
    val source: CheckSource,
    /** "Telegram", "X", "Chrome" when the calling app is known. */
    val sourceApp: String? = null,
    val checkedAtMillis: Long,
    val verdict: HistoryVerdict,
    val flagCount: Int = 0,
    val severity: Severity = Severity.CLEAR,
    val reserveUsd: Double? = null,
    /** The pool depth at the check before this one, for "pool $31k → $12k". */
    val previousReserveUsd: Double? = null,
    val authorityLive: Boolean = false,
) {
    companion object {
        /** A finished check worth remembering; failures and pick lists are not. */
        fun from(
            outcome: CheckOutcome,
            source: CheckSource,
            sourceApp: String?,
            nowMillis: Long,
        ): HistoryEntry? =
            when (outcome) {
                is CheckOutcome.Ready -> {
                    val report = outcome.report
                    HistoryEntry(
                        address = report.token.address.value,
                        name = report.token.name,
                        symbol = report.token.symbol,
                        source = source,
                        sourceApp = sourceApp,
                        checkedAtMillis = nowMillis,
                        verdict = HistoryVerdict.CHECKED,
                        flagCount = outcome.assessment.flagCount,
                        severity = outcome.assessment.severity,
                        reserveUsd = report.pool?.reserveUsd,
                        authorityLive =
                            report.mintAuthority == Authority.ACTIVE || report.freezeAuthority == Authority.ACTIVE,
                    )
                }
                is CheckOutcome.NotIndexed ->
                    HistoryEntry(
                        address = outcome.token.value,
                        name = outcome.token.short,
                        symbol = outcome.token.short,
                        source = source,
                        sourceApp = sourceApp,
                        checkedAtMillis = nowMillis,
                        verdict = HistoryVerdict.NOT_INDEXED,
                    )
                else -> null
            }
    }
}
