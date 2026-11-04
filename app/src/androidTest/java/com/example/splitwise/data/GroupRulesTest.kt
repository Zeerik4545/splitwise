package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** groups/{id} rules, schema v2. */
@RunWith(AndroidJUnit4::class)
class GroupRulesTest {

    private val db get() = Emulators.db

    @Test
    fun create_validationMatrix() = runBlocking<Unit> {
        val me = newUser()
        val friend = uniqueId("friend")
        fun valid(id: String) = v2Group(id, me.uid, listOf(me.uid, friend))

        val okId = uniqueId(GROUPS)
        db.collection(GROUPS).document(okId).set(valid(okId)).awaitWithin()

        assertCreatesDenied(GROUPS, mapOf<String, (String) -> Map<String, Any?>>(
            "unsupported currency" to { valid(it) + ("currency" to "BTC") },
            "missing currency" to { valid(it) - "currency" },
            "missing schemaVersion" to { valid(it) - "schemaVersion" },
            "schemaVersion 1" to { valid(it) + ("schemaVersion" to 1) },
            "createdBy someone else" to { valid(it) + ("createdBy" to friend) },
            "createdAt client timestamp" to { valid(it) + ("createdAt" to Timestamp.now()) },
            "createdAt millis (v1 style)" to { valid(it) + ("createdAt" to System.currentTimeMillis()) },
            "extra field" to { valid(it) + ("hacked" to true) },
            "id != document id" to { valid(it) + ("id" to "other") },
            "creator not a member" to { valid(it) + ("memberIds" to listOf(friend)) },
            "no members" to { valid(it) + ("memberIds" to emptyList<String>()) },
            "51 members" to { valid(it) + ("memberIds" to listOf(me.uid) + List(50) { i -> "m$i" }) },
            "empty category" to { valid(it) + ("category" to "") },
            "category 31 chars" to { valid(it) + ("category" to "x".repeat(31)) },
            "category not a string" to { valid(it) + ("category" to 1) },
            "empty name" to { valid(it) + ("name" to "") },
            "name 101 chars" to { valid(it) + ("name" to "x".repeat(101)) },
            "legacy v1 shape" to {
                mapOf(
                    "id" to it, "name" to "Old", "category" to "TRIP",
                    "memberIds" to listOf(me.uid), "createdAt" to System.currentTimeMillis(),
                )
            },
        ))
    }

    @Test
    fun access_membersOnly_deleteByCreatorOnly() = runBlocking<Unit> {
        val a = newUser()
        val b = newUser()
        val outsider = newUser()

        signIn(a)
        val id = uniqueId(GROUPS)
        val ref = db.collection(GROUPS).document(id)
        ref.set(v2Group(id, a.uid, listOf(a.uid, b.uid))).awaitWithin()
        assertTrue(ref.get().awaitWithin().exists())
        val listA = db.collection(GROUPS).whereArrayContains("memberIds", a.uid).get().awaitWithin()
        assertTrue(listA.documents.any { it.id == id })

        signIn(b)
        assertTrue(ref.get().awaitWithin().exists())
        ref.update("name", "Ski Trip 2027").awaitWithin()
        expectDenied("member removes the creator") { ref.update("memberIds", listOf(b.uid)).awaitWithin() }
        expectDenied("non-creator member delete") { ref.delete().awaitWithin() }

        signIn(outsider)
        expectDenied("outsider get") { ref.get().awaitWithin() }
        val listOutsider = db.collection(GROUPS).whereArrayContains("memberIds", outsider.uid).get().awaitWithin()
        assertTrue(listOutsider.documents.none { it.id == id })
        expectDenied("unscoped list") { db.collection(GROUPS).get().awaitWithin() }
        expectDenied("outsider update") { ref.update("name", "Hacked").awaitWithin() }
        expectDenied("outsider delete") { ref.delete().awaitWithin() }

        signIn(a)
        ref.delete().awaitWithin()
    }

    @Test
    fun guests_shapeMatrix() = runBlocking<Unit> {
        val me = newUser()
        fun valid(id: String) = v2Group(id, me.uid) + ("guests" to listOf(guest("Sam"), guest("Kim")))

        for (ok in listOf<(String) -> Map<String, Any?>>(::valid, { v2Group(it, me.uid) + ("guests" to emptyList<Any>()) })) {
            val id = uniqueId(GROUPS)
            db.collection(GROUPS).document(id).set(ok(id)).awaitWithin()
        }

        assertCreatesDenied(GROUPS, mapOf<String, (String) -> Map<String, Any?>>(
            "guests not a list" to { valid(it) + ("guests" to "Sam") },
            "guest id without guest_ prefix" to { valid(it) + ("guests" to listOf(guest(id = "sam"))) },
            "guest id is a bare prefix" to { valid(it) + ("guests" to listOf(guest(id = "guest_"))) },
            "guest extra key" to { valid(it) + ("guests" to listOf(guest() + ("email" to "x@y.z"))) },
            "guest missing name" to { valid(it) + ("guests" to listOf(mapOf("id" to uniqueId("guest")))) },
            "guest empty name" to { valid(it) + ("guests" to listOf(guest(""))) },
            "guest name 101 chars" to { valid(it) + ("guests" to listOf(guest("x".repeat(101)))) },
            "last guest bad" to { valid(it) + ("guests" to listOf(guest(), guest(id = "bad"))) },
            "51 guests" to { valid(it) + ("guests" to List(51) { i -> guest("G$i") }) },
        ))
    }

    @Test
    fun membership_ownerMemberOutsider() = runBlocking<Unit> {
        val a = newUser()
        val b = newUser()
        val c = newUser()
        val outsider = newUser()
        val g1 = guest("Sam")

        signIn(a)
        val id = uniqueId(GROUPS)
        val ref = db.collection(GROUPS).document(id)
        ref.set(v2Group(id, a.uid, listOf(a.uid, b.uid, c.uid)) + ("guests" to listOf(g1))).awaitWithin()

        // Member (non-owner): rename, recategorize, add guests, leave. Nothing else.
        signIn(b)
        ref.update(mapOf("name" to "Renamed", "category" to "HOME")).awaitWithin()
        ref.update("guests", FieldValue.arrayUnion(guest("Kim"))).awaitWithin()
        assertAllDenied("member updates", mapOf(
            "remove a guest" to { ref.update("guests", FieldValue.arrayRemove(g1)).awaitWithin() },
            "replace guests" to { ref.update("guests", listOf(guest("Other"))).awaitWithin() },
            "remove another member" to { ref.update("memberIds", FieldValue.arrayRemove(c.uid)).awaitWithin() },
            "add a member" to { ref.update("memberIds", FieldValue.arrayUnion(outsider.uid)).awaitWithin() },
            "leave and rename together" to {
                ref.update(mapOf("memberIds" to FieldValue.arrayRemove(b.uid), "name" to "Bye")).awaitWithin()
            },
            "leave and add someone" to { ref.update("memberIds", listOf(a.uid, c.uid, outsider.uid)).awaitWithin() },
        ))
        ref.update("memberIds", FieldValue.arrayRemove(b.uid)).awaitWithin() // leave
        assertAllDenied("ex-member updates", mapOf(
            "rename after leaving" to { ref.update("name", "Back").awaitWithin() },
            "rejoin without invitation" to { ref.update("memberIds", FieldValue.arrayUnion(b.uid)).awaitWithin() },
        ))

        // Owner: any member/guest change; can't drop themselves.
        signIn(a)
        ref.update("memberIds", FieldValue.arrayRemove(c.uid)).awaitWithin()
        ref.update("guests", FieldValue.arrayRemove(g1)).awaitWithin()
        ref.update("memberIds", FieldValue.arrayUnion(b.uid)).awaitWithin()
        ref.update("memberIds", FieldValue.arrayUnion(uniqueId("new"))).awaitWithin()
        assertAllDenied("owner updates", mapOf(
            // One add per write (every app path; addsNoDeletedMember reads the one newcomer).
            "owner adds two members at once" to {
                ref.update("memberIds", FieldValue.arrayUnion(uniqueId("x"), uniqueId("y"))).awaitWithin()
            },
            "owner removes themselves" to { ref.update("memberIds", FieldValue.arrayRemove(a.uid)).awaitWithin() },
            "owner sets bad guest" to { ref.update("guests", listOf(guest(id = "nope"))).awaitWithin() },
        ))

        signIn(outsider)
        assertAllDenied("outsider updates", mapOf(
            "add guest" to { ref.update("guests", FieldValue.arrayUnion(guest())).awaitWithin() },
            "rename" to { ref.update("name", "Hacked").awaitWithin() },
            "add self" to { ref.update("memberIds", FieldValue.arrayUnion(outsider.uid)).awaitWithin() },
        ))
    }

    @Test
    fun update_keepsImmutablesAndV2Shape() = runBlocking<Unit> {
        val a = newUser()
        val friend = uniqueId("friend")
        val id = uniqueId(GROUPS)
        val ref = db.collection(GROUPS).document(id)
        ref.set(v2Group(id, a.uid, listOf(a.uid, friend))).awaitWithin()

        assertUpdatesDenied(ref, mapOf(
            "change id" to mapOf("id" to "other"),
            "change createdBy (to another member)" to mapOf("createdBy" to friend),
            "change createdAt" to mapOf("createdAt" to Timestamp.now()),
            "change currency" to mapOf("currency" to "EUR"),
            "change schemaVersion" to mapOf("schemaVersion" to 3),
            "remove schemaVersion" to mapOf("schemaVersion" to FieldValue.delete()),
            "extra field" to mapOf("hacked" to true),
        ))

        ref.update(mapOf("category" to "HOME", "memberIds" to listOf(a.uid, friend, uniqueId("new")))).awaitWithin()
    }

    @Test
    fun idempotentRetry_blindSetDenied_unchangedImmutablesAllowed() = runBlocking<Unit> {
        val a = newUser()
        val id = uniqueId(GROUPS)
        val ref = db.collection(GROUPS).document(id)
        val doc = v2Group(id, a.uid)
        ref.set(doc).awaitWithin()

        expectDenied("blind retry of the same set()") { ref.set(doc).awaitWithin() }
        ref.set(ref.get().awaitWithin().data!!).awaitWithin()
    }

    @Test
    fun legacyV1_readableByMembers_butReadOnly() = runBlocking<Unit> {
        val a = newUser()
        val outsider = newUser()
        val id = uniqueId(GROUPS)
        seedLegacyDoc(GROUPS, id, mapOf(
            "id" to id, "name" to "Old group", "category" to "TRIP",
            "memberIds" to listOf(a.uid), "createdAt" to System.currentTimeMillis(),
        ))
        val ref = db.collection(GROUPS).document(id)

        signIn(a)
        assertTrue(ref.get().awaitWithin().exists())
        val list = db.collection(GROUPS).whereArrayContains("memberIds", a.uid).get().awaitWithin()
        assertTrue(list.documents.any { it.id == id })
        expectDenied("v1 update") { ref.update("name", "Edited").awaitWithin() }

        signIn(outsider)
        expectDenied("outsider get v1") { ref.get().awaitWithin() }
    }
}
