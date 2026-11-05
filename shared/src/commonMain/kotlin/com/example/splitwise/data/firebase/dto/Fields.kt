package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.firebase.LOG_TAG
import com.example.splitwise.data.log
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Timestamp

// Typed reads over a document's field map, matching DocumentSnapshot.getString/getLong:
// null when the field is absent, an exception when it holds the wrong type (the mappers turn that
// into "malformed document").

internal inline fun <reified T : Any> Map<String, Any?>.field(key: String): T? {
    val value = this[key] ?: return null
    return value as? T ?: throw IllegalArgumentException("Field '$key' is not a ${T::class.simpleName}")
}

internal fun Map<String, Any?>.string(key: String): String? = field<String>(key)

internal fun Map<String, Any?>.long(key: String): Long? = field<Number>(key)?.toLong()

/** A Firestore timestamp as epoch millis; null when absent or still a pending server timestamp. */
internal fun Map<String, Any?>.millis(key: String): Long? =
    (this[key] as? Timestamp)?.let { it.seconds * 1000 + it.nanoseconds / 1_000_000 } // = Timestamp.toDate().time on Android

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.stringList(key: String): List<String> = (this[key] as? List<String>) ?: emptyList()

/** A required string; throws when absent or not a string. */
internal fun Map<String, Any?>.requireString(key: String): String =
    string(key) ?: throw IllegalArgumentException("Field '$key' is missing")

/** A required integer (Firestore int64). Floating-point values, even 10.0, are rejected. */
internal fun Map<String, Any?>.requireInt(key: String): Long = when (val v = this[key]) {
    is Long -> v
    is Int -> v.toLong()
    null -> throw IllegalArgumentException("Field '$key' is missing")
    else -> throw IllegalArgumentException("Field '$key' is not an integer")
}

/** A required, supported ISO 4217 currency code. */
internal fun Map<String, Any?>.requireCurrency(key: String): CurrencyCode {
    val code = requireString(key)
    return Currencies.fromCode(code) ?: throw IllegalArgumentException("Unsupported currency '$code'")
}

internal const val SCHEMA_VERSION = "schemaVersion"
internal const val CURRENT_SCHEMA_VERSION = 2L

/** v2 documents carry the integer `schemaVersion: 2`; anything else is legacy and ignored. */
internal fun Map<String, Any?>.isSchemaV2(): Boolean = when (val v = this[SCHEMA_VERSION]) {
    is Long -> v == CURRENT_SCHEMA_VERSION
    is Int -> v.toLong() == CURRENT_SCHEMA_VERSION
    else -> false
}

/** Runs a DTO's `fromMap` on [this] document; a legacy or malformed document is logged by ID and skipped. */
internal inline fun <T> DocumentSnapshot.mapOrSkip(
    collection: String,
    fromMap: (id: String, data: Map<String, Any?>) -> T?
): T? {
    val fields = fieldMap()
    return fromMap(id, fields) ?: run {
        val kind = if (collection == UserDto.COLLECTION || fields.isSchemaV2()) "malformed" else "legacy (pre-v2)"
        log(LogLevel.WARN, LOG_TAG, "Skipping $kind $collection document $id")
        null
    }
}
