package com.example.splitwise.ui.expense.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.ui.expense.RouteStation
import com.example.splitwise.ui.expense.Station
import com.example.splitwise.ui.expense.StationCaption
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.LocalPendingIds

/**
 * Revision history as a vertical line, oldest first: the expense was added, then each edit, delete and
 * restore is a station. A delete is a grey station; the newest one is a ring while it waits to sync.
 * [revisions] null = loading. Each entry's "after" state is the next-newer revision's `before`, or
 * [current] for the newest one.
 */
@Composable
fun ExpenseHistory(
    current: Expense,
    revisions: Result<List<ExpenseRevision>>?,
    nameOf: (String) -> String,
    onRetry: () -> Unit,
    line: Color = MaterialTheme.colorScheme.primary,
) {
    val list = revisions?.getOrNull().orEmpty()
    val pending = current.id in LocalPendingIds.current
    Column {
        RouteStation(
            line,
            if (pending && list.isEmpty()) Station.Pending else Station.Confirmed,
            first = true,
            last = list.isEmpty(),
        ) {
            Text(stringResource(R.string.expense_detail_added_by, nameOf(current.createdBy)), style = MaterialTheme.typography.bodyLarge)
            if (revisions?.getOrNull()?.isEmpty() == true) StationCaption(stringResource(R.string.expense_history_empty))
        }
        // Newest first from the repository; drawn oldest first so the line runs added → now.
        val stations = list.mapIndexed { i, revision -> revision to (if (i == 0) current else list[i - 1].before) }.asReversed()
        stations.forEachIndexed { i, (revision, after) ->
            val last = i == stations.lastIndex
            val kind = when {
                revision.kind == RevisionKind.DELETED -> Station.Reversed
                last && pending -> Station.Pending
                else -> Station.Confirmed
            }
            RouteStation(line, kind, first = false, last = last) {
                RevisionEntry(revision, after, nameOf, greyed = kind == Station.Reversed)
            }
        }
    }
    when {
        revisions == null -> {
            val loading = stringResource(R.string.common_state_loading)
            CircularProgressIndicator(Modifier.padding(start = 32.dp, top = 4.dp).semantics { contentDescription = loading })
        }
        revisions.isFailure -> Column(
            Modifier.padding(start = 32.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(stringResource(R.string.expense_history_failed), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.common_state_retry)) }
        }
    }
}

@Composable
private fun RevisionEntry(revision: ExpenseRevision, after: Expense, nameOf: (String) -> String, greyed: Boolean) {
    val actor = nameOf(revision.editedBy)
    val headline = when (revision.kind) {
        RevisionKind.EDITED -> stringResource(R.string.expense_history_edited_by, actor)
        RevisionKind.DELETED -> stringResource(R.string.expense_history_deleted_by, actor)
        RevisionKind.RESTORED -> stringResource(R.string.expense_history_restored_by, actor)
    }
    val reason = revision.reason.takeIf { it.isNotBlank() }?.let { stringResource(R.string.expense_history_reason, it) }
    val line = listOfNotNull(headline, revision.editedAt?.let(Formatters::dateTime), reason).joinToString(" · ")
    val changes = if (revision.kind == RevisionKind.EDITED) summarizeChanges(revision.before, after, nameOf) else emptyList()
    var expanded by rememberSaveable(revision.expenseId, revision.version) { mutableStateOf(false) }

    Text(
        line,
        style = MaterialTheme.typography.bodyLarge,
        color = if (greyed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
    if (changes.isNotEmpty()) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (expanded) R.string.expense_history_hide_changes else R.string.expense_history_show_changes))
        }
        if (expanded) {
            val none = stringResource(R.string.expense_history_none)
            changes.forEach { change ->
                Text(
                    stringResource(
                        R.string.expense_history_change,
                        stringResource(change.field.label),
                        change.before.ifBlank { none },
                        change.after.ifBlank { none },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

private val ExpenseField.label: Int
    get() = when (this) {
        ExpenseField.TITLE -> R.string.expense_field_title
        ExpenseField.TOTAL -> R.string.expense_field_total
        ExpenseField.PAYER -> R.string.expense_field_payer
        ExpenseField.SHARES -> R.string.expense_field_shares
        ExpenseField.DATE -> R.string.expense_field_date
        ExpenseField.NOTES -> R.string.expense_field_notes
        ExpenseField.CATEGORY -> R.string.expense_field_category
    }
