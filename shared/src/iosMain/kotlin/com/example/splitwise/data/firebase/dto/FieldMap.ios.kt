@file:OptIn(ExperimentalForeignApi::class)

package com.example.splitwise.data.firebase.dto

import cocoapods.FirebaseFirestoreInternal.FIRServerTimestampBehavior
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.NativeTimestamp
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.ios
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.Foundation.NSNull
import platform.Foundation.NSNumber

/**
 * FIRDocumentSnapshot.data as the Android SDK would return it: NSNumber -> Long / Double / Boolean by its stored type
 * (so [requireInt] still rejects 10.0), FIRTimestamp -> [Timestamp], NSNull -> null.
 */
actual fun DocumentSnapshot.fieldMap(behavior: ServerTimestampBehavior): Map<String, Any?> {
    val native = when (behavior) {
        ServerTimestampBehavior.ESTIMATE -> FIRServerTimestampBehavior.FIRServerTimestampBehaviorEstimate
        ServerTimestampBehavior.NONE -> FIRServerTimestampBehavior.FIRServerTimestampBehaviorNone
        ServerTimestampBehavior.PREVIOUS -> FIRServerTimestampBehavior.FIRServerTimestampBehaviorPrevious
    }
    return fieldMapOf(ios.dataWithServerTimestampBehavior(native))
}

/** The conversion itself, apart from the snapshot so iosTest can feed it Foundation values. */
internal fun fieldMapOf(data: Map<Any?, *>?): Map<String, Any?> = data.orEmpty().entries.associate { (k, v) -> k as String to fieldValue(v) }

private fun fieldValue(value: Any?): Any? = when (value) {
    null, is NSNull -> null
    is NativeTimestamp -> Timestamp(value.seconds, value.nanoseconds)
    // Kotlin/Native hands NSNumber over as-is; its objCType says what Firestore stored ("c" = BOOL, "q" = int64, "d" = double).
    is NSNumber -> when (value.objCType?.toKString()) {
        "c", "B" -> value.boolValue
        "d", "f" -> value.doubleValue
        else -> value.longLongValue
    }
    is Map<*, *> -> value.entries.associate { (k, v) -> k as String to fieldValue(v) }
    is List<*> -> value.map(::fieldValue)
    else -> value
}
