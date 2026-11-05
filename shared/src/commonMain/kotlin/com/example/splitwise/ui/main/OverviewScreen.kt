package com.example.splitwise.ui.main

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import com.example.splitwise.data.settings.preferredCurrency
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.remember
import com.example.splitwise.domain.ledger.balanceRoute
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.ui.components.GroupItemCard
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.illus_empty_overview
import com.example.splitwise.resources.overview_all_settled
import com.example.splitwise.resources.overview_create_group
import com.example.splitwise.resources.overview_empty_body
import com.example.splitwise.resources.overview_empty_title
import com.example.splitwise.resources.overview_next_actions
import com.example.splitwise.resources.overview_no_activity
import com.example.splitwise.resources.overview_no_balances
import com.example.splitwise.resources.overview_recent_activity
import com.example.splitwise.resources.overview_see_all
import com.example.splitwise.resources.overview_your_lines
import com.example.splitwise.resources.route_paid_you
import com.example.splitwise.resources.route_you_paid
import com.example.splitwise.resources.sdetail_someone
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
private const val ROUTE_STOPS = 3

/** Bottom list padding so the last row can scroll clear of the Add expense FAB and the glass tab bar above which it floats. */
internal val FabClearance = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 56.dp + 16.dp + GlassBarReserve + 16.dp)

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
    onGroupClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    topPadding: Dp = 0.dp,
    /** Payments the other person recorded as paying the user, to confirm or reject (SettlementPolicy.toConfirm). */
    paymentChecks: List<com.example.splitwise.data.model.Settlement> = emptyList(),
    onPaymentLooksRight: (com.example.splitwise.data.model.Settlement) -> Unit = {},
    onPaymentNotReceived: (com.example.splitwise.data.model.Settlement) -> Unit = {},
) {
    var rejecting by remember { mutableStateOf<com.example.splitwise.data.model.Settlement?>(null) }
    val recent = uiState.activityEvents().take(RECENT_ACTIVITY_LIMIT) // M7: same event model as the Activity tab
    val isEmpty = uiState.groups.isEmpty() && uiState.friends.isEmpty() && recent.isEmpty()
    // Only the list scrolls under the glass top bar; the offline banner and empty/loading/error states sit below it.
    val listUnderBar = syncState is SyncState.Synced && !syncState.fromCache && !isEmpty
    SyncStateContainer(
        syncState = syncState,
        isEmpty = isEmpty,
        onRetry = onRetry,
        modifier = modifier.padding(top = if (listUnderBar) 0.dp else topPadding),
        empty = {
            EmptyState(
                title = stringResource(Res.string.overview_empty_title),
                body = stringResource(Res.string.overview_empty_body),
                actionLabel = stringResource(Res.string.overview_create_group),
                onAction = onNewGroup,
                illustration = Res.drawable.illus_empty_overview,
            )
        },
    ) {
        val memberMap = uiState.displayMembers.associateBy { it.id }
        fun nameOf(id: String) = memberMap[id]?.name ?: ""
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = FabClearance.calculateTopPadding() + if (listUnderBar) topPadding else 0.dp,
                end = 16.dp,
                bottom = FabClearance.calculateBottomPadding(),
            ),
        ) {
            // One signage panel per currency, side by side: swipe between them, the next one peeking in at the edge.
            // Opens on the user's own currency. Every card stays composed (a user has a handful of currencies at most).
            item(key = "balances") {
                val summaries = uiState.summaries
                val home = summaries.indexOfFirst { it.net.currency == uiState.currentUser?.preferredCurrency }.coerceAtLeast(0)
                val pager = rememberPagerState(initialPage = home) { summaries.size }
                val single = summaries.size == 1
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(end = if (single) 0.dp else 24.dp),
                    pageSpacing = 12.dp,
                    beyondViewportPageCount = summaries.size,
                    verticalAlignment = Alignment.Top,
                    key = { summaries[it].net.currency.code },
                ) { page ->
                    val summary = summaries[page]
                    // One line per strip: the latest stops of the group (or direct items) that moved this balance last.
                    val stops = remember(uiState.allExpenses, uiState.allSettlements, summary.net.currency) {
                        val all = balanceRoute(uiState.allExpenses, uiState.allSettlements, currentUserId, summary.net.currency)
                        val lead = all.lastOrNull()?.groupId
                        all.filter { it.groupId == lead }.takeLast(ROUTE_STOPS)
                    }
                    val leadGroup = stops.lastOrNull()?.groupId
                    BalanceSummaryCard(
                        summary = summary,
                        stops = stops,
                        stopLabel = { stop ->
                            val s = stop.settlement
                            when {
                                s == null -> stop.title.orEmpty()
                                s.fromMemberId == currentUserId -> stringResource(Res.string.route_you_paid, nameOf(s.toMemberId))
                                else -> stringResource(Res.string.route_paid_you, nameOf(s.fromMemberId))
                            }
                        },
                        lineColor = if (leadGroup != null) lineColorFor(leadGroup).fill else MaterialTheme.colorScheme.primary,
                        emptyRouteNote = stringResource(Res.string.overview_no_balances),
                    )
                }
                if (!single) PagerDots(count = summaries.size, current = pager.currentPage, modifier = Modifier.padding(top = 10.dp))
            }

            item { SectionHeader(stringResource(Res.string.overview_next_actions)) }
            // First the payments to check: a wrong record shouldn't wait behind the debts.
            itemsIndexed(paymentChecks, key = { _, it -> "check_" + it.id }) { index, payment ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PaymentCheckRow(
                    settlement = payment,
                    payer = memberMap[payment.fromMemberId],
                    groupName = payment.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name },
                    onLooksRight = { onPaymentLooksRight(payment) },
                    onNotReceived = { rejecting = payment },
                )
            }
            if (paymentChecks.isNotEmpty()) item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            if (uiState.overallDebts.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.overview_all_settled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                itemsIndexed(uiState.overallDebts) { index, debt ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DebtItemRow(
                        debt = debt,
                        fromMember = memberMap[debt.fromMemberId],
                        toMember = memberMap[debt.toMemberId],
                        currentUserId = currentUserId,
                        onSettle = { onSettleDebt(debt) },
                    )
                }
            }

            if (uiState.groups.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.overview_your_lines)) }
                itemsIndexed(uiState.groups, key = { _, g -> "group_" + g.group.id }) { index, groupUi ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                }
            }

            item {
                SectionHeader(stringResource(Res.string.overview_recent_activity)) {
                    if (recent.isNotEmpty()) TextButton(onClick = onSeeAllActivity) { Text(stringResource(Res.string.overview_see_all)) }
                }
            }
            if (recent.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.overview_no_activity),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                itemsIndexed(recent, key = { _, it -> it.id }) { index, item ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    rejecting?.let { payment ->
        NotReceivedDialog(
            settlement = payment,
            payerName = uiState.displayMembers.find { it.id == payment.fromMemberId }?.name ?: stringResource(Res.string.sdetail_someone),
            onDismiss = { rejecting = null },
            onConfirm = {
                onPaymentNotReceived(payment)
                rejecting = null
            },
        )
    }
}

/** Which balance card is showing: one dot per card, the current one solid. Decorative: each card names its currency. */
@Composable
private fun PagerDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { i ->
            val selected = i == current
            Box(
                Modifier
                    .size(width = if (selected) 18.dp else 6.dp, height = 6.dp)
                    .background(if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
    }
}

@Composable
internal fun SectionHeader(title: String, action: @Composable () -> Unit = {}) {
    Row(
        // More space above a section than below it.
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        action()
    }
}
