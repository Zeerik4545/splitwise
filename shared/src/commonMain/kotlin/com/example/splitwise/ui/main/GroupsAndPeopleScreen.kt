package com.example.splitwise.ui.main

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.app_name
import com.example.splitwise.resources.balance_settled_up
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.groups_empty_body
import com.example.splitwise.resources.groups_empty_title
import com.example.splitwise.resources.groups_list_title
import com.example.splitwise.resources.groups_new
import com.example.splitwise.resources.groups_segment
import com.example.splitwise.resources.hub_no_results
import com.example.splitwise.resources.hub_search_label
import com.example.splitwise.resources.illus_empty_groups
import com.example.splitwise.resources.illus_empty_people
import com.example.splitwise.resources.invitation_accept
import com.example.splitwise.resources.invitation_accept_friend_action
import com.example.splitwise.resources.invitation_accept_group_action
import com.example.splitwise.resources.invitation_decline
import com.example.splitwise.resources.invitation_decline_friend_action
import com.example.splitwise.resources.invitation_decline_group_action
import com.example.splitwise.resources.invitation_declined
import com.example.splitwise.resources.invitation_friend_added
import com.example.splitwise.resources.invitation_friend_context
import com.example.splitwise.resources.invitation_incoming_friend
import com.example.splitwise.resources.invitation_incoming_group
import com.example.splitwise.resources.invitation_joined
import com.example.splitwise.resources.invitation_outgoing_detail
import com.example.splitwise.resources.invitation_send_again_action
import com.example.splitwise.resources.invitation_status_accepted
import com.example.splitwise.resources.invitation_status_cancelled
import com.example.splitwise.resources.invitation_status_declined
import com.example.splitwise.resources.invitation_status_pending
import com.example.splitwise.resources.invitations_sent_title
import com.example.splitwise.resources.invitations_title
import com.example.splitwise.resources.invite_delete
import com.example.splitwise.resources.invite_delete_action
import com.example.splitwise.resources.invite_deleted
import com.example.splitwise.resources.invite_send_friend
import com.example.splitwise.resources.invite_send_friend_subject
import com.example.splitwise.resources.invite_send_friend_text
import com.example.splitwise.resources.mg_friends_title
import com.example.splitwise.resources.people_add
import com.example.splitwise.resources.people_empty_body
import com.example.splitwise.resources.people_empty_title
import com.example.splitwise.resources.people_even_overall
import com.example.splitwise.resources.people_friends_empty
import com.example.splitwise.resources.people_owes_you
import com.example.splitwise.resources.people_segment
import com.example.splitwise.resources.people_you_owe
import com.example.splitwise.data.JoinLinks
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.domain.money.Money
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
import com.example.splitwise.ui.components.SwipeAction
import com.example.splitwise.ui.components.SwipeActionsRow
import com.example.splitwise.ui.components.closeSwipeActionsOnOutsideTouch
import com.example.splitwise.ui.components.rememberSwipeActionsState
import com.example.splitwise.ui.components.matchesQuery
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/** Accept / decline (incoming), send again and delete (outgoing; [joinLink] for group invites) for the hub's invitations. */
class InvitationActions(
    val accept: suspend (Invitation) -> Result<*>,
    val decline: suspend (Invitation) -> Result<*>,
    val joinLink: suspend (groupId: String) -> Result<String>,
    val showMessage: (String) -> Unit,
    /** Swipe a sent invitation away, in any status (a pending one is gone for the invitee too). */
    val delete: suspend (Invitation) -> Result<*>,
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
    val segments = listOf(Res.string.groups_segment, Res.string.people_segment)
    val showingGroups = segment == 0
    val scope = rememberCoroutineScope()
    val swipe = rememberSwipeActionsState()

    val groups = uiState.groups.filter { matchesQuery(query, it.group.name) }
    val friends = uiState.friends.filter { matchesQuery(query, it.member.name, it.member.email) }
    val incoming = uiState.incomingInvitations.filter { matchesQuery(query, it.groupName, it.inviterName, it.email) }
    val outgoing = uiState.outgoingInvitations.filter { matchesQuery(query, it.groupName, it.email) }
    val hasInvitations = incoming.isNotEmpty() || outgoing.isNotEmpty()
    val results = if (showingGroups) groups.size else friends.size

    val unknownError = stringResource(Res.string.error_unknown)
    fun run(action: suspend (Invitation) -> Result<*>, invitation: Invitation, success: String) {
        scope.launch {
            action(invitation).fold(
                onSuccess = { invitationActions.showMessage(success) },
                onFailure = { invitationActions.showMessage(it.userMessage ?: unknownError) },
            )
        }
    }

    // The list scrolls under the search field and segments (and the top bar); the FAB floats on Liquid Glass.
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
                        title = stringResource(Res.string.groups_empty_title),
                        body = stringResource(Res.string.groups_empty_body),
                        actionLabel = stringResource(Res.string.groups_new),
                        onAction = onNewGroup,
                        illustration = Res.drawable.illus_empty_groups,
                    )
                } else {
                    EmptyState(
                        title = stringResource(Res.string.people_empty_title),
                        body = stringResource(Res.string.people_empty_body),
                        actionLabel = stringResource(Res.string.people_add),
                        onAction = addFriend,
                        illustration = Res.drawable.illus_empty_people,
                    )
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().closeSwipeActionsOnOutsideTouch(swipe),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = if (listUnderGlass) topPadding + headerHeight else 0.dp,
                    end = 16.dp,
                    bottom = FabClearance.calculateBottomPadding(),
                ),
            ) {
                // Order: invitations waiting on the user, the list, then invitations they sent.
                if (incoming.isNotEmpty()) {
                    item(key = "invitations_header") { SectionHeader(stringResource(Res.string.invitations_title)) }
                    itemsIndexed(incoming, key = { _, it -> "in_" + it.id }) { index, invitation ->
                        if (index > 0) RowDivider()
                        val joined = if (invitation.groupId != null) {
                            stringResource(Res.string.invitation_joined, invitation.groupName)
                        } else {
                            stringResource(Res.string.invitation_friend_added, invitation.inviterName)
                        }
                        val declined = stringResource(Res.string.invitation_declined)
                        IncomingInvitationRow(
                            invitation = invitation,
                            onAccept = { run(invitationActions.accept, invitation, joined) },
                            onDecline = { run(invitationActions.decline, invitation, declined) },
                        )
                    }
                }
                if (showingGroups) {
                    item(key = "groups_header") { SectionHeader(stringResource(Res.string.groups_list_title)) }
                    itemsIndexed(groups, key = { _, it -> it.group.id }) { index, groupUi ->
                        if (index > 0) RowDivider()
                        GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                    }
                } else {
                    item(key = "friends_header") { SectionHeader(stringResource(Res.string.mg_friends_title)) }
                    if (query.isBlank() && uiState.friends.isEmpty()) {
                        item(key = "no_friends") {
                            Text(
                                text = stringResource(Res.string.people_friends_empty),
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
                            text = stringResource(Res.string.hub_no_results, query.trim()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
                if (outgoing.isNotEmpty()) {
                    item(key = "sent_header") { SectionHeader(stringResource(Res.string.invitations_sent_title)) }
                    itemsIndexed(outgoing, key = { _, it -> "out_" + it.id }) { index, invitation ->
                        if (index > 0) RowDivider()
                        val deleted = stringResource(Res.string.invite_deleted)
                        val delete = deleteInviteAction(invitation) { run(invitationActions.delete, invitation, deleted) }
                        SwipeActionsRow(key = invitation.id, state = swipe, actions = listOf(delete)) {
                            OutgoingInvitationRow(invitation = invitation, onSendAgain = { sendAgainId = invitation.id })
                        }
                    }
                }
            }
        }
        Column(
            Modifier
                .scrollEdge()
                .padding(top = topPadding)
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSearchField(query, { query = it }, stringResource(Res.string.hub_search_label))
            GlassSegmentedRow(segments.map { stringResource(it) }, segment, { segment = it })
        }
        // The segment's main action floats over the list. An empty list offers it in its empty state instead.
        if (!isEmpty) {
            GlassFab(
                backdrop = backdrop,
                label = stringResource(if (showingGroups) Res.string.groups_new else Res.string.people_add),
                icon = if (showingGroups) Icons.Default.GroupAdd else Icons.Default.PersonAdd,
                onClick = if (showingGroups) onNewGroup else addFriend,
                modifier = Modifier.align(Alignment.BottomEnd).padding(GlassFabPadding),
            )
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
        val appName = stringResource(Res.string.app_name)
        val text = stringResource(Res.string.invite_send_friend_text, appName, email, JoinLinks.HOME)
        SendInviteDialog(
            body = stringResource(Res.string.invite_send_friend, email),
            subject = stringResource(Res.string.invite_send_friend_subject, appName),
            emails = listOf(email),
            phones = emptyList(),
            message = { Result.success(text) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomingInvitationRow(invitation: Invitation, onAccept: () -> Unit, onDecline: () -> Unit) {
    val groupId = invitation.groupId
    val acceptDescription = if (groupId != null) {
        stringResource(Res.string.invitation_accept_group_action, invitation.groupName)
    } else {
        stringResource(Res.string.invitation_accept_friend_action, invitation.inviterName)
    }
    val declineDescription = if (groupId != null) {
        stringResource(Res.string.invitation_decline_group_action, invitation.groupName)
    } else {
        stringResource(Res.string.invitation_decline_friend_action, invitation.inviterName)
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
                    stringResource(Res.string.invitation_incoming_group, invitation.inviterName, invitation.groupName)
                } else {
                    stringResource(Res.string.invitation_incoming_friend, invitation.inviterName)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onDecline, modifier = Modifier.semantics { contentDescription = declineDescription }) {
                Text(stringResource(Res.string.invitation_decline))
            }
            Button(onClick = onAccept, modifier = Modifier.semantics { contentDescription = acceptDescription }) {
                Text(stringResource(Res.string.invitation_accept))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutgoingInvitationRow(invitation: Invitation, onSendAgain: () -> Unit) {
    val status = stringResource(
        when (invitation.status) {
            InvitationStatus.PENDING -> Res.string.invitation_status_pending
            InvitationStatus.ACCEPTED -> Res.string.invitation_status_accepted
            InvitationStatus.DECLINED -> Res.string.invitation_status_declined
            InvitationStatus.CANCELLED -> Res.string.invitation_status_cancelled
        },
    )
    val context = if (invitation.groupId != null) invitation.groupName else stringResource(Res.string.invitation_friend_context)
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
                    stringResource(Res.string.invitation_outgoing_detail, context, status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Removing it is the row's swipe (and its TalkBack action).
        if (invitation.status == InvitationStatus.PENDING) {
            IconButton(onClick = onSendAgain) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(Res.string.invitation_send_again_action, invitation.email))
            }
        }
    }
}

/** The swipe's red Delete for an invitation the user sent; also the row's TalkBack action. */
@Composable
internal fun deleteInviteAction(invitation: Invitation, onDelete: () -> Unit) = SwipeAction(
    label = stringResource(Res.string.invite_delete),
    description = stringResource(Res.string.invite_delete_action, invitation.email),
    color = MaterialTheme.colorScheme.error,
    onClick = onDelete,
)

private fun initialsOf(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

private fun LazyListScope.friendRows(friends: List<FriendUiModel>, onPersonClick: (String) -> Unit) {
    itemsIndexed(friends, key = { _, it -> it.member.id }) { index, friendUi ->
        if (index > 0) RowDivider()
        val friend = friendUi.member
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
            // Across every group and direct, per currency.
            BalanceLabels(friendUi.balances.map { it.net })
        }
    }
}

/**
 * Where the user stands with someone, at the end of their row: "owes you" (green) / "you owe" (orange) under each
 * non-zero amount, one per currency, never summed across currencies. Muted "settled up" when [nets] is empty, and
 * "even overall" when what's open nets to zero (owed in one group, owing as much in another).
 */
@Composable
internal fun BalanceLabels(nets: List<Money>) {
    val open = nets.filterNot { it.isZero }
    if (open.isEmpty()) {
        Text(
            text = stringResource(if (nets.isEmpty()) Res.string.balance_settled_up else Res.string.people_even_overall),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        open.forEach { net ->
            if (net.isPositive) {
                BalanceLabel(stringResource(Res.string.people_owes_you), Formatters.money(net), OwedGreen)
            } else {
                BalanceLabel(stringResource(Res.string.people_you_owe), Formatters.money(-net), OwesOrange)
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
