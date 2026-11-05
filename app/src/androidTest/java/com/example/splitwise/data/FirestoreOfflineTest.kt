package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.data.sync.OfflineException
import com.example.splitwise.data.sync.OnlineOnly
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * M8 offline behaviour of [FirestoreSplitwiseRepository] against the Auth (9099) and Firestore (8080)
 * emulators with the real rules. "Offline" = `disableNetwork()` plus the connectivity flow set false.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreOfflineTest {

    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repo: FirestoreSplitwiseRepository
    private val online = MutableStateFlow(true)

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
        repo = FirestoreSplitwiseRepository(Firebase.auth, Firebase.firestore, isOnline = online)
    }

    @After
    fun tearDown() = runBlocking {
        firestore.enableNetwork().await()
        repo.close()
        auth.signOut()
    }

    private fun eur(minor: Long) = Money(minor, Currencies.EUR)

    private suspend fun <T> within(ms: Long = 20_000, block: suspend () -> T): T = withTimeout(ms) { block() }

    private suspend fun signUp(): String {
        val result = repo.signUp("Offline User", "offline_${UUID.randomUUID().toString().take(8)}@example.com", "pass123456")
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)
        within { repo.syncState.first { it is SyncState.Synced && !it.fromCache } }
        return auth.currentUser!!.uid
    }

    private fun dinner(me: String) =
        Expense(newId(), null, "Dinner", eur(3_000), me, listOf(Split(me, eur(1_500)), Split("friend_${newId()}", eur(1_500))))

    private suspend fun goOffline(deviceKnows: Boolean = true) {
        firestore.disableNetwork().await()
        online.value = !deviceKnows
    }

    private suspend fun goOnline() {
        online.value = true
        firestore.enableNetwork().await()
    }

    private suspend fun existsOnServer(id: String) = firestore.collection("expenses").document(id).get(Source.SERVER).await().exists()

    @Test
    fun createOffline_isPendingQuickly_thenConfirmedOnReconnect() = runBlocking {
        val me = signUp()
        goOffline()
        val expense = dinner(me)

        val started = System.currentTimeMillis()
        val saved = within(5_000) { repo.addExpense(expense) }.getOrThrow()
        assertTrue("took ${System.currentTimeMillis() - started} ms", System.currentTimeMillis() - started < 2_000)
        assertEquals(expense.id, saved.id)
        within { repo.pendingIds.first { expense.id in it } }
        assertTrue(repo.expenses.value.any { it.id == expense.id })

        goOnline()
        within { repo.pendingIds.first { expense.id !in it } }
        assertTrue(existsOnServer(expense.id))
        assertTrue(repo.rejectedWrites.value.isEmpty())
    }

    @Test
    fun serverUnreachableWhileDeviceOnline_isPendingAfterTheAckTimeout() = runBlocking {
        val me = signUp()
        goOffline(deviceKnows = false)
        val expense = dinner(me)

        within(10_000) { repo.addExpense(expense) }.getOrThrow()
        within { repo.pendingIds.first { expense.id in it } }

        goOnline()
        within { repo.pendingIds.first { expense.id !in it } }
        assertTrue(existsOnServer(expense.id))
    }

    @Test
    fun editOffline_isBlockedAtOnce() = runBlocking {
        val me = signUp()
        val expense = repo.addExpense(dinner(me)).getOrThrow()
        goOffline()

        val edit = within(2_000) { repo.updateExpense(expense.copy(title = "Lunch"), expectedVersion = 1, reason = "Wrong meal") }
        val delete = within(2_000) { repo.deleteExpense(expense.id) }
        listOf(edit.exceptionOrNull(), delete.exceptionOrNull()).forEach { error ->
            assertTrue("$error", error is OfflineException)
            assertEquals(OnlineOnly.EDIT, error!!.message)
        }

        goOnline()
        assertEquals("Dinner", firestore.collection("expenses").document(expense.id).get(Source.SERVER).await().getString("title"))
    }

    @Test
    fun queuedCreateRejectedByTheRules_becomesARepairRecord() = runBlocking {
        val me = signUp()
        goOffline()
        // The client doesn't check split inputs; the rules reject a negative one.
        val invalid = dinner(me).copy(splitMethod = SplitMethodKind.SHARES, splitInputs = mapOf(me to -1L))

        within(5_000) { repo.addExpense(invalid) }.getOrThrow()
        within { repo.pendingIds.first { invalid.id in it } }

        goOnline()
        val rejected = within { repo.rejectedWrites.first { list -> list.any { it.id == invalid.id } } }.single { it.id == invalid.id }
        assertEquals("Dinner", rejected.expense!!.title)
        assertEquals(mapOf(me to -1L), rejected.expense!!.splitInputs)
        // Firestore reverts the local write.
        within { repo.expenses.first { list -> list.none { it.id == invalid.id } } }
        assertTrue(!existsOnServerOrDenied(invalid.id))

        repo.discardRejectedWrite(invalid.id)
        assertTrue(repo.rejectedWrites.value.isEmpty())
    }

    /** The rules deny `get` on a missing expense, so a denial also means "not there". */
    private suspend fun existsOnServerOrDenied(id: String) = runCatching { existsOnServer(id) }.getOrDefault(false)
}
