package com.example.splitwise.data.firebase

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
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
internal suspend fun DocumentReference.createOnce(data: Map<String, Any?>) {
    try {
        set(data).await()
    } catch (e: FirebaseFirestoreException) {
        if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
        val exists = runCatching { get(Source.SERVER).await().exists() }.getOrDefault(false)
        if (!exists) throw e
    }
}
