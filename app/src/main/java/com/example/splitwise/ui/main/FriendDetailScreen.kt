package com.example.splitwise.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_add_expense_person
import com.example.splitwise.resources.a11y_back
import com.example.splitwise.resources.a11y_settle_up_person
import com.example.splitwise.resources.friend_remove
import com.example.splitwise.resources.friend_remove_body
import com.example.splitwise.resources.friend_remove_title
import com.example.splitwise.resources.group_settle_up
import com.example.splitwise.resources.mg_balance_with
import com.example.splitwise.resources.mg_friend_owes_you
import com.example.splitwise.resources.mg_no_shared_expenses
import com.example.splitwise.resources.mg_settled_with
import com.example.splitwise.resources.mg_shared_groups_title
import com.example.splitwise.resources.mg_you_owe_friend
import com.example.splitwise.resources.name_someone
import com.example.splitwise.resources.pay_in_group
import com.example.splitwise.resources.person_a_group
import com.example.splitwise.resources.person_direct
import com.example.splitwise.resources.person_even
import com.example.splitwise.resources.person_line_owe
import com.example.splitwise.resources.person_line_owed
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.ContextBalance
import com.example.splitwise.domain.ledger.PersonBalance
import com.example.splitwise.theme.OwedGreenOnDark
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.format.Formatters
import com.kyant.backdrop.backdrops.layerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * A person: where you stand with them across every group and direct ([balances], one ink panel with a line per
 * context), Settle up (everywhere), the groups you share with what's open in each, then everything you two share
 * (expenses in any group or direct, payments between you) as one list, newest first, by month, as on group detail.
 * Add expense with them is the floating "+". [onGroupClick] opens a shared group; its rows are plain when it's null.
 * [onRemoveFriend] (after a confirm) unfriends them; no Remove action when it's null (not a friend).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendDetailScreen(
    friend: Member,
    balances: List<PersonBalance>,
    sharedExpenses: List<Expense>,
    sharedSettlements: List<Settlement>,
    currentUserId: String,
    allMembers: List<Member>,
    allGroups: List<Group>,
    onBack: () -> Unit,
    onAddExpenseWithFriend: () -> Unit,
    /** Settles every open context with them (one context: that debt's Record payment). Shown only when one is open. */
    onSettleUp: () -> Unit,
    onExpenseClick: (Expense) -> Unit,
    modifier: Modifier = Modifier,
    onSettlementClick: (Settlement) -> Unit = {},
    onGroupClick: ((String) -> Unit)? = null,
    onRemoveFriend: (() -> Unit)? = null,
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    if (confirmRemove && onRemoveFriend != null) {
        ConfirmDialog(
            title = stringResource(Res.string.friend_remove_title, friend.name),
            body = stringResource(Res.string.friend_remove_body, friend.name),
            confirmLabel = stringResource(Res.string.friend_remove),
            onDismiss = { confirmRemove = false },
            onConfirm = {
                confirmRemove = false
                onRemoveFriend()
            },
        )
    }
    val memberMap = allMembers.associateBy { it.id }
    val groupMap = allGroups.associateBy { it.id }
    val sharedGroups = allGroups.filter { friend.id in it.memberIds }
    val contexts = balances.flatMap { it.contexts }
    val someone = stringResource(Res.string.name_someone)
    val nameOf: (String) -> String = { memberMap[it]?.name ?: someone }
    val reversedIds = sharedSettlements.mapNotNullTo(HashSet()) { it.reversalOf }
    val months = remember(sharedExpenses, sharedSettlements) {
        (sharedExpenses.map { PersonRecord.Spent(it) } + sharedSettlements.map { PersonRecord.Paid(it) })
            .sortedWith(compareByDescending<PersonRecord> { it.timestamp }.thenByDescending { it.key })
            .groupBy { Formatters.monthYear(it.timestamp) }
    }

    val listState = rememberLazyListState()
    val topBarHaze = remember { HazeState() }
    val backdrop = rememberGlassBackdrop() // the list, for the floating "+"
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
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.a11y_back))
                },
                actions = {
                    if (onRemoveFriend != null) {
                        GlassIconButton(onClick = { confirmRemove = true }, icon = Icons.Outlined.PersonRemove, contentDescription = stringResource(Res.string.friend_remove))
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .hazeSource(topBarHaze)
                .layerBackdrop(backdrop),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                // The last item scrolls clear of the floating "+" and the tab pill.
                bottom = innerPadding.calculateBottomPadding() + FabClearance.calculateBottomPadding(),
            ),
        ) {
            item(key = "balance") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // One figure per currency (never netted against each other), then where each part of it is.
                    InkPanel(stringResource(Res.string.mg_balance_with, friend.name)) {
                        if (balances.isEmpty()) PanelNote(stringResource(Res.string.mg_settled_with, friend.name))
                        balances.forEach { balance ->
                            if (balance.net.isZero) {
                                PanelNote(stringResource(Res.string.person_even, balance.net.currency.code))
                            } else {
                                PanelBalance(
                                    net = balance.net,
                                    owedCaption = stringResource(Res.string.mg_friend_owes_you, friend.name),
                                    oweCaption = stringResource(Res.string.mg_you_owe_friend, friend.name),
                                )
                            }
                        }
                        if (contexts.isNotEmpty()) Spacer(Modifier.height(8.dp))
                        contexts.forEach { context ->
                            val place = placeOf(context.groupId) { groupMap[it]?.name }
                            val amount = Formatters.money(if (context.amount.isNegative) -context.amount else context.amount)
                            if (context.amount.isPositive) {
                                PanelDebtLine(stringResource(Res.string.person_line_owed, place, friend.name, amount), OwedGreenOnDark)
                            } else {
                                PanelDebtLine(stringResource(Res.string.person_line_owe, place, friend.name, amount), OwesOrangeOnDark)
                            }
                        }
                    }
                    if (contexts.isNotEmpty()) {
                        GlassCapsule(
                            label = stringResource(Res.string.group_settle_up),
                            icon = Icons.Outlined.Handshake,
                            onClick = onSettleUp,
                            description = stringResource(Res.string.a11y_settle_up_person, friend.name),
                        )
                    }
                }
            }

            if (sharedGroups.isNotEmpty()) {
                item(key = "groups_header") { SectionHeader(stringResource(Res.string.mg_shared_groups_title)) }
                itemsIndexed(sharedGroups, key = { _, it -> "group_" + it.id }) { index, group ->
                    if (index > 0) RowDivider()
                    SharedGroupRow(group, contexts.filter { it.groupId == group.id }, onGroupClick)
                }
            }

            if (months.isEmpty()) {
                item(key = "no_history") {
                    Text(
                        text = stringResource(Res.string.mg_no_shared_expenses, friend.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }

            months.forEach { (month, records) ->
                item(key = "month_$month") { SectionHeader(month) }
                itemsIndexed(records, key = { _, it -> it.key }) { index, record ->
                    if (index > 0) RowDivider()
                    when (record) {
                        // Where: the group's name on the row (none = direct).
                        is PersonRecord.Spent -> ExpenseItemRow(
                            expense = record.expense,
                            payer = memberMap[record.expense.paidById],
                            currentUserId = currentUserId,
                            groupName = record.expense.groupId?.let { groupMap[it]?.name },
                            onClick = { onExpenseClick(record.expense) },
                            dated = true,
                        )
                        is PersonRecord.Paid -> PaymentRow(
                            settlement = record.settlement,
                            currentUserId = currentUserId,
                            nameOf = nameOf,
                            reversed = record.settlement.id in reversedIds,
                            onClick = { onSettlementClick(record.settlement) },
                            place = record.settlement.groupId?.let { groupMap[it]?.name },
                        )
                    }
                }
            }
        }
        // Over the list: the floating "+" adds an expense with this person (the Box passes other touches through).
        // None for a deleted account: nobody can split with it again (docs/PLAN.md M9).
        if (!friend.deleted) Box(Modifier.fillMaxSize()) {
            GlassFab(
                backdrop = backdrop,
                label = stringResource(Res.string.a11y_add_expense_person, friend.name),
                onClick = onAddExpenseWithFriend,
                modifier = Modifier.align(Alignment.BottomEnd).padding(GlassFabPadding),
            )
        }
    }
}

/** One row of what two people share: an expense (any group or direct) or a payment between them. */
private sealed class PersonRecord(val key: String, val timestamp: Long) {
    class Spent(val expense: Expense) : PersonRecord("expense_" + expense.id, expense.timestamp)
    class Paid(val settlement: Settlement) : PersonRecord("payment_" + settlement.id, settlement.timestamp)
}

/** A group you share: line badge, name, and what's open between you two there ("owes you $10.00" / "settled up"). */
@Composable
private fun SharedGroupRow(group: Group, contexts: List<ContextBalance>, onClick: ((String) -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable { onClick(group.id) } else Modifier.semantics(mergeDescendants = true) {})
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(group.id, group.name, size = 32)
        Text(
            group.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        BalanceLabels(contexts.map { it.amount })
    }
}

/** Where a balance or payment is: "In Trip to Tokyo", or "Direct" outside groups. */
@Composable
internal fun placeOf(groupId: String?, groupNameOf: (String) -> String?): String =
    if (groupId == null) stringResource(Res.string.person_direct)
    else stringResource(Res.string.pay_in_group, groupNameOf(groupId) ?: stringResource(Res.string.person_a_group))

/** [placeOf] outside composition. */
internal suspend fun loadPlaceOf(groupId: String?, groupNameOf: (String) -> String?): String =
    if (groupId == null) getString(Res.string.person_direct)
    else getString(Res.string.pay_in_group, groupNameOf(groupId) ?: getString(Res.string.person_a_group))
