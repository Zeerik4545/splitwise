package com.example.splitwise.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.settlement.SettlementRow

/** [onGroupClick] opens a shared group; its rows are plain labels when it's null. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FriendDetailScreen(
    friend: Member,
    balancesWithUser: List<Money>,
    sharedExpenses: List<Expense>,
    sharedSettlements: List<Settlement>,
    currentUserId: String,
    allMembers: List<Member>,
    allGroups: List<Group>,
    onBack: () -> Unit,
    onAddExpenseWithFriend: () -> Unit,
    onSettleUp: (Debt) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    modifier: Modifier = Modifier,
    onSettlementClick: (Settlement) -> Unit = {},
    onGroupClick: ((String) -> Unit)? = null,
) {
    val memberMap = allMembers.associateBy { it.id }
    val groupMap = allGroups.associateBy { it.id }
    val sharedGroups = allGroups.filter { friend.id in it.memberIds }

    val listState = rememberLazyListState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = listState.canScrollBackward,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarBadge(initials = friend.initials, colorHex = friend.avatarColorHex, size = 36.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = friend.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                modifier = Modifier.semantics { heading() }
                            )
                            if (friend.email.isNotBlank()) {
                                Text(
                                    text = friend.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .hazeSource(topBarHaze),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 40.dp + LocalBottomGlassPadding.current,
            ),
        ) {
            item(key = "balance") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // One panel; one line per currency, never netted against each other.
                    InkPanel(stringResource(R.string.mg_balance_with, friend.name)) {
                        if (balancesWithUser.isEmpty()) {
                            PanelNote(stringResource(R.string.mg_settled_with, friend.name))
                        }
                        balancesWithUser.forEach { balance ->
                            PanelBalance(
                                net = balance,
                                owedCaption = stringResource(R.string.mg_friend_owes_you, friend.name),
                                oweCaption = stringResource(R.string.mg_you_owe_friend, friend.name),
                            )
                        }
                    }

                    val settleLabel = stringResource(R.string.a11y_settle_up_person, friend.name)
                    // FlowRow: at large font sizes the buttons stack instead of breaking their labels.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2,
                    ) {
                        Button(onClick = onAddExpenseWithFriend, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add expense")
                        }
                        val firstBalance = balancesWithUser.firstOrNull()
                        if (firstBalance != null) {
                            OutlinedButton(
                                onClick = {
                                    val debt = if (firstBalance.isPositive) {
                                        Debt(fromMemberId = friend.id, toMemberId = currentUserId, amount = firstBalance)
                                    } else {
                                        Debt(fromMemberId = currentUserId, toMemberId = friend.id, amount = -firstBalance)
                                    }
                                    onSettleUp(debt)
                                },
                                modifier = Modifier.weight(1f).semantics { contentDescription = settleLabel },
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                            ) {
                                Text("Settle up")
                            }
                        }
                    }
                }
            }

            if (sharedGroups.isNotEmpty()) {
                item(key = "groups_header") { SectionHeader(stringResource(R.string.mg_shared_groups_title)) }
                itemsIndexed(sharedGroups, key = { _, it -> "group_" + it.id }) { index, group ->
                    if (index > 0) RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (onGroupClick != null) Modifier.clickable { onGroupClick(group.id) } else Modifier)
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LineBadge(group.id, group.name, size = 32)
                        Text(group.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                }
            }

            item(key = "expenses_header") { SectionHeader(stringResource(R.string.mg_shared_expenses_title, sharedExpenses.size)) }
            if (sharedExpenses.isEmpty()) {
                item(key = "no_expenses") {
                    Text(
                        text = stringResource(R.string.mg_no_shared_expenses, friend.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                itemsIndexed(sharedExpenses, key = { _, it -> it.id }) { index, expense ->
                    if (index > 0) RowDivider()
                    ExpenseItemRow(
                        expense = expense,
                        payer = memberMap[expense.paidById],
                        currentUserId = currentUserId,
                        groupName = expense.groupId?.let { groupMap[it] }?.name,
                        onClick = { onExpenseClick(expense) }
                    )
                }
            }

            if (sharedSettlements.isNotEmpty()) {
                item(key = "payments_header") { SectionHeader(stringResource(R.string.mg_payment_history_title)) }
                // M6: labelled rows that open the settlement detail.
                val reversedIds = sharedSettlements.mapNotNull { it.reversalOf }.toSet()
                // SettlementRow draws its own divider.
                itemsIndexed(sharedSettlements, key = { _, it -> it.id }) { _, s ->
                    SettlementRow(
                        settlement = s,
                        reversed = s.id in reversedIds,
                        nameOf = { id -> if (id == currentUserId) "You" else memberMap[id]?.name ?: "Someone" },
                        onClick = { onSettlementClick(s) },
                    )
                }
            }
        }
    }
}
