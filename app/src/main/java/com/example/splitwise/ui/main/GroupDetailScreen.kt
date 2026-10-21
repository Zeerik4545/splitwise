package com.example.splitwise.ui.main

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.semantics.contentDescription
import com.example.splitwise.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.components.DebtItemRow
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.format.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupDetailScreen(
    groupUi: GroupUiModel,
    expenses: List<Expense>,
    debts: List<Debt>,
    memberBalances: Map<String, Money>,
    currentUserId: String,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onSettleUp: (Debt?) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    memberActions: GroupMemberActions,
    modifier: Modifier = Modifier
) {
    val memberMap = groupUi.members.associateBy { it.id }
    var memberDialog by remember { mutableStateOf<MemberDialog?>(null) }
    GroupMemberDialogs(dialog = memberDialog, group = groupUi.group, actions = memberActions, onDismiss = { memberDialog = null })

    val categoryEmoji = when (groupUi.group.category) {
        GroupCategory.TRIP -> "✈️"
        GroupCategory.HOME -> "🏠"
        GroupCategory.COUPLE -> "❤️"
        GroupCategory.OTHER -> "👥"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(categoryEmoji, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics {}) // decorative
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = groupUi.group.name,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Group Banner Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "GROUP BALANCE",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val userBal = groupUi.userBalance
                        val absBal = Formatters.money(if (userBal.isNegative) -userBal else userBal)

                        if (userBal.isPositive) {
                            Text(
                                text = "You are owed $absBal",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = OwedGreen
                            )
                        } else if (userBal.isNegative) {
                            Text(
                                text = "You owe $absBal",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = OwesOrange
                            )
                        } else {
                            Text(
                                text = "You are settled up in this group",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Total group spend: ${Formatters.money(groupUi.totalSpend)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val settleLabel = stringResource(R.string.a11y_settle_up_group, groupUi.group.name)
                        // FlowRow: at large font sizes the buttons stack instead of breaking their labels.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2,
                        ) {
                            Button(
                                onClick = onAddExpense,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Expense")
                            }

                            OutlinedButton(
                                onClick = {
                                    val userDebt = debts.find { it.fromMemberId == currentUserId }
                                        ?: debts.find { it.toMemberId == currentUserId }
                                    onSettleUp(userDebt)
                                },
                                modifier = Modifier.weight(1f).semantics { contentDescription = settleLabel },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Settle Up")
                            }
                        }
                    }
                }
            }

            // Group Debts Section
            if (debts.isNotEmpty()) {
                item {
                    Text(
                        text = "Group Debts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                items(debts) { debt ->
                    DebtItemRow(
                        debt = debt,
                        fromMember = memberMap[debt.fromMemberId],
                        toMember = memberMap[debt.toMemberId],
                        currentUserId = currentUserId,
                        onSettle = { onSettleUp(debt) }
                    )
                }
            }

            groupMemberItems(
                group = groupUi.group,
                members = groupUi.members,
                pendingInvites = groupUi.pendingInvites,
                memberBalances = memberBalances,
                currentUserId = currentUserId,
                actions = memberActions,
                openDialog = { memberDialog = it },
            )


            // Group Expenses
            item {
                Text(
                    text = "Expenses (${expenses.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }

            if (expenses.isEmpty()) {
                item {
                    Text(
                        text = "No expenses recorded in this group yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(expenses, key = { it.id }) { expense ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            ExpenseItemRow(
                                expense = expense,
                                payer = memberMap[expense.paidById],
                                currentUserId = currentUserId,
                                groupName = null,
                                onClick = { onExpenseClick(expense) }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
}
