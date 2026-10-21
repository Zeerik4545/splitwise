package com.example.splitwise.domain.activity

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.Money

/** What the type filter chooses between. */
enum class ActivityType { EXPENSES, PAYMENTS, DELETED, MEMBERS }

/** Label shown on a row whose record was changed after it was created. */
enum class ActivityStatus { NONE, EDITED, DELETED, REVERSED, REVERSAL }

/** Fields every event carries, already resolved to display names (so search never needs the lookup tables). */
data class EventInfo(
    /** The expense / settlement / group event id; unique per event (one event per record, showing its latest state). */
    val id: String,
    val timestamp: Long,
    val actorId: String,
    val actorName: String?,
    val groupId: String?,
    val groupName: String?,
    /** Everyone the record involves (payer + split members; payer + recipient; actor + subject). */
    val participantIds: List<String>,
    /** Display name by id for the participants that could be resolved. */
    val participantNames: Map<String, String>,
    /** Null for group events: they move no money. */
    val amount: Money?,
    val title: String,
    val notes: String,
) {
    val peopleNames: List<String> get() = participantNames.values.toList()
}

sealed class ActivityEvent {
    abstract val info: EventInfo
    abstract val type: ActivityType
    abstract val status: ActivityStatus

    val id get() = info.id
    val timestamp get() = info.timestamp
    val currency get() = info.amount?.currency?.code

    data class ExpenseAdded(val expense: Expense, override val info: EventInfo) : ActivityEvent() {
        override val type get() = ActivityType.EXPENSES
        override val status get() = ActivityStatus.NONE
    }

    data class ExpenseEdited(val expense: Expense, override val info: EventInfo) : ActivityEvent() {
        override val type get() = ActivityType.EXPENSES
        override val status get() = ActivityStatus.EDITED
    }

    data class ExpenseDeleted(val expense: Expense, override val info: EventInfo) : ActivityEvent() {
        override val type get() = ActivityType.DELETED
        override val status get() = ActivityStatus.DELETED
    }

    /**
     * A recorded payment: status REVERSED once a reversal of it exists, REVERSAL for the reversal
     * record itself (M6: a swapped payment linked by `reversalOf`), else NONE.
     */
    data class SettlementRecorded(
        val settlement: Settlement,
        override val info: EventInfo,
        override val status: ActivityStatus = ActivityStatus.NONE,
    ) : ActivityEvent() {
        override val type get() = ActivityType.PAYMENTS
    }

    /** Something that happened to the group itself: created, joined, left, removed, guest added, renamed. */
    data class GroupChanged(val event: GroupEvent, override val info: EventInfo) : ActivityEvent() {
        override val type get() = ActivityType.MEMBERS
        override val status get() = ActivityStatus.NONE
    }
}

/**
 * One event per record, newest first. Expenses show their latest state: deleted, else edited
 * (`version > 1`), else added. Edited/deleted events are stamped with the change time (`updatedAt`).
 * [deleted] are soft-deleted expenses (they never affect balances). Unknown members are left out of
 * name lists rather than guessed. [groupEvents] are the groups' activity logs; a group of [groups]
 * without a GROUP_CREATED entry (created before the log existed) gets one from its createdAt/createdBy.
 * Group events name people by their current name, else the snapshot taken when it happened.
 */
fun buildActivityEvents(
    expenses: List<Expense>,
    deleted: List<Expense>,
    settlements: List<Settlement>,
    people: List<Member>,
    groups: List<Group>,
    reversedSettlementIds: Set<String> = emptySet(),
    groupEvents: List<GroupEvent> = emptyList(),
): List<ActivityEvent> {
    val names = people.associate { it.id to it.name }
    val groupNames = groups.associate { it.id to it.name }

    fun info(
        id: String, timestamp: Long, actorId: String, groupId: String?, participants: List<String>,
        amount: Money?, title: String, notes: String, snapshots: Map<String, String> = emptyMap(),
    ): EventInfo {
        fun name(id: String) = names[id] ?: snapshots[id]
        return EventInfo(
            id, timestamp, actorId, name(actorId), groupId, groupId?.let(groupNames::get), participants,
            participants.mapNotNull { id -> name(id)?.let { id to it } }.toMap(), amount, title, notes,
        )
    }

    fun expenseInfo(e: Expense, changed: Boolean) = info(
        e.id,
        if (changed) e.updatedAt ?: e.timestamp else e.timestamp,
        (if (changed) e.updatedBy else e.createdBy).ifBlank { e.createdBy }.ifBlank { e.paidById },
        e.groupId, e.participantIds, e.total, e.title, e.notes,
    )

    val live = expenses.filterNot { it.deleted }.map {
        if (it.version > 1) ActivityEvent.ExpenseEdited(it, expenseInfo(it, changed = true))
        else ActivityEvent.ExpenseAdded(it, expenseInfo(it, changed = false))
    }
    val gone = deleted.filter { it.deleted }.map { ActivityEvent.ExpenseDeleted(it, expenseInfo(it, changed = true)) }
    val payments = settlements.map {
        ActivityEvent.SettlementRecorded(
            it,
            info(
                it.id, it.timestamp, it.createdBy.ifBlank { it.fromMemberId }, it.groupId,
                listOf(it.fromMemberId, it.toMemberId).distinct(), it.amount, "", "",
            ),
            when {
                it.isReversal -> ActivityStatus.REVERSAL
                it.id in reversedSettlementIds -> ActivityStatus.REVERSED
                else -> ActivityStatus.NONE
            },
        )
    }
    val logged = groupEvents.filter { it.type == GroupEventType.GROUP_CREATED }.mapTo(HashSet()) { it.groupId }
    val synthesized = groups.filter { it.id !in logged && it.createdBy.isNotEmpty() }.mapNotNull { g ->
        g.createdAt?.let { GroupEvent(g.id, g.id, GroupEventType.GROUP_CREATED, g.createdBy, actorName = "", createdAt = it) }
    }
    val groupChanges = (groupEvents + synthesized).map { e ->
        val snapshots = listOfNotNull(e.actorId to e.actorName, e.subjectId?.let { id -> e.subjectName?.let { id to it } })
            .filter { it.second.isNotEmpty() }.toMap()
        // title: the names a rename moved between, so search finds the old name too.
        val title = listOfNotNull(e.details[GroupEvent.OLD_NAME], e.details[GroupEvent.NEW_NAME]).joinToString(" ")
        ActivityEvent.GroupChanged(
            e, info(e.id, e.createdAt, e.actorId, e.groupId, listOfNotNull(e.actorId, e.subjectId).distinct(), null, title, "", snapshots),
        )
    }
    return (live + gone + payments + groupChanges).sortedWith(compareByDescending<ActivityEvent> { it.timestamp }.thenBy { it.id })
}
