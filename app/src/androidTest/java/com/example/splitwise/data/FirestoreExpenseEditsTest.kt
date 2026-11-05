package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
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
 * M5 expense corrections through [FirestoreSplitwiseRepository] against the Auth (9099) and
 * Firestore (8080) emulators running the real rules: versioned edits with conflict detection,
 * revisions, soft delete and restore.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreExpenseEditsTest {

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
        val email = "edits_${UUID.randomUUID().toString().take(8)}@example.com"
        val result = repo.signUp(name, email, PASSWORD)
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)
        return User(auth.currentUser!!.uid, email)
    }

    private suspend fun signInAs(user: User) {
        repo.signOut()
        val result = repo.signIn(user.email, PASSWORD)
        assertTrue("Sign-in failed: $result", result is AuthResult.Success)
        assertEquals(user.uid, auth.currentUser?.uid)
    }

    private suspend fun <T> within(block: suspend () -> T): T = withTimeout(20_000) { block() }

    private fun dinner(groupId: String?, payer: String, other: String) =
        Expense(newId(), groupId, "Dinner", eur(3_000), payer, listOf(Split(payer, eur(1_500)), Split(other, eur(1_500))))

    private suspend fun storedVersion(id: String): Long? =
        firestore.collection("expenses").document(id).get(Source.SERVER).await().getLong("version")

    @Test
    fun creatorEdit_bumpsVersionAndRecordsRevision_staleEditConflicts() = runBlocking {
        val bea = signUp("Bea")
        repo.signOut()
        val al = signUp("Al")
        val original = repo.addExpense(dinner(null, al.uid, bea.uid)).getOrThrow()
        assertEquals(1, original.version)

        val edit = original.copy(
            title = "Dinner + dessert",
            total = eur(4_000),
            splits = listOf(Split(al.uid, eur(1_000)), Split(bea.uid, eur(3_000))),
            splitMethod = SplitMethodKind.EXACT,
            splitInputs = mapOf(al.uid to 1_000L, bea.uid to 3_000L)
        )
        val edited = repo.updateExpense(edit, expectedVersion = 1, reason = "  Forgot dessert ").getOrThrow()
        assertEquals(2, edited.version)
        assertEquals(al.uid, edited.updatedBy)
        assertEquals(2L, storedVersion(original.id))

        val live = within { repo.expenses.first { list -> list.any { it.id == original.id && it.version == 2 } } }
            .single { it.id == original.id }
        assertEquals(eur(4_000), live.total)
        assertEquals(SplitMethodKind.EXACT, live.splitMethod)
        assertEquals(mapOf(al.uid to 1_000L, bea.uid to 3_000L), live.splitInputs)

        val revision = repo.loadRevisions(original.id).getOrThrow().single()
        assertEquals(2, revision.version)
        assertEquals(RevisionKind.EDITED, revision.kind)
        assertEquals(al.uid, revision.editedBy)
        assertEquals("Forgot dessert", revision.reason)
        assertEquals("Dinner", revision.before.title)
        assertEquals(eur(3_000), revision.before.total)
        assertEquals(1, revision.before.version)

        // Someone loaded version 1 and edits without seeing version 2.
        val stale = repo.updateExpense(original.copy(title = "Lunch"), expectedVersion = 1, reason = "Wrong meal")
        val conflict = stale.exceptionOrNull()
        assertTrue("expected a conflict, got $conflict", conflict is ExpenseConflictException)
        assertEquals(2, (conflict as ExpenseConflictException).latest.version)
        assertEquals("Dinner + dessert", conflict.latest.title)
        assertEquals(2L, storedVersion(original.id))
    }

    @Test
    fun groupOwnerCanEdit_otherParticipantCannot() = runBlocking {
        val cy = signUp("Cy")
        repo.signOut()
        val bea = signUp("Bea")
        repo.signOut()
        val al = signUp("Al") // group owner
        val group = repo.addGroup(Group(id = newId(), name = "Flat", currency = Currencies.EUR, memberIds = listOf(bea.uid, cy.uid)))
            .getOrThrow()

        signInAs(bea)
        val expense = repo.addExpense(dinner(group.id, bea.uid, cy.uid)).getOrThrow()

        signInAs(cy) // a participant, but neither creator nor owner
        val denied = repo.updateExpense(expense.copy(title = "Mine now"), 1, "Because")
        assertTrue(denied.isFailure)
        assertTrue(
            denied.exceptionOrNull()?.message.orEmpty(),
            denied.exceptionOrNull()?.message.orEmpty().contains("the group owner can change it")
        )
        assertTrue(repo.deleteExpense(expense.id).isFailure)
        assertEquals(1L, storedVersion(expense.id))

        signInAs(al) // owner, not a participant
        val edited = repo.updateExpense(expense.copy(title = "Groceries"), 1, "Wrong title").getOrThrow()
        assertEquals(2, edited.version)
        assertEquals(bea.uid, edited.createdBy)
        assertEquals(2L, storedVersion(expense.id))
    }

    @Test
    fun softDeleteAndRestore_hideAndShowWithVersionsAndRevisions() = runBlocking {
        val bea = signUp("Bea")
        repo.signOut()
        val al = signUp("Al")
        val expense = repo.addExpense(dinner(null, al.uid, bea.uid)).getOrThrow()
        within { repo.expenses.first { list -> list.any { it.id == expense.id } } }

        repo.deleteExpense(expense.id).getOrThrow()
        within { repo.expenses.first { list -> list.none { it.id == expense.id } } }
        val stored = firestore.collection("expenses").document(expense.id).get(Source.SERVER).await()
        assertTrue("soft delete keeps the document", stored.exists())
        assertEquals(true, stored.getBoolean("deleted"))
        assertEquals(2L, stored.getLong("version"))

        assertTrue("deleting again is a no-op", repo.deleteExpense(expense.id).isSuccess)
        assertEquals(2L, storedVersion(expense.id))

        repo.restoreExpense(expense.id).getOrThrow()
        val restored = within { repo.expenses.first { list -> list.any { it.id == expense.id } } }.single { it.id == expense.id }
        assertEquals(3, restored.version)
        assertFalse(restored.deleted)
        assertTrue("restoring again is a no-op", repo.restoreExpense(expense.id).isSuccess)
        assertEquals(3L, storedVersion(expense.id))

        repo.updateExpense(restored.copy(title = "Supper"), 3, "Renamed").getOrThrow()

        val revisions = repo.loadRevisions(expense.id).getOrThrow()
        assertEquals(listOf(4, 3, 2), revisions.map { it.version })
        assertEquals(listOf(RevisionKind.EDITED, RevisionKind.RESTORED, RevisionKind.DELETED), revisions.map { it.kind })
        assertEquals(listOf("Renamed", "", ""), revisions.map { it.reason })
        assertEquals(listOf(false, true, false), revisions.map { it.before.deleted })
        assertTrue(revisions.all { it.editedBy == al.uid && it.before.id == expense.id })
    }

    private companion object {
        const val PASSWORD = "pass123456"
    }
}
