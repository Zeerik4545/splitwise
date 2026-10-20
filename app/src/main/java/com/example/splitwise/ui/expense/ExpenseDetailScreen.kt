package com.example.splitwise.ui.expense

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.ShellDialog

// M5 scaffold: final signature, placeholder body. The detail agent replaces this file's contents.

/** Explains one expense (shares, effect on balances, history) and offers edit/delete to who may. */
@Composable
fun ExpenseDetailScreen(
    expenseId: String,
    viewModel: SplitwiseViewModel,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    openDialog: (ShellDialog) -> Unit,
    showMessage: (String) -> Unit,
) {
    Text("Expense $expenseId")
}
