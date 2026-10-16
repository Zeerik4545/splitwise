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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.ui.components.ExpenseItemRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface ActivityItem {
    val timestamp: Long

    data class ExpenseEntry(val expense: Expense) : ActivityItem {
        override val timestamp: Long = expense.timestamp
    }

    data class SettlementEntry(val settlement: Settlement) : ActivityItem {
        override val timestamp: Long = settlement.timestamp
    }
}

@Composable
fun ActivityTab(
    expenses: List<Expense>,
    settlements: List<Settlement>,
    members: List<Member>,
    groups: List<Group>,
    currentUserId: String,
    onDeleteExpense: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val memberMap = members.associateBy { it.id }
    val groupMap = groups.associateBy { it.id }

    val activityItems: List<ActivityItem> = (
        expenses.map { ActivityItem.ExpenseEntry(it) } +
        settlements.map { ActivityItem.SettlementEntry(it) }
    ).sortedByDescending { it.timestamp }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Recent Activity",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (activityItems.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No activity yet. Add an expense or settle up!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(activityItems, key = {
                when (it) {
                    is ActivityItem.ExpenseEntry -> it.expense.id
                    is ActivityItem.SettlementEntry -> it.settlement.id
                }
            }) { item ->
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
                                    onDelete = { onDeleteExpense(item.expense.id) }
                                )
                            }
                        }
                    }
                    is ActivityItem.SettlementEntry -> {
                        val s = item.settlement
                        val fromName = if (s.fromMemberId == currentUserId) "You" else memberMap[s.fromMemberId]?.name ?: "Someone"
                        val toName = if (s.toMemberId == currentUserId) "You" else memberMap[s.toMemberId]?.name ?: "Someone"
                        val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
                        val dateStr = dateFormat.format(Date(s.timestamp))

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
                                        text = "$fromName paid $toName $$" + String.format(Locale.US, "%.2f", s.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Payment settled • $dateStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(64.dp))
        }
    }
}
