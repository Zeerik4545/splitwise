package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.AppleSignInResult
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.android
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Sign in with Apple through [FirestoreSplitwiseRepository] against the Auth (9099) and Firestore (8080) emulators. The
 * Auth emulator takes an unsigned JSON claims string as an "apple.com" ID token, so [EmulatorApple] signs in with the
 * credential Apple's iOS sheet leads to (ID token + raw nonce) instead of the Android web flow, which needs a browser.
 */
@RunWith(AndroidJUnit4::class)
class AppleSignInTest {

    private lateinit var auth: com.google.firebase.auth.FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repo: FirestoreSplitwiseRepository

    /** One Apple ID (stable `sub`); [fullName] is what Apple shares, which it does only the first time. */
    private class EmulatorApple(private val sub: String, private val email: String, var fullName: String?) : AppleSignInProvider {
        var reauthentications = 0

        private fun credential() = UUID.randomUUID().toString().let { rawNonce ->
            val idToken = """{"sub":"$sub","email":"$email","email_verified":true,"nonce":"${sha256Hex(rawNonce)}"}"""
            OAuthProvider.newCredentialBuilder("apple.com").setIdTokenWithRawNonce(idToken, rawNonce).build()
        }

        override suspend fun signIn(auth: FirebaseAuth): AppleSignInResult {
            auth.android.signInWithCredential(credential()).await()
            return AppleSignInResult.Success(fullName, revocationToken = null)
        }

        override suspend fun reauthenticate(user: FirebaseUser): AppleSignInResult {
            user.android.reauthenticate(credential()).await()
            reauthentications++
            // What the web flow returns from the emulator; the emulator has no revoke endpoint, so revoking fails.
            return AppleSignInResult.Success(revocationToken = "FirebaseAuthEmulatorFakeAccessToken_apple.com")
        }
    }

    @Before
    fun setUp() {
        auth = com.google.firebase.auth.FirebaseAuth.getInstance()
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

    private fun newAppleId(fullName: String? = "Ada Lovelace") =
        EmulatorApple("apple-${UUID.randomUUID()}", "ada_${UUID.randomUUID().toString().take(8)}@privaterelay.appleid.com", fullName)

    /** What deletion waits for: the server confirmed the ledger and the new profile's write. */
    private suspend fun awaitServerConfirmed() = withTimeout(15_000) {
        repo.syncState.first { it is SyncState.Synced && !it.fromCache }
        repo.pendingIds.first { it.isEmpty() }
    }

    private suspend fun profileName(uid: String) = firestore.collection("users").document(uid).get().await().getString("name")

    @Test
    fun firstSignIn_createsTheProfileWithApplesName_verified() = runBlocking {
        val apple = newAppleId()

        val result = repo.signInWithApple(apple)

        assertTrue("Apple sign-in failed: $result", result is AuthResult.Success)
        val state = repo.sessionState.value as SessionState.SignedIn
        assertEquals("Ada Lovelace", state.member.name)
        assertTrue("Apple vouches for the (relay) email", state.isEmailVerified)
        val uid = auth.currentUser!!.uid
        assertEquals("Ada Lovelace", profileName(uid))
        assertEquals("Ada Lovelace", auth.currentUser!!.displayName)
        val info = repo.securityInfo()
        assertTrue(info.usesApple)
        assertFalse(info.usesPassword)
        assertFalse(info.usesGoogle)
    }

    @Test
    fun secondSignIn_withoutAName_keepsTheProfile() = runBlocking {
        val apple = newAppleId()
        assertTrue(repo.signInWithApple(apple) is AuthResult.Success)
        val uid = auth.currentUser!!.uid
        repo.signOut()

        apple.fullName = null // Apple shares the name only on the first authorization
        val again = repo.signInWithApple(apple)

        assertTrue("Second Apple sign-in failed: $again", again is AuthResult.Success)
        assertEquals(uid, (again as AuthResult.Success).member.id)
        assertEquals("Ada Lovelace", again.member.name)
        assertEquals("Ada Lovelace", profileName(uid))
    }

    @Test
    fun noNameShared_fallsBackToTheEmail() = runBlocking {
        val result = repo.signInWithApple(newAppleId(fullName = null))
        assertTrue("Apple sign-in failed: $result", result is AuthResult.Success)
        assertTrue((result as AuthResult.Success).member.name.startsWith("ada_"))
    }

    @Test
    fun deleteAccount_reauthenticatesWithApple_andEndsTheSession() = runBlocking {
        val apple = newAppleId()
        assertTrue(repo.signInWithApple(apple) is AuthResult.Success)
        val uid = auth.currentUser!!.uid
        awaitServerConfirmed()

        val result = repo.deleteAccount(Reauthentication.Apple(apple))

        assertEquals(AccountDeletionResult.Done, result)
        assertEquals(1, apple.reauthentications)
        assertNull(auth.currentUser)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        // The sign-in is gone: the same Apple ID now gets a new account (the tombstone is AccountDeletionRulesTest's).
        // The token revoke failed and was logged: the Auth emulator doesn't implement accounts:revokeToken.
        assertTrue(repo.signInWithApple(apple) is AuthResult.Success)
        assertTrue(uid != auth.currentUser!!.uid)
    }

    @Test
    fun deleteAccount_closedAppleSheet_changesNothing() = runBlocking {
        assertTrue(repo.signInWithApple(newAppleId()) is AuthResult.Success)
        val uid = auth.currentUser!!.uid
        awaitServerConfirmed()
        val closed = object : AppleSignInProvider {
            override suspend fun signIn(auth: FirebaseAuth) = AppleSignInResult.Cancelled
            override suspend fun reauthenticate(user: FirebaseUser) = AppleSignInResult.Cancelled
        }

        assertEquals(AccountDeletionResult.NeedsReauth, repo.deleteAccount(Reauthentication.Apple(closed)))

        assertEquals(uid, auth.currentUser?.uid)
        assertEquals("Ada Lovelace", profileName(uid))
    }
}
