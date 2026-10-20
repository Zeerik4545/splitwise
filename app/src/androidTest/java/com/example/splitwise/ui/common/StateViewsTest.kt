package com.example.splitwise.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.format.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StateViewsTest {

    @get:Rule val rule = createComposeRule()

    private var retries = 0
    private var backs = 0

    private fun show(state: SyncState, isEmpty: Boolean = false) {
        rule.setContent {
            MaterialTheme {
                SyncStateContainer(
                    syncState = state,
                    isEmpty = isEmpty,
                    onRetry = { retries++ },
                    onPermissionLost = { backs++ },
                    empty = { Text(EMPTY) },
                    content = { Text(CONTENT) },
                )
            }
        }
    }

    @Test
    fun loading_showsProgressOnly() {
        show(SyncState.Loading)
        rule.onNodeWithContentDescription("Loading").assertIsDisplayed()
        rule.onNodeWithText(CONTENT).assertDoesNotExist()
        rule.onNodeWithText(EMPTY).assertDoesNotExist()
    }

    @Test
    fun failed_showsMessage_andRetryInvokesCallback() {
        show(SyncState.Failed("Couldn't load groups", permissionDenied = false))
        rule.onNodeWithText("Couldn't load groups").assertIsDisplayed()
        rule.onNodeWithText(CONTENT).assertDoesNotExist()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun permissionDenied_showsPermissionLost_andGoBackInvokesCallback() {
        show(SyncState.Failed("PERMISSION_DENIED", permissionDenied = true))
        rule.onNodeWithText("You no longer have access", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Try again").assertDoesNotExist()
        rule.onNodeWithText("Go back").performClick()
        assertEquals(1, backs)
        assertEquals(0, retries)
    }

    @Test
    fun syncedEmpty_showsEmptySlot() {
        show(SyncState.Synced(fromCache = false, lastSyncedAt = null), isEmpty = true)
        rule.onNodeWithText(EMPTY).assertIsDisplayed()
        rule.onNodeWithText(CONTENT).assertDoesNotExist()
        rule.onNodeWithText("offline", substring = true).assertDoesNotExist()
    }

    @Test
    fun syncedOnline_showsContentWithoutBanner() {
        show(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L))
        rule.onNodeWithText(CONTENT).assertIsDisplayed()
        rule.onNodeWithText("offline", substring = true).assertDoesNotExist()
    }

    @Test
    fun syncedFromCache_showsBannerAboveContent_withLastSync() {
        val ts = 1_760_985_420_000L
        show(SyncState.Synced(fromCache = true, lastSyncedAt = ts))
        val banner = rule.onNodeWithText("You're offline", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Last synced ${Formatters.dateTime(ts)}", substring = true).assertIsDisplayed()
        val content = rule.onNodeWithText(CONTENT).assertIsDisplayed()
        assertTrue(banner.getUnclippedBoundsInRoot().bottom <= content.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun syncedFromCache_withoutTimestamp_omitsLastSynced() {
        show(SyncState.Synced(fromCache = true, lastSyncedAt = null))
        rule.onNodeWithText("You're offline", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Last synced", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Waiting for first sync", substring = true).assertIsDisplayed()
    }

    @Test
    fun emptyState_actionInvokesCallback() {
        var clicks = 0
        rule.setContent {
            MaterialTheme {
                EmptyState(title = "No groups yet", body = "Create one to start splitting.", actionLabel = "Create group", onAction = { clicks++ })
            }
        }
        rule.onNodeWithText("No groups yet").assertIsDisplayed()
        rule.onNodeWithText("Create one to start splitting.").assertIsDisplayed()
        rule.onNodeWithText("Create group").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun emptyState_withoutAction_hasNoButton() {
        rule.setContent { MaterialTheme { EmptyState(title = "Nothing here", body = "Body") } }
        rule.onNodeWithText("Nothing here").assertIsDisplayed()
        rule.onNodeWithText("Create group").assertDoesNotExist()
    }

    private companion object {
        const val EMPTY = "EMPTY_SLOT"
        const val CONTENT = "CONTENT_SLOT"
    }
}
