package com.example.splitwise.notifications

import com.example.splitwise.data.sync.QueuedWrite

/**
 * What [com.example.splitwise.data.FirestoreSplitwiseRepository] asks of push notifications (docs/NOTIFICATIONS.md).
 * Android: `notifications/Push` in the app. iOS: none yet (Phase 6).
 */
interface PushNotifier {
    /** A session started: this device's token doc holds the current token. */
    fun register(uid: String)

    /** Before sign-out or account deletion, while the rules still let [uid] delete this device's doc. */
    suspend fun unregister(uid: String, online: Boolean)

    /** Relay events (fire and forget): a create the server confirmed, */
    fun confirmed(write: QueuedWrite)

    /** an expense edited, deleted or restored, */
    fun expenseChanged(expenseId: String)

    /** a member the owner added. */
    fun memberAdded(groupId: String, memberId: String)
}
