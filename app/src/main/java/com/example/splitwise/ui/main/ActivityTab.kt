package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.format.Formatters

sealed interface ActivityItem {
    val timestamp: Long
    val id: String

    data class ExpenseEntry(val expense: Expense) : ActivityItem {
        override val timestamp: Long = expense.timestamp
        override val id: String = expense.id
    }

    data class SettlementEntry(val settlement: Settlement) : ActivityItem {
        override val timestamp: Long = settlement.timestamp
        override val id: String = settlement.id
    }
}

/** Expenses and settlements merged, newest first. */
fun activityItems(expenses: List<Expense>, settlements: List<Settlement>): List<ActivityItem> =
    (expenses.map { ActivityItem.ExpenseEntry(it) } + settlements.map { ActivityItem.SettlementEntry(it) })
        .sortedByDescending { it.timestamp }

@Composable
fun ActivityTab(
    expenses: List<Expense>,
    settlements: List<Settlement>,
    members: List<Member>,
    groups: List<Group>,
    currentUserId: String,
    onDeleteExpense: (Expense) -> Unit,
    modifier: Modifier = Modifier
) {
    val memberMap = members.associateBy { it.id }
    val groupMap = groups.associateBy { it.id }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(activityItems(expenses, settlements), key = { it.id }) { item ->
            ActivityItemCard(item, memberMap, groupMap, currentUserId, onDeleteExpense)
        }
    }
}

@Composable
fun ActivityEmptyState(onAddExpense: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        title = stringResource(R.string.activity_empty_title),
        body = stringResource(R.string.activity_empty_body),
        actionLabel = stringResource(R.string.shell_add_expense),
        onAction = onAddExpense,
        modifier = modifier,
    )
}

/** One activity row; shared by the Activity tab and the Overview preview. */
@Composable
fun ActivityItemCard(
    item: ActivityItem,
    memberMap: Map<String, Member>,
    groupMap: Map<String, Group>,
    currentUserId: String,
    onDeleteExpense: (Expense) -> Unit,
) {
    when (item) {
        is ActivityItem.ExpenseEntry -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ExpenseItemRow(
                        expense = item.expense,
                        payer = memberMap[item.expense.paidById],
                        currentUserId = currentUserId,
                        groupName = groupMap[item.expense.groupId]?.name,
                        onDelete = { onDeleteExpense(item.expense) }
                    )
                }
            }
        }
        is ActivityItem.SettlementEntry -> {
            val s = item.settlement
            val you = stringResource(R.string.name_you)
            val someone = stringResource(R.string.name_someone)
            val fromName = if (s.fromMemberId == currentUserId) you else memberMap[s.fromMemberId]?.name ?: someone
            val toName = if (s.toMemberId == currentUserId) you else memberMap[s.toMemberId]?.name ?: someone

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(OwedGreen.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "💳", fontSize = 18.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.activity_settlement, fromName, toName, Formatters.money(s.amount)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.activity_settlement_subtitle, Formatters.shortDate(s.timestamp)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
