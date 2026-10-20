package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Member
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.dialogs.AddExpenseDialog
import com.example.splitwise.ui.dialogs.DeleteExpenseConfirmationDialog
import com.example.splitwise.ui.dialogs.SettleUpDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A dialog any shell destination can open. Group/person IDs scope the dialog to that context. */
sealed interface ShellDialog {
    data class SettleUp(val debt: Debt?, val groupId: String? = null, val friendId: String? = null) : ShellDialog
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
    val resources = LocalResources.current
    var isDeletingExpense by remember { mutableStateOf(false) }

    when (dialog) {
        null -> Unit
        is ShellDialog.SettleUp -> {
            // Context-safe settlement (UX-05, MF-14): scope members and debts to the group/person it was opened from.
            val groupFallback = stringResource(R.string.settle_context_group)
            val friendFallback = stringResource(R.string.settle_context_friend)
            val (contextMembers, contextName, contextDebts) = when {
                dialog.groupId != null -> {
                    val group = uiState.groups.find { it.group.id == dialog.groupId }
                    Triple(
                        group?.members ?: uiState.members,
                        group?.group?.name ?: groupFallback,
                        viewModel.getGroupDebts(dialog.groupId),
                    )
                }
                dialog.friendId != null -> {
                    val friend = uiState.members.find { it.id == dialog.friendId }
                    // One debt per currency the two of them have a direct balance in.
                    val friendDebt = viewModel.getFriendBalance(dialog.friendId).map { bal ->
                        if (bal.isNegative) Debt(fromMemberId = currentUser.id, toMemberId = dialog.friendId, amount = -bal)
                        else Debt(fromMemberId = dialog.friendId, toMemberId = currentUser.id, amount = bal)
                    }
                    Triple(listOfNotNull(currentUser, friend), friend?.name ?: friendFallback, friendDebt)
                }
                else -> Triple(
                    // Anyone an Overview debt can involve: friends, co-members and guests.
                    listOf(currentUser) + uiState.displayMembers.filter { it.id != currentUser.id },
                    null,
                    uiState.overallDebts,
                )
            }
            SettleUpDialog(
                members = contextMembers,
                currentUserId = currentUser.id,
                prefilledDebt = dialog.debt,
                contextName = contextName,
                debts = contextDebts,
                onDismiss = onDismiss,
                // The dialog fills groupId from the debt being settled (Overview debts carry their group).
                onConfirm = { viewModel.settleUp(if (dialog.groupId != null) it.copy(groupId = dialog.groupId) else it) },
            )
        }
        is ShellDialog.DeleteExpense -> {
            val toDelete = dialog.expense
            fun reason(error: Throwable?) = error?.message ?: resources.getString(R.string.expense_delete_unknown_error)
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
                                resources.getString(R.string.expense_delete_error, reason(error)),
                                duration = SnackbarDuration.Long,
                            )
                            return@launch
                        }
                        val undo = snackbarHostState.showUndo(
                            message = resources.getString(R.string.expense_delete_done, toDelete.title),
                            actionLabel = resources.getString(R.string.expense_delete_undo),
                        )
                        if (undo) {
                            // Same logical expense (same id), back in every list and balance.
                            viewModel.restoreExpense(toDelete.id).exceptionOrNull()?.let {
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.expense_restore_error, reason(it)),
                                    duration = SnackbarDuration.Long,
                                )
                            }
                        }
                    }
                },
            )
        }
        ShellDialog.AddFriend -> AddFriendDialog(
            onAddFriend = viewModel::addFriendByEmail,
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
 * Email-based friend discovery. Stays open with an inline error until the add succeeds. An email
 * without an account becomes a friend invitation; the dialog then says so instead of closing.
 */
@Composable
private fun AddFriendDialog(
    onAddFriend: suspend (email: String, nameIfNew: String) -> AddFriendResult,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var email by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var invitedEmail by remember { mutableStateOf<String?>(null) }
    var isAdding by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(26.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.add_friend_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            val sentTo = invitedEmail
            if (sentTo != null) {
                Text(
                    text = stringResource(R.string.invite_sent, sentTo),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                Column {
                    Text(
                        text = stringResource(R.string.add_friend_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            error = null
                        },
                        label = { Text(stringResource(R.string.add_friend_email_label)) },
                        placeholder = { Text(stringResource(R.string.add_friend_email_placeholder)) },
                        singleLine = true,
                        isError = error != null,
                        supportingText = error?.let { message -> { Text(message) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            if (invitedEmail != null) {
                Button(onClick = onDismiss) { Text(stringResource(R.string.picker_done)) }
            } else Button(
                enabled = !isAdding,
                onClick = {
                    val cleanEmail = email.trim()
                    if (cleanEmail.isBlank()) {
                        error = resources.getString(R.string.add_friend_error_email_required)
                        return@Button
                    }
                    scope.launch {
                        isAdding = true
                        val result = onAddFriend(cleanEmail, "")
                        isAdding = false
                        error = when (result) {
                            is AddFriendResult.Success, is AddFriendResult.Invited -> null
                            is AddFriendResult.AlreadyFriends -> resources.getString(R.string.add_friend_error_already_friends, result.friend.name)
                            AddFriendResult.CannotAddSelf -> resources.getString(R.string.add_friend_error_self)
                            AddFriendResult.InvalidEmail -> resources.getString(R.string.add_friend_error_invalid_email)
                            is AddFriendResult.Error -> result.message
                        }
                        when (result) {
                            is AddFriendResult.Success -> onDismiss()
                            is AddFriendResult.Invited -> invitedEmail = result.invitation.email
                            else -> Unit
                        }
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
                    Text(stringResource(R.string.add_friend_confirm))
                }
            }
        },
        dismissButton = {
            if (invitedEmail == null) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.add_friend_cancel)) }
            }
        },
    )
}
