package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * People on the in-memory repository: balances across every group and direct, the person's shared history, and
 * "Settle up with" everywhere. Sample data: David owes you $10 in Tokyo and you owe him PKR 4,500 in Lahore; Sarah owes
 * you $7 direct (Tokyo simplifies her out of your debts); Emma owes you $20 in Apartment 4B; you owe Michael $22 at the BBQ.
 */
class PeopleTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)

  private fun usd(minor: Long) = Money(minor, Currencies.USD)
  private val pkr4500 = Formatters.money(Money(450_000, Currencies.PKR))

  private fun setShell() {
    composeTestRule.setContent { AppShell(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun openPeople() {
    composeTestRule.onNode(hasText("Groups & People") and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
    click("People")
  }

  private fun click(text: String) {
    composeTestRule.onNodeWithText(text).performClick()
    composeTestRule.waitForIdle()
  }

  /** Scrolls the screen's list until [matcher] is composed. */
  private fun scrollTo(matcher: SemanticsMatcher) {
    composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    composeTestRule.waitForIdle()
  }

  private fun exists(matcher: SemanticsMatcher) {
    scrollTo(matcher)
    composeTestRule.onNode(matcher).assertExists()
  }

  /** You owe David $15 directly: with Tokyo and Lahore, three places to settle. */
  private fun addDirectExpenseWithDavid() = runBlocking {
    repository.addExpense(
      Expense("exp_cinema", null, "Cinema", usd(3_000), "user_david", listOf(Split("user_me", usd(1_500)), Split("user_david", usd(1_500)))),
    ).getOrThrow()
  }

  @Test
  fun peopleTab_showsWhoOwesWhom_acrossGroupsAndDirect() {
    setShell()
    openPeople()

    // David was "settled" when only direct expenses counted. Two currencies: one label each, never added together.
    exists(hasText("David Kim") and hasText("$10.00") and hasText("owes you") and hasText(pkr4500) and hasText("you owe"))
    exists(hasText("Sarah Chen") and hasText("$7.00") and hasText("owes you"))
    exists(hasText("Emma Watson") and hasText("$20.00") and hasText("owes you"))
    exists(hasText("Michael Brown") and hasText("$22.00") and hasText("you owe"))
  }

  @Test
  fun personDetail_historySpansGroupsAndDirect() {
    setShell()
    openPeople()
    click("Sarah Chen")

    composeTestRule.onNodeWithText("Balance with Sarah Chen").assertExists()
    composeTestRule.onNodeWithText("Direct: Sarah Chen owes you $7.00").assertExists()
    // Groups in common, with what's open between you two in each.
    exists(hasText("Groups in common"))
    exists(hasText("Trip to Tokyo 🇯🇵") and hasText("settled up") and hasClickAction())
    exists(hasText("Weekend BBQ 🍖") and hasText("settled up") and hasClickAction())

    // One dated list: the direct coffee and the group expenses, each saying where.
    exists(hasText(Formatters.monthYear(repository.expenses.value.single { it.id == "exp_6" }.timestamp)))
    exists(hasText("Blue Bottle Coffee") and hasText("You paid $14.00"))
    exists(hasText("Sushi Dinner at Shibuya") and hasText("You paid $120.00 • Trip to Tokyo 🇯🇵"))
    exists(hasText("BBQ Ribs & Grill Charcoal") and hasText("Michael Brown paid $88.00 • Weekend BBQ 🍖"))

    // Only one place to settle: Settle up is that debt's Record payment.
    composeTestRule.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
    composeTestRule.onNodeWithContentDescription("Settle up with Sarah Chen").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText("Record payment") and hasClickAction()).assertExists()
    composeTestRule.onNodeWithText("Sarah Chen owes you $7.00").assertExists()
  }

  @Test
  fun settleUpWith_recordsOnePaymentPerPlace_andEverythingIsZero() {
    addDirectExpenseWithDavid()
    setShell()
    openPeople()
    exists(hasText("David Kim") and hasText("$5.00") and hasText("you owe") and hasText(pkr4500)) // $10 owed - $15 owing
    click("David Kim")

    composeTestRule.onNodeWithText("In Trip to Tokyo 🇯🇵: David Kim owes you $10.00").assertExists()
    composeTestRule.onNodeWithText("In Lahore Visit 🇵🇰: you owe David Kim $pkr4500").assertExists()
    composeTestRule.onNodeWithText("Direct: you owe David Kim $15.00").assertExists()
    exists(hasText("Cinema") and hasText("David Kim paid $30.00"))
    val pkr9000 = Formatters.money(Money(900_000, Currencies.PKR))
    exists(hasText("Food Street Dinner") and hasText("David Kim paid $pkr9000 • Lahore Visit 🇵🇰"))

    composeTestRule.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
    composeTestRule.onNodeWithContentDescription("Settle up with David Kim").performClick()
    composeTestRule.waitForIdle()

    // The cash per currency, and the payment each place gets.
    composeTestRule.onNodeWithText("Settle up with David Kim").assertExists()
    composeTestRule.onNodeWithText("you pay David Kim", substring = true).assertExists()
    composeTestRule.onNodeWithText("In Trip to Tokyo 🇯🇵: David Kim pays you $10.00").assertExists()
    composeTestRule.onNodeWithText("Direct: you pay David Kim $15.00").assertExists()
    composeTestRule.onNodeWithText("In Lahore Visit 🇵🇰: you pay David Kim $pkr4500").assertExists()
    composeTestRule.onNode(hasText("Record all") and hasClickAction()).performClick()
    composeTestRule.waitUntil(5_000) { repository.settlements.value.size == 3 }

    assertEquals(
      setOf(
        Triple("group_tokyo", "user_david" to "user_me", usd(1_000)),
        Triple(null, "user_me" to "user_david", usd(1_500)),
        Triple("group_lahore", "user_me" to "user_david", Money(450_000, Currencies.PKR)),
      ),
      repository.settlements.value.map { Triple(it.groupId, it.fromMemberId to it.toMemberId, it.amount) }.toSet(),
    )
    assertTrue(viewModel.outstanding("user_david", "user_me", Currencies.USD, "group_tokyo").isZero)
    assertTrue(viewModel.outstanding("user_me", "user_david", Currencies.USD, null).isZero)
    assertTrue(viewModel.outstanding("user_me", "user_david", Currencies.PKR, "group_lahore").isZero)

    // Back on David: settled up, nothing left to settle, and the payments in the history with where.
    composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("You and David Kim are settled up!")).fetchSemanticsNodes().isNotEmpty() }
    composeTestRule.onNodeWithContentDescription("Settle up with David Kim").assertDoesNotExist()
    exists(hasText("David Kim paid you $10.00") and hasText("Trip to Tokyo 🇯🇵"))
  }
}
