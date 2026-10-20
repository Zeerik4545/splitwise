package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** settlements/{id} rules, schema v2. */
@RunWith(AndroidJUnit4::class)
class SettlementRulesTest {

    private val db get() = Emulators.db

    @Test
    fun create_validationMatrix() = runBlocking<Unit> {
        val me = newUser()
        val friend = uniqueId("friend")
        fun valid(id: String) = v2Settlement(id, me.uid, friend)

        val okId = uniqueId(SETTLEMENTS)
        db.collection(SETTLEMENTS).document(okId).set(valid(okId)).awaitWithin()
        // The recipient may record it too.
        val okId2 = uniqueId(SETTLEMENTS)
        db.collection(SETTLEMENTS).document(okId2).set(v2Settlement(okId2, friend, me.uid, creator = me.uid)).awaitWithin()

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
        ))
    }

    @Test
    fun access_participantsOnly() = runBlocking<Unit> {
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
        ref.update("amountMinor", 3000L).awaitWithin()

        signIn(outsider)
        expectDenied("outsider get") { ref.get().awaitWithin() }
        val listOutsider = db.collection(SETTLEMENTS).whereArrayContains("participantIds", outsider.uid).get().awaitWithin()
        assertTrue(listOutsider.documents.none { it.id == id })
        expectDenied("outsider list scoped to someone else's uid") {
            db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        }
        expectDenied("unscoped list") { db.collection(SETTLEMENTS).get().awaitWithin() }
        expectDenied("outsider update") { ref.update("amountMinor", 1L).awaitWithin() }
        expectDenied("outsider delete") { ref.delete().awaitWithin() }

        signIn(b)
        ref.delete().awaitWithin()
    }

    @Test
    fun update_keepsImmutablesAndV2Shape() = runBlocking<Unit> {
        val a = newUser()
        val friend = uniqueId("friend")
        val id = uniqueId(SETTLEMENTS)
        val ref = db.collection(SETTLEMENTS).document(id)
        ref.set(v2Settlement(id, a.uid, friend)).awaitWithin()

        assertUpdatesDenied(ref, mapOf(
            "change id" to mapOf("id" to "other"),
            "change createdBy (to the other participant)" to mapOf("createdBy" to friend),
            "change createdAt" to mapOf("createdAt" to Timestamp.now()),
            "change currency" to mapOf("currency" to "EUR"),
            "remove schemaVersion" to mapOf("schemaVersion" to FieldValue.delete()),
            "float amountMinor" to mapOf("amountMinor" to 10.5),
            "turn into settle-to-self" to mapOf("toMemberId" to a.uid),
        ))

        ref.update("timestamp", System.currentTimeMillis()).awaitWithin()
    }

    @Test
    fun idempotentRetry_blindSetDenied_unchangedImmutablesAllowed() = runBlocking<Unit> {
        val a = newUser()
        val id = uniqueId(SETTLEMENTS)
        val ref = db.collection(SETTLEMENTS).document(id)
        val doc = v2Settlement(id, a.uid, uniqueId("friend"))
        ref.set(doc).awaitWithin()

        expectDenied("blind retry of the same set()") { ref.set(doc).awaitWithin() }
        ref.set(ref.get().awaitWithin().data!!).awaitWithin()
    }

    @Test
    fun legacyV1_readableByParticipants_butReadOnly() = runBlocking<Unit> {
        val a = newUser()
        val outsider = newUser()
        val id = uniqueId(SETTLEMENTS)
        seedLegacyDoc(SETTLEMENTS, id, mapOf(
            "id" to id, "groupId" to "", "fromMemberId" to a.uid, "toMemberId" to "legacy_friend",
            "participantIds" to listOf(a.uid, "legacy_friend"), "amount" to 25.0,
            "timestamp" to System.currentTimeMillis(),
        ))
        val ref = db.collection(SETTLEMENTS).document(id)

        signIn(a)
        assertTrue(ref.get().awaitWithin().exists())
        val list = db.collection(SETTLEMENTS).whereArrayContains("participantIds", a.uid).get().awaitWithin()
        assertTrue(list.documents.any { it.id == id })
        expectDenied("v1 update") { ref.update("amount", 30.0).awaitWithin() }

        signIn(outsider)
        expectDenied("outsider get v1") { ref.get().awaitWithin() }
    }
}
