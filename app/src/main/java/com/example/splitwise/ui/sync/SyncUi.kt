package com.example.splitwise.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.m8_discard
import com.example.splitwise.resources.m8_discard_label
import com.example.splitwise.resources.m8_rejected_expense
import com.example.splitwise.resources.m8_rejected_friend
import com.example.splitwise.resources.m8_rejected_group
import com.example.splitwise.resources.m8_rejected_invitation
import com.example.splitwise.resources.m8_rejected_settlement
import com.example.splitwise.resources.m8_rejected_title
import com.example.splitwise.resources.m8_retry
import com.example.splitwise.resources.m8_retry_label
import com.example.splitwise.resources.m8_waiting_to_sync
import com.example.splitwise.data.sync.QueuedWrite

/**
 * Ids the server hasn't confirmed yet ([com.example.splitwise.ui.SplitwiseViewModel.pendingIds]).
 * Provided once by the shell so any row can show [PendingLabel] without threading a parameter through.
 */
val LocalPendingIds = compositionLocalOf<Set<String>> { emptySet() }

/** "Waiting to sync" for a record written on this device that the server hasn't acknowledged; nothing otherwise. */
@Composable
fun PendingLabel(id: String, modifier: Modifier = Modifier) {
    if (id !in LocalPendingIds.current) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(Res.string.m8_waiting_to_sync), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * "Couldn't sync": queued creates the server rejected. Expenses can be reopened in the composer
 * ([onRetry]); every record can be discarded. Shows nothing when [writes] is empty.
 */
@Composable
fun RejectedWritesBanner(
    writes: List<QueuedWrite>,
    onRetry: (QueuedWrite) -> Unit,
    onDiscard: (QueuedWrite) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (writes.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(Res.string.m8_rejected_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            writes.forEach { write ->
                val text = describe(write)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (write.expense != null) {
                        val retryLabel = stringResource(Res.string.m8_retry_label, text)
                        TextButton(
                            onClick = { onRetry(write) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = retryLabel },
                        ) { Text(stringResource(Res.string.m8_retry)) }
                    }
                    val discardLabel = stringResource(Res.string.m8_discard_label, text)
                    TextButton(
                        onClick = { onDiscard(write) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = discardLabel },
                    ) { Text(stringResource(Res.string.m8_discard)) }
                }
            }
        }
    }
}

@Composable
private fun describe(write: QueuedWrite): String = when (write.kind) {
    QueuedWrite.Kind.EXPENSE -> stringResource(Res.string.m8_rejected_expense, write.label)
    QueuedWrite.Kind.SETTLEMENT -> stringResource(Res.string.m8_rejected_settlement)
    QueuedWrite.Kind.GROUP -> stringResource(Res.string.m8_rejected_group, write.label)
    QueuedWrite.Kind.INVITATION -> stringResource(Res.string.m8_rejected_invitation, write.label)
    QueuedWrite.Kind.FRIEND -> stringResource(Res.string.m8_rejected_friend, write.label)
}
