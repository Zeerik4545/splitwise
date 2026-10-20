package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.FriendUiModel
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.GroupItemCard
import com.example.splitwise.ui.components.matchesQuery
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/** Accept / decline (incoming) and cancel (outgoing) for the hub's Pending invitations section. */
class InvitationActions(
    val accept: suspend (Invitation) -> Result<*>,
    val decline: suspend (Invitation) -> Result<*>,
    val cancel: suspend (Invitation) -> Result<*>,
    val showMessage: (String) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupsAndPeopleScreen(
    uiState: SplitwiseUiState,
    syncState: SyncState,
    onRetry: () -> Unit,
    onGroupClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
    onNewGroup: () -> Unit,
    openDialog: (ShellDialog) -> Unit,
    invitationActions: InvitationActions,
    modifier: Modifier = Modifier,
) {
    // 0 = Groups, 1 = People
    var segment by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val segments = listOf(R.string.groups_segment, R.string.people_segment)
    val showingGroups = segment == 0
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    val groups = uiState.groups.filter { matchesQuery(query, it.group.name) }
    val friends = uiState.friends.filter { matchesQuery(query, it.member.name, it.member.email) }
    val incoming = uiState.incomingInvitations.filter { matchesQuery(query, it.groupName, it.inviterName, it.email) }
    val outgoing = uiState.outgoingInvitations.filter { matchesQuery(query, it.groupName, it.email) }
    val hasInvitations = incoming.isNotEmpty() || outgoing.isNotEmpty()
    val results = if (showingGroups) groups.size else friends.size

    fun run(action: suspend (Invitation) -> Result<*>, invitation: Invitation, success: String) {
        scope.launch {
            action(invitation).fold(
                onSuccess = { invitationActions.showMessage(success) },
                onFailure = { invitationActions.showMessage(it.message ?: resources.getString(R.string.error_unknown)) },
            )
        }
    }

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.hub_search_label)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            segments.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = segment == index,
                    onClick = { segment = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = segments.size),
                ) { Text(stringResource(label)) }
            }
        }

        val addFriend = { openDialog(ShellDialog.AddFriend) }
        SyncStateContainer(
            syncState = syncState,
            isEmpty = query.isBlank() && !hasInvitations && (if (showingGroups) uiState.groups.isEmpty() else uiState.friends.isEmpty()),
            onRetry = onRetry,
            empty = {
                if (showingGroups) {
                    EmptyState(
                        title = stringResource(R.string.groups_empty_title),
                        body = stringResource(R.string.groups_empty_body),
                        actionLabel = stringResource(R.string.groups_new),
                        onAction = onNewGroup,
                    )
                } else {
                    EmptyState(
                        title = stringResource(R.string.people_empty_title),
                        body = stringResource(R.string.people_empty_body),
                        actionLabel = stringResource(R.string.people_add),
                        onAction = addFriend,
                    )
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = FabClearance,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Order: the add action, invitations waiting on the user, the list, then invitations they sent.
                if (showingGroups) {
                    item(key = "new_group") { HeaderAction(stringResource(R.string.groups_new), onNewGroup) }
                } else {
                    item(key = "add_friend") { HeaderAction(stringResource(R.string.people_add), addFriend) }
                }
                if (incoming.isNotEmpty()) {
                    item(key = "invitations_header") { SectionHeader(stringResource(R.string.invitations_title)) }
                    items(incoming, key = { "in_" + it.id }) { invitation ->
                        IncomingInvitationCard(
                            invitation = invitation,
                            onAccept = {
                                val joined = if (invitation.groupId != null) {
                                    resources.getString(R.string.invitation_joined, invitation.groupName)
                                } else {
                                    resources.getString(R.string.invitation_friend_added, invitation.inviterName)
                                }
                                run(invitationActions.accept, invitation, joined)
                            },
                            onDecline = { run(invitationActions.decline, invitation, resources.getString(R.string.invitation_declined)) },
                        )
                    }
                }
                if (showingGroups) {
                    if (incoming.isNotEmpty() && groups.isNotEmpty()) {
                        item(key = "groups_header") { SectionHeader(stringResource(R.string.groups_list_title)) }
                    }
                    items(groups, key = { it.group.id }) { groupUi ->
                        GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                    }
                } else {
                    friendRows(friends, onPersonClick)
                }
                if (query.isNotBlank() && results == 0) {
                    item(key = "no_results") {
                        Text(
                            text = stringResource(R.string.hub_no_results, query.trim()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (outgoing.isNotEmpty()) {
                    item(key = "sent_header") { SectionHeader(stringResource(R.string.invitations_sent_title)) }
                    items(outgoing, key = { "out_" + it.id }) { invitation ->
                        OutgoingInvitationCard(
                            invitation = invitation,
                            onCancel = { run(invitationActions.cancel, invitation, resources.getString(R.string.invite_cancelled)) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomingInvitationCard(invitation: Invitation, onAccept: () -> Unit, onDecline: () -> Unit) {
    val isGroup = invitation.groupId != null
    val acceptDescription = if (isGroup) {
        stringResource(R.string.invitation_accept_group_action, invitation.groupName)
    } else {
        stringResource(R.string.invitation_accept_friend_action, invitation.inviterName)
    }
    val declineDescription = if (isGroup) {
        stringResource(R.string.invitation_decline_group_action, invitation.groupName)
    } else {
        stringResource(R.string.invitation_decline_friend_action, invitation.inviterName)
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isGroup) {
                    stringResource(R.string.invitation_incoming_group, invitation.inviterName, invitation.groupName)
                } else {
                    stringResource(R.string.invitation_incoming_friend, invitation.inviterName)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDecline, modifier = Modifier.semantics { contentDescription = declineDescription }) {
                    Text(stringResource(R.string.invitation_decline))
                }
                FilledTonalButton(onClick = onAccept, modifier = Modifier.semantics { contentDescription = acceptDescription }) {
                    Text(stringResource(R.string.invitation_accept))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutgoingInvitationCard(invitation: Invitation, onCancel: () -> Unit) {
    val status = stringResource(
        when (invitation.status) {
            InvitationStatus.PENDING -> R.string.invitation_status_pending
            InvitationStatus.ACCEPTED -> R.string.invitation_status_accepted
            InvitationStatus.DECLINED -> R.string.invitation_status_declined
            InvitationStatus.CANCELLED -> R.string.invitation_status_cancelled
        },
    )
    val context = if (invitation.groupId != null) invitation.groupName else stringResource(R.string.invitation_friend_context)
    OutlinedCard(Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(stringResource(R.string.invitation_outgoing, invitation.email), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.invitation_outgoing_detail, context, status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (invitation.status == InvitationStatus.PENDING) {
                val description = stringResource(R.string.invite_cancel_action, invitation.email)
                TextButton(onClick = onCancel, modifier = Modifier.semantics { contentDescription = description }) {
                    Text(stringResource(R.string.invite_cancel))
                }
            }
        }
    }
}

@Composable
private fun HeaderAction(label: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
            Text(label)
        }
    }
}

private fun LazyListScope.friendRows(friends: List<FriendUiModel>, onPersonClick: (String) -> Unit) {
    items(friends, key = { it.member.id }) { friendUi ->
        val friend = friendUi.member
        val balances = friendUi.balancesWithUser
        Card(
            onClick = { onPersonClick(friend.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarBadge(initials = friend.initials, colorHex = friend.avatarColorHex, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = friend.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (friend.email.isNotBlank()) {
                        Text(
                            text = friend.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (balances.isEmpty()) {
                    Text(
                        text = stringResource(R.string.people_settled),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // One label per currency; never summed across currencies.
                    Column(horizontalAlignment = Alignment.End) {
                        balances.forEach { bal ->
                            if (bal.isPositive) {
                                BalanceLabel(stringResource(R.string.people_owes_you), Formatters.money(bal), OwedGreen)
                            } else {
                                BalanceLabel(stringResource(R.string.people_you_owe), Formatters.money(-bal), OwesOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceLabel(label: String, amount: String, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        Text(text = amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}
