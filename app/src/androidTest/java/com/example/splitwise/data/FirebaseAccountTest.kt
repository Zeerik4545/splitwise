package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.firebase.passwordChangeError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** M9: profile, default currency and password change through [FirestoreSplitwiseRepository] on the emulators. */
@RunWith(AndroidJUnit4::class)
class FirebaseAccountTest {

    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repo: FirestoreSplitwiseRepository

    @Before
    fun setUp() {
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        try {
            auth.useEmulator("10.0.2.2", 9099)
            firestore.useEmulator("10.0.2.2", 8080)
        } catch (_: Exception) {
            // Already configured in this process
        }
        auth.signOut()
        repo = FirestoreSplitwiseRepository(Firebase.auth, Firebase.firestore)
    }

    @After
    fun tearDown() {
        repo.close()
        auth.signOut()
    }

    private suspend fun signUp(password: String = "pass123456"): String {
        val email = "acct_${UUID.randomUUID().toString().take(8)}@example.com"
        assertTrue(repo.signUp("Account Test", email, password) is AuthResult.Success)
        return email
    }

    @Test
    fun passwordErrors_mapFirebaseExceptions() {
        // Weak password is a subclass of invalid-credentials: it must win. (Needs real Android: unit tests can't build these.)
        assertEquals(PasswordChangeError.WEAK_PASSWORD, passwordChangeError(FirebaseAuthWeakPasswordException("e", "d", "r")))
        assertEquals(PasswordChangeError.WRONG_PASSWORD, passwordChangeError(FirebaseAuthInvalidCredentialsException("e", "d")))
        assertEquals(PasswordChangeError.TOO_MANY_REQUESTS, passwordChangeError(FirebaseTooManyRequestsException("x")))
        assertEquals(PasswordChangeError.OFFLINE, passwordChangeError(FirebaseNetworkException("x")))
        assertEquals(PasswordChangeError.OTHER, passwordChangeError(IllegalStateException()))
    }

    @Test
    fun updateProfileAndDefaultCurrency_arePersistedAndReflectedLocally() = runBlocking<Unit> {
        signUp()
        val uid = auth.currentUser!!.uid

        assertEquals("Renamed User", repo.updateProfile("  Renamed User ").getOrThrow().name)
        repo.updateDefaultCurrency("EUR").getOrThrow()

        assertEquals("Renamed User", repo.currentUser.value?.name)
        assertEquals("EUR", repo.currentUser.value?.defaultCurrency)
        val stored = firestore.collection("users").document(uid).get().await()
        assertEquals("Renamed User", stored.getString("name"))
        assertEquals("EUR", stored.getString("defaultCurrency"))

        assertTrue(repo.updateProfile("   ").isFailure)
        assertTrue(repo.updateDefaultCurrency("XXX").isFailure)
    }

    @Test
    fun changePassword_correctCurrentPassword_thenNewPasswordSignsIn() = runBlocking<Unit> {
        val email = signUp("oldpass123")

        assertEquals(PasswordChangeResult.Success, repo.changePassword("oldpass123", "newpass456"))

        repo.signOut()
        assertTrue(repo.signIn(email, "newpass456") is AuthResult.Success)
    }

    @Test
    fun changePassword_wrongCurrentOrWeakNew_isTypedError() = runBlocking<Unit> {
        signUp("oldpass123")

        assertEquals(
            PasswordChangeResult.Failure(PasswordChangeError.WRONG_PASSWORD),
            repo.changePassword("not-the-password", "newpass456"),
        )
        assertEquals(
            PasswordChangeResult.Failure(PasswordChangeError.WEAK_PASSWORD),
            repo.changePassword("oldpass123", "123"),
        )
        assertTrue(repo.securityInfo().usesPassword)
    }
}
