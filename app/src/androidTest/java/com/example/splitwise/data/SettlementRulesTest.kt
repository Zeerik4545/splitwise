package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** settlements/{id} rules: schema v2 + M6 (note, linked reversal, immutable history). */
@RunWith(AndroidJUnit4::class)
class SettlementRulesTest {

    private val db get() = Emulators.db

    @Test
    fun create_validationMatrix() = runBlocking<Unit> {
        val me = newUser()
        val friend = uniqueId("friend")
        fun valid(id: String) = v2Settlement(id, me.uid, friend)

        val okId = uniqueId(SETTLEMENTS)
        db.collection(SETTLEMENTS).document(okId).set(valid(okId) + ("note" to "Cash at lunch")).awaitWithin()
        // The recipient may record it too; a 500-char note is fine.
        val okId2 = uniqueId(SETTLEMENTS)
        db.collection(SETTLEMENTS).document(okId2)
            .set(v2Settlement(okId2, friend, me.uid, creator = me.uid) + ("note" to "x".repeat(500))).awaitWithin()

        assertCreatesDenied(SETTLEMENTS, mapOf<String, (String) -> Map<String, Any?>>(
            "amountMinor as string" to { valid(it) + ("amountMinor" to "2500") },
            "amountMinor float 10.5" to { valid(it) + ("amountMinor" to 10.5) },
            "amountMinor zero" to { valid(it) + ("amountMinor" to 0L) },
            "amountMinor negative" to { valid(it) + ("amountMinor" to -1L) },
            "amountMinor over max" to { valid(it) + ("amountMinor" to 100_000_000_001L) },
            "unsupported currency" to { valid(it) + ("currency" to "BTC") },
            "missing schemaVersion" to { valid(it) - "schemaVersion" },
            "createdBy someone else" to { valid(it) + ("createdBy" to friend) },
            "createdAt client timestamp" to { valid(it) + ("createdAt" to Timestamp.now()) },
            "extra field" to { valid(it) + ("hacked" to true) },
            "id != document id" to { valid(it) + ("id" to "other") },
            "settle to self" to {
                valid(it) + mapOf("toMemberId" to me.uid, "participantIds" to listOf(me.uid, me.uid))
            },
            "creator not a participant" to {
                val x = uniqueId("x")
                valid(it) + mapOf("fromMemberId" to x, "participantIds" to listOf(x, friend))
            },
            "participantIds has 3 entries" to {
                valid(it) + ("participantIds" to listOf(me.uid, friend, uniqueId("x")))
            },
            "participantIds missing recipient" to {
                valid(it) + ("participantIds" to listOf(me.uid, uniqueId("x")))
            },
            "legacy v1 shape" to {
                mapOf(
                    "id" to it, "groupId" to "", "fromMemberId" to me.uid, "toMemberId" to friend,
                    "participantIds" to listOf(me.uid, friend), "amount" to 25.0,
                    "timestamp" to System.currentTimeMillis(),
                )
            },
            // M6
            "missing note" to { valid(it) - "note" },
            "note not a string" to { valid(it) + ("note" to 5L) },
            "note over 500" to { valid(it) + ("note" to "x".repeat(501)) },
            "reason without reversalOf" to { valid(it) + ("reason" to "why") },
        ))
    }

    @Test
    fun access_participantsOnly_andNoUpdateOrDelete() = runBlocking<Unit> {
        val a = newUser()
        val b = newUser()
        val outsider = newUser()

        signIn(a)
        val id = uniqueId(SETTLEMENTS)
        val ref = db.collection(SETTLEMENTS).document(id)
        ref.set(v2Settlement(id, a.uid, b.uid)).awaitWithin()
        assertTrue(ref.get().awaitWithin().exists())
        val listA = db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        assertTrue(listA.documents.any { it.id == id })

        signIn(b)
        assertTrue(ref.get().awaitWithin().exists())

        signIn(outsider)
        expectDenied("outsider get") { ref.get().awaitWithin() }
        val listOutsider = db.collection(SETTLEMENTS).whereArrayContains("participantIds", outsider.uid).get().awaitWithin()
        assertTrue(listOutsider.documents.none { it.id == id })
        expectDenied("outsider list scoped to someone else's uid") {
            db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        }
        expectDenied("unscoped list") { db.collection(SETTLEMENTS).get().awaitWithin() }

        // M6: settlements are immutable history, for participants too.
        for (user in listOf(a, b, outsider)) {
            signIn(user)
            assertAllDenied("writes to an existing settlement by ${user.email}", mapOf(
                "update amount" to { ref.update("amountMinor", 3000L).awaitWithin() },
                "update timestamp" to { ref.update("timestamp", System.currentTimeMillis()).awaitWithin() },
                "update note" to { ref.update("note", "edited").awaitWithin() },
                "add reversalOf" to { ref.update(mapOf("reversalOf" to "x", "reason" to "y")).awaitWithin() },
                "delete" to { ref.delete().awaitWithin() },
            ))
        }
        signIn(a)
        assertEquals(2500L, ref.get().awaitWithin().getLong("amountMinor"))
    }

    @Test
    fun idempotentRetry_anySecondSetIsDenied_soCreateOnceReadsItBack() = runBlocking<Unit> {
        val a = newUser()
        val id = uniqueId(SETTLEMENTS)
        val ref = db.collection(SETTLEMENTS).document(id)
        val doc = v2Settlement(id, a.uid, uniqueId("friend"))
        ref.set(doc).awaitWithin()

        expectDenied("blind retry of the same set()") { ref.set(doc).awaitWithin() }
        expectDenied("re-set of the stored data") { ref.set(ref.get().awaitWithin().data!!).awaitWithin() }
        assertTrue(ref.get().awaitWithin().exists())
    }

    @Test
    fun reversal_onceByEitherParticipant_withMatchingShape() = runBlocking<Unit> {
        val b = newUser()
        val a = newUser()
        val id = uniqueId(SETTLEMENTS)
        val original = v2Settlement(id, a.uid, b.uid)
        db.collection(SETTLEMENTS).document(id).set(original).awaitWithin()
        val reversalRef = db.collection(SETTLEMENTS).document("reversal__$id")

        // The recipient reverses it.
        signIn(b)
        reversalRef.set(v2Reversal(original, creator = b.uid)).awaitWithin()
        val stored = reversalRef.get().awaitWithin()
        assertEquals(id, stored.getString("reversalOf"))
        assertEquals(b.uid, stored.getString("fromMemberId"))

        // Never twice: neither participant can write the reversal id again, nor delete it.
        signIn(a)
        assertAllDenied("second reversal", mapOf(
            "payer reverses again" to { reversalRef.set(v2Reversal(original, creator = a.uid, reason = "again")).awaitWithin() },
            "delete the reversal" to { reversalRef.delete().awaitWithin() },
        ))
        // The reversal itself can't be reversed (deterministic id of the reversal-of-a-reversal).
        val reversalDoc = v2Reversal(original, creator = b.uid) + ("id" to "reversal__$id")
        signIn(b)
        expectDenied("reversal of a reversal") {
            db.collection(SETTLEMENTS).document("reversal__reversal__$id")
                .set(v2Reversal(reversalDoc, creator = b.uid)).awaitWithin()
        }
        // The original is unchanged and still readable.
        assertEquals(a.uid, db.collection(SETTLEMENTS).document(id).get().awaitWithin().getString("fromMemberId"))
    }

    @Test
    fun reversal_mismatchesAndNonParticipants_areDenied() = runBlocking<Unit> {
        val member = newUser() // group member, not part of the payment
        val outsider = newUser()
        val b = newUser()
        val a = newUser()
        val g = uniqueId(GROUPS)
        db.collection(GROUPS).document(g).set(v2Group(g, a.uid, listOf(a.uid, b.uid, member.uid))).awaitWithin()
        val id = uniqueId(SETTLEMENTS)
        val original = v2Settlement(id, a.uid, b.uid) + ("groupId" to g)
        db.collection(SETTLEMENTS).document(id).set(original).awaitWithin()
        val rid = "reversal__$id"
        fun reversal(creator: String = a.uid) = v2Reversal(original, creator)

        fun create(doc: Map<String, Any?>, docId: String = rid): suspend () -> Unit = {
            db.collection(SETTLEMENTS).document(docId).set(doc).awaitWithin()
        }
        assertAllDenied("bad reversals by the payer", mapOf(
            "amount differs" to create(reversal() + ("amountMinor" to 2400L)),
            "currency differs" to create(reversal() + ("currency" to "EUR")),
            "group differs" to create(reversal() + ("groupId" to "")),
            "parties not swapped" to create(reversal() + mapOf("fromMemberId" to a.uid, "toMemberId" to b.uid)),
            "missing reason" to create(reversal() - "reason"),
            "empty reason" to create(reversal() + ("reason" to "")),
            "reason over 200" to create(reversal() + ("reason" to "x".repeat(201))),
            "id not reversal__{original}" to create(reversal() + ("id" to "reversal__other"), docId = "reversal__other"),
            "reversal of a missing payment" to {
                val missing = uniqueId(SETTLEMENTS)
                create(reversal() + mapOf("id" to "reversal__$missing", "reversalOf" to missing), docId = "reversal__$missing")()
            },
            // A plain payment can't squat the reversal id.
            "plain payment with the reversal id" to create(v2Settlement(rid, b.uid, a.uid, creator = a.uid) + ("groupId" to g)),
        ))

        signIn(member)
        expectDenied("group member who isn't in the payment") { create(reversal(creator = member.uid))() }
        signIn(outsider)
        expectDenied("outsider") { create(reversal(creator = outsider.uid))() }

        signIn(a)
        create(reversal())()
        // Group members still see both.
        signIn(member)
        assertEquals(setOf(id, rid), db.collection(SETTLEMENTS).whereEqualTo("groupId", g).get().awaitWithin().documents.map { it.id }.toSet())
    }

    @Test
    fun preM6Docs_withoutNote_areReadable_andReversible() = runBlocking<Unit> {
        val b = newUser()
        val a = newUser()
        val id = uniqueId(SETTLEMENTS)
        val preM6 = mapOf(
            "id" to id, "groupId" to "", "currency" to "USD", "amountMinor" to 1200L,
            "fromMemberId" to a.uid, "toMemberId" to b.uid, "participantIds" to listOf(a.uid, b.uid),
            "timestamp" to System.currentTimeMillis(), "createdBy" to a.uid, "createdAt" to Timestamp.now(), "schemaVersion" to 2L,
        )
        seedLegacyDoc(SETTLEMENTS, id, preM6)
        val ref = db.collection(SETTLEMENTS).document(id)
        assertTrue(ref.get().awaitWithin().exists())
        assertTrue(db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin().documents.any { it.id == id })

        db.collection(SETTLEMENTS).document("reversal__$id")
            .set(v2Reversal(preM6 + ("note" to ""), creator = a.uid)).awaitWithin()
    }

    @Test
    fun legacyV1_readableByParticipants_butReadOnly_andNotReversible() = runBlocking<Unit> {
        val a = newUser()
        val outsider = newUser()
        val id = uniqueId(SETTLEMENTS)
        val v1 = mapOf(
            "id" to id, "groupId" to "", "fromMemberId" to a.uid, "toMemberId" to "legacy_friend",
            "participantIds" to listOf(a.uid, "legacy_friend"), "amount" to 25.0,
            "timestamp" to System.currentTimeMillis(),
        )
        seedLegacyDoc(SETTLEMENTS, id, v1)
        val ref = db.collection(SETTLEMENTS).document(id)

        signIn(a)
        assertTrue(ref.get().awaitWithin().exists())
        val list = db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        assertTrue(list.documents.any { it.id == id })
        expectDenied("v1 update") { ref.update("amount", 30.0).awaitWithin() }
        expectDenied("reverse a v1 payment") {
            val reversal = v2Settlement("reversal__$id", "legacy_friend", a.uid, creator = a.uid) + mapOf("reversalOf" to id, "reason" to "old")
            db.collection(SETTLEMENTS).document("reversal__$id").set(reversal).awaitWithin()
        }

        signIn(outsider)
        expectDenied("outsider get v1") { ref.get().awaitWithin() }
    }
}
