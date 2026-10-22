package com.example.splitwise.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The iOS-style swipe row on its own: open, close, full swipe, one open per list, TalkBack, RTL. */
class SwipeActionsRowTest {

    @get:Rule val rule = createComposeRule()

    private val deleted = mutableListOf<String>()

    private fun setRows(direction: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                val state = rememberSwipeActionsState()
                LazyColumn(Modifier.fillMaxSize().closeSwipeActionsOnOutsideTouch(state)) {
                    items(listOf("a", "b"), key = { it }) { name ->
                        SwipeActionsRow(name, state, listOf(SwipeAction("Delete", "Delete $name", Color.Red) { deleted += name })) {
                            Text("Row $name", Modifier.fillMaxWidth().padding(16.dp))
                        }
                    }
                    item { Text("Elsewhere", Modifier.fillMaxWidth().padding(16.dp)) }
                }
            }
        }
    }

    private fun row(name: String) = rule.onNodeWithText("Row $name")
    private fun deleteButton(name: String) = rule.onNode(hasContentDescription("Delete $name") and hasClickAction())

    /** Past half the 80dp button, well short of 60% of the row. */
    private fun open(name: String) = row(name).performTouchInput { swipeLeft(endX = right - 120.dp.toPx()) }

    @Test
    fun pastHalfTheButton_opens_andTappingDeleteDeletes() {
        setRows()
        open("a")
        deleteButton("a").assertExists()
        assertTrue(deleted.isEmpty())

        deleteButton("a").performClick()
        assertEquals(listOf("a"), deleted)
    }

    @Test
    fun shortSwipe_springsClosed() {
        setRows()
        row("a").performTouchInput { swipeLeft(endX = right - 30.dp.toPx()) }
        deleteButton("a").assertDoesNotExist()
    }

    @Test
    fun fullSwipe_deletesAtOnce() {
        setRows()
        row("a").performTouchInput { swipeLeft() }
        rule.waitUntil(2_000) { deleted == listOf("a") }
    }

    @Test
    fun oneOpenPerList_tapOnTheRowOrElsewhereCloses() {
        setRows()
        open("a")
        row("a").performClick() // closes, does nothing else
        deleteButton("a").assertDoesNotExist()

        open("a")
        open("b")
        deleteButton("a").assertDoesNotExist()
        deleteButton("b").assertExists()

        rule.onNodeWithText("Elsewhere").performClick()
        deleteButton("b").assertDoesNotExist()
        assertTrue(deleted.isEmpty())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun talkBack_deletesThroughTheRowsCustomAction() {
        setRows()
        row("a").performCustomAccessibilityActionWithLabel("Delete a")
        assertEquals(listOf("a"), deleted)
    }

    @Test
    fun rtl_swipesTowardTheStart_andRevealsOnTheLeft() {
        setRows(LayoutDirection.Rtl)
        row("a").performTouchInput { swipeLeft(endX = right - 120.dp.toPx()) }
        deleteButton("a").assertDoesNotExist()

        row("a").performTouchInput { swipeRight(endX = left + 120.dp.toPx()) }
        val button = deleteButton("a").fetchSemanticsNode().boundsInRoot
        val rowBounds = row("a").fetchSemanticsNode().boundsInRoot
        assertTrue("button at the row's left: $button in $rowBounds", button.left - rowBounds.left < 1f)
    }
}
