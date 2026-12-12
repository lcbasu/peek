package io.github.lcbasu.peek.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The mocks' line icons (24-unit grid, 1.7 stroke, round caps), as Compose vectors.
 * Path data is copied from the approved mocks so app and landing page draw the same marks.
 */
object PeekIcons {
    val Drop: ImageVector by lazy {
        line(
            "Drop",
            "M12 3.5c3 3.6 6 7 6 10.2a6 6 0 0 1-12 0C6 10.5 9 7.1 12 3.5z",
        )
    }

    val Freeze: ImageVector by lazy {
        line(
            "Freeze",
            "M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9M9.5 4.5 12 6.5l2.5-2M9.5 19.5 12 17.5l2.5 2",
        )
    }

    val Mint: ImageVector by lazy {
        line(
            "Mint",
            "M4,12.0a8,8 0 1,0 16,0a8,8 0 1,0 -16,0 M12 8.5v7M8.5 12h7",
        )
    }

    val People: ImageVector by lazy {
        line(
            "People",
            "M6,8.0a3,3 0 1,0 6,0a3,3 0 1,0 -6,0 M3.5 19c.6-3.2 2.8-5 5.5-5s4.9 1.8 5.5 5 M14.6,9.0" +
                "a2.4,2.4 0 1,0 4.8,0a2.4,2.4 0 1,0 -4.8,0 M16.2 14.1c2.4.2 4 1.9 4.4 4.9",
        )
    }

    val Sell: ImageVector by lazy {
        line(
            "Sell",
            "M3 7l6 6 4-4 8 8M15 17h6v-6",
        )
    }

    val ShieldOk: ImageVector by lazy {
        line(
            "ShieldOk",
            "M12 3l7 3v5.5c0 4.4-3 7.8-7 9.5-4-1.7-7-5.1-7-9.5V6z M8.8 12.2l2.2 2.2 4.3-4.4",
        )
    }

    val Refresh: ImageVector by lazy {
        line(
            "Refresh",
            "M20 11a8 8 0 1 0-2.3 5.7M20 5v6h-6",
        )
    }

    val Offline: ImageVector by lazy {
        line(
            "Offline",
            "M3 3l18 18M8.5 16.2a5 5 0 0 1 6.2-.6M5 12.8a10 10 0 0 1 4.2-2.6M19 12.8a10 10 0 0 0-3-2" +
                "M2 9.3a14 14 0 0 1 4.3-2.6M22 9.3A14 14 0 0 0 11 5.6M12 19.5h.01",
        )
    }

    val Back: ImageVector by lazy {
        line(
            "Back",
            "M15 6l-6 6 6 6",
        )
    }

    val Gear: ImageVector by lazy {
        line(
            "Gear",
            "M9,12.0a3,3 0 1,0 6,0a3,3 0 1,0 -6,0 M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6" +
                "l1.8 1.8M16.6 16.6l1.8 1.8M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8",
        )
    }

    val Check: ImageVector by lazy {
        line(
            "Check",
            "M5 12.5l4.5 4.5L19 7.5",
        )
    }

    val Close: ImageVector by lazy {
        line(
            "Close",
            "M6 6l12 12M18 6L6 18",
        )
    }

    val Alert: ImageVector by lazy {
        line(
            "Alert",
            "M12 4l9 16H3z M12 10v4.5M12 17.2v.3",
        )
    }

    val Lock: ImageVector by lazy {
        line(
            "Lock",
            "M7.5,10.5h9a2.5,2.5 0 0,1 2.5,2.5v5a2.5,2.5 0 0,1 -2.5,2.5h-9a2.5,2.5 0 0,1 -2.5,-2.5v-5" +
                "a2.5,2.5 0 0,1 2.5,-2.5z M8 10.5V8a4 4 0 0 1 8 0v2.5",
        )
    }

    val Eye: ImageVector by lazy {
        line(
            "Eye",
            "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z M9,12.0" +
                "a3,3 0 1,0 6,0a3,3 0 1,0 -6,0",
        )
    }

    val Wallet: ImageVector by lazy {
        line(
            "Wallet",
            "M6,6.0h12a3,3 0 0,1 3,3v7a3,3 0 0,1 -3,3h-12a3,3 0 0,1 -3,-3v-7a3,3 0 0,1 3,-3z M3 10h18" +
                "M16 14.5h2",
        )
    }

    val Chevron: ImageVector by lazy {
        line(
            "Chevron",
            "M9 6l6 6-6 6",
        )
    }

    val Copy: ImageVector by lazy {
        line(
            "Copy",
            "M10.5,8.0h7a2.5,2.5 0 0,1 2.5,2.5v7a2.5,2.5 0 0,1 -2.5,2.5h-7a2.5,2.5 0 0,1 -2.5,-2.5v-7" +
                "a2.5,2.5 0 0,1 2.5,-2.5z M16 8V6.5A2.5 2.5 0 0 0 13.5 4h-7A2.5 2.5 0 0 0 4 6.5v7" +
                "A2.5 2.5 0 0 0 6.5 16H8",
        )
    }

    val Share: ImageVector by lazy {
        line(
            "Share",
            "M3.6,12.0a2.4,2.4 0 1,0 4.8,0a2.4,2.4 0 1,0 -4.8,0 M14.6,6.0a2.4,2.4 0 1,0 4.8,0" +
                "a2.4,2.4 0 1,0 -4.8,0 M14.6,18.0a2.4,2.4 0 1,0 4.8,0a2.4,2.4 0 1,0 -4.8,0 M8.2 11" +
                "l6.6-3.8M8.2 13l6.6 3.8",
        )
    }

    val Shield: ImageVector by lazy {
        line(
            "Shield",
            "M12 3l7 3v5.5c0 4.4-3 7.8-7 9.5-4-1.7-7-5.1-7-9.5V6z",
        )
    }

    val Tile: ImageVector by lazy {
        line(
            "Tile",
            "M6,4.0h3a2,2 0 0,1 2,2v3a2,2 0 0,1 -2,2h-3a2,2 0 0,1 -2,-2v-3a2,2 0 0,1 2,-2z M15,4.0h3" +
                "a2,2 0 0,1 2,2v3a2,2 0 0,1 -2,2h-3a2,2 0 0,1 -2,-2v-3a2,2 0 0,1 2,-2z M6,13.0h3" +
                "a2,2 0 0,1 2,2v3a2,2 0 0,1 -2,2h-3a2,2 0 0,1 -2,-2v-3a2,2 0 0,1 2,-2z M15,13.0h3" +
                "a2,2 0 0,1 2,2v3a2,2 0 0,1 -2,2h-3a2,2 0 0,1 -2,-2v-3a2,2 0 0,1 2,-2z",
        )
    }

    val Text: ImageVector by lazy {
        line(
            "Text",
            "M5 6h14M12 6v13M8.5 19h7",
        )
    }

    val Bell: ImageVector by lazy {
        line(
            "Bell",
            "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z M10 20.5a2 2 0 0 0 4 0",
        )
    }

    val Search: ImageVector by lazy {
        line(
            "Search",
            "M4.5,11.0a6.5,6.5 0 1,0 13,0a6.5,6.5 0 1,0 -13,0 M16 16l4.5 4.5",
        )
    }

    val Home: ImageVector by lazy {
        line(
            "Home",
            "M4 11l8-6.5 8 6.5V20h-5v-5.5H9V20H4z",
        )
    }

    val History: ImageVector by lazy {
        line(
            "History",
            "M4 12a8 8 0 1 0 2.4-5.7M4 4v4h4M12 8v4l3 2",
        )
    }

    val Clock: ImageVector by lazy {
        line(
            "Clock",
            "M3.5,12.0a8.5,8.5 0 1,0 17,0a8.5,8.5 0 1,0 -17,0 M12 7.5V12l3 2",
        )
    }

    val Badge: ImageVector by lazy {
        line(
            "Badge",
            "M12 3l7.5 4.3v8.7L12 20.3 4.5 16V7.3z M9 12l2 2 4-4",
        )
    }

    val Key: ImageVector by lazy {
        line(
            "Key",
            "M4,15.0a4,4 0 1,0 8,0a4,4 0 1,0 -8,0 M11 12l8-8M16 7l2 2",
        )
    }

    val Download: ImageVector by lazy {
        line(
            "Download",
            "M12 4v11M7 10.5l5 5 5-5M5 20h14",
        )
    }

    val Link: ImageVector by lazy {
        line(
            "Link",
            "M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3" +
                "A4 4 0 0 0 11 18.7l1-1",
        )
    }

    private const val GRID = 24f
    private const val STROKE = 1.7f

    private fun line(
        name: String,
        pathData: String,
    ): ImageVector =
        ImageVector
            .Builder(
                name = name,
                defaultWidth = GRID.dp,
                defaultHeight = GRID.dp,
                viewportWidth = GRID,
                viewportHeight = GRID,
            )
            .addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
