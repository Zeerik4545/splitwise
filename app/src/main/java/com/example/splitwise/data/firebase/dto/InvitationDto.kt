package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/** `invitations/{invitationId}` (schema "M4 additions", docs/FIRESTORE_SCHEMA.md) <-> [Invitation]. */
internal object InvitationDto {
    const val COLLECTION = "invitations"
    const val EMAIL = "email"
    const val INVITED_BY = "invitedBy"

    private const val ID = "id"
    private const val GROUP_ID = "groupId"
    private const val GROUP_NAME = "groupName"
    private const val INVITER_NAME = "inviterName"
    private const val STATUS = "status"
    private const val CREATED_AT = "createdAt"

    fun fromSnapshot(doc: DocumentSnapshot): Invitation? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /** Null for legacy (non-v2) or malformed documents, including an unknown status or an id that doesn't match its email/group. */
    fun fromMap(docId: String, data: Map<String, Any?>): Invitation? = try {
        if (!data.isSchemaV2()) null else Invitation(
            id = data.requireString(ID),
            email = data.requireString(EMAIL),
            groupId = data.requireString(GROUP_ID).ifEmpty { null },
            groupName = data.requireString(GROUP_NAME),
            invitedBy = data.requireString(INVITED_BY),
            inviterName = data.requireString(INVITER_NAME),
            status = InvitationStatus.valueOf(data.requireString(STATUS))
        ).also {
            require(it.id == docId) { "id != document ID" }
            require(it.email == Invitation.normalize(it.email)) { "email is not normalized" }
            val expectedId = it.groupId?.let { g -> Invitation.groupInviteId(g, it.email) } ?: Invitation.friendInviteId(it.invitedBy, it.email)
            require(it.id == expectedId) { "id doesn't match the invitation" }
        }
    } catch (e: Exception) {
        null
    }

    /** The create payload: `createdAt` is server time. */
    fun toMap(invitation: Invitation): Map<String, Any?> = mapOf(
        ID to invitation.id,
        EMAIL to invitation.email,
        GROUP_ID to (invitation.groupId ?: ""),
        GROUP_NAME to invitation.groupName,
        INVITED_BY to invitation.invitedBy,
        INVITER_NAME to invitation.inviterName,
        STATUS to invitation.status.name,
        CREATED_AT to FieldValue.serverTimestamp(),
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION
    )

    /** The only field that changes after create. */
    fun statusUpdate(status: InvitationStatus): Map<String, Any> = mapOf(STATUS to status.name)
}
