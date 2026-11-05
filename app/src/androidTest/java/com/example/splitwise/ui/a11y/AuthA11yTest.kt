package com.example.splitwise.ui.a11y

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.splitwise.data.AuthResult
import com.example.splitwise.ui.auth.CreateAccountScreen
import com.example.splitwise.ui.auth.ForgotPasswordScreen
import com.example.splitwise.ui.auth.SignInScreen
import com.example.splitwise.ui.auth.VerifyEmailScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Signed-out screens, standalone, including their validation messages. */
@RunWith(Parameterized::class)
class AuthA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    private var screen by mutableIntStateOf(0)

    private fun show(index: Int) {
        rule.runOnIdle { screen = index }
        rule.waitForIdle()
    }

    @Test
    fun authScreens() {
        launch {
            when (screen) {
                0 -> SignInScreen(
                    onSignIn = { _, _ -> AuthResult.Cancelled },
                    onGoogleSignIn = { AuthResult.Cancelled },
                    onAppleSignIn = { AuthResult.Cancelled },
                    onCreateAccount = {},
                    onForgotPassword = {},
                )
                1 -> CreateAccountScreen(
                    onSignUp = { _, _, _ -> AuthResult.Cancelled },
                    onGoogleSignIn = { AuthResult.Cancelled },
                    onAppleSignIn = { AuthResult.Cancelled },
                    onSignInInstead = {},
                )
                2 -> ForgotPasswordScreen(initialEmail = "", onSendReset = { Result.success(Unit) }, onBackToSignIn = {})
                else -> VerifyEmailScreen(
                    email = "ana@example.com",
                    onCheckVerified = { Result.success(false) },
                    onResend = { Result.success(Unit) },
                    onUseDifferentAccount = {},
                )
            }
        }
        check("Sign in")
        click("Sign in")
        check("Sign in errors")
        assertReachable("Create account")

        show(1)
        check("Create account")
        click("Create account")
        check("Create account errors")

        show(2)
        check("Reset password")
        show(3)
        check("Verify email")
    }
}
