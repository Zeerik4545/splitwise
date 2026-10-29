package com.example.splitwise.data.firebase

import com.example.splitwise.data.InvalidJoinLinkException
import com.example.splitwise.data.JoinLinks
import com.example.splitwise.data.JoinPreview
import com.example.splitwise.data.firebase.dto.CURRENT_SCHEMA_VERSION
import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.dto.SCHEMA_VERSION
import com.example.splitwise.data.firebase.dto.logGroupEvent
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.groupEvent
import com.example.splitwise.domain.ledger.LedgerValidation
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Shareable join links (docs/FIRESTORE_SCHEMA.md "Join links"): the group's `joinToken`, the
 * `groupLinks/{token}` preview doc, and `groups/{id}/joins/{uid}` written with every link join.
 */
internal class GroupLinksSource(private val firestore: FirebaseFirestore, private val groups: GroupsSource) {

    private fun linkRef(token: String) = firestore.collection(COLLECTION).document(token)
    private fun groupRef(groupId: String) = firestore.collection(GroupDto.COLLECTION).document(groupId)

    /**
     * The group's token. Creates one (any member) when it has none; [reset] (owner only) always
     * creates a new one and deletes the old link doc in the same batch.
     */
    suspend fun token(groupId: String, userId: String?, reset: Boolean): Result<String> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val group = groups.find(groupId)
        if (!reset) group.joinToken?.let { return@runCatching it }
        if (reset) require(userId == group.createdBy) { "Only the owner of ${group.name} can reset its link" }
        val token = firestore.collection(COLLECTION).document().id // auto-ID: 20 random chars (SecureRandom)
        val link = mapOf(
            GROUP_ID to groupId,
            GROUP_NAME to group.name,
            CREATED_BY to userId,
            CREATED_AT to FieldValue.serverTimestamp(),
            SCHEMA_VERSION to CURRENT_SCHEMA_VERSION,
        )
        val batch = firestore.batch()
            .update(groupRef(groupId), GroupDto.JOIN_TOKEN, token)
            .set(linkRef(token), link)
        group.joinToken?.let { batch.delete(linkRef(it)) }
        batch.commit().await()
        token
    }

    suspend fun preview(token: String, userId: String?): Result<JoinPreview> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val (groupId, groupName) = read(token)
        JoinPreview(groupId, groupName, alreadyMember = isMember(groupId))
    }

    /** Adds [userId] to the group in one batch with `joins/{userId}` and MEMBER_JOINED; already a member: nothing to write. */
    suspend fun join(token: String, userId: String?, userName: String): Result<String> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val (groupId, _) = read(token)
        if (isMember(groupId)) return@runCatching groupId
        val batch = firestore.batch()
            .update(groupRef(groupId), GroupDto.MEMBER_IDS, FieldValue.arrayUnion(userId))
            .set(groupRef(groupId).collection(JOINS).document(userId), mapOf(TOKEN to token, JOINED_AT to FieldValue.serverTimestamp()))
            .logGroupEvent(
                firestore,
                groupEvent(groupId, GroupEventType.MEMBER_JOINED, userId, userName, subjectId = userId, details = mapOf(GroupEvent.VIA to GroupEvent.VIA_LINK))
            )
        try {
            batch.commit().await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            throw IllegalStateException(
                "Couldn't join. The link may have just been reset, or the group is full (${LedgerValidation.MAX_GROUP_MEMBERS} people).", e
            )
        }
        groupId
    }

    /** The link's group id and name, from the server: a cached copy could outlive a reset. */
    private suspend fun read(token: String): Pair<String, String> {
        if (!JoinLinks.isToken(token)) throw InvalidJoinLinkException()
        val doc = linkRef(token).get(Source.SERVER).await()
        val groupId = doc.getString(GROUP_ID) ?: throw InvalidJoinLinkException()
        return groupId to doc.getString(GROUP_NAME).orEmpty()
    }

    /** Readable = member (the rules only let members read a group). */
    private suspend fun isMember(groupId: String): Boolean = runCatching { groups.find(groupId) }.isSuccess

    internal companion object {
        const val COLLECTION = "groupLinks"
        const val GROUP_ID = "groupId"
        const val GROUP_NAME = "groupName"
        const val CREATED_BY = "createdBy"
        const val CREATED_AT = "createdAt"
        const val JOINS = "joins"
        const val TOKEN = "token"
        const val JOINED_AT = "joinedAt"
    }
}
