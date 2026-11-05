package com.example.splitwise.ui.expense

import com.example.splitwise.ui.main.GlassIconButton
import com.example.splitwise.ui.main.GlassMenu
import com.example.splitwise.ui.main.GlassMenuItem
import com.example.splitwise.ui.main.glassMenuAnchor
import com.example.splitwise.ui.main.rememberGlassMenuAnchor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.splitwise.ui.main.GlassTopAppBar
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.ecomp_personal_hint
import com.example.splitwise.resources.expense_detail_back
import com.example.splitwise.resources.expense_detail_delete
import com.example.splitwise.resources.expense_detail_delete_label
import com.example.splitwise.resources.expense_detail_edit
import com.example.splitwise.resources.expense_detail_edit_label
import com.example.splitwise.resources.expense_detail_guest
import com.example.splitwise.resources.expense_detail_in_group
import com.example.splitwise.resources.expense_detail_more_options
import com.example.splitwise.resources.expense_detail_notes
import com.example.splitwise.resources.expense_detail_paid_amount
import com.example.splitwise.resources.expense_detail_paid_by
import com.example.splitwise.resources.expense_detail_someone
import com.example.splitwise.resources.expense_detail_title
import com.example.splitwise.resources.expense_detail_unavailable_body
import com.example.splitwise.resources.expense_detail_unavailable_title
import com.example.splitwise.resources.expense_detail_with_people
import com.example.splitwise.resources.expense_detail_you_suffix
import com.example.splitwise.resources.expense_history_heading
import com.example.splitwise.resources.m8_offline_edit_blocked
import com.example.splitwise.resources.metro_exp_how_it_splits
import com.example.splitwise.resources.metro_exp_total
import com.example.splitwise.resources.name_you
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.ErrorState
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.detail.ExpenseHistory
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.ShellDialog
import com.example.splitwise.ui.sync.PendingLabel
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.theme.smallCurrency
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.components.icon

/** Explains one expense (shares, effect on balances, history) and offers edit/delete to who may. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseDetailScreen(
    expenseId: String,
    viewModel: SplitwiseViewModel,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    openDialog: (ShellDialog) -> Unit,
    @Suppress("UNUSED_PARAMETER") showMessage: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val me = uiState.currentUser
    // Observed through uiState (same ledger as viewModel.findExpense) so edits, deletes and restores recompose.
    val live = uiState.allExpenses.find { it.id == expenseId }

    // Seen here, then gone (deleted here or elsewhere): keep showing the last version while popping back,
    // instead of flashing an "unavailable" state. The delete flow shows its own Undo snackbar.
    var lastSeen by remember { mutableStateOf<Expense?>(null) }
    LaunchedEffect(live) { if (live != null) lastSeen = live }
    val vanished = live == null && lastSeen != null
    if (vanished) LaunchedEffect(Unit) { onBack() }
    val expense = live ?: lastSeen
    val canModify = live != null && viewModel.canModifyExpense(live)
    // M8: edit/delete are transactions, which can't run offline.
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    // History: once per screen, and again whenever the expense's version changes (edit, restore).
    var revisions by remember { mutableStateOf<Result<List<ExpenseRevision>>?>(null) }
    var historyAttempt by remember { mutableIntStateOf(0) }
    val version = live?.version
    LaunchedEffect(version, historyAttempt) {
        if (version == null) return@LaunchedEffect
        revisions = null
        revisions = viewModel.loadRevisions(expenseId)
    }

    var menuOpen by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(expense?.title ?: stringResource(Res.string.expense_detail_title), maxLines = 1) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.expense_detail_back))
                },
                actions = {
                    if (live != null && canModify) {
                        val editLabel = stringResource(Res.string.expense_detail_edit_label, live.title)
                        val deleteLabel = stringResource(Res.string.expense_detail_delete_label, live.title)
                        val moreLabel = stringResource(Res.string.expense_detail_more_options, live.title)
                        val menuAnchor = rememberGlassMenuAnchor()
                        Box {
                            GlassIconButton(
                                onClick = { menuOpen = true },
                                icon = Icons.Default.MoreVert,
                                contentDescription = moreLabel,
                                modifier = Modifier.glassMenuAnchor(menuAnchor),
                            )
                            GlassMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, anchor = menuAnchor, title = moreLabel) {
                                GlassMenuItem(
                                    text = stringResource(Res.string.expense_detail_edit),
                                    onClick = { menuOpen = false; onEdit() },
                                    enabled = isOnline,
                                    modifier = Modifier.semantics { contentDescription = editLabel },
                                )
                                GlassMenuItem(
                                    text = stringResource(Res.string.expense_detail_delete),
                                    onClick = { menuOpen = false; openDialog(ShellDialog.DeleteExpense(live)) },
                                    enabled = isOnline,
                                    modifier = Modifier.semantics { contentDescription = deleteLabel },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        val currentSync = syncState
        when {
            expense != null && me != null -> ExpenseDetailContent(
                expense = expense,
                me = me,
                people = remember(uiState) { uiState.groups.flatMap { it.members } + uiState.displayMembers },
                groupName = uiState.groups.find { it.group.id == expense.groupId }?.group?.name,
                revisions = revisions,
                onRetryHistory = { historyAttempt++ },
                // Scrolls under the glass top bar and clear of the tab pill.
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(topBarHaze)
                    .verticalScroll(scroll)
                    .padding(padding)
                    .padding(bottom = LocalBottomGlassPadding.current),
                offlineEditNotice = canModify && !isOnline,
            )
            !uiState.isLoaded || currentSync == SyncState.Loading -> LoadingState(modifier)
            currentSync is SyncState.Failed && !currentSync.permissionDenied ->
                ErrorState(currentSync.message, viewModel::retrySync, modifier)
            else -> UnavailableState(onBack, modifier)
        }
    }
}

@Composable
private fun UnavailableState(onBack: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(bottom = LocalBottomGlassPadding.current).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.expense_detail_unavailable_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.expense_detail_unavailable_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onBack) { Text(stringResource(Res.string.expense_detail_back)) }
    }
}

@Composable
private fun ExpenseDetailContent(
    expense: Expense,
    me: Member,
    people: List<Member>,
    groupName: String?,
    revisions: Result<List<ExpenseRevision>>?,
    onRetryHistory: () -> Unit,
    modifier: Modifier,
    offlineEditNotice: Boolean = false,
) {
    val someone = stringResource(Res.string.expense_detail_someone)
    val byId = remember(people, me) { (people + me).associateBy { it.id } }
    val nameOf: (String) -> String = { id -> byId[id]?.name ?: someone }
    val money: (Money) -> String = { Formatters.money(it) }
    val line = expense.groupId?.let { lineColorFor(it).fill } ?: MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The headline: one ink panel with the total and who paid.
        val others = expense.participantIds.filter { it != me.id }
        val context = when {
            groupName != null -> stringResource(Res.string.expense_detail_in_group, groupName)
            others.isEmpty() -> stringResource(Res.string.ecomp_personal_hint)
            else -> stringResource(Res.string.expense_detail_with_people, others.joinToString(", ", transform = nameOf))
        }
        val payer = if (expense.paidById == me.id) stringResource(Res.string.name_you) else nameOf(expense.paidById)
        SignagePanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                expense.groupId?.let { if (groupName != null) LineBadge(it, groupName, size = 24) }
                Text(context, style = MaterialTheme.typography.labelLarge, color = PanelMuted)
            }
            Spacer(Modifier.height(12.dp))
            Text(expense.title, style = MaterialTheme.typography.titleLarge, color = PanelText, modifier = Modifier.semantics { heading() })
            Text(smallCurrency(money(expense.total)), style = MaterialTheme.typography.displaySmall.money(), color = PanelText)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(Res.string.expense_detail_paid_by, payer), style = MaterialTheme.typography.titleSmall, color = PanelText)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(expense.category.icon, contentDescription = null, tint = PanelMuted, modifier = Modifier.size(16.dp))
                Text(
                    "${Formatters.shortDate(expense.timestamp)} · ${expense.category.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PanelMuted,
                )
            }
        }
        // ---- M8 ----
        PendingLabel(expense.id)
        if (offlineEditNotice) {
            Text(
                stringResource(Res.string.m8_offline_edit_blocked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (expense.notes.isNotBlank()) {
            SectionHeading(stringResource(Res.string.expense_detail_notes))
            Text(expense.notes, style = MaterialTheme.typography.bodyMedium)
        }

        // How this splits: a station per share on the group's line, the total at the end.
        SectionHeading(stringResource(Res.string.metro_exp_how_it_splits))
        val guest = stringResource(Res.string.expense_detail_guest)
        Column {
            expense.participantIds.forEachIndexed { index, id ->
                val share = expense.splits.filter { it.memberId == id }.fold(Money.zero(expense.total.currency)) { s, x -> s + x.amount }
                ShareStation(
                    line = line,
                    name = if (id == me.id) stringResource(Res.string.expense_detail_you_suffix, nameOf(id)) else nameOf(id),
                    amount = money(share),
                    first = index == 0,
                    badge = guest.takeIf { byId[id]?.isGuest == true },
                ) {
                    if (id == expense.paidById) StationCaption(stringResource(Res.string.expense_detail_paid_amount, money(expense.total)))
                }
            }
            TotalStation(line, stringResource(Res.string.metro_exp_total), money(expense.total), first = expense.participantIds.isEmpty())
        }

        // History: added → edits → deletes and restores.
        SectionHeading(stringResource(Res.string.expense_history_heading))
        ExpenseHistory(current = expense, revisions = revisions, nameOf = nameOf, onRetry = onRetryHistory, line = line)
    }
}

/** Section header in Overview's SectionHeader style: titleMedium, a heading, more space above than below. */
@Composable
internal fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
    )
}
