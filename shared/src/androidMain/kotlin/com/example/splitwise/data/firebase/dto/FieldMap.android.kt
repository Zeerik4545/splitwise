package com.example.splitwise.data.firebase.dto

import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.android
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior as NativeBehavior

/** The same getData() the DTOs read before Phase 3; only Timestamps become GitLive's common [Timestamp]. */
actual fun DocumentSnapshot.fieldMap(behavior: ServerTimestampBehavior): Map<String, Any?> =
    android.getData(NativeBehavior.valueOf(behavior.name)).orEmpty().mapValues { (_, v) -> common(v) }

private fun common(value: Any?): Any? = when (value) {
    is com.google.firebase.Timestamp -> Timestamp(value.seconds, value.nanoseconds)
    is Map<*, *> -> value.entries.associate { (k, v) -> k as String to common(v) }
    is List<*> -> value.map(::common)
    else -> value
}
