package io.github.lcbasu.peek.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.peekType

private const val GRID = 32f
private const val LEDGE_ALPHA = 0.55f

/** The peek mark: an eye over a ledge, on the mocks' 32-unit grid. */
@Composable
fun PeekMark(size: Dp = 30.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / GRID
        drawRoundRect(PeekColors.Ink, Offset(u, u), Size(30 * u, 30 * u), CornerRadius(9 * u))
        val lid =
            Path().apply {
                moveTo(7 * u, 19.5f * u)
                arcTo(Rect(7 * u, 10.5f * u, 25 * u, 28.5f * u), 180f, 180f, false)
                close()
            }
        drawPath(lid, PeekColors.Citron)
        drawCircle(PeekColors.Ink, radius = 3 * u, center = Offset(16 * u, 16.2f * u))
        drawLine(PeekColors.Paper, Offset(5.5f * u, 19.5f * u), Offset(26.5f * u, 19.5f * u), 1.6f * u, StrokeCap.Round)
        drawRoundRect(
            PeekColors.Paper.copy(alpha = LEDGE_ALPHA),
            Offset(10 * u, 23 * u),
            Size(12 * u, 2 * u),
            CornerRadius(u),
        )
    }
}

/** Mark plus the serif "peek" wordmark. */
@Composable
fun Wordmark(markSize: Dp = 30.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PeekMark(markSize)
        Spacer(Modifier.width(10.dp))
        Text("peek", style = peekType.wordmark, color = PeekColors.Ink)
    }
}
