package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * M6 settlements through [FirestoreSplitwiseRepository] against the Auth (9099) and Firestore (8080)
 * emulators running the real rules: record with a note, idempotent retry, overpayment rejected before
 * any write, and one linked reversal.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreSettlementsTest {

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

    private data class User(val uid: String, val email: String)

    private fun eur(minor: Long) = Money(minor, Currencies.EUR)

    private suspend fun signUp(name: String): User {
        val email = "settle_${UUID.randomUUID().toString().take(8)}@example.com"
        val result = repo.signUp(name, email, PASSWORD)
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)
        return User(auth.currentUser!!.uid, email)
    }

    private suspend fun signInAs(user: User) {
        repo.signOut()
        val result = repo.signIn(user.email, PASSWORD)
        assertTrue("Sign-in failed: $result", result is AuthResult.Success)
    }

    private suspend fun <T> within(block: suspend () -> T): T = withTimeout(20_000) { block() }

    private suspend fun existsOnServer(id: String): Boolean =
        runCatching { firestore.collection("settlements").document(id).get(Source.SERVER).await().exists() }.getOrDefault(false)

    /** Bea, then Al (signed in); Al paid a €30 dinner split evenly, so Bea owes Al €15. */
    private suspend fun beaOwesAl(): Pair<User, User> {
        val bea = signUp("Bea")
        repo.signOut()
        val al = signUp("Al")
        val dinner = repo.addExpense(
            Expense(newId(), null, "Dinner", eur(3_000), al.uid, listOf(Split(al.uid, eur(1_500)), Split(bea.uid, eur(1_500))))
        ).getOrThrow()
        within { repo.expenses.first { list -> list.any { it.id == dinner.id } } }
        return al to bea
    }

    @Test
    fun record_partialWithNote_retryIsIdempotent_overpaymentRejectedBeforeWrite() = runBlocking {
        val (al, bea) = beaOwesAl()

        val payment = Settlement(newId(), null, bea.uid, al.uid, eur(1_000), note = "Cash")
        val first = repo.addSettlement(payment)
        val retry = repo.addSettlement(payment)
        assertTrue("first: ${first.exceptionOrNull()}", first.isSuccess)
        assertTrue("retry: ${retry.exceptionOrNull()}", retry.isSuccess)
        val live = within { repo.settlements.first { list -> list.any { it.id == payment.id } } }
        assertEquals(1, live.count { it.id == payment.id })
        assertEquals("Cash", live.single { it.id == payment.id }.note)
        assertEquals(al.uid, live.single { it.id == payment.id }.createdBy)

        // €5 left: €6 is an overpayment and never reaches Firestore.
        val over = Settlement(newId(), null, bea.uid, al.uid, eur(600))
        val rejected = repo.addSettlement(over)
        assertTrue(rejected.exceptionOrNull()?.message.orEmpty().contains("more than the outstanding debt"))
        assertFalse(existsOnServer(over.id))
        assertTrue(repo.addSettlement(Settlement(newId(), null, bea.uid, al.uid, eur(500))).isSuccess)
    }

    @Test
    fun reverse_createsOneLinkedReversal_visibleToBoth() = runBlocking {
        val (al, bea) = beaOwesAl()
        val payment = repo.addSettlement(Settlement(newId(), null, bea.uid, al.uid, eur(1_500))).getOrThrow()
        within { repo.settlements.first { list -> list.any { it.id == payment.id } } }

        val reversal = repo.reverseSettlement(payment.id, "  Wrong person ").getOrThrow()
        assertEquals(SettlementPolicy.reversalId(payment.id), reversal.id)
        val stored = firestore.collection("settlements").document(reversal.id).get(Source.SERVER).await()
        assertEquals(payment.id, stored.getString("reversalOf"))
        assertEquals("Wrong person", stored.getString("reason"))
        assertEquals(al.uid, stored.getString("fromMemberId"))
        assertEquals(bea.uid, stored.getString("toMemberId"))

        within { repo.settlements.first { list -> list.any { it.id == reversal.id } } }
        assertTrue(repo.reverseSettlement(payment.id, "again").exceptionOrNull()?.message.orEmpty().contains("already reversed"))
        assertTrue(repo.reverseSettlement(reversal.id, "undo").isFailure)

        // Bea sees both, the original unchanged, and the debt is back.
        signInAs(bea)
        val seen = within { repo.settlements.first { list -> list.map { it.id }.containsAll(listOf(payment.id, reversal.id)) } }
        assertEquals(payment.copy(createdBy = al.uid), seen.single { it.id == payment.id })
        within { repo.expenses.first { list -> list.isNotEmpty() } }
        assertEquals(
            eur(1_500),
            SettlementPolicy.outstanding(bea.uid, al.uid, Currencies.EUR, null, repo.expenses.value, repo.settlements.value),
        )
        assertTrue(repo.reverseSettlement(payment.id, "me too").isFailure)
    }

    @Test
    fun groupPayment_isRecordedInTheGroup_andOnlyItsParticipantsCanReverse() = runBlocking {
        val cy = signUp("Cy")
        repo.signOut()
        val bea = signUp("Bea")
        repo.signOut()
        val al = signUp("Al")
        val group = repo.addGroup(Group(id = newId(), name = "Flat", currency = Currencies.EUR, memberIds = listOf(bea.uid, cy.uid))).getOrThrow()
        val rent = repo.addExpense(
            Expense(newId(), group.id, "Rent", eur(3_000), al.uid, listOf(Split(al.uid, eur(1_500)), Split(bea.uid, eur(1_500))))
        ).getOrThrow()
        within { repo.expenses.first { list -> list.any { it.id == rent.id } } }
        val payment = repo.addSettlement(Settlement(newId(), group.id, bea.uid, al.uid, eur(1_500))).getOrThrow()
        assertEquals(group.id, firestore.collection("settlements").document(payment.id).get(Source.SERVER).await().getString("groupId"))

        signInAs(cy)
        within { repo.settlements.first { list -> list.any { it.id == payment.id } } }
        assertTrue(repo.reverseSettlement(payment.id, "not mine").exceptionOrNull()?.message.orEmpty().contains("people in this payment"))
        assertFalse(existsOnServer(SettlementPolicy.reversalId(payment.id)))
    }

    private companion object {
        const val PASSWORD = "pass123456"
    }
}
