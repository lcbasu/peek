package io.github.lcbasu.peek.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.lcbasu.peek.R
import io.github.lcbasu.peek.domain.Severity

/** The mocks' palette: paper and ink, a citron highlighter, and three verdict colours. */
@Immutable
object PeekColors {
    val Paper = Color(0xFFF5F3EC)
    val Paper2 = Color(0xFFECE9DF)
    val Panel = Color(0xFFFFFFFF)
    val Ink = Color(0xFF121411)
    val Ink2 = Color(0xFF3E423B)
    val Ink3 = Color(0xFF73776E)
    val Rule = Color(0xFFDEDACE)
    val Rule2 = Color(0xFFC9C4B5)
    val Citron = Color(0xFFDCEF5E)
    val Citron2 = Color(0xFFEEF8B4)
    val CitronInk = Color(0xFF3D4A00)
    val Clear = Color(0xFF166C43)
    val ClearBg = Color(0xFFE2F0E6)
    val ClearIconBg = Color(0xFFF0F7F2)
    val ClearIconRule = Color(0xFFC3DFCB)
    val Look = Color(0xFF8E5600)
    val LookBg = Color(0xFFF8ECD3)
    val Stop = Color(0xFFAE3220)
    val StopBg = Color(0xFFF7E0DA)
    val StopIconBg = Color(0xFFFBEFEC)
    val StopIconRule = Color(0xFFEBC6BE)
    val Skeleton = Color(0xFFE7E3D8)
    val Scrim = Color(0x6B0E0F0D)
    val Snackbar = Color(0xFF2D2F31)
    val SnackbarText = Color(0xFFE8EAED)
    val SnackbarMuted = Color(0xFFBDC1C6)
    val SnackbarAction = Color(0xFFA8C7FA)

    /** Soft fills for token initials, picked by address so a token keeps its colour. */
    val AvatarFills =
        listOf(
            Color(0xFFF1D9A6),
            Color(0xFFCFE0F1),
            Color(0xFFD6E8C4),
            Color(0xFFF3D3C6),
            Color(0xFFDAD6EC),
            Color(0xFFE3DDD2),
            Color(0xFFD8E4DD),
            Color(0xFFF0E2C8),
        )
}

/** Foreground and background for a verdict pill or box. */
data class SeverityColors(
    val content: Color,
    val container: Color,
)

fun Severity.colors(): SeverityColors =
    when (this) {
        Severity.CLEAR -> SeverityColors(PeekColors.Clear, PeekColors.ClearBg)
        Severity.LOOK -> SeverityColors(PeekColors.Look, PeekColors.LookBg)
        Severity.STOP -> SeverityColors(PeekColors.Stop, PeekColors.StopBg)
    }

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight) =
    Font(R.font.inter, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

object PeekFonts {
    val Serif = FontFamily(Font(R.font.instrument_serif, FontWeight.Normal))

    @OptIn(ExperimentalTextApi::class)
    val Sans =
        FontFamily(
            inter(FontWeight.Normal),
            inter(FontWeight.Medium),
            inter(FontWeight.SemiBold),
            inter(FontWeight.Bold),
        )
    val Mono = FontFamily.Monospace
}

/** Type scale read off the mocks (px there = sp here). */
@Immutable
data class PeekType(
    val display: TextStyle = TextStyle(fontFamily = PeekFonts.Serif, fontSize = 34.sp, lineHeight = 38.sp),
    val title: TextStyle = TextStyle(fontFamily = PeekFonts.Serif, fontSize = 27.sp, lineHeight = 31.sp),
    val verdict: TextStyle = TextStyle(fontFamily = PeekFonts.Serif, fontSize = 25.sp, lineHeight = 28.sp),
    val money: TextStyle = TextStyle(fontFamily = PeekFonts.Serif, fontSize = 44.sp, lineHeight = 48.sp),
    val wordmark: TextStyle = TextStyle(fontFamily = PeekFonts.Serif, fontSize = 28.sp, lineHeight = 28.sp),
    val name: TextStyle = TextStyle(fontFamily = PeekFonts.Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    val body: TextStyle = TextStyle(fontFamily = PeekFonts.Sans, fontSize = 15.sp, lineHeight = 20.sp),
    val small: TextStyle = TextStyle(fontFamily = PeekFonts.Sans, fontSize = 13.sp, lineHeight = 17.sp),
    val tiny: TextStyle = TextStyle(fontFamily = PeekFonts.Sans, fontWeight = FontWeight.Medium, fontSize = 11.5.sp),
    val mono: TextStyle = TextStyle(fontFamily = PeekFonts.Mono, fontSize = 11.5.sp, lineHeight = 16.sp),
    val button: TextStyle = TextStyle(fontFamily = PeekFonts.Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
)

val LocalPeekType = staticCompositionLocalOf { PeekType() }

@Composable
fun PeekTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
            lightColorScheme(
                primary = PeekColors.Ink,
                onPrimary = PeekColors.Paper,
                background = PeekColors.Paper,
                onBackground = PeekColors.Ink,
                surface = PeekColors.Paper,
                onSurface = PeekColors.Ink,
                surfaceVariant = PeekColors.Paper2,
                outline = PeekColors.Rule2,
            ),
        content = content,
    )
}

/** Shorthand for the type scale inside composables. */
val peekType: PeekType
    @Composable get() = LocalPeekType.current
