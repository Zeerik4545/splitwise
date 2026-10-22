package com.example.splitwise.ui.settlement

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.RecordPayment
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Group
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * M6 settle-up on the in-memory repository: Overview debt → Record payment → detail (no review step),
 * overpayment blocked, partial payments, linked reversal, draft restoration, nothing to settle.
 * Sample data: the first Overview debt is "David Kim owes You $10.00" in Trip to Tokyo.
 */
class SettlementFlowTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)
  private var savedId: String? = null

  private fun setShell() {
    composeTestRule.setContent { AppShell(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun setComposer(route: RecordPayment) {
    composeTestRule.setContent { RecordPaymentScreen(route, viewModel, onSaved = { savedId = it }, onCancel = {}) }
    composeTestRule.waitForIdle()
  }

  private fun clickButton(text: String) {
    composeTestRule.onNode(hasText(text) and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
  }

  private fun field(label: String): SemanticsNodeInteraction =
    composeTestRule.onNode(hasText(label) and hasSetTextAction()).performScrollTo()

  private fun exists(text: String, substring: Boolean = false) =
    composeTestRule.onNodeWithText(text, substring = substring).assertExists()

  private fun settleFirstOverviewDebt() {
    composeTestRule.onAllNodesWithText("Settle")[0].performClick()
    composeTestRule.waitForIdle()
  }

  private fun usd(minor: Long) = Money(minor, Currencies.USD)

  @Test
  fun settleFromOverviewDebt_partial_recordsAndShowsDetail() {
    setShell()
    settleFirstOverviewDebt()

    composeTestRule.onNode(hasText("Record payment") and hasClickAction()).assertExists()
    exists("David Kim owes you $10.00")
    exists("In Trip to Tokyo 🇯🇵")
    field("Amount (USD)").assertExists()
    exists("10.00") // defaults to the whole debt
    field("Amount (USD)").performTextReplacement("6")
    clickButton("Record payment")

    val payment = repository.settlements.value.single()
    assertEquals(usd(600), payment.amount)
    assertEquals("user_david" to "user_me", payment.fromMemberId to payment.toMemberId)
    assertEquals("group_tokyo", payment.groupId)
    exists("David Kim paid you")
    exists("In Trip to Tokyo 🇯🇵")
    exists("Recorded by You")
    composeTestRule.onNodeWithContentDescription("Cancel payment").assertDoesNotExist()
    assertEquals(usd(400), viewModel.outstanding("user_david", "user_me", Currencies.USD, "group_tokyo"))
  }

  @Test
  fun overpayment_isBlocked_withTheMaximum() {
    setComposer(RecordPayment("user_me", "user_michael", "USD", "group_bbq"))
    exists("You owe Michael Brown $22.00")

    field("Amount (USD)").performTextReplacement("30")
    exists("That's more than the $22.00 owed", substring = true)
    clickButton("Record payment")

    assertTrue(repository.settlements.value.isEmpty())
    assertNull(savedId)
  }

  @Test
  fun fullPayment_thenReverseWithReason_bothLabelled() {
    setShell()
    settleFirstOverviewDebt()
    clickButton("Record payment") // the whole $10.00
    val payment = repository.settlements.value.single()

    // Reversing lives in the top bar's overflow menu.
    composeTestRule.onNodeWithContentDescription("More options for this payment").performClick()
    composeTestRule.onNodeWithContentDescription("Reverse payment of $10.00").performClick()
    composeTestRule.waitForIdle()
    exists("Reverse this payment?")
    exists("David Kim will owe you $10.00 more than now", substring = true)
    val confirm = composeTestRule.onNode(hasText("Reverse payment") and hasClickAction() and hasAnyAncestor(isDialog()))
    confirm.performClick() // no reason yet
    exists("Say briefly why you're reversing it")
    composeTestRule.onNode(hasText("Reason (required)") and hasSetTextAction()).performTextInput("Paid twice")
    confirm.performClick()
    composeTestRule.waitForIdle()

    val reversal = repository.settlements.value.single { it.reversalOf == payment.id }
    assertEquals(SettlementPolicy.reversalId(payment.id), reversal.id)
    assertEquals(usd(1_000), viewModel.outstanding("user_david", "user_me", Currencies.USD, "group_tokyo"))
    exists("Reversed")
    exists("Reason: Paid twice")
    composeTestRule.onNodeWithContentDescription("Reverse payment of $10.00").assertDoesNotExist()
    composeTestRule.onNodeWithContentDescription("More options for this payment").assertDoesNotExist() // nothing left to do

    clickButton("View reversal")
    exists("You paid David Kim")
    exists("Reversal of a payment from", substring = true)
    exists("View original payment")

    // Activity keeps both, labelled.
    composeTestRule.onNode(hasText("Activity") and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
    exists("Reversed")
    exists("Reversal")
  }

  @Test
  fun draft_survivesStateRestoration() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      RecordPaymentScreen(RecordPayment("user_me", "user_michael", "USD", "group_bbq"), viewModel, onSaved = { savedId = it }, onCancel = {})
    }
    composeTestRule.waitForIdle()
    field("Amount (USD)").performTextReplacement("12.34")
    field("Note (optional)").performTextInput("Taxi home")

    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    exists("12.34")
    exists("Taxi home")
    clickButton("Record payment")
    val payment = repository.settlements.value.single()
    assertEquals(savedId, payment.id)
    assertEquals(usd(1_234) to "Taxi home", payment.amount to payment.note)
  }

  @Test
  fun manualEntry_listsDebts_orExplainsThereIsNothingToSettle() {
    runBlocking {
      repository.createGroup(Group(id = "group_empty", name = "Empty Flat", memberIds = listOf("user_sarah")), emptyList()).getOrThrow()
    }
    setComposer(RecordPayment(groupId = "group_empty"))
    exists("Nothing to settle")
    composeTestRule.onNode(hasText("Record payment") and hasClickAction()).assertDoesNotExist()
  }

  @Test
  fun manualEntry_pickADebt_thenTheForm() {
    setComposer(RecordPayment(personId = "user_sarah"))
    exists("Settle up")
    // Each debt's card is one button for TalkBack, its words in the description.
    composeTestRule.onNodeWithContentDescription("Settle up: Sarah Chen owes you $7.00, Direct").performClick()
    composeTestRule.waitForIdle()
    exists("Sarah Chen owes you $7.00") // now the form's panel
    exists("7.00")
    clickButton("Record payment")
    assertEquals(usd(700), repository.settlements.value.single().amount)
    assertNull(repository.settlements.value.single().groupId)
  }
}
