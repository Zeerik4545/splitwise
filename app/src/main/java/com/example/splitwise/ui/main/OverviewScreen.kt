package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.ui.activity.ActivityEventRow
import com.example.splitwise.ui.activity.activityEvents
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.components.BalanceSummaryCard
import com.example.splitwise.ui.components.DebtItemRow

private const val RECENT_ACTIVITY_LIMIT = 5

/** Bottom list padding so the last row can scroll clear of the Add expense FAB. */
internal val FabClearance = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp)

@Composable
fun OverviewScreen(
    uiState: SplitwiseUiState,
    currentUserId: String,
    syncState: SyncState,
    onRetry: () -> Unit,
    onSettleDebt: (com.example.splitwise.data.model.Debt) -> Unit,
    onNewGroup: () -> Unit,
    onExpenseClick: (com.example.splitwise.data.model.Expense) -> Unit,
    onSeeAllActivity: () -> Unit,
    onSettlementClick: (com.example.splitwise.data.model.Settlement) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val recent = uiState.activityEvents().take(RECENT_ACTIVITY_LIMIT) // M7: same event model as the Activity tab
    SyncStateContainer(
        syncState = syncState,
        isEmpty = uiState.groups.isEmpty() && uiState.friends.isEmpty() && recent.isEmpty(),
        onRetry = onRetry,
        modifier = modifier,
        empty = {
            EmptyState(
                title = stringResource(R.string.overview_empty_title),
                body = stringResource(R.string.overview_empty_body),
                actionLabel = stringResource(R.string.overview_create_group),
                onAction = onNewGroup,
            )
        },
    ) {
        val memberMap = uiState.displayMembers.associateBy { it.id }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = FabClearance,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(uiState.summaries, key = { it.net.currency.code }) { BalanceSummaryCard(summary = it) }

            item { SectionHeader(stringResource(R.string.overview_next_actions)) }
            if (uiState.overallDebts.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.overview_all_settled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(uiState.overallDebts) { debt ->
                    DebtItemRow(
                        debt = debt,
                        fromMember = memberMap[debt.fromMemberId],
                        toMember = memberMap[debt.toMemberId],
                        currentUserId = currentUserId,
                        onSettle = { onSettleDebt(debt) },
                    )
                }
            }

            if (recent.isNotEmpty()) {
                item {
                    SectionHeader(stringResource(R.string.overview_recent_activity)) {
                        TextButton(onClick = onSeeAllActivity) { Text(stringResource(R.string.overview_see_all)) }
                    }
                }
                items(recent, key = { it.id }) { item ->
                    ActivityEventRow(
                        event = item,
                        currentUserId = currentUserId,
                        showDate = true,
                        onClick = when (item) {
                            is ActivityEvent.ExpenseAdded -> { { onExpenseClick(item.expense) } }
                            is ActivityEvent.ExpenseEdited -> { { onExpenseClick(item.expense) } }
                            is ActivityEvent.SettlementRecorded -> { { onSettlementClick(item.settlement) } }
                            else -> null
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(title: String, action: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        action()
    }
}
