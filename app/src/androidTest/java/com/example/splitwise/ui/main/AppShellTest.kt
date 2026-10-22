package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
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

  /** A list row, by its semantics: it can sit under a floating dock (or the keyboard), where a touch would miss it. */
  private fun tapRow(text: String) {
    composeTestRule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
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
    // Rows open the expense detail now (M5); delete lives there.
    composeTestRule.onAllNodesWithText("Sushi Dinner at Shibuya", substring = true)[0].assertExists()

    openTab("Account")
    tab("Account").assertIsSelected()
    composeTestRule.onNodeWithText("Sign out").assertExists()
  }

  @Test
  fun groupRow_opensGroupDetail_andBackReturnsToList() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")
    composeTestRule.onNodeWithText("Your balance in", substring = true).assertExists()
    tab("Groups & People").assertIsSelected()

    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Your balance in", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun fab_doesEachScreensMainAction() {
    setShell()
    composeTestRule.onNodeWithText("Add expense").assertExists() // Overview

    openTab("Groups & People")
    composeTestRule.onNodeWithText("Add expense").assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists() // the FAB is the list's only New group

    click("People")
    composeTestRule.onNodeWithText("New group").assertDoesNotExist()
    click("Add friend")
    composeTestRule.onNodeWithText("Add a Friend").assertExists()
  }

  @Test
  fun groupDetail_fabAddsExpenseInThatGroup() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")
    composeTestRule.onNodeWithText("Add expense").assertDoesNotExist() // no inline button; the FAB names the group

    click("Add expense in Trip to Tokyo 🇯🇵")

    // The composer opens with the group already chosen.
    composeTestRule.onNode(hasText("Description") and hasSetTextAction()).assertExists()
    composeTestRule.onNodeWithText("Choose a group or person").assertDoesNotExist()
  }

  @Test
  fun personRow_opensPersonDetail() {
    setShell()
    openTab("Groups & People")
    click("People")
    click("Sarah Chen")

    composeTestRule.onNodeWithText("Balance with Sarah Chen").assertExists()
  }

  @Test
  fun reselectingCurrentTab_popsToRoot() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")
    composeTestRule.onNodeWithText("Your balance in", substring = true).assertExists()

    openTab("Groups & People")

    composeTestRule.onNodeWithText("Your balance in", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun eachTabKeepsItsOwnBackStack() {
    setShell()
    openTab("Groups & People")
    click("Trip to Tokyo 🇯🇵")

    openTab("Activity")
    openTab("Groups & People")

    composeTestRule.onNodeWithText("Your balance in", substring = true).assertExists()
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
    composeTestRule.onNodeWithText("Your balance in", substring = true).assertExists()
    // The restored stack still has the list underneath.
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("New group").assertExists()
  }

  @Test
  fun settleUp_fromOverviewDebt_opensRecordPaymentComposer() {
    setShell()

    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()

    // M6: a full-screen composer scoped to that debt (flows are in SettlementFlowTest). Its title, not its button.
    composeTestRule.onNode(hasText("Record payment") and isHeading()).assertExists()
    composeTestRule.onNodeWithText("David Kim owes you $10.00").assertExists()

    composeTestRule.onNodeWithContentDescription("Cancel payment").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Record payment").assertDoesNotExist()
    composeTestRule.onNodeWithText("Next actions").assertExists()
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
    // People are picked in place, from the search under the name panel.
    composeTestRule.onNode(hasText("Name, email or phone") and hasSetTextAction()).performTextInput("Maya Draft")
    tapRow("Add “Maya Draft” as a guest")
    composeTestRule.onNode(hasText("Name, email or phone") and hasSetTextAction()).performTextInput("maya@example.com")
    tapRow("Invite “maya@example.com”")

    // The draft only lives on screen until Create.
    composeTestRule.onNodeWithContentDescription("Remove Maya Draft").assertExists()
    composeTestRule.onNodeWithContentDescription("Remove maya@example.com").assertExists()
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
    composeTestRule.onNodeWithText("PKR balance").assertExists()
    composeTestRule.onNodeWithText("USD balance").assertExists()
  }

  @Test
  fun settleUp_blocksOverpayment() {
    setShell()
    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasText("Amount (USD)") and hasSetTextAction()).performTextReplacement("99999")
    composeTestRule.onNode(hasText("Record payment") and hasClickAction()).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("That's more than the $10.00 owed", substring = true).assertExists()
    assertTrue(repository.settlements.value.isEmpty())
  }
}

