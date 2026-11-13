package com.example.splitwise.ui.account

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.settings.ThemeMode
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.AppShell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Account hub and its sub-screens inside [AppShell], on the in-memory repository. */
class AccountScreensTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val repository = DefaultSplitwiseRepository()
    private val viewModel = SplitwiseViewModel(repository)
    private val preferences = AppPreferences()

    private fun openAccount(row: String? = null) {
        rule.setContent { CompositionLocalProvider(LocalAppPreferences provides preferences) { AppShell(viewModel = viewModel) } }
        tab("Account")
        if (row != null) click(row)
    }

    private fun tab(label: String) {
        rule.onNode(hasText(label) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun field(label: String) = rule.onNode(hasText(label) and hasSetTextAction())

    private fun click(text: String, scroll: Boolean = true) {
        val node = rule.onNodeWithText(text)
        if (scroll) node.performScrollTo()
        node.performClick()
        rule.waitForIdle()
    }

    @Test
    fun profile_editName() {
        openAccount("Profile")
        rule.onNodeWithText("Email verified").assertExists()
        field("Display name").performTextReplacement("  Alexandra ")
        click("Save")
        assertEquals("Alexandra", repository.currentUser.value?.name)
    }

    @Test
    fun profile_phoneNumber_savesPrivately_andRefusesOneAnotherAccountUses() {
        openAccount("Profile")
        rule.onNodeWithText("Friends who have your number can find you on Bill Buddy. It isn't shown to anyone.").assertExists()

        // Sara Malik (sample data) already uses this number.
        field("Phone number").performTextReplacement("+92 300 1234567")
        click("Save")
        rule.onNodeWithText("This number is already used by another account.").assertExists()
        assertNull(runBlocking { repository.loadPhone().getOrThrow() })

        field("Phone number").performTextReplacement("+44 7700 900123")
        click("Save")
        assertEquals("+447700900123", runBlocking { repository.loadPhone().getOrThrow() })
        assertEquals("Alex", runBlocking { repository.findUserByPhone("+447700900123").getOrThrow() }?.name)

        // Cleared: nobody finds them by it any more.
        field("Phone number").performTextReplacement("")
        click("Save")
        assertNull(runBlocking { repository.findUserByPhone("+447700900123").getOrThrow() })
    }

    @Test
    fun profile_blankNameShowsErrorAndCannotSave() {
        openAccount("Profile")
        field("Display name").performTextReplacement("   ")
        rule.onNodeWithText("Enter a name of 1 to 100 characters").assertExists()
        rule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun defaultCurrency_preselectsInNewGroupComposer() {
        openAccount("Default currency")
        click("EUR")
        assertEquals("EUR", repository.currentUser.value?.defaultCurrency)

        rule.onNodeWithContentDescription("Back").performClick()
        tab("Groups & People")
        click("New group", scroll = false)
        rule.onNodeWithText("EUR").assertExists()
    }

    @Test
    fun appearance_themeSwitchUpdatesPreference() {
        openAccount("Appearance")
        click("Dark")
        assertEquals(ThemeMode.DARK, preferences.themeMode.value)
        click("Light")
        assertEquals(ThemeMode.LIGHT, preferences.themeMode.value)
        rule.onNodeWithText("Follows your device language").assertExists()
    }

    @Test
    fun security_wrongCurrentPasswordShowsError_correctOneChanges() {
        openAccount("Security")
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("wrong-password")
        fields[1].performTextReplacement("newpass456")
        fields[2].performTextReplacement("newpass456")
        click("Change password")
        rule.onNodeWithText("The current password is incorrect").assertExists()

        fields[0].performTextReplacement(DefaultSplitwiseRepository.INITIAL_PASSWORD)
        click("Change password")
        rule.onNodeWithText("The current password is incorrect").assertDoesNotExist()
        rule.onNodeWithText("This device").assertExists()
    }

    @Test
    fun security_googleOnlyAccountHasNoPasswordForm() {
        repository.setGoogleOnlyForTest(true)
        openAccount("Security")
        rule.onNodeWithText("You sign in with Google").assertExists()
        rule.onNodeWithText("Change password").assertDoesNotExist()
        rule.onNodeWithText("Signed in with Google").assertExists()
    }

    @Test
    fun security_signOutOfThisDevice() {
        openAccount("Security")
        click("Sign out of this device")
        assertNull(repository.currentUser.value)
    }

    @Test
    fun privacy_showsCopyAndDisabledComingSoonActions() {
        openAccount("Privacy & data")
        rule.onNodeWithText("Who can see your profile").assertExists()
        rule.onNodeWithText("Any signed-in user can read profile records", substring = true).assertExists()
        rule.onNodeWithText("Deleted expenses").assertExists()
        rule.onNodeWithText("Stored on this device").assertExists()
        rule.onNodeWithText("Export my data (Coming soon)").assertIsNotEnabled()
        rule.onNodeWithText("Delete my account (Coming soon)").assertIsNotEnabled()
    }

    @Test
    fun hub_signOutStillWorks() {
        openAccount()
        click("Sign out")
        assertNull(repository.currentUser.value)
    }
}
