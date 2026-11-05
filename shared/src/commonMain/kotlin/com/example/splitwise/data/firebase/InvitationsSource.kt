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
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.code
import kotlinx.coroutines.flow.StateFlow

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
        LiveQuery(SENT, collection.where { InvitationDto.INVITED_BY equalTo userId }, onRemoved = { results.remove(SENT) }) { snapshot ->
            results.put(SENT, snapshot.documents.mapNotNull(InvitationDto::fromSnapshot))
        },
        verifiedEmail?.let { email ->
            // dropOnDenied: a token that doesn't carry email_verified yet shouldn't fail the whole sync.
            LiveQuery(TO_ME, collection.where { InvitationDto.EMAIL equalTo email }, dropOnDenied = true, onRemoved = { results.remove(TO_ME) }) { snapshot ->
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
                writes.submit(queued(invitation)) { ref(invitation.id).update(InvitationDto.statusUpdate(InvitationStatus.PENDING)) }
                existing.copy(status = InvitationStatus.PENDING)
            }
            null -> {
                try {
                    ref(invitation.id).createOnce(InvitationDto.toMap(invitation), writes, queued(invitation))
                } catch (e: FirebaseFirestoreException) {
                    if (e.code != FirestoreExceptionCode.PERMISSION_DENIED) throw e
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
        user.getIdToken(true)
        val invitation = find(invitationId)
        if (invitation.status == InvitationStatus.ACCEPTED) return@runCatching
        require(invitation.status == InvitationStatus.PENDING) { "This invitation is no longer pending" }
        val batch = firestore.batch().update(ref(invitation.id), InvitationDto.statusUpdate(InvitationStatus.ACCEPTED))
        val groupId = invitation.groupId
        if (groupId != null) {
            batch.update(firestore.collection(GroupDto.COLLECTION).document(groupId), mapOf(GroupDto.MEMBER_IDS to FieldValue.arrayUnion(user.uid)))
            if (!isMember(groupId)) {
                val joined = groupEvent(
                    groupId, GroupEventType.MEMBER_JOINED, user.uid, userName, subjectId = user.uid,
                    details = mapOf(GroupEvent.VIA to GroupEvent.VIA_INVITE)
                )
                batch.logGroupEvent(firestore, joined)
            }
        } else {
            batch.linkFriends(firestore, user.uid, invitation.invitedBy)
        }
        try {
            batch.commit()
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirestoreExceptionCode.PERMISSION_DENIED) throw e
            throw IllegalStateException("Couldn't accept this invitation. Check that your email is verified; the group may also be full.", e)
        }
    }

    suspend fun decline(invitationId: String): Result<Unit> = runCatching {
        val invitation = find(invitationId)
        if (invitation.status == InvitationStatus.DECLINED) return@runCatching
        require(invitation.status == InvitationStatus.PENDING) { "This invitation is no longer pending" }
        ref(invitationId).update(InvitationDto.statusUpdate(InvitationStatus.DECLINED))
    }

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
                ref.delete()
            } catch (e: FirebaseFirestoreException) {
                // The rules deny deleting a missing doc: another device deleted it first.
                if (e.code != FirestoreExceptionCode.PERMISSION_DENIED || runCatching { ref.existsOnServer() }.getOrDefault(true)) throw e
            }
        }
    }

    /** The loaded invitation, else a server read (the "to me" list only keeps pending ones). */
    private suspend fun find(invitationId: String): Invitation =
        results.items.value.find { it.id == invitationId }
            ?: InvitationDto.fromSnapshot(ref(invitationId).get())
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
