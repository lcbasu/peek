package io.github.lcbasu.peek.ui.sheet

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lcbasu.peek.app.ViewModelFactory
import io.github.lcbasu.peek.app.graph
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.core.SourceApps
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekTheme
import kotlinx.coroutines.delay

/**
 * The translucent sheet over whatever app the user is in. Entry points: the text-selection menu
 * (ACTION_PROCESS_TEXT), the share sheet (ACTION_SEND), the Quick Settings tile, and Peek's own
 * screens. It only ever sees the text it is sent; it never reads the screen.
 */
class SheetActivity : ComponentActivity() {
    private val viewModel: SheetViewModel by viewModels(
        factoryProducer = {
            val graph = applicationContext.graph
            ViewModelFactory {
                SheetViewModel(graph.checker, graph.history, graph.sessions, graph.chain, graph.clock, graph.zone)
            }
        },
    )

    /** The tile can only read the clipboard once this window has focus (Android 10+). */
    private var waitingForClipboard = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent { PeekTheme { SheetRoot(viewModel, ::finish, ::copyToClipboard) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && waitingForClipboard) {
            waitingForClipboard = false
            val text = readClipboard()
            if (text.isNullOrBlank()) {
                viewModel.clipboardEmpty()
            } else {
                viewModel.start(SheetInput(text, CheckSource.TILE))
            }
        }
    }

    private fun handle(intent: Intent) {
        val caller = SourceApps.label(callingPackage ?: referrer?.host)
        when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                viewModel.start(SheetInput(text, CheckSource.TEXT_MENU, caller))
            }
            Intent.ACTION_SEND -> {
                // Browsers put the URL in EXTRA_TEXT and the page title in EXTRA_SUBJECT.
                val text =
                    listOfNotNull(
                        intent.getStringExtra(Intent.EXTRA_TEXT),
                        intent.getStringExtra(Intent.EXTRA_SUBJECT),
                    ).joinToString("\n")
                viewModel.start(SheetInput(text, CheckSource.SHARE, caller))
            }
            ACTION_FROM_TILE -> waitingForClipboard = true
            ACTION_CHECK -> {
                val sourceName = intent.getStringExtra(EXTRA_SOURCE)
                val source = CheckSource.entries.firstOrNull { it.name == sourceName }
                viewModel.start(SheetInput(intent.getStringExtra(Intent.EXTRA_TEXT), source ?: CheckSource.CHECK_TAB))
            }
            else -> viewModel.start(SheetInput(null, CheckSource.CHECK_TAB))
        }
    }

    private fun readClipboard(): String? {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private fun copyToClipboard(text: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Solana address", text))
        Toast.makeText(this, "Address copied", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_CHECK = "io.github.lcbasu.peek.action.CHECK"
        const val ACTION_FROM_TILE = "io.github.lcbasu.peek.action.FROM_TILE"
        const val EXTRA_SOURCE = "io.github.lcbasu.peek.extra.SOURCE"

        /** Opens the sheet on [text] from inside Peek (Home, Check, History). */
        fun checkIntent(
            context: Context,
            text: String,
            source: CheckSource,
        ): Intent =
            Intent(context, SheetActivity::class.java)
                .setAction(ACTION_CHECK)
                .putExtra(Intent.EXTRA_TEXT, text)
                .putExtra(EXTRA_SOURCE, source.name)
    }
}

private const val SHEET_MAX_HEIGHT_SHARE = 0.92f
private const val CLOCK_TICK_MILLIS = 1_000L

@Composable
private fun SheetRoot(
    viewModel: SheetViewModel,
    close: () -> Unit,
    copy: (String) -> Unit,
) {
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MILLIS)
            now.longValue = System.currentTimeMillis()
        }
    }
    BackHandler { if (!viewModel.back()) close() }
    val actions =
        SheetActions(
            close = close,
            retry = viewModel::retry,
            why = viewModel::openWhy,
            position = viewModel::openPosition,
            back = { if (!viewModel.back()) close() },
            pick = viewModel::pick,
            copy = copy,
        )
    val maxHeight = (LocalConfiguration.current.screenHeightDp * SHEET_MAX_HEIGHT_SHARE).dp
    Box(
        Modifier
            .fillMaxSize()
            .background(PeekColors.Scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val entered = remember { MutableTransitionState(false).apply { targetState = true } }
        AnimatedVisibility(visibleState = entered, enter = slideInVertically { it }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .background(PeekColors.Paper)
                    // Taps inside the sheet must not reach the scrim.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
            ) {
                GrabHandle()
                SheetBody(screen, now.longValue, actions)
            }
        }
    }
}
