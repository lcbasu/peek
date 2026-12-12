package io.github.lcbasu.peek.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lcbasu.peek.check.CheckStep
import io.github.lcbasu.peek.check.TickerOption
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.domain.Fact
import io.github.lcbasu.peek.domain.FactKind
import io.github.lcbasu.peek.domain.Format
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.history.HistoryVerdict
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.ButtonKind
import io.github.lcbasu.peek.ui.components.Hairline
import io.github.lcbasu.peek.ui.components.ListRow
import io.github.lcbasu.peek.ui.components.PeekCard
import io.github.lcbasu.peek.ui.components.Pill
import io.github.lcbasu.peek.ui.components.SheetButton
import io.github.lcbasu.peek.ui.components.SquareIconButton
import io.github.lcbasu.peek.ui.components.StateIcon
import io.github.lcbasu.peek.ui.components.TokenAvatar
import io.github.lcbasu.peek.ui.components.emphasized
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.colors
import io.github.lcbasu.peek.ui.theme.peekType

/** What the sheet's buttons do; the activity wires these to the view model and the system. */
data class SheetActions(
    val close: () -> Unit,
    val retry: () -> Unit,
    val why: () -> Unit,
    val position: () -> Unit,
    val back: () -> Unit,
    val pick: (TickerOption) -> Unit,
    val copy: (String) -> Unit,
)

/** Routes a [SheetScreen] to its composable. */
@Composable
fun SheetBody(
    screen: SheetScreen,
    nowMillis: Long,
    actions: SheetActions,
) {
    when (screen) {
        is SheetScreen.Loading -> LoadingSheet(screen)
        is SheetScreen.Result -> ResultSheet(screen, nowMillis, actions)
        is SheetScreen.Why -> WhySheet(screen, nowMillis, actions)
        is SheetScreen.Holding -> HoldingSheet(screen, actions)
        is SheetScreen.Pick -> PickSheet(screen, nowMillis, actions)
        is SheetScreen.Wallet -> WalletSheet(screen.address, actions)
        is SheetScreen.NotToken -> {
            val (title, body) = SheetCopy.notToken(screen.reason)
            MessageSheet(PeekIcons.Alert, PeekColors.Ink, title, body, actions, address = screen.address)
        }
        is SheetScreen.TooNew -> TooNewSheet(screen, actions)
        is SheetScreen.Busy ->
            MessageSheet(
                PeekIcons.Clock,
                PeekColors.Look,
                "CoinGecko is busy.",
                "Too many checks at once. Peek will try again in ${screen.secondsLeft} s.",
                actions,
            )
        is SheetScreen.Offline -> OfflineSheet(screen, actions)
        is SheetScreen.NoAddress -> {
            val (title, body) = SheetCopy.unreadable(screen.reason)
            MessageSheet(PeekIcons.Text, PeekColors.Ink, title, body, actions)
        }
        is SheetScreen.NoTicker ->
            MessageSheet(
                PeekIcons.Search,
                PeekColors.Ink,
                "No Solana token called \$${screen.symbol}.",
                "CoinGecko lists no pool for that ticker. Long-press the token's address instead.",
                actions,
            )
        is SheetScreen.Problem ->
            MessageSheet(
                PeekIcons.Alert,
                PeekColors.Stop,
                "Peek couldn't check this.",
                screen.message,
                actions,
                canRetry = true,
            )
    }
}

/** Grab handle at the top of every sheet. */
@Composable
fun GrabHandle() {
    Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(PeekColors.Rule2))
    }
}

@Composable
private fun LoadingSheet(screen: SheetScreen.Loading) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(PeekColors.Paper2))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(screen.title, style = peekType.name, color = PeekColors.Ink)
                Text(screen.subtitle, style = peekType.mono, color = PeekColors.Ink3)
            }
            Text(Format.seconds(screen.elapsedMillis), style = peekType.small, color = PeekColors.Ink3)
        }
        val progress = screen.done.size.toFloat() / CheckStep.entries.size
        Box(
            Modifier
                .padding(top = 16.dp, bottom = 6.dp)
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(PeekColors.Rule),
        ) {
            Box(Modifier.fillMaxWidth(progress.coerceAtLeast(MIN_PROGRESS)).height(3.dp).background(PeekColors.Ink))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CheckStep.entries.forEach { step ->
                val done = step in screen.done
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (done) {
                        Icon(
                            PeekIcons.Check,
                            contentDescription = null,
                            tint = PeekColors.Clear,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    val label = if (done) " ${step.label}" else "${step.label}…"
                    Text(label, style = peekType.small, color = PeekColors.Ink3)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        repeat(SKELETON_ROWS) { index ->
            if (index > 0) Hairline()
            SkeletonRow(index)
        }
        Spacer(Modifier.height(10.dp))
        Attribution()
    }
}

private const val MIN_PROGRESS = 0.08f
private const val SKELETON_ROWS = 5
private val SKELETON_WIDTHS = listOf(0.88f to 0.58f, 0.70f to 0.40f, 0.64f to 0.34f, 0.80f to 0.50f, 0.74f to 0.44f)

@Composable
private fun SkeletonBar(
    fraction: Float,
    height: Dp,
) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .clip(RoundedCornerShape(7.dp))
            .background(PeekColors.Skeleton),
    )
}

/** Serif title of an edge-state sheet. */
@Composable
fun SheetTitle(
    text: String,
    top: Dp = 14.dp,
) {
    Text(text, style = peekType.title, color = PeekColors.Ink, modifier = Modifier.padding(top = top, bottom = 6.dp))
}

@Composable
fun SheetBodyText(text: String) {
    Text(text, style = peekType.body, color = PeekColors.Ink2)
}

@Composable
private fun SkeletonRow(index: Int) {
    val (first, second) = SKELETON_WIDTHS[index % SKELETON_WIDTHS.size]
    Row(Modifier.padding(vertical = 11.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).border(1.dp, PeekColors.Rule, RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            SkeletonBar(first, 14.dp)
            Spacer(Modifier.height(7.dp))
            SkeletonBar(second, 9.dp)
        }
    }
}

/** Avatar, name, short address, price and change: the top of every result. */
@Composable
fun TokenHeader(
    name: String,
    symbol: String,
    address: SolanaAddress,
    priceUsd: Double?,
    change: Pair<String, Boolean>?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TokenAvatar(symbol, address.value)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val title = if (name.equals(symbol, ignoreCase = true)) symbol else "$name · $symbol"
            Text(title, style = peekType.name.copy(fontSize = NAME_SIZE), color = PeekColors.Ink)
            Text("${address.short} · Solana", style = peekType.mono, color = PeekColors.Ink3)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (priceUsd != null) Text(Format.price(priceUsd), style = peekType.name, color = PeekColors.Ink)
            change?.let { (text, down) ->
                Text(text, style = peekType.small, color = if (down) PeekColors.Stop else PeekColors.Clear)
            }
        }
    }
}

private val NAME_SIZE = 17.sp

@Composable
private fun ResultSheet(
    screen: SheetScreen.Result,
    nowMillis: Long,
    actions: SheetActions,
) {
    val report = screen.ready.report
    val assessment = screen.ready.assessment
    Column {
        screen.stale?.let { StaleNotice(SheetCopy.stale(it)) }
        TokenHeader(
            report.token.name,
            report.token.symbol,
            report.token.address,
            report.priceUsd,
            SheetCopy.change(report.pool),
        )
        Verdict(assessment.severity, assessment.headline, assessment.subline)
        assessment.facts.forEachIndexed { index, fact ->
            if (index > 0) Hairline()
            FactRow(fact)
        }
        Hairline(Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text(
                SheetCopy.meta(report, nowMillis),
                style = peekType.small,
                color = PeekColors.Ink3,
                modifier = Modifier.weight(1f),
            )
            Text(Format.seconds(screen.ready.elapsedMillis), style = peekType.small, color = PeekColors.Ink3)
        }
        Attribution(Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            screen.position?.let {
                val label = "You hold ${Format.quantity(it.amount)}"
                SheetButton(label, actions.position, ButtonKind.PRIMARY, PeekIcons.Wallet)
            }
            SheetButton("Why", actions.why, icon = PeekIcons.Search)
            SquareIconButton(PeekIcons.Close, "Close", actions.close)
        }
    }
}

@Composable
private fun StaleNotice(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PeekColors.LookBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PeekIcons.Clock, contentDescription = null, tint = PeekColors.Look, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = peekType.small, color = PeekColors.Look)
    }
}

/** "4 things to know" box, coloured by the worst fact. */
@Composable
fun Verdict(
    severity: Severity,
    headline: String,
    subline: String,
) {
    val colors = severity.colors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.container)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = if (severity == Severity.CLEAR) PeekIcons.ShieldOk else PeekIcons.Alert
        Icon(icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(headline, style = peekType.verdict, color = colors.content)
        Spacer(Modifier.weight(1f))
        Text(
            subline,
            style = peekType.small.copy(fontSize = peekType.tiny.fontSize),
            color = colors.content,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}

private fun FactKind.icon(): ImageVector =
    when (this) {
        FactKind.HONEYPOT -> PeekIcons.Lock
        FactKind.LIQUIDITY -> PeekIcons.Drop
        FactKind.FREEZE -> PeekIcons.Freeze
        FactKind.MINT -> PeekIcons.Mint
        FactKind.HOLDERS -> PeekIcons.People
        FactKind.FLOW -> PeekIcons.Sell
    }

/** One plain sentence with its icon tile and the CoinGecko field behind it. */
@Composable
fun FactRow(
    fact: Fact,
    text: String = fact.text,
) {
    val (tint, fill, rule) =
        when (fact.severity) {
            Severity.STOP -> Triple(PeekColors.Stop, PeekColors.StopIconBg, PeekColors.StopIconRule)
            Severity.LOOK -> Triple(PeekColors.Look, PeekColors.LookBg, PeekColors.Rule)
            Severity.CLEAR -> Triple(PeekColors.Clear, PeekColors.ClearIconBg, PeekColors.ClearIconRule)
        }
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(fill)
                .border(1.dp, rule, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(fact.kind.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(emphasized(text, fact.emphasis), style = peekType.body, color = PeekColors.Ink)
            Text(fact.source, style = peekType.mono, color = PeekColors.Ink3, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun PickSheet(
    screen: SheetScreen.Pick,
    nowMillis: Long,
    actions: SheetActions,
) {
    Column {
        SheetTitle("${screen.options.size} tokens are called \$${screen.symbol}", top = 0.dp)
        Text(
            "Tickers aren't unique. Pick the one whose address matches the chat. Sorted by pool size.",
            style = peekType.small,
            color = PeekColors.Ink2,
            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        PeekCard {
            Column {
                screen.options.forEachIndexed { index, option ->
                    if (index > 0) Hairline()
                    val age = option.poolCreatedAtMillis?.let { " · ${Format.age(nowMillis - it)} old" }.orEmpty()
                    ListRow(
                        title = option.name,
                        subtitle = "${option.address.short} · ${Format.usdCompact(option.reserveUsd)} pool$age",
                        modifier =
                            Modifier
                                .background(if (option.matchesText) PeekColors.Citron2 else Color.Transparent)
                                .clickable(role = Role.Button) { actions.pick(option) },
                        leading = { TokenAvatar(option.symbol, option.address.value, 36.dp) },
                        trailing = {
                            Icon(PeekIcons.Chevron, contentDescription = "Check ${option.name}", tint = PeekColors.Ink3)
                        },
                    )
                }
            }
        }
        if (screen.options.any { it.matchesText }) {
            Text(
                "Highlighted: matches an address in the text you sent",
                style = peekType.small,
                color = PeekColors.Ink3,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
            )
        }
        Attribution(Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun WalletSheet(
    address: SolanaAddress,
    actions: SheetActions,
) {
    Column {
        StateIcon(PeekIcons.Wallet)
        SheetTitle("That's a wallet, not a token.")
        SheetBodyText("Peek checks token addresses. This one belongs to a person's wallet.")
        PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(
                "${address.value.take(ADDRESS_SIDE)}…${address.value.takeLast(ADDRESS_SIDE)}\n" +
                    "owner: System Program → wallet",
                style = peekType.mono.copy(fontSize = peekType.small.fontSize),
                color = PeekColors.Ink2,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton("Copy", { actions.copy(address.value) }, icon = PeekIcons.Copy)
            SheetButton("Got it", actions.close, ButtonKind.PRIMARY)
        }
        Attribution(Modifier.padding(top = 12.dp))
    }
}

private const val ADDRESS_SIDE = 8

@Composable
private fun TooNewSheet(
    screen: SheetScreen.TooNew,
    actions: SheetActions,
) {
    Column {
        StateIcon(PeekIcons.Clock, PeekColors.Look)
        SheetTitle("CoinGecko hasn't seen a pool yet.")
        SheetBodyText("${screen.token.short} was created moments ago or has no trading pool.")
        PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(
                "New tokens usually appear within minutes. A token with no pool can’t be sold at any price.",
                style = peekType.small,
                color = PeekColors.Ink2,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        Row(Modifier.padding(top = 12.dp)) {
            SheetButton(
                SheetCopy.checkAgain(screen.secondsLeft),
                actions.retry,
                ButtonKind.PRIMARY,
                PeekIcons.Refresh,
                enabled = screen.secondsLeft == 0,
            )
        }
        Attribution(Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun OfflineSheet(
    screen: SheetScreen.Offline,
    actions: SheetActions,
) {
    Column {
        StateIcon(PeekIcons.Offline)
        SheetTitle("You're offline.")
        val last = screen.last
        SheetBodyText(
            if (last != null) {
                "Peek needs a connection to ask CoinGecko. Here's what it last saw for this token."
            } else {
                "Peek needs a connection to ask CoinGecko. Connect, then try again."
            },
        )
        if (last != null) {
            PeekCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Last check: ${last.symbol}",
                            style = peekType.name,
                            color = PeekColors.Ink2,
                            modifier = Modifier.weight(1f),
                        )
                        HistoryPill(last.verdict, last.flagCount, last.severity)
                    }
                    Text(
                        "${screen.lastSeen} · may be out of date",
                        style = peekType.small,
                        color = PeekColors.Ink3,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Row(Modifier.padding(top = 12.dp)) {
            SheetButton("Try again", actions.retry, ButtonKind.PRIMARY, PeekIcons.Refresh)
        }
        Attribution(Modifier.padding(top = 12.dp))
    }
}

/** "Clear", "2 flags" or "Not indexed" for a remembered check. */
@Composable
fun HistoryPill(
    verdict: HistoryVerdict,
    flagCount: Int,
    severity: Severity,
) {
    when {
        verdict == HistoryVerdict.NOT_INDEXED -> Pill("Not indexed", null)
        flagCount == 0 -> Pill("Clear", Severity.CLEAR)
        flagCount == 1 -> Pill("1 flag", severity)
        else -> Pill("$flagCount flags", severity)
    }
}

/** Icon, serif title, one line of why, and the close (or retry) button. */
@Composable
private fun MessageSheet(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String,
    actions: SheetActions,
    address: SolanaAddress? = null,
    canRetry: Boolean = false,
) {
    Column {
        StateIcon(icon, tint)
        SheetTitle(title)
        SheetBodyText(body)
        if (address != null) {
            Text(address.short, style = peekType.mono, color = PeekColors.Ink3, modifier = Modifier.padding(top = 8.dp))
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canRetry) SheetButton("Try again", actions.retry, icon = PeekIcons.Refresh)
            SheetButton("Got it", actions.close, ButtonKind.PRIMARY)
        }
        Attribution(Modifier.padding(top = 12.dp))
    }
}

/** Header row of a sub-screen: back, avatar, title, and a trailing pill. */
@Composable
fun SubHeader(
    title: String,
    symbol: String,
    address: String,
    pill: @Composable () -> Unit,
    onBack: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(PeekIcons.Back, contentDescription = "Back", tint = PeekColors.Ink)
        }
        Spacer(Modifier.width(6.dp))
        TokenAvatar(symbol, address, 30.dp)
        Spacer(Modifier.width(10.dp))
        Text(title, style = peekType.name, color = PeekColors.Ink, modifier = Modifier.weight(1f))
        pill()
    }
}
