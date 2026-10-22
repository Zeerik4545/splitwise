package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.dto.InvitationDto
import com.example.splitwise.data.firebase.dto.logGroupEvent
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.groupEvent
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/**
 * Invitations (docs/FIRESTORE_SCHEMA.md "M4 additions"): pending ones addressed to the signed-in
 * user's verified email plus every one they sent, and the invitation writes.
 */
internal class InvitationsSource(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val writes: PendingWrites
) {

    private val results = MergedResults(Invitation::id)
    val invitations: StateFlow<List<Invitation>> = results.items

    private val collection get() = firestore.collection(InvitationDto.COLLECTION)
    private fun ref(invitationId: String) = collection.document(invitationId)

    /** [verifiedEmail] null (not verified yet): the rules would deny the "to me" query, so it isn't attached. */
    fun liveQueries(userId: String, verifiedEmail: String?): List<LiveQuery> = listOfNotNull(
        LiveQuery(SENT, collection.whereEqualTo(InvitationDto.INVITED_BY, userId), onRemoved = { results.remove(SENT) }) { snapshot ->
            results.put(SENT, snapshot.documents.mapNotNull(InvitationDto::fromSnapshot))
        },
        verifiedEmail?.let { email ->
            // dropOnDenied: a token that doesn't carry email_verified yet shouldn't fail the whole sync.
            LiveQuery(TO_ME, collection.whereEqualTo(InvitationDto.EMAIL, email), dropOnDenied = true, onRemoved = { results.remove(TO_ME) }) { snapshot ->
                results.put(TO_ME, snapshot.documents.mapNotNull(InvitationDto::fromSnapshot).filter { it.status == InvitationStatus.PENDING })
            }
        }
    )

    fun clear() = results.clear()

    /**
     * Sends [invitation] (built by the caller, PENDING): creates it, returns the existing one when it
     * is already pending, and re-opens a DECLINED / CANCELLED one. Retrying is safe.
     */
    suspend fun send(invitation: Invitation): Invitation {
        val existing = results.items.value.find { it.id == invitation.id && it.invitedBy == invitation.invitedBy }
        return when (existing?.status) {
            InvitationStatus.PENDING -> existing
            InvitationStatus.ACCEPTED -> throw IllegalArgumentException("${invitation.email} already accepted an earlier invitation")
            InvitationStatus.DECLINED, InvitationStatus.CANCELLED -> {
                writes.submit(queued(invitation)) { ref(invitation.id).update(InvitationDto.statusUpdate(InvitationStatus.PENDING)).await() }
                existing.copy(status = InvitationStatus.PENDING)
            }
            null -> {
                try {
                    ref(invitation.id).createOnce(InvitationDto.toMap(invitation), writes, queued(invitation))
                } catch (e: FirebaseFirestoreException) {
                    if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                    throw IllegalArgumentException("Couldn't invite ${invitation.email}. Someone may have invited them already.", e)
                }
                invitation
            }
        }
    }

    private fun queued(invitation: Invitation) = QueuedWrite(QueuedWrite.Kind.INVITATION, invitation.id, invitation.email)

    /**
     * Group invite: in one batch, marks it ACCEPTED, adds the user to the group's `memberIds` and logs
     * MEMBER_JOINED as [userName] (unless [isMember] says they already are, e.g. joined by link).
     * Friend invite: marks it ACCEPTED and links both users' `friendIds`. Accepting twice succeeds.
     */
    suspend fun accept(invitationId: String, userName: String, isMember: (groupId: String) -> Boolean): Result<Unit> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("No user logged in")
        // The rules check the token's email_verified; make sure it is current.
        user.getIdToken(true).await()
        val invitation = find(invitationId)
        if (invitation.status == InvitationStatus.ACCEPTED) return@runCatching
        require(invitation.status == InvitationStatus.PENDING) { "This invitation is no longer pending" }
        val batch = firestore.batch().update(ref(invitation.id), InvitationDto.statusUpdate(InvitationStatus.ACCEPTED))
        if (invitation.groupId != null) {
            batch.update(firestore.collection(GroupDto.COLLECTION).document(invitation.groupId), GroupDto.MEMBER_IDS, FieldValue.arrayUnion(user.uid))
            if (!isMember(invitation.groupId)) {
                val joined = groupEvent(
                    invitation.groupId, GroupEventType.MEMBER_JOINED, user.uid, userName, subjectId = user.uid,
                    details = mapOf(GroupEvent.VIA to GroupEvent.VIA_INVITE)
                )
                batch.logGroupEvent(firestore, joined)
            }
        } else {
            batch.linkFriends(firestore, user.uid, invitation.invitedBy)
        }
        try {
            batch.commit().await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            throw IllegalStateException("Couldn't accept this invitation. Check that your email is verified; the group may also be full.", e)
        }
    }

    suspend fun decline(invitationId: String): Result<Unit> = setStatus(invitationId, InvitationStatus.DECLINED)

    suspend fun cancel(invitationId: String): Result<Unit> = setStatus(invitationId, InvitationStatus.CANCELLED)

    /**
     * Inviter only, any status: the invitation is gone for good (a pending one for the invitee too). Queued like the
     * other writes, so it works offline and the list drops it at once. Already gone, here or on the server, is success.
     */
    suspend fun delete(invitationId: String): Result<Unit> = runCatching {
        val invitation = results.items.value.find { it.id == invitationId } ?: return@runCatching
        require(invitation.invitedBy == auth.currentUser?.uid) { "Only the person who sent this invitation can delete it" }
        val ref = ref(invitationId)
        writes.submit(queued(invitation)) {
            try {
                ref.delete().await()
            } catch (e: FirebaseFirestoreException) {
                // The rules deny deleting a missing doc: another device deleted it first.
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || runCatching { ref.existsOnServer() }.getOrDefault(true)) throw e
            }
        }
    }

    private suspend fun setStatus(invitationId: String, status: InvitationStatus): Result<Unit> = runCatching {
        val invitation = find(invitationId)
        if (invitation.status == status) return@runCatching
        require(invitation.status == InvitationStatus.PENDING) { "This invitation is no longer pending" }
        if (status == InvitationStatus.CANCELLED) {
            require(invitation.invitedBy == auth.currentUser?.uid) { "Only the person who sent this invitation can cancel it" }
        }
        ref(invitationId).update(InvitationDto.statusUpdate(status)).await()
    }

    /** The loaded invitation, else a server read (the "to me" list only keeps pending ones). */
    private suspend fun find(invitationId: String): Invitation =
        results.items.value.find { it.id == invitationId }
            ?: InvitationDto.fromSnapshot(ref(invitationId).get().await())
            ?: throw IllegalArgumentException("This invitation no longer exists")

    private companion object {
        const val SENT = "invitations/sent"
        const val TO_ME = "invitations/to-me"
    }
}

/** A PENDING invitation of [email] (normalized) to [group], sent by [invitedBy]. */
internal fun groupInvitation(group: Group, email: String, invitedBy: String, inviterName: String) = Invitation(
    id = Invitation.groupInviteId(group.id, email),
    email = email,
    groupId = group.id,
    groupName = group.name,
    invitedBy = invitedBy,
    inviterName = inviterName,
    status = InvitationStatus.PENDING
)

/**
 * Trimmed, lowercased, deduplicated invite emails, minus [excluded] (normalized: yourself and
 * people already in the group). Blank entries are ignored; an implausible address is an error.
 */
internal fun normalizeInviteEmails(emails: List<String>, excluded: Set<String>): List<String> =
    emails.map(Invitation::normalize).filter { it.isNotEmpty() }.distinct()
        .onEach { require(isPlausibleEmail(it)) { "$it isn't a valid email address" } }
        .filterNot { it in excluded }
