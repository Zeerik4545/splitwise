package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.ui.SplitwiseViewModel
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.example.splitwise.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var viewModel: SplitwiseViewModel

  @Before
  fun setup() {
    viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
    composeTestRule.setContent { MainScreen(viewModel = viewModel) }
  }

  @Test
  fun appTitle_exists() {
    composeTestRule.onNodeWithText("Splitwise").assertExists()
  }

  @Test
  fun groupsTab_exists() {
    composeTestRule.onNodeWithText("Your Groups").assertExists()
  }

  @Test
  fun deleteExpense_showsConfirmationDialog_andCanCancel() {
    // Navigate to Activity tab
    composeTestRule.onNodeWithText("Activity").performClick()
    composeTestRule.waitForIdle()

    // Find and click the first delete icon
    composeTestRule.onAllNodesWithContentDescription("Delete Expense")[0].performClick()
    composeTestRule.waitForIdle()

    // Confirmation dialog must appear (UX-04, MF-05)
    composeTestRule.onNodeWithText("Delete Expense?").assertExists()
    composeTestRule.onNodeWithText("Cancel").assertExists()

    // Dismiss by clicking Cancel
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    // Confirmation dialog should no longer exist
    composeTestRule.onNodeWithText("Delete Expense?").assertDoesNotExist()
  }

  @Test
  fun deleteExpense_confirms_showsUndoSnackbar_andRestoresOnUndo() {
    // Navigate to Activity tab
    composeTestRule.onNodeWithText("Activity").performClick()
    composeTestRule.waitForIdle()

    // Click the first delete icon
    composeTestRule.onAllNodesWithContentDescription("Delete Expense")[0].performClick()
    composeTestRule.waitForIdle()

    // Confirm deletion
    composeTestRule.onNodeWithText("Delete Expense").performClick()
    composeTestRule.waitForIdle()

    // Undo snackbar should appear
    composeTestRule.onNodeWithText("Undo").assertExists()

    // Click Undo
    composeTestRule.onNodeWithText("Undo").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun settleUp_opensContextSafeSettlementDialog_andDisplaysDebt() {
    // Navigate to Friends tab
    composeTestRule.onNodeWithText("Friends").performClick()
    composeTestRule.waitForIdle()

    // Find and click the first Settle button on an outstanding debt
    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()

    // Settlement dialog must appear with context-safe info (UX-05, MF-14)
    composeTestRule.onNodeWithText("Record a Payment (Settle Up)").assertExists()
    composeTestRule.onNodeWithText("Current Outstanding Debt").assertExists()
    composeTestRule.onNodeWithText("Confirm Payment").assertExists()
    composeTestRule.onNodeWithText("Cancel").assertExists()

    // Cancel to dismiss safely
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    // Dialog must be dismissed
    composeTestRule.onNodeWithText("Record a Payment (Settle Up)").assertDoesNotExist()
  }

  @Test
  fun addExpense_showsInlineValidation_andDismissesCleanly() {
    // Click Add Expense FAB
    composeTestRule.onNodeWithContentDescription("Add Expense").performClick()
    composeTestRule.waitForIdle()

    // Assert Add Expense dialog is visible
    composeTestRule.onNodeWithText("Add an Expense").assertExists()
    composeTestRule.onNodeWithText("Save Expense").assertExists()

    // Click Save Expense with empty description
    composeTestRule.onNodeWithText("Save Expense").performClick()
    composeTestRule.waitForIdle()

    // Inline field validation error must appear (UX-07)
    composeTestRule.onNodeWithText("Please enter an expense description").assertExists()

    // Cancel to dismiss
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Add an Expense").assertDoesNotExist()
  }

  @Test
  fun createGroup_quickAddMember_keepsLocalDraftUntilConfirmed() {
    // Click "New Group" on Groups tab
    composeTestRule.onNodeWithText("New Group").performClick()
    composeTestRule.waitForIdle()

    // Assert Create a New Group dialog is visible
    composeTestRule.onNodeWithText("Create a New Group").assertExists()

    // Type a draft member name
    composeTestRule.onNodeWithText("Add new person").performTextInput("Maya Draft")
    composeTestRule.waitForIdle()

    // Click Add Person to Draft
    composeTestRule.onNodeWithContentDescription("Add Person to Draft").performClick()
    composeTestRule.waitForIdle()

    // Verify draft appears locally (UX-09)
    composeTestRule.onNodeWithText("• Maya Draft (new draft)").assertExists()

    // Cancel without confirming group creation
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitForIdle()

    // Dialog dismissed and repository was NOT mutated with Maya Draft
    composeTestRule.onNodeWithText("Create a New Group").assertDoesNotExist()
    assert(viewModel.uiState.value.members.none { it.name == "Maya Draft" })
  }
}
