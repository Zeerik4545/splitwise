package com.example.splitwise.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Azure Ledger brand palette.
 *
 * Android uses deep tonal layering rather than literal iOS-style glass. Keep the vivid blues for
 * high-emphasis actions and hero surfaces, and use the ice/neutral roles for dense financial data.
 */
val InkNavy = Color(0xFF071A33)
val InkNavySoft = Color(0xFF102A50)
val AzurePrimary = Color(0xFF155EEF)
val AzureBright = Color(0xFF2D8CFF)
val AzureDeep = Color(0xFF0B45B5)
val SkyAccent = Color(0xFF55C2FF)
val IceBlue = Color(0xFFF3F8FF)
val MistBlue = Color(0xFFD9E9FF)

// Compatibility aliases while call sites migrate from the prototype palette.
val SplitwiseTeal = AzurePrimary
val SplitwiseTealDark = AzureDeep
val SplitwiseTealLight = MistBlue

// Financial semantics. Always pair these colors with explicit owe/owed copy or a sign.
private val OwedGreenOnLight = Color(0xFF087A55)
val OwedGreenContainer = Color(0xFFD8F8E9)
val OwedGreenOnDark = Color(0xFF74E2B4)
private val OwesOrangeOnLight = Color(0xFFB52D35)
val OwesOrangeContainer = Color(0xFFFFDAD9)
val OwesOrangeOnDark = Color(0xFFFFB4AB)

private val onDarkSurface: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Theme-aware owed/owes text colors: the light-surface shades are only 3.4:1 / 2.9:1 on dark surfaces. */
val OwedGreen: Color
    @Composable @ReadOnlyComposable
    get() = if (onDarkSurface) OwedGreenOnDark else OwedGreenOnLight

val OwesOrange: Color
    @Composable @ReadOnlyComposable
    get() = if (onDarkSurface) OwesOrangeOnDark else OwesOrangeOnLight

// Kept for older component references.
val SplitwiseOrange = OwesOrangeOnLight
val SplitwiseOrangeLight = OwesOrangeContainer

// Material 3 light roles.
val PrimaryLight = AzurePrimary
val OnPrimaryLight = Color.White
val PrimaryContainerLight = MistBlue
val OnPrimaryContainerLight = Color(0xFF001A41)
val SecondaryLight = Color(0xFF465D83)
val OnSecondaryLight = Color.White
val SecondaryContainerLight = Color(0xFFD8E3FF)
val OnSecondaryContainerLight = Color(0xFF001A41)
val TertiaryLight = Color(0xFF006783)
val OnTertiaryLight = Color.White
val TertiaryContainerLight = Color(0xFFBCE9FF)
val OnTertiaryContainerLight = Color(0xFF001F2A)
val BackgroundLight = Color(0xFFF7F9FF)
val OnBackgroundLight = InkNavy
val SurfaceLight = Color(0xFFFBFCFF)
val OnSurfaceLight = InkNavy
val SurfaceVariantLight = Color(0xFFE0E5EF)
val OnSurfaceVariantLight = Color(0xFF424753)
val OutlineLight = Color(0xFF737984)
val OutlineVariantLight = Color(0xFFC3C9D4)
val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color.White
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

// Material 3 dark roles.
val PrimaryDark = Color(0xFFADC6FF)
val OnPrimaryDark = Color(0xFF002E68)
val PrimaryContainerDark = Color(0xFF004493)
val OnPrimaryContainerDark = Color(0xFFD8E3FF)
val SecondaryDark = Color(0xFFB0C6EB)
val OnSecondaryDark = Color(0xFF18304F)
val SecondaryContainerDark = Color(0xFF304766)
val OnSecondaryContainerDark = Color(0xFFD8E3FF)
val TertiaryDark = Color(0xFF61D3FF)
val OnTertiaryDark = Color(0xFF003546)
val TertiaryContainerDark = Color(0xFF004D64)
val OnTertiaryContainerDark = Color(0xFFBCE9FF)
val BackgroundDark = Color(0xFF08111F)
val OnBackgroundDark = Color(0xFFE3E8F2)
val SurfaceDark = Color(0xFF0D1625)
val OnSurfaceDark = Color(0xFFE3E8F2)
val SurfaceVariantDark = Color(0xFF424753)
val OnSurfaceVariantDark = Color(0xFFC3C9D4)
val OutlineDark = Color(0xFF8D929E)
val OutlineVariantDark = Color(0xFF424753)
val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)
