package com.example.splitwise.data.firebase

import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.PhoneNumbers
import com.example.splitwise.data.PhoneTakenException
import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.dto.InvitationDto
import com.example.splitwise.data.firebase.dto.UserDto
import com.example.splitwise.data.firebase.dto.fieldMap
import com.example.splitwise.data.firebase.dto.string
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.log
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.MembershipPolicy
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.WriteBatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User profiles (members) plus friend writes. Unknown emails become friend invitations, never placeholder users. */
internal class UsersSource(
    private val firestore: FirebaseFirestore,
    private val identity: FirebaseIdentitySource,
    private val invitations: InvitationsSource,
    private val writes: PendingWrites
) {

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members: StateFlow<List<Member>> = _members.asStateFlow()

    fun liveQuery() = LiveQuery(UserDto.COLLECTION, firestore.collection(UserDto.COLLECTION)) { snapshot ->
        val list = snapshot.documents.mapNotNull { doc ->
            UserDto.fromSnapshot(doc)?.let { it.copy(isCurrentUser = identity.authUid == it.id) }
        }
        _members.value = list
        identity.onMembersSnapshot(list)
    }

    fun clear() {
        _members.value = emptyList()
    }

    /**
     * A registered user with [email] becomes a mutual friend (both `friendIds` in one batch); an
     * unknown email gets a friend invitation instead.
     */
    suspend fun addFriendByEmail(email: String): AddFriendResult {
        val current = identity.currentUser.value ?: return AddFriendResult.Error("No user logged in")
        val cleanEmail = Invitation.normalize(email)
        if (!isPlausibleEmail(cleanEmail)) return AddFriendResult.InvalidEmail
        if (cleanEmail == Invitation.normalize(current.email)) return AddFriendResult.CannotAddSelf

        return try {
            val existing = _members.value.find { Invitation.normalize(it.email) == cleanEmail }
            when {
                existing == null -> AddFriendResult.Invited(
                    invitations.send(
                        Invitation(
                            id = Invitation.friendInviteId(current.id, cleanEmail),
                            email = cleanEmail,
                            groupId = null,
                            groupName = "",
                            invitedBy = current.id,
                            inviterName = current.name,
                            status = InvitationStatus.PENDING
                        )
                    )
                )
                existing.id in current.friendIds -> AddFriendResult.AlreadyFriends(existing)
                else -> {
                    writes.submit(QueuedWrite(QueuedWrite.Kind.FRIEND, existing.id, existing.name)) {
                        firestore.batch().linkFriends(firestore, current.id, existing.id).commit()
                    }
                    val updated = current.copy(friendIds = (current.friendIds + existing.id).distinct())
                    identity.setCurrentUser(updated)
                    _members.value = _members.value.map { if (it.id == current.id) updated else it }
                    AddFriendResult.Success(existing, isNewUser = false)
                }
            }
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Failed to add friend by email", e)
            AddFriendResult.Error(e.userMessage ?: "Failed to add friend")
        }
    }

    /** Removes each user from the other's `friendIds` in one batch ([MembershipPolicy.requireCanUnfriend] first). */
    suspend fun removeFriend(friendId: String, expenses: List<Expense>, settlements: List<Settlement>): Result<Unit> = runCatching {
        val current = requireNotNull(identity.currentUser.value) { "No user logged in" }
        val friend = requireNotNull(_members.value.find { it.id == friendId }) { "Person not found" }
        MembershipPolicy.requireCanUnfriend(current.id, friend, expenses, settlements)
        val users = firestore.collection(UserDto.COLLECTION)
        firestore.batch()
            .update(users.document(current.id), mapOf(UserDto.FRIEND_IDS to FieldValue.arrayRemove(friendId)))
            .update(users.document(friendId), mapOf(UserDto.FRIEND_IDS to FieldValue.arrayRemove(current.id)))
            .commit()
        val updated = current.copy(friendIds = current.friendIds - friendId)
        identity.setCurrentUser(updated)
        _members.value = _members.value.map { if (it.id == current.id) updated else it }
    }

    // ---- Phone lookup (docs/FIRESTORE_SCHEMA.md "Phone lookup"). Never log the number. ----

    private fun privateRef(uid: String) =
        firestore.collection(UserDto.COLLECTION).document(uid).collection(PRIVATE).document(PROFILE)

    private fun lookupRef(e164: String) = firestore.collection(LOOKUP).document(PhoneNumbers.lookupKey(e164))

    suspend fun phone(): Result<String?> = runCatching {
        privateRef(requireNotNull(identity.authUid) { "No user logged in" }).get().fieldMap().string(PHONE)
    }

    /**
     * One batch: the private doc, the old number's lookup doc removed, the new one claimed. The rules keep the two in
     * step and refuse a number another account holds; that case is checked first for a clear [PhoneTakenException].
     */
    suspend fun setPhone(raw: String): Result<String?> = runCatching {
        val uid = requireNotNull(identity.authUid) { "No user logged in" }
        val new = if (raw.isBlank()) null else requireNotNull(PhoneNumbers.toE164(raw)) { INVALID_PHONE }
        val old = privateRef(uid).get(Source.SERVER).fieldMap().string(PHONE)
        if (new == old) return@runCatching new
        if (new != null && lookupRef(new).get(Source.SERVER).fieldMap().string(UID).let { it != null && it != uid }) {
            throw PhoneTakenException()
        }
        val batch = firestore.batch()
        if (new == null) batch.delete(privateRef(uid)) else batch.set(privateRef(uid), mapOf(PHONE to new))
        old?.let { batch.delete(lookupRef(it)) }
        new?.let { batch.set(lookupRef(it), mapOf(UID to uid)) }
        batch.commit()
        new
    }

    /** `userLookup/{hash}` -> uid -> the synced profile (read from the server for an account newer than the snapshot). */
    suspend fun findByPhone(raw: String): Result<Member?> = runCatching {
        val e164 = requireNotNull(PhoneNumbers.toE164(raw)) { INVALID_PHONE }
        val uid = lookupRef(e164).get(Source.SERVER).fieldMap().string(UID) ?: return@runCatching null
        _members.value.find { it.id == uid }
            ?: UserDto.fromSnapshot(firestore.collection(UserDto.COLLECTION).document(uid).get())
                // Listed until the next snapshot, so adding them as a friend by their email finds them.
                ?.also { found -> _members.value = _members.value + found }
    }

    /**
     * Account deletion (docs/PLAN.md M9), one batch: see [eraseAccount]. Reads from the server what the listeners may not
     * hold (the phone, this account's devices and groups, and every invitation it sent). Re-running it after a failure
     * is safe: what is already gone is no longer found.
     */
    suspend fun eraseAccount(uid: String) {
        val me = firestore.collection(UserDto.COLLECTION).document(uid)
        val phone = privateRef(uid).get(Source.SERVER).fieldMap().string(PHONE)
        val devices = me.collection(DEVICES).get(Source.SERVER).documents.map { it.id }
        val invitations = firestore.collection(InvitationDto.COLLECTION).where { InvitationDto.INVITED_BY equalTo uid }
            .get(Source.SERVER).documents.map { it.id }
        val groups = firestore.collection(GroupDto.COLLECTION).where { GroupDto.MEMBER_IDS contains uid }
            .get(Source.SERVER).documents.mapNotNull(GroupDto::fromSnapshot)
        // Only profiles that exist (an update of a missing doc fails the batch): both sides of each friendship.
        val myFriends = _members.value.find { it.id == uid }?.friendIds.orEmpty()
        val friends = _members.value.filter { it.id != uid && (it.id in myFriends || uid in it.friendIds) }.map { it.id }
        firestore.batch().eraseAccount(firestore, uid, phone, devices, invitations, friends, groups).commit()
    }

    internal companion object {
        const val DEVICES = "devices"
        const val PRIVATE = "private"
        const val PROFILE = "profile"
        const val PHONE = "phone"
        const val LOOKUP = "userLookup"
        const val UID = "uid"
        const val INVALID_PHONE = "Enter a valid phone number, with the country code if it's from another country."
    }
}

/** Adds each user to the other's `friendIds` (the rules let you add your own uid to another user's list). */
internal fun WriteBatch.linkFriends(firestore: FirebaseFirestore, userId: String, friendId: String): WriteBatch {
    val users = firestore.collection(UserDto.COLLECTION)
    update(users.document(userId), mapOf(UserDto.FRIEND_IDS to FieldValue.arrayUnion(friendId)))
    update(users.document(friendId), mapOf(UserDto.FRIEND_IDS to FieldValue.arrayUnion(userId)))
    return this
}

/**
 * The account-deletion batch for [uid]: the profile becomes a tombstone ([UserDto.tombstone]); the private phone doc and
 * its lookup, the push [deviceIds] and the sent [invitationIds] are deleted; [uid] leaves each of [friendIds]' lists and
 * each of [groups], handing a group it owns to the first other member, so no group offers a deleted account to split
 * with or pay (and the rules refuse adding one back). A group with no other member keeps it (nobody else sees that group). No MEMBER_LEFT activity: each event's
 * rule reads its group twice, and a batch may read only 20 documents.
 * Top-level so the rules tests commit exactly this.
 * ponytail: one batch, so at most 500 writes (friends are capped at 200); chunk it if someone ever hits that.
 */
fun WriteBatch.eraseAccount(
    firestore: FirebaseFirestore, uid: String, phone: String?, deviceIds: List<String>, invitationIds: List<String>, friendIds: List<String>,
    groups: List<Group> = emptyList(),
): WriteBatch {
    val users = firestore.collection(UserDto.COLLECTION)
    val me = users.document(uid)
    set(me, UserDto.tombstone(uid), merge = true)
    phone?.let {
        delete(me.collection(UsersSource.PRIVATE).document(UsersSource.PROFILE))
        delete(firestore.collection(UsersSource.LOOKUP).document(PhoneNumbers.lookupKey(it)))
    }
    deviceIds.forEach { delete(me.collection(UsersSource.DEVICES).document(it)) }
    invitationIds.forEach { delete(firestore.collection(InvitationDto.COLLECTION).document(it)) }
    friendIds.forEach { update(users.document(it), mapOf(UserDto.FRIEND_IDS to FieldValue.arrayRemove(uid))) }
    for (group in groups) {
        val ref = firestore.collection(GroupDto.COLLECTION).document(group.id)
        if (group.createdBy != uid) {
            update(ref, mapOf(GroupDto.MEMBER_IDS to FieldValue.arrayRemove(uid)))
        } else {
            val heir = group.memberIds.firstOrNull { it != uid } ?: continue
            update(ref, mapOf(GroupDto.MEMBER_IDS to FieldValue.arrayRemove(uid), GroupDto.CREATED_BY to heir))
        }
    }
    return this
}
