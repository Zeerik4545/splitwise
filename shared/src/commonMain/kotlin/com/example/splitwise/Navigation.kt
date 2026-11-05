package com.example.splitwise

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.auth.AuthViewModel
import com.example.splitwise.ui.auth.CreateAccountScreen
import com.example.splitwise.ui.auth.ForgotPasswordScreen
import com.example.splitwise.ui.auth.SessionGate
import com.example.splitwise.ui.auth.SignInScreen
import com.example.splitwise.ui.auth.VerifyEmailScreen
import com.example.splitwise.ui.main.AppShell
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_apple_not_configured
import com.example.splitwise.resources.auth_google_not_configured

/**
 * [joinToken]: a group join link to answer once signed in; [onJoinHandled] clears it.
 * [openLink]: a tapped notification's screen to open once signed in; [onOpenHandled] clears it.
 */
@Composable
fun MainNavigation(
  repository: SplitwiseRepository,
  googleIdTokenProvider: GoogleIdTokenProvider,
  appleSignInProvider: AppleSignInProvider,
  joinToken: String? = null,
  onJoinHandled: () -> Unit = {},
  openLink: NavKey? = null,
  onOpenHandled: () -> Unit = {},
) {
  val authViewModel = viewModel<AuthViewModel> { AuthViewModel(repository) }
  val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()
  val notConfiguredMessage = stringResource(Res.string.auth_google_not_configured)
  val onGoogleSignIn: suspend () -> AuthResult = {
    authViewModel.signInWithGoogle(googleIdTokenProvider.getIdToken(), notConfiguredMessage)
  }
  val appleNotConfigured = stringResource(Res.string.auth_apple_not_configured)
  val onAppleSignIn: (suspend () -> AuthResult)? =
    if (appleSignInProvider.available) ({ authViewModel.signInWithApple(appleSignInProvider, appleNotConfigured) }) else null

  SessionGate(
    sessionState = sessionState,
    signedOut = {
      AuthNavigation(
        onSignIn = authViewModel::signIn,
        onSignUp = authViewModel::signUp,
        onGoogleSignIn = onGoogleSignIn,
        onAppleSignIn = onAppleSignIn,
        onSendPasswordReset = authViewModel::sendPasswordReset,
      )
    },
    unverified = { session ->
      VerifyEmailScreen(
        email = session.member.email,
        onCheckVerified = authViewModel::refreshEmailVerification,
        onResend = authViewModel::resendVerificationEmail,
        onUseDifferentAccount = authViewModel::signOut,
      )
    },
    signedIn = {
      val userId = (sessionState as? SessionState.SignedIn)?.member?.id.orEmpty()
      AppNavigation(repository, userId, joinToken, onJoinHandled, openLink, onOpenHandled)
    },
  )
}

/**
 * Signed-in shell. One [SplitwiseViewModel] is shared by every destination; it and the shell's
 * back stacks are keyed by user so a different account never sees the previous user's state.
 */
@Composable
private fun AppNavigation(
  repository: SplitwiseRepository,
  userId: String,
  joinToken: String?,
  onJoinHandled: () -> Unit,
  openLink: NavKey?,
  onOpenHandled: () -> Unit,
) {
  key(userId) {
    val viewModel = viewModel<SplitwiseViewModel>(key = "shell:$userId") { SplitwiseViewModel(repository) }
    AppShell(
      viewModel = viewModel,
      modifier = Modifier.fillMaxSize(),
      joinToken = joinToken,
      onJoinHandled = onJoinHandled,
      openLink = openLink,
      onOpenHandled = onOpenHandled,
    )
  }
}

/** Signed-out flow. Takes plain lambdas so it can be tested without a repository. */
@Composable
fun AuthNavigation(
  onSignIn: suspend (email: String, password: String) -> AuthResult,
  onSignUp: suspend (name: String, email: String, password: String) -> AuthResult,
  onGoogleSignIn: suspend () -> AuthResult,
  onAppleSignIn: (suspend () -> AuthResult)?,
  onSendPasswordReset: suspend (email: String) -> Result<Unit>,
) {
  val backStack = rememberNavBackStack(NavKeys, SignIn)
  // Guard against double taps stacking duplicate routes on top of SignIn.
  val pushFromSignIn: (NavKey) -> Unit = { key ->
    if (backStack.size == 1) backStack.add(key)
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<SignIn> {
          SignInScreen(
            onSignIn = onSignIn,
            onGoogleSignIn = onGoogleSignIn,
            onAppleSignIn = onAppleSignIn,
            onCreateAccount = { pushFromSignIn(CreateAccount) },
            onForgotPassword = { email -> pushFromSignIn(ForgotPassword(email)) },
          )
        }
        entry<CreateAccount> {
          CreateAccountScreen(
            onSignUp = onSignUp,
            onGoogleSignIn = onGoogleSignIn,
            onAppleSignIn = onAppleSignIn,
            onSignInInstead = { backStack.removeLastOrNull() },
          )
        }
        entry<ForgotPassword> { key ->
          ForgotPasswordScreen(
            initialEmail = key.email,
            onSendReset = onSendPasswordReset,
            onBackToSignIn = { backStack.removeLastOrNull() },
          )
        }
      },
  )
}
