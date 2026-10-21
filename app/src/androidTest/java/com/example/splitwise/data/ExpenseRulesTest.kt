package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** expenses/{id} rules, schema v2. */
@RunWith(AndroidJUnit4::class)
class ExpenseRulesTest {

    private val db get() = Emulators.db

    @Test
    fun create_validationMatrix() = runBlocking<Unit> {
        val me = newUser()
        val friend = uniqueId("friend")
        fun valid(id: String) = v2Expense(id, me.uid, friend)

        // Positive control: the valid v2 doc is accepted, so the denials below are about one field each.
        val okId = uniqueId(EXPENSES)
        db.collection(EXPENSES).document(okId).set(valid(okId)).awaitWithin()
        val exactId = uniqueId(EXPENSES)
        db.collection(EXPENSES).document(exactId).set(
            valid(exactId) + mapOf("splitMethod" to "EXACT", "splitInputs" to mapOf(me.uid to 2500L, friend to 2500L))
        ).awaitWithin()

        assertCreatesDenied(EXPENSES, mapOf<String, (String) -> Map<String, Any?>>(
            "totalMinor as string" to { valid(it) + ("totalMinor" to "5000") },
            "totalMinor float 10.5" to { valid(it) + ("totalMinor" to 10.5) },
            "totalMinor whole float 5000.0" to { valid(it) + ("totalMinor" to 5000.0) },
            "totalMinor zero" to { valid(it) + ("totalMinor" to 0L) },
            "totalMinor negative" to { valid(it) + ("totalMinor" to -100L) },
            "totalMinor over max" to { valid(it) + ("totalMinor" to 100_000_000_001L) },
            "unsupported currency" to { valid(it) + ("currency" to "BTC") },
            "lowercase currency" to { valid(it) + ("currency" to "usd") },
            "missing schemaVersion" to { valid(it) - "schemaVersion" },
            "schemaVersion 1" to { valid(it) + ("schemaVersion" to 1) },
            "schemaVersion as string" to { valid(it) + ("schemaVersion" to "2") },
            "createdBy someone else" to { valid(it) + ("createdBy" to friend) },
            "createdAt client timestamp" to { valid(it) + ("createdAt" to Timestamp.now()) },
            "createdAt missing" to { valid(it) - "createdAt" },
            "extra field" to { valid(it) + ("hacked" to true) },
            "id != document id" to { valid(it) + ("id" to "other") },
            "creator not a participant" to {
                valid(it) + mapOf("paidById" to friend, "participantIds" to listOf(friend))
            },
            "payer not a participant" to { valid(it) + ("paidById" to uniqueId("stranger")) },
            "empty title" to { valid(it) + ("title" to "") },
            "title 101 chars" to { valid(it) + ("title" to "x".repeat(101)) },
            "notes 1001 chars" to { valid(it) + ("notes" to "x".repeat(1001)) },
            "empty category" to { valid(it) + ("category" to "") },
            "category 31 chars" to { valid(it) + ("category" to "x".repeat(31)) },
            "category not a string" to { valid(it) + ("category" to 1) },
            "empty splits" to { valid(it) + ("splits" to emptyList<Any>()) },
            "split amountMinor float" to {
                valid(it) + ("splits" to listOf(split(me.uid, 2500.5), split(friend, 2499L)))
            },
            "split amountMinor negative" to {
                valid(it) + ("splits" to listOf(split(me.uid, -1L), split(friend, 5001L)))
            },
            "last split item extra key" to {
                valid(it) + ("splits" to listOf(split(me.uid, 2500L), split(friend, 2500L) + ("x" to 1)))
            },
            "split item missing memberId" to {
                valid(it) + ("splits" to listOf(mapOf("amountMinor" to 5000L)))
            },
            // M5 fields: required on create, version 1, not deleted, never pre-stamped as updated.
            "missing splitMethod" to { valid(it) - "splitMethod" },
            "unknown splitMethod" to { valid(it) + ("splitMethod" to "RANDOM") },
            "missing splitInputs" to { valid(it) - "splitInputs" },
            "splitInputs as list" to { valid(it) + ("splitInputs" to listOf(1L)) },
            "splitInputs float value" to { valid(it) + ("splitInputs" to mapOf(me.uid to 50.5)) },
            "splitInputs negative value" to { valid(it) + ("splitInputs" to mapOf(me.uid to -1L)) },
            "splitInputs 101 keys" to { valid(it) + ("splitInputs" to (1..101).associate { n -> "m$n" to 1L }) },
            "missing version" to { valid(it) - "version" },
            "version 2" to { valid(it) + ("version" to 2L) },
            "version 0" to { valid(it) + ("version" to 0L) },
            "version as string" to { valid(it) + ("version" to "1") },
            "missing deleted" to { valid(it) - "deleted" },
            "deleted true" to { valid(it) + ("deleted" to true) },
            "deleted as string" to { valid(it) + ("deleted" to "false") },
            "updatedBy present" to { valid(it) + ("updatedBy" to me.uid) },
            "updatedAt present" to { valid(it) + ("updatedAt" to FieldValue.serverTimestamp()) },
            "legacy v1 shape" to {
                mapOf(
                    "id" to it, "groupId" to "", "title" to "Dinner", "totalAmount" to 50.0,
                    "paidById" to me.uid, "splits" to listOf(mapOf("memberId" to me.uid, "amount" to 50.0)),
                    "participantIds" to listOf(me.uid), "category" to "OTHER",
                    "timestamp" to System.currentTimeMillis(), "notes" to "",
                )
            },
        ))
    }

    @Test
    fun access_participantsOnly() = runBlocking<Unit> {
        val a = newUser()
        val b = newUser()
        val outsider = newUser()

        signIn(a)
        val id = uniqueId(EXPENSES)
        val ref = db.collection(EXPENSES).document(id)
        ref.set(v2Expense(id, a.uid, b.uid)).awaitWithin()
        assertTrue(ref.get().awaitWithin().exists())
        val listA = db.collection(EXPENSES).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        assertTrue(listA.documents.any { it.id == id })

        // The other participant can read. Edits are versioned (ExpenseRevisionRulesTest); a plain
        // update is never enough.
        signIn(b)
        assertTrue(ref.get().awaitWithin().exists())
        expectDenied("unversioned update") { ref.update(mapOf("title" to "Dinner (edited)")).awaitWithin() }

        signIn(outsider)
        expectDenied("outsider get") { ref.get().awaitWithin() }
        val listOutsider = db.collection(EXPENSES).whereArrayContains("participantIds", outsider.uid).get().awaitWithin()
        assertTrue("scoped list never leaks others' expenses", listOutsider.documents.none { it.id == id })
        expectDenied("outsider list scoped to someone else's uid") {
            db.collection(EXPENSES).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        }
        expectDenied("unscoped list") { db.collection(EXPENSES).get().awaitWithin() }
        expectDenied("outsider update") { ref.update("title", "Hacked").awaitWithin() }
        expectDenied("outsider delete") { ref.delete().awaitWithin() }

        signIn(a)
        expectDenied("creator hard delete") { ref.delete().awaitWithin() }
    }

    @Test
    fun idempotentRetry_secondSetDenied() = runBlocking<Unit> {
        val a = newUser()
        val id = uniqueId(EXPENSES)
        val ref = db.collection(EXPENSES).document(id)
        val doc = v2Expense(id, a.uid, uniqueId("friend"))
        ref.set(doc).awaitWithin()

        // A second identical set() is an update whose serverTimestamp() is a new request.time, so
        // createdAt "changes" and the retry is denied. The app must create in a transaction.
        expectDenied("blind retry of the same set()") { ref.set(doc).awaitWithin() }

        // Even re-writing the stored doc is denied (no version bump, no revision): the app creates
        // once and, on PERMISSION_DENIED, reads the doc back to see the write already happened.
        val stored = ref.get().awaitWithin().data!!
        expectDenied("re-writing the stored doc") { ref.set(stored).awaitWithin() }
    }

    @Test
    fun legacyV1_readableByParticipants_butReadOnly() = runBlocking<Unit> {
        val a = newUser()
        val outsider = newUser()
        val id = uniqueId(EXPENSES)
        seedLegacyDoc(EXPENSES, id, mapOf(
            "id" to id, "groupId" to "", "title" to "Old dinner", "totalAmount" to 50.0,
            "paidById" to a.uid, "participantIds" to listOf(a.uid, "legacy_friend"),
            "category" to "OTHER", "timestamp" to System.currentTimeMillis(), "notes" to "",
        ))
        val ref = db.collection(EXPENSES).document(id)

        signIn(a)
        assertTrue(ref.get().awaitWithin().exists())
        val list = db.collection(EXPENSES).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        assertTrue(list.documents.any { it.id == id })
        expectDenied("v1 update") { ref.update("title", "Edited").awaitWithin() }
        expectDenied("v1 overwritten in place with v2") {
            ref.set(v2Expense(id, a.uid, "legacy_friend")).awaitWithin()
        }

        signIn(outsider)
        expectDenied("outsider get v1") { ref.get().awaitWithin() }
    }
}
