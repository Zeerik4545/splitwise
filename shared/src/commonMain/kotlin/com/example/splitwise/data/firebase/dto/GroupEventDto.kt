package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.WriteBatch

/** `groups/{groupId}/activity/{eventId}` (docs/FIRESTORE_SCHEMA.md "Group activity") <-> [GroupEvent]. */
internal object GroupEventDto {
    const val COLLECTION = "activity"
    const val CREATED_AT = "createdAt"

    private const val TYPE = "type"
    private const val ACTOR_ID = "actorId"
    private const val ACTOR_NAME = "actorName"
    private const val SUBJECT_ID = "subjectId"
    private const val SUBJECT_NAME = "subjectName"
    private const val DETAILS = "details"

    /** A just-written event's server time is still pending locally: use the estimate so it sorts and shows at once. */
    fun fromSnapshot(groupId: String, doc: DocumentSnapshot): GroupEvent? =
        fromMap(groupId, doc.id, doc.fieldMap(ServerTimestampBehavior.ESTIMATE))

    /** Null for malformed documents or a type this app version doesn't know. */
    fun fromMap(groupId: String, docId: String, data: Map<String, Any?>): GroupEvent? = try {
        if (!data.isSchemaV2()) null else GroupEvent(
            id = docId,
            groupId = groupId,
            type = GroupEventType.valueOf(data.requireString(TYPE)),
            actorId = data.requireString(ACTOR_ID),
            actorName = data.requireString(ACTOR_NAME),
            subjectId = data.string(SUBJECT_ID),
            subjectName = data.string(SUBJECT_NAME),
            details = data.field<Map<*, *>>(DETAILS).orEmpty().entries.associate { (k, v) -> k as String to v as String },
            createdAt = data.millis(CREATED_AT) ?: throw IllegalArgumentException("Field '$CREATED_AT' is missing"),
        )
    } catch (e: Exception) {
        null
    }

    /** The create payload: `createdAt` is the server time. Events are never updated. */
    fun toMap(event: GroupEvent): Map<String, Any?> = buildMap {
        put(TYPE, event.type.name)
        put(ACTOR_ID, event.actorId)
        put(ACTOR_NAME, event.actorName)
        event.subjectId?.let { put(SUBJECT_ID, it) }
        event.subjectName?.let { put(SUBJECT_NAME, it) }
        put(DETAILS, event.details)
        put(CREATED_AT, FieldValue.serverTimestamp)
        put(SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
    }
}

/** Adds [event] to this batch, so the log entry lands with the change it records or not at all. */
internal fun WriteBatch.logGroupEvent(firestore: FirebaseFirestore, event: GroupEvent): WriteBatch = set(
    firestore.collection(GroupDto.COLLECTION).document(event.groupId).collection(GroupEventDto.COLLECTION).document(event.id),
    GroupEventDto.toMap(event),
)
