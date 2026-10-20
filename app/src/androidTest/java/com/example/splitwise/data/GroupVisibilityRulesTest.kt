package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Group ledger visibility: every group member reads all the group's expenses and settlements. */
@RunWith(AndroidJUnit4::class)
class GroupVisibilityRulesTest {

    private val db get() = Emulators.db

    @Test
    fun membersReadWholeGroupLedger_outsidersAndDirectItemsUnaffected() = runBlocking<Unit> {
        val c = newUser() // member, not a participant
        val outsider = newUser()
        val b = newUser()
        val a = newUser()

        val g = uniqueId(GROUPS)
        val groupRef = db.collection(GROUPS).document(g)
        groupRef.set(v2Group(g, a.uid, listOf(a.uid, b.uid, c.uid))).awaitWithin()
        val e = uniqueId(EXPENSES)
        val expenseRef = db.collection(EXPENSES).document(e)
        expenseRef.set(v2Expense(e, a.uid, b.uid) + ("groupId" to g)).awaitWithin()
        val s = uniqueId(SETTLEMENTS)
        val settlementRef = db.collection(SETTLEMENTS).document(s)
        settlementRef.set(v2Settlement(s, a.uid, b.uid) + ("groupId" to g)).awaitWithin()
        val d = uniqueId(EXPENSES)
        val directRef = db.collection(EXPENSES).document(d)
        directRef.set(v2Expense(d, a.uid, b.uid)).awaitWithin()
        val ds = uniqueId(SETTLEMENTS)
        val directSettlementRef = db.collection(SETTLEMENTS).document(ds)
        directSettlementRef.set(v2Settlement(ds, a.uid, b.uid)).awaitWithin()

        signIn(c)
        assertTrue(expenseRef.get().awaitWithin().exists())
        assertTrue(settlementRef.get().awaitWithin().exists())
        val expenses = db.collection(EXPENSES).whereEqualTo("groupId", g).get().awaitWithin()
        assertTrue(expenses.documents.map { it.id } == listOf(e))
        val settlements = db.collection(SETTLEMENTS).whereEqualTo("groupId", g).get().awaitWithin()
        assertTrue(settlements.documents.map { it.id } == listOf(s))
        // The participant query still works and only returns c's own items.
        val own = db.collection(EXPENSES).whereArrayContains("participantIds", c.uid).get().awaitWithin()
        assertTrue(own.isEmpty)
        assertAllDenied("member reads of direct items", mapOf(
            "get direct expense" to { directRef.get().awaitWithin() },
            "get direct settlement" to { directSettlementRef.get().awaitWithin() },
            "list direct expenses (groupId == '')" to { db.collection(EXPENSES).whereEqualTo("groupId", "").get().awaitWithin() },
            "list direct settlements (groupId == '')" to {
                db.collection(SETTLEMENTS).whereEqualTo("groupId", "").get().awaitWithin()
            },
            "write a group expense as non-participant" to { expenseRef.update("title", "Edited").awaitWithin() },
        ))

        signIn(outsider)
        assertAllDenied("outsider reads", mapOf(
            "get group expense" to { expenseRef.get().awaitWithin() },
            "get group settlement" to { settlementRef.get().awaitWithin() },
            "list group expenses" to { db.collection(EXPENSES).whereEqualTo("groupId", g).get().awaitWithin() },
            "list group settlements" to { db.collection(SETTLEMENTS).whereEqualTo("groupId", g).get().awaitWithin() },
            "list unknown group" to { db.collection(EXPENSES).whereEqualTo("groupId", uniqueId(GROUPS)).get().awaitWithin() },
        ))

        // Visibility follows membership: after leaving, c loses access.
        signIn(c)
        groupRef.update("memberIds", FieldValue.arrayRemove(c.uid)).awaitWithin()
        assertAllDenied("ex-member reads", mapOf(
            "get group expense" to { expenseRef.get().awaitWithin() },
            "list group expenses" to { db.collection(EXPENSES).whereEqualTo("groupId", g).get().awaitWithin() },
        ))

        // Participants keep direct access as before.
        signIn(b)
        assertTrue(directRef.get().awaitWithin().exists())
        assertTrue(expenseRef.get().awaitWithin().exists())
    }
}
