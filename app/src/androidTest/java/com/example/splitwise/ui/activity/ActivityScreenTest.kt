package com.example.splitwise.ui.activity

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** M7: the Activity timeline (headers, filters, search, deleted, paging) and global search, via [AppShell]. */
class ActivityScreenTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = DefaultSplitwiseRepository()
    private val viewModel = SplitwiseViewModel(repository)

    private val sushi = "Sushi Dinner at Shibuya" // Trip to Tokyo, USD, 2 days ago
    private val ribs = "BBQ Ribs & Grill Charcoal" // Weekend BBQ, USD, today
    private val foodStreet = "Food Street Dinner" // Lahore Visit, PKR, 6 days ago

    private fun setShell() {
        composeTestRule.setContent { AppShell(viewModel = viewModel) }
        composeTestRule.waitForIdle()
    }

    private fun openActivity() {
        composeTestRule.onNode(hasText("Activity") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
    }

    /**
     * The activity list is lazy: rows further down aren't composed, so `performScrollTo` can't reach
     * them. Ask each lazy container to scroll until a node matches (no-op when nothing scrolls there).
     */
    private fun scrollToInList(matcher: SemanticsMatcher) {
        composeTestRule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices.forEach { i ->
            runCatching { composeTestRule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(matcher) }
        }
        composeTestRule.waitForIdle()
    }

    /**
     * Taps the first node matching [matcher] that is actually on screen. The same label can appear
     * twice (e.g. "Clear filters" in the empty state and, scrolled out of view, at the end of the
     * filter chip row), and off-screen copies report zero-size bounds that can't receive touches.
     */
    private fun clickVisible(matcher: SemanticsMatcher) {
        val nodes = composeTestRule.onAllNodes(matcher)
        nodes.fetchSemanticsNodes().indices.forEach { i -> runCatching { nodes[i].performScrollTo() } }
        composeTestRule.waitForIdle()
        val index = nodes.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
        check(index >= 0) { "No visible node matches $matcher" }
        nodes[index].performClick()
        composeTestRule.waitForIdle()
    }

    private fun click(text: String) {
        scrollToInList(hasText(text))
        clickVisible(hasText(text))
    }

    private fun clickChip(text: String) = clickVisible(hasText(text) and hasClickAction())

    private fun exists(text: String, substring: Boolean = true) =
        composeTestRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    private fun search(text: String) {
        composeTestRule.onNode(hasSetTextAction()).performTextInput(text)
        composeTestRule.waitForIdle()
    }

    private fun addExpense(title: String, timestamp: Long = System.currentTimeMillis(), groupId: String = "group_tokyo") = runBlocking {
        repository.addExpense(
            Expense(
                id = newId(), groupId = groupId, title = title, total = Money(1_000, Currencies.USD), paidById = "user_me",
                splits = listOf(Split("user_me", Money(500, Currencies.USD)), Split("user_david", Money(500, Currencies.USD))),
                timestamp = timestamp,
            ),
        ).getOrThrow()
    }

    @Test
    fun timeline_isGroupedUnderTodayAndYesterdayHeaders() {
        addExpense("Fresh coffee")
        setShell()
        openActivity()

        composeTestRule.onNodeWithText("Today").assertExists()
        composeTestRule.onNodeWithText("Yesterday").assertExists() // Bullet Train to Kyoto, 24 h ago
        composeTestRule.onNodeWithText("Fresh coffee", substring = true).assertExists()
    }

    @Test
    fun typeFilter_narrowsToPayments_andShowsNoMatchesState() {
        setShell()
        openActivity()
        clickChip("Payments") // no payments in the sample data

        composeTestRule.onNodeWithText("No matches").assertExists()
        click("Clear filters")
        composeTestRule.onNodeWithText(sushi, substring = true).assertExists()
    }

    @Test
    fun groupFilter_keepsOnlyThatGroup() {
        setShell()
        openActivity()
        clickChip("Group or person")
        click("Trip to Tokyo 🇯🇵")

        composeTestRule.onNodeWithText(sushi, substring = true).assertExists()
        assertTrue(!exists(ribs))
        assertTrue(!exists(foodStreet))
    }

    @Test
    fun currencyFilter_keepsOnlyThatCurrency() {
        setShell()
        openActivity()
        clickChip("Currency")
        click("PKR")

        composeTestRule.onNodeWithText(foodStreet, substring = true).assertExists()
        assertTrue(!exists(sushi))
    }

    @Test
    fun search_matchesTitleAndGroupName() {
        setShell()
        openActivity()
        search("grill")
        composeTestRule.onNodeWithText(ribs, substring = true).assertExists()
        assertTrue(!exists(sushi))

        composeTestRule.onNodeWithContentDescription("Clear search").performClick()
        search("lahore")
        composeTestRule.onNodeWithText(foodStreet, substring = true).assertExists()
        assertTrue(!exists(ribs))
    }

    @Test
    fun deletedExpense_staysVisibleWithDeletedStatus_andOpensInfoNotEditFlow() {
        setShell()
        runBlocking { repository.deleteExpense("exp_1").getOrThrow() }
        composeTestRule.waitForIdle()
        openActivity()

        // Row carries the status badge (the type chip says "Deleted" too, hence two matches).
        composeTestRule.onNode(hasText(sushi, substring = true) and hasClickAction()).assertExists()
        assertTrue(composeTestRule.onAllNodesWithText("Deleted", substring = false).fetchSemanticsNodes().size >= 2)

        composeTestRule.onNode(hasText(sushi, substring = true) and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Deleted expense").assertExists()
        composeTestRule.onNodeWithText("It no longer counts toward balances", substring = true).assertExists()
        click("Close")
        composeTestRule.onNodeWithText("Deleted expense").assertDoesNotExist()
    }

    @Test
    fun deletedTypeFilter_showsOnlyDeleted() {
        setShell()
        runBlocking { repository.deleteExpense("exp_1").getOrThrow() }
        composeTestRule.waitForIdle()
        openActivity()
        clickChip("Deleted")

        composeTestRule.onNodeWithText(sushi, substring = true).assertExists()
        assertTrue(!exists(ribs))
    }

    @Test
    fun filtersAndSearch_surviveOpeningADetailAndComingBack() {
        setShell()
        openActivity()
        clickChip("Currency")
        click("USD")
        search("sushi")

        composeTestRule.onNode(hasText(sushi, substring = true) and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("sushi").assertExists() // search text kept
        composeTestRule.onNodeWithText(sushi, substring = true).assertExists()
        assertTrue(!exists(ribs))
        composeTestRule.onNodeWithText("Clear filters").assertExists() // USD filter kept
    }

    @Test
    fun loadMore_revealsTheNextPage() {
        val now = System.currentTimeMillis()
        repeat(60) { addExpense("Bulk item $it", timestamp = now - it * 1_000L) }
        setShell()
        openActivity()

        scrollToInList(hasText("Load more"))
        composeTestRule.onNodeWithText("Load more").assertExists()
        assertTrue(!exists("Food Street Dinner")) // oldest, beyond the first 50
        click("Load more")

        composeTestRule.onNodeWithText("Load more").assertDoesNotExist()
        scrollToInList(hasText(foodStreet, substring = true))
        composeTestRule.onNodeWithText(foodStreet, substring = true).assertExists()
    }

    @Test
    fun globalSearch_findsGroupPersonAndExpense_andOpensThem() {
        setShell()

        // Group
        openSearch()
        search("Tokyo")
        composeTestRule.onNodeWithText("Groups").assertExists()
        click("Trip to Tokyo 🇯🇵")
        composeTestRule.onNodeWithText("Your balance in", substring = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Back").performClick() // search -> overview
        composeTestRule.waitForIdle()

        // Person
        openSearch()
        search("Sarah")
        composeTestRule.onNodeWithText("People").assertExists()
        click("sarah.chen@example.com")
        composeTestRule.onNodeWithText("Balance with Sarah Chen").assertExists()
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()

        // Expense
        openSearch()
        search("Shibuya")
        composeTestRule.onNode(hasText(sushi, substring = true) and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No changes since it was added").assertExists()
    }

    private fun openSearch() {
        composeTestRule.onNodeWithContentDescription("Search everything").performClick()
        composeTestRule.waitForIdle()
    }
}
