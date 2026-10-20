package com.example.splitwise.ui.expense

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import com.example.splitwise.ui.main.UNDO_WINDOW_MS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** M5 expense detail: explanation, history, soft delete + 30 s undo, read-only and missing states. */
class ExpenseDetailTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = DefaultSplitwiseRepository()
    private val viewModel = SplitwiseViewModel(repository)

    private val sushi = "Sushi Dinner at Shibuya" // exp_1: Alex paid $120.00, split 3 ways, created by Alex

    private fun setShell() {
        composeTestRule.setContent { AppShell(viewModel = viewModel) }
        composeTestRule.waitForIdle()
    }

    private fun setDetail(expenseId: String, onBack: () -> Unit = {}) {
        composeTestRule.setContent {
            ExpenseDetailScreen(
                expenseId = expenseId, viewModel = viewModel, onEdit = {}, onBack = onBack, openDialog = {}, showMessage = {},
            )
        }
        composeTestRule.waitForIdle()
    }

    private fun click(text: String) {
        // Menu items, dialog buttons and snackbar actions aren't inside a scrollable; scroll only when possible.
        composeTestRule.onNodeWithText(text).apply { runCatching { performScrollTo() } }.performClick()
        composeTestRule.waitForIdle()
    }

    private fun openFromActivity(title: String) {
        composeTestRule.onNode(hasText("Activity") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText(title, substring = true) and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
    }

    private fun text(value: String, substring: Boolean = false) =
        composeTestRule.onNodeWithText(value, substring = substring)

    @Test
    fun rowFromActivity_opensDetail_withSharesAndEffect() {
        setShell()
        openFromActivity(sushi)

        text("In Trip to Tokyo 🇯🇵").assertExists()
        text("Paid by You").assertExists()
        text("You paid $120.00 and your share is $40.00, so you lent $80.00").assertExists()
        text("Alex (you)").assertExists()
        text("Sarah Chen").assertExists()
        text("David Kim").assertExists()
        text("Paid $120.00").assertExists()
        text("Added by Alex").assertExists()
        text("No changes since it was added").assertExists()
        composeTestRule.onNodeWithContentDescription("More options for $sushi").assertExists()
    }

    @Test
    fun history_showsEditWithReason_andExpandableDiff() {
        runBlocking {
            val original = repository.expenses.value.first { it.id == "exp_1" }
            repository.updateExpense(original.copy(title = "Sushi dinner"), expectedVersion = 1, reason = "Fixed typo").getOrThrow()
        }
        setDetail("exp_1")

        composeTestRule.onNode(hasText("Edited by Alex · ", substring = true) and hasText("“Fixed typo”", substring = true))
            .assertExists()
        click("Show changes")
        text("Title: $sushi → Sushi dinner").assertExists()
        // Only changed fields are listed.
        text("Total:", substring = true).assertDoesNotExist()
    }

    @Test
    fun delete_confirms_thenUndoRestoresSameExpense() {
        setShell()
        openFromActivity(sushi)

        composeTestRule.onNodeWithContentDescription("More options for $sushi").performClick()
        composeTestRule.waitForIdle()
        click("Delete")
        text("Delete $sushi for $120.00?").assertExists()
        text("Balances for 3 people will change.").assertExists()

        click("Delete")
        assertTrue(repository.expenses.value.none { it.id == "exp_1" })
        text("Deleted $sushi").assertExists()
        // The detail popped back instead of showing a stale or "no access" screen.
        composeTestRule.onNodeWithContentDescription("More options for $sushi").assertDoesNotExist()

        click("Undo")
        val restored = repository.expenses.value.first { it.id == "exp_1" }
        assertEquals(3, restored.version) // created → deleted → restored: same logical expense
        assertEquals(1, repository.expenses.value.count { it.title == sushi })
    }

    @Test
    fun delete_cancel_keepsExpense() {
        setShell()
        openFromActivity(sushi)
        composeTestRule.onNodeWithContentDescription("More options for $sushi").performClick()
        composeTestRule.waitForIdle()
        click("Delete")
        click("Cancel")

        assertTrue(repository.expenses.value.any { it.id == "exp_1" })
        text("Delete $sushi for $120.00?").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("More options for $sushi").assertExists()
    }

    @Test
    fun undoSnackbar_goesAwayAfter30Seconds_andExpenseStaysDeleted() {
        setShell()
        openFromActivity(sushi)
        composeTestRule.onNodeWithContentDescription("More options for $sushi").performClick()
        composeTestRule.waitForIdle()
        click("Delete")
        click("Delete")
        text("Deleted $sushi").assertExists()

        composeTestRule.mainClock.advanceTimeBy(UNDO_WINDOW_MS + 1_000)
        composeTestRule.waitForIdle()

        text("Deleted $sushi").assertDoesNotExist()
        assertTrue(repository.expenses.value.none { it.id == "exp_1" })
    }

    @Test
    fun readOnlyUser_seesNoOverflow() {
        // exp_3: added by David in Apartment 4B, which David owns.
        setDetail("exp_3")

        // Shown in the top bar and as the page heading.
        composeTestRule.onAllNodesWithText("High-speed Fiber Internet")[0].assertExists()
        text("David Kim paid; your share is $30.00, so you owe David Kim $30.00").assertExists()
        composeTestRule.onNodeWithContentDescription("More options for High-speed Fiber Internet").assertDoesNotExist()
    }

    @Test
    fun missingExpense_showsUnavailableState_withBack() {
        var backs = 0
        setDetail("exp_missing", onBack = { backs++ })

        text("This expense isn't available anymore").assertExists()
        click("Back")
        assertEquals(1, backs)
    }

    @Test
    fun missingExpense_whileLedgerLoading_showsLoading() {
        repository.setSyncStateForTest(SyncState.Loading)
        setDetail("exp_missing")

        composeTestRule.onNodeWithContentDescription("Loading").assertExists()
        text("This expense isn't available anymore").assertDoesNotExist()
        assertNull(viewModel.findExpense("exp_missing"))
    }
}
