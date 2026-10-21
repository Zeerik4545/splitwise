package com.example.splitwise.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Metro Line palette: wayfinding signage. White ground, near-black ink, and a fixed set of line
 * colours, one per group. Light line colours carry white text at >= 4.5:1; the dark set carries ink.
 */
val Ink = Color(0xFF101820)
val InkSoft = Color(0xFF1B2530)
val Signal = Color(0xFFC8480F) // the orange line: primary action

// Financial semantics. Always pair these colors with explicit owe/owed copy or a sign.
private val OwedGreenOnLight = Color(0xFF0B7A4B)
val OwedGreenContainer = Color(0xFFD7F2E4)
val OwedGreenOnDark = Color(0xFF6FD9A6)
private val OwesOrangeOnLight = Color(0xFFB3261E)
val OwesOrangeContainer = Color(0xFFFCE0DC)
val OwesOrangeOnDark = Color(0xFFFFB4AB)

private val onDarkSurface: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Theme-aware owed/owes text colors. */
val OwedGreen: Color
    @Composable @ReadOnlyComposable
    get() = if (onDarkSurface) OwedGreenOnDark else OwedGreenOnLight

val OwesOrange: Color
    @Composable @ReadOnlyComposable
    get() = if (onDarkSurface) OwesOrangeOnDark else OwesOrangeOnLight

/** A group's line: [fill] for bars, badges and route strips; [onFill] for text on it. */
data class LineColor(val fill: Color, val onFill: Color)

private val LinesLight = listOf(
    LineColor(Color(0xFFC8480F), Color.White), // orange
    LineColor(Color(0xFF1F5FBF), Color.White), // cobalt
    LineColor(Color(0xFFC2185B), Color.White), // magenta
    LineColor(Color(0xFF00843D), Color.White), // green
    LineColor(Color(0xFF6A3FB5), Color.White), // violet
    LineColor(Color(0xFF007A87), Color.White), // teal
)
private val LinesDark = listOf(
    LineColor(Color(0xFFFF9A5C), Ink),
    LineColor(Color(0xFF7FB0FF), Ink),
    LineColor(Color(0xFFFF7FB3), Ink),
    LineColor(Color(0xFF5FD08E), Ink),
    LineColor(Color(0xFFB79BFF), Ink),
    LineColor(Color(0xFF5FD0DA), Ink),
)

/** Stable per group: the same id always rides the same line, on every screen and device. */
@Composable @ReadOnlyComposable
fun lineColorFor(groupId: String): LineColor {
    val lines = if (onDarkSurface) LinesDark else LinesLight
    return lines[Math.floorMod(groupId.hashCode(), lines.size)]
}

// Material 3 light roles.
val PrimaryLight = Signal
val OnPrimaryLight = Color.White
val PrimaryContainerLight = Color(0xFFFFE1CF)
val OnPrimaryContainerLight = Color(0xFF3A1200)
val SecondaryLight = Color(0xFF1F5FBF)
val OnSecondaryLight = Color.White
val SecondaryContainerLight = Color(0xFFDCE6F7)
val OnSecondaryContainerLight = Color(0xFF0B2350)
val TertiaryLight = Color(0xFF007A87)
val OnTertiaryLight = Color.White
val TertiaryContainerLight = Color(0xFFCDEFF2)
val OnTertiaryContainerLight = Color(0xFF00363D)
val BackgroundLight = Color.White
val OnBackgroundLight = Ink
val SurfaceLight = Color.White
val OnSurfaceLight = Ink
val SurfaceVariantLight = Color(0xFFE9EDF1)
val OnSurfaceVariantLight = Color(0xFF5B6673)
val SurfaceContainerLowestLight = Color.White
val SurfaceContainerLowLight = Color(0xFFF8F9FB)
val SurfaceContainerLight = Color(0xFFF4F6F8)
val SurfaceContainerHighLight = Color(0xFFEDF0F3)
val SurfaceContainerHighestLight = Color(0xFFE6EAEE)
val OutlineLight = Color(0xFF8A949F)
val OutlineVariantLight = Color(0xFFD5DBE1)
val ErrorLight = Color(0xFFB3261E)
val OnErrorLight = Color.White
val ErrorContainerLight = Color(0xFFFCE0DC)
val OnErrorContainerLight = Color(0xFF410E0B)

// Material 3 dark roles: the same signage on an unlit-platform ground.
val PrimaryDark = Color(0xFFFF9A5C)
val OnPrimaryDark = Ink
val PrimaryContainerDark = Color(0xFF6B2606)
val OnPrimaryContainerDark = Color(0xFFFFDBC9)
val SecondaryDark = Color(0xFF7FB0FF)
val OnSecondaryDark = Ink
val SecondaryContainerDark = Color(0xFF1C3A6B)
val OnSecondaryContainerDark = Color(0xFFDCE6F7)
val TertiaryDark = Color(0xFF5FD0DA)
val OnTertiaryDark = Ink
val TertiaryContainerDark = Color(0xFF004F57)
val OnTertiaryContainerDark = Color(0xFFCDEFF2)
val BackgroundDark = Color(0xFF0E141B)
val OnBackgroundDark = Color(0xFFE8EDF2)
val SurfaceDark = Color(0xFF0E141B)
val OnSurfaceDark = Color(0xFFE8EDF2)
val SurfaceVariantDark = Color(0xFF2A3440)
val OnSurfaceVariantDark = Color(0xFFA9B4C0)
val SurfaceContainerLowestDark = Color(0xFF0A0F14)
val SurfaceContainerLowDark = Color(0xFF131A22)
val SurfaceContainerDark = Color(0xFF151D27)
val SurfaceContainerHighDark = Color(0xFF1B2530)
val SurfaceContainerHighestDark = Color(0xFF222D39)
val OutlineDark = Color(0xFF7D8894)
val OutlineVariantDark = Color(0xFF2E3946)
val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF5C0F0A)
val ErrorContainerDark = Color(0xFF8C1D18)
val OnErrorContainerDark = Color(0xFFFCE0DC)
