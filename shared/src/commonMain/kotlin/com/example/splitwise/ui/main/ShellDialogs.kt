package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.getString
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.add_friend_back
import com.example.splitwise.resources.add_friend_body
import com.example.splitwise.resources.add_friend_cancel
import com.example.splitwise.resources.add_friend_confirm
import com.example.splitwise.resources.add_friend_email_label
import com.example.splitwise.resources.add_friend_email_placeholder
import com.example.splitwise.resources.add_friend_error_already_friends
import com.example.splitwise.resources.add_friend_error_email_required
import com.example.splitwise.resources.add_friend_error_invalid_email
import com.example.splitwise.resources.add_friend_error_invalid_phone
import com.example.splitwise.resources.add_friend_error_self
import com.example.splitwise.resources.add_friend_found_body
import com.example.splitwise.resources.add_friend_title
import com.example.splitwise.resources.app_name
import com.example.splitwise.resources.contacts_from_contacts
import com.example.splitwise.resources.contacts_title_friend
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.expense_delete_done
import com.example.splitwise.resources.expense_delete_error
import com.example.splitwise.resources.expense_delete_undo
import com.example.splitwise.resources.expense_delete_unknown_error
import com.example.splitwise.resources.expense_restore_error
import com.example.splitwise.resources.invite_send_friend
import com.example.splitwise.resources.invite_send_friend_phone
import com.example.splitwise.resources.invite_send_friend_phone_text
import com.example.splitwise.resources.invite_send_friend_subject
import com.example.splitwise.resources.invite_send_friend_text
import com.example.splitwise.ui.contacts.ContactPickerDialog
import com.example.splitwise.ui.contacts.phoneForDisplay
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.JoinLinks
import com.example.splitwise.data.PhoneNumbers
import com.example.splitwise.data.maskEmail
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Member
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.components.EmailWarning
import com.example.splitwise.ui.components.rememberEmailIssue
import com.example.splitwise.ui.dialogs.DeleteExpenseConfirmationDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A dialog any shell destination can open. Group/person IDs scope the dialog to that context. */
sealed interface ShellDialog {
    data class DeleteExpense(val expense: Expense) : ShellDialog
    data object AddFriend : ShellDialog
}

/** Always composed by the shell so in-flight work (delete → Undo snackbar) outlives the dialog itself. */
@Composable
fun ShellDialogHost(
    dialog: ShellDialog?,
    onDismiss: () -> Unit,
    uiState: SplitwiseUiState,
    currentUser: Member,
    viewModel: SplitwiseViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var isDeletingExpense by remember { mutableStateOf(false) }

    when (dialog) {
        null -> Unit
        // M6: settle-up is the full-screen RecordPayment route now (ui/settlement), not a dialog.
        is ShellDialog.DeleteExpense -> {
            val toDelete = dialog.expense
            suspend fun reason(error: Throwable?) = error?.userMessage ?: getString(Res.string.expense_delete_unknown_error)
            DeleteExpenseConfirmationDialog(
                expense = toDelete,
                isDeleting = isDeletingExpense,
                onDismiss = { if (!isDeletingExpense) onDismiss() },
                onConfirm = {
                    // Shell scope: survives the dialog closing and the detail screen popping (it pops itself
                    // once the expense leaves the ledger), so Undo works from wherever the user is.
                    scope.launch {
                        isDeletingExpense = true
                        val result = viewModel.deleteExpense(toDelete.id)
                        isDeletingExpense = false
                        onDismiss()
                        val error = result.exceptionOrNull()
                        if (error != null) {
                            snackbarHostState.showSnackbar(
                                getString(Res.string.expense_delete_error, reason(error)),
                                duration = SnackbarDuration.Long,
                            )
                            return@launch
                        }
                        val undo = snackbarHostState.showUndo(
                            message = getString(Res.string.expense_delete_done, toDelete.title),
                            actionLabel = getString(Res.string.expense_delete_undo),
                        )
                        if (undo) {
                            // Same logical expense (same id), back in every list and balance.
                            viewModel.restoreExpense(toDelete.id).exceptionOrNull()?.let {
                                snackbarHostState.showSnackbar(
                                    getString(Res.string.expense_restore_error, reason(it)),
                                    duration = SnackbarDuration.Long,
                                )
                            }
                        }
                    }
                },
            )
        }
        ShellDialog.AddFriend -> AddFriendDialog(
            currentUser = currentUser,
            onAddFriend = viewModel::addFriendByEmail,
            onFindByPhone = viewModel::findUserByPhone,
            onDismiss = onDismiss,
        )
    }
}

/** How long a deleted expense can be restored from the snackbar (PLAN §1 "Deletion"). */
const val UNDO_WINDOW_MS = 30_000L

/**
 * Shows an undo snackbar for [UNDO_WINDOW_MS] and returns true if the user tapped the action.
 * Material 3 has no 30 s duration: it's Indefinite, and the timeout cancels showSnackbar, which dismisses it.
 * Replaces any snackbar already showing so the window isn't spent waiting in the queue.
 */
private suspend fun SnackbarHostState.showUndo(message: String, actionLabel: String): Boolean {
    currentSnackbarData?.dismiss()
    return withTimeoutOrNull(UNDO_WINDOW_MS) {
        showSnackbar(message, actionLabel, withDismissAction = true, duration = SnackbarDuration.Indefinite)
    } == SnackbarResult.ActionPerformed
}

/**
 * Add a friend by email or phone. Stays open with an inline error until the add succeeds. An email with an account
 * links you at once; any other email becomes a friend invitation and the dialog turns into "Let them know". A phone
 * number is looked up first: numbers aren't verified, so the account it belongs to (name, masked email) is shown for
 * the user to confirm. A number without an account gets "Let them know" by WhatsApp or text; invitations are keyed by
 * email, so it leaves no record.
 */
@Composable
private fun AddFriendDialog(
    currentUser: Member,
    onAddFriend: suspend (email: String, nameIfNew: String) -> AddFriendResult,
    onFindByPhone: suspend (String) -> Result<Member?>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var invitedEmail by remember { mutableStateOf<String?>(null) }
    var invitedPhone by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Member?>(null) }
    var isAdding by remember { mutableStateOf(false) }
    var showContacts by remember { mutableStateOf(false) }
    val isPhone = PhoneNumbers.looksLikePhone(input, minDigits = 1) // a short number gets "Enter a valid phone number"
    val emailIssue = rememberEmailIssue(if (isPhone) "" else input)
    val appName = stringResource(Res.string.app_name)
    val invalidPhoneError = stringResource(Res.string.add_friend_error_invalid_phone)
    val emailRequiredError = stringResource(Res.string.add_friend_error_email_required)

    invitedEmail?.let { sentTo ->
        val text = stringResource(Res.string.invite_send_friend_text, appName, sentTo, JoinLinks.HOME)
        SendInviteDialog(
            body = stringResource(Res.string.invite_send_friend, sentTo),
            subject = stringResource(Res.string.invite_send_friend_subject, appName),
            emails = listOf(sentTo),
            phones = emptyList(),
            message = { Result.success(text) },
            onDismiss = onDismiss,
        )
        return
    }
    invitedPhone?.let { number ->
        val text = stringResource(Res.string.invite_send_friend_phone_text, appName, JoinLinks.HOME)
        SendInviteDialog(
            body = stringResource(Res.string.invite_send_friend_phone, phoneForDisplay(number)),
            subject = stringResource(Res.string.invite_send_friend_subject, appName),
            emails = emptyList(),
            phones = listOf(number),
            message = { Result.success(text) },
            onDismiss = onDismiss,
        )
        return
    }

    fun add(email: String) = scope.launch {
        isAdding = true
        val result = onAddFriend(email, "")
        isAdding = false
        error = when (result) {
            is AddFriendResult.Success, is AddFriendResult.Invited -> null
            is AddFriendResult.AlreadyFriends -> getString(Res.string.add_friend_error_already_friends, result.friend.name)
            AddFriendResult.CannotAddSelf -> getString(Res.string.add_friend_error_self)
            AddFriendResult.InvalidEmail -> getString(Res.string.add_friend_error_invalid_email)
            is AddFriendResult.Error -> result.message
        }
        when (result) {
            is AddFriendResult.Success -> onDismiss()
            is AddFriendResult.Invited -> invitedEmail = result.invitation.email
            else -> Unit
        }
    }

    fun findByPhone() {
        val number = PhoneNumbers.toE164(input)
        if (number == null) {
            error = invalidPhoneError
            return
        }
        scope.launch {
            isAdding = true
            val result = onFindByPhone(number)
            isAdding = false
            result.fold(
                onSuccess = { member ->
                    when {
                        member == null -> invitedPhone = number
                        member.id == currentUser.id -> error = getString(Res.string.add_friend_error_self)
                        member.id in currentUser.friendIds ->
                            error = getString(Res.string.add_friend_error_already_friends, member.name)
                        else -> found = member
                    }
                },
                onFailure = { error = it.userMessage ?: getString(Res.string.error_unknown) },
            )
        }
    }

    val person = found
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null) },
        title = { Text(stringResource(Res.string.add_friend_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(if (person == null) Res.string.add_friend_body else Res.string.add_friend_found_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (person != null) {
                    FoundPerson(person)
                    error?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    return@Column
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = { Text(stringResource(Res.string.add_friend_email_label)) },
                    placeholder = { Text(stringResource(Res.string.add_friend_email_placeholder)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error == null) EmailWarning(emailIssue, onUseSuggestion = { input = it })
                TextButton(onClick = { showContacts = true }) {
                    Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(Res.string.contacts_from_contacts))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isAdding,
                onClick = {
                    when {
                        person != null -> add(person.email)
                        input.isBlank() -> error = emailRequiredError
                        isPhone -> findByPhone()
                        else -> add(input.trim())
                    }
                },
            ) {
                if (isAdding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(Res.string.add_friend_confirm))
                }
            }
        },
        dismissButton = {
            if (person != null) {
                TextButton(onClick = { found = null; error = null }) { Text(stringResource(Res.string.add_friend_back)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.add_friend_cancel)) }
            }
        },
    )
    if (showContacts) {
        ContactPickerDialog(
            title = stringResource(Res.string.contacts_title_friend),
            includePhoneOnly = true,
            single = true,
            onDismiss = { showContacts = false },
            onPicked = { picked ->
                picked.firstOrNull()?.let { input = it.email ?: it.phone.orEmpty(); error = null }
                showContacts = false
            },
        )
    }
}

/** The account a phone number belongs to: name and masked email, read as one item by TalkBack. */
@Composable
private fun FoundPerson(person: Member) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        AvatarBadge(initials = person.initials, colorHex = person.avatarColorHex)
        Column {
            Text(person.name, style = MaterialTheme.typography.titleMedium)
            Text(maskEmail(person.email), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
