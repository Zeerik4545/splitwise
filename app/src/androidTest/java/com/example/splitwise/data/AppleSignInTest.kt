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

    /**
     * One Apple ID (stable `sub`); [fullName] is what Apple shares, which it does only the first time. Real Apple tokens
     * always say email_verified; [emailVerified] = false makes the emulator answer an existing email with
     * needConfirmation, which the SDK throws as the collision production can give.
     */
    private class EmulatorApple(
        private val sub: String,
        private val email: String?,
        var fullName: String?,
        private val emailVerified: Boolean = true,
    ) : AppleSignInProvider {
        override val available = true
        var reauthentications = 0

        private fun credential() = UUID.randomUUID().toString().let { rawNonce ->
            val emailClaims = email?.let { """"email":"$it","email_verified":$emailVerified,""" }.orEmpty()
            val idToken = """{"sub":"$sub",$emailClaims"nonce":"${sha256Hex(rawNonce)}"}"""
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

    /** A password account for a fresh email, signed out again; [verified] marks its email verified (emulator admin API). */
    private suspend fun passwordAccount(verified: Boolean): TestUser {
        val email = "owner_${UUID.randomUUID().toString().take(8)}@test.dev"
        assertTrue(repo.signUp("Owner", email, "pass123456") is AuthResult.Success)
        val owner = TestUser(email, auth.currentUser!!.uid)
        awaitServerConfirmed()
        if (verified) verifyEmail(owner)
        repo.signOut()
        return owner
    }

    private fun providers() = auth.currentUser!!.providerData.map { it.providerId }.filter { it != "firebase" }.toSet()

    /** Firebase's "account exists with a different credential": the collision text, nobody signed in, nothing changed. */
    @Test
    fun collisionWithAPasswordAccount_isRefused_andTakesNothingOver() = runBlocking {
        val owner = passwordAccount(verified = true)

        val result = repo.signInWithApple(EmulatorApple("apple-${UUID.randomUUID()}", owner.email, "Mallory", emailVerified = false))

        assertTrue("Expected the collision message: $result", (result as? AuthResult.Error)?.message?.contains("different sign-in method") == true)
        assertNull(auth.currentUser)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        val back = repo.signIn(owner.email, "pass123456")
        assertTrue("Password sign-in failed: $back", back is AuthResult.Success)
        assertEquals(owner.uid, (back as AuthResult.Success).member.id)
        assertEquals("Owner", profileName(owner.uid))
        assertEquals(setOf("password"), providers())
    }

    /**
     * Where Firebase links instead (the Auth emulator always does for a verified Apple email and a verified account;
     * production may give the collision above): the same account, its profile and password kept, Apple's name ignored.
     */
    @Test
    fun linkedToAVerifiedPasswordAccount_keepsItsProfileAndPassword() = runBlocking {
        val owner = passwordAccount(verified = true)

        val result = repo.signInWithApple(EmulatorApple("apple-${UUID.randomUUID()}", owner.email, "Mallory"))

        assertTrue("Apple sign-in failed: $result", result is AuthResult.Success)
        assertEquals(owner.uid, (result as AuthResult.Success).member.id)
        assertEquals("Owner", result.member.name)
        assertEquals("Owner", profileName(owner.uid))
        assertEquals(setOf("password", "apple.com"), providers())
    }

    /**
     * Firebase's rule for an email nobody proved: the provider that vouches for it (Apple's email_verified) gets the
     * account and the password goes (docs/GOOGLE_SIGN_IN_SETUP.md, as with Google). The profile keeps its name.
     */
    @Test
    fun unverifiedPasswordAccountsEmail_goesToTheAppleId_keepingTheProfile() = runBlocking {
        val owner = passwordAccount(verified = false)

        val result = repo.signInWithApple(EmulatorApple("apple-${UUID.randomUUID()}", owner.email, "Mallory"))

        assertTrue("Apple sign-in failed: $result", result is AuthResult.Success)
        assertEquals(owner.uid, (result as AuthResult.Success).member.id)
        assertEquals("Owner", result.member.name)
        assertEquals("Owner", profileName(owner.uid))
        assertEquals(setOf("apple.com"), providers())
    }

    @Test
    fun appleIdWithoutEmail_isRefused_andSignedOut() = runBlocking {
        val result = repo.signInWithApple(EmulatorApple("apple-${UUID.randomUUID()}", email = null, fullName = "No Mail"))

        assertTrue("Expected the no-email message: $result", (result as? AuthResult.Error)?.message?.contains("didn't share an email") == true)
        assertNull(auth.currentUser)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
    }

    @Test
    fun deleteAccount_reauthenticatesWithApple_andEndsTheSession() = runBlocking {
        val apple = newAppleId()
        assertTrue(repo.signInWithApple(apple) is AuthResult.Success)
        val uid = auth.currentUser!!.uid
        awaitServerConfirmed()

        assertNull(repo.reauthenticateWithApple(apple))
        val result = repo.deleteAccount(Reauthentication.Apple)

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
            override val available = true
            override suspend fun signIn(auth: FirebaseAuth) = AppleSignInResult.Cancelled
            override suspend fun reauthenticate(user: FirebaseUser) = AppleSignInResult.Cancelled
        }

        assertEquals(AccountDeletionResult.NeedsReauth, repo.reauthenticateWithApple(closed))

        assertEquals(uid, auth.currentUser?.uid)
        assertEquals("Ada Lovelace", profileName(uid))
    }

    @Test
    fun deleteAccount_appleProofWithoutAppleReauth_isRefused_andChangesNothing() = runBlocking {
        val apple = newAppleId()
        assertTrue(repo.signInWithApple(apple) is AuthResult.Success)
        val uid = auth.currentUser!!.uid
        awaitServerConfirmed()

        // No reauthenticateWithApple first: the Apple proof alone proves nothing.
        assertEquals(AccountDeletionResult.NeedsReauth, repo.deleteAccount(Reauthentication.Apple))

        assertEquals(uid, auth.currentUser?.uid)
        assertEquals("Ada Lovelace", profileName(uid))
        // And a proven re-authentication is used once.
        assertNull(repo.reauthenticateWithApple(apple))
        assertEquals(AccountDeletionResult.Done, repo.deleteAccount(Reauthentication.Apple))
    }
}
