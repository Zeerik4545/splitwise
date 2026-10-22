package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.heightIn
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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.RouteStop
import com.example.splitwise.domain.ledger.balanceRoute
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.theme.smallCurrency
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.activity.ActivityEventRow
import com.example.splitwise.ui.activity.activityEvents
import com.example.splitwise.ui.components.DebtItemRow
import com.example.splitwise.ui.components.ExpenseItemRow
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.LocalPendingIds
import com.example.splitwise.ui.sync.PendingLabel

/**
 * A group as its metro line: line badge and name on top, the user's balance on one ink signage panel,
 * then the balance route (one station per expense or payment that moved it, oldest first, terminus = now).
 * [settlements] are this group's payments; [onSettlementClick] opens one (payment stations are inert without it).
 */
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
    modifier: Modifier = Modifier,
    settlements: List<Settlement> = emptyList(),
    onSettlementClick: ((Settlement) -> Unit)? = null,
) {
    val group = groupUi.group
    val memberMap = groupUi.members.associateBy { it.id }
    var memberDialog by remember { mutableStateOf<MemberDialog?>(null) }
    GroupMemberDialogs(dialog = memberDialog, group = group, actions = memberActions, onDismiss = { memberDialog = null })

    val stops = remember(expenses, settlements, currentUserId, group.currency) {
        balanceRoute(expenses, settlements, currentUserId, group.currency)
    }
    val onRoute = stops.mapTo(HashSet()) { it.id }
    val otherExpenses = expenses.filter { it.id !in onRoute }
    val expenseById = expenses.associateBy { it.id }
    val reversedIds = settlements.mapNotNull { it.reversalOf }.toSet()
    val line = lineColorFor(group.id).fill
    val groupActivity = remember(groupUi) { groupUi.activityEvents().take(GROUP_ACTIVITY_LIMIT) }

    val listState = rememberLazyListState()
    val topBarHaze = remember { HazeState() }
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
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                },
                actions = { GroupActionsMenu(group, isOwner = group.createdBy == currentUserId, openDialog = { memberDialog = it }) },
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
                top = innerPadding.calculateTopPadding(),
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 40.dp + LocalBottomGlassPadding.current,
            ),
        ) {
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.mg_member_count, groupUi.members.size, groupUi.members.size) +
                            " · " + stringResource(R.string.mg_total_spend, Formatters.money(groupUi.totalSpend)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    InkPanel(stringResource(R.string.mg_balance_in_group, group.name)) {
                        PanelBalance(groupUi.userBalance)
                    }
                    val settleLabel = stringResource(R.string.a11y_settle_up_group, group.name)
                    // FlowRow: at large font sizes the buttons stack instead of breaking their labels.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2,
                    ) {
                        Button(onClick = onAddExpense, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add expense")
                        }
                        OutlinedButton(
                            onClick = {
                                val userDebt = debts.find { it.fromMemberId == currentUserId }
                                    ?: debts.find { it.toMemberId == currentUserId }
                                onSettleUp(userDebt)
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

            if (stops.isNotEmpty()) {
                item(key = "route_header") { SectionHeader(stringResource(R.string.mg_route_title)) }
                itemsIndexed(stops, key = { _, it -> "stop_" + it.id }) { index, stop ->
                    val s = stop.settlement
                    val expense = expenseById[stop.id]
                    RouteStation(
                        stop = stop,
                        first = index == 0,
                        line = line,
                        title = when {
                            s == null -> stop.title.orEmpty()
                            s.fromMemberId == currentUserId -> stringResource(R.string.route_you_paid, memberMap[s.toMemberId]?.name.orEmpty())
                            else -> stringResource(R.string.route_paid_you, memberMap[s.fromMemberId]?.name.orEmpty())
                        },
                        note = when {
                            s == null -> null
                            s.isReversal -> stringResource(R.string.srow_reversal)
                            s.id in reversedIds -> stringResource(R.string.srow_reversed)
                            else -> null
                        },
                        struck = s != null && s.id in reversedIds,
                        onClick = when {
                            expense != null -> { { onExpenseClick(expense) } }
                            s != null && onSettlementClick != null -> { { onSettlementClick(s) } }
                            else -> null
                        },
                        isExpense = expense != null,
                    )
                }
                item(key = "route_terminus") { RouteTerminus(groupUi.userBalance, line) }
            }

            // Group Debts Section
            if (debts.isNotEmpty()) {
                item(key = "debts_header") { SectionHeader(stringResource(R.string.mg_debts_title)) }
                itemsIndexed(debts) { index, debt ->
                    if (index > 0) RowDivider()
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
                group = group,
                members = groupUi.members,
                pendingInvites = groupUi.pendingInvites,
                memberBalances = memberBalances,
                currentUserId = currentUserId,
                actions = memberActions,
                openDialog = { memberDialog = it },
            )

            // The group's own history: who created it, joined, left, was added or removed; the latest few.
            if (groupActivity.isNotEmpty()) {
                item(key = "activity_header") { SectionHeader(stringResource(R.string.group_activity_title)) }
                itemsIndexed(groupActivity, key = { _, it -> "activity_" + it.id }) { index, event ->
                    if (index > 0) RowDivider()
                    ActivityEventRow(event = event, currentUserId = currentUserId, showDate = true)
                }
            }

            // Expenses that didn't move the user's balance (not part of their route) stay listed and reachable.
            if (expenses.isEmpty()) {
                item(key = "no_expenses") {
                    Text(
                        text = stringResource(R.string.mg_no_expenses),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else if (otherExpenses.isNotEmpty()) {
                item(key = "other_header") { SectionHeader(stringResource(R.string.mg_other_expenses_title)) }
                itemsIndexed(otherExpenses, key = { _, it -> it.id }) { index, expense ->
                    if (index > 0) RowDivider()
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
}

private const val GROUP_ACTIVITY_LIMIT = 5

private val PanelText = Color.White
private val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink, same as the Overview panel

/** The screen's one ink signage panel (headline figure). Read as one unit by TalkBack. */
@Composable
internal fun InkPanel(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // Dark theme: lift the panel off the near-ink ground.
    val panel = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) InkSoft else Ink
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panel, MaterialTheme.shapes.large)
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
                net.isPositive -> owedCaption ?: stringResource(R.string.balance_you_are_owed)
                net.isNegative -> oweCaption ?: stringResource(R.string.balance_you_owe)
                else -> stringResource(R.string.balance_settled_up)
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

internal fun signed(money: Money) = if (money.isPositive) "+" + Formatters.money(money) else Formatters.money(money)

private val RouteGutter = 32.dp
private val TrackX = 12.dp

/**
 * Draws one segment of the vertical route in the start gutter: the 4dp track through the row and the
 * station ring at [stationY]. Mirrors in RTL. [first] starts the track at the station; [last] ends it there.
 */
private fun Modifier.routeTrack(
    line: Color,
    surface: Color,
    muted: Color,
    stationY: Dp,
    first: Boolean,
    last: Boolean,
    style: StationStyle,
): Modifier = drawBehind {
    val rtl = layoutDirection == LayoutDirection.Rtl
    val x = if (rtl) size.width - TrackX.toPx() else TrackX.toPx()
    val y = stationY.toPx()
    val track = 4.dp.toPx()
    drawLine(line, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), strokeWidth = track)
    when (style) {
        StationStyle.Confirmed -> drawCircle(line, radius = 7.dp.toPx(), center = Offset(x, y))
        StationStyle.Pending -> {
            drawCircle(surface, radius = 7.dp.toPx(), center = Offset(x, y))
            drawCircle(line, radius = 6.dp.toPx(), center = Offset(x, y), style = Stroke(2.5.dp.toPx()))
        }
        StationStyle.Reversed -> {
            drawCircle(surface, radius = 7.dp.toPx(), center = Offset(x, y))
            drawCircle(muted, radius = 6.dp.toPx(), center = Offset(x, y), style = Stroke(2.5.dp.toPx()))
        }
        StationStyle.Terminus -> {
            drawCircle(line, radius = 11.dp.toPx(), center = Offset(x, y))
            drawCircle(surface, radius = 5.dp.toPx(), center = Offset(x, y))
        }
    }
}

private enum class StationStyle { Confirmed, Pending, Reversed, Terminus }

/** Station y: the middle of the title's first line, so it follows the font scale. */
@Composable
private fun stationY(style: TextStyle, top: Dp): Dp = with(LocalDensity.current) { top + style.lineHeight.toDp() / 2 }

@Composable
private fun RouteStation(
    stop: RouteStop,
    first: Boolean,
    line: Color,
    title: String,
    note: String?,
    struck: Boolean,
    onClick: (() -> Unit)?,
    isExpense: Boolean,
) {
    val pending = stop.id in LocalPendingIds.current
    val waiting = stringResource(R.string.m8_waiting_to_sync)
    val titleStyle = MaterialTheme.typography.bodyLarge
    val clickLabel = if (isExpense) stringResource(R.string.a11y_open_expense, title) else stringResource(R.string.mg_open_payment, title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .routeTrack(
                line = line,
                surface = MaterialTheme.colorScheme.surface,
                muted = MaterialTheme.colorScheme.outline,
                stationY = stationY(titleStyle, 12.dp),
                first = first,
                last = false,
                style = when {
                    struck -> StationStyle.Reversed
                    pending -> StationStyle.Pending
                    else -> StationStyle.Confirmed
                },
            )
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { if (pending) stateDescription = waiting }
            .padding(start = RouteGutter, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
                color = if (struck) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = listOfNotNull(Formatters.shortDate(stop.timestamp), note).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PendingLabel(stop.id)
        }
        Text(
            text = signed(stop.delta),
            style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = when {
                struck -> MaterialTheme.colorScheme.onSurfaceVariant
                stop.delta.isPositive -> OwedGreen
                else -> OwesOrange
            },
            textDecoration = if (struck) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun RouteTerminus(balance: Money, line: Color) {
    val titleStyle = MaterialTheme.typography.titleMedium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .routeTrack(
                line = line,
                surface = MaterialTheme.colorScheme.surface,
                muted = MaterialTheme.colorScheme.outline,
                stationY = stationY(titleStyle, 12.dp),
                first = false,
                last = true,
                style = StationStyle.Terminus,
            )
            .semantics(mergeDescendants = true) {}
            .padding(start = RouteGutter, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.mg_route_now), style = titleStyle, modifier = Modifier.weight(1f))
        Text(
            text = signed(balance),
            style = titleStyle.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures, fontWeight = FontWeight.Bold),
            color = when {
                balance.isPositive -> OwedGreen
                balance.isNegative -> OwesOrange
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
