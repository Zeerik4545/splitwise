package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExpenseItemRow(
    expense: Expense,
    payer: Member?,
    currentUserId: String,
    groupName: String?,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val categoryEmoji = when (expense.category) {
        ExpenseCategory.FOOD_AND_DRINKS -> "🍔"
        ExpenseCategory.GROCERIES -> "🛒"
        ExpenseCategory.TRANSPORT -> "🚕"
        ExpenseCategory.ENTERTAINMENT -> "🎬"
        ExpenseCategory.RENT_AND_UTILITIES -> "💡"
        ExpenseCategory.SHOPPING -> "🛍️"
        ExpenseCategory.OTHER -> "📄"
    }

    val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
    val dateStr = dateFormat.format(Date(expense.timestamp))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Date badge
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(text = categoryEmoji, fontSize = 20.sp)
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Title and Payer info
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = expense.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))

            val payerName = if (payer?.id == currentUserId) "You" else payer?.name ?: "Someone"
            val subtitle = if (groupName != null) {
                "$payerName paid $${String.format(Locale.US, "%.2f", expense.totalAmount)} • $groupName"
            } else {
                "$payerName paid $${String.format(Locale.US, "%.2f", expense.totalAmount)}"
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // What you lent or borrowed
        val userSplit = expense.splits.find { it.memberId == currentUserId }
        val userSplitAmount = userSplit?.amount ?: 0.0

        Column(
            horizontalAlignment = Alignment.End
        ) {
            if (expense.paidById == currentUserId) {
                // You paid
                val lentAmount = expense.totalAmount - userSplitAmount
                if (lentAmount > 0.01) {
                    Text(
                        text = "you lent",
                        style = MaterialTheme.typography.labelSmall,
                        color = OwedGreen
                    )
                    Text(
                        text = "$" + String.format(Locale.US, "%.2f", lentAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OwedGreen
                    )
                } else {
                    Text(
                        text = "no balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (userSplit != null && userSplit.amount > 0.01) {
                // Someone else paid, you borrowed
                Text(
                    text = "you borrowed",
                    style = MaterialTheme.typography.labelSmall,
                    color = OwesOrange
                )
                Text(
                    text = "$" + String.format(Locale.US, "%.2f", userSplit.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OwesOrange
                )
            } else {
                Text(
                    text = "not involved",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val isAuthorized = expense.paidById == currentUserId || expense.splits.any { it.memberId == currentUserId }
        if (onDelete != null && isAuthorized) {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Expense",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
