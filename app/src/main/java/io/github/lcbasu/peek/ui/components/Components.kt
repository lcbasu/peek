package io.github.lcbasu.peek.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.colors
import io.github.lcbasu.peek.ui.theme.peekType
import kotlin.math.absoluteValue

/** Required on every screen by the hackathon rules, and simply honest. */
@Composable
fun Attribution(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(PeekIcons.Eye, contentDescription = null, tint = PeekColors.Ink3, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text("Data by CoinGecko API", style = peekType.tiny, color = PeekColors.Ink3)
    }
}

/** A token's initial on a soft fill that stays the same for the same address. */
@Composable
fun TokenAvatar(
    symbol: String,
    address: String,
    size: Dp = 40.dp,
) {
    val fill = PeekColors.AvatarFills[address.hashCode().absoluteValue % PeekColors.AvatarFills.size]
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol.take(1).uppercase(),
            style = peekType.name.copy(fontWeight = FontWeight.Bold, fontSize = (size.value * AVATAR_TEXT_RATIO).sp),
            color = PeekColors.Ink,
        )
    }
}

private const val AVATAR_TEXT_RATIO = 0.33f

/** "Clear", "4 flags", "Not indexed": a rounded label coloured by severity, or muted. */
@Composable
fun Pill(
    text: String,
    severity: Severity?,
    modifier: Modifier = Modifier,
) {
    val (content, container) =
        severity?.colors()?.let { it.content to it.container } ?: (PeekColors.Ink3 to PeekColors.Paper2)
    Text(
        text,
        modifier =
            modifier
                .clip(RoundedCornerShape(50))
                .background(container)
                .padding(horizontal = 9.dp, vertical = 5.dp),
        style = peekType.tiny.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        color = content,
    )
}

/** Small outlined label with an optional icon: "Genesis", "6oBo…Ajo5". */
@Composable
fun Chip(
    text: String,
    icon: ImageVector? = null,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val background = if (highlighted) PeekColors.Citron2 else PeekColors.Panel
    val border = if (highlighted) Color(0xFFCFE36A) else PeekColors.Rule
    val content = if (highlighted) PeekColors.CitronInk else PeekColors.Ink
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = peekType.small.copy(fontWeight = FontWeight.Medium), color = content)
    }
}

/** White rounded card with a hairline border. */
@Composable
fun PeekCard(
    modifier: Modifier = Modifier,
    borderColor: Color = PeekColors.Rule,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(PeekColors.Panel)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp)),
    ) { content() }
}

enum class ButtonKind { PRIMARY, SECONDARY }

/** Full-width pill button (54 dp) for onboarding screens. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    PeekButton(text, onClick, modifier.fillMaxWidth().height(54.dp), kind, icon, enabled)
}

/** The sheet's 44 dp buttons, side by side. */
@Composable
fun RowScope.SheetButton(
    text: String,
    onClick: () -> Unit,
    kind: ButtonKind = ButtonKind.SECONDARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    PeekButton(text, onClick, Modifier.weight(1f).height(44.dp), kind, icon, enabled)
}

@Composable
private fun PeekButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    kind: ButtonKind,
    icon: ImageVector?,
    enabled: Boolean,
) {
    val primary = kind == ButtonKind.PRIMARY
    val background = if (primary) PeekColors.Ink else PeekColors.Panel
    val content = if (primary) PeekColors.Paper else PeekColors.Ink
    val border = if (primary) PeekColors.Ink else PeekColors.Rule2
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) background else background.copy(alpha = DISABLED_ALPHA))
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = peekType.button, color = content, textAlign = TextAlign.Center)
    }
}

private const val DISABLED_ALPHA = 0.45f

/** Square icon button for a sheet's action row (close, copy). */
@Composable
fun SquareIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(PeekColors.Panel)
            .border(1.dp, PeekColors.Rule2, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = PeekColors.Ink, modifier = Modifier.size(18.dp))
    }
}

/** The 52 dp outlined icon tile at the top of the edge-state sheets. */
@Composable
fun StateIcon(
    icon: ImageVector,
    tint: Color = PeekColors.Ink,
) {
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PeekColors.Panel)
            .border(1.dp, PeekColors.Rule, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** A one-line row inside a card: leading, two lines of text, trailing. */
@Composable
fun ListRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = peekType.name, color = PeekColors.Ink)
            if (subtitle != null) Text(subtitle, style = peekType.small, color = PeekColors.Ink3)
            below()
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

/** Hairline between rows. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(PeekColors.Rule))
}

/** [text] with [emphasis] (if present in it) set in semibold, as the mocks bold key words. */
fun emphasized(
    text: String,
    emphasis: String?,
): AnnotatedString =
    buildAnnotatedString {
        val start = emphasis?.let { text.indexOf(it) } ?: -1
        if (emphasis == null || start < 0) {
            append(text)
            return@buildAnnotatedString
        }
        append(text.substring(0, start))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(emphasis) }
        append(text.substring(start + emphasis.length))
    }
