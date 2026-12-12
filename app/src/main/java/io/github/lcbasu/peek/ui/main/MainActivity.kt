package io.github.lcbasu.peek.ui.main

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import io.github.lcbasu.peek.R
import io.github.lcbasu.peek.app.ViewModelFactory
import io.github.lcbasu.peek.app.graph
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.tile.PeekTileService
import io.github.lcbasu.peek.ui.sheet.SheetActivity
import io.github.lcbasu.peek.ui.theme.PeekTheme
import io.github.lcbasu.peek.wallet.MwaSignIn

/** Peek's own screens: onboarding, then Home, Check, History and Settings. */
class MainActivity : ComponentActivity() {
    private val graph by lazy { applicationContext.graph }

    private val app: AppViewModel by viewModels(
        factoryProducer = { ViewModelFactory { AppViewModel(graph.sessions, graph.chain) } },
    )
    private val home: HomeViewModel by viewModels(
        factoryProducer = {
            ViewModelFactory { HomeViewModel(graph.chain, graph.coinGecko, graph.checker, graph.history, graph.clock) }
        },
    )
    private val history: HistoryViewModel by viewModels(
        factoryProducer = { ViewModelFactory { HistoryViewModel(graph.history, graph.clock, graph.zone) } },
    )

    /** Must exist before the activity starts: MWA launches the wallet through it. */
    private lateinit var walletSender: ActivityResultSender

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        walletSender = ActivityResultSender(this)
        val actions =
            MainActions(
                signIn = { app.signIn(MwaSignIn(walletSender, graph.clock)) },
                continueWithout = app::continueWithoutWallet,
                dismissSignIn = app::dismissSignInMessage,
                finishSetup = app::finishSetup,
                signOut = app::signOut,
                addTile = ::requestTile,
                check = ::openSheet,
                refreshHome = { home.load(app.state.value.session?.address) },
                searchHistory = history::search,
                clearHistory = history::clear,
            )
        setContent { PeekTheme { MainScreen(app, home, history, actions) } }
    }

    private fun openSheet(
        text: String,
        source: CheckSource,
    ) {
        startActivity(SheetActivity.checkIntent(this, text, source))
    }

    /** Android 13+ shows its own one-tap "Add tile" dialog (mock 12); older versions add it by hand. */
    private fun requestTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = getSystemService(StatusBarManager::class.java) ?: return
        manager.requestAddTileService(
            ComponentName(this, PeekTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile),
            mainExecutor,
        ) { result ->
            val added =
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            if (added) app.tileAdded()
        }
    }
}

/** Everything the screens can ask the activity to do. */
data class MainActions(
    val signIn: () -> Unit,
    val continueWithout: () -> Unit,
    val dismissSignIn: () -> Unit,
    val finishSetup: () -> Unit,
    val signOut: () -> Unit,
    val addTile: () -> Unit,
    val check: (String, CheckSource) -> Unit,
    val refreshHome: () -> Unit,
    val searchHistory: (String) -> Unit,
    val clearHistory: () -> Unit,
)
