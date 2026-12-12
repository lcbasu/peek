package io.github.lcbasu.peek.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.domain.FlowBucket
import io.github.lcbasu.peek.domain.HolderBand
import io.github.lcbasu.peek.domain.ImpactPoint
import io.github.lcbasu.peek.ui.theme.PeekColors
import kotlin.math.ln

private const val LINE_WIDTH_DP = 2f
private const val MARKER_RADIUS_DP = 4f
private const val BAR_GAP_DP = 3f
private const val BAR_CORNER_DP = 3f

/** A price line, oldest left; the last point is marked. */
@Composable
fun PriceLine(
    values: List<Double>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(90.dp).semantics { contentDescription = description }) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val span = (values.max() - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (values.size - 1)
        val points =
            values.mapIndexed { i, v ->
                Offset(i * stepX, (size.height * (1 - (v - min) / span)).toFloat())
            }
        val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        drawPath(path, color, style = Stroke(width = LINE_WIDTH_DP.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, radius = MARKER_RADIUS_DP.dp.toPx(), center = points.last())
    }
}

/** Price drop against sell size (log scale), with an optional marker at the user's holding. */
@Composable
fun ImpactCurve(
    points: List<ImpactPoint>,
    marker: ImpactPoint?,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(90.dp).semantics { contentDescription = description }) {
        if (points.size < 2) return@Canvas
        val minX = ln(points.first().sellUsd)
        val spanX = (ln(points.last().sellUsd) - minX).takeIf { it > 0 } ?: 1.0
        val maxY = points.maxOf { it.drop }.takeIf { it > 0 } ?: 1.0
        fun at(
            sell: Double,
            drop: Double,
        ) = Offset(
            (size.width * (ln(sell) - minX) / spanX).toFloat(),
            (size.height * (1 - drop / maxY)).toFloat(),
        )
        drawLine(PeekColors.Rule, Offset(0f, size.height), Offset(size.width, size.height))
        val path =
            Path().apply {
                points.forEachIndexed { i, p ->
                    val o = at(p.sellUsd, p.drop)
                    if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                }
            }
        drawPath(path, color, style = Stroke(width = LINE_WIDTH_DP.dp.toPx(), cap = StrokeCap.Round))
        if (marker == null) return@Canvas
        val sell = marker.sellUsd.coerceIn(points.first().sellUsd, points.last().sellUsd)
        drawCircle(color, radius = MARKER_RADIUS_DP.dp.toPx(), center = at(sell, marker.drop.coerceAtMost(maxY)))
    }
}

/** Holder bands as one stacked bar, darkest for the top 10. */
@Composable
fun HolderBar(
    bands: List<HolderBand>,
    colors: List<Color>,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = description }) {
        val total = bands.sumOf { it.percent }.takeIf { it > 0 } ?: return@Canvas
        var x = 0f
        bands.forEachIndexed { i, band ->
            val w = (size.width * band.percent / total).toFloat()
            drawRoundRect(
                colors[i % colors.size],
                topLeft = Offset(x, 0f),
                size = Size((w - BAR_GAP_DP.dp.toPx()).coerceAtLeast(1f), size.height),
                cornerRadius = CornerRadius(BAR_CORNER_DP.dp.toPx()),
            )
            x += w
        }
    }
}

/** Buys (green) and sells (red) per hour, side by side, oldest left. */
@Composable
fun FlowBars(
    buckets: List<FlowBucket>,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(80.dp).semantics { contentDescription = description }) {
        if (buckets.isEmpty()) return@Canvas
        val max = buckets.maxOf { maxOf(it.buys, it.sells) }.takeIf { it > 0 } ?: 1
        val slot = size.width / buckets.size
        val bar = (slot - BAR_GAP_DP.dp.toPx() * 3) / 2
        buckets.forEachIndexed { i, bucket ->
            val left = i * slot + BAR_GAP_DP.dp.toPx()
            val pair = listOf(bucket.buys to PeekColors.Clear, bucket.sells to PeekColors.Stop)
            pair.forEachIndexed { j, (count, color) ->
                val h = size.height * count / max
                drawRoundRect(
                    color,
                    topLeft = Offset(left + j * (bar + BAR_GAP_DP.dp.toPx()), size.height - h),
                    size = Size(bar, h),
                    cornerRadius = CornerRadius(BAR_CORNER_DP.dp.toPx()),
                )
            }
        }
    }
}
