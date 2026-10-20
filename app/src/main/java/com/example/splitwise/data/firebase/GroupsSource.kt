package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.prepareGroup
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    /** Validates and stamps [group] for [creatorId], then creates it idempotently. */
    suspend fun add(group: Group, creatorId: String?): Result<Group> = runCatching {
        val stamped = prepareGroup(group, creatorId)
        firestore.collection(GroupDto.COLLECTION).document(stamped.id).createOnce(GroupDto.toMap(stamped))
        stamped
    }
}
