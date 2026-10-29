package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.dto.GroupEventDto
import com.example.splitwise.data.firebase.dto.InvitationDto
import com.example.splitwise.data.firebase.dto.logGroupEvent
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.groupEvent
import com.example.splitwise.data.newId
import com.example.splitwise.data.prepareGroup
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.ledger.MembershipPolicy
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Groups the signed-in user is a member of and each one's activity log, plus group and membership
 * writes. Every write also logs its [GroupEvent] in the same batch.
 */
internal class GroupsSource(private val firestore: FirebaseFirestore, private val writes: PendingWrites) {

    private val _groups = MutableStateFlow<List<Group>>(emptyList())
    val groups: StateFlow<List<Group>> = _groups.asStateFlow()

    private fun ref(groupId: String) = firestore.collection(GroupDto.COLLECTION).document(groupId)

    /**
     * Groups whose membership the server has confirmed (no pending local write). Group-scoped
     * listeners attach only for these: right after creating or joining a group, the server would
     * still deny `groupId == G` queries, and a denied listener is dropped.
     */
    var confirmedGroupIds: Set<String> = emptySet()
        private set

    /** [onChanged] runs when the groups or their confirmed set change, so group-scoped listeners can follow membership. */
    fun liveQuery(userId: String, onChanged: () -> Unit) = LiveQuery(
        GroupDto.COLLECTION,
        firestore.collection(GroupDto.COLLECTION).whereArrayContains(GroupDto.MEMBER_IDS, userId),
        includeMetadataChanges = true
    ) { snapshot ->
        val groups = snapshot.documents.mapNotNull(GroupDto::fromSnapshot)
        val confirmed = snapshot.documents.filterNot { it.metadata.hasPendingWrites() }.map { it.id }.toSet()
        if (groups == _groups.value && confirmed == confirmedGroupIds) return@LiveQuery
        _groups.value = groups
        confirmedGroupIds = confirmed
        onChanged()
    }

    private val eventResults = MergedResults(GroupEvent::id, compareByDescending { it.createdAt })
    /** The activity logs of the user's (confirmed) groups, newest first. */
    val events: StateFlow<List<GroupEvent>> = eventResults.items

    /** One listener per group on its newest [EVENT_LIMIT] events; dropped when access ends (left or removed). */
    fun eventQueries(groupIds: Collection<String>): List<LiveQuery> = groupIds.map { groupId ->
        val key = "${GroupEventDto.COLLECTION}/group/$groupId"
        val query = ref(groupId).collection(GroupEventDto.COLLECTION)
            .orderBy(GroupEventDto.CREATED_AT, Query.Direction.DESCENDING).limit(EVENT_LIMIT)
        LiveQuery(key, query, dropOnDenied = true, onRemoved = { eventResults.remove(key) }) { snapshot ->
            eventResults.put(key, snapshot.documents.mapNotNull { GroupEventDto.fromSnapshot(groupId, it) })
        }
    }

    fun clear() {
        _groups.value = emptyList()
        confirmedGroupIds = emptySet()
        eventResults.clear()
    }

    /** The loaded group, else a one-off read (e.g. right after creating it, before the listener caught up). */
    suspend fun find(groupId: String): Group =
        _groups.value.find { it.id == groupId }
            ?: runCatching { GroupDto.fromSnapshot(ref(groupId).get().await()) }.getOrNull()
            ?: throw IllegalArgumentException("This group isn't available. You may no longer be a member.")

    /**
     * Creates [group] for [creatorId] plus one PENDING invitation per email in [inviteEmails] (already
     * normalized and filtered by the caller), in one batch. Retrying the same group id succeeds.
     */
    suspend fun create(group: Group, creatorId: String?, inviterName: String, inviteEmails: List<String>): Result<Group> = runCatching {
        val stamped = prepareGroup(group.copy(guests = group.guests.map { it.copy(name = it.name.trim()) }), creatorId)
        requireValidGuests(stamped.guests)
        val batch = firestore.batch().set(ref(stamped.id), GroupDto.toMap(stamped))
            .logGroupEvent(firestore, groupEvent(stamped.id, GroupEventType.GROUP_CREATED, stamped.createdBy, inviterName))
        for (email in inviteEmails) {
            val invitation = groupInvitation(stamped, email, stamped.createdBy, inviterName)
            batch.set(firestore.collection(InvitationDto.COLLECTION).document(invitation.id), InvitationDto.toMap(invitation))
        }
        batch.commitOnce(witness = ref(stamped.id), writes, QueuedWrite(QueuedWrite.Kind.GROUP, stamped.id, stamped.name))
        stamped
    }

    /** Nothing changed: nothing is written (and nothing logged). */
    suspend fun updateDetails(groupId: String, name: String, category: GroupCategory, userId: String?, userName: String): Result<Unit> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val before = find(groupId)
        val updated = before.copy(name = name.trim(), category = category)
        LedgerValidation.requireValid(updated, updated.createdBy)
        val changes = GroupEvent.changes(before, updated)
        if (changes.isEmpty()) return@runCatching
        firestore.batch().update(ref(groupId), GroupDto.detailsUpdate(updated.name, category))
            .logGroupEvent(firestore, groupEvent(groupId, GroupEventType.GROUP_UPDATED, userId, userName, details = changes))
            .commit().await()
    }

    suspend fun addGuest(groupId: String, name: String, userId: String?, userName: String): Result<Guest> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val group = find(groupId)
        require(group.guests.size < MembershipPolicy.MAX_GUESTS) { "A group can have at most ${MembershipPolicy.MAX_GUESTS} guests" }
        val guest = Guest(Guest.ID_PREFIX + newId(), name.trim())
        requireValidGuests(group.guests + guest)
        firestore.batch().update(ref(groupId), GroupDto.GUESTS, FieldValue.arrayUnion(GroupDto.guestToMap(guest)))
            .logGroupEvent(firestore, groupEvent(groupId, GroupEventType.GUEST_ADDED, userId, userName, guest.id, guest.name))
            .commit().await()
        guest
    }

    /** Owner only: [memberId] (a user; [memberName] for the log, when known) becomes a member. */
    suspend fun addMember(groupId: String, memberId: String, memberName: String?, userId: String?, userName: String): Result<Unit> = runCatching {
        val group = find(groupId)
        require(userId != null && userId == group.createdBy) { "Only the owner of ${group.name} can add members" }
        require(memberId !in group.memberIds) { "${memberName ?: "This person"} is already in ${group.name}" }
        require(group.memberIds.size < LedgerValidation.MAX_GROUP_MEMBERS) {
            "A group can have at most ${LedgerValidation.MAX_GROUP_MEMBERS} members"
        }
        val name = memberName?.trim()?.take(LedgerValidation.MAX_NAME_LENGTH)?.ifEmpty { null }
        firestore.batch().update(ref(groupId), GroupDto.MEMBER_IDS, FieldValue.arrayUnion(memberId))
            .logGroupEvent(firestore, groupEvent(groupId, GroupEventType.MEMBER_ADDED, userId, userName, memberId, name))
            .commit().await()
    }

    /**
     * Owner only; blocked while [memberOrGuestId] has an open balance in the loaded [expenses] / [settlements].
     * [memberName]: the removed member's name for the log, when known (a guest's comes from the group).
     */
    suspend fun remove(
        groupId: String,
        memberOrGuestId: String,
        userId: String?,
        userName: String,
        memberName: String?,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): Result<Unit> = runCatching {
        val group = find(groupId)
        require(userId == group.createdBy) { "Only the owner of ${group.name} can remove people" }
        require(memberOrGuestId in MembershipPolicy.participantIds(group)) { "This person isn't in ${group.name}" }
        MembershipPolicy.requireCanLeave(memberOrGuestId, group, expenses, settlements)
        val guest = group.guests.find { it.id == memberOrGuestId }
        val batch = if (guest != null) {
            firestore.batch().update(ref(groupId), GroupDto.GUESTS, FieldValue.arrayRemove(GroupDto.guestToMap(guest)))
        } else {
            firestore.batch().update(ref(groupId), GroupDto.MEMBER_IDS, FieldValue.arrayRemove(memberOrGuestId))
        }
        val event = groupEvent(groupId, GroupEventType.MEMBER_REMOVED, userId, userName, memberOrGuestId, guest?.name ?: memberName)
        batch.logGroupEvent(firestore, event).commit().await()
    }

    /** Removes [userId] from the group; blocked for the owner and while they have an open balance. */
    suspend fun leave(
        groupId: String, userId: String?, userName: String, expenses: List<Expense>, settlements: List<Settlement>
    ): Result<Unit> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val group = find(groupId)
        MembershipPolicy.requireCanLeave(userId, group, expenses, settlements)
        firestore.batch().update(ref(groupId), GroupDto.MEMBER_IDS, FieldValue.arrayRemove(userId))
            .logGroupEvent(firestore, groupEvent(groupId, GroupEventType.MEMBER_LEFT, userId, userName))
            .commit().await()
    }

    /** See [com.example.splitwise.data.LedgerRepository.deleteGroup]. [invitationIds]: the owner's invitations to it. */
    suspend fun delete(
        groupId: String, userId: String?, expenses: List<Expense>, settlements: List<Settlement>, invitationIds: List<String>
    ): Result<Unit> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val group = find(groupId)
        MembershipPolicy.requireCanDelete(userId, group, expenses, settlements)
        val batch = firestore.batch().delete(ref(groupId))
        group.joinToken?.let { batch.delete(firestore.collection(GroupLinksSource.COLLECTION).document(it)) }
        invitationIds.forEach { batch.delete(firestore.collection(InvitationDto.COLLECTION).document(it)) }
        batch.commit().await()
    }

    private fun requireValidGuests(guests: List<Guest>) {
        require(guests.size <= MembershipPolicy.MAX_GUESTS) { "A group can have at most ${MembershipPolicy.MAX_GUESTS} guests" }
        require(guests.map { it.id }.toSet().size == guests.size) { "Each guest can appear only once" }
        for (guest in guests) {
            require(Guest.isGuestId(guest.id)) { "Guest id must start with ${Guest.ID_PREFIX}" }
            require(guest.name.isNotBlank()) { "Guest name cannot be blank" }
            require(guest.name.length <= LedgerValidation.MAX_NAME_LENGTH) { "Guest name must be at most ${LedgerValidation.MAX_NAME_LENGTH} characters" }
        }
    }

    private companion object {
        /** Per group; older events stay in Firestore. ponytail: no paging, add a cursor if a group's log outgrows it. */
        const val EVENT_LIMIT = 100L
    }
}
