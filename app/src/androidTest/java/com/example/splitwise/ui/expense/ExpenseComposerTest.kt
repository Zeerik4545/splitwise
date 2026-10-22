package com.example.splitwise.ui.expense

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.ExpenseComposer
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.SplitMethodKind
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

/** M5 expense composer on the in-memory repository (replaces the old add-expense dialog tests). */
class ExpenseComposerTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)
  private var savedId: String? = null
  private var cancelled = false

  private fun setShell() {
    composeTestRule.setContent { AppShell(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun setComposer(route: ExpenseComposer) {
    composeTestRule.setContent {
      ExpenseComposerScreen(route, viewModel, onSaved = { savedId = it }, onCancel = { cancelled = true })
    }
    composeTestRule.waitForIdle()
  }

  /** A control inside the composer's scrolling form. */
  private fun click(text: String) {
    composeTestRule.onNodeWithText(text).performScrollTo().performClick()
    composeTestRule.waitForIdle()
  }

  /** Anything outside the form (dialogs, other screens). */
  private fun tap(text: String) {
    composeTestRule.onNodeWithText(text).performClick()
    composeTestRule.waitForIdle()
  }

  private fun clickButton(text: String) {
    composeTestRule.onNode(hasText(text) and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
  }

  private fun field(label: String): SemanticsNodeInteraction =
    composeTestRule.onNode(hasText(label) and hasSetTextAction()).performScrollTo()

  private fun type(label: String, text: String) {
    field(label).performTextInput(text)
    composeTestRule.waitForIdle()
  }

  private fun exists(text: String, substring: Boolean = false) =
    composeTestRule.onNodeWithText(text, substring = substring).assertExists()

  private fun expense(title: String) = repository.expenses.value.first { it.title == title }

  private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

  @Test
  fun equalGroupExpense_fromFab_savesAndLandsOnDetail() {
    setShell()
    composeTestRule.onNodeWithText("Add expense").performClick()
    composeTestRule.onNodeWithText("Choose a group or person").performClick() // placeholder doubles as the label
    tap("Trip to Tokyo 🇯🇵")
    type("Description", "Ramen")
    type("Amount (USD)", "40")
    // An even split needs no status: the pill only shows while the split doesn't add up.
    composeTestRule.onNodeWithText("Fully allocated").assertDoesNotExist()

    clickButton("Add expense") // saves straight from the form

    val saved = expense("Ramen")
    assertEquals(SplitMethodKind.EQUAL, saved.splitMethod)
    assertEquals(4, saved.splits.size) // you, Sarah, David and guest Kenji: $10 each
    composeTestRule.onNodeWithContentDescription("Cancel expense").assertDoesNotExist()
  }

  @Test
  fun justMe_hasNoSplit_andSavesAPersonalExpense() {
    setShell()
    composeTestRule.onNodeWithText("Add expense").performClick()
    composeTestRule.onNodeWithText("Choose a group or person").performClick()
    tap("Just me")
    composeTestRule.onNode(hasText("Amount", substring = true) and hasSetTextAction()).performTextInput("12")
    composeTestRule.onNodeWithText("Paid by").assertDoesNotExist()
    composeTestRule.onNodeWithText("Equal").assertDoesNotExist()

    clickButton("Add expense")

    val saved = expense("General") // blank description: the category's name
    assertNull(saved.groupId)
    assertEquals(listOf(saved.paidById), saved.splits.map { it.memberId })
  }

  @Test
  fun exactSplit_showsRemaining_andBlocksSaveUntilZero() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    type("Description", "Museum")
    type("Amount (USD)", "100")
    click("Exact")
    type("Your share", "30")
    type("Sarah Chen's share", "50")
    exists("Remaining $20.00")

    clickButton("Add expense")
    assertNull(savedId)
    exists("The split has to add up to the total before you can save it")

    type("David Kim's share", "30")
    exists("Over by $10.00")
    field("David Kim's share").performTextReplacement("20")
    composeTestRule.onNodeWithText("Over by $10.00").assertDoesNotExist()
    clickButton("Add expense")
    assertEquals(savedId, expense("Museum").id)
  }

  @Test
  fun percentSplit_6040_savesBasisPoints() {
    setComposer(ExpenseComposer(groupId = "group_lahore"))
    type("Description", "Hotel")
    type("Amount (PKR)", "1000")
    click("Percent")
    type("Your percent", "60")
    exists("%: 40 left")
    type("David Kim's percent", "40")
    clickButton("Add expense")

    val saved = expense("Hotel")
    assertEquals(savedId, saved.id)
    assertEquals(SplitMethodKind.PERCENTAGE, saved.splitMethod)
    assertEquals(mapOf("user_david" to 4000L, "user_me" to 6000L), saved.splitInputs)
    assertEquals(listOf(pkr(40_000), pkr(60_000)), saved.splits.map { it.amount })
  }

  @Test
  fun sharesSplit_2to1() {
    setComposer(ExpenseComposer(groupId = "group_lahore"))
    type("Description", "Fuel")
    type("Amount (PKR)", "90")
    click("Shares")
    type("Your shares", "2")
    type("David Kim's shares", "1")
    clickButton("Add expense")

    val saved = expense("Fuel")
    assertEquals(SplitMethodKind.SHARES, saved.splitMethod)
    assertEquals(mapOf("user_david" to pkr(3000), "user_me" to pkr(6000)), saved.splits.associate { it.memberId to it.amount })
  }

  @Test
  fun pkrGroup_fromGroupDetail_usesPkr() {
    setShell()
    composeTestRule.onNode(hasText("Groups & People") and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
    // The fourth group can sit below the fold; scroll the list to it first.
    composeTestRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Lahore Visit 🇵🇰"))
    tap("Lahore Visit 🇵🇰")
    tap("Add expense in Lahore Visit 🇵🇰") // the group's floating "+"
    type("Description", "Chai")
    type("Amount (PKR)", "500")
    clickButton("Add expense")

    assertEquals(pkr(50_000), expense("Chai").total)
    assertEquals("group_lahore", expense("Chai").groupId)
  }

  @Test
  fun amountField_takesNumbersOnly_andAnEmptyAmountStaysOnForm() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    type("Description", "Taxi")
    type("Amount (USD)", "abc") // refused at the field
    clickButton("Add expense")

    exists("Enter an amount")
    assertNull(savedId)
    field("Amount (USD)").performTextReplacement("12.34")
    field("Amount (USD)").performTextReplacement("12.345") // a third decimal is refused too
    exists("12.34")
    composeTestRule.onNodeWithText("12.345").assertDoesNotExist()
  }

  @Test
  fun blankDescription_savesTheCategoryName() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    exists("Optional. Leave blank to use “General”.")
    type("Amount (USD)", "12")
    clickButton("Add expense")

    assertEquals("General", repository.expenses.value.first { it.id == savedId }.title)
  }

  @Test
  fun guestPayer_viaChip() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    type("Description", "Snacks")
    type("Amount (USD)", "40")
    // Metro redesign: small groups pick the payer from chips (a searchable picker only for big groups).
    composeTestRule.onNodeWithContentDescription("Paid by Kenji").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    clickButton("Add expense")

    assertEquals("guest_kenji", expense("Snacks").paidById)
  }

  @Test
  fun switchingMethod_withValues_asksBeforeClearing() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    type("Amount (USD)", "100")
    click("Exact")
    type("Your share", "10")
    click("Shares")

    exists("Switch split method?")
    clickButton("Switch")
    composeTestRule.onNodeWithText("Switch split method?").assertDoesNotExist()
    composeTestRule.onNode(hasText("Your shares") and hasSetTextAction()).assertExists()
    composeTestRule.onNode(hasText("10") and hasSetTextAction()).assertDoesNotExist()
  }

  @Test
  fun cancelWithChanges_asksToDiscard() {
    setComposer(ExpenseComposer(groupId = "group_tokyo"))
    type("Description", "Unsaved")
    composeTestRule.onNodeWithContentDescription("Cancel expense").performClick()
    composeTestRule.waitForIdle()
    exists("Discard this expense?")
    clickButton("Discard")

    assertTrue(cancelled)
    assertTrue(repository.expenses.value.none { it.title == "Unsaved" })
  }

  @Test
  fun edit_withReason_bumpsVersion() {
    setComposer(ExpenseComposer(expenseId = "exp_1"))
    composeTestRule.onNode(hasText("Save") and hasClickAction()).assertIsNotEnabled() // nothing changed yet
    field("Description").performTextReplacement("Sushi")

    clickButton("Save")
    exists("Say briefly why you're changing it")
    type("Reason for the change", "Shorter name")
    clickButton("Save")

    val saved = repository.expenses.value.first { it.id == "exp_1" }
    assertEquals(2, saved.version)
    assertEquals("Sushi", saved.title)
    assertTrue(cancelled) // back to the detail screen the edit was opened from
  }

  @Test
  fun edit_conflict_reviewTheirVersion_keepsReason() {
    setComposer(ExpenseComposer(expenseId = "exp_1"))
    field("Description").performTextReplacement("Sushi")
    type("Reason for the change", "Shorter name")

    // Someone else saves between load and save.
    val loaded = repository.expenses.value.first { it.id == "exp_1" }
    runBlocking { repository.updateExpense(loaded.copy(title = "Omakase"), 1, "Rename").getOrThrow() }
    clickButton("Save")

    exists("Someone else changed this expense")
    clickButton("Review their version")
    composeTestRule.onNode(hasText("Omakase") and hasSetTextAction()).assertExists()

    field("Description").performTextReplacement("Sushi")
    composeTestRule.onNode(hasText("Shorter name") and hasSetTextAction()).assertExists()
    clickButton("Save")

    assertEquals(3, repository.expenses.value.first { it.id == "exp_1" }.version)
    assertEquals("Sushi", repository.expenses.value.first { it.id == "exp_1" }.title)
  }

  @Test
  fun edit_missingExpense_explainsAndGoesBack() {
    setComposer(ExpenseComposer(expenseId = "nope"))
    exists("This expense is no longer available")
    clickButton("Go back")
    assertTrue(cancelled)
  }

  @Test
  fun edit_groupOwner_mayCorrectSomeoneElsesExpense() {
    setComposer(ExpenseComposer(expenseId = "exp_2")) // Sarah's train ticket in Alex's Tokyo group
    exists("Edit expense")
    composeTestRule.onNode(hasText("Bullet Train to Kyoto") and hasSetTextAction()).assertExists()
  }

  @Test
  fun edit_notCreatorNorOwner_showsReadOnly() {
    setComposer(ExpenseComposer(expenseId = "exp_5")) // Michael's BBQ expense in Michael's group
    exists("Only the person who added this expense or the group owner can change it")
  }

  @Test
  fun draft_survivesStateRestoration() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      ExpenseComposerScreen(ExpenseComposer(groupId = "group_tokyo"), viewModel, onSaved = { savedId = it }, onCancel = { cancelled = true })
    }
    composeTestRule.waitForIdle()
    type("Description", "Draft dinner")
    type("Amount (USD)", "100")
    click("Exact")
    type("Your share", "25")

    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasText("Draft dinner") and hasSetTextAction()).assertExists()
    composeTestRule.onNode(hasText("25") and hasSetTextAction()).assertExists()
    exists("Remaining $75.00")
    assertNull(savedId)
  }
}
