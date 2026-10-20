package com.example.splitwise.ui.expense

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.splitwise.ExpenseComposer
import com.example.splitwise.ui.SplitwiseViewModel

// M5 scaffold: final signature, placeholder body. The composer agent replaces this file's contents.

/**
 * Full-screen expense composer. [route].expenseId == null creates (prefilled from groupId/personId);
 * otherwise edits that expense (requires a reason; conflicts surface the latest version).
 */
@Composable
fun ExpenseComposerScreen(
    route: ExpenseComposer,
    viewModel: SplitwiseViewModel,
    onSaved: (expenseId: String) -> Unit,
    onCancel: () -> Unit,
) {
    Text("Expense composer")
}
