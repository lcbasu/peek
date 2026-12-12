package io.github.lcbasu.peek.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.domain.Authority
import io.github.lcbasu.peek.domain.Evidence
import io.github.lcbasu.peek.domain.EvidenceBuilder
import io.github.lcbasu.peek.domain.Fact
import io.github.lcbasu.peek.domain.FactKind
import io.github.lcbasu.peek.domain.Format
import io.github.lcbasu.peek.domain.HolderSummary
import io.github.lcbasu.peek.domain.ImpactPoint
import io.github.lcbasu.peek.domain.PoolMath
import io.github.lcbasu.peek.domain.Position
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.BigButton
import io.github.lcbasu.peek.ui.components.ButtonKind
import io.github.lcbasu.peek.ui.components.FlowBars
import io.github.lcbasu.peek.ui.components.HolderBar
import io.github.lcbasu.peek.ui.components.ImpactCurve
import io.github.lcbasu.peek.ui.components.PeekCard
import io.github.lcbasu.peek.ui.components.Pill
import io.github.lcbasu.peek.ui.components.PriceLine
import io.github.lcbasu.peek.ui.components.TokenAvatar
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

/** Holder band fills, darkest first: top 10 reads as the heaviest. */
private val BAND_COLORS = listOf(PeekColors.Ink, PeekColors.Ink2, PeekColors.Ink3, PeekColors.Rule2)

/** Mock 17: the evidence behind each sentence. */
@Composable
fun WhySheet(
    screen: SheetScreen.Why,
    nowMillis: Long,
    actions: SheetActions,
) {
    val ready = screen.result.ready
    val report = ready.report
    val assessment = ready.assessment
    Column {
        SubHeader(
            title = "${report.token.symbol} · why",
            symbol = report.token.symbol,
            address = report.token.address.value,
            pill = {
                Pill(SheetCopy.flags(assessment.flagCount), assessment.severity.takeIf { assessment.flagCount > 0 })
            },
            onBack = actions.back,
        )
        val evidence = screen.evidence
        if (evidence == null) {
            Text("Loading the evidence…", style = peekType.small, color = PeekColors.Ink3)
        } else {
            WhyCards(evidence, report.pool?.reserveUsd, report.holders, ready.report.token.symbol)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Attribution(Modifier.weight(1f))
            Text(
                "cached ${Format.shortAge(nowMillis - report.fetchedAtMillis)}",
                style = peekType.tiny,
                color = PeekColors.Ink3,
            )
        }
    }
}

@Composable
private fun WhyCards(
    evidence: Evidence,
    reserveUsd: Double?,
    holders: HolderSummary?,
    symbol: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val closes = evidence.candles.map { it.close }
        val peak = evidence.peakUsd
        val now = evidence.nowUsd
        if (closes.size >= 2 && peak != null && now != null) {
            ChartCard("Price, 24 h", "peak ${Format.price(peak)} → ${Format.price(now)}", now < peak) {
                PriceLine(
                    closes,
                    if (now < peak) PeekColors.Stop else PeekColors.Clear,
                    "Price of $symbol over 24 hours, from ${Format.price(closes.first())} to ${Format.price(now)}",
                )
            }
        }
        if (reserveUsd != null && evidence.impact.isNotEmpty()) {
            ChartCard("If you sell now", "pool ${Format.usdCompact(reserveUsd)}", down = false) {
                ImpactCurve(
                    evidence.impact,
                    marker = null,
                    color = PeekColors.Stop,
                    description = impactDescription(reserveUsd),
                )
                Text(
                    "x·y=k on reserve_in_usd/2 per side, fee excluded",
                    style = peekType.mono,
                    color = PeekColors.Ink3,
                )
            }
        }
        if (holders != null && holders.bands.isNotEmpty()) {
            val count = holders.count?.let { "${Format.count(it)} holders" }.orEmpty()
            ChartCard("Who holds it", count, down = false) {
                HolderBar(
                    holders.bands,
                    BAND_COLORS,
                    holders.bands.joinToString { "${it.label} ${Format.wholePercent(it.percent)}" },
                )
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    holders.bands.forEachIndexed { i, band ->
                        val label = "${band.label} ${Format.wholePercent(band.percent)}"
                        LegendItem(BAND_COLORS[i % BAND_COLORS.size], label)
                    }
                }
                holders.largest?.let { top ->
                    val short = "${top.address.take(SHORT_SIDE)}…${top.address.takeLast(SHORT_SIDE)}"
                    val label = top.label?.let { " · $it" }.orEmpty()
                    Text(
                        "Largest: $short ${Format.onePlacePercent(top.percent)}$label",
                        style = peekType.small,
                        color = PeekColors.Ink2,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        if (evidence.flow.any { it.buys + it.sells > 0 }) {
            ChartCard("Buys vs sells, last ${evidence.flow.size} h", "buys · sells", down = false) {
                val buys = evidence.flow.sumOf { it.buys }
                val sells = evidence.flow.sumOf { it.sells }
                FlowBars(evidence.flow, "$buys buys and $sells sells in the last ${evidence.flow.size} hours")
            }
        }
    }
}

private const val SHORT_SIDE = 4

private fun impactDescription(reserveUsd: Double): String {
    val sell = PoolMath.referenceSellUsd(reserveUsd)
    return "Selling ${Format.usdWhole(sell)} drops the price ${Format.percentOf(PoolMath.priceDrop(reserveUsd, sell))}"
}

@Composable
private fun ChartCard(
    title: String,
    note: String,
    down: Boolean,
    content: @Composable () -> Unit,
) {
    PeekCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text(
                    title,
                    style = peekType.small.copy(fontWeight = FontWeight.SemiBold),
                    color = PeekColors.Ink,
                    modifier = Modifier.weight(1f),
                )
                Text(note, style = peekType.small, color = if (down) PeekColors.Stop else PeekColors.Ink3)
            }
            content()
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = peekType.tiny, color = PeekColors.Ink2)
    }
}

/** Mock 28: what the signed-in wallet holds, on paper and on exit. */
@Composable
fun HoldingSheet(
    screen: SheetScreen.Holding,
    actions: SheetActions,
) {
    val ready = screen.result.ready
    val report = ready.report
    val position = screen.position
    val amount = Format.quantity(position.amount)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TokenAvatar(report.token.symbol, report.token.address.value)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("You hold $amount ${report.token.symbol}", style = peekType.name, color = PeekColors.Ink)
                Text("${screen.owner.short} · read from your wallet", style = peekType.mono, color = PeekColors.Ink3)
            }
            Pill(ready.assessment.pill, ready.assessment.severity)
        }
        Row(Modifier.padding(top = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ValueCard(
                label = "Worth on paper",
                value = Format.usdCompact(position.worthUsd),
                note = "$amount × ${report.priceUsd?.let { Format.price(it) }.orEmpty()}",
                warn = false,
                modifier = Modifier.weight(1f),
            )
            ExitCard(position, Modifier.weight(1f))
        }
        report.pool?.let { pool ->
            val drop = PoolMath.priceDrop(pool.reserveUsd, position.worthUsd)
            ImpactCurve(
                points = EvidenceBuilder.impactCurve(pool.reserveUsd),
                marker = ImpactPoint(position.worthUsd, drop),
                color = PeekColors.Stop,
                description =
                    "Selling all $amount ${report.token.symbol} would move the price ${Format.percentOf(drop)}",
            )
        }
        if (report.freezeAuthority == Authority.ACTIVE) {
            FactRow(
                Fact(
                    kind = FactKind.FREEZE,
                    severity = Severity.STOP,
                    text = "The issuer could freeze these $amount tokens at any time.",
                    emphasis = "could freeze",
                    source = "freeze_authority yes",
                    short = "can freeze",
                ),
            )
        }
        NeverTradesNote()
        Attribution(Modifier.padding(top = 10.dp, bottom = 12.dp))
        BigButton("Back to the check", actions.back, kind = ButtonKind.SECONDARY, icon = PeekIcons.Back)
    }
}

@Composable
private fun ExitCard(
    position: Position,
    modifier: Modifier,
) {
    val exit = position.exitUsd
    ValueCard(
        label = "If you sold it all now",
        value = exit?.let { "≈ ${Format.usdCompact(it)}" } ?: "No pool",
        note = position.exitNote ?: "nothing to sell into",
        warn = exit == null || (position.slippageUsd ?: 0.0) > position.worthUsd * Position.THIN_EXIT_SHARE,
        modifier = modifier,
    )
}

@Composable
private fun ValueCard(
    label: String,
    value: String,
    note: String,
    warn: Boolean,
    modifier: Modifier,
) {
    val accent = if (warn) PeekColors.Stop else PeekColors.Ink
    PeekCard(modifier, borderColor = if (warn) PeekColors.StopIconRule else PeekColors.Rule) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = peekType.small, color = if (warn) PeekColors.Stop else PeekColors.Ink3)
            Text(value, style = peekType.title.copy(fontSize = peekType.display.fontSize), color = accent)
            Text(note, style = peekType.tiny, color = PeekColors.Ink3)
        }
    }
}

/** "Peek never trades. Open your wallet to act." */
@Composable
private fun NeverTradesNote() {
    PeekCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(PeekIcons.Shield, contentDescription = null, tint = PeekColors.Ink2, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Peek never trades. Open your wallet to act.", style = peekType.small, color = PeekColors.Ink2)
        }
    }
}
