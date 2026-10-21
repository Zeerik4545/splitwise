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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.PendingLabel

/** The category's Material symbol (emoji are not an icon system). Custom names get one picked from their words. */
val ExpenseCategory.icon: ImageVector
    get() = when (this) {
        ExpenseCategory.FOOD_AND_DRINKS -> Icons.Outlined.Restaurant
        ExpenseCategory.GROCERIES -> Icons.Outlined.ShoppingCart
        ExpenseCategory.TRANSPORT -> Icons.Outlined.DirectionsCar
        ExpenseCategory.ENTERTAINMENT -> Icons.Outlined.Movie
        ExpenseCategory.RENT_AND_UTILITIES -> Icons.Outlined.Home
        ExpenseCategory.SHOPPING -> Icons.Outlined.ShoppingBag
        ExpenseCategory.OTHER -> Icons.AutoMirrored.Outlined.ReceiptLong
        else -> iconForCustomCategory(value)
    }

/** The category symbol in a small rounded square. Decorative: the row's text carries the meaning. */
@Composable
fun CategoryTile(category: ExpenseCategory, modifier: Modifier = Modifier, size: Int = 40) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size((size / 2).dp))
    }
}

/** Flat expense row: category tile, title and who paid, and what it means for the user. The list draws the dividers. */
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
    val openLabel = stringResource(R.string.a11y_open_expense, expense.title)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = openLabel, onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(expense.category)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = expense.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            val payerName = if (payer?.id == currentUserId) "You" else payer?.name ?: "Someone"
            val subtitle = if (groupName != null) {
                "$payerName paid ${Formatters.money(expense.total)} • $groupName"
            } else {
                "$payerName paid ${Formatters.money(expense.total)}"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TabularFigures),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PendingLabel(expense.id) // M8
        }

        // What you lent or borrowed
        val userSplit = expense.splits.find { it.memberId == currentUserId }
        val userSplitAmount = userSplit?.amount ?: Money.zero(expense.total.currency)
        val lent = expense.total - userSplitAmount
        val (caption, amount, color) = when {
            expense.paidById == currentUserId && lent.isPositive -> Triple("you lent", lent, OwedGreen)
            expense.paidById == currentUserId -> Triple("no balance", null, MaterialTheme.colorScheme.onSurfaceVariant)
            userSplit != null && userSplit.amount.isPositive -> Triple("you borrowed", userSplit.amount, OwesOrange)
            else -> Triple("not involved", null, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = caption, style = MaterialTheme.typography.labelSmall, color = color)
            if (amount != null) {
                Text(
                    text = Formatters.money(amount),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures, textDirection = TextDirection.Ltr),
                    color = color,
                )
            }
        }
    }
}
