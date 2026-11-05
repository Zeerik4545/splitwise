package com.example.splitwise.ui.auth

import androidx.activity.ComponentActivity
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.example.splitwise.AuthNavigation
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_back_to_sign_in
import com.example.splitwise.resources.auth_create_account_link
import com.example.splitwise.resources.auth_forgot_password
import com.example.splitwise.resources.auth_reset_sent
import com.example.splitwise.resources.auth_reset_title
import com.example.splitwise.resources.auth_restoring_session
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.model.Member
import org.junit.Rule
import org.junit.Test

class AuthNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val member = Member(id = "uid_1", name = "Ana", email = "ana@example.com")

    private fun str(id: StringResource, vararg args: Any) = runBlocking { getString(id, *args) }

    // --- Session gate --------------------------------------------------------------------------

    @Test
    fun sessionGate_followsSessionState() {
        var state by mutableStateOf<SessionState>(SessionState.Restoring)
        rule.setContent {
            SessionGate(
                sessionState = state,
                signedOut = { Text("signed-out content") },
                unverified = { Text("verify ${it.member.email}") },
                signedIn = { Text("main content") },
            )
        }

        // Restoring: launch screen only, never the sign-in UI.
        rule.onNodeWithContentDescription(str(Res.string.auth_restoring_session)).assertIsDisplayed()
        rule.onNodeWithText("signed-out content").assertDoesNotExist()

        state = SessionState.SignedOut
        rule.onNodeWithText("signed-out content").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(Res.string.auth_restoring_session)).assertDoesNotExist()

        state = SessionState.SignedIn(member, isEmailVerified = false)
        rule.onNodeWithText("verify ana@example.com").assertIsDisplayed()
        rule.onNodeWithText("main content").assertDoesNotExist()

        state = SessionState.SignedIn(member, isEmailVerified = true)
        rule.onNodeWithText("main content").assertIsDisplayed()
        rule.onNodeWithText("verify ana@example.com").assertDoesNotExist()
    }

    // --- Auth routes ---------------------------------------------------------------------------

    private fun setAuthNavigation() = rule.setContent {
        AuthNavigation(
            onSignIn = { _, _ -> AuthResult.Error("unused") },
            onSignUp = { _, _, _ -> AuthResult.Error("unused") },
            onGoogleSignIn = { AuthResult.Cancelled },
            onAppleSignIn = { AuthResult.Cancelled },
            onSendPasswordReset = { Result.success(Unit) },
        )
    }

    @Test
    fun signIn_toCreateAccount_systemBackReturnsToSignIn() {
        setAuthNavigation()
        rule.onNodeWithTag(AuthTags.NAME).assertDoesNotExist()

        rule.onNodeWithText(str(Res.string.auth_create_account_link)).performClick()
        rule.onNodeWithTag(AuthTags.NAME).assertIsDisplayed()

        Espresso.pressBack()
        rule.onNodeWithTag(AuthTags.NAME).assertDoesNotExist()
        rule.onNodeWithText(str(Res.string.auth_forgot_password)).assertIsDisplayed()
    }

    @Test
    fun signIn_toForgotPassword_prefillsEmail_confirmsNeutrally_andGoesBack() {
        setAuthNavigation()

        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("ana@example.com")
        rule.onNodeWithText(str(Res.string.auth_forgot_password)).performClick()
        rule.onNodeWithText(str(Res.string.auth_reset_title)).assertIsDisplayed()

        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()
        rule.onNodeWithText(str(Res.string.auth_reset_sent, "ana@example.com")).assertIsDisplayed()

        rule.onNodeWithText(str(Res.string.auth_back_to_sign_in)).performClick()
        rule.onNodeWithText(str(Res.string.auth_forgot_password)).assertIsDisplayed()
    }
}
