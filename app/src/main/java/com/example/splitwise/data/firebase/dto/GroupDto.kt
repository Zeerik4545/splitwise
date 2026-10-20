package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.google.firebase.firestore.DocumentSnapshot

/** `groups/{groupId}` (schema v1) <-> [Group]. */
internal object GroupDto {
    const val COLLECTION = "groups"
    const val MEMBER_IDS = "memberIds"

    private const val ID = "id"
    private const val NAME = "name"
    private const val CATEGORY = "category"
    private const val CREATED_AT = "createdAt"

    fun fromSnapshot(doc: DocumentSnapshot): Group? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /** Null when `name` is missing or a field has the wrong type. Unknown categories become OTHER. */
    fun fromMap(docId: String, data: Map<String, Any?>): Group? = try {
        val id = data.string(ID) ?: docId
        val name = data.string(NAME)
        if (name == null) null else Group(
            id = id,
            name = name,
            category = enumOr(data.string(CATEGORY), GroupCategory.OTHER),
            memberIds = data.stringList(MEMBER_IDS),
            createdAt = data.long(CREATED_AT) ?: System.currentTimeMillis()
        )
    } catch (e: Exception) {
        null
    }

    fun toMap(group: Group): Map<String, Any?> = mapOf(
        ID to group.id,
        NAME to group.name,
        CATEGORY to group.category.name,
        MEMBER_IDS to group.memberIds,
        CREATED_AT to group.createdAt
    )
}

internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    if (name == null) default else runCatching { enumValueOf<E>(name) }.getOrDefault(default)
