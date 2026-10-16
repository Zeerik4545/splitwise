package com.example.splitwise.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Member
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.SplitwiseTeal
import java.util.Locale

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
            // Avatars
            fromMember?.let {
                AvatarBadge(
                    initials = it.initials,
                    colorHex = it.avatarColorHex,
                    size = 36.dp
                )
            }

            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "➔", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(6.dp))

            toMember?.let {
                AvatarBadge(
                    initials = it.initials,
                    colorHex = it.avatarColorHex,
                    size = 36.dp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Debt description
            val isFromMe = debt.fromMemberId == currentUserId
            val isToMe = debt.toMemberId == currentUserId

            val fromName = if (isFromMe) "You" else fromMember?.name ?: "Someone"
            val toName = if (isToMe) "You" else toMember?.name ?: "Someone"

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$fromName owes $toName",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val amountFormatted = String.format(Locale.US, "%.2f", debt.amount)
                val statusColor = when {
                    isToMe -> OwedGreen
                    isFromMe -> OwesOrange
                    else -> MaterialTheme.colorScheme.primary
                }
                Text(
                    text = "$$amountFormatted",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledTonalButton(
                onClick = onSettle,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = SplitwiseTeal.copy(alpha = 0.15f),
                    contentColor = SplitwiseTeal
                )
            ) {
                Text(text = "Settle", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
