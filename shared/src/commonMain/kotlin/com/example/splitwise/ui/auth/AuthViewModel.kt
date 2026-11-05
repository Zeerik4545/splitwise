package com.example.splitwise.ui.auth

import androidx.lifecycle.ViewModel
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.GoogleTokenResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin bridge between the auth screens and [AuthenticationRepository]. Screens own their own
 * submitting/error state; this only exposes the session and the actions. Never log credentials.
 */
class AuthViewModel(private val authRepository: AuthenticationRepository) : ViewModel() {
    val sessionState: StateFlow<SessionState> = authRepository.sessionState

    suspend fun signIn(email: String, password: String): AuthResult =
        authRepository.signIn(email.trim(), password)

    suspend fun signUp(name: String, email: String, password: String): AuthResult =
        authRepository.signUp(name.trim(), email.trim(), password)

    suspend fun sendPasswordReset(email: String): Result<Unit> =
        authRepository.sendPasswordReset(email.trim())

    suspend fun resendVerificationEmail(): Result<Unit> = authRepository.resendVerificationEmail()

    suspend fun refreshEmailVerification(): Result<Boolean> = authRepository.refreshEmailVerification()

    fun signOut() = authRepository.signOut()

    /** Maps the Credential Manager outcome to an [AuthResult], exchanging the token on success. */
    suspend fun signInWithGoogle(token: GoogleTokenResult, notConfiguredMessage: String): AuthResult =
        when (token) {
            is GoogleTokenResult.Success -> authRepository.signInWithGoogle(token.idToken, token.accessToken)
            GoogleTokenResult.Cancelled -> AuthResult.Cancelled
            GoogleTokenResult.NotConfigured -> AuthResult.Error(notConfiguredMessage)
            is GoogleTokenResult.Error -> AuthResult.Error(token.message)
        }

    /** Sign in with Apple through [apple] (the platform's flow); [notConfiguredMessage] when it isn't set up. */
    suspend fun signInWithApple(apple: AppleSignInProvider, notConfiguredMessage: String): AuthResult =
        when (val result = authRepository.signInWithApple(apple)) {
            AuthResult.NotConfigured -> AuthResult.Error(notConfiguredMessage)
            else -> result
        }
}
