package com.example.splitwise.ui.auth

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.model.Member
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun authScreen_showsLoginAndSignUpTabs() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        composeTestRule.onNodeWithText("Splitwise").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_tab_login").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_tab_signup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_email_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_password_field").assertIsDisplayed()
    }

    @Test
    fun authScreen_emptyFields_showsError() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        // Tap Log In button without typing
        composeTestRule.onNodeWithTag("auth_submit_button").performClick()

        // Should display required email error
        composeTestRule.onNodeWithText("Please enter your email address").assertIsDisplayed()
    }

    @Test
    fun authScreen_invalidEmail_showsError() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        composeTestRule.onNodeWithTag("auth_email_field").performTextInput("notanemail")
        composeTestRule.onNodeWithTag("auth_submit_button").performClick()

        composeTestRule.onNodeWithText("Please enter a valid email address").assertIsDisplayed()
    }

    @Test
    fun authScreen_signUpTab_showsFullNameField() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        // Switch to Sign Up tab
        composeTestRule.onNodeWithTag("auth_tab_signup").performClick()

        composeTestRule.onNodeWithTag("auth_name_field").assertIsDisplayed()
        composeTestRule.onNodeWithText("Create Account & Sign Up").assertIsDisplayed()
    }

    @Test
    fun authScreen_signUpTab_shortPassword_showsError() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        composeTestRule.onNodeWithTag("auth_tab_signup").performClick()
        composeTestRule.onNodeWithTag("auth_name_field").performTextInput("Alex Rivera")
        composeTestRule.onNodeWithTag("auth_email_field").performTextInput("alex@example.com")
        composeTestRule.onNodeWithTag("auth_password_field").performTextInput("123")
        composeTestRule.onNodeWithTag("auth_submit_button").performClick()

        composeTestRule.onNodeWithText("Password must be at least 6 characters").assertIsDisplayed()
    }

    @Test
    fun authScreen_passwordToggle_changesContentDescription() {
        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { _, _ -> AuthResult.Error("Not needed") }
            )
        }

        // Initially password is hidden
        composeTestRule.onNodeWithContentDescription("Show password").assertIsDisplayed()

        // Tap toggle
        composeTestRule.onNodeWithContentDescription("Show password").performClick()

        // Now toggle should say Hide password
        composeTestRule.onNodeWithContentDescription("Hide password").assertIsDisplayed()
    }

    @Test
    fun authScreen_validLogin_invokesOnSignInCallback() {
        val capturedEmail = CompletableDeferred<String>()
        val capturedPassword = CompletableDeferred<String>()

        composeTestRule.setContent {
            AuthScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("Not needed") },
                onSignIn = { email, pass ->
                    capturedEmail.complete(email)
                    capturedPassword.complete(pass)
                    AuthResult.Success(
                        Member(
                            id = "u1",
                            name = "Test",
                            email = email,
                            avatarColorHex = 0xFF155EEF,
                            isCurrentUser = true
                        )
                    )
                }
            )
        }

        composeTestRule.onNodeWithTag("auth_email_field").performTextInput("user@test.com")
        composeTestRule.onNodeWithTag("auth_password_field").performTextInput("password123")

        composeTestRule.onNodeWithTag("auth_submit_button").performClick()

        composeTestRule.waitForIdle()
        assertTrue(capturedEmail.isCompleted)
        assertEquals("user@test.com", capturedEmail.getCompleted())
        assertEquals("password123", capturedPassword.getCompleted())
    }
}
