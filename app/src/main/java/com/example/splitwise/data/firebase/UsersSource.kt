package com.example.splitwise.data.firebase

import android.util.Log
import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.firebase.dto.UserDto
import com.example.splitwise.data.model.Member
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** User profiles (members) plus friend / placeholder-person writes. */
internal class UsersSource(
    private val firestore: FirebaseFirestore,
    private val identity: FirebaseIdentitySource
) : RealtimeCollection {

    private val placeholderColors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722)

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members: StateFlow<List<Member>> = _members.asStateFlow()

    override val name = UserDto.COLLECTION

    override fun query(userId: String): Query = firestore.collection(UserDto.COLLECTION)

    override fun onSnapshot(snapshot: QuerySnapshot) {
        val list = snapshot.documents.mapNotNull { doc ->
            UserDto.fromSnapshot(doc)?.let { it.copy(isCurrentUser = identity.authUid == it.id) }
        }
        _members.value = list
        identity.onMembersSnapshot(list)
    }

    fun clear() {
        _members.value = emptyList()
    }

    suspend fun addMember(name: String, email: String): Result<Member> = runCatching {
        val current = identity.currentUser.value
        val newMember = createPlaceholder(name.trim(), email.trim().lowercase(), creator = current)
        if (current != null) addFriendId(current, newMember.id)
        newMember
    }

    suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult {
        val current = identity.currentUser.value ?: return AddFriendResult.Error("No user logged in")
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return AddFriendResult.InvalidEmail
        }
        if (cleanEmail == current.email.trim().lowercase()) {
            return AddFriendResult.CannotAddSelf
        }

        return try {
            val existing = _members.value.find { it.email.trim().lowercase() == cleanEmail }
            if (existing != null) {
                if (current.friendIds.contains(existing.id)) {
                    AddFriendResult.AlreadyFriends(existing)
                } else {
                    val updatedCurrent = addFriendId(current, existing.id)
                    _members.value = _members.value.map { if (it.id == current.id) updatedCurrent else it }
                    AddFriendResult.Success(existing, isNewUser = false)
                }
            } else {
                val friendName = if (nameIfNew.isNotBlank()) nameIfNew.trim() else cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                val newMember = createPlaceholder(friendName, cleanEmail, creator = current)
                val updatedCurrent = addFriendId(current, newMember.id)
                _members.value = _members.value.map { if (it.id == current.id) updatedCurrent else it } + newMember
                AddFriendResult.Success(newMember, isNewUser = true)
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to add friend by email", e)
            AddFriendResult.Error(e.localizedMessage ?: "Failed to add friend")
        }
    }

    /** Writes a users/ doc for someone without an account, already befriended by [creator]. */
    private suspend fun createPlaceholder(name: String, email: String, creator: Member?): Member {
        val member = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = name,
            email = email,
            avatarColorHex = placeholderColors.random(),
            friendIds = if (creator != null) listOf(creator.id) else emptyList()
        )
        firestore.collection(UserDto.COLLECTION).document(member.id)
            .set(UserDto.toMap(member, creatorId = creator?.id ?: "")).await()
        return member
    }

    /** Adds [friendId] to [current]'s friend list in Firestore and in the session; returns the updated member. */
    private suspend fun addFriendId(current: Member, friendId: String): Member {
        val updatedFriendIds = (current.friendIds + friendId).distinct()
        firestore.collection(UserDto.COLLECTION).document(current.id).update(UserDto.FRIEND_IDS, updatedFriendIds).await()
        val updated = current.copy(friendIds = updatedFriendIds)
        identity.setCurrentUser(updated)
        return updated
    }
}
