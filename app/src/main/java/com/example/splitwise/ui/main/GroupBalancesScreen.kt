package com.example.splitwise.ui.main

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_back
import com.example.splitwise.resources.balances_all_settled
import com.example.splitwise.resources.balances_paid
import com.example.splitwise.resources.balances_spending
import com.example.splitwise.resources.balances_spending_in
import com.example.splitwise.resources.balances_spent
import com.example.splitwise.resources.balances_you_paid_spent
import com.example.splitwise.resources.balances_you_settled
import com.example.splitwise.resources.group_balances
import com.example.splitwise.resources.member_balance_owed
import com.example.splitwise.resources.member_balance_owes
import com.example.splitwise.resources.member_name_you
import com.example.splitwise.resources.mg_balance_in_group
import com.example.splitwise.resources.mg_debts_title
import com.example.splitwise.resources.mg_total_spend
import com.example.splitwise.resources.name_someone
import com.example.splitwise.resources.people_settled
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.MemberSpending
import com.example.splitwise.domain.ledger.groupSpending
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.DebtItemRow
import com.example.splitwise.ui.format.Formatters
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * A group's full summary, from group detail's Balances: the user's position first (net, then each person they owe or
 * who owes them, with Settle), then who owes whom across the group, then who spent how much ([groupSpending]), one
 * block per currency. [debts] are the group's simplified debts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupBalancesScreen(
    groupUi: GroupUiModel,
    expenses: List<Expense>,
    settlements: List<Settlement>,
    debts: List<Debt>,
    currentUserId: String,
    onBack: () -> Unit,
    onSettle: (Debt) -> Unit,
) {
    val group = groupUi.group
    val memberMap = groupUi.members.associateBy { it.id }
    val spending = remember(expenses, settlements, groupUi) {
        groupSpending(expenses, settlements, group.currency, groupUi.members.map { it.id })
    }
    val mine: (Debt) -> Boolean = { currentUserId == it.fromMemberId || currentUserId == it.toMemberId }
    val yourDebts = debts.filter(mine)

    val listState = rememberLazyListState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = listState.canScrollBackward,
                title = { Text(stringResource(Res.string.group_balances), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.a11y_back))
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().hazeSource(topBarHaze),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                // The last item scrolls clear of the tab pill.
                bottom = innerPadding.calculateBottomPadding() + LocalBottomGlassPadding.current + 16.dp,
            ),
        ) {
            // You: your net (per currency, never added together) and what you paid and spent.
            item(key = "you") {
                InkPanel(stringResource(Res.string.mg_balance_in_group, group.name)) {
                    spending.forEach { inCurrency ->
                        val you = inCurrency.members.find { it.memberId == currentUserId } ?: return@forEach
                        PanelBalance(you.net)
                        PanelNote(stringResource(Res.string.balances_you_paid_spent, Formatters.money(you.paid), Formatters.money(you.spent)))
                    }
                }
            }
            if (yourDebts.isEmpty()) {
                item(key = "you_settled") { Note(stringResource(Res.string.balances_you_settled), Modifier.padding(top = 16.dp)) }
            }
            itemsIndexed(yourDebts, key = { _, it -> "yours_" + it.fromMemberId + it.toMemberId + it.amount.currency }) { index, debt ->
                if (index > 0) RowDivider()
                DebtItemRow(debt, memberMap[debt.fromMemberId], memberMap[debt.toMemberId], currentUserId, onSettle = { onSettle(debt) })
            }

            // Everyone's debts; yours are settled from the rows above, so here they're shown without a second Settle.
            item(key = "debts_header") { SectionHeader(stringResource(Res.string.mg_debts_title)) }
            if (debts.isEmpty()) item(key = "all_settled") { Note(stringResource(Res.string.balances_all_settled)) }
            itemsIndexed(debts, key = { _, it -> "debt_" + it.fromMemberId + it.toMemberId + it.amount.currency }) { index, debt ->
                if (index > 0) RowDivider()
                DebtItemRow(
                    debt = debt,
                    fromMember = memberMap[debt.fromMemberId],
                    toMember = memberMap[debt.toMemberId],
                    currentUserId = currentUserId,
                    onSettle = if (mine(debt)) null else { { onSettle(debt) } },
                )
            }

            spending.forEach { inCurrency ->
                val code = inCurrency.total.currency.code
                item(key = "spending_$code") {
                    SectionHeader(
                        if (spending.size > 1) stringResource(Res.string.balances_spending_in, code) else stringResource(Res.string.balances_spending),
                    )
                    Note(stringResource(Res.string.mg_total_spend, Formatters.money(inCurrency.total)))
                }
                itemsIndexed(inCurrency.members, key = { _, it -> "spent_${code}_" + it.memberId }) { index, member ->
                    if (index > 0) RowDivider()
                    SpendingRow(member, memberMap[member.memberId], isYou = member.memberId == currentUserId)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * One person's spending: who, what they paid and where they stand ("is owed" / "owes" / "settled"), and on the end
 * what they spent (their share). At large font the figure moves under the text. Read as one by TalkBack.
 */
@Composable
private fun SpendingRow(spending: MemberSpending, member: Member?, isYou: Boolean) {
    val name = member?.name ?: stringResource(Res.string.name_someone)
    val net = spending.net
    val stacked = LocalDensity.current.fontScale >= 1.5f
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Decorative: the name is in the text. Same 40dp slot when there's no one to draw (a former member).
        Box(Modifier.size(40.dp).clearAndSetSemantics {}) {
            member?.let { AvatarBadge(initials = it.initials, colorHex = it.avatarColorHex, size = 40.dp) }
        }
        Column(Modifier.weight(1f)) {
            Text(if (isYou) stringResource(Res.string.member_name_you, name) else name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.balances_paid, Formatters.money(spending.paid)),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TabularFigures),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when {
                    net.isPositive -> stringResource(Res.string.member_balance_owed, Formatters.money(net))
                    net.isNegative -> stringResource(Res.string.member_balance_owes, Formatters.money(-net))
                    else -> stringResource(Res.string.people_settled)
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TabularFigures),
                color = when {
                    net.isPositive -> OwedGreen
                    net.isNegative -> OwesOrange
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (stacked) {
                Spacer(Modifier.size(4.dp))
                Spent(spending, Alignment.Start)
            }
        }
        if (!stacked) Spent(spending, Alignment.End)
    }
}

/** "spent" over the person's share of the expenses. */
@Composable
private fun Spent(spending: MemberSpending, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(stringResource(Res.string.balances_spent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            Formatters.money(spending.spent),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures, textDirection = TextDirection.Ltr),
        )
    }
}
