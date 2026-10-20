package com.example.splitwise.data.model

enum class InvitationStatus { PENDING, ACCEPTED, DECLINED, CANCELLED }

/** An email invited to a group ([groupId] != null) or to be a friend ([groupId] == null). See docs/FIRESTORE_SCHEMA.md. */
data class Invitation(
    val id: String,
    val email: String,
    val groupId: String?,
    val groupName: String,
    val invitedBy: String,
    val inviterName: String,
    val status: InvitationStatus
) {
    companion object {
        /** Deterministic ids let security rules find the invitation for a join. */
        fun groupInviteId(groupId: String, email: String) = "${groupId}__${normalize(email)}"
        fun friendInviteId(inviterId: String, email: String) = "friend__${inviterId}__${normalize(email)}"
        fun normalize(email: String) = email.trim().lowercase()
    }
}
