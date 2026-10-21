package com.example.splitwise.ui.settlement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.TabularFigures

internal val PanelText = Color.White
internal val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink

/**
 * Ink signage panel for a payment: the amount as the headline figure, then [content] (parties, date, note).
 * One per screen.
 */
@Composable
internal fun PaymentPanel(amount: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val panel = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) InkSoft else Ink
    Column(
        modifier = modifier.fillMaxWidth().background(panel, MaterialTheme.shapes.large).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            amount,
            style = MaterialTheme.typography.displaySmall.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = PanelText,
        )
        content()
    }
}

/** "From -> To" in panel type; the arrow mirrors in RTL. */
@Composable
internal fun PanelParties(from: String, to: String) {
    val a11y = stringResource(R.string.metro_pay_route_a11y, from, to)
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(from, style = MaterialTheme.typography.titleMedium, color = PanelText, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = PanelMuted, modifier = Modifier.size(18.dp))
        Text(to, style = MaterialTheme.typography.titleMedium, color = PanelText, modifier = Modifier.weight(1f, fill = false))
    }
}

/** A station on the line: solid = confirmed, ring = waiting to sync. */
@Composable
private fun Station(color: Color, filled: Boolean) {
    val m = Modifier.size(16.dp)
    if (filled) Box(m.background(color, CircleShape))
    else Box(m.background(MaterialTheme.colorScheme.surface, CircleShape).border(3.dp, color, CircleShape))
}

/**
 * Two stops joined by a short line segment: [from] -> [to] on the group's line. A row mirrors in RTL, so
 * the segment runs the right way round. [struckFrom] greys and strikes the first stop (a reversed payment).
 */
@Composable
internal fun StationPair(
    from: String,
    to: String,
    lineColor: Color,
    modifier: Modifier = Modifier,
    fromSub: String? = null,
    toSub: String? = null,
    struckFrom: Boolean = false,
    toPending: Boolean = false,
) {
    val a11y = stringResource(R.string.metro_pay_route_a11y, from, to)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val strike = if (struckFrom) TextDecoration.LineThrough else null
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = a11y }) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Station(if (struckFrom) MaterialTheme.colorScheme.outline else lineColor, filled = true)
            Box(Modifier.weight(1f).height(4.dp).background(if (struckFrom) MaterialTheme.colorScheme.outlineVariant else lineColor))
            Station(lineColor, filled = !toPending)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(from, style = MaterialTheme.typography.titleSmall, color = if (struckFrom) muted else MaterialTheme.colorScheme.onSurface, textDecoration = strike)
                fromSub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted, textDecoration = strike) }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(to, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                toSub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.End) }
            }
        }
    }
}
