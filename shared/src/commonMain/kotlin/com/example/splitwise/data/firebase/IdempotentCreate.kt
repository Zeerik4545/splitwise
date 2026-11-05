package com.example.splitwise.data.firebase

import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.data.sync.WriteOutcome
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.WriteBatch
import dev.gitlive.firebase.firestore.code

/**
 * Creates [this] document once; the document ID is the client's idempotency key.
 *
 * A retry of a create that already reached the server is an update that changes the immutable
 * `createdAt` (a fresh server timestamp), so the rules deny it. On that denial we read the document
 * from the server: if it exists, the earlier attempt succeeded and the retry is a no-op success.
 *
 * Not a `runTransaction { if (get(ref).exists()) … }`: the rules dereference `resource.data` on
 * `get`, so reading a document that doesn't exist yet is itself PERMISSION_DENIED and the
 * transaction could never create anything.
 *
 * M8: never hangs offline. Returns [WriteOutcome.Pending] once the write is applied locally and
 * queued when the server doesn't answer in time ([PendingWrites]); a later rejection shows up as
 * [write] in [PendingWrites.rejected].
 */
internal suspend fun DocumentReference.createOnce(data: Map<String, Any?>, writes: PendingWrites, write: QueuedWrite): WriteOutcome =
    writes.submit(write.copy(path = path)) { createOnce(this) { set(data) } }

/** [createOnce] for a batch that creates [witness] (plus related docs): an existing [witness] means the batch already landed. */
internal suspend fun WriteBatch.commitOnce(witness: DocumentReference, writes: PendingWrites, write: QueuedWrite): WriteOutcome =
    writes.submit(write.copy(path = witness.path)) { createOnce(witness) { commit() } }

private suspend fun createOnce(witness: DocumentReference, write: suspend () -> Unit) {
    try {
        write()
    } catch (e: FirebaseFirestoreException) {
        if (e.code != FirestoreExceptionCode.PERMISSION_DENIED) throw e
        val exists = runCatching { witness.existsOnServer() }.getOrDefault(false)
        if (!exists) throw e
    }
}

/** Whether the document exists on the server. The rules deny `get` on a missing document, so a denial means "no". */
internal suspend fun DocumentReference.existsOnServer(): Boolean = try {
    get(Source.SERVER).exists
} catch (e: FirebaseFirestoreException) {
    if (e.code != FirestoreExceptionCode.PERMISSION_DENIED) throw e
    false
}
