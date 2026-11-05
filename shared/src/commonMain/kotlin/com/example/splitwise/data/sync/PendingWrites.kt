package com.example.splitwise.data.sync

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import com.example.splitwise.data.firebase.userMessage

/**
 * Turns "await the server ack" into a [WriteOutcome] that never hangs (docs/PLAN.md M8).
 *
 * Firestore applies every write to its local cache at once and queues it (persisted, so it survives
 * restarts; the document id stays the idempotency key). Its Task only completes on the server's
 * answer, which never comes while offline. [submit] waits for that answer up to [ackTimeoutMs] (not
 * at all when [isOnline] is false); without it the caller gets [WriteOutcome.Pending] and the ack is
 * awaited in [scope] instead. A later rejection becomes a [QueuedWrite] with an error in [rejected].
 *
 * Waiting writes are persisted too: after a restart nothing awaits their Tasks any more, so
 * [recheck] asks the server whether each created document landed.
 */
class PendingWrites(
    /** App-scoped, with a SupervisorJob: outlives screens, and a failed ack doesn't cancel the rest. */
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val store: SyncStore,
    private val ackTimeoutMs: Long = ACK_TIMEOUT_MS,
    /** The server has [write] (acked now, acked later, or found by [recheck]): push notifications go out from here. */
    private val onConfirmed: (write: QueuedWrite) -> Unit = {},
) : SynchronizedObject() {
    private var userId: String? = null
    private val _all = MutableStateFlow<List<QueuedWrite>>(emptyList())
    // Ids with a live ack in this process; everything else waiting is from an earlier run.
    private val watching = mutableSetOf<String>()

    private val _rejected = MutableStateFlow<List<QueuedWrite>>(emptyList())
    val rejected: StateFlow<List<QueuedWrite>> = _rejected.asStateFlow()

    /** Loads the signed-in user's records; null (signed out) forgets them in memory. */
    fun bind(userId: String?) {
        synchronized(this) {
            this.userId = userId
            publish(userId?.let(store::writes).orEmpty())
        }
    }

    /**
     * Runs [ack] (the write, awaiting the server). Confirmed: [ack] finished in time. Its failure
     * (validation, rules) is thrown to the caller as before. Pending: still waiting; [write] is kept
     * until the answer arrives. A retry of a rejected record (same id) replaces it.
     */
    suspend fun submit(write: QueuedWrite, ack: suspend () -> Unit): WriteOutcome {
        val owner = userId
        update(owner) { list -> list.filterNot { it.id == write.id } }
        val job = scope.async(start = CoroutineStart.UNDISPATCHED) { ack() }
        if (!job.isCompleted && isOnline()) withTimeoutOrNull(ackTimeoutMs) { job.join() }
        if (job.isCompleted) {
            job.await()
            onConfirmed(write)
            return WriteOutcome.Confirmed
        }
        synchronized(this) { watching += write.id }
        update(owner) { it + write }
        job.invokeOnCompletion { e ->
            synchronized(this) { watching -= write.id }
            val rejection = e?.takeIf { it !is CancellationException }
            if (e == null) onConfirmed(write)
            update(owner) { list ->
                list.filterNot { it.id == write.id } + listOfNotNull(rejection?.let { write.copy(error = it.userMessage ?: REJECTED) })
            }
        }
        return WriteOutcome.Pending
    }

    fun discard(id: String) = update(userId) { list -> list.filterNot { it.id == id } }

    /**
     * Settles records left waiting by an earlier run: after [flush] (Firestore sent its queue), a
     * created document that [exists] landed; a missing one was rejected. Records without a path
     * can't be checked and are dropped; a failed check (still offline) keeps the record for next time.
     */
    suspend fun recheck(flush: suspend () -> Unit, exists: suspend (path: String) -> Boolean) {
        val owner = userId ?: return
        val stale = synchronized(this) { _all.value.filter { it.error == null && it.id !in watching } }
        if (stale.isEmpty()) return
        flush()
        for (write in stale) {
            val landed = if (write.path == null) true else runCatching { exists(write.path) }.getOrNull() ?: continue
            if (landed) onConfirmed(write)
            update(owner) { list -> list.filterNot { it.id == write.id } + listOfNotNull(write.copy(error = REJECTED).takeIf { !landed }) }
        }
    }

    /** Applies [change] to [owner]'s records, unless the user changed meanwhile (a late ack after sign-out). */
    private fun update(owner: String?, change: (List<QueuedWrite>) -> List<QueuedWrite>) {
        synchronized(this) {
            if (owner == null || owner != userId) return
            val next = change(_all.value)
            store.setWrites(owner, next)
            publish(next)
        }
    }

    private fun publish(all: List<QueuedWrite>) {
        _all.value = all
        _rejected.value = all.filter { it.error != null }
    }

    companion object {
        /** How long a create waits for the server while online before it reports [WriteOutcome.Pending]. */
        const val ACK_TIMEOUT_MS = 3_000L
        const val REJECTED = "The server didn't accept this change."
    }
}
