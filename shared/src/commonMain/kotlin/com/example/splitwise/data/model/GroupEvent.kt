package com.example.splitwise.data.model

import com.example.splitwise.data.newId
import kotlin.time.Clock

enum class GroupEventType { GROUP_CREATED, MEMBER_JOINED, MEMBER_LEFT, MEMBER_REMOVED, GUEST_ADDED, GROUP_UPDATED, MEMBER_ADDED }

/**
 * One entry of a group's activity log (`groups/{groupId}/activity/{id}`, docs/FIRESTORE_SCHEMA.md
 * "Group activity"), written in the same batch as the change it records; never edited.
 * [actorName] / [subjectName] are snapshots from that moment. [subjectId] is the person joined, added
 * (by the owner) or removed, or the guest added. [details]: [OLD_NAME] / [NEW_NAME], [OLD_CATEGORY] / [NEW_CATEGORY]
 * (only what changed), [VIA] ([VIA_LINK] / [VIA_INVITE]). [createdAt] is the server time.
 */
data class GroupEvent(
    val id: String,
    val groupId: String,
    val type: GroupEventType,
    val actorId: String,
    val actorName: String,
    val subjectId: String? = null,
    val subjectName: String? = null,
    val details: Map<String, String> = emptyMap(),
    val createdAt: Long,
) {
    companion object {
        const val OLD_NAME = "oldName"
        const val NEW_NAME = "newName"
        const val OLD_CATEGORY = "oldCategory"
        const val NEW_CATEGORY = "newCategory"
        const val VIA = "via"
        const val VIA_LINK = "LINK"
        const val VIA_INVITE = "INVITE"

        /** What a rename / recategorize changes, as GROUP_UPDATED details; empty when nothing changes. */
        fun changes(before: Group, after: Group): Map<String, String> = buildMap {
            if (after.name != before.name) { put(OLD_NAME, before.name); put(NEW_NAME, after.name) }
            if (after.category != before.category) { put(OLD_CATEGORY, before.category.value); put(NEW_CATEGORY, after.category.value) }
        }
    }
}

/**
 * A new event by [actorId] now. GROUP_CREATED uses the group id as its id (one per group), which is
 * also the id of the one synthesized for groups older than the log.
 */
fun groupEvent(
    groupId: String,
    type: GroupEventType,
    actorId: String,
    actorName: String,
    subjectId: String? = null,
    subjectName: String? = null,
    details: Map<String, String> = emptyMap(),
) = GroupEvent(
    id = if (type == GroupEventType.GROUP_CREATED) groupId else newId(),
    groupId = groupId, type = type, actorId = actorId, actorName = actorName,
    subjectId = subjectId, subjectName = subjectName, details = details, createdAt = Clock.System.now().toEpochMilliseconds(),
)
