package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.EmailWarning
import com.example.splitwise.ui.components.RoleBadge
import com.example.splitwise.ui.components.rememberEmailIssue
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.join.joinShareText
import com.example.splitwise.ui.join.shareText
import kotlinx.coroutines.launch

/** Membership operations for one group, wired to the ViewModel by the shell. */
class GroupMemberActions(
    val addGuest: suspend (name: String) -> Result<*>,
    val invite: suspend (email: String) -> Result<*>,
    val update: suspend (name: String, category: GroupCategory) -> Result<*>,
    val remove: suspend (memberOrGuestId: String) -> Result<*>,
    val leave: suspend () -> Result<*>,
    val cancelInvite: suspend (invitationId: String) -> Result<*>,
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
    data object AddGuest : MemberDialog
    data object Invite : MemberDialog
    data object Edit : MemberDialog
    data class Remove(val member: Member) : MemberDialog
    data object Leave : MemberDialog
    data class LeaveBlocked(val reason: String) : MemberDialog
    data class CancelInvite(val invitation: Invitation) : MemberDialog
    /** Not a dialog: fetches (or creates) the join link, then opens the share sheet. */
    data object ShareLink : MemberDialog
    data object ResetLink : MemberDialog
    data object FromContacts : MemberDialog
}

/** Group detail's top-bar overflow menu: the join link, the membership dialogs, and (owner) resetting the link. */
@Composable
fun GroupActionsMenu(group: Group, isOwner: Boolean, openDialog: (MemberDialog) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassIconButton(onClick = { open = true }, icon = Icons.Default.MoreVert, contentDescription = stringResource(R.string.group_more_options, group.name))
        GlassMenu(expanded = open, onDismissRequest = { open = false }) {
            listOfNotNull(
                Triple(R.string.join_share_link, Icons.Outlined.Share, MemberDialog.ShareLink),
                Triple(R.string.group_add_guest, Icons.Outlined.PersonAdd, MemberDialog.AddGuest),
                Triple(R.string.group_invite_by_email, Icons.Outlined.Email, MemberDialog.Invite),
                Triple(R.string.contacts_add_from, Icons.Outlined.Contacts, MemberDialog.FromContacts),
                Triple(R.string.group_edit, Icons.Outlined.Edit, MemberDialog.Edit),
                if (isOwner) Triple(R.string.join_reset_link, Icons.Outlined.LinkOff, MemberDialog.ResetLink) else null,
            ).forEach { (label, icon, dialog) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = {
                        open = false
                        openDialog(dialog)
                    },
                )
            }
        }
    }
}

/** Members (owner badge, "You"), guests (guest badge), pending invites, and the membership actions. */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.groupMemberItems(
    group: Group,
    members: List<Member>,
    pendingInvites: List<Invitation>,
    memberBalances: Map<String, Money>,
    currentUserId: String,
    actions: GroupMemberActions,
    openDialog: (MemberDialog) -> Unit,
) {
    val isOwner = group.createdBy == currentUserId
    // Add guest / invite / rename live in the top bar's overflow menu (GroupActionsMenu).
    item(key = "members_header") { SectionHeader(stringResource(R.string.group_members_title)) }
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
            PendingInviteRow(
                invitation = invitation,
                canCancel = invitation.invitedBy == currentUserId,
                onCancel = { openDialog(MemberDialog.CancelInvite(invitation)) },
            )
        }
    }
    if (!isOwner) {
        item(key = "leave") {
            OutlinedButton(
                onClick = { openDialog(actions.leaveBlockedReason()?.let { MemberDialog.LeaveBlocked(it) } ?: MemberDialog.Leave) },
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                shape = MaterialTheme.shapes.small,
            ) { Text(stringResource(R.string.group_leave)) }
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
                IconButton(onClick = onRemove, enabled = removable) {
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

/** Every membership dialog; results come back through [GroupMemberActions.showMessage]. */
@Composable
fun GroupMemberDialogs(
    dialog: MemberDialog?,
    group: Group,
    actions: GroupMemberActions,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val failed = { e: Throwable -> e.message ?: resources.getString(R.string.error_unknown) }
    // The address just invited: "Let them know" follows the invite dialog.
    var invited by rememberSaveable { mutableStateOf<String?>(null) }
    invited?.let { email ->
        SendGroupLinkDialog(groupName = group.name, to = listOf(email), emails = listOf(email), joinLink = actions.joinLink, onDismiss = { invited = null })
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
        MemberDialog.AddGuest -> TextEntryDialog(
            title = stringResource(R.string.group_add_guest_title, group.name),
            label = stringResource(R.string.composer_guest_name_label),
            confirmLabel = stringResource(R.string.group_add_guest),
            keyboardType = KeyboardType.Text,
            onDismiss = onDismiss,
            onSubmit = { name ->
                actions.addGuest(name).onSuccess { actions.showMessage(resources.getString(R.string.group_guest_added, name.trim())) }
            },
        )
        MemberDialog.Invite -> TextEntryDialog(
            title = stringResource(R.string.group_invite_title, group.name),
            label = stringResource(R.string.composer_invite_email_label),
            confirmLabel = stringResource(R.string.group_send_invite),
            keyboardType = KeyboardType.Email,
            onDismiss = onDismiss,
            onSubmit = { email ->
                actions.invite(email).onSuccess { invited = Invitation.normalize(email) }
            },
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
        MemberDialog.ShareLink -> {
            val context = LocalContext.current
            LaunchedEffect(Unit) {
                actions.joinLink().fold(
                    onSuccess = { shareText(context, joinShareText(context, group.name, it)) },
                    onFailure = { actions.showMessage(failed(it)) },
                )
                onDismiss()
            }
        }
        MemberDialog.FromContacts -> AddFromContacts(group, actions, scope, onDismiss)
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

/** One-field dialog that stays open with the error inline until [onSubmit] succeeds. */
@Composable
private fun TextEntryDialog(
    title: String,
    label: String,
    confirmLabel: String,
    keyboardType: KeyboardType,
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> Result<*>,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var value by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    val emailIssue = if (keyboardType == KeyboardType.Email) rememberEmailIssue(value) else null
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        error = null
                    },
                    label = { Text(label) },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error == null) EmailWarning(emailIssue, onUseSuggestion = { value = it })
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && value.isNotBlank(),
                onClick = {
                    scope.launch {
                        busy = true
                        onSubmit(value).fold(
                            onSuccess = { onDismiss() },
                            onFailure = { error = it.message ?: resources.getString(R.string.error_unknown) },
                        )
                        busy = false
                    }
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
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
