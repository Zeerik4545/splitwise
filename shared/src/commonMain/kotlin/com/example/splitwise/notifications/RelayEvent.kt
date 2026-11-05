package com.example.splitwise.notifications

import com.example.splitwise.data.sync.QueuedWrite

// Push notifications, the part the data layer sends (docs/NOTIFICATIONS.md). The rest of the pure model
// (channels, PushMessage, DeepLinks) is in :app notifications/PushModel.kt until the nav keys move to common.

/** What the signed-in user just did, for the relay (relay/src/index.js): a type and ids, never recipients or text. */
data class RelayEvent(val type: String, val ids: Map<String, String>) {
    companion object {
        /** A create the server confirmed ([com.example.splitwise.data.sync.PendingWrites]). */
        fun confirmed(write: QueuedWrite): RelayEvent = when (write.kind) {
            QueuedWrite.Kind.EXPENSE -> RelayEvent("expense_added", mapOf("expenseId" to write.id))
            QueuedWrite.Kind.SETTLEMENT -> RelayEvent("payment_added", mapOf("settlementId" to write.id)) // reversals too
            QueuedWrite.Kind.GROUP -> RelayEvent("group_created", mapOf("groupId" to write.id)) // its members and invites
            QueuedWrite.Kind.INVITATION -> RelayEvent("invitation_sent", mapOf("invitationId" to write.id))
            QueuedWrite.Kind.FRIEND -> RelayEvent("friend_added", mapOf("friendId" to write.id))
        }

        /** Edited, deleted or restored: the relay reads which from the expense's newest revision. */
        fun expenseChanged(expenseId: String) = RelayEvent("expense_changed", mapOf("expenseId" to expenseId))

        fun memberAdded(groupId: String, memberId: String) =
            RelayEvent("member_added", mapOf("groupId" to groupId, "memberId" to memberId))
    }
}
