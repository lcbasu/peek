package io.github.lcbasu.peek.ui.main

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.BuildConfig
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.BigButton
import io.github.lcbasu.peek.ui.components.ButtonKind
import io.github.lcbasu.peek.ui.components.Chip
import io.github.lcbasu.peek.ui.components.Hairline
import io.github.lcbasu.peek.ui.components.ListRow
import io.github.lcbasu.peek.ui.components.PeekCard
import io.github.lcbasu.peek.ui.components.Pill
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

/** A real, liquid Solana token for "Try it on a sample address": SKR, the Seeker token. */
const val SAMPLE_ADDRESS = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"

/** Mock 11 (onboarding) and the Settings tab: the three ways in, and what Peek never asks for. */
@Composable
fun SetupScreen(
    state: AppState,
    actions: MainActions,
    onboarding: Boolean,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
    ) {
        val session = state.session
        if (session != null) {
            Chip("Signed in as ${session.address.short}", icon = PeekIcons.Check, highlighted = true)
            Spacer(Modifier.size(16.dp))
        }
        Text("Three ways to Peek", style = peekType.title.copy(fontSize = peekType.display.fontSize * TITLE_SCALE))
        Text(
            "Peek needs no special permissions. It only sees text you send it.",
            style = peekType.small,
            color = PeekColors.Ink2,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        PeekCard(Modifier.fillMaxWidth()) {
            Column {
                SetupRow(PeekIcons.Text, "Text menu", "Long-press any address, tap Peek") {
                    Pill("Ready", Severity.CLEAR)
                }
                Hairline()
                SetupRow(PeekIcons.Share, "Share", "Send a DexScreener or pump.fun link") {
                    Pill("Ready", Severity.CLEAR)
                }
                Hairline()
                SetupRow(PeekIcons.Tile, "Quick Settings tile", tileHint()) {
                    when {
                        state.tileAdded -> Pill("Added", Severity.CLEAR)
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                            Chip("Add", highlighted = false, onClick = actions.addTile)
                        else -> Pill("Manual", null)
                    }
                }
            }
        }
        PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Column {
                SetupRow(PeekIcons.Bell, "Notifications", "Not used. Peek never pings you.") { Pill("Off", null) }
                Hairline()
                SetupRow(PeekIcons.Eye, "Screen reading", "Not requested. No accessibility service.") {
                    Pill("Never", null)
                }
            }
        }
        if (session?.hasGenesisToken == true) {
            PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PeekIcons.Badge, contentDescription = null, tint = PeekColors.CitronInk)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "Seeker Genesis Token found",
                            style = peekType.body.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            "Badge added. Read-only check, nothing signed.",
                            style = peekType.small,
                            color = PeekColors.Ink3,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(20.dp))
        BigButton("Try it on a sample address", { actions.check(SAMPLE_ADDRESS, CheckSource.SAMPLE) })
        if (onboarding) {
            Spacer(Modifier.size(10.dp))
            BigButton("Done", actions.finishSetup, kind = ButtonKind.SECONDARY)
        } else {
            AccountSection(state, actions)
        }
    }
}

private const val TITLE_SCALE = 0.88f

private fun tileHint(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        "Copy an address, tap the tile"
    } else {
        "Edit Quick Settings and drag Peek in"
    }

@Composable
private fun SetupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        modifier = Modifier.padding(vertical = 4.dp),
        leading = { Icon(icon, contentDescription = null, tint = PeekColors.Ink2, modifier = Modifier.size(22.dp)) },
        trailing = trailing,
    )
}

/** Settings only: sign in or out, clear history, and what Peek is built on. */
@Composable
private fun AccountSection(
    state: AppState,
    actions: MainActions,
) {
    Spacer(Modifier.size(24.dp))
    if (state.session != null) {
        BigButton("Sign out", actions.signOut, kind = ButtonKind.SECONDARY, icon = PeekIcons.Wallet)
    } else {
        BigButton("Connect wallet", actions.signIn, kind = ButtonKind.SECONDARY, icon = PeekIcons.Wallet)
    }
    Spacer(Modifier.size(10.dp))
    BigButton("Clear history", actions.clearHistory, kind = ButtonKind.SECONDARY, icon = PeekIcons.History)
    Text(
        "Peek ${BuildConfig.VERSION_NAME} · open source · facts, not advice. It never trades or moves funds.",
        style = peekType.small,
        color = PeekColors.Ink3,
        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
    )
    Attribution()
}
