package com.example.splitwise.data.firebase

import android.util.Log
import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.firebase.dto.UserDto
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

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
                        firestore.batch().linkFriends(firestore, current.id, existing.id).commit().await()
                    }
                    val updated = current.copy(friendIds = (current.friendIds + existing.id).distinct())
                    identity.setCurrentUser(updated)
                    _members.value = _members.value.map { if (it.id == current.id) updated else it }
                    AddFriendResult.Success(existing, isNewUser = false)
                }
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to add friend by email", e)
            AddFriendResult.Error(e.localizedMessage ?: "Failed to add friend")
        }
    }
}

/** Adds each user to the other's `friendIds` (the rules let you add your own uid to another user's list). */
internal fun WriteBatch.linkFriends(firestore: FirebaseFirestore, userId: String, friendId: String): WriteBatch {
    val users = firestore.collection(UserDto.COLLECTION)
    update(users.document(userId), UserDto.FRIEND_IDS, FieldValue.arrayUnion(friendId))
    update(users.document(friendId), UserDto.FRIEND_IDS, FieldValue.arrayUnion(userId))
    return this
}
