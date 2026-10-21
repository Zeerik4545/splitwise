package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.format.Formatters

/** A group as a metro line: its line badge, name, and the user's position on it. */
@Composable
fun GroupItemCard(
    groupUi: GroupUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val group = groupUi.group
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(group.id, group.name)
        Column(Modifier.weight(1f)) {
            Text(group.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${groupUi.members.size} members • Total spent ${Formatters.money(groupUi.totalSpend)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val bal = groupUi.userBalance
        Column(horizontalAlignment = Alignment.End) {
            val (caption, amount, color) = when {
                bal.isPositive -> Triple("you are owed", Formatters.money(bal), OwedGreen)
                bal.isNegative -> Triple("you owe", Formatters.money(-bal), OwesOrange)
                else -> Triple("settled", null, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (amount != null) {
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
                    color = color,
                )
            }
            Text(caption, style = MaterialTheme.typography.labelSmall, color = if (amount != null) color else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The group's line marker: its initial on the line colour, like a metro line code. Decorative (the name sits beside it). */
@Composable
fun LineBadge(groupId: String, name: String, modifier: Modifier = Modifier, size: Int = 40) {
    val line = lineColorFor(groupId)
    Box(
        modifier = modifier
            .size(size.dp)
            .background(line.fill, MaterialTheme.shapes.small)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        Text(
            text = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•",
            style = MaterialTheme.typography.titleMedium,
            // Sized to the fixed badge, so it must not grow with the system font scale.
            fontSize = with(density) { (size * 0.45f).dp.toSp() },
            lineHeight = with(density) { (size * 0.55f).dp.toSp() },
            color = line.onFill,
        )
    }
}
