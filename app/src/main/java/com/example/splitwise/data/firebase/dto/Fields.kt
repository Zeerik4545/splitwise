package com.example.splitwise.data.firebase.dto

import android.util.Log
import com.example.splitwise.data.firebase.LOG_TAG
import com.google.firebase.firestore.DocumentSnapshot

// Typed reads over a document's field map, matching DocumentSnapshot.getString/getLong/getDouble:
// null when the field is absent, an exception when it holds the wrong type (the mappers turn that
// into "malformed document").

internal inline fun <reified T : Any> Map<String, Any?>.field(key: String): T? {
    val value = this[key] ?: return null
    return value as? T ?: throw IllegalArgumentException("Field '$key' is not a ${T::class.simpleName}")
}

internal fun Map<String, Any?>.string(key: String): String? = field<String>(key)

internal fun Map<String, Any?>.long(key: String): Long? = field<Number>(key)?.toLong()

internal fun Map<String, Any?>.double(key: String): Double? = field<Number>(key)?.toDouble()

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.stringList(key: String): List<String> = (this[key] as? List<String>) ?: emptyList()

/** Runs a DTO's `fromMap` on [this] document; a malformed document is logged by ID and skipped. */
internal inline fun <T> DocumentSnapshot.mapOrSkip(
    collection: String,
    fromMap: (id: String, data: Map<String, Any?>) -> T?
): T? = fromMap(id, data.orEmpty()) ?: run {
    Log.w(LOG_TAG, "Skipping malformed $collection document $id")
    null
}
