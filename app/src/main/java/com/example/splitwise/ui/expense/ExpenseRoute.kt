package com.example.splitwise.ui.expense

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.components.RoleBadge

/** Text on the ink signage panel (same values as BalanceSummaryCard). */
internal val PanelText = Color.White
internal val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink

/** The headline figure's ink signage panel; one per screen. */
@Composable
internal fun SignagePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // Dark theme: lift the panel off the near-ink ground.
    val panel = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) InkSoft else Ink
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panel, MaterialTheme.shapes.large)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        content = content,
    )
}

/** Money in rows and panels: tabular, and Ltr so a sign never lands on the wrong side in RTL. */
internal fun TextStyle.money(): TextStyle = copy(fontFeatureSettings = TabularFigures, textDirection = TextDirection.Ltr)

/** How a station on a vertical route is drawn. */
internal enum class Station {
    /** Filled: confirmed. */
    Confirmed,

    /** Ring: written here, not yet confirmed by the server. */
    Pending,

    /** Grey ring: deleted or reversed. */
    Reversed,

    /** The end of the line: the total the stations add up to. */
    Terminus,
}

/**
 * One station on a vertical metro line: a 4dp track in [line] through a ring at the first text line.
 * [first]/[last] trim the track so the line starts and ends at a station. Decorative only.
 */
@Composable
internal fun RouteStation(
    line: Color,
    kind: Station,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ground = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.outline
    val firstLine = MaterialTheme.typography.bodyLarge.lineHeight
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val x = 10.dp.toPx().let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                val y = 12.dp.toPx() + firstLine.toPx() / 2
                val c = Offset(x, y)
                val track = 4.dp.toPx()
                if (!first) drawLine(line, Offset(x, 0f), c, track)
                if (!last) drawLine(line, c, Offset(x, size.height), track)
                val r = 7.dp.toPx()
                when (kind) {
                    Station.Confirmed -> drawCircle(line, r, c)
                    Station.Pending -> {
                        drawCircle(ground, r, c)
                        drawCircle(line, r - 1.5.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                    }
                    Station.Reversed -> {
                        drawCircle(ground, r, c)
                        drawCircle(grey, r - 1.5.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                    }
                    Station.Terminus -> {
                        drawCircle(line, r + 2.dp.toPx(), c)
                        drawCircle(ground, 3.5.dp.toPx(), c)
                    }
                }
            }
            .padding(start = 32.dp, top = 12.dp, bottom = 12.dp),
        content = content,
    )
}

/** A share on a split route: name (and an optional line under it) with its tabular amount. */
@Composable
internal fun ShareStation(
    line: Color,
    name: String,
    amount: String,
    first: Boolean,
    modifier: Modifier = Modifier,
    /** A short role label after the name, e.g. "Guest". */
    badge: String? = null,
    detail: @Composable () -> Unit = {},
) {
    RouteStation(line, Station.Confirmed, first = first, last = false, modifier = modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                    badge?.let { RoleBadge(it) }
                }
                detail()
            }
            Text(amount, style = MaterialTheme.typography.bodyLarge.money())
        }
    }
}

/** The end of a split route: the total its stations add up to. */
@Composable
internal fun TotalStation(line: Color, label: String, amount: String, first: Boolean = false) {
    RouteStation(line, Station.Terminus, first = first, last = true, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(amount, style = MaterialTheme.typography.titleMedium.money())
        }
    }
}

/** A small muted caption under a station's first line. */
@Composable
internal fun StationCaption(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

