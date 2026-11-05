package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Runs [FirestoreSplitwiseRepository]'s auth flows against the Auth (9099) and Firestore (8080) emulators. */
@RunWith(AndroidJUnit4::class)
class FirebaseAuthRepositoryTest {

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
            // Emulators already configured in process
        }
        auth.signOut()
        repo = FirestoreSplitwiseRepository(Firebase.auth, Firebase.firestore)
    }

    @After
    fun tearDown() {
        repo.close()
        auth.signOut()
    }

    private fun uniqueEmail() = "auth_${UUID.randomUUID().toString().take(8)}@example.com"

    @Test
    fun signUp_isSignedInButUnverified() = runBlocking {
        val email = uniqueEmail()
        val result = repo.signUp("Test User", email, "pass123456")
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)

        val state = repo.sessionState.value
        assertTrue("Expected SignedIn but was $state", state is SessionState.SignedIn)
        state as SessionState.SignedIn
        assertEquals(email, state.member.email)
        assertEquals("Test User", state.member.name)
        assertFalse(state.isEmailVerified)
        assertEquals(state.member, repo.currentUser.value)
    }

    @Test
    fun signOut_isSignedOutAndStaysSignedOut() = runBlocking {
        repo.signUp("Test User", uniqueEmail(), "pass123456")
        repo.signOut()

        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        assertNull(repo.currentUser.value)
        // Give the auth listener and any in-flight profile load time to (not) flip back to SignedIn.
        delay(1_000)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        assertNull(repo.currentUser.value)
    }

    @Test
    fun sendPasswordReset_unknownEmail_succeeds() = runBlocking {
        assertTrue(repo.sendPasswordReset(uniqueEmail()).isSuccess)
        assertTrue(repo.sendPasswordReset("not-an-email").isFailure)
    }

    @Test
    fun googleSignIn_newUser_isVerifiedAndCreatesProfile() = runBlocking {
        // The Auth emulator accepts an unsigned JSON claims string as a Google ID token.
        val email = uniqueEmail()
        val idToken = """{"sub":"${UUID.randomUUID()}","email":"$email","email_verified":true}"""

        val result = repo.signInWithGoogle(idToken)
        assertTrue("Google sign-in failed: $result", result is AuthResult.Success)

        val state = repo.sessionState.value
        assertTrue("Expected SignedIn but was $state", state is SessionState.SignedIn)
        state as SessionState.SignedIn
        assertTrue(state.isEmailVerified)
        assertEquals(email, state.member.email)

        val uid = auth.currentUser!!.uid
        val doc = firestore.collection("users").document(uid).get().await()
        assertTrue("users/$uid should exist", doc.exists())
        assertEquals(email, doc.getString("email"))
    }
}
