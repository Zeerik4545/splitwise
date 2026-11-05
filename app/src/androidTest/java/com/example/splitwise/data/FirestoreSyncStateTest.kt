package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Checks [FirestoreSplitwiseRepository.syncState] against the Auth (9099) and Firestore (8080) emulators. */
@RunWith(AndroidJUnit4::class)
class FirestoreSyncStateTest {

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

    private fun uniqueEmail() = "sync_${UUID.randomUUID().toString().take(8)}@example.com"

    private suspend fun awaitServerSynced(): SyncState.Synced = withTimeout(15_000) {
        repo.syncState.first { it is SyncState.Synced && !it.fromCache } as SyncState.Synced
    }

    /** Sync state is only mutated on the main thread, like the snapshot callbacks. */
    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test
    fun signedIn_loadsThenSyncsFromServer() = runBlocking {
        assertEquals(SyncState.Loading, repo.syncState.value)

        val result = repo.signUp("Sync User", uniqueEmail(), "pass123456")
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)

        val synced = awaitServerSynced()
        assertNotNull(synced.lastSyncedAt)
    }

    @Test
    fun retrySync_returnsToLoadingThenSynced() = runBlocking {
        repo.signUp("Sync User", uniqueEmail(), "pass123456")
        val before = awaitServerSynced()

        var afterRetry: SyncState? = null
        onMain {
            repo.retrySync()
            afterRetry = repo.syncState.value
        }
        assertEquals(SyncState.Loading, afterRetry)

        val after = awaitServerSynced()
        assertTrue(after.lastSyncedAt!! >= before.lastSyncedAt!!)
    }

    @Test
    fun signOut_returnsToLoading() = runBlocking {
        repo.signUp("Sync User", uniqueEmail(), "pass123456")
        awaitServerSynced()

        repo.signOut()
        withTimeout(5_000) { repo.syncState.first { it == SyncState.Loading } }

        // retrySync() is a no-op while signed out.
        onMain { repo.retrySync() }
        assertEquals(SyncState.Loading, repo.syncState.value)
    }
}
