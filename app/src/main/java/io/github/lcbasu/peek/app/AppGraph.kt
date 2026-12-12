package io.github.lcbasu.peek.app

import android.content.Context
import io.github.lcbasu.peek.BuildConfig
import io.github.lcbasu.peek.check.TokenChecker
import io.github.lcbasu.peek.data.coingecko.CoinGeckoClient
import io.github.lcbasu.peek.data.coingecko.CoinGeckoConfig
import io.github.lcbasu.peek.data.solana.SolanaRpcClient
import io.github.lcbasu.peek.history.FileHistoryStore
import io.github.lcbasu.peek.history.HistoryStore
import io.github.lcbasu.peek.net.Clock
import io.github.lcbasu.peek.net.HttpExecutor
import io.github.lcbasu.peek.wallet.PrefsSessionStore
import io.github.lcbasu.peek.wallet.SessionStore
import java.io.File
import java.time.ZoneId

/**
 * The app's single object graph, built once per process. Plain constructors, no DI framework:
 * the graph is small enough to read in one screen.
 */
class AppGraph(
    context: Context,
) {
    val clock: Clock = Clock.SYSTEM
    val zone: ZoneId get() = ZoneId.systemDefault()

    private val http = HttpExecutor(HttpExecutor.defaultClient())

    val coinGecko =
        CoinGeckoClient(
            CoinGeckoConfig(
                baseUrl = BuildConfig.API_BASE_URL,
                keyHeader = BuildConfig.API_KEY_HEADER,
                apiKey = BuildConfig.API_KEY,
            ),
            http,
        )

    val chain = SolanaRpcClient(BuildConfig.RPC_URL, http)

    /** One checker per process, so its 60 s cache is shared by the sheet and Home. */
    val checker = TokenChecker(coinGecko, chain, clock)

    val history: HistoryStore = FileHistoryStore(File(context.filesDir, FileHistoryStore.FILE_NAME))

    val sessions: SessionStore = PrefsSessionStore(context)
}
