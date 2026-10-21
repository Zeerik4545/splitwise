package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.domain.ledger.LedgerValidation
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/** `groups/{groupId}` (schema v2 + M4 guests, docs/FIRESTORE_SCHEMA.md) <-> [Group]. */
internal object GroupDto {
    const val COLLECTION = "groups"
    const val MEMBER_IDS = "memberIds"
    const val GUESTS = "guests"
    const val JOIN_TOKEN = "joinToken"

    private const val ID = "id"
    private const val NAME = "name"
    private const val CATEGORY = "category"
    private const val CURRENCY = "currency"
    private const val CREATED_BY = "createdBy"
    private const val CREATED_AT = "createdAt"
    private const val GUEST_ID = "id"
    private const val GUEST_NAME = "name"

    fun fromSnapshot(doc: DocumentSnapshot): Group? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /** Null for legacy (non-v2) or malformed documents. Unknown categories become OTHER; missing `guests` = none; `joinToken` is optional. */
    fun fromMap(docId: String, data: Map<String, Any?>): Group? = try {
        if (!data.isSchemaV2()) null else Group(
            id = data.requireString(ID),
            name = data.requireString(NAME),
            category = data.string(CATEGORY)?.let(GroupCategory::of) ?: GroupCategory.OTHER,
            currency = data.requireCurrency(CURRENCY),
            memberIds = data.stringList(MEMBER_IDS),
            createdBy = data.requireString(CREATED_BY),
            joinToken = data.string(JOIN_TOKEN),
            createdAt = data.millis(CREATED_AT),
            guests = data.field<List<*>>(GUESTS).orEmpty().map {
                @Suppress("UNCHECKED_CAST")
                val guest = it as? Map<String, Any?> ?: throw IllegalArgumentException("guest is not a map")
                Guest(guest.requireString(GUEST_ID), guest.requireString(GUEST_NAME)).also { g ->
                    require(Guest.isGuestId(g.id)) { "guest id without the guest_ prefix" }
                }
            }
        ).also {
            require(it.id == docId) { "id != document ID" }
            LedgerValidation.requireValid(it, it.createdBy)
        }
    } catch (e: Exception) {
        null
    }

    /** The create payload: `createdAt` is the server time, so this is only ever written once. */
    fun toMap(group: Group): Map<String, Any?> = mapOf(
        ID to group.id,
        NAME to group.name,
        CATEGORY to group.category.value,
        CURRENCY to group.currency.code,
        MEMBER_IDS to group.memberIds,
        GUESTS to group.guests.map(::guestToMap),
        CREATED_BY to group.createdBy,
        CREATED_AT to FieldValue.serverTimestamp(),
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION
    )

    /** The fields a member may edit (rename / recategorize). */
    fun detailsUpdate(name: String, category: GroupCategory): Map<String, Any> = mapOf(NAME to name, CATEGORY to category.value)

    /** A `guests` list item; also the value for arrayUnion / arrayRemove. */
    fun guestToMap(guest: Guest): Map<String, Any> = mapOf(GUEST_ID to guest.id, GUEST_NAME to guest.name)
}

internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    if (name == null) default else runCatching { enumValueOf<E>(name) }.getOrDefault(default)
