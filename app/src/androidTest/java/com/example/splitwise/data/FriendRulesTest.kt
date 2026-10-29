package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** users/{uid}.friendIds mutual add / remove rule (docs/FIRESTORE_SCHEMA.md, "M4 additions"). */
@RunWith(AndroidJUnit4::class)
class FriendRulesTest {

    private val db get() = Emulators.db
    private fun user(uid: String) = db.collection(USERS).document(uid)

    @Test
    fun anotherUser_mayOnlyAddTheirOwnUidToFriendIds() = runBlocking<Unit> {
        val b = newUser()
        val c = TestUser("c@test.com", uniqueId("c")) // only its uid is used, as b's existing friend
        user(b.uid).set(userDoc(b, friendIds = listOf(c.uid))).awaitWithin()
        val a = newUser()
        user(a.uid).set(userDoc(a)).awaitWithin()

        // Mutual add: both sides in one batch.
        db.batch()
            .update(user(a.uid), "friendIds", FieldValue.arrayUnion(b.uid))
            .update(user(b.uid), "friendIds", FieldValue.arrayUnion(a.uid))
            .commit().awaitWithin()
        assertEquals(listOf(c.uid, a.uid), user(b.uid).get().awaitWithin().get("friendIds"))
        // Already friends: re-adding is a no-op and allowed (a retried accept).
        user(b.uid).update("friendIds", FieldValue.arrayUnion(a.uid)).awaitWithin()

        val other = uniqueId("other")
        assertAllDenied("writes to another user's doc", mapOf(
            "add someone else's uid" to { user(b.uid).update("friendIds", FieldValue.arrayUnion(other)).awaitWithin() },
            "add self and someone else" to { user(b.uid).update("friendIds", FieldValue.arrayUnion(a.uid, other)).awaitWithin() },
            "remove a friend" to { user(b.uid).update("friendIds", FieldValue.arrayRemove(c.uid)).awaitWithin() },
            "pad with a duplicate of self" to { user(b.uid).update("friendIds", listOf(c.uid, a.uid, a.uid)).awaitWithin() },
            "rename" to { user(b.uid).update("name", "Hacked").awaitWithin() },
            "add self and rename" to {
                user(b.uid).update(mapOf("friendIds" to FieldValue.arrayUnion(a.uid), "name" to "Hacked")).awaitWithin()
            },
            "overwrite whole doc" to { user(b.uid).set(userDoc(b, listOf(c.uid, a.uid)) + ("name" to "X")).awaitWithin() },
            "delete" to { user(b.uid).delete().awaitWithin() },
            "create a doc for someone" to { user(other).set(mapOf("id" to other, "name" to "X", "email" to "x@y.z",
                "avatarColorHex" to 1L, "friendIds" to listOf(a.uid))).awaitWithin() },
        ))

        // Removing a friend from your own doc is still the owner's call.
        user(a.uid).update("friendIds", FieldValue.arrayRemove(b.uid)).awaitWithin()
    }

    @Test
    fun anotherUser_mayOnlyRemoveTheirOwnUidFromFriendIds() = runBlocking<Unit> {
        val b = newUser()
        val c = TestUser("c@test.com", uniqueId("c"))
        user(b.uid).set(userDoc(b, friendIds = listOf(c.uid))).awaitWithin()
        val a = newUser()
        user(a.uid).set(userDoc(a)).awaitWithin()
        db.batch()
            .update(user(a.uid), "friendIds", FieldValue.arrayUnion(b.uid))
            .update(user(b.uid), "friendIds", FieldValue.arrayUnion(a.uid))
            .commit().awaitWithin()

        assertAllDenied("unfriend writes to another user's doc", mapOf(
            "remove someone else's uid" to { user(b.uid).update("friendIds", FieldValue.arrayRemove(c.uid)).awaitWithin() },
            "remove self, pad with a duplicate" to { user(b.uid).update("friendIds", listOf(c.uid, c.uid)).awaitWithin() },
            "remove self and rename" to {
                user(b.uid).update(mapOf("friendIds" to FieldValue.arrayRemove(a.uid), "name" to "Hacked")).awaitWithin()
            },
        ))

        // Unfriend: both sides in one batch.
        db.batch()
            .update(user(a.uid), "friendIds", FieldValue.arrayRemove(b.uid))
            .update(user(b.uid), "friendIds", FieldValue.arrayRemove(a.uid))
            .commit().awaitWithin()
        assertEquals(listOf(c.uid), user(b.uid).get().awaitWithin().get("friendIds"))
        // Already removed: a no-op, allowed (a retried unfriend).
        user(b.uid).update("friendIds", FieldValue.arrayRemove(a.uid)).awaitWithin()
    }

    @Test
    fun acceptFriendInvitation_oneBatch() = runBlocking<Unit> {
        val v = newVerifiedUser()
        user(v.uid).set(userDoc(v)).awaitWithin()
        val a = newUser()
        user(a.uid).set(userDoc(a)).awaitWithin()
        val invitation = v2Invitation(v.email, a.uid)
        val invRef = db.collection(INVITATIONS).document(invitation["id"] as String)
        invRef.set(invitation).awaitWithin()

        signIn(v)
        db.batch()
            .update(invRef, "status", "ACCEPTED")
            .update(user(v.uid), "friendIds", FieldValue.arrayUnion(a.uid))
            .update(user(a.uid), "friendIds", FieldValue.arrayUnion(v.uid))
            .commit().awaitWithin()
        assertEquals(listOf(v.uid), user(a.uid).get().awaitWithin().get("friendIds"))
    }
}
