package com.example.splitwise.data.firebase

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.tasks.await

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
 */
internal suspend fun DocumentReference.createOnce(data: Map<String, Any?>) = createOnce(this) { set(data).await() }

/** [createOnce] for a batch that creates [witness] (plus related docs): an existing [witness] means the batch already landed. */
internal suspend fun WriteBatch.commitOnce(witness: DocumentReference) = createOnce(witness) { commit().await() }

private suspend fun createOnce(witness: DocumentReference, write: suspend () -> Unit) {
    try {
        write()
    } catch (e: FirebaseFirestoreException) {
        if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
        val exists = runCatching { witness.get(Source.SERVER).await().exists() }.getOrDefault(false)
        if (!exists) throw e
    }
}
