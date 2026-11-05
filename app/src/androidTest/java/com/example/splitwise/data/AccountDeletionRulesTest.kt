package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.eraseAccount
import com.example.splitwise.data.model.Group
import com.google.firebase.firestore.FieldValue
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Account deletion (docs/PLAN.md M9 "Account deletion"): the owner's one batch ([eraseAccount], exactly what the app
 * commits) tombstones users/{uid} and deletes the phone + lookup, push devices and sent invitations, unlinks
 * friends, and leaves every group, handing an owned one to another member. Only the owner may do it, the tombstone carries nothing personal, it is final, and everyone signed in can
 * still read it.
 */
@RunWith(AndroidJUnit4::class)
class AccountDeletionRulesTest {

    private val db get() = Emulators.db
    private fun user(uid: String) = db.collection(USERS).document(uid)
    private fun privateRef(uid: String) = user(uid).collection("private").document("profile")
    private fun lookupRef(phone: String) = db.collection("userLookup").document(PhoneNumbers.lookupKey(phone))
    private fun deviceRef(uid: String, id: String) = user(uid).collection("devices").document(id)

    /** The app's account-deletion batch ([eraseAccount], on the shared module's GitLive types, over the same [db]), committed. */
    private suspend fun erase(
        uid: String, phone: String?, devices: List<String>, invites: List<String>, friends: List<String>, groups: List<Group> = emptyList(),
    ) = withTimeout(15_000) { Firebase.firestore.let { it.batch().eraseAccount(it, uid, phone, devices, invites, friends, groups).commit() } }

    /** A number no earlier run has claimed (the emulator keeps data between runs). */
    private fun newPhone() = "+1" + (2_000_000_000L + Random.nextLong(7_000_000_000L))

    /** The tombstone fields as a partial update, for building bad variants. */
    private val tombstone: Map<String, Any?> = mapOf(
        "name" to "Deleted user",
        "email" to "",
        "avatarColorHex" to DELETED_USER_COLOR,
        "friendIds" to emptyList<String>(),
        "defaultCurrency" to FieldValue.delete(),
        "deleted" to true,
    )

    /** Signed in as [owner]: profile (with a currency), phone, one device and one sent friend invitation. Returns them. */
    private suspend fun seedAccount(owner: TestUser): Triple<String, String, String> {
        user(owner.uid).set(userDoc(owner) + ("defaultCurrency" to "USD")).awaitWithin()
        val phone = newPhone()
        db.batch().set(privateRef(owner.uid), mapOf("phone" to phone)).set(lookupRef(phone), mapOf("uid" to owner.uid)).commit().awaitWithin()
        val device = uniqueId("install")
        deviceRef(owner.uid, device).set(mapOf("token" to "t", "platform" to "android", "updatedAt" to FieldValue.serverTimestamp())).awaitWithin()
        val invite = v2Invitation("friend_${uniqueId("x").take(16)}@test.com", owner.uid)
        db.collection(INVITATIONS).document(invite["id"] as String).set(invite).awaitWithin()
        return Triple(phone, device, invite["id"] as String)
    }

    @Test
    fun owner_erasesTheirData_andOthersStillReadTheTombstone() = runBlocking<Unit> {
        val friend = newUser()
        user(friend.uid).set(userDoc(friend)).awaitWithin()
        val owner = newUser()
        val (phone, device, invite) = seedAccount(owner)
        db.batch()
            .update(user(owner.uid), "friendIds", FieldValue.arrayUnion(friend.uid))
            .update(user(friend.uid), "friendIds", FieldValue.arrayUnion(owner.uid))
            .commit().awaitWithin()

        erase(owner.uid, phone, listOf(device), listOf(invite), listOf(friend.uid))
        // A retry after a later step failed re-reads and finds only the tombstone left to write: allowed.
        erase(owner.uid, null, emptyList(), emptyList(), emptyList())

        assertFalse(privateRef(owner.uid).get().awaitWithin().exists())
        assertFalse(lookupRef(phone).get().awaitWithin().exists())
        assertFalse(deviceRef(owner.uid, device).get().awaitWithin().exists())
        assertTrue(db.collection(INVITATIONS).whereEqualTo("invitedBy", owner.uid).get().awaitWithin().isEmpty)

        signIn(friend)
        val stone = user(owner.uid).get().awaitWithin()
        assertEquals("Deleted user", stone.getString("name"))
        assertEquals("", stone.getString("email"))
        assertEquals(emptyList<String>(), stone.get("friendIds"))
        assertNull(stone.get("defaultCurrency"))
        assertEquals(true, stone.getBoolean("deleted"))
        assertEquals(emptyList<String>(), user(friend.uid).get().awaitWithin().get("friendIds"))
    }

    @Test
    fun tombstone_carriesNothingPersonal() = runBlocking<Unit> {
        val owner = newUser()
        user(owner.uid).set(userDoc(owner, friendIds = listOf(uniqueId("f"))) + ("defaultCurrency" to "USD")).awaitWithin()
        assertUpdatesDenied(user(owner.uid), mapOf(
            "keeps the email" to tombstone + ("email" to owner.email),
            "keeps a friend" to tombstone + ("friendIds" to listOf(uniqueId("f"))),
            "keeps the currency" to tombstone - "defaultCurrency",
            "keeps a name" to tombstone + ("name" to "Alex"),
            "deleted is not true" to tombstone + ("deleted" to false),
            "adds a phone" to tombstone + ("phone" to newPhone()),
        ))
        user(owner.uid).update(tombstone).awaitWithin()
    }

    @Test
    fun onlyTheOwner_mayErase_andTheTombstoneIsFinal() = runBlocking<Unit> {
        val owner = newUser()
        val (phone, device, invite) = seedAccount(owner)

        val other = newUser()
        user(other.uid).set(userDoc(other)).awaitWithin()
        assertAllDenied("another user erasing the owner", mapOf(
            "tombstone them" to { erase(owner.uid, null, emptyList(), emptyList(), emptyList()) },
            "delete their phone" to { db.batch().delete(privateRef(owner.uid)).delete(lookupRef(phone)).commit().awaitWithin() },
            "delete their device" to { deviceRef(owner.uid, device).delete().awaitWithin() },
            "delete their invitation" to { db.collection(INVITATIONS).document(invite).delete().awaitWithin() },
        ))

        signIn(owner)
        erase(owner.uid, phone, listOf(device), listOf(invite), emptyList())
        assertUpdatesDenied(user(owner.uid), mapOf(
            "revive it" to mapOf("deleted" to FieldValue.delete()),
            "rename it" to mapOf("name" to "Alex"),
            "restore the email" to mapOf("email" to owner.email),
        ))

        signIn(other)
        assertEquals("Deleted user", user(owner.uid).get().awaitWithin().getString("name"))
        expectDenied("befriend a tombstone") { user(owner.uid).update("friendIds", FieldValue.arrayUnion(other.uid)).awaitWithin() }
    }

    @Test
    fun erase_leavesEveryGroup_andHandsOwnedOnesOver() = runBlocking<Unit> {
        val heir = newUser()
        val stranger = newUser()
        val owner = newUser()
        user(owner.uid).set(userDoc(owner)).awaitWithin()
        val owned = uniqueId("g")
        val alone = uniqueId("g")
        db.collection(GROUPS).document(owned).set(v2Group(owned, owner.uid, listOf(owner.uid, heir.uid))).awaitWithin()
        db.collection(GROUPS).document(alone).set(v2Group(alone, owner.uid)).awaitWithin()
        signIn(heir)
        val joined = uniqueId("g")
        db.collection(GROUPS).document(joined).set(v2Group(joined, heir.uid, listOf(heir.uid, owner.uid))).awaitWithin()
        expectDenied("a member taking the group") {
            db.collection(GROUPS).document(owned).update("memberIds", FieldValue.arrayRemove(owner.uid), "createdBy", heir.uid).awaitWithin()
        }

        signIn(owner)
        val ownedRef = db.collection(GROUPS).document(owned)
        assertAllDenied("a handover that isn't exactly leave + new owner", mapOf(
            "and rename" to { ownedRef.update("memberIds", FieldValue.arrayRemove(owner.uid), "createdBy", heir.uid, "name", "Mine").awaitWithin() },
            "to a non-member" to { ownedRef.update("memberIds", FieldValue.arrayRemove(owner.uid), "createdBy", stranger.uid).awaitWithin() },
            "but stay" to { ownedRef.update("createdBy", heir.uid).awaitWithin() },
        ))
        val groups = Firebase.firestore.collection(GROUPS).where { "memberIds" contains owner.uid }.get()
            .documents.mapNotNull(GroupDto::fromSnapshot)
        assertEquals(setOf(owned, alone, joined), groups.map { it.id }.toSet())
        erase(owner.uid, null, emptyList(), emptyList(), emptyList(), groups)
        // Alone in it: kept, and still theirs.
        assertEquals(listOf(owner.uid), db.collection(GROUPS).document(alone).get().awaitWithin().get("memberIds"))

        signIn(heir)
        val handedOver = ownedRef.get().awaitWithin()
        assertEquals(listOf(heir.uid), handedOver.get("memberIds"))
        assertEquals(heir.uid, handedOver.getString("createdBy"))
        assertEquals(listOf(heir.uid), db.collection(GROUPS).document(joined).get().awaitWithin().get("memberIds"))
    }

    @Test
    fun aDeletedAccount_cantBeAddedToAGroup() = runBlocking<Unit> {
        val deleted = newUser()
        user(deleted.uid).set(userDoc(deleted)).awaitWithin()
        erase(deleted.uid, null, emptyList(), emptyList(), emptyList())
        val live = newUser()
        user(live.uid).set(userDoc(live)).awaitWithin()
        val noProfile = uniqueId("u") // a UID without a users doc isn't a tombstone

        val owner = newUser()
        val id = uniqueId("g")
        val ref = db.collection(GROUPS).document(id)
        ref.set(v2Group(id, owner.uid)).awaitWithin()
        assertAllDenied("adding a deleted account", mapOf(
            "alone" to { ref.update("memberIds", FieldValue.arrayUnion(deleted.uid)).awaitWithin() },
            "behind someone else" to { ref.update("memberIds", FieldValue.arrayUnion(deleted.uid, live.uid)).awaitWithin() },
        ))
        ref.update("memberIds", FieldValue.arrayUnion(live.uid)).awaitWithin()
        ref.update("memberIds", FieldValue.arrayUnion(noProfile)).awaitWithin()
        assertEquals(listOf(owner.uid, live.uid, noProfile), ref.get().awaitWithin().get("memberIds"))
    }
}
