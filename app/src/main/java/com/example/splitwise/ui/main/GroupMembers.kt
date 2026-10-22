package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.RoleBadge
import com.example.splitwise.ui.components.SwipeActionsRow
import com.example.splitwise.ui.components.SwipeActionsState
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.join.joinShareText
import com.example.splitwise.ui.join.shareText
import kotlinx.coroutines.launch

/**
 * Membership operations for one group, wired to the ViewModel by the shell. [people] are the user's friends and
 * co-members (Add people's "On Splitwise"), [myEmail] the user's own address.
 */
class GroupMemberActions(
    val people: List<Member>,
    val myEmail: String,
    /** Owner only: a friend or co-member joins directly. */
    val addMember: suspend (memberId: String) -> Result<*>,
    val addGuest: suspend (name: String) -> Result<*>,
    val invite: suspend (email: String) -> Result<*>,
    val update: suspend (name: String, category: GroupCategory) -> Result<*>,
    val remove: suspend (memberOrGuestId: String) -> Result<*>,
    val leave: suspend () -> Result<*>,
    val cancelInvite: suspend (invitationId: String) -> Result<*>,
    /** Swipe an invite the user sent away. Null (not wired by the shell): no swipe. */
    val deleteInvite: (suspend (invitationId: String) -> Result<*>)? = null,
    /** The group's join URL (created on first use). */
    val joinLink: suspend () -> Result<String>,
    /** Owner only: a new join URL; old links stop working. */
    val resetJoinLink: suspend () -> Result<String>,
    val hasOpenBalance: (memberOrGuestId: String) -> Boolean,
    /** Policy message when the user can't leave (owner / open balance), else null. */
    val leaveBlockedReason: () -> String?,
    val onLeft: () -> Unit,
    val showMessage: (String) -> Unit,
)

sealed interface MemberDialog {
    data object AddPeople : MemberDialog
    data object Edit : MemberDialog
    data class Remove(val member: Member) : MemberDialog
    data object Leave : MemberDialog
    data class LeaveBlocked(val reason: String) : MemberDialog
    data class CancelInvite(val invitation: Invitation) : MemberDialog
    data object ResetLink : MemberDialog
}

/** Members (owner badge, "You"), guests (guest badge) and pending invites: Add people in the header, remove / cancel on the rows. */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.groupMemberItems(
    group: Group,
    members: List<Member>,
    pendingInvites: List<Invitation>,
    memberBalances: Map<String, Money>,
    currentUserId: String,
    actions: GroupMemberActions,
    openDialog: (MemberDialog) -> Unit,
    swipe: SwipeActionsState,
    deleteInvite: ((Invitation) -> Unit)?,
) {
    val isOwner = group.createdBy == currentUserId
    item(key = "members_header") {
        SectionHeader(stringResource(R.string.group_members_title)) {
            TextButton(onClick = { openDialog(MemberDialog.AddPeople) }) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_people))
            }
        }
    }
    itemsIndexed(members, key = { _, it -> "member_" + it.id }) { index, member ->
        if (index > 0) RowDivider()
        val canRemove = isOwner && member.id != currentUserId
        MemberRow(
            member = member,
            isYou = member.id == currentUserId,
            isOwner = member.id == group.createdBy,
            balance = memberBalances[member.id] ?: Money.zero(group.currency),
            groupName = group.name,
            removable = if (canRemove) !actions.hasOpenBalance(member.id) else null,
            onRemove = { openDialog(MemberDialog.Remove(member)) },
        )
    }
    if (pendingInvites.isNotEmpty()) {
        item(key = "invites_header") { SectionHeader(stringResource(R.string.group_pending_invites)) }
        itemsIndexed(pendingInvites, key = { _, it -> "invite_" + it.id }) { index, invitation ->
            if (index > 0) RowDivider()
            val mine = invitation.invitedBy == currentUserId
            val delete = deleteInvite?.takeIf { mine }?.let { delete -> deleteInviteAction(invitation) { delete(invitation) } }
            SwipeActionsRow(key = invitation.id, state = swipe, actions = listOfNotNull(delete)) {
                PendingInviteRow(
                    invitation = invitation,
                    canCancel = mine,
                    onCancel = { openDialog(MemberDialog.CancelInvite(invitation)) },
                )
            }
        }
    }
}

/** Leave group, for members but the owner: the confirm dialog, or why they can't leave yet (owner, open balance). */
@Composable
internal fun LeaveGroupButton(actions: GroupMemberActions, openDialog: (MemberDialog) -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = { openDialog(actions.leaveBlockedReason()?.let { MemberDialog.LeaveBlocked(it) } ?: MemberDialog.Leave) },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) { Text(stringResource(R.string.group_leave)) }
}

/** Fetches (or creates) the group's join link, then opens the share sheet; a failure goes to the snackbar. */
@Composable
internal fun rememberShareJoinLink(groupName: String, actions: GroupMemberActions): () -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    return {
        scope.launch {
            actions.joinLink().fold(
                onSuccess = { shareText(context, joinShareText(context, groupName, it)) },
                onFailure = { actions.showMessage(it.message ?: resources.getString(R.string.error_unknown)) },
            )
        }
    }
}

/** Deletes an invite the user sent (null until the shell wires [GroupMemberActions.deleteInvite]); the outcome goes to the snackbar. */
@Composable
internal fun rememberDeleteInvite(actions: GroupMemberActions): ((Invitation) -> Unit)? {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val delete = actions.deleteInvite ?: return null
    return { invitation ->
        scope.launch {
            delete(invitation.id).fold(
                onSuccess = { actions.showMessage(resources.getString(R.string.invite_deleted)) },
                onFailure = { actions.showMessage(it.message ?: resources.getString(R.string.error_unknown)) },
            )
        }
    }
}

/** [removable]: null = no remove action; false = shown disabled with the open-balance explanation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRow(
    member: Member,
    isYou: Boolean,
    isOwner: Boolean,
    balance: Money,
    groupName: String,
    removable: Boolean?,
    onRemove: () -> Unit,
) {
    // Flat row; the list draws the dividers.
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarBadge(initials = member.initials, colorHex = member.avatarColorHex, size = 40.dp)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isYou) stringResource(R.string.member_name_you, member.name) else member.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (isOwner) RoleBadge(stringResource(R.string.badge_owner))
                    if (member.isGuest) RoleBadge(stringResource(R.string.badge_guest))
                }
                Text(
                    text = when {
                        balance.isPositive -> stringResource(R.string.member_balance_owed, Formatters.money(balance))
                        balance.isNegative -> stringResource(R.string.member_balance_owes, Formatters.money(-balance))
                        else -> stringResource(R.string.people_settled)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (removable == false) {
                    Text(
                        text = stringResource(R.string.member_remove_blocked),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (removable != null) {
                // 48dp, not 40 plus touch padding: the padding gets clipped when the row sits at the list's edge.
                IconButton(onClick = onRemove, enabled = removable, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.PersonRemove, contentDescription = stringResource(R.string.member_remove_action, member.name, groupName))
                }
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingInviteRow(invitation: Invitation, canCancel: Boolean, onCancel: () -> Unit) {
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Same 40dp slot as the member avatars, so names line up.
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(invitation.email, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.invite_pending_by, invitation.inviterName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canCancel) {
                val description = stringResource(R.string.invite_cancel_action, invitation.email)
                TextButton(onClick = onCancel, modifier = Modifier.semantics { contentDescription = description }) {
                    Text(stringResource(R.string.invite_cancel))
                }
            }
        }
}

/** Who to send the join link after Add people: everyone invited by email, and phone-only guests. */
private class LetThemKnow(val to: List<String>, val emails: List<String>, val phones: List<String>)

/** Every membership dialog; results come back through [GroupMemberActions.showMessage]. */
@Composable
fun GroupMemberDialogs(
    dialog: MemberDialog?,
    groupUi: GroupUiModel,
    currentUserId: String,
    actions: GroupMemberActions,
    onDismiss: () -> Unit,
) {
    val group = groupUi.group
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val failed = { e: Throwable -> e.message ?: resources.getString(R.string.error_unknown) }
    val shareLink = rememberShareJoinLink(group.name, actions)
    var letThemKnow by remember { mutableStateOf<LetThemKnow?>(null) }
    letThemKnow?.let {
        SendGroupLinkDialog(groupName = group.name, to = it.to, emails = it.emails, phones = it.phones, joinLink = actions.joinLink, onDismiss = { letThemKnow = null })
    }

    /** Adds everyone in [plan], reports how it went, then offers "Let them know" to whoever needs the link. */
    suspend fun addPeople(plan: AddPeoplePlan) {
        var failure: Throwable? = null
        fun Result<*>.ok() = onFailure { if (failure == null) failure = it }.isSuccess
        plan.memberIds.forEach { actions.addMember(it).ok() }
        val invited = plan.inviteEmails.filter { actions.invite(it).ok() }
        val phoned = plan.guests.filter { (name, _) -> actions.addGuest(name).ok() }.mapNotNull { (name, phone) -> phone?.let { name to it } }
        actions.showMessage(failure?.let(failed) ?: resources.getQuantityString(R.plurals.add_people_done, plan.size, plan.size))
        if (invited.isNotEmpty() || phoned.isNotEmpty()) letThemKnow = LetThemKnow(invited + phoned.map { it.first }, invited, phoned.map { it.second })
    }

    /** Confirmed actions close the dialog first and report the outcome in a snackbar. */
    fun runAndReport(action: suspend () -> Result<*>, success: String?, onSuccess: () -> Unit = {}) {
        onDismiss()
        scope.launch {
            action().fold(
                onSuccess = {
                    success?.let(actions.showMessage)
                    onSuccess()
                },
                onFailure = { actions.showMessage(failed(it)) },
            )
        }
    }

    when (dialog) {
        null -> Unit
        MemberDialog.AddPeople -> AddPeopleScreen(
            people = actions.people.filter { !it.isGuest && it.id != currentUserId && it.id !in group.memberIds },
            myEmail = actions.myEmail,
            takenEmails = (groupUi.members.map { it.email } + groupUi.pendingInvites.map { it.email })
                .map(Invitation::normalize).filter { it.isNotEmpty() }.toSet(),
            takenGuestNames = group.guests.mapTo(HashSet()) { it.name.lowercase() },
            onAdd = { picks ->
                addPeople(planAddPeople(picks, isOwner = group.createdBy == currentUserId))
                onDismiss()
            },
            onDismiss = onDismiss,
            // The share sheet opens over this screen.
            onShareLink = shareLink,
        )
        MemberDialog.Edit -> EditGroupDialog(group = group, onDismiss = onDismiss, onSave = actions.update)
        is MemberDialog.Remove -> ConfirmDialog(
            title = stringResource(R.string.member_remove_title, dialog.member.name),
            body = stringResource(R.string.member_remove_body, dialog.member.name, group.name),
            confirmLabel = stringResource(R.string.member_remove_confirm),
            onDismiss = onDismiss,
            onConfirm = {
                runAndReport(
                    { actions.remove(dialog.member.id) },
                    resources.getString(R.string.member_removed, dialog.member.name, group.name),
                )
            },
        )
        MemberDialog.Leave -> ConfirmDialog(
            title = stringResource(R.string.group_leave_title, group.name),
            body = stringResource(R.string.group_leave_body),
            confirmLabel = stringResource(R.string.group_leave),
            onDismiss = onDismiss,
            // Success message comes from the leave action itself (it must outlive this screen); failures are reported here.
            onConfirm = { runAndReport(actions.leave, success = null, actions.onLeft) },
        )
        is MemberDialog.LeaveBlocked -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.group_leave_blocked_title)) },
            text = { Text(dialog.reason) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
        )
        is MemberDialog.CancelInvite -> ConfirmDialog(
            title = stringResource(R.string.invite_cancel_title),
            body = stringResource(R.string.invite_cancel_body, dialog.invitation.email, group.name),
            confirmLabel = stringResource(R.string.invite_cancel),
            onDismiss = onDismiss,
            onConfirm = { runAndReport({ actions.cancelInvite(dialog.invitation.id) }, resources.getString(R.string.invite_cancelled)) },
        )
        MemberDialog.ResetLink -> ConfirmDialog(
            title = stringResource(R.string.join_reset_title),
            body = stringResource(R.string.join_reset_body, group.name),
            confirmLabel = stringResource(R.string.join_reset_confirm),
            onDismiss = onDismiss,
            onConfirm = { runAndReport(actions.resetJoinLink, resources.getString(R.string.join_reset_done)) },
        )
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { Button(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditGroupDialog(
    group: Group,
    onDismiss: () -> Unit,
    onSave: suspend (String, GroupCategory) -> Result<*>,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var name by rememberSaveable { mutableStateOf(group.name) }
    var category by rememberSaveable { mutableStateOf(group.category) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.group_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.composer_name_label)) },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.group_category_label), style = MaterialTheme.typography.labelLarge)
                CategoryChips(selected = category, onSelect = { category = it })
                Text(
                    stringResource(R.string.group_currency_locked, group.currency.code),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && name.isNotBlank(),
                onClick = {
                    scope.launch {
                        busy = true
                        onSave(name, category).fold(
                            onSuccess = { onDismiss() },
                            onFailure = { error = it.message ?: resources.getString(R.string.error_unknown) },
                        )
                        busy = false
                    }
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    )
}
