package com.example.splitwise.ui.main

import org.jetbrains.compose.resources.StringResource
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
import androidx.compose.material3.ButtonDefaults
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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getPluralString
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.action_ok
import com.example.splitwise.resources.action_save
import com.example.splitwise.resources.add_people
import com.example.splitwise.resources.add_people_done
import com.example.splitwise.resources.badge_guest
import com.example.splitwise.resources.badge_owner
import com.example.splitwise.resources.composer_name_label
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.group_category_label
import com.example.splitwise.resources.group_currency_locked
import com.example.splitwise.resources.group_delete
import com.example.splitwise.resources.group_delete_blocked_title
import com.example.splitwise.resources.group_delete_body
import com.example.splitwise.resources.group_delete_title
import com.example.splitwise.resources.group_edit_title
import com.example.splitwise.resources.group_leave
import com.example.splitwise.resources.group_leave_blocked_title
import com.example.splitwise.resources.group_leave_body
import com.example.splitwise.resources.group_leave_title
import com.example.splitwise.resources.group_members_title
import com.example.splitwise.resources.group_pending_invites
import com.example.splitwise.resources.invite_deleted
import com.example.splitwise.resources.invite_pending_by
import com.example.splitwise.resources.join_reset_body
import com.example.splitwise.resources.join_reset_confirm
import com.example.splitwise.resources.join_reset_done
import com.example.splitwise.resources.join_reset_title
import com.example.splitwise.resources.member_balance_owed
import com.example.splitwise.resources.member_balance_owes
import com.example.splitwise.resources.member_name_you
import com.example.splitwise.resources.member_remove_action
import com.example.splitwise.resources.member_remove_blocked
import com.example.splitwise.resources.member_remove_body
import com.example.splitwise.resources.member_remove_confirm
import com.example.splitwise.resources.member_remove_title
import com.example.splitwise.resources.member_removed
import com.example.splitwise.resources.people_settled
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
import com.example.splitwise.ui.platform.LocalPlatformActions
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
    /** Owner only: gone for everyone. */
    val delete: suspend () -> Result<*>,
    /** Swipe an invite the user sent away (a pending one is gone for the invitee too). */
    val deleteInvite: suspend (invitationId: String) -> Result<*>,
    /** The group's join URL (created on first use). */
    val joinLink: suspend () -> Result<String>,
    /** Owner only: a new join URL; old links stop working. */
    val resetJoinLink: suspend () -> Result<String>,
    val hasOpenBalance: (memberOrGuestId: String) -> Boolean,
    /** Policy message when the user can't leave (owner / open balance), else null. */
    val leaveBlockedReason: () -> String?,
    /** Policy message when the owner can't delete it yet (open balance), else null. */
    val deleteBlockedReason: () -> String?,
    /** After leaving or deleting. */
    val onLeft: () -> Unit,
    val showMessage: (String) -> Unit,
)

sealed interface MemberDialog {
    data object AddPeople : MemberDialog
    data object Edit : MemberDialog
    data class Remove(val member: Member) : MemberDialog
    data object Leave : MemberDialog
    data object Delete : MemberDialog
    /** Why leaving or deleting can't happen yet; [title] says which. */
    data class Blocked(val title: StringResource, val reason: String) : MemberDialog
    data object ResetLink : MemberDialog
}

/** Members (owner badge, "You"), guests (guest badge) and pending invites: Add people in the header, remove / swipe-delete on the rows. */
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
    deleteInvite: (Invitation) -> Unit,
) {
    val isOwner = group.createdBy == currentUserId
    item(key = "members_header") {
        SectionHeader(stringResource(Res.string.group_members_title)) {
            TextButton(onClick = { openDialog(MemberDialog.AddPeople) }) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.add_people))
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
        item(key = "invites_header") { SectionHeader(stringResource(Res.string.group_pending_invites)) }
        itemsIndexed(pendingInvites, key = { _, it -> "invite_" + it.id }) { index, invitation ->
            if (index > 0) RowDivider()
            // Only the inviter can delete it; the rules agree.
            val delete = if (invitation.invitedBy == currentUserId) deleteInviteAction(invitation) { deleteInvite(invitation) } else null
            SwipeActionsRow(key = invitation.id, state = swipe, actions = listOfNotNull(delete)) {
                PendingInviteRow(invitation)
            }
        }
    }
}

/** Leave group for members, Delete group for the owner: the confirm dialog, or why it can't happen yet (open balance). */
@Composable
internal fun ExitGroupButton(isOwner: Boolean, actions: GroupMemberActions, openDialog: (MemberDialog) -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = {
            openDialog(
                if (isOwner) actions.deleteBlockedReason()?.let { MemberDialog.Blocked(Res.string.group_delete_blocked_title, it) } ?: MemberDialog.Delete
                else actions.leaveBlockedReason()?.let { MemberDialog.Blocked(Res.string.group_leave_blocked_title, it) } ?: MemberDialog.Leave
            )
        },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        colors = if (isOwner) ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.outlinedButtonColors(),
    ) { Text(stringResource(if (isOwner) Res.string.group_delete else Res.string.group_leave)) }
}

/** Fetches (or creates) the group's join link, then opens the share sheet; a failure goes to the snackbar. */
@Composable
internal fun rememberShareJoinLink(groupName: String, actions: GroupMemberActions): () -> Unit {
    val scope = rememberCoroutineScope()
    val platform = LocalPlatformActions.current
    val unknownError = stringResource(Res.string.error_unknown)
    return {
        scope.launch {
            actions.joinLink().fold(
                onSuccess = { platform.share(joinShareText(groupName, it)) },
                onFailure = { actions.showMessage(it.userMessage ?: unknownError) },
            )
        }
    }
}

/** Deletes an invite the user sent; the outcome goes to the snackbar. */
@Composable
internal fun rememberDeleteInvite(actions: GroupMemberActions): (Invitation) -> Unit {
    val scope = rememberCoroutineScope()
    val deleted = stringResource(Res.string.invite_deleted)
    val unknownError = stringResource(Res.string.error_unknown)
    return { invitation ->
        scope.launch {
            actions.deleteInvite(invitation.id).fold(
                onSuccess = { actions.showMessage(deleted) },
                onFailure = { actions.showMessage(it.userMessage ?: unknownError) },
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
                        text = if (isYou) stringResource(Res.string.member_name_you, member.name) else member.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (isOwner) RoleBadge(stringResource(Res.string.badge_owner))
                    if (member.isGuest) RoleBadge(stringResource(Res.string.badge_guest))
                }
                Text(
                    text = when {
                        balance.isPositive -> stringResource(Res.string.member_balance_owed, Formatters.money(balance))
                        balance.isNegative -> stringResource(Res.string.member_balance_owes, Formatters.money(-balance))
                        else -> stringResource(Res.string.people_settled)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (removable == false) {
                    Text(
                        text = stringResource(Res.string.member_remove_blocked),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (removable != null) {
                // 48dp, not 40 plus touch padding: the padding gets clipped when the row sits at the list's edge.
                IconButton(onClick = onRemove, enabled = removable, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.PersonRemove, contentDescription = stringResource(Res.string.member_remove_action, member.name, groupName))
                }
            }
    }
}

@Composable
private fun PendingInviteRow(invitation: Invitation) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Same 40dp slot as the member avatars, so names line up.
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(invitation.email, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.invite_pending_by, invitation.inviterName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    val unknownError = stringResource(Res.string.error_unknown)
    val failed = { e: Throwable -> e.userMessage ?: unknownError }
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
        actions.showMessage(failure?.let(failed) ?: getPluralString(Res.plurals.add_people_done, plan.size, Formatters.count(plan.size)))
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
            people = actions.people.filter { !it.isGuest && !it.deleted && it.id != currentUserId && it.id !in group.memberIds },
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
        is MemberDialog.Remove -> {
            val removed = stringResource(Res.string.member_removed, dialog.member.name, group.name)
            ConfirmDialog(
                title = stringResource(Res.string.member_remove_title, dialog.member.name),
                body = stringResource(Res.string.member_remove_body, dialog.member.name, group.name),
                confirmLabel = stringResource(Res.string.member_remove_confirm),
                onDismiss = onDismiss,
                onConfirm = { runAndReport({ actions.remove(dialog.member.id) }, removed) },
            )
        }
        MemberDialog.Leave -> ConfirmDialog(
            title = stringResource(Res.string.group_leave_title, group.name),
            body = stringResource(Res.string.group_leave_body),
            confirmLabel = stringResource(Res.string.group_leave),
            onDismiss = onDismiss,
            // Success message comes from the leave action itself (it must outlive this screen); failures are reported here.
            onConfirm = { runAndReport(actions.leave, success = null, actions.onLeft) },
        )
        MemberDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.group_delete_title, group.name),
            body = stringResource(Res.string.group_delete_body),
            confirmLabel = stringResource(Res.string.group_delete),
            onDismiss = onDismiss,
            // Like leave: the success message comes from the shell, which outlives this screen.
            onConfirm = { runAndReport(actions.delete, success = null, actions.onLeft) },
        )
        is MemberDialog.Blocked -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(dialog.title)) },
            text = { Text(dialog.reason) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_ok)) } },
        )
        MemberDialog.ResetLink -> {
            val resetDone = stringResource(Res.string.join_reset_done)
            ConfirmDialog(
                title = stringResource(Res.string.join_reset_title),
                body = stringResource(Res.string.join_reset_body, group.name),
                confirmLabel = stringResource(Res.string.join_reset_confirm),
                onDismiss = onDismiss,
                onConfirm = { runAndReport(actions.resetJoinLink, resetDone) },
            )
        }
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { Button(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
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
    var name by rememberSaveable { mutableStateOf(group.name) }
    var category by rememberSaveable { mutableStateOf(group.category) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.group_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(Res.string.composer_name_label)) },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(Res.string.group_category_label), style = MaterialTheme.typography.labelLarge)
                CategoryChips(selected = category, onSelect = { category = it })
                Text(
                    stringResource(Res.string.group_currency_locked, group.currency.code),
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
                            onFailure = { error = it.userMessage ?: getString(Res.string.error_unknown) },
                        )
                        busy = false
                    }
                },
            ) { Text(stringResource(Res.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
