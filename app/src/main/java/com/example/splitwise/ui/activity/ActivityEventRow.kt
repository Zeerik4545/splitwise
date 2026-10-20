package com.example.splitwise.ui.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.ui.sync.PendingLabel
import com.example.splitwise.R
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.activity.ActivityStatus
import com.example.splitwise.domain.activity.EventInfo
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.components.RoleBadge
import com.example.splitwise.ui.format.Formatters

/** Every event the signed-in user can see, newest first. */
fun SplitwiseUiState.activityEvents(): List<ActivityEvent> = com.example.splitwise.domain.activity.buildActivityEvents(
    expenses = allExpenses,
    deleted = allDeletedExpenses,
    settlements = allSettlements,
    people = displayMembers,
    groups = groups.map { it.group },
    reversedSettlementIds = allSettlements.mapNotNullTo(mutableSetOf()) { it.reversalOf }, // M6
)

/** "You" for the signed-in user, else the resolved name. */
@Composable
internal fun personName(id: String, info: EventInfo, currentUserId: String): String = when {
    id == currentUserId -> stringResource(R.string.name_you)
    else -> info.participantNames[id] ?: info.actorName.takeIf { id == info.actorId } ?: stringResource(R.string.name_someone)
}

@Composable
internal fun statusLabel(status: ActivityStatus): String? = when (status) {
    ActivityStatus.NONE -> null
    ActivityStatus.EDITED -> stringResource(R.string.activity_status_edited)
    ActivityStatus.DELETED -> stringResource(R.string.activity_status_deleted)
    ActivityStatus.REVERSED -> stringResource(R.string.activity_status_reversed)
    ActivityStatus.REVERSAL -> stringResource(R.string.srow_reversal)
}

/**
 * One timeline row, shared by Activity, Overview and Search. [onClick] null = not openable (payments have
 * no detail yet). [showDate] adds the date to the subtitle where there's no day header above it.
 */
@Composable
fun ActivityEventRow(
    event: ActivityEvent,
    currentUserId: String,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val info = event.info
    val actor = personName(info.actorId, info, currentUserId)
    val (title, verb) = when (event) {
        is ActivityEvent.SettlementRecorded -> {
            val from = personName(event.settlement.fromMemberId, info, currentUserId)
            val to = personName(event.settlement.toMemberId, info, currentUserId)
            stringResource(R.string.activity_event_payment_title, from, to) to stringResource(R.string.activity_event_payment_by, actor)
        }
        is ActivityEvent.ExpenseAdded -> info.title to stringResource(R.string.activity_event_added, actor)
        is ActivityEvent.ExpenseEdited -> info.title to stringResource(R.string.activity_event_edited, actor)
        is ActivityEvent.ExpenseDeleted -> info.title to stringResource(R.string.activity_event_deleted, actor)
    }
    val subtitle = listOfNotNull(verb, info.groupName, if (showDate) Formatters.shortDate(info.timestamp) else null)
        .joinToString(" • ")
    val status = statusLabel(event.status)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = title, onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (status != null) RoleBadge(status, Modifier.padding(top = 4.dp))
                PendingLabel(event.id) // M8: "Waiting to sync" until the server acknowledges it
            }
            Text(Formatters.money(info.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** Read-only info for a deleted expense (it has no detail screen or edit flow). */
@Composable
fun DeletedExpenseDialog(event: ActivityEvent.ExpenseDeleted, currentUserId: String, onDismiss: () -> Unit) {
    val info = event.info
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.activity_deleted_title)) },
        text = {
            Text(
                stringResource(
                    R.string.activity_deleted_body,
                    info.title, Formatters.money(info.amount), personName(info.actorId, info, currentUserId),
                    Formatters.dateTime(info.timestamp),
                ),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.activity_close)) } },
    )
}
