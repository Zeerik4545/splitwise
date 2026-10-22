package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** groups/{id}/activity/{eventId}: the group's log, written by the actor in the batch it describes. */
@RunWith(AndroidJUnit4::class)
class GroupActivityRulesTest {

    private val db get() = Emulators.db

    private fun groupRef(id: String) = db.collection(GROUPS).document(id)
    private fun eventRef(groupId: String, eventId: String = uniqueId("event")) = groupRef(groupId).collection(ACTIVITY).document(eventId)
    private fun log(groupId: String) = groupRef(groupId).collection(ACTIVITY)

    private fun event(
        type: String,
        actor: String,
        subjectId: String? = null,
        subjectName: String? = null,
        details: Map<String, String> = emptyMap(),
    ): Map<String, Any?> = buildMap {
        put("type", type)
        put("actorId", actor)
        put("actorName", "Alice")
        subjectId?.let { put("subjectId", it) }
        subjectName?.let { put("subjectName", it) }
        put("details", details)
        put("createdAt", FieldValue.serverTimestamp())
        put("schemaVersion", 2)
    }

    /** The app's shape: [change] to the group (if any) and [event] in one batch. */
    private suspend fun withEvent(groupId: String, change: Map<String, Any?>?, event: Map<String, Any?>) {
        val batch = db.batch()
        change?.let { batch.update(groupRef(groupId), it) }
        batch.set(eventRef(groupId), event).commit().awaitWithin()
    }

    /** A group owned by [owner] (left signed in), created together with its GROUP_CREATED event. */
    private suspend fun newGroup(owner: TestUser, members: List<String> = listOf(owner.uid), guests: List<Map<String, String>> = emptyList()): String {
        signIn(owner)
        val id = uniqueId(GROUPS)
        db.batch()
            .set(groupRef(id), v2Group(id, owner.uid, members) + ("guests" to guests))
            .set(eventRef(id, id), event("GROUP_CREATED", owner.uid))
            .commit().awaitWithin()
        return id
    }

    @Test
    fun created_readByMembersOnly_neverChanged() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val outsider = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))

        assertAllDenied("owner rewrites history", mapOf(
            "update" to { eventRef(id, id).update("actorName", "Mallory").awaitWithin() },
            "delete" to { eventRef(id, id).delete().awaitWithin() },
            "another GROUP_CREATED for an existing group" to { eventRef(id).set(event("GROUP_CREATED", owner.uid)).awaitWithin() },
        ))

        signIn(member)
        val docs = log(id).orderBy("createdAt").get().awaitWithin().documents
        assertEquals(listOf(id), docs.map { it.id })
        assertEquals("GROUP_CREATED", docs.single().getString("type"))

        signIn(outsider)
        assertAllDenied("outsider reads", mapOf(
            "get" to { eventRef(id, id).get().awaitWithin() },
            "list" to { log(id).get().awaitWithin() },
            "log as a non-member" to { withEvent(id, null, event("GROUP_UPDATED", outsider.uid, details = mapOf("newName" to "Ski Trip"))) },
        ))
    }

    @Test
    fun createdEvent_validationMatrix() = runBlocking<Unit> {
        val me = newUser()
        val other = uniqueId("user")

        suspend fun create(eventId: String? = null, build: () -> Map<String, Any?>) {
            val id = uniqueId(GROUPS)
            db.batch().set(groupRef(id), v2Group(id, me.uid)).set(eventRef(id, eventId ?: id), build()).commit().awaitWithin()
        }

        val valid = event("GROUP_CREATED", me.uid)
        create { valid }
        assertAllDenied("GROUP_CREATED creates", mapOf(
            "event id isn't the group id" to { create(eventId = uniqueId("event")) { valid } },
            "actor is someone else" to { create { valid + ("actorId" to other) } },
            "client createdAt" to { create { valid + ("createdAt" to Timestamp.now()) } },
            "missing schemaVersion" to { create { valid - "schemaVersion" } },
            "missing details" to { create { valid - "details" } },
            "details not a map" to { create { valid + ("details" to "renamed") } },
            "unknown type" to { create { valid + ("type" to "GROUP_ARCHIVED") } },
            "extra field" to { create { valid + ("email" to "a@b.c") } },
            "empty actorName" to { create { valid + ("actorName" to "") } },
            "actorName 101 chars" to { create { valid + ("actorName" to "x".repeat(101)) } },
            "subjectName 101 chars" to { create { valid + mapOf("subjectId" to other, "subjectName" to "x".repeat(101)) } },
            "unknown details key" to { create { valid + ("details" to mapOf("email" to "a@b.c")) } },
            "details value 101 chars" to { create { valid + ("details" to mapOf("newName" to "x".repeat(101))) } },
            "via not LINK or INVITE" to { create { valid + ("details" to mapOf("via" to "EMAIL")) } },
            "event without the group" to {
                val id = uniqueId(GROUPS)
                eventRef(id, id).set(valid).awaitWithin()
            },
        ))
    }

    @Test
    fun memberEdits_logUpdatedAndGuestAdded_onlyWithTheChange() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))
        val sam = guest("Sam")
        val kai = guest("Kai")

        signIn(member)
        withEvent(
            id, mapOf("name" to "Office Crew"),
            event("GROUP_UPDATED", member.uid, details = mapOf("oldName" to "Ski Trip", "newName" to "Office Crew")),
        )
        withEvent(id, mapOf("category" to "HOME"), event("GROUP_UPDATED", member.uid, details = mapOf("oldCategory" to "TRIP", "newCategory" to "HOME")))
        withEvent(id, mapOf("guests" to FieldValue.arrayUnion(sam)), event("GUEST_ADDED", member.uid, sam["id"], sam["name"]))

        assertAllDenied("member events that don't match the batch", mapOf(
            "renamed without renaming" to {
                withEvent(id, null, event("GROUP_UPDATED", member.uid, details = mapOf("newName" to "Office Crew")))
            },
            "renamed to another name" to {
                withEvent(id, mapOf("name" to "Crew 2"), event("GROUP_UPDATED", member.uid, details = mapOf("newName" to "Other")))
            },
            "renamed without the new name" to { withEvent(id, mapOf("name" to "Crew 3"), event("GROUP_UPDATED", member.uid)) },
            "guest added without adding" to { withEvent(id, null, event("GUEST_ADDED", member.uid, kai["id"], kai["name"])) },
            "guest added twice" to { withEvent(id, null, event("GUEST_ADDED", member.uid, sam["id"], sam["name"])) },
            "guest added under another name" to {
                withEvent(id, mapOf("guests" to FieldValue.arrayUnion(kai)), event("GUEST_ADDED", member.uid, kai["id"], "Someone"))
            },
            "joined while already a member" to {
                withEvent(id, null, event("MEMBER_JOINED", member.uid, member.uid, details = mapOf("via" to "LINK")))
            },
            "left without leaving" to { withEvent(id, null, event("MEMBER_LEFT", member.uid)) },
            "removed by a non-owner" to { withEvent(id, null, event("MEMBER_REMOVED", member.uid, owner.uid, "Alice")) },
        ))
        assertEquals("Office Crew", groupRef(id).get().awaitWithin().getString("name"))
        assertEquals(4, log(id).get().awaitWithin().size())
    }

    @Test
    fun leaveAndRemove_logLeftAndRemoved() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val other = newUser()
        val kenji = guest("Kenji")
        val id = newGroup(owner, listOf(owner.uid, member.uid, other.uid), guests = listOf(kenji))

        signIn(member)
        expectDenied("left, logged as someone else") {
            withEvent(id, mapOf("memberIds" to FieldValue.arrayRemove(member.uid)), event("MEMBER_LEFT", owner.uid))
        }
        withEvent(id, mapOf("memberIds" to FieldValue.arrayRemove(member.uid)), event("MEMBER_LEFT", member.uid))
        expectDenied("a former member reads the log") { log(id).get().awaitWithin() }

        signIn(owner)
        assertAllDenied("owner events that don't match the batch", mapOf(
            "removed without removing" to { withEvent(id, null, event("MEMBER_REMOVED", owner.uid, other.uid, "Bob")) },
            "removes one, logs another" to {
                withEvent(id, mapOf("memberIds" to FieldValue.arrayRemove(other.uid)), event("MEMBER_REMOVED", owner.uid, member.uid, "Ann"))
            },
            "guest removed under another name" to {
                withEvent(id, mapOf("guests" to FieldValue.arrayRemove(kenji)), event("MEMBER_REMOVED", owner.uid, kenji["id"], "Ken"))
            },
        ))
        withEvent(id, mapOf("memberIds" to FieldValue.arrayRemove(other.uid)), event("MEMBER_REMOVED", owner.uid, other.uid, "Bob"))
        withEvent(id, mapOf("guests" to FieldValue.arrayRemove(kenji)), event("MEMBER_REMOVED", owner.uid, kenji["id"], kenji["name"]))
        assertEquals(
            listOf("GROUP_CREATED", "MEMBER_LEFT", "MEMBER_REMOVED", "MEMBER_REMOVED"),
            log(id).orderBy("createdAt").get().awaitWithin().documents.map { it.getString("type") },
        )
    }

    @Test
    fun ownerAddsMember_logsAdded() = runBlocking<Unit> {
        val owner = newUser()
        val member = newUser()
        val friend = newUser()
        val other = newUser()
        val id = newGroup(owner, listOf(owner.uid, member.uid))
        val add = { uid: String -> mapOf("memberIds" to FieldValue.arrayUnion(uid)) }

        signIn(member)
        expectDenied("added by a non-owner") { withEvent(id, add(friend.uid), event("MEMBER_ADDED", member.uid, friend.uid, "Fay")) }

        signIn(owner)
        assertAllDenied("owner events that don't match the batch", mapOf(
            "added without adding" to { withEvent(id, null, event("MEMBER_ADDED", owner.uid, friend.uid, "Fay")) },
            "adds one, logs another" to { withEvent(id, add(other.uid), event("MEMBER_ADDED", owner.uid, friend.uid, "Fay")) },
            "added while already a member" to { withEvent(id, null, event("MEMBER_ADDED", owner.uid, member.uid, "Ann")) },
        ))
        withEvent(id, add(friend.uid), event("MEMBER_ADDED", owner.uid, friend.uid, "Fay"))

        signIn(friend)
        assertEquals(
            listOf("GROUP_CREATED", "MEMBER_ADDED"),
            log(id).orderBy("createdAt").get().awaitWithin().documents.map { it.getString("type") },
        )
    }

    @Test
    fun joins_byLinkAndByInvitation_logJoined() = runBlocking<Unit> {
        val owner = newUser()
        val joiner = newUser()
        val invitee = newVerifiedUser()
        val id = newGroup(owner)

        // The owner shares a link (GroupLinkRulesTest covers the link rules) and invites by email.
        val token = db.collection(GROUP_LINKS).document().id
        db.batch()
            .update(groupRef(id), "joinToken", token)
            .set(
                db.collection(GROUP_LINKS).document(token),
                mapOf("groupId" to id, "groupName" to "Ski Trip", "createdBy" to owner.uid, "createdAt" to FieldValue.serverTimestamp(), "schemaVersion" to 2),
            )
            .commit().awaitWithin()
        val invitation = v2Invitation(invitee.email, owner.uid, id)
        db.collection(INVITATIONS).document(invitation["id"] as String).set(invitation).awaitWithin()

        suspend fun linkJoin(event: Map<String, Any?>) = db.batch()
            .update(groupRef(id), "memberIds", FieldValue.arrayUnion(joiner.uid))
            .set(groupRef(id).collection("joins").document(joiner.uid), mapOf("token" to token, "joinedAt" to FieldValue.serverTimestamp()))
            .set(eventRef(id), event)
            .commit().awaitWithin()

        signIn(joiner)
        assertAllDenied("link joins with a wrong event", mapOf(
            "subject is someone else" to { linkJoin(event("MEMBER_JOINED", joiner.uid, owner.uid, details = mapOf("via" to "LINK"))) },
            "no subject" to { linkJoin(event("MEMBER_JOINED", joiner.uid, details = mapOf("via" to "LINK"))) },
            "joined without joining" to {
                withEvent(id, null, event("MEMBER_JOINED", joiner.uid, joiner.uid, details = mapOf("via" to "LINK")))
            },
        ))
        linkJoin(event("MEMBER_JOINED", joiner.uid, joiner.uid, details = mapOf("via" to "LINK")))

        signIn(invitee)
        db.batch()
            .update(db.collection(INVITATIONS).document(invitation["id"] as String), "status", "ACCEPTED")
            .update(groupRef(id), "memberIds", FieldValue.arrayUnion(invitee.uid))
            .set(eventRef(id), event("MEMBER_JOINED", invitee.uid, invitee.uid, details = mapOf("via" to "INVITE")))
            .commit().awaitWithin()

        assertEquals(
            listOf(null, "LINK", "INVITE"),
            log(id).orderBy("createdAt").get().awaitWithin().documents.map { it.getString("details.via") },
        )
    }

    private companion object {
        const val ACTIVITY = "activity"
        const val GROUP_LINKS = "groupLinks"
    }
}
