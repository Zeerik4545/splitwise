package com.example.splitwise.ui.settlement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.metro_pay_route_a11y
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.ui.components.LineBadge

internal val PanelText = Color.White
internal val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink

/**
 * The payment's signage panel, as on Add expense: ink (InkSoft in dark theme), 24dp corners, white text. Its 8dp side
 * padding lets a panel text field's own inset line up with [content] that adds 8dp more. One per screen.
 */
@Composable
internal fun PaymentPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(if (dark) InkSoft else Ink)
            .padding(horizontal = 8.dp, vertical = 16.dp),
        content = content,
    )
}

/** Where the payment belongs, as a glass capsule on the ink: the group's line badge and "In <group>" (or "Direct"). */
@Composable
internal fun ContextChip(groupId: String?, label: String, groupName: String?, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.extraLarge
    Row(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .heightIn(min = 44.dp)
            .padding(start = if (groupId != null) 8.dp else 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groupId?.let { LineBadge(it, groupName.orEmpty(), size = 28) }
        Text(label, style = MaterialTheme.typography.titleSmall, color = PanelText)
    }
}

/** A station on the line: solid = confirmed, ring = waiting to sync. The ring is hollow, so it reads on page and panel alike. */
@Composable
private fun Station(color: Color, filled: Boolean) {
    val m = Modifier.size(16.dp)
    if (filled) Box(m.background(color, CircleShape))
    else Box(m.border(3.dp, color, CircleShape))
}

/**
 * Two stops joined by a short line segment: [from] -> [to] on the group's line. A row mirrors in RTL, so
 * the segment runs the right way round. [struck] greys the line and strikes both stops (a reversed payment).
 * [textColor] / [mutedColor] for the labels: the defaults suit the page, PanelText / PanelMuted the ink panel.
 */
@Composable
internal fun StationPair(
    from: String,
    to: String,
    lineColor: Color,
    modifier: Modifier = Modifier,
    struck: Boolean = false,
    toPending: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    mutedColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val a11y = stringResource(Res.string.metro_pay_route_a11y, from, to)
    val line = if (struck) mutedColor else lineColor
    val label = if (struck) mutedColor else textColor
    val strike = if (struck) TextDecoration.LineThrough else null
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = a11y }) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Station(line, filled = true)
            Box(Modifier.weight(1f).height(4.dp).background(line))
            Station(line, filled = !toPending)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(from, style = MaterialTheme.typography.titleSmall, color = label, textDecoration = strike, modifier = Modifier.weight(1f))
            Text(to, style = MaterialTheme.typography.titleSmall, color = label, textDecoration = strike, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}
