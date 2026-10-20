package com.example.splitwise.ui.expense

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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.ErrorState
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.detail.ExpenseEffect
import com.example.splitwise.ui.expense.detail.ExpenseHistory
import com.example.splitwise.ui.expense.detail.expenseEffect
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.ShellDialog
import com.example.splitwise.ui.sync.PendingLabel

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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(expense?.title ?: stringResource(R.string.expense_detail_title), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.expense_detail_back))
                    }
                },
                actions = {
                    if (live != null && canModify) {
                        val editLabel = stringResource(R.string.expense_detail_edit_label, live.title)
                        val deleteLabel = stringResource(R.string.expense_detail_delete_label, live.title)
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.expense_detail_more_options, live.title),
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.expense_detail_edit)) },
                                    onClick = { menuOpen = false; onEdit() },
                                    enabled = isOnline,
                                    modifier = Modifier.semantics { contentDescription = editLabel },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.expense_detail_delete)) },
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
                modifier = modifier,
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
        modifier = modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.expense_detail_unavailable_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.expense_detail_unavailable_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onBack) { Text(stringResource(R.string.expense_detail_back)) }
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
    val someone = stringResource(R.string.expense_detail_someone)
    val byId = remember(people, me) { (people + me).associateBy { it.id } }
    val nameOf: (String) -> String = { id -> byId[id]?.name ?: someone }
    val money: (Money) -> String = { Formatters.money(it) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Summary
        Text(expense.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(money(expense.total), style = MaterialTheme.typography.headlineMedium)
        // ---- M8 ----
        PendingLabel(expense.id)
        if (offlineEditNotice) {
            Text(
                stringResource(R.string.m8_offline_edit_blocked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        val context = if (groupName != null) {
            stringResource(R.string.expense_detail_in_group, groupName)
        } else {
            stringResource(
                R.string.expense_detail_with_people,
                expense.participantIds.filter { it != me.id }.joinToString(", ", transform = nameOf),
            )
        }
        Text(context, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "${Formatters.shortDate(expense.timestamp)} · ${expense.category.displayName}",
            style = MaterialTheme.typography.bodyMedium,
        )
        val payer = if (expense.paidById == me.id) stringResource(R.string.name_you) else nameOf(expense.paidById)
        Text(stringResource(R.string.expense_detail_paid_by, payer), style = MaterialTheme.typography.bodyLarge)
        if (expense.notes.isNotBlank()) {
            SectionHeading(stringResource(R.string.expense_detail_notes))
            Text(expense.notes, style = MaterialTheme.typography.bodyMedium)
        }

        // How this affects you
        SectionHeading(stringResource(R.string.expense_detail_effect_heading))
        Text(effectText(expenseEffect(expense, me.id), nameOf), style = MaterialTheme.typography.bodyLarge)

        // Shares
        SectionHeading(stringResource(R.string.expense_detail_shares_heading))
        expense.participantIds.forEach { id ->
            val member = byId[id]
            val share = expense.splits.filter { it.memberId == id }.fold(Money.zero(expense.total.currency)) { s, x -> s + x.amount }
            ShareRow(
                name = if (id == me.id) stringResource(R.string.expense_detail_you_suffix, nameOf(id)) else nameOf(id),
                isGuest = member?.isGuest == true,
                paid = if (id == expense.paidById) money(expense.total) else null,
                share = money(share),
            )
        }

        // Footer
        HorizontalDivider()
        Text(
            stringResource(R.string.expense_detail_added_by, nameOf(expense.createdBy)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expense.version > 1 && expense.updatedBy.isNotBlank()) {
            val editor = nameOf(expense.updatedBy)
            Text(
                expense.updatedAt?.let { stringResource(R.string.expense_detail_edited_by_on, editor, Formatters.dateTime(it)) }
                    ?: stringResource(R.string.expense_detail_edited_by, editor),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // History
        SectionHeading(stringResource(R.string.expense_history_heading))
        ExpenseHistory(current = expense, revisions = revisions, nameOf = nameOf, onRetry = onRetryHistory)
    }
}

@Composable
private fun effectText(effect: ExpenseEffect, nameOf: (String) -> String): String = when (effect) {
    is ExpenseEffect.YouPaid ->
        if (effect.lent.isZero) stringResource(R.string.expense_detail_effect_you_paid_own, Formatters.money(effect.paid))
        else stringResource(
            R.string.expense_detail_effect_you_paid,
            Formatters.money(effect.paid), Formatters.money(effect.share), Formatters.money(effect.lent),
        )
    is ExpenseEffect.SomeoneElsePaid ->
        stringResource(R.string.expense_detail_effect_other_paid, nameOf(effect.payerId), Formatters.money(effect.share))
    ExpenseEffect.NotInvolved -> stringResource(R.string.expense_detail_effect_not_involved)
}

@Composable
internal fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun ShareRow(name: String, isGuest: Boolean, paid: String?, share: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                if (isGuest) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            stringResource(R.string.expense_detail_guest),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (paid != null) {
                Text(
                    stringResource(R.string.expense_detail_paid_amount, paid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(share, style = MaterialTheme.typography.bodyLarge)
    }
}
