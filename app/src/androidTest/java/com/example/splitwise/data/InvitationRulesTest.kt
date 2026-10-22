package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** invitations/{id} rules and the invitee group join (docs/FIRESTORE_SCHEMA.md, "M4 additions"). */
@RunWith(AndroidJUnit4::class)
class InvitationRulesTest {

    private val db get() = Emulators.db
    private fun inv(id: String) = db.collection(INVITATIONS).document(id)
    private fun group(id: String) = db.collection(GROUPS).document(id)
    private fun randomEmail() = "invitee_${UUID.randomUUID().toString().take(12)}@test.com"

    private suspend fun createGroup(owner: TestUser, members: List<String> = listOf(owner.uid)): String {
        val id = uniqueId(GROUPS)
        group(id).set(v2Group(id, owner.uid, members)).awaitWithin()
        return id
    }

    private suspend fun invite(data: Map<String, Any?>) = inv(data["id"] as String).set(data).awaitWithin()

    @Test
    fun create_validationMatrix() = runBlocking<Unit> {
        val other = newUser()
        val otherGroup = createGroup(other)
        val a = newUser()
        val g = createGroup(a)
        val email = randomEmail()

        invite(v2Invitation(email, a.uid, g))
        invite(v2Invitation(email, a.uid))

        // label -> (document id, data)
        fun case(data: Map<String, Any?>, docId: String = data["id"] as String): suspend () -> Unit =
            { inv(docId).set(data).awaitWithin() }
        val e2 = randomEmail()
        val group = v2Invitation(e2, a.uid, g)
        val friend = v2Invitation(e2, a.uid)
        assertAllDenied("invitation creates", mapOf(
            "group id pattern wrong" to case(group + ("id" to "${g}_$e2"), "${g}_$e2"),
            "group id with another groupId" to case(group + ("id" to groupInviteId(otherGroup, e2)), groupInviteId(otherGroup, e2)),
            "friend id with another inviter uid" to case(friend + ("id" to friendInviteId(other.uid, e2)), friendInviteId(other.uid, e2)),
            "friend id used for a group invite" to case(group + ("id" to friendInviteId(a.uid, e2)), friendInviteId(a.uid, e2)),
            "id field != document id" to case(group + ("id" to "other"), groupInviteId(g, e2)),
            "self-invite (group)" to case(v2Invitation(a.email, a.uid, g)),
            "self-invite (friend)" to case(v2Invitation(a.email, a.uid)),
            "invitedBy someone else" to case(v2Invitation(e2, other.uid)),
            "status ACCEPTED on create" to case(friend + ("status" to "ACCEPTED")),
            "unknown status" to case(friend + ("status" to "BOGUS")),
            "createdAt client timestamp" to case(friend + ("createdAt" to Timestamp.now())),
            "missing schemaVersion" to case(friend - "schemaVersion"),
            "extra field" to case(friend + ("hacked" to true)),
            "uppercase email" to case(v2Invitation(e2.uppercase(), a.uid)),
            "empty inviterName" to case(friend + ("inviterName" to "")),
            "friend invite with groupName" to case(friend + ("groupName" to "Trip")),
            "group the inviter isn't in" to case(v2Invitation(e2, a.uid, otherGroup)),
            "group that doesn't exist" to case(v2Invitation(e2, a.uid, uniqueId(GROUPS))),
        ))
    }

    @Test
    fun createGroupWithInvitations_inOneBatch() = runBlocking<Unit> {
        val a = newUser()
        val id = uniqueId(GROUPS)
        val i1 = v2Invitation(randomEmail(), a.uid, id)
        val i2 = v2Invitation(randomEmail(), a.uid, id)
        db.batch()
            .set(group(id), v2Group(id, a.uid) + ("guests" to listOf(guest())))
            .set(inv(i1["id"] as String), i1)
            .set(inv(i2["id"] as String), i2)
            .commit().awaitWithin()
        assertTrue(inv(i1["id"] as String).get().awaitWithin().exists())
    }

    @Test
    fun read_andListMatrix() = runBlocking<Unit> {
        val v = newVerifiedUser()
        val u = newUser() // unverified
        val outsider = newVerifiedUser()
        val a = newUser()
        val g = createGroup(a)
        val groupInv = v2Invitation(v.email, a.uid, g)
        val friendInv = v2Invitation(v.email, a.uid)
        val unverifiedInv = v2Invitation(u.email, a.uid)
        listOf(groupInv, friendInv, unverifiedInv).forEach { invite(it) }
        val groupRef = inv(groupInv["id"] as String)

        // Inviter.
        assertTrue(groupRef.get().awaitWithin().exists())
        val sent = db.collection(INVITATIONS).whereEqualTo("invitedBy", a.uid).get().awaitWithin()
        assertTrue(sent.size() == 3)

        // Invitee with a verified email.
        signIn(v)
        assertTrue(groupRef.get().awaitWithin().exists())
        val received = db.collection(INVITATIONS).whereEqualTo("email", v.email).get().awaitWithin()
        assertTrue(received.documents.map { it.id }.containsAll(listOf(groupInv["id"], friendInv["id"])))

        // Unverified invitee: no access until the email is verified.
        signIn(u)
        val unverifiedRef = inv(unverifiedInv["id"] as String)
        assertAllDenied("unverified invitee reads", mapOf(
            "get" to { unverifiedRef.get().awaitWithin() },
            "list by own email" to { db.collection(INVITATIONS).whereEqualTo("email", u.email).get().awaitWithin() },
        ))
        verifyEmail(u)
        assertTrue(unverifiedRef.get().awaitWithin().exists())

        signIn(outsider)
        assertAllDenied("outsider reads", mapOf(
            "get" to { groupRef.get().awaitWithin() },
            "list by someone else's email" to { db.collection(INVITATIONS).whereEqualTo("email", v.email).get().awaitWithin() },
            "list by someone else's invitedBy" to { db.collection(INVITATIONS).whereEqualTo("invitedBy", a.uid).get().awaitWithin() },
            "unscoped list" to { db.collection(INVITATIONS).get().awaitWithin() },
        ))
        val own = db.collection(INVITATIONS).whereEqualTo("email", outsider.email).get().awaitWithin()
        assertTrue(own.isEmpty)

        // Deletes: see delete_byInviterOnly_inAnyStatus.
    }

    @Test
    fun delete_byInviterOnly_inAnyStatus() = runBlocking<Unit> {
        val v = newVerifiedUser()
        val outsider = newVerifiedUser()
        val a = newUser()
        val owner = newUser()
        val g = createGroup(owner, listOf(owner.uid, a.uid)) // a is a member, not the owner
        signIn(a)
        val pending = v2Invitation(randomEmail(), a.uid, g)
        val cancelled = v2Invitation(randomEmail(), a.uid)
        val accepted = v2Invitation(v.email, a.uid)        // friend invite
        val declined = v2Invitation(v.email, a.uid, g)     // group invite
        listOf(pending, cancelled, accepted, declined).forEach { invite(it) }
        val refs = listOf(pending, cancelled, accepted, declined).map { inv(it["id"] as String) }
        refs[1].update("status", "CANCELLED").awaitWithin()
        signIn(v)
        refs[2].update("status", "ACCEPTED").awaitWithin()
        refs[3].update("status", "DECLINED").awaitWithin()

        assertAllDenied("invitee deletes", mapOf(
            "own ACCEPTED invite" to { refs[2].delete().awaitWithin() },
            "own DECLINED invite" to { refs[3].delete().awaitWithin() },
        ))
        signIn(outsider)
        assertAllDenied("outsider deletes", mapOf(
            "PENDING" to { refs[0].delete().awaitWithin() },
            "CANCELLED" to { refs[1].delete().awaitWithin() },
            "ACCEPTED" to { refs[2].delete().awaitWithin() },
            "DECLINED" to { refs[3].delete().awaitWithin() },
        ))
        signIn(owner)
        assertAllDenied("group owner deletes a member's invites", mapOf(
            "PENDING" to { refs[0].delete().awaitWithin() },
            "DECLINED" to { refs[3].delete().awaitWithin() },
        ))

        signIn(a)
        refs.forEach { it.delete().awaitWithin() }
        val left = db.collection(INVITATIONS).whereEqualTo("invitedBy", a.uid).get().awaitWithin().documents.map { it.id }
        assertTrue("deleted in every status: $left", refs.none { it.id in left })
        expectDenied("delete a missing invitation") { refs[0].delete().awaitWithin() }

        // Inviting the same email again creates a fresh pending one.
        invite(pending)
    }

    @Test
    fun deletedInvitation_cantBeUsedToJoin() = runBlocking<Unit> {
        val v = newVerifiedUser()
        val a = newUser()
        val g = createGroup(a)
        val vInv = v2Invitation(v.email, a.uid, g)
        invite(vInv)
        val invRef = inv(vInv["id"] as String)
        invRef.delete().awaitWithin()

        signIn(v)
        val groupRef = group(g)
        expectDenied("plain join") { groupRef.update("memberIds", FieldValue.arrayUnion(v.uid)).awaitWithin() }
        expectDenied("re-create it ACCEPTED in the join batch") {
            db.batch()
                .set(invRef, vInv + ("status" to "ACCEPTED"))
                .update(groupRef, "memberIds", FieldValue.arrayUnion(v.uid))
                .commit().awaitWithin()
        }
        // The accept batch itself: its update of the missing invitation fails (denied, or not found).
        try {
            db.batch()
                .update(invRef, "status", "ACCEPTED")
                .update(groupRef, "memberIds", FieldValue.arrayUnion(v.uid))
                .commit().awaitWithin()
            fail("accepting a deleted invitation joined the group")
        } catch (e: FirebaseFirestoreException) {
            assertTrue("$e", e.code in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.NOT_FOUND))
        }
    }

    @Test
    fun statusTransitions() = runBlocking<Unit> {
        val v = newVerifiedUser()
        val u = newUser() // unverified
        val outsider = newVerifiedUser()
        val b = newUser()
        val cancel = v2Invitation(v.email, b.uid, createGroup(b))  // invited by b in b's own group
        invite(cancel)
        val a = newUser()
        val g = createGroup(a, listOf(a.uid, b.uid))
        val accept = v2Invitation(v.email, a.uid)                  // friend invite
        val decline = v2Invitation(v.email, a.uid, g)              // group invite
        val unverified = v2Invitation(u.email, a.uid)
        listOf(accept, decline, unverified).forEach { invite(it) }
        signIn(b)
        val byBInGroupG = v2Invitation(randomEmail(), b.uid, g)
        invite(byBInGroupG)
        val acceptRef = inv(accept["id"] as String)
        val declineRef = inv(decline["id"] as String)
        val cancelRef = inv(cancel["id"] as String)

        signIn(v)
        assertAllDenied("invitee bad transitions", mapOf(
            "invitee cancels" to { cancelRef.update("status", "CANCELLED").awaitWithin() },
            "invitee changes inviterName" to { acceptRef.update("inviterName", "Mallory").awaitWithin() },
            "invitee accepts and changes groupName" to {
                declineRef.update(mapOf("status" to "ACCEPTED", "groupName" to "x")).awaitWithin()
            },
            "invitee sets unknown status" to { acceptRef.update("status", "BOGUS").awaitWithin() },
        ))
        acceptRef.update("status", "ACCEPTED").awaitWithin()
        declineRef.update("status", "DECLINED").awaitWithin()
        assertAllDenied("invitee after answering", mapOf(
            "ACCEPTED -> DECLINED" to { acceptRef.update("status", "DECLINED").awaitWithin() },
            "DECLINED -> ACCEPTED" to { declineRef.update("status", "ACCEPTED").awaitWithin() },
            "invitee re-opens DECLINED" to { declineRef.update("status", "PENDING").awaitWithin() },
        ))

        signIn(u)
        expectDenied("unverified invitee accepts") {
            inv(unverified["id"] as String).update("status", "ACCEPTED").awaitWithin()
        }

        signIn(outsider)
        expectDenied("outsider cancels") { cancelRef.update("status", "CANCELLED").awaitWithin() }

        signIn(b)
        assertAllDenied("inviter bad transitions", mapOf(
            "inviter accepts own invite" to { cancelRef.update("status", "ACCEPTED").awaitWithin() },
            "inviter cancels someone else's invite" to { acceptRef.update("status", "CANCELLED").awaitWithin() },
        ))
        cancelRef.update("status", "CANCELLED").awaitWithin()
        cancelRef.update("status", "PENDING").awaitWithin() // re-invite after cancel

        signIn(a)
        assertAllDenied("inviter re-invite edge cases", mapOf(
            "re-invite from ACCEPTED" to { acceptRef.update("status", "PENDING").awaitWithin() },
            "re-invite via a fresh set()" to { declineRef.set(decline).awaitWithin() },
            "re-invite changing groupName" to {
                declineRef.update(mapOf("status" to "PENDING", "groupName" to "New name")).awaitWithin()
            },
        ))
        declineRef.update("status", "PENDING").awaitWithin() // re-invite after decline

        // A group re-invite needs the inviter to still be a member.
        val byBRef = inv(byBInGroupG["id"] as String)
        signIn(b)
        byBRef.update("status", "CANCELLED").awaitWithin()
        group(g).update("memberIds", FieldValue.arrayRemove(b.uid)).awaitWithin()
        expectDenied("re-invite after leaving the group") { byBRef.update("status", "PENDING").awaitWithin() }
    }

    @Test
    fun inviteeJoin_onlyWithAcceptedInvitationInSameBatch() = runBlocking<Unit> {
        val v = newVerifiedUser()
        val w = newVerifiedUser()
        val u = newUser() // unverified
        val outsider = newVerifiedUser()
        val a = newUser()
        val g = createGroup(a)
        val vInv = v2Invitation(v.email, a.uid, g)
        val wInv = v2Invitation(w.email, a.uid, g)
        val uInv = v2Invitation(u.email, a.uid, g)
        listOf(vInv, wInv, uInv).forEach { invite(it) }
        val groupRef = group(g)

        suspend fun joinBatch(invId: String, memberIds: Any, extra: Map<String, Any> = emptyMap()) =
            db.batch()
                .update(inv(invId), "status", "ACCEPTED")
                .update(groupRef, mapOf("memberIds" to memberIds) + extra)
                .commit().awaitWithin()

        signIn(v)
        val vInvId = vInv["id"] as String
        assertAllDenied("invitee joins", mapOf(
            "join without accepting" to { groupRef.update("memberIds", FieldValue.arrayUnion(v.uid)).awaitWithin() },
            "join and rename" to { joinBatch(vInvId, FieldValue.arrayUnion(v.uid), mapOf("name" to "Mine")) },
            "join adding someone else too" to { joinBatch(vInvId, FieldValue.arrayUnion(v.uid, outsider.uid)) },
            "adds someone else instead" to { joinBatch(vInvId, FieldValue.arrayUnion(outsider.uid)) },
            "join dropping the owner" to { joinBatch(vInvId, listOf(v.uid)) },
            "join with someone else's invitation" to { joinBatch(wInv["id"] as String, FieldValue.arrayUnion(v.uid)) },
        ))
        joinBatch(vInvId, FieldValue.arrayUnion(v.uid))
        assertTrue(groupRef.get().awaitWithin().exists()) // now a member

        // A consumed invitation can't be reused after leaving.
        groupRef.update("memberIds", FieldValue.arrayRemove(v.uid)).awaitWithin()
        expectDenied("rejoin with an ACCEPTED invitation") {
            groupRef.update("memberIds", FieldValue.arrayUnion(v.uid)).awaitWithin()
        }

        signIn(w)
        inv(wInv["id"] as String).update("status", "DECLINED").awaitWithin()
        assertAllDenied("declined invitee joins", mapOf(
            "batch with DECLINED invitation" to { joinBatch(wInv["id"] as String, FieldValue.arrayUnion(w.uid)) },
            "plain join" to { groupRef.update("memberIds", FieldValue.arrayUnion(w.uid)).awaitWithin() },
        ))

        signIn(u)
        expectDenied("unverified invitee joins") { joinBatch(uInv["id"] as String, FieldValue.arrayUnion(u.uid)) }

        signIn(outsider)
        assertAllDenied("uninvited joins", mapOf(
            "plain join" to { groupRef.update("memberIds", FieldValue.arrayUnion(outsider.uid)).awaitWithin() },
            "batch with a missing invitation" to {
                joinBatch(groupInviteId(g, outsider.email), FieldValue.arrayUnion(outsider.uid))
            },
        ))
    }
}
