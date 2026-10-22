package com.example.splitwise.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.splitwise.R

/** Figtree, the sign face (OFL, docs/design/licenses). Latin only; Urdu and Arabic fall back to the system face. */
val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
    Font(R.font.figtree_extrabold, FontWeight.ExtraBold),
)

/** Money in every list and panel: tabular figures so amounts align on the decimal. */
const val TabularFigures = "tnum"

/**
 * A headline amount with its currency ("PKR", "$", "€") at 60% of the figure's size, so the number reads first;
 * signs, digits and separators keep the full size. For the big panel figures only: at list sizes the currency
 * would get too small to read.
 */
fun smallCurrency(amount: String): AnnotatedString = buildAnnotatedString {
    append(amount)
    CurrencyPart.findAll(amount).forEach { addStyle(SpanStyle(fontSize = 0.6.em), it.range.first, it.range.last + 1) }
}
private val CurrencyPart = Regex("[^\\p{Nd}\\s+\\-\u2212.,'\u00A0\u202F]+")

private fun style(weight: FontWeight, size: Int, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Figtree, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp,
)

val Typography = Typography(
    displayLarge = style(FontWeight.ExtraBold, 52, 58, -1.0),
    displayMedium = style(FontWeight.ExtraBold, 44, 50, -0.8),
    displaySmall = style(FontWeight.ExtraBold, 36, 42, -0.6),
    headlineLarge = style(FontWeight.ExtraBold, 32, 38, -0.5),
    headlineMedium = style(FontWeight.Bold, 28, 34, -0.3),
    headlineSmall = style(FontWeight.Bold, 24, 30, -0.2),
    titleLarge = style(FontWeight.Bold, 22, 28, -0.1),
    titleMedium = style(FontWeight.SemiBold, 16, 22),
    titleSmall = style(FontWeight.SemiBold, 14, 20),
    bodyLarge = style(FontWeight.Normal, 16, 24, 0.1),
    bodyMedium = style(FontWeight.Normal, 14, 20, 0.1),
    bodySmall = style(FontWeight.Normal, 12, 16, 0.2),
    labelLarge = style(FontWeight.SemiBold, 14, 20, 0.1),
    labelMedium = style(FontWeight.SemiBold, 12, 16, 0.3),
    labelSmall = style(FontWeight.SemiBold, 11, 16, 0.4),
)
