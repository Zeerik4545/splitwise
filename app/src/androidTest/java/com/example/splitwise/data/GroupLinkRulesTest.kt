package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Join links: groups.joinToken, groupLinks/{token}, and link joins with groups/{id}/joins/{uid}. */
@RunWith(AndroidJUnit4::class)
class GroupLinkRulesTest {

    private val db get() = Emulators.db

    private fun groupRef(id: String) = db.collection(GROUPS).document(id)
    private fun linkRef(token: String) = db.collection(GROUP_LINKS).document(token)
    private fun joinRef(groupId: String, uid: String) = groupRef(groupId).collection("joins").document(uid)
    private fun newToken() = db.collection(GROUP_LINKS).document().id

    private fun link(groupId: String, creator: String): Map<String, Any?> = mapOf(
        "groupId" to groupId,
        "groupName" to "Ski Trip",
        "createdBy" to creator,
        "createdAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 2,
    )

    /** Sets the group's joinToken and creates its link doc in one batch; [old] is deleted with it (reset). */
    private suspend fun writeLink(
        groupId: String,
        creator: String,
        old: String? = null,
        token: String = newToken(),
        linkDoc: Map<String, Any?> = link(groupId, creator),
    ): String {
        val batch = db.batch().update(groupRef(groupId), "joinToken", token).set(linkRef(token), linkDoc)
        old?.let { batch.delete(linkRef(it)) }
        batch.commit().awaitWithin()
        return token
    }

    /** The app's join batch: add [uid] to memberIds + joins/{uid} with [token]. */
    private suspend fun join(groupId: String, uid: String, token: String, members: Any = FieldValue.arrayUnion(uid)) {
        db.batch()
            .update(groupRef(groupId), "memberIds", members)
            .set(joinRef(groupId, uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp()))
            .commit().awaitWithin()
    }

    /** A group owned by [owner] (left signed in) with [members]. */
    private suspend fun newGroup(owner: TestUser, members: List<String> = listOf(owner.uid)): String {
        signIn(owner)
        val id = uniqueId(GROUPS)
        groupRef(id).set(v2Group(id, owner.uid, members)).awaitWithin()
        return id
    }

    private suspend fun joinToken(groupId: String) = groupRef(groupId).get().awaitWithin().getString("joinToken")

    @Test
    fun memberCreatesLink_nonOwnerCannotReset_ownerResets() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))

        signIn(member)
        val first = writeLink(id, member.uid)
        assertEquals(first, joinToken(id))

        assertAllDenied("member link changes", mapOf(
            "member resets an existing link" to { writeLink(id, member.uid, old = first) },
            "member replaces the token, old link kept" to { writeLink(id, member.uid) },
            "member removes the token" to { groupRef(id).update("joinToken", FieldValue.delete()).awaitWithin() },
            "member deletes the link doc" to { linkRef(first).delete().awaitWithin() },
            "link doc for a token the group doesn't have" to { linkRef(newToken()).set(link(id, member.uid)).awaitWithin() },
        ))

        signIn(owner)
        val second = writeLink(id, owner.uid, old = first)
        assertEquals(second, joinToken(id))
        assertFalse(linkRef(first).get().awaitWithin().exists())
        assertTrue(linkRef(second).get().awaitWithin().exists())
    }

    /** The app's delete: the group and its link doc in one batch (the link rule reads the group as it was before). */
    @Test
    fun ownerDeletesGroupWithItsLink_oneBatch() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))
        val token = writeLink(id, owner.uid)

        signIn(member)
        expectDenied("member deletes the group and its link") {
            db.batch().delete(groupRef(id)).delete(linkRef(token)).commit().awaitWithin()
        }

        signIn(owner)
        db.batch().delete(groupRef(id)).delete(linkRef(token)).commit().awaitWithin()
        assertFalse(linkRef(token).get().awaitWithin().exists())
    }

    @Test
    fun firstLink_validationMatrix() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val outsider = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))
        val otherGroup = newGroup(owner)

        signIn(member)
        assertAllDenied("first link creates", mapOf(
            "token without link doc" to { groupRef(id).update("joinToken", newToken()).awaitWithin() },
            "token plus a rename" to {
                val token = newToken()
                db.batch().update(groupRef(id), mapOf("joinToken" to token, "name" to "Renamed"))
                    .set(linkRef(token), link(id, member.uid)).commit().awaitWithin()
            },
            "short token" to { writeLink(id, member.uid, token = "abc123") },
            "token with symbols" to { writeLink(id, member.uid, token = newToken() + "-x") },
            "wrong groupName" to { writeLink(id, member.uid, linkDoc = link(id, member.uid) + ("groupName" to "Free money")) },
            "createdBy someone else" to { writeLink(id, member.uid, linkDoc = link(id, owner.uid)) },
            "client createdAt" to { writeLink(id, member.uid, linkDoc = link(id, member.uid) + ("createdAt" to Timestamp.now())) },
            "missing schemaVersion" to { writeLink(id, member.uid, linkDoc = link(id, member.uid) - "schemaVersion") },
            "extra field" to { writeLink(id, member.uid, linkDoc = link(id, member.uid) + ("memberIds" to listOf(outsider.uid))) },
            "link pointing at a group they're not in" to {
                val token = newToken()
                db.batch().update(groupRef(id), "joinToken", token).set(linkRef(token), link(otherGroup, member.uid))
                    .commit().awaitWithin()
            },
        ))
        assertEquals(null, joinToken(id))

        signIn(outsider)
        expectDenied("outsider creates a link") { writeLink(id, outsider.uid) }
    }

    @Test
    fun linkDoc_anySignedInUserCanGet_nobodyCanList() = runBlocking<Unit> {
        val owner = newUser()
        val id = newGroup(owner)
        val token = writeLink(id, owner.uid)

        newUser() // a stranger, now signed in
        val doc = linkRef(token).get().awaitWithin()
        assertEquals(id, doc.getString("groupId"))
        assertEquals("Ski Trip", doc.getString("groupName"))
        assertAllDenied("stranger reads", mapOf(
            "list all links" to { db.collection(GROUP_LINKS).get().awaitWithin() },
            "query links by group" to { db.collection(GROUP_LINKS).whereEqualTo("groupId", id).get().awaitWithin() },
            "get the group" to { groupRef(id).get().awaitWithin() },
            "delete the link" to { linkRef(token).delete().awaitWithin() },
        ))

        Emulators.auth.signOut()
        expectDenied("signed-out get") { linkRef(token).get().awaitWithin() }
    }

    @Test
    fun join_withCurrentToken_only() = runBlocking<Unit> {
        val owner = newUser()
        val joiner = newUser()
        val late = newUser()
        val id = newGroup(owner)
        val old = writeLink(id, owner.uid)

        signIn(joiner)
        join(id, joiner.uid, old)
        assertTrue(groupRef(id).get().awaitWithin().exists()) // readable now: a member
        assertEquals(old, joinRef(id, joiner.uid).get().awaitWithin().getString("token"))

        // Leaving and rejoining with the same link works (joins/{uid} is updated).
        groupRef(id).update("memberIds", FieldValue.arrayRemove(joiner.uid)).awaitWithin()
        join(id, joiner.uid, old)

        signIn(owner)
        assertTrue(joinRef(id, joiner.uid).get().awaitWithin().exists()) // members read joins
        val current = writeLink(id, owner.uid, old = old)

        signIn(late)
        assertAllDenied("joins without the current token", mapOf(
            "old token after a reset" to { join(id, late.uid, old) },
            "made-up token" to { join(id, late.uid, newToken()) },
            "group update without joins doc" to { groupRef(id).update("memberIds", FieldValue.arrayUnion(late.uid)).awaitWithin() },
            "joins doc without group update" to {
                joinRef(id, late.uid).set(mapOf("token" to current, "joinedAt" to FieldValue.serverTimestamp())).awaitWithin()
            },
        ))
        join(id, late.uid, current)
    }

    @Test
    fun joiner_canOnlyAddThemselves() = runBlocking<Unit> {
        val owner = newUser()
        val friend = newUser()
        val joiner = newUser()
        val id = newGroup(owner)
        val token = writeLink(id, owner.uid)

        signIn(joiner)
        assertAllDenied("joiner extras", mapOf(
            "adds someone else too" to { join(id, joiner.uid, token, FieldValue.arrayUnion(joiner.uid, friend.uid)) },
            "adds only someone else" to {
                db.batch().update(groupRef(id), "memberIds", FieldValue.arrayUnion(friend.uid))
                    .set(joinRef(id, friend.uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp()))
                    .commit().awaitWithin()
            },
            "drops the owner" to { join(id, joiner.uid, token, listOf(joiner.uid)) },
            "duplicate padding" to { join(id, joiner.uid, token, listOf(owner.uid, joiner.uid, joiner.uid)) },
            "renames while joining" to {
                db.batch().update(groupRef(id), mapOf("memberIds" to FieldValue.arrayUnion(joiner.uid), "name" to "Mine"))
                    .set(joinRef(id, joiner.uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp()))
                    .commit().awaitWithin()
            },
            "changes the token while joining" to {
                db.batch().update(groupRef(id), mapOf("memberIds" to FieldValue.arrayUnion(joiner.uid), "joinToken" to newToken()))
                    .set(joinRef(id, joiner.uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp()))
                    .commit().awaitWithin()
            },
            "extra field in joins doc" to {
                db.batch().update(groupRef(id), "memberIds", FieldValue.arrayUnion(joiner.uid))
                    .set(joinRef(id, joiner.uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp(), "role" to "owner"))
                    .commit().awaitWithin()
            },
        ))
        expectDenied("joiner still isn't a member") { groupRef(id).get().awaitWithin() }
    }

    @Test
    fun alreadyMember_cannotJoin() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))
        val token = writeLink(id, owner.uid)

        signIn(member)
        expectDenied("member re-joins") { join(id, member.uid, token) }
    }

    @Test
    fun fiftyFirstMember_blocked() = runBlocking<Unit> {
        val owner = newUser()
        val fiftieth = newUser()
        val fiftyFirst = newUser()
        val id = newGroup(owner, listOf(owner.uid) + List(48) { uniqueId("m") })
        val token = writeLink(id, owner.uid)

        signIn(fiftieth)
        join(id, fiftieth.uid, token)

        signIn(fiftyFirst)
        expectDenied("51st member") { join(id, fiftyFirst.uid, token) }
    }

    private companion object {
        const val GROUP_LINKS = "groupLinks"
    }
}
