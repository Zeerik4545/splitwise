package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** Groups the signed-in user is a member of, plus group writes. */
internal class GroupsSource(private val firestore: FirebaseFirestore) : RealtimeCollection {

    private val _groups = MutableStateFlow<List<Group>>(emptyList())
    val groups: StateFlow<List<Group>> = _groups.asStateFlow()

    override val name = GroupDto.COLLECTION

    override fun query(userId: String): Query =
        firestore.collection(GroupDto.COLLECTION).whereArrayContains(GroupDto.MEMBER_IDS, userId)

    override fun onSnapshot(snapshot: QuerySnapshot) {
        _groups.value = snapshot.documents.mapNotNull(GroupDto::fromSnapshot)
    }

    fun clear() {
        _groups.value = emptyList()
    }

    /** [currentUserId], when signed in, is always added as a member. */
    suspend fun add(name: String, category: GroupCategory, memberIds: List<String>, currentUserId: String?): Result<Group> = runCatching {
        val allMemberIds = if (currentUserId != null) (memberIds + currentUserId).distinct() else memberIds.distinct()
        val newGroup = Group(
            id = "group_" + UUID.randomUUID().toString().take(8),
            name = name,
            category = category,
            memberIds = allMemberIds
        )
        firestore.collection(GroupDto.COLLECTION).document(newGroup.id).set(GroupDto.toMap(newGroup)).await()
        newGroup
    }
}
