package com.example.splitwise.ui.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.expense_delete_cancel
import com.example.splitwise.resources.expense_delete_confirm
import com.example.splitwise.resources.expense_delete_deleting
import com.example.splitwise.resources.expense_delete_impact
import com.example.splitwise.resources.expense_delete_title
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
        title = { Text(stringResource(Res.string.expense_delete_title, expense.title, Formatters.money(expense.total))) },
        text = { Text(pluralStringResource(Res.plurals.expense_delete_impact, people, Formatters.count(people))) },
        confirmButton = {
            // Standard Material dialog actions: text buttons, the destructive one in the error colour.
            TextButton(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(if (isDeleting) Res.string.expense_delete_deleting else Res.string.expense_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) { Text(stringResource(Res.string.expense_delete_cancel)) }
        },
    )
}
