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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.splitwise.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Member
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.format.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtItemRow(
    debt: Debt,
    fromMember: Member?,
    toMember: Member?,
    currentUserId: String,
    onSettle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatars: decorative, the names are in the text next to them.
            Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                fromMember?.let {
                    AvatarBadge(
                        initials = it.initials,
                        colorHex = it.avatarColorHex,
                        size = 36.dp
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward, // mirrors in RTL
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))

                toMember?.let {
                    AvatarBadge(
                        initials = it.initials,
                        colorHex = it.avatarColorHex,
                        size = 36.dp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Debt description
            val isFromMe = debt.fromMemberId == currentUserId
            val isToMe = debt.toMemberId == currentUserId

            val fromName = if (isFromMe) "You" else fromMember?.name ?: "Someone"
            val toName = if (isToMe) "You" else toMember?.name ?: "Someone"

            // FlowRow: at large font sizes Settle moves under the text instead of squeezing the amount.
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
            Column(
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text(
                    text = "$fromName owes $toName",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val statusColor = when {
                    isToMe -> OwedGreen
                    isFromMe -> OwesOrange
                    else -> MaterialTheme.colorScheme.primary
                }
                Text(
                    text = Formatters.money(debt.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }

            val amount = Formatters.money(debt.amount)
            val debtText = when {
                isFromMe -> stringResource(R.string.pay_you_owe, toName, amount)
                isToMe -> stringResource(R.string.pay_owes_you, fromName, amount)
                else -> stringResource(R.string.a11y_debt_between, fromName, toName, amount)
            }
            val settleLabel = stringResource(R.string.a11y_settle_debt, debtText)
            FilledTonalButton(
                onClick = onSettle,
                modifier = Modifier.semantics { contentDescription = settleLabel },
                // Default tonal colors: the brand blue on its 15% tint was 4.2:1 (light) / 2.9:1 (dark).
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(text = "Settle", fontWeight = FontWeight.SemiBold)
            }
            }
        }
    }
}
