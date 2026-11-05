package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Ledger writes through [FirestoreSplitwiseRepository] against the Auth (9099) and Firestore (8080)
 * emulators running the real v2 rules: what the app writes must be accepted, and must read back
 * through the realtime listeners as [Money] in the right currency.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreLedgerWritesTest {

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

    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)
    private fun eur(minor: Long) = Money(minor, Currencies.EUR)

    private suspend fun signUpNewUser(name: String): String {
        val email = "ledger_${UUID.randomUUID().toString().take(8)}@example.com"
        val result = repo.signUp(name, email, "pass123456")
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)
        return auth.currentUser!!.uid
    }

    /** Signs up Bea, then Al; Al stays signed in. Returns (al, bea). */
    private suspend fun twoUsers(): Pair<String, String> {
        val bea = signUpNewUser("Bea")
        repo.signOut()
        val al = signUpNewUser("Al")
        return al to bea
    }

    private suspend fun <T> within(block: suspend () -> T): T = withTimeout(20_000) { block() }

    @Test
    fun groupExpenseAndSettlement_areAcceptedAndReadBackAsMoney() = runBlocking {
        val (al, bea) = twoUsers()

        val group = repo.addGroup(
            Group(id = newId(), name = "Lahore", category = GroupCategory.TRIP, currency = Currencies.PKR, memberIds = listOf(bea))
        ).getOrThrow()
        assertEquals(listOf(bea, al), group.memberIds)
        assertEquals(al, group.createdBy)

        val expense = repo.addExpense(
            Expense(
                id = newId(),
                groupId = group.id,
                title = "Dinner",
                total = pkr(100_001),
                paidById = al,
                splits = listOf(Split(al, pkr(50_001)), Split(bea, pkr(50_000))),
                category = ExpenseCategory.FOOD_AND_DRINKS,
                timestamp = 1_700_000_000_000L,
                notes = "Food street"
            )
        ).getOrThrow()
        val settlement = repo.addSettlement(Settlement(newId(), group.id, bea, al, pkr(50_000))).getOrThrow()
        val direct = repo.addExpense(
            Expense(newId(), null, "Museum", eur(2_000), bea, listOf(Split(al, eur(2_000))))
        ).getOrThrow()

        val groups = within { repo.groups.first { list -> list.any { it.id == group.id } } }
        val readBack = groups.single { it.id == group.id }
        assertNotNull("the server stamps createdAt", readBack.createdAt)
        assertEquals(group, readBack.copy(createdAt = null))

        val expenses = within { repo.expenses.first { list -> list.map { it.id }.containsAll(listOf(expense.id, direct.id)) } }
        val readExpense = expenses.single { it.id == expense.id }
        assertEquals(expense, readExpense)
        assertEquals(pkr(100_001), readExpense.total)
        assertEquals(al, readExpense.createdBy)
        val readDirect = expenses.single { it.id == direct.id }
        assertEquals(direct, readDirect)
        assertEquals(null, readDirect.groupId)
        assertEquals(Currencies.EUR, readDirect.total.currency)

        val settlements = within { repo.settlements.first { list -> list.any { it.id == settlement.id } } }
        assertEquals(settlement, settlements.single { it.id == settlement.id })
        assertEquals(pkr(50_000), settlements.single { it.id == settlement.id }.amount)
    }

    @Test
    fun retryingCreatesWithTheSameId_succeedsAndStoresOneDocument() = runBlocking {
        val (al, bea) = twoUsers()
        val draft = Expense(newId(), null, "Taxi", eur(1_234), al, listOf(Split(al, eur(617)), Split(bea, eur(617))))

        val first = repo.addExpense(draft)
        val retry = repo.addExpense(draft)
        assertTrue("first: ${first.exceptionOrNull()}", first.isSuccess)
        assertTrue("retry: ${retry.exceptionOrNull()}", retry.isSuccess)

        val stored = firestore.collection("expenses").whereArrayContains("participantIds", al)
            .get(Source.SERVER).await().documents.filter { it.id == draft.id }
        assertEquals(1, stored.size)
        assertEquals(1_234L, stored.single().getLong("totalMinor"))

        val group = Group(id = newId(), name = "Retry", currency = Currencies.EUR, memberIds = listOf(bea))
        assertTrue(repo.addGroup(group).isSuccess)
        assertTrue(repo.addGroup(group).isSuccess)
        val settlement = Settlement(newId(), null, bea, al, eur(617))
        assertTrue(repo.addSettlement(settlement).isSuccess)
        assertTrue(repo.addSettlement(settlement).isSuccess)

        val expenses = within { repo.expenses.first { list -> list.any { it.id == draft.id } } }
        assertEquals(1, expenses.count { it.id == draft.id })
    }

    @Test
    fun invalidExpense_isRejectedBeforeAnyWrite() = runBlocking {
        val (_, bea) = twoUsers()
        // Al is neither payer nor participant: creators record their own expenses.
        val notMine = Expense(newId(), null, "Not mine", eur(100), bea, listOf(Split(bea, eur(100))))
        val result = repo.addExpense(notMine)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("you paid for or are part of"))

        val doc = runCatching { firestore.collection("expenses").document(notMine.id).get(Source.SERVER).await() }
        // Either it doesn't exist or the rules hide it; it was never written.
        assertTrue(doc.isFailure || doc.getOrThrow().exists().not())
    }

    @Test
    fun legacyV1Documents_areIgnoredByTheListeners() = runBlocking {
        val (al, bea) = twoUsers()
        val legacyExpenseId = uniqueId("legacy_expense")
        val legacySettlementId = uniqueId("legacy_settlement")
        seedLegacyDoc(
            EXPENSES, legacyExpenseId,
            mapOf(
                "id" to legacyExpenseId, "groupId" to "", "title" to "Old dinner", "totalAmount" to 50.0,
                "paidById" to al, "participantIds" to listOf(al, bea), "category" to "OTHER",
                "timestamp" to System.currentTimeMillis(), "notes" to ""
            )
        )
        seedLegacyDoc(
            SETTLEMENTS, legacySettlementId,
            mapOf(
                "id" to legacySettlementId, "groupId" to "", "fromMemberId" to bea, "toMemberId" to al,
                "amount" to 12.5, "participantIds" to listOf(bea, al), "timestamp" to System.currentTimeMillis()
            )
        )

        // A v2 write after the seeds: once the listener shows it, it has also seen the legacy docs.
        val fresh = repo.addExpense(Expense(newId(), null, "New", eur(500), al, listOf(Split(bea, eur(500))))).getOrThrow()
        val expenses = within { repo.expenses.first { list -> list.any { it.id == fresh.id } } }
        assertTrue(expenses.none { it.id == legacyExpenseId })

        val freshSettlement = repo.addSettlement(Settlement(newId(), null, bea, al, eur(100))).getOrThrow()
        val settlements = within { repo.settlements.first { list -> list.any { it.id == freshSettlement.id } } }
        assertTrue(settlements.none { it.id == legacySettlementId })

        // The legacy docs are visible to the query (rules allow it); the app just doesn't map them.
        val raw = firestore.collection(SETTLEMENTS).whereArrayContains("participantIds", al).get(Source.SERVER).await()
        assertTrue(raw.documents.any { it.id == legacySettlementId })
    }
}
