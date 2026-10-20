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
import com.example.splitwise.ui.dialogs.CreateGroupDialog
import com.example.splitwise.ui.dialogs.DeleteExpenseConfirmationDialog
import com.example.splitwise.ui.dialogs.SettleUpDialog
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/** A dialog any shell destination can open. Group/person IDs scope the dialog to that context. */
sealed interface ShellDialog {
    data class AddExpense(val groupId: String? = null, val friendId: String? = null) : ShellDialog
    data object CreateGroup : ShellDialog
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
        is ShellDialog.AddExpense -> AddExpenseDialog(
            groups = uiState.groups.map { it.group },
            members = uiState.members,
            currentUserId = currentUser.id,
            preselectedGroupId = dialog.groupId,
            preselectedFriendId = dialog.friendId,
            onDismiss = onDismiss,
            onConfirm = { title, amount, paidById, splits, category, groupId, notes ->
                viewModel.addExpense(title, amount, paidById, splits, category, groupId, notes)
            },
        )
        ShellDialog.CreateGroup -> CreateGroupDialog(
            availableMembers = uiState.members,
            currentUserId = currentUser.id,
            onDismiss = onDismiss,
            onConfirm = { name, category, memberIds -> viewModel.addGroup(name, category, memberIds) },
            onAddNewMember = { name -> viewModel.addMember(name) },
        )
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
                    val friendBal = viewModel.getFriendBalance(dialog.friendId)
                    val friendDebt = when {
                        friendBal < -0.01 -> listOf(Debt(fromMemberId = currentUser.id, toMemberId = dialog.friendId, amount = -friendBal))
                        friendBal > 0.01 -> listOf(Debt(fromMemberId = dialog.friendId, toMemberId = currentUser.id, amount = friendBal))
                        else -> emptyList()
                    }
                    Triple(listOfNotNull(currentUser, friend), friend?.name ?: friendFallback, friendDebt)
                }
                else -> Triple(
                    listOf(currentUser) + uiState.friends.map { it.member },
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
                onConfirm = { fromId, toId, amount -> viewModel.settleUp(fromId, toId, amount, dialog.groupId) },
            )
        }
        is ShellDialog.DeleteExpense -> {
            val toDelete = dialog.expense
            val payerName = if (toDelete.paidById == currentUser.id) {
                stringResource(R.string.name_you)
            } else {
                uiState.members.find { it.id == toDelete.paidById }?.name ?: stringResource(R.string.name_someone)
            }
            DeleteExpenseConfirmationDialog(
                expense = toDelete,
                payerName = payerName,
                isDeleting = isDeletingExpense,
                onDismiss = { if (!isDeletingExpense) onDismiss() },
                onConfirm = {
                    scope.launch {
                        isDeletingExpense = true
                        val result = viewModel.deleteExpense(toDelete.id)
                        isDeletingExpense = false
                        onDismiss()

                        if (result.isSuccess) {
                            val snackResult = snackbarHostState.showSnackbar(
                                message = resources.getString(R.string.expense_deleted, toDelete.title, Formatters.money(toDelete.totalAmount)),
                                actionLabel = resources.getString(R.string.expense_deleted_undo),
                                duration = SnackbarDuration.Short,
                            )
                            if (snackResult == SnackbarResult.ActionPerformed) {
                                viewModel.addExpense(
                                    title = toDelete.title,
                                    amount = toDelete.totalAmount,
                                    paidById = toDelete.paidById,
                                    splits = toDelete.splits,
                                    category = toDelete.category,
                                    groupId = toDelete.groupId,
                                    notes = toDelete.notes,
                                )
                            }
                        } else {
                            val reason = result.exceptionOrNull()?.message ?: resources.getString(R.string.error_unknown)
                            snackbarHostState.showSnackbar(
                                message = resources.getString(R.string.expense_delete_failed, reason),
                                duration = SnackbarDuration.Long,
                            )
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

/** Email-based friend discovery. Stays open with an inline error until the add succeeds. */
@Composable
private fun AddFriendDialog(
    onAddFriend: suspend (email: String, nameIfNew: String) -> AddFriendResult,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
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
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.add_friend_name_label)) },
                    placeholder = { Text(stringResource(R.string.add_friend_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isAdding,
                onClick = {
                    val cleanEmail = email.trim()
                    if (cleanEmail.isBlank()) {
                        error = resources.getString(R.string.add_friend_error_email_required)
                        return@Button
                    }
                    scope.launch {
                        isAdding = true
                        val result = onAddFriend(cleanEmail, name.trim())
                        isAdding = false
                        error = when (result) {
                            is AddFriendResult.Success -> null
                            is AddFriendResult.AlreadyFriends -> resources.getString(R.string.add_friend_error_already_friends, result.friend.name)
                            AddFriendResult.CannotAddSelf -> resources.getString(R.string.add_friend_error_self)
                            AddFriendResult.InvalidEmail -> resources.getString(R.string.add_friend_error_invalid_email)
                            is AddFriendResult.Error -> result.message
                        }
                        if (result is AddFriendResult.Success) onDismiss()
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
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.add_friend_cancel)) }
        },
    )
}
