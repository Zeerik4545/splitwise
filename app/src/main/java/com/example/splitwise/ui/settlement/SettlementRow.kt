package com.example.splitwise.ui.settlement

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.ui.sync.PendingLabel
import com.example.splitwise.R
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.ui.format.Formatters

/**
 * One payment in a list (Activity, person detail): "Sarah paid You $25.00", its date, and a
 * "Reversed" / "Reversal" label so both halves of a correction stay visible. Opens the detail.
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
        R.string.activity_settlement, nameOf(settlement.fromMemberId), nameOf(settlement.toMemberId), Formatters.money(settlement.amount),
    )
    val label = when {
        settlement.isReversal -> stringResource(R.string.srow_reversal)
        reversed -> stringResource(R.string.srow_reversed)
        else -> null
    }
    val open = stringResource(R.string.srow_open, listOfNotNull(text, label).joinToString(", "))
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = open }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.activity_settlement_subtitle, Formatters.shortDate(settlement.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PendingLabel(settlement.id) // M8: "Waiting to sync" until the server acknowledges it
            }
            if (label != null) StatusLabel(label)
        }
    }
}

@Composable
internal fun StatusLabel(text: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}
