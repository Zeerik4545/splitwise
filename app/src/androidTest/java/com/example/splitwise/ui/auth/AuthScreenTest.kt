package com.example.splitwise.ui.auth

import androidx.activity.ComponentActivity
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_apple_not_configured
import com.example.splitwise.resources.auth_continue_with_apple
import com.example.splitwise.resources.auth_error_email_invalid
import com.example.splitwise.resources.auth_error_email_required
import com.example.splitwise.resources.auth_error_name_required
import com.example.splitwise.resources.auth_error_password_required
import com.example.splitwise.resources.auth_error_password_too_short
import com.example.splitwise.resources.auth_hide_password
import com.example.splitwise.resources.auth_reset_failed
import com.example.splitwise.resources.auth_reset_sent
import com.example.splitwise.resources.auth_show_password
import com.example.splitwise.resources.auth_verify_body
import com.example.splitwise.resources.auth_verify_not_yet
import com.example.splitwise.resources.auth_verify_resend_button
import com.example.splitwise.resources.auth_verify_resend_cooldown
import com.example.splitwise.resources.auth_verify_resent
import com.example.splitwise.resources.auth_verify_use_different_account
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.model.Member
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthScreenTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val member = Member(id = "uid_1", name = "Ana", email = "ana@example.com")

    private fun str(id: StringResource, vararg args: Any) = runBlocking { getString(id, *args) }

    private fun setSignIn(
        onSignIn: suspend (String, String) -> AuthResult = { _, _ -> AuthResult.Success(member) },
        onGoogleSignIn: suspend () -> AuthResult = { AuthResult.Cancelled },
        onAppleSignIn: (suspend () -> AuthResult)? = { AuthResult.Cancelled },
    ) = rule.setContent {
        SignInScreen(onSignIn = onSignIn, onGoogleSignIn = onGoogleSignIn, onAppleSignIn = onAppleSignIn, onCreateAccount = {}, onForgotPassword = {})
    }

    // --- Sign in -------------------------------------------------------------------------------

    @Test
    fun signIn_emptySubmit_showsFieldErrorsAndDoesNotCallRepository() {
        var calls = 0
        setSignIn(onSignIn = { _, _ -> calls++; AuthResult.Success(member) })

        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithText(str(Res.string.auth_error_email_required)).assertIsDisplayed()
        rule.onNodeWithText(str(Res.string.auth_error_password_required)).assertIsDisplayed()
        assertEquals(0, calls)
    }

    @Test
    fun signIn_invalidEmail_showsError_clearedWhenEdited() {
        setSignIn()

        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("ana")
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("secret1")
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()
        rule.onNodeWithText(str(Res.string.auth_error_email_invalid)).assertIsDisplayed()

        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("@example.com")
        rule.onNodeWithText(str(Res.string.auth_error_email_invalid)).assertDoesNotExist()
    }

    @Test
    fun signIn_passwordToggle_switchesVisibilityAndLabel() {
        setSignIn()
        // Password semantics stay defined either way (driven by KeyboardType.Password), so assert
        // on the rendered text instead: masked bullets, then plain text after toggling.
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("secret1")
        rule.onNodeWithTag(AuthTags.PASSWORD).assert(hasText("•".repeat(7)))
        rule.onNodeWithContentDescription(str(Res.string.auth_show_password)).performClick()

        rule.onNodeWithContentDescription(str(Res.string.auth_hide_password)).assertIsDisplayed()
        rule.onNodeWithTag(AuthTags.PASSWORD).assert(hasText("secret1"))
    }

    @Test
    fun signIn_inFlight_disablesButtonsAndShowsProgress_thenShowsServerError() {
        val pending = CompletableDeferred<AuthResult>()
        var calls = 0
        setSignIn(onSignIn = { _, _ -> calls++; pending.await() })

        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("ana@example.com")
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("wrong-pass")
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithTag(AuthTags.SUBMIT).assertIsNotEnabled()
        rule.onNodeWithTag(AuthTags.GOOGLE).assertIsNotEnabled()
        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)
            .assertExists()
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick() // ignored while in flight
        assertEquals(1, calls)

        pending.complete(AuthResult.Error("Incorrect email or password"))
        rule.waitForIdle()

        rule.onNodeWithTag(AuthTags.FORM_MESSAGE).assertIsDisplayed()
        rule.onNodeWithText("Incorrect email or password").assertIsDisplayed()
        rule.onNodeWithTag(AuthTags.SUBMIT).assertIsEnabled()
    }

    @Test
    fun signIn_googleCancelled_showsNothing() {
        var calls = 0
        setSignIn(onGoogleSignIn = { calls++; AuthResult.Cancelled })

        rule.onNodeWithTag(AuthTags.GOOGLE).performClick()
        rule.waitForIdle()

        assertEquals(1, calls)
        rule.onNodeWithTag(AuthTags.FORM_MESSAGE).assertDoesNotExist()
        rule.onNodeWithTag(AuthTags.GOOGLE).assertIsEnabled()
    }

    @Test
    fun signIn_googleError_isShown() {
        setSignIn(onGoogleSignIn = { AuthResult.Error("Google sign-in isn't set up yet.") })

        rule.onNodeWithTag(AuthTags.GOOGLE).performClick()

        rule.onNodeWithText("Google sign-in isn't set up yet.").assertIsDisplayed()
    }

    @Test
    fun signIn_appleButton_isLabelled_andShowsItsError() {
        var calls = 0
        setSignIn(onAppleSignIn = { calls++; AuthResult.Error(str(Res.string.auth_apple_not_configured)) })

        // One button, announced by its text (the logo is decorative), the same 48dp minimum as the Google button.
        rule.onNodeWithTag(AuthTags.APPLE).performScrollTo().assertHasClickAction()
            .assert(hasText(str(Res.string.auth_continue_with_apple)))
            .assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag(AuthTags.APPLE).performClick()

        rule.onNodeWithText(str(Res.string.auth_apple_not_configured)).assertIsDisplayed()
        assertEquals(1, calls)
        rule.onNodeWithTag(AuthTags.APPLE).assertIsEnabled()
    }

    @Test
    fun signIn_appleUnavailable_hasNoAppleButton() {
        setSignIn(onAppleSignIn = null)

        rule.onNodeWithTag(AuthTags.GOOGLE).assertExists()
        rule.onNodeWithTag(AuthTags.APPLE).assertDoesNotExist()
    }

    // --- Create account ------------------------------------------------------------------------

    @Test
    fun createAccount_validatesAllFields_thenSubmits() {
        val submitted = mutableListOf<String>()
        rule.setContent {
            CreateAccountScreen(
                onSignUp = { name, email, _ -> submitted += "$name|$email"; AuthResult.Success(member) },
                onGoogleSignIn = { AuthResult.Cancelled },
                onAppleSignIn = { AuthResult.Cancelled },
                onSignInInstead = {},
            )
        }

        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("ana@example.com")
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("12345")
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()
        rule.onNodeWithText(str(Res.string.auth_error_name_required)).assertIsDisplayed()
        rule.onNodeWithText(str(Res.string.auth_error_password_too_short)).assertIsDisplayed()
        assertTrue(submitted.isEmpty())

        rule.onNodeWithTag(AuthTags.NAME).performTextInput(" Ana ")
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("6")
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()
        rule.waitForIdle()
        assertEquals(listOf("Ana|ana@example.com"), submitted)
    }

    @Test
    fun createAccount_serverError_isShown() {
        rule.setContent {
            CreateAccountScreen(
                onSignUp = { _, _, _ -> AuthResult.Error("An account with this email already exists") },
                onGoogleSignIn = { AuthResult.Cancelled },
                onAppleSignIn = { AuthResult.Cancelled },
                onSignInInstead = {},
            )
        }

        rule.onNodeWithTag(AuthTags.NAME).performTextInput("Ana")
        rule.onNodeWithTag(AuthTags.EMAIL).performTextInput("ana@example.com")
        rule.onNodeWithTag(AuthTags.PASSWORD).performTextInput("secret1")
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithText("An account with this email already exists").assertIsDisplayed()
    }

    // --- Forgot password -----------------------------------------------------------------------

    @Test
    fun forgotPassword_showsNeutralConfirmation() {
        val sentTo = mutableListOf<String>()
        rule.setContent {
            ForgotPasswordScreen(
                initialEmail = "ana@example.com",
                onSendReset = { sentTo += it; Result.success(Unit) },
                onBackToSignIn = {},
            )
        }

        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithText(str(Res.string.auth_reset_sent, "ana@example.com")).assertIsDisplayed()
        assertEquals(listOf("ana@example.com"), sentTo)
    }

    @Test
    fun forgotPassword_failure_showsGenericError() {
        rule.setContent {
            ForgotPasswordScreen(
                initialEmail = "ana@example.com",
                onSendReset = { Result.failure(IllegalStateException("There is no user record")) },
                onBackToSignIn = {},
            )
        }

        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithText(str(Res.string.auth_reset_failed)).assertIsDisplayed()
        rule.onNodeWithText("There is no user record").assertDoesNotExist()
    }

    // --- Verify email --------------------------------------------------------------------------

    private fun setVerify(
        onCheckVerified: suspend () -> Result<Boolean> = { Result.success(false) },
        onResend: suspend () -> Result<Unit> = { Result.success(Unit) },
        onUseDifferentAccount: () -> Unit = {},
    ) = rule.setContent {
        VerifyEmailScreen(
            email = "ana@example.com",
            onCheckVerified = onCheckVerified,
            onResend = onResend,
            onUseDifferentAccount = onUseDifferentAccount,
        )
    }

    @Test
    fun verifyEmail_showsAddress_andNotVerifiedYetMessage() {
        setVerify(onCheckVerified = { Result.success(false) })

        rule.onNodeWithText(str(Res.string.auth_verify_body, "ana@example.com")).assertIsDisplayed()
        rule.onNodeWithTag(AuthTags.SUBMIT).performClick()

        rule.onNodeWithText(str(Res.string.auth_verify_not_yet)).assertIsDisplayed()
    }

    @Test
    fun verifyEmail_resend_startsCooldownThenReenables() {
        var resends = 0
        setVerify(onResend = { resends++; Result.success(Unit) })

        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(AuthTags.RESEND).performClick()
        rule.mainClock.advanceTimeByFrame()

        rule.onNodeWithText(str(Res.string.auth_verify_resend_cooldown, RESEND_COOLDOWN_SECONDS)).assertExists()
        rule.onNodeWithTag(AuthTags.RESEND).assertIsNotEnabled()
        rule.onNodeWithText(str(Res.string.auth_verify_resent, "ana@example.com")).assertExists()

        repeat(RESEND_COOLDOWN_SECONDS + 1) { rule.mainClock.advanceTimeBy(1_000) }

        rule.onNodeWithText(str(Res.string.auth_verify_resend_button)).assertExists()
        rule.onNodeWithTag(AuthTags.RESEND).assertIsEnabled()
        assertEquals(1, resends)
    }

    @Test
    fun verifyEmail_useDifferentAccount_signsOut() {
        var signedOut = false
        setVerify(onUseDifferentAccount = { signedOut = true })

        rule.onNodeWithText(str(Res.string.auth_verify_use_different_account)).performClick()

        assertTrue(signedOut)
    }
}
