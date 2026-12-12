package io.github.lcbasu.peek.testing

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.PoolListResponse
import io.github.lcbasu.peek.data.coingecko.TokenInfoResponse
import io.github.lcbasu.peek.data.coingecko.TopHoldersResponse
import io.github.lcbasu.peek.data.coingecko.TradesResponse
import io.github.lcbasu.peek.domain.HolderSummary
import io.github.lcbasu.peek.domain.ReportMapper
import io.github.lcbasu.peek.domain.TokenReport

/** Reports built from the fixtures exactly as the checker builds them. */
object SampleReports {
    fun build(
        token: SolanaAddress,
        info: String,
        pools: String,
        holders: String? = null,
        trades: String? = null,
        fetchedAt: Long = Fixtures.NOW_MILLIS,
    ): TokenReport {
        val infoDto = Fixtures.coinGecko<TokenInfoResponse>(info).data.attributes
        val poolList = Fixtures.coinGecko<PoolListResponse>(pools)
        val top = holders?.let { Fixtures.coinGecko<TopHoldersResponse>(it) }
        return TokenReport(
            token = ReportMapper.identity(token, infoDto, poolList.included),
            mintAuthority = ReportMapper.authority(infoDto.mintAuthority),
            freezeAuthority = ReportMapper.authority(infoDto.freezeAuthority),
            honeypot = ReportMapper.honeypot(infoDto.isHoneypot),
            holders = ReportMapper.holders(infoDto.holders, top),
            pool = ReportMapper.deepest(poolList.data, poolList.included, token),
            gtScore = infoDto.gtScore,
            fetchedAtMillis = fetchedAt,
            trades = ReportMapper.trades(trades?.let { Fixtures.coinGecko<TradesResponse>(it) }),
        )
    }

    /** A holder summary from a real token_info and top_holders pair, as the checker maps it. */
    fun holders(
        info: String,
        top: String,
    ): HolderSummary =
        requireNotNull(
            ReportMapper.holders(
                Fixtures.coinGecko<TokenInfoResponse>(info).data.attributes.holders,
                Fixtures.coinGecko<TopHoldersResponse>(top),
            ),
        )

    /** Wrapped SOL on 12 Dec 2026: its main pool ("LP") is the largest holder at 30%. */
    val wsolHolders: HolderSummary get() = holders("token_info_wsol.json", "top_holders_wsol.json")

    /** PUMP on 12 Dec 2026: no labelled pools, one unlabelled wallet holds 28%. */
    val pumpHolders: HolderSummary get() = holders("token_info_pump.json", "top_holders_pump.json")

    val moon: TokenReport
        get() =
            build(
                Fixtures.MOON,
                "token_info_moon.json",
                "pools_moon.json",
                "top_holders_moon.json",
                "trades_moon.json",
            )

    val kite: TokenReport get() = build(Fixtures.KITE, "token_info_kite.json", "pools_kite.json")
}
