package com.example.splitwise.ui.sync

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.expense.ExpenseDetailScreen
import com.example.splitwise.ui.main.AppShell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** M8 with the fake set offline: offline banner, online-only edit, "Waiting to sync", "Couldn't sync" actions. */
class OfflineUiTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val repository = DefaultSplitwiseRepository().apply { setOnlineForTest(false) }
    private val viewModel = SplitwiseViewModel(repository)

    private val sushi = "Sushi Dinner at Shibuya" // exp_1, created by the signed-in user
    private val coffee = Expense(
        id = newId(), groupId = null, title = "Flat white", total = Money(450, Currencies.USD), paidById = "user_me",
        splits = listOf(Split("user_me", Money(225, Currencies.USD)), Split("user_sarah", Money(225, Currencies.USD))),
    )

    private fun setShell() {
        rule.setContent { AppShell(viewModel = viewModel) }
        rule.waitForIdle()
    }

    private fun openActivity() {
        rule.onNode(hasText("Activity") and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    @Test
    fun offlineBanner_showsLastSyncOrWaitingForFirstSync() {
        setShell()
        rule.onAllNodesWithText("You're offline", substring = true).onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("Last synced", substring = true).onFirst().assertIsDisplayed()

        repository.setSyncStateForTest(SyncState.Synced(fromCache = true, lastSyncedAt = null))
        rule.waitForIdle()
        rule.onAllNodesWithText("Waiting for first sync", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun editAndDelete_areDisabledOfflineWithAnExplanation() {
        rule.setContent {
            ExpenseDetailScreen(expenseId = "exp_1", viewModel = viewModel, onEdit = {}, onBack = {}, openDialog = {}, showMessage = {})
        }
        rule.onNodeWithText("You're offline. Editing needs a connection.").assertIsDisplayed()
        rule.onNodeWithContentDescription("More options for $sushi").performClick()
        rule.onNodeWithContentDescription("Edit $sushi expense").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Delete $sushi expense").assertIsNotEnabled()
    }

    @Test
    fun queuedCreate_showsWaitingToSync_untilBackOnline() {
        runBlocking { assertTrue(repository.addExpense(coffee).isSuccess) }
        setShell()
        openActivity()
        rule.onAllNodesWithText("Flat white").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("Waiting to sync").onFirst().assertIsDisplayed()

        repository.setOnlineForTest(true)
        rule.waitForIdle()
        rule.onNodeWithText("Waiting to sync").assertDoesNotExist()
    }

    @Test
    fun rejectedCreate_offersEditAndRetry() {
        runBlocking { repository.addExpense(coffee) }
        repository.rejectPendingForTest(coffee.id)
        setShell()

        rule.onNodeWithText("Couldn't sync").assertIsDisplayed()
        rule.onNodeWithText("Expense “Flat white” wasn't saved").assertIsDisplayed()
        rule.onNodeWithText("Edit and retry").performClick()
        rule.waitForIdle()

        // The composer reopens prefilled, with the reason above the form.
        rule.onNodeWithContentDescription("Cancel expense").assertIsDisplayed()
        rule.onAllNodesWithText("Flat white", substring = true).onFirst().assertExists()
        rule.onNodeWithText("The server didn't accept this expense. Check the details and save again.").assertExists()
    }

    @Test
    fun rejectedCreate_canBeDiscarded() {
        runBlocking { repository.addExpense(coffee) }
        repository.rejectPendingForTest(coffee.id)
        setShell()

        rule.onNodeWithText("Discard").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Couldn't sync").assertDoesNotExist()
        assertTrue(repository.rejectedWrites.value.isEmpty())
    }
}
