package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Member
import com.google.firebase.firestore.DocumentSnapshot

/** `users/{uid}` (schema v1, unchanged in v2) <-> [Member]. */
internal object UserDto {
    const val COLLECTION = "users"
    const val FRIEND_IDS = "friendIds"

    private const val ID = "id"
    private const val NAME = "name"
    const val EMAIL = "email"
    /** True once the account is deleted: the doc stays so shared expenses keep a name. */
    const val DELETED = "deleted"
    // ponytail: English only, the DTO has no Context; move to a string resource when the app is translated.
    const val DELETED_SUFFIX = " (deleted)"
    private const val AVATAR_COLOR = "avatarColorHex"
    const val DEFAULT_CURRENCY = "defaultCurrency"
    const val NAME_FIELD = "name"
    private const val CREATED_AT = "createdAt"
    private const val CREATOR_ID = "creatorId"
    private const val DEFAULT_COLOR = 0xFF1CC29F

    fun fromSnapshot(doc: DocumentSnapshot): Member? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /** Null when `name` is missing or a field has the wrong type. [Member.isCurrentUser] is always false. */
    fun fromMap(docId: String, data: Map<String, Any?>): Member? = try {
        val id = data.string(ID) ?: docId
        val name = data.string(NAME)
        if (name == null) null else Member(
            id = id,
            name = if (data[DELETED] == true) name + DELETED_SUFFIX else name,
            email = data.string(EMAIL) ?: "",
            avatarColorHex = data.long(AVATAR_COLOR) ?: DEFAULT_COLOR,
            friendIds = data.stringList(FRIEND_IDS),
            defaultCurrency = data.string(DEFAULT_CURRENCY)
        )
    } catch (e: Exception) {
        null
    }

    /** Overlays a stored profile on [fallback], field by field. Throws when a field has the wrong type. */
    fun mergeProfile(fallback: Member, data: Map<String, Any?>): Member = fallback.copy(
        name = data.string(NAME) ?: fallback.name,
        email = data.string(EMAIL) ?: fallback.email,
        avatarColorHex = data.long(AVATAR_COLOR) ?: fallback.avatarColorHex,
        friendIds = data.stringList(FRIEND_IDS),
        defaultCurrency = data.string(DEFAULT_CURRENCY)
    )

    /** [createdAt] is written for self-created profiles, [creatorId] for placeholder people. */
    fun toMap(member: Member, createdAt: Long? = null, creatorId: String? = null): Map<String, Any?> = buildMap {
        put(ID, member.id)
        put(NAME, member.name)
        put(EMAIL, member.email)
        put(AVATAR_COLOR, member.avatarColorHex)
        put(FRIEND_IDS, member.friendIds)
        if (member.defaultCurrency != null) put(DEFAULT_CURRENCY, member.defaultCurrency)
        if (createdAt != null) put(CREATED_AT, createdAt)
        if (creatorId != null) put(CREATOR_ID, creatorId)
    }
}
