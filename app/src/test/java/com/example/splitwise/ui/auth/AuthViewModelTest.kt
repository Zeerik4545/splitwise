package com.example.splitwise.ui.auth

import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_error_email_invalid
import com.example.splitwise.resources.auth_error_email_required
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.data.auth.NotConfiguredAppleSignIn
import com.example.splitwise.data.model.Member
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthViewModelTest {

    private val member = Member(id = "uid_1", name = "Ana", email = "ana@example.com")

    private class FakeAuthRepository(private val member: Member) : AuthenticationRepository {
        override val currentUser = MutableStateFlow<Member?>(null)
        override val sessionState = MutableStateFlow<SessionState>(SessionState.Restoring)
        val calls = mutableListOf<String>()

        override suspend fun signUp(name: String, email: String, password: String): AuthResult {
            calls += "signUp:$name:$email"
            return AuthResult.Success(member)
        }

        override suspend fun signIn(email: String, password: String): AuthResult {
            calls += "signIn:$email"
            return if (password == "right") AuthResult.Success(member) else AuthResult.Error("Wrong password")
        }

        override suspend fun signInWithGoogle(idToken: String, accessToken: String?): AuthResult {
            calls += "google:$idToken" + (accessToken?.let { ":$it" } ?: "")
            return AuthResult.Success(member)
        }

        var appleResult: AuthResult = AuthResult.NotConfigured
        override suspend fun signInWithApple(apple: AppleSignInProvider): AuthResult {
            calls += "apple"
            return appleResult
        }

        override suspend fun sendPasswordReset(email: String): Result<Unit> {
            calls += "reset:$email"
            return Result.success(Unit)
        }

        override suspend fun resendVerificationEmail(): Result<Unit> {
            calls += "resend"
            return Result.success(Unit)
        }

        override suspend fun refreshEmailVerification(): Result<Boolean> {
            calls += "refresh"
            return Result.success(false)
        }

        override fun signOut() {
            calls += "signOut"
            sessionState.value = SessionState.SignedOut
        }
    }

    private val repo = FakeAuthRepository(member)
    private val viewModel = AuthViewModel(repo)

    @Test
    fun sessionState_isRepositoryState() {
        assertSame(repo.sessionState as StateFlow<SessionState>, viewModel.sessionState)
        viewModel.signOut()
        assertEquals(SessionState.SignedOut, viewModel.sessionState.value)
    }

    @Test
    fun signIn_trimsEmail_andReturnsRepositoryResult() = runTest {
        assertEquals(AuthResult.Error("Wrong password"), viewModel.signIn("  ana@example.com ", "wrong"))
        assertEquals(AuthResult.Success(member), viewModel.signIn("ana@example.com", "right"))
        assertEquals(listOf("signIn:ana@example.com", "signIn:ana@example.com"), repo.calls)
    }

    @Test
    fun signUp_trimsNameAndEmail() = runTest {
        viewModel.signUp(" Ana ", " ana@example.com ", "secret1")
        assertEquals(listOf("signUp:Ana:ana@example.com"), repo.calls)
    }

    @Test
    fun verificationAndReset_delegateToRepository() = runTest {
        assertTrue(viewModel.sendPasswordReset(" ana@example.com").isSuccess)
        assertTrue(viewModel.resendVerificationEmail().isSuccess)
        assertEquals(false, viewModel.refreshEmailVerification().getOrNull())
        assertEquals(listOf("reset:ana@example.com", "resend", "refresh"), repo.calls)
    }

    @Test
    fun google_success_exchangesToken() = runTest {
        val result = viewModel.signInWithGoogle(GoogleTokenResult.Success("token-123"), "not set up")
        assertEquals(AuthResult.Success(member), result)
        assertEquals(listOf("google:token-123"), repo.calls)
    }

    @Test
    fun google_cancelled_isSilentAndSkipsRepository() = runTest {
        val result = viewModel.signInWithGoogle(GoogleTokenResult.Cancelled, "not set up")
        assertSame(AuthResult.Cancelled, result)
        assertNull(result.errorMessage())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun google_notConfiguredAndError_mapToErrors() = runTest {
        assertEquals(
            AuthResult.Error("not set up"),
            viewModel.signInWithGoogle(GoogleTokenResult.NotConfigured, "not set up"),
        )
        assertEquals(
            AuthResult.Error("Network down"),
            viewModel.signInWithGoogle(GoogleTokenResult.Error("Network down"), "not set up"),
        )
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun google_iosAccessToken_isPassedOn() = runTest {
        viewModel.signInWithGoogle(GoogleTokenResult.Success("id-1", accessToken = "access-1"), "not set up")
        assertEquals(listOf("google:id-1:access-1"), repo.calls)
    }

    @Test
    fun apple_notConfigured_showsTheGivenText_otherResultsPassThrough() = runTest {
        assertEquals(AuthResult.Error("Apple not set up"), viewModel.signInWithApple(NotConfiguredAppleSignIn, "Apple not set up"))
        repo.appleResult = AuthResult.Cancelled
        assertSame(AuthResult.Cancelled, viewModel.signInWithApple(NotConfiguredAppleSignIn, "Apple not set up"))
        repo.appleResult = AuthResult.Success(member)
        assertEquals(AuthResult.Success(member), viewModel.signInWithApple(NotConfiguredAppleSignIn, "Apple not set up"))
        assertEquals(listOf("apple", "apple", "apple"), repo.calls)
    }

    @Test
    fun emailError_requiresPlausibleAddress() {
        assertEquals(Res.string.auth_error_email_required, emailError("  "))
        assertEquals(Res.string.auth_error_email_invalid, emailError("ana"))
        assertEquals(Res.string.auth_error_email_invalid, emailError("ana@example"))
        assertEquals(Res.string.auth_error_email_invalid, emailError("a na@example.com"))
        assertNull(emailError(" ana@example.com "))
    }
}
