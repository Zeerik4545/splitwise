package com.example.splitwise.data.sync

/**
 * An operation that can't be queued offline was tried without a connection. Transactions (expense
 * edit / delete / restore) need the server's current state, and membership or invitation changes are
 * checked against it; Firestore would fail or wait forever, so they are refused up front instead.
 */
class OfflineException(message: String) : Exception(message)

object OnlineOnly {
    const val EDIT = "You're offline. Editing needs a connection."
    const val GROUP = "You're offline. Changing a group needs a connection."
    const val INVITATION = "You're offline. Answering an invitation needs a connection."
    const val PHONE = "You're offline. Saving your phone number needs a connection."
    const val LOOKUP = "You're offline. Finding people by phone needs a connection."
    const val ACCOUNT = "You're offline. Deleting your account needs a connection."
}

/** [block] when [online]; otherwise fails at once with [OfflineException]([message]). */
internal inline fun <T> onlineOnly(online: Boolean, message: String, block: () -> Result<T>): Result<T> =
    if (online) block() else Result.failure(OfflineException(message))
