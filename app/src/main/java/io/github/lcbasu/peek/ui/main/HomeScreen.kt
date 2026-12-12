package io.github.lcbasu.peek.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.domain.Format
import io.github.lcbasu.peek.history.WeekStats
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.BigButton
import io.github.lcbasu.peek.ui.components.ButtonKind
import io.github.lcbasu.peek.ui.components.Chip
import io.github.lcbasu.peek.ui.components.Hairline
import io.github.lcbasu.peek.ui.components.ListRow
import io.github.lcbasu.peek.ui.components.PeekCard
import io.github.lcbasu.peek.ui.components.Pill
import io.github.lcbasu.peek.ui.components.TokenAvatar
import io.github.lcbasu.peek.ui.components.Wordmark
import io.github.lcbasu.peek.ui.sheet.SheetBodyText
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.colors
import io.github.lcbasu.peek.ui.theme.peekType
import io.github.lcbasu.peek.wallet.WalletSession

/** Mock 13: your tokens, rated by the same checks as the sheet. */
@Composable
fun HomeScreen(
    state: HomeState,
    session: WalletSession?,
    actions: MainActions,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            if (session?.hasGenesisToken == true) {
                Chip("Genesis", icon = PeekIcons.Badge)
                Spacer(Modifier.width(8.dp))
            }
            if (session != null) Chip(session.address.short)
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            when (state) {
                HomeState.Loading -> SheetBodyText("Reading your wallet…")
                is HomeState.Failed -> FailedHome(state.message, actions)
                is HomeState.SignedOut -> SignedOutHome(state, actions)
                is HomeState.Holdings -> HoldingsHome(state, actions)
            }
        }
    }
}

@Composable
private fun HoldingsHome(
    state: HomeState.Holdings,
    actions: MainActions,
) {
    Text("Your tokens", style = peekType.small, color = PeekColors.Ink3, modifier = Modifier.padding(top = 6.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(Format.usdWhole(state.totalUsd), style = peekType.money, color = PeekColors.Ink)
        Spacer(Modifier.width(10.dp))
        Text(
            "${state.flagged} of ${state.rows.size} have flags",
            style = peekType.small,
            color = PeekColors.Ink2,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    ValueBar(state)
    if (state.rows.isEmpty()) {
        SheetBodyText("No tokens worth more than a dollar in this wallet.")
    } else {
        PeekCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Column {
                state.rows.forEachIndexed { index, row ->
                    if (index > 0) Hairline()
                    HoldingListRow(row) { actions.check(row.mint.value, CheckSource.HOME) }
                }
            }
        }
    }
    Footer(state.tickers, state.week)
}

/** Share of the wallet's value that is clear, flagged, or not yet rated. */
@Composable
private fun ValueBar(state: HomeState.Holdings) {
    val total = state.totalUsd.takeIf { it > 0 } ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        state.rows.forEach { row ->
            val color = row.severity?.colors()?.content ?: PeekColors.Rule2
            val share = (row.valueUsd / total).toFloat().coerceAtLeast(MIN_SEGMENT)
            Box(
                Modifier
                    .weight(share)
                    .height(6.dp)
                    .background(color),
            )
        }
    }
}

private const val MIN_SEGMENT = 0.01f

@Composable
private fun HoldingListRow(
    row: HoldingRow,
    onClick: () -> Unit,
) {
    ListRow(
        title = "${Format.quantity(row.amount)} ${row.symbol}",
        subtitle = row.summary ?: "Checking…",
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        leading = { TokenAvatar(row.symbol, row.mint.value, 38.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(Format.usdWhole(row.valueUsd), style = peekType.name, color = PeekColors.Ink)
                row.pill?.let { Pill(it, row.severity, Modifier.padding(top = 4.dp)) }
            }
        },
    )
}

@Composable
private fun SignedOutHome(
    state: HomeState.SignedOut,
    actions: MainActions,
) {
    Text(
        "Sign in to see your tokens rated",
        style = peekType.title,
        color = PeekColors.Ink,
        modifier = Modifier.padding(top = 10.dp),
    )
    SheetBodyText("Peek reads your balances only. It never asks to send, swap or trade.")
    Spacer(Modifier.size(16.dp))
    BigButton("Connect wallet", actions.signIn, icon = PeekIcons.Wallet)
    Spacer(Modifier.size(10.dp))
    BigButton(
        "Try it on a sample address",
        { actions.check(SAMPLE_ADDRESS, CheckSource.SAMPLE) },
        kind = ButtonKind.SECONDARY,
    )
    Footer(state.tickers, state.week)
}

@Composable
private fun FailedHome(
    message: String,
    actions: MainActions,
) {
    SheetBodyText(message)
    Spacer(Modifier.size(12.dp))
    BigButton("Try again", actions.refreshHome, icon = PeekIcons.Refresh)
}

@Composable
private fun Footer(
    tickers: List<Ticker>,
    week: WeekStats,
) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            tickers.joinToString(" · ") { "${it.symbol} ${Format.price(it.priceUsd)}" },
            style = peekType.small,
            color = PeekColors.Ink3,
            modifier = Modifier.weight(1f),
        )
        Attribution()
    }
    if (week.tokensChecked > 0) {
        PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    "This week: ${week.tokensChecked} tokens checked",
                    style = peekType.body.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "${week.authorityLive} had a freeze or mint key live",
                    style = peekType.small,
                    color = PeekColors.Ink2,
                )
            }
        }
    }
}
