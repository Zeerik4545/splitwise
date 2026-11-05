package com.example.splitwise.ui.settlement

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.activity_settlement
import com.example.splitwise.resources.activity_settlement_subtitle
import com.example.splitwise.resources.srow_open
import com.example.splitwise.resources.srow_reversal
import com.example.splitwise.resources.srow_reversed
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.PendingLabel

/**
 * One payment in a list (Activity, person detail): "Sarah paid You $25.00", its date, and a
 * "Reversed" / "Reversal" label so both halves of a correction stay visible. Opens the detail.
 * A flat row that draws its own divider.
 */
@Composable
fun SettlementRow(
    settlement: Settlement,
    reversed: Boolean,
    nameOf: (String) -> String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = stringResource(
        Res.string.activity_settlement, nameOf(settlement.fromMemberId), nameOf(settlement.toMemberId), Formatters.money(settlement.amount),
    )
    val label = when {
        settlement.isReversal -> stringResource(Res.string.srow_reversal)
        reversed -> stringResource(Res.string.srow_reversed)
        else -> null
    }
    val open = stringResource(Res.string.srow_open, listOfNotNull(text, label).joinToString(", "))
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = open }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TabularFigures),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(Res.string.activity_settlement_subtitle, Formatters.shortDate(settlement.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PendingLabel(settlement.id) // M8: "Waiting to sync" until the server acknowledges it
            }
            if (label != null) StatusLabel(label)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun StatusLabel(text: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
