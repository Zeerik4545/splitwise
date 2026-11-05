package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_add_expense_group
import com.example.splitwise.resources.a11y_back
import com.example.splitwise.resources.a11y_settle_up_group
import com.example.splitwise.resources.activity_settlement
import com.example.splitwise.resources.balance_settled_up
import com.example.splitwise.resources.balance_you_are_owed
import com.example.splitwise.resources.balance_you_owe
import com.example.splitwise.resources.group_balances
import com.example.splitwise.resources.group_people_count
import com.example.splitwise.resources.group_settings
import com.example.splitwise.resources.group_settle_up
import com.example.splitwise.resources.mg_balance_in_group
import com.example.splitwise.resources.mg_no_expenses
import com.example.splitwise.resources.mg_open_payment
import com.example.splitwise.resources.name_someone
import com.example.splitwise.resources.name_you
import com.example.splitwise.resources.name_you_object
import com.example.splitwise.resources.pay_owes_you
import com.example.splitwise.resources.pay_you_owe
import com.example.splitwise.resources.srow_reversal
import com.example.splitwise.resources.srow_reversed
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwedGreenOnDark
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.smallCurrency
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.activity.activityEvents
import com.example.splitwise.ui.activity.groupEventIcon
import com.example.splitwise.ui.activity.groupSentence
import com.example.splitwise.ui.components.DateColumn
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.components.IconTile
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.PendingLabel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.kyant.backdrop.backdrops.layerBackdrop

/**
 * A group as its metro line: line badge and name on top (the gear opens [onOpenSettings]), the user's balance on one
 * ink signage panel with who it's with, then People / Settle up / Balances capsules, then everything that happened in
 * the group (expenses, payments, group events) as one list, newest first, by month. Add expense is the floating "+".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupDetailScreen(
    groupUi: GroupUiModel,
    expenses: List<Expense>,
    settlements: List<Settlement>,
    debts: List<Debt>,
    currentUserId: String,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    /** The user's one debt here, else null (the composer then lists what there is to settle). */
    onSettleUp: (Debt?) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    onSettlementClick: (Settlement) -> Unit,
    /** Group settings; true = scrolled to its members. */
    onOpenSettings: (atMembers: Boolean) -> Unit,
    onOpenBalances: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = groupUi.group
    val memberMap = groupUi.members.associateBy { it.id }
    val someone = stringResource(Res.string.name_someone)
    val nameOf: (String) -> String = { memberMap[it]?.name ?: someone }
    val yourDebts = debts.filter { currentUserId == it.fromMemberId || currentUserId == it.toMemberId }
    val reversedIds = settlements.mapNotNullTo(HashSet()) { it.reversalOf }
    val months = remember(expenses, settlements, groupUi) {
        groupRecords(expenses, settlements, groupUi).groupBy { Formatters.monthYear(it.timestamp) }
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LineBadge(group.id, group.name, size = 32)
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.a11y_back))
                },
                actions = {
                    GlassIconButton(
                        onClick = { onOpenSettings(false) },
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(Res.string.group_settings),
                    )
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
                top = innerPadding.calculateTopPadding(),
                end = 16.dp,
                // The last item scrolls clear of the floating "+" and the tab pill.
                bottom = innerPadding.calculateBottomPadding() + FabClearance.calculateBottomPadding(),
            ),
        ) {
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    InkPanel(stringResource(Res.string.mg_balance_in_group, group.name)) {
                        PanelBalance(groupUi.userBalance)
                        // Who the balance is with: the user's share of the group's simplified debts.
                        if (yourDebts.isNotEmpty()) Spacer(Modifier.height(8.dp))
                        yourDebts.forEach { debt ->
                            val amount = Formatters.money(debt.amount)
                            if (debt.fromMemberId == currentUserId) {
                                PanelDebtLine(stringResource(Res.string.pay_you_owe, nameOf(debt.toMemberId), amount), OwesOrangeOnDark)
                            } else {
                                PanelDebtLine(stringResource(Res.string.pay_owes_you, nameOf(debt.fromMemberId), amount), OwedGreenOnDark)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val people = groupUi.members.size
                        GlassCapsule(pluralStringResource(Res.plurals.group_people_count, people, Formatters.count(people)), Icons.Outlined.Group, { onOpenSettings(true) })
                        GlassCapsule(
                            label = stringResource(Res.string.group_settle_up),
                            icon = Icons.Outlined.Handshake,
                            onClick = { onSettleUp(yourDebts.singleOrNull()) },
                            description = stringResource(Res.string.a11y_settle_up_group, group.name),
                        )
                        GlassCapsule(stringResource(Res.string.group_balances), Icons.Outlined.Balance, onOpenBalances)
                    }
                }
            }

            if (expenses.isEmpty() && settlements.isEmpty()) {
                item(key = "no_expenses") {
                    Text(
                        text = stringResource(Res.string.mg_no_expenses),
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
                        is GroupRecord.Spent -> ExpenseItemRow(
                            expense = record.expense,
                            payer = memberMap[record.expense.paidById],
                            currentUserId = currentUserId,
                            groupName = null,
                            onClick = { onExpenseClick(record.expense) },
                            dated = true,
                        )
                        is GroupRecord.Paid -> PaymentRow(
                            settlement = record.settlement,
                            currentUserId = currentUserId,
                            nameOf = nameOf,
                            reversed = record.settlement.id in reversedIds,
                            onClick = { onSettlementClick(record.settlement) },
                        )
                        is GroupRecord.Changed -> GroupEventRow(record.event, currentUserId)
                    }
                }
            }
        }
        // Over the list: the floating "+" adds an expense in this group (the Box passes other touches through).
        Box(Modifier.fillMaxSize()) {
            GlassFab(
                backdrop = backdrop,
                label = stringResource(Res.string.a11y_add_expense_group, group.name),
                onClick = onAddExpense,
                modifier = Modifier.align(Alignment.BottomEnd).padding(GlassFabPadding),
            )
        }
    }
}

/** One row of the group's history: an expense, a payment, or something that happened to the group itself. */
private sealed class GroupRecord(val key: String, val timestamp: Long) {
    class Spent(val expense: Expense) : GroupRecord("expense_" + expense.id, expense.timestamp)
    class Paid(val settlement: Settlement) : GroupRecord("payment_" + settlement.id, settlement.timestamp)
    class Changed(val event: ActivityEvent.GroupChanged) : GroupRecord("event_" + event.id, event.timestamp)
}

/** Expenses (by their date), payments and group events, newest first. */
private fun groupRecords(expenses: List<Expense>, settlements: List<Settlement>, groupUi: GroupUiModel): List<GroupRecord> =
    (expenses.map { GroupRecord.Spent(it) } + settlements.map { GroupRecord.Paid(it) } +
        groupUi.activityEvents().filterIsInstance<ActivityEvent.GroupChanged>().map { GroupRecord.Changed(it) })
        .sortedWith(compareByDescending<GroupRecord> { it.timestamp }.thenByDescending { it.key })

/**
 * "Hana paid you €30.00" / "You paid Amina $31.12" with the date and a payment tile, and on the end what it did to the
 * user's balance (+ owed more or owes less, − the other way). A reversed payment is struck through; both halves say so.
 * [place]: where it was paid ("Trip to Tokyo"), for lists that span groups (person detail).
 */
@Composable
internal fun PaymentRow(
    settlement: Settlement,
    currentUserId: String,
    nameOf: (String) -> String,
    reversed: Boolean,
    onClick: () -> Unit,
    place: String? = null,
) {
    val you = stringResource(Res.string.name_you)
    val title = stringResource(
        Res.string.activity_settlement,
        if (settlement.fromMemberId == currentUserId) you else nameOf(settlement.fromMemberId),
        // Object position: "Hana paid you", not "paid You".
        if (settlement.toMemberId == currentUserId) stringResource(Res.string.name_you_object) else nameOf(settlement.toMemberId),
        Formatters.money(settlement.amount),
    )
    val note = when {
        settlement.isReversal -> stringResource(Res.string.srow_reversal)
        reversed -> stringResource(Res.string.srow_reversed)
        else -> null
    }
    val delta = when (currentUserId) {
        settlement.fromMemberId -> settlement.amount
        settlement.toMemberId -> -settlement.amount
        else -> null
    }
    val stacked = LocalDensity.current.fontScale >= 1.5f // large font: the figure moves under the text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Res.string.mg_open_payment, title), onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DateColumn(settlement.timestamp)
        IconTile(Icons.Outlined.Payments)
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TabularFigures),
                color = if (reversed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (reversed) TextDecoration.LineThrough else null,
            )
            listOfNotNull(place, note).joinToString(" • ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PendingLabel(settlement.id) // M8
            if (stacked) BalanceMove(delta, reversed, Modifier.padding(top = 4.dp))
        }
        if (!stacked) BalanceMove(delta, reversed)
    }
}

/** A payment's effect on the user's balance, signed; "not involved" when it isn't theirs. */
@Composable
private fun BalanceMove(delta: Money?, struck: Boolean, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (delta == null) {
        Text("not involved", style = MaterialTheme.typography.labelSmall, color = muted, modifier = modifier)
        return
    }
    Text(
        text = signed(delta),
        // Ltr: a leading +/- would otherwise land after the number in RTL layouts.
        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
        color = when {
            struck -> muted
            delta.isPositive -> OwedGreen
            else -> OwesOrange
        },
        textDecoration = if (struck) TextDecoration.LineThrough else null,
        modifier = modifier,
    )
}

/** Created, joined, left, renamed...: one quiet line with its date and symbol, read as one by TalkBack. */
@Composable
private fun GroupEventRow(event: ActivityEvent.GroupChanged, currentUserId: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DateColumn(event.timestamp)
        // The tile's 40dp slot without the tile: lighter than a record, still lined up with them.
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(groupEventIcon(event.event.type), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Text(
            groupSentence(event.event, event.info, currentUserId),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

private val PanelText = Color.White
private val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink, same as the Overview panel

/** The screen's one ink signage panel (headline figure), 24dp corners as on Record payment. Read as one unit by TalkBack. */
@Composable
internal fun InkPanel(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // Dark theme: lift the panel off the near-ink ground.
    val panel = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) InkSoft else Ink
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panel, MaterialTheme.shapes.extraLarge)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = PanelMuted)
        content()
    }
}

/** One signed figure on the panel with its words ("you are owed" / "you owe" / "settled up"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PanelBalance(net: Money, owedCaption: String? = null, oweCaption: String? = null) {
    FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = smallCurrency(signed(net)),
            // Ltr: a leading +/- would otherwise land after the number in RTL layouts.
            style = MaterialTheme.typography.displaySmall.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = PanelText,
        )
        Text(
            text = when {
                net.isPositive -> owedCaption ?: stringResource(Res.string.balance_you_are_owed)
                net.isNegative -> oweCaption ?: stringResource(Res.string.balance_you_owe)
                else -> stringResource(Res.string.balance_settled_up)
            },
            style = MaterialTheme.typography.titleSmall,
            color = PanelMuted,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
}

@Composable
internal fun PanelNote(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
}

/** "Gus owes you €40.10" on the panel, keyed by an owed / owes dot as in the Overview panel's metrics. */
@Composable
internal fun PanelDebtLine(text: String, dot: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(dot, MaterialTheme.shapes.extraSmall))
        Text(text = text, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TabularFigures), color = PanelText)
    }
}

internal fun signed(money: Money) = if (money.isPositive) "+" + Formatters.money(money) else Formatters.money(money)
