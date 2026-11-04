package com.example.splitwise.ui.account

import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.data.DELETED_USER_NAME
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Account > Privacy & data > Delete account inside [AppShell], on the in-memory repository (docs/PLAN.md M9). */
class DeleteAccountFlowTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val repository = DefaultSplitwiseRepository()
    private val viewModel = SplitwiseViewModel(repository)

    /** Sara (sample data) has no open balances; Alex, the default user, has several. */
    private val sara = "sara.malik@test.dev"

    private fun openDeleteAccount(google: GoogleIdTokenProvider = GoogleIdTokenProvider { GoogleTokenResult.Cancelled }) {
        rule.setContent { CompositionLocalProvider(LocalGoogleIdTokenProvider provides google) { AppShell(viewModel = viewModel) } }
        rule.onNode(hasText("Account") and hasClickAction()).performClick()
        rule.waitForIdle()
        click("Privacy & data")
        click("Delete account")
    }

    /**
     * Activates it as TalkBack does (A11yChecks.click): a button scrolled just into view can sit under the floating
     * tab bar, where a touch would land on the bar.
     */
    private fun click(text: String, scroll: Boolean = true) {
        val node = rule.onNode(hasText(text) and hasClickAction())
        if (scroll) node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** "Delete my account", then the dialog's "Delete". */
    private fun deleteAndConfirm() {
        click("Delete my account")
        rule.onNodeWithText("Delete your account?").assertExists()
        click("Delete", scroll = false)
    }

    @Test
    fun openBalances_areListed_andThereIsNoWayToContinue() {
        openDeleteAccount()
        rule.onNodeWithText("What is deleted").assertExists()
        rule.onNodeWithText("What stays for other people").assertExists()
        rule.onNodeWithText("Settle up first").assertExists()
        assertTrue(rule.onAllNodesWithText("owe", substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("Delete my account").assertDoesNotExist()
        rule.onNodeWithText("Confirm it's you").assertDoesNotExist()
        assertEquals("Alex", repository.currentUser.value?.name)
    }

    @Test
    fun password_wrongOneIsRefused_rightOneDeletesAndSignsOut() {
        runBlocking { repository.signIn(sara, "any-password") }
        val saraId = repository.currentUser.value!!.id
        openDeleteAccount()
        rule.onNodeWithText("Settle up first").assertDoesNotExist()

        rule.onNode(hasText("Password") and hasSetTextAction()).performTextReplacement("wrong-password")
        deleteAndConfirm()
        rule.onNodeWithText("The password is incorrect").assertExists()
        assertEquals(saraId, repository.currentUser.value?.id)

        rule.onNode(hasText("Password") and hasSetTextAction()).performTextReplacement(DefaultSplitwiseRepository.INITIAL_PASSWORD)
        deleteAndConfirm()
        assertNull(repository.currentUser.value)
        assertEquals(DELETED_USER_NAME, repository.getMember(saraId)?.name)
    }

    @Test
    fun cancellingTheDialog_deletesNothing() {
        runBlocking { repository.signIn(sara, "any-password") }
        openDeleteAccount()
        rule.onNode(hasText("Password") and hasSetTextAction()).performTextReplacement(DefaultSplitwiseRepository.INITIAL_PASSWORD)
        click("Delete my account")
        click("Cancel", scroll = false)
        assertEquals("Sara Malik", repository.currentUser.value?.name)
    }

    @Test
    fun google_reauthsWithGoogle_thenDeletes() {
        runBlocking { repository.signInWithGoogle(sara) }
        // Fake convention: the token is the Google account's email.
        openDeleteAccount(google = GoogleIdTokenProvider { GoogleTokenResult.Success(sara) })
        rule.onNodeWithText("You'll confirm with your Google account.").assertExists()
        deleteAndConfirm()
        assertNull(repository.currentUser.value)
    }
}
