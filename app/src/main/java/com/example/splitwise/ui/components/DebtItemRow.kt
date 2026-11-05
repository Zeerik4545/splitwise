package com.example.splitwise.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.Icons
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_debt_between
import com.example.splitwise.resources.a11y_settle_debt
import com.example.splitwise.resources.pay_owes_you
import com.example.splitwise.resources.pay_you_owe
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Member
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.format.Formatters

/** One simplified debt; [onSettle] null shows it without a Settle button (when it's offered elsewhere on screen). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtItemRow(
    debt: Debt,
    fromMember: Member?,
    toMember: Member?,
    currentUserId: String,
    onSettle: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val isFromMe = debt.fromMemberId == currentUserId
    val isToMe = debt.toMemberId == currentUserId
    val fromName = if (isFromMe) "You" else fromMember?.name ?: "Someone"
    val toName = if (isToMe) "You" else toMember?.name ?: "Someone"
    // One avatar: the other party (the second was always you). Decorative; the name is in the text.
    val other = if (isFromMe) toMember else fromMember
    val amount = Formatters.money(debt.amount)
    val debtText = when {
        isFromMe -> stringResource(Res.string.pay_you_owe, toName, amount)
        isToMe -> stringResource(Res.string.pay_owes_you, fromName, amount)
        else -> stringResource(Res.string.a11y_debt_between, fromName, toName, amount)
    }
    val settleLabel = stringResource(Res.string.a11y_settle_debt, debtText)
    val stacked = LocalDensity.current.fontScale >= 1.5f // large font: Settle goes under the text, never beside a squeezed amount

    // Flat signage row: the list draws the dividers, no card or shadow.
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically,
    ) {
        other?.let {
            Box(Modifier.clearAndSetSemantics {}) { AvatarBadge(initials = it.initials, colorHex = it.avatarColorHex, size = 40.dp) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = when {
                    isFromMe -> "You owe $toName"
                    isToMe -> "$fromName owes you"
                    else -> "$fromName owes $toName"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures),
                color = when {
                    isToMe -> OwedGreen
                    isFromMe -> OwesOrange
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            if (stacked && onSettle != null) SettleButton(onSettle, settleLabel, Modifier.padding(top = 8.dp))
        }
        if (!stacked && onSettle != null) SettleButton(onSettle, settleLabel)
    }
}

@Composable
private fun SettleButton(onSettle: () -> Unit, label: String, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onSettle,
        modifier = modifier.semantics { contentDescription = label },
        // Default tonal colors: the brand blue on its 15% tint was 4.2:1 (light) / 2.9:1 (dark).
        shape = MaterialTheme.shapes.small,
    ) {
        Text(text = "Settle")
    }
}
