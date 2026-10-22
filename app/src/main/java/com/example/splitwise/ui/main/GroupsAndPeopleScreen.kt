package com.example.splitwise.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.example.splitwise.R
import com.example.splitwise.data.JoinLinks
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.FriendUiModel
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.GroupItemCard
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.components.matchesQuery
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/** Accept / decline (incoming), cancel and send again (outgoing; [joinLink] for group invites) for the hub's invitations. */
class InvitationActions(
    val accept: suspend (Invitation) -> Result<*>,
    val decline: suspend (Invitation) -> Result<*>,
    val cancel: suspend (Invitation) -> Result<*>,
    val joinLink: suspend (groupId: String) -> Result<String>,
    val showMessage: (String) -> Unit,
)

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
    listState: LazyListState = rememberLazyListState(),
    topPadding: Dp = 0.dp,
) {
    // 0 = Groups, 1 = People
    var segment by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    // The sent invitation whose "Let them know" is open again.
    var sendAgainId by rememberSaveable { mutableStateOf<String?>(null) }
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

    // The search field and segments float on Liquid Glass; the list scrolls under them (and the top bar).
    val backdrop = rememberGlassBackdrop()
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(0.dp) }
    val isEmpty = query.isBlank() && !hasInvitations && (if (showingGroups) uiState.groups.isEmpty() else uiState.friends.isEmpty())
    // Only the list scrolls under the glass; the offline banner and empty/loading/error states sit below it.
    val listUnderGlass = syncState is SyncState.Synced && !syncState.fromCache && !isEmpty
    val addFriend = { openDialog(ShellDialog.AddFriend) }
    Box(modifier.fillMaxSize()) {
        SyncStateContainer(
            syncState = syncState,
            isEmpty = isEmpty,
            onRetry = onRetry,
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(top = if (listUnderGlass) 0.dp else topPadding + headerHeight),
            empty = {
                if (showingGroups) {
                    EmptyState(
                        title = stringResource(R.string.groups_empty_title),
                        body = stringResource(R.string.groups_empty_body),
                        actionLabel = stringResource(R.string.groups_new),
                        onAction = onNewGroup,
                        illustration = R.drawable.illus_empty_groups,
                    )
                } else {
                    EmptyState(
                        title = stringResource(R.string.people_empty_title),
                        body = stringResource(R.string.people_empty_body),
                        actionLabel = stringResource(R.string.people_add),
                        onAction = addFriend,
                        illustration = R.drawable.illus_empty_people,
                    )
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = if (listUnderGlass) topPadding + headerHeight else 0.dp,
                    end = 16.dp,
                    bottom = FabClearance.calculateBottomPadding(),
                ),
            ) {
                // Order: invitations waiting on the user, the list with its add action, then invitations they sent.
                if (incoming.isNotEmpty()) {
                    item(key = "invitations_header") { SectionHeader(stringResource(R.string.invitations_title)) }
                    itemsIndexed(incoming, key = { _, it -> "in_" + it.id }) { index, invitation ->
                        if (index > 0) RowDivider()
                        IncomingInvitationRow(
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
                    item(key = "new_group") { ListHeader(stringResource(R.string.groups_list_title), stringResource(R.string.groups_new), onNewGroup) }
                    itemsIndexed(groups, key = { _, it -> it.group.id }) { index, groupUi ->
                        if (index > 0) RowDivider()
                        GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                    }
                } else {
                    item(key = "add_friend") {
                        ListHeader(stringResource(R.string.mg_friends_title), stringResource(R.string.people_add), addFriend, Icons.Outlined.PersonAdd)
                    }
                    if (query.isBlank() && uiState.friends.isEmpty()) {
                        item(key = "no_friends") {
                            Text(
                                text = stringResource(R.string.people_friends_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    friendRows(friends, onPersonClick)
                }
                if (query.isNotBlank() && results == 0) {
                    item(key = "no_results") {
                        Text(
                            text = stringResource(R.string.hub_no_results, query.trim()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
                if (outgoing.isNotEmpty()) {
                    item(key = "sent_header") { SectionHeader(stringResource(R.string.invitations_sent_title)) }
                    itemsIndexed(outgoing, key = { _, it -> "out_" + it.id }) { index, invitation ->
                        if (index > 0) RowDivider()
                        OutgoingInvitationRow(
                            invitation = invitation,
                            onSendAgain = { sendAgainId = invitation.id },
                            onCancel = { run(invitationActions.cancel, invitation, resources.getString(R.string.invite_cancelled)) },
                        )
                    }
                }
            }
        }
        Column(
            Modifier
                .padding(top = topPadding)
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSearchField(backdrop, query, { query = it }, stringResource(R.string.hub_search_label))
            GlassSegmentedRow(backdrop, segments.map { stringResource(it) }, segment, { segment = it })
        }
    }
    uiState.outgoingInvitations.find { it.id == sendAgainId }?.let {
        SendAgainDialog(it, invitationActions.joinLink, onDismiss = { sendAgainId = null })
    }
}

/** The same "Let them know" the invite opened: the user sends it again from their own email, WhatsApp or texts. */
@Composable
private fun SendAgainDialog(invitation: Invitation, joinLink: suspend (groupId: String) -> Result<String>, onDismiss: () -> Unit) {
    val email = invitation.email
    val groupId = invitation.groupId
    if (groupId != null) {
        SendGroupLinkDialog(groupName = invitation.groupName, to = listOf(email), emails = listOf(email), joinLink = { joinLink(groupId) }, onDismiss = onDismiss)
    } else {
        val appName = stringResource(R.string.app_name)
        val text = stringResource(R.string.invite_send_friend_text, appName, email, JoinLinks.HOME)
        SendInviteDialog(
            body = stringResource(R.string.invite_send_friend, email),
            subject = stringResource(R.string.invite_send_friend_subject, appName),
            emails = listOf(email),
            phones = emptyList(),
            message = { Result.success(text) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** A section title with its add action; the action wraps under the title at large font sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListHeader(title: String, actionLabel: String, onAction: () -> Unit, icon: ImageVector = Icons.Default.Add) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(end = 8.dp)
                .semantics { heading() },
        )
        // An outlined capsule, like the composer's chips.
        OutlinedButton(
            onClick = onAction,
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
            Text(actionLabel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomingInvitationRow(invitation: Invitation, onAccept: () -> Unit, onDecline: () -> Unit) {
    val groupId = invitation.groupId
    val acceptDescription = if (groupId != null) {
        stringResource(R.string.invitation_accept_group_action, invitation.groupName)
    } else {
        stringResource(R.string.invitation_accept_friend_action, invitation.inviterName)
    }
    val declineDescription = if (groupId != null) {
        stringResource(R.string.invitation_decline_group_action, invitation.groupName)
    } else {
        stringResource(R.string.invitation_decline_friend_action, invitation.inviterName)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            // A group invitation already rides the line it would join; a friend request shows the inviter.
            if (groupId != null) {
                LineBadge(groupId, invitation.groupName)
            } else {
                AvatarBadge(initials = initialsOf(invitation.inviterName), colorHex = invitation.invitedBy.hashCode().toLong())
            }
            Text(
                text = if (groupId != null) {
                    stringResource(R.string.invitation_incoming_group, invitation.inviterName, invitation.groupName)
                } else {
                    stringResource(R.string.invitation_incoming_friend, invitation.inviterName)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onDecline, modifier = Modifier.semantics { contentDescription = declineDescription }) {
                Text(stringResource(R.string.invitation_decline))
            }
            Button(onClick = onAccept, modifier = Modifier.semantics { contentDescription = acceptDescription }) {
                Text(stringResource(R.string.invitation_accept))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutgoingInvitationRow(invitation: Invitation, onSendAgain: () -> Unit, onCancel: () -> Unit) {
    val status = stringResource(
        when (invitation.status) {
            InvitationStatus.PENDING -> R.string.invitation_status_pending
            InvitationStatus.ACCEPTED -> R.string.invitation_status_accepted
            InvitationStatus.DECLINED -> R.string.invitation_status_declined
            InvitationStatus.CANCELLED -> R.string.invitation_status_cancelled
        },
    )
    val context = if (invitation.groupId != null) invitation.groupName else stringResource(R.string.invitation_friend_context)
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        // Same avatar column as the friend rows.
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarBadge(initials = invitation.email.take(1).uppercase(), colorHex = invitation.email.hashCode().toLong())
            Column {
                Text(invitation.email, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.invitation_outgoing_detail, context, status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (invitation.status == InvitationStatus.PENDING) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSendAgain) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.invitation_send_again_action, invitation.email))
                }
                val description = stringResource(R.string.invite_cancel_action, invitation.email)
                TextButton(onClick = onCancel, modifier = Modifier.semantics { contentDescription = description }) {
                    Text(stringResource(R.string.invite_cancel))
                }
            }
        }
    }
}

private fun initialsOf(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

private fun LazyListScope.friendRows(friends: List<FriendUiModel>, onPersonClick: (String) -> Unit) {
    itemsIndexed(friends, key = { _, it -> it.member.id }) { index, friendUi ->
        if (index > 0) RowDivider()
        val friend = friendUi.member
        val balances = friendUi.balancesWithUser
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPersonClick(friend.id) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarBadge(initials = friend.initials, colorHex = friend.avatarColorHex, size = 40.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = friend.name, style = MaterialTheme.typography.titleMedium)
                if (friend.email.isNotBlank()) {
                    Text(
                        text = friend.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (balances.isEmpty()) {
                Text(
                    text = stringResource(R.string.people_settled),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // One label per currency; never summed across currencies.
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

@Composable
private fun BalanceLabel(label: String, amount: String, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = amount,
            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = color,
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
