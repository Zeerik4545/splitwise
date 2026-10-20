package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.GroupDto
import com.example.splitwise.data.firebase.dto.InvitationDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.newId
import com.example.splitwise.data.prepareGroup
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.ledger.MembershipPolicy
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Groups the signed-in user is a member of, plus group and membership writes. */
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

    fun clear() {
        _groups.value = emptyList()
        confirmedGroupIds = emptySet()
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
        for (email in inviteEmails) {
            val invitation = groupInvitation(stamped, email, stamped.createdBy, inviterName)
            batch.set(firestore.collection(InvitationDto.COLLECTION).document(invitation.id), InvitationDto.toMap(invitation))
        }
        batch.commitOnce(witness = ref(stamped.id), writes, QueuedWrite(QueuedWrite.Kind.GROUP, stamped.id, stamped.name))
        stamped
    }

    suspend fun updateDetails(groupId: String, name: String, category: GroupCategory): Result<Unit> = runCatching {
        val updated = find(groupId).copy(name = name.trim(), category = category)
        LedgerValidation.requireValid(updated, updated.createdBy)
        ref(groupId).update(GroupDto.detailsUpdate(updated.name, category)).await()
    }

    suspend fun addGuest(groupId: String, name: String): Result<Guest> = runCatching {
        val group = find(groupId)
        require(group.guests.size < MembershipPolicy.MAX_GUESTS) { "A group can have at most ${MembershipPolicy.MAX_GUESTS} guests" }
        val guest = Guest(Guest.ID_PREFIX + newId(), name.trim())
        requireValidGuests(group.guests + guest)
        ref(groupId).update(GroupDto.GUESTS, FieldValue.arrayUnion(GroupDto.guestToMap(guest))).await()
        guest
    }

    /** Owner only; blocked while [memberOrGuestId] has an open balance in the loaded [expenses] / [settlements]. */
    suspend fun remove(
        groupId: String,
        memberOrGuestId: String,
        userId: String?,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): Result<Unit> = runCatching {
        val group = find(groupId)
        require(userId == group.createdBy) { "Only the owner of ${group.name} can remove people" }
        require(memberOrGuestId in MembershipPolicy.participantIds(group)) { "This person isn't in ${group.name}" }
        MembershipPolicy.requireCanLeave(memberOrGuestId, group, expenses, settlements)
        val guest = group.guests.find { it.id == memberOrGuestId }
        if (guest != null) {
            ref(groupId).update(GroupDto.GUESTS, FieldValue.arrayRemove(GroupDto.guestToMap(guest))).await()
        } else {
            ref(groupId).update(GroupDto.MEMBER_IDS, FieldValue.arrayRemove(memberOrGuestId)).await()
        }
    }

    /** Removes [userId] from the group; blocked for the owner and while they have an open balance. */
    suspend fun leave(groupId: String, userId: String?, expenses: List<Expense>, settlements: List<Settlement>): Result<Unit> = runCatching {
        requireNotNull(userId) { "No user logged in" }
        val group = find(groupId)
        MembershipPolicy.requireCanLeave(userId, group, expenses, settlements)
        ref(groupId).update(GroupDto.MEMBER_IDS, FieldValue.arrayRemove(userId)).await()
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
}
