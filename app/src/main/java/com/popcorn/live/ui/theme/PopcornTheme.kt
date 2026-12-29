package com.popcorn.live.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popcorn.live.R

val Obsidian = Color(0xFF0D0E11)
val SurfaceLow = Color(0xFF15181D)
val SurfaceHigh = Color(0xFF1C2025)
val SurfaceHighest = Color(0xFF272D34)
val Accent = Color(0xFFD3DCE4)
val AccentDeep = SurfaceHighest
val LiveRed = Color(0xFFDC5364)
val TextPrimary = Color(0xFFF3F4F2)
val TextSecondary = Color(0xFFAEB8C2)
val OutlineGhost = Color(0xFF333A42)
val FocusSurface = Accent
internal val CinemaFocus = FocusSurface
val FocusText = Obsidian

val CatalogBackground = Brush.verticalGradient(
    0f to SurfaceLow,
    0.75f to Obsidian,
)

private val PopcornColors = darkColorScheme(
    background = Obsidian,
    surface = SurfaceLow,
    surfaceVariant = SurfaceHigh,
    primary = Accent,
    secondary = AccentDeep,
    tertiary = LiveRed,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    onPrimary = FocusText,
    onSecondary = TextPrimary,
    outline = OutlineGhost,
    outlineVariant = OutlineGhost,
    surfaceContainerLowest = Obsidian,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceLow,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
)

private val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
)

private fun tvText(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Geist,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = height.sp,
    letterSpacing = 0.sp,
)

private val PopcornTypography = Typography(
    displayLarge = tvText(38, 42, FontWeight.Bold),
    displayMedium = tvText(34, 39, FontWeight.Bold),
    displaySmall = tvText(30, 35, FontWeight.Bold),
    headlineLarge = tvText(27, 32, FontWeight.SemiBold),
    headlineMedium = tvText(24, 29, FontWeight.SemiBold),
    headlineSmall = tvText(21, 26, FontWeight.SemiBold),
    titleLarge = tvText(17, 22, FontWeight.SemiBold),
    titleMedium = tvText(16, 21, FontWeight.SemiBold),
    titleSmall = tvText(14, 19, FontWeight.Medium),
    bodyLarge = tvText(15, 22),
    bodyMedium = tvText(14, 20),
    bodySmall = tvText(12, 17),
    labelLarge = tvText(13, 18, FontWeight.Medium),
    labelMedium = tvText(12, 16, FontWeight.Medium),
    labelSmall = tvText(11, 15, FontWeight.Medium),
)

internal object CinemaStyle {
    val Title = tvText(30, 35, FontWeight.Bold)
    val Instruction = tvText(15, 22)
    val ActionLabel = tvText(16, 21, FontWeight.SemiBold)

    val ActionHeight = 46.dp
    val MenuRowHeight = 64.dp
    val Shape = RoundedCornerShape(16.dp)
    val FocusPadding = 4.dp
    val FocusShape = RoundedCornerShape(16.dp + FocusPadding)
    val Glass = SurfaceLow.copy(alpha = .94f)
    val Outline = OutlineGhost
}

private const val TV_LAYOUT_SCALE = 0.85f

// Apply the TV layout scale once. Type still follows the viewer’s system preference.
internal fun popcornDensity(system: Density): Density =
    Density(system.density * TV_LAYOUT_SCALE, system.fontScale)

@Composable
fun PopcornTheme(content: @Composable () -> Unit) {
    val systemDensity = LocalDensity.current
    val appDensity = remember(systemDensity) {
        popcornDensity(systemDensity)
    }
    CompositionLocalProvider(LocalDensity provides appDensity) {
        MaterialTheme(
            colorScheme = PopcornColors,
            typography = PopcornTypography,
            content = content,
        )
    }
}
