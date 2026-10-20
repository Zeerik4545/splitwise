package com.example.splitwise.ui.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.ui.format.Formatters

/**
 * Names the expense and its impact: "Delete Dinner for $42.00? Balances for 4 people will change."
 * The delete is soft and undoable for 30 seconds (see ShellDialogHost).
 */
@Composable
fun DeleteExpenseConfirmationDialog(
    expense: Expense,
    isDeleting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val people = expense.participantIds.size
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        title = { Text(stringResource(R.string.expense_delete_title, expense.title, Formatters.money(expense.total))) },
        text = { Text(pluralStringResource(R.plurals.expense_delete_impact, people, people)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(if (isDeleting) R.string.expense_delete_deleting else R.string.expense_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) { Text(stringResource(R.string.expense_delete_cancel)) }
        },
    )
}
