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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_open_expense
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
fun CategoryTile(category: ExpenseCategory, modifier: Modifier = Modifier, size: Int = 40) = IconTile(category.icon, modifier, size)

/** A row's symbol (category, payment, group event) in a small rounded square. Decorative: the row's text says it. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Int = 40) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size((size / 2).dp))
    }
}

/** A dated row's first column: short month over the day number ("Oct" / "19"). Min 32dp so the columns line up. */
@Composable
fun DateColumn(timestamp: Long, modifier: Modifier = Modifier) {
    val (month, day) = Formatters.monthAndDay(timestamp)
    Column(modifier.widthIn(min = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(month, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(day, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures))
    }
}

/**
 * Flat expense row: category tile, title and who paid, and what it means for the user. The list draws the dividers.
 * [dated] adds the date column in front (group detail's list). At large font the lent/borrowed figure moves under the text.
 */
@Composable
fun ExpenseItemRow(
    expense: Expense,
    payer: Member?,
    currentUserId: String,
    groupName: String?,
    /** Opens the expense detail (where edit/delete live). */
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    dated: Boolean = false,
) {
    val openLabel = stringResource(Res.string.a11y_open_expense, expense.title)
    val stacked = LocalDensity.current.fontScale >= 1.5f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = openLabel, onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (dated) DateColumn(expense.timestamp)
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
            if (stacked) YourPart(expense, currentUserId, Alignment.Start, Modifier.padding(top = 4.dp))
        }
        if (!stacked) YourPart(expense, currentUserId, Alignment.End)
    }
}

/** What the expense means for the user: "you lent" / "you borrowed" and how much, or "no balance" / "not involved". */
@Composable
private fun YourPart(expense: Expense, currentUserId: String, align: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val userSplit = expense.splits.find { it.memberId == currentUserId }
    val userSplitAmount = userSplit?.amount ?: Money.zero(expense.total.currency)
    val lent = expense.total - userSplitAmount
    val (caption, amount, color) = when {
        expense.paidById == currentUserId && lent.isPositive -> Triple("you lent", lent, OwedGreen)
        expense.paidById == currentUserId -> Triple("no balance", null, MaterialTheme.colorScheme.onSurfaceVariant)
        userSplit != null && userSplit.amount.isPositive -> Triple("you borrowed", userSplit.amount, OwesOrange)
        else -> Triple("not involved", null, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Column(modifier, horizontalAlignment = align) {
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
