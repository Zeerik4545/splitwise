package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.ExpenseDto
import com.example.splitwise.data.firebase.dto.ExpenseRevisionDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.data.prepareExpense
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.domain.ledger.MembershipPolicy
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Query
import dev.gitlive.firebase.firestore.Transaction
import dev.gitlive.firebase.firestore.code
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock

/**
 * Expenses the signed-in user participates in, plus every expense of each group they belong to
 * (group ledger visibility), merged by id, newest first, soft-deleted ones hidden. Also expense
 * writes: create, versioned edit, soft delete / restore (docs/FIRESTORE_SCHEMA.md "M5 additions").
 */
internal class ExpensesSource(private val firestore: FirebaseFirestore, private val writes: PendingWrites) {

    private val results = MergedResults(Expense::id, compareByDescending { it.timestamp }, keep = { !it.deleted })
    val expenses: StateFlow<List<Expense>> = results.items
    /** M7: soft-deleted expenses the listeners delivered (newest first), for Activity history. */
    val deletedExpenses: StateFlow<List<Expense>> = results.rejected

    private val collection get() = firestore.collection(ExpenseDto.COLLECTION)

    fun liveQueries(userId: String, groupIds: Collection<String>): List<LiveQuery> =
        listOf(live(ExpenseDto.COLLECTION, collection.where { ExpenseDto.PARTICIPANT_IDS contains userId })) +
            groupIds.map { live("${ExpenseDto.COLLECTION}/group/$it", collection.where { ExpenseDto.GROUP_ID equalTo it }, dropOnDenied = true) }

    private fun live(key: String, query: Query, dropOnDenied: Boolean = false) =
        LiveQuery(key, query, dropOnDenied, onRemoved = { results.remove(key) }) { snapshot ->
            results.put(key, snapshot.documents.mapNotNull(ExpenseDto::fromSnapshot))
        }

    fun clear() = results.clear()

    /**
     * Validates and stamps [expense] for [creatorId] (a group expense may only involve the group's
     * members and guests; [findGroup] resolves the group), then creates it idempotently.
     */
    suspend fun add(expense: Expense, creatorId: String?, findGroup: suspend (String) -> Group): Result<Expense> = runCatching {
        val stamped = prepareExpense(expense, creatorId)
        stamped.groupId?.let { MembershipPolicy.requireGroupParticipants(stamped, findGroup(it)) }
        collection.document(stamped.id).createOnce(ExpenseDto.toMap(stamped), writes, QueuedWrite.expense(stamped))
        stamped
    }

    /**
     * Applies [updated] if the stored version is still [expectedVersion], else fails with
     * [ExpenseConflictException] carrying the stored expense. Writes the EDITED revision in the same transaction.
     */
    suspend fun update(
        updated: Expense, expectedVersion: Int, reason: String, userId: String?, findGroup: suspend (String) -> Group
    ): Result<Expense> = change(updated.id, userId, findGroup) { tx, ref, before, group, uid ->
        if (before.version != expectedVersion) throw ExpenseConflictException(before)
        val cleanReason = reason.trim()
        val after = updated.copy(
            title = updated.title.trim(),
            createdBy = before.createdBy,
            version = before.version + 1,
            deleted = false,
            updatedBy = uid,
            updatedAt = Clock.System.now().toEpochMilliseconds() // the listener delivers the server time
        )
        ExpensePolicy.requireValidEdit(before, after, group, uid, cleanReason)
        tx.update(ref, ExpenseDto.editMap(after, uid))
        tx.set(revisionRef(ref, after.version), ExpenseRevisionDto.toMap(before, after.version, RevisionKind.EDITED, uid, cleanReason))
        after
    }

    /** Soft delete; already deleted is a no-op. */
    suspend fun delete(expenseId: String, userId: String?, findGroup: suspend (String) -> Group): Result<Unit> =
        setDeleted(expenseId, true, userId, findGroup)

    /** Undoes [delete]; not deleted is a no-op. */
    suspend fun restore(expenseId: String, userId: String?, findGroup: suspend (String) -> Group): Result<Unit> =
        setDeleted(expenseId, false, userId, findGroup)

    private suspend fun setDeleted(expenseId: String, deleted: Boolean, userId: String?, findGroup: suspend (String) -> Group) =
        change(expenseId, userId, findGroup) { tx, ref, current, group, uid ->
            if (current.deleted == deleted) return@change
            require(ExpensePolicy.canModify(current, group, uid)) {
                "Only the person who added this expense or the group owner can ${if (deleted) "delete" else "restore"} it"
            }
            val newVersion = current.version + 1
            tx.update(ref, ExpenseDto.deletedMap(deleted, newVersion, uid))
            val kind = if (deleted) RevisionKind.DELETED else RevisionKind.RESTORED
            tx.set(revisionRef(ref, newVersion), ExpenseRevisionDto.toMap(current, newVersion, kind, uid, ""))
        }

    /** One-shot read of the expense's revisions, newest first. */
    suspend fun revisions(expenseId: String): Result<List<ExpenseRevision>> = runCatching {
        val ref = collection.document(expenseId)
        val parent = read(ref)
        ref.collection(ExpenseRevisionDto.COLLECTION).orderBy(ExpenseRevisionDto.VERSION, Direction.DESCENDING)
            .get().documents.mapNotNull { ExpenseRevisionDto.fromSnapshot(it, parent) }
    }.readable(denied = "You can't see this expense's history")

    /**
     * Runs [block] in a transaction on the freshly read expense. [block] checks before it writes; its
     * exceptions (policy, conflict) leave the transaction as a value, so they reach the caller unwrapped.
     */
    private suspend fun <T> change(
        expenseId: String,
        userId: String?,
        findGroup: suspend (String) -> Group,
        block: (Transaction, DocumentReference, Expense, Group?, String) -> T
    ): Result<T> = runCatching {
        val uid = requireNotNull(userId) { "No user logged in" }
        val ref = collection.document(expenseId)
        // groupId never changes, so the group is resolved up front (outside the transaction, which may run more than once).
        val groupId = (expenses.value.find { it.id == expenseId } ?: read(ref)).groupId
        val group = groupId?.let { findGroup(it) }
        firestore.runTransaction {
            val snapshot = get(ref)
            runCatching { block(this, ref, ExpenseDto.fromSnapshot(snapshot) ?: throw unavailable(), group, uid) }
        }.getOrThrow()
    }.readable(denied = "You can't change this expense")

    /** Reads the expense directly: the listeners hide deleted ones. */
    private suspend fun read(ref: DocumentReference): Expense = ExpenseDto.fromSnapshot(ref.get()) ?: throw unavailable()

    private fun unavailable() = IllegalArgumentException("This expense isn't available")

    private fun revisionRef(expense: DocumentReference, version: Int) =
        expense.collection(ExpenseRevisionDto.COLLECTION).document(version.toString())
}

/** Readable messages for permission and connectivity failures; anything else (e.g. a conflict) passes through. */
private fun <T> Result<T>.readable(denied: String): Result<T> = recoverCatching { e ->
    throw when ((e as? FirebaseFirestoreException)?.code) {
        FirestoreExceptionCode.PERMISSION_DENIED -> Exception(denied, e)
        FirestoreExceptionCode.UNAVAILABLE -> Exception(OFFLINE_MESSAGE, e)
        else -> e
    }
}
