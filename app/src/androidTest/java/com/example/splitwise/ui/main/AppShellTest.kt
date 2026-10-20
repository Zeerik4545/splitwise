package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** UI tests for the signed-in [AppShell] on the in-memory sample repository. */
class AppShellTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)

  private fun setShell() {
    composeTestRule.setContent { AppShell(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  /** Bottom-bar item (the top bar repeats the label, but it isn't clickable). */
  private fun tab(label: String): SemanticsNodeInteraction =
    composeTestRule.onNode(hasText(label) and hasClickAction())

  private fun openTab(label: String) {
    tab(label).performClick()
    composeTestRule.waitForIdle()
  }

  private fun click(text: String) {
    composeTestRule.onNodeWithText(text).performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun bottomBar_switchesBetweenDestinations() {
    setShell()
    tab("Overview").assertIsSelected()
    composeTestRule.onNodeWithText("Next actions").assertExists()

    openTab("Groups & People")
    tab("Groups & People").assertIsSelected()
    composeTestRule.onNodeWithText("New group").assertExists()

    openTab("Activity")
    tab("Activity").assertIsSelected()
    composeTestRule.onAllNodesWithContentDescription("Delete Expense")[0].assertExists()

    openTab("Account")
    tab("Account").assertIsSelected()
    composeTestRule.onNodeWithText("Sign out").assertExists()
  }

  @Test
  fun groupRow_opensGroupDetail_andBackReturnsToList() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")
    composeTestRule.onNodeWithText("Group Members").assertExists()
    tab("Groups & People").assertIsSelected()

    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Group Members").assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun personRow_opensPersonDetail() {
    setShell()
    openTab("Groups & People")
    click("People")
    click("Sarah Chen")

    composeTestRule.onNodeWithText("BALANCE WITH SARAH CHEN").assertExists()
  }

  @Test
  fun reselectingCurrentTab_popsToRoot() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")
    composeTestRule.onNodeWithText("Group Members").assertExists()

    openTab("Groups & People")

    composeTestRule.onNodeWithText("Group Members").assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun eachTabKeepsItsOwnBackStack() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")

    openTab("Activity")
    openTab("Groups & People")

    composeTestRule.onNodeWithText("Group Members").assertExists()
  }

  @Test
  fun systemBack_atNonOverviewRoot_returnsToOverview() {
    setShell()
    openTab("Account")

    composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    composeTestRule.waitForIdle()

    tab("Overview").assertIsSelected()
    composeTestRule.onNodeWithText("Next actions").assertExists()
  }

  @Test
  fun account_signOut_callsThrough() {
    setShell()
    openTab("Account")
    composeTestRule.onNodeWithText("alex@example.com").assertExists()

    click("Sign out")

    assertNull(repository.currentUser.value)
  }

  @Test
  fun stateRestoration_keepsSelectedTabAndDetail() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent { AppShell(viewModel = viewModel) }
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")

    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    tab("Groups & People").assertIsSelected()
    composeTestRule.onNodeWithText("Group Members").assertExists()
    // The restored stack still has the list underneath.
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun deleteExpense_showsConfirmationDialog_andCanCancel() {
    setShell()
    openTab("Activity")

    composeTestRule.onAllNodesWithContentDescription("Delete Expense")[0].performClick()
    composeTestRule.waitForIdle()

    // Confirmation dialog must appear (UX-04, MF-05)
    composeTestRule.onNodeWithText("Delete Expense?").assertExists()
    click("Cancel")
    composeTestRule.onNodeWithText("Delete Expense?").assertDoesNotExist()
  }

  @Test
  fun deleteExpense_confirms_showsUndoSnackbar_andRestoresOnUndo() {
    setShell()
    val initialCount = viewModel.uiState.value.allExpenses.size
    openTab("Activity")

    composeTestRule.onAllNodesWithContentDescription("Delete Expense")[0].performClick()
    composeTestRule.waitForIdle()
    click("Delete Expense")

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.allExpenses.size == initialCount - 1 }
    composeTestRule.onNodeWithText("Undo").assertExists()

    click("Undo")

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.allExpenses.size == initialCount }
  }

  @Test
  fun settleUp_fromOverviewDebt_opensContextSafeSettlementDialog() {
    setShell()

    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()

    // Settlement dialog must appear with context-safe info (UX-05, MF-14)
    composeTestRule.onNodeWithText("Record a Payment (Settle Up)").assertExists()
    composeTestRule.onNodeWithText("Current Outstanding Debt").assertExists()
    composeTestRule.onNodeWithText("Confirm Payment").assertExists()

    click("Cancel")
    composeTestRule.onNodeWithText("Record a Payment (Settle Up)").assertDoesNotExist()
  }

  @Test
  fun addExpense_showsInlineValidation_andDismissesCleanly() {
    setShell()
    composeTestRule.onNodeWithContentDescription("Add expense").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Add an Expense").assertExists()
    click("Save Expense")

    // Inline field validation error must appear (UX-07)
    composeTestRule.onNodeWithText("Please enter an expense description").assertExists()

    click("Cancel")
    composeTestRule.onNodeWithText("Add an Expense").assertDoesNotExist()
  }

  @Test
  fun groupComposer_draftStaysLocal_andCancelCreatesNothing() {
    setShell()
    val groupsBefore = repository.groups.value
    val invitationsBefore = repository.invitations.value
    openTab("Groups & People")
    click("New group")
    composeTestRule.onNodeWithContentDescription("Cancel new group").assertExists()

    composeTestRule.onNode(hasText("Group name") and hasSetTextAction()).performTextInput("Draft Trip")
    composeTestRule.onNode(hasText("Guest name") and hasSetTextAction()).performTextInput("Maya Draft")
    click("Add guest")
    composeTestRule.onNode(hasText("Email address") and hasSetTextAction()).performScrollTo().performTextInput("maya@example.com")
    click("Add invite")

    // The draft only lives on screen until Create.
    composeTestRule.onNodeWithText("Guests (1): Maya Draft").performScrollTo().assertExists()
    assertEquals(groupsBefore, repository.groups.value)

    composeTestRule.onNodeWithContentDescription("Cancel new group").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithContentDescription("Cancel new group").assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists()
    assertEquals(groupsBefore, repository.groups.value)
    assertEquals(invitationsBefore, repository.invitations.value)
    assertEquals(0, viewModel.uiState.value.members.count { it.name == "Maya Draft" })
  }

  @Test
  fun overview_showsOneBalanceCardPerCurrency() {
    setShell()
    composeTestRule.onNodeWithText("PKR BALANCE").assertExists()
    composeTestRule.onNodeWithText("USD BALANCE").assertExists()
  }

  @Test
  fun addExpense_inPkrGroup_usesGroupCurrency_andSplitsExactly() {
    setShell()
    openTab("Groups & People")
    click("Lahore Visit 🇵🇰")
    click("Add Expense")

    composeTestRule.onNodeWithText("Amount (PKR) *").assertExists()
    composeTestRule.onNodeWithText("Description *").performTextInput("Chai")
    composeTestRule.onNodeWithText("Amount (PKR) *").performTextInput("1001")
    click("Save Expense")

    composeTestRule.waitUntil(5_000) { repository.expenses.value.any { it.title == "Chai" } }
    val chai = repository.expenses.value.first { it.title == "Chai" }
    assertEquals(Money(100_100, Currencies.PKR), chai.total)
    assertEquals(listOf(Money(50_050, Currencies.PKR), Money(50_050, Currencies.PKR)), chai.splits.map { it.amount })
  }

  @Test
  fun addExpense_invalidAmount_showsFieldError() {
    setShell()
    composeTestRule.onNodeWithContentDescription("Add expense").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Description *").performTextInput("Lunch")
    composeTestRule.onNode(hasText("Amount (", substring = true) and hasSetTextAction()).performTextInput("12.345")
    click("Save Expense")

    composeTestRule.onNodeWithText("Use at most 2 decimal places").assertExists()
  }

  @Test
  fun settleUp_blocksOverpayment() {
    setShell()
    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasText("Payment Amount", substring = true) and hasSetTextAction())
      .performTextReplacement("99999")
    click("Confirm Payment")

    composeTestRule.onNodeWithText("more than the outstanding debt", substring = true).assertExists()
    assertTrue(repository.settlements.value.isEmpty())
  }
}

