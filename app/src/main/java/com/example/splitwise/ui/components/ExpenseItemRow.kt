package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.PendingLabel

@Composable
fun ExpenseItemRow(
    expense: Expense,
    payer: Member?,
    currentUserId: String,
    groupName: String?,
    /** Opens the expense detail (where edit/delete live). */
    onClick: (() -> Unit)? = null,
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

    val openLabel = stringResource(R.string.a11y_open_expense, expense.title)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = openLabel, onClick = onClick) else Modifier)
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
            Text(text = categoryEmoji, fontSize = 20.sp, modifier = Modifier.clearAndSetSemantics {}) // decorative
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
                "$payerName paid ${Formatters.money(expense.total)} • $groupName"
            } else {
                "$payerName paid ${Formatters.money(expense.total)}"
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PendingLabel(expense.id) // M8
        }

        Spacer(modifier = Modifier.width(8.dp))

        // What you lent or borrowed
        val userSplit = expense.splits.find { it.memberId == currentUserId }
        val userSplitAmount = userSplit?.amount ?: Money.zero(expense.total.currency)

        Column(
            horizontalAlignment = Alignment.End
        ) {
            if (expense.paidById == currentUserId) {
                // You paid
                val lentAmount = expense.total - userSplitAmount
                if (lentAmount.isPositive) {
                    Text(
                        text = "you lent",
                        style = MaterialTheme.typography.labelSmall,
                        color = OwedGreen
                    )
                    Text(
                        text = Formatters.money(lentAmount),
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
            } else if (userSplit != null && userSplit.amount.isPositive) {
                // Someone else paid, you borrowed
                Text(
                    text = "you borrowed",
                    style = MaterialTheme.typography.labelSmall,
                    color = OwesOrange
                )
                Text(
                    text = Formatters.money(userSplit.amount),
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
    }
}
