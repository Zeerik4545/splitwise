package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M5 expense corrections (docs/FIRESTORE_SCHEMA.md "M5 additions"): versioned edits, soft delete /
 * restore, and the immutable expenses/{id}/revisions/{version} audit trail, always written together.
 */
@RunWith(AndroidJUnit4::class)
class ExpenseRevisionRulesTest {

    private val db get() = Emulators.db

    private fun revisions(ref: DocumentReference) = ref.collection("revisions")

    /** The expense-side fields of a change to [version]. */
    private fun bump(version: Long, by: String, changes: Map<String, Any?> = mapOf("title" to "Dinner (fixed)")) =
        changes + mapOf("version" to version, "updatedBy" to by, "updatedAt" to FieldValue.serverTimestamp())

    private fun revision(
        expenseId: String,
        version: Long,
        by: String,
        kind: String = "EDITED",
        reason: String = if (kind == "EDITED") "Wrong amount" else "",
    ): Map<String, Any?> = mapOf(
        "expenseId" to expenseId,
        "version" to version,
        "kind" to kind,
        "editedBy" to by,
        "editedAt" to FieldValue.serverTimestamp(),
        "reason" to reason,
        "before" to mapOf("title" to "Dinner", "totalMinor" to 5000L, "deleted" to false),
        "schemaVersion" to 2,
    )

    /** One atomic batch: the expense update and/or the revision (doc ID defaults to its version). */
    private suspend fun commit(
        ref: DocumentReference,
        update: Map<String, Any?>?,
        rev: Map<String, Any?>?,
        revId: String = rev?.get("version").toString(),
    ) {
        val batch = db.batch()
        if (update != null) batch.update(ref, update)
        if (rev != null) batch.set(revisions(ref).document(revId), rev)
        batch.commit().awaitWithin()
    }

    private suspend fun newExpense(creator: String, other: String, groupId: String = ""): DocumentReference {
        val id = uniqueId(EXPENSES)
        val ref = db.collection(EXPENSES).document(id)
        ref.set(v2Expense(id, creator, other) + ("groupId" to groupId)).awaitWithin()
        return ref
    }

    @Test
    fun creatorEdit_inTransaction_allowed_andRevisionImmutable() = runBlocking<Unit> {
        val a = newUser()
        val ref = newExpense(a.uid, uniqueId("friend"))

        // The app's flow: read, check version, then in the same transaction update every content
        // field (unchanged ones re-sent, `deleted` not sent) + the revision.
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val version = snap.getLong("version")!!
            val content = listOf(
                "title", "totalMinor", "paidById", "splits", "participantIds", "category", "timestamp", "notes",
                "splitMethod", "splitInputs",
            ).associateWith { snap.get(it) }
            tx.update(ref, bump(version + 1, a.uid, content + mapOf(
                "totalMinor" to 7000L,
                "splitMethod" to "EXACT",
                "splitInputs" to mapOf(a.uid to 3500L),
            )))
            tx.set(revisions(ref).document("${version + 1}"), revision(ref.id, version + 1, a.uid))
        }.awaitWithin()
        assertEquals(2L, ref.get().awaitWithin().getLong("version"))

        // A second edit chains on: 2 -> 3.
        commit(ref, bump(3, a.uid), revision(ref.id, 3, a.uid))

        val rev2 = revisions(ref).document("2")
        assertAllDenied("revision changes", mapOf(
            "update revision" to { rev2.update("reason", "rewritten").awaitWithin() },
            "overwrite revision" to { rev2.set(revision(ref.id, 2, a.uid)).awaitWithin() },
            "delete revision" to { rev2.delete().awaitWithin() },
        ))
    }

    @Test
    fun groupOwner_mayEdit_othersMayNot() = runBlocking<Unit> {
        val outsider = newUser()
        val member = newUser()
        val b = newUser()
        val a = newUser()
        val owner = newUser()
        val g = uniqueId(GROUPS)
        db.collection(GROUPS).document(g).set(v2Group(g, owner.uid, listOf(owner.uid, a.uid, b.uid, member.uid))).awaitWithin()
        signIn(a)
        val ref = newExpense(a.uid, b.uid, groupId = g)

        for (user in listOf(b, member, outsider)) {
            signIn(user)
            expectDenied("edit by ${user.email}") { commit(ref, bump(2, user.uid), revision(ref.id, 2, user.uid)) }
        }

        // The owner isn't a participant but may correct the group's expense.
        signIn(owner)
        // ... even removing the creator from the split (creator-in-participants is create-only).
        commit(ref, bump(2, owner.uid, mapOf(
            "paidById" to b.uid, "splits" to listOf(split(b.uid, 5000L)), "participantIds" to listOf(b.uid),
        )), revision(ref.id, 2, owner.uid))
        assertEquals(owner.uid, ref.get().awaitWithin().getString("updatedBy"))
        expectDenied("owner hard delete") { ref.delete().awaitWithin() }

        // The creator, no longer a participant, still reads (group member) and may correct it.
        signIn(a)
        commit(ref, bump(3, a.uid, mapOf("deleted" to true)), revision(ref.id, 3, a.uid, kind = "DELETED"))

        // A direct (non-group) expense has no owner: only its creator edits it.
        signIn(a)
        val direct = newExpense(a.uid, b.uid)
        signIn(b)
        expectDenied("other participant edits direct expense") {
            commit(direct, bump(2, b.uid), revision(direct.id, 2, b.uid))
        }
    }

    @Test
    fun versionAndLinking_enforced() = runBlocking<Unit> {
        val a = newUser()
        val other = newUser()
        signIn(a)
        val ref = newExpense(a.uid, other.uid)
        val id = ref.id

        assertAllDenied("unlinked or stale writes at version 1", mapOf(
            "same version (1)" to { commit(ref, bump(1, a.uid), revision(id, 1, a.uid)) },
            "skips a version (3)" to { commit(ref, bump(3, a.uid), revision(id, 3, a.uid)) },
            "edit without revision" to { commit(ref, bump(2, a.uid), null) },
            "plain update" to { ref.update("title", "Edited").awaitWithin() },
            "revision without parent update" to { commit(ref, null, revision(id, 2, a.uid)) },
            "forged revision 1 for an untouched expense" to { commit(ref, null, revision(id, 1, a.uid)) },
            "revision at another version than the parent" to {
                commit(ref, bump(2, a.uid), revision(id, 3, a.uid))
            },
            "revision doc id != version" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid), revId = "3") },
            "revision version as string" to {
                commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("version" to "2"))
            },
            "kind DELETED for an edit" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid, kind = "DELETED")) },
            "kind RESTORED for an edit" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid, kind = "RESTORED")) },
            "unknown kind" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid, kind = "UNDONE")) },
            "editedBy someone else" to { commit(ref, bump(2, a.uid), revision(id, 2, other.uid)) },
            "editedAt client time" to {
                commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("editedAt" to Timestamp.now()))
            },
            "empty reason for EDITED" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid, reason = "")) },
            "reason 201 chars" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid, reason = "x".repeat(201))) },
            "before not a map" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("before" to "Dinner")) },
            "revision extra field" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("hacked" to true)) },
            "revision wrong expenseId" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("expenseId" to "x")) },
            "revision schemaVersion 1" to { commit(ref, bump(2, a.uid), revision(id, 2, a.uid) + ("schemaVersion" to 1)) },
            "updatedBy someone else" to {
                commit(ref, bump(2, a.uid) + ("updatedBy" to other.uid), revision(id, 2, a.uid))
            },
            "updatedAt client time" to {
                commit(ref, bump(2, a.uid) + ("updatedAt" to Timestamp.now()), revision(id, 2, a.uid))
            },
            "updatedBy missing" to {
                commit(ref, bump(2, a.uid) + ("updatedBy" to FieldValue.delete()), revision(id, 2, a.uid))
            },
            "invalid content (float total)" to {
                commit(ref, bump(2, a.uid, mapOf("totalMinor" to 10.5)), revision(id, 2, a.uid))
            },
            "invalid splitMethod" to {
                commit(ref, bump(2, a.uid, mapOf("splitMethod" to "RANDOM")), revision(id, 2, a.uid))
            },
            "extra field on expense" to {
                commit(ref, bump(2, a.uid, mapOf("hacked" to true)), revision(id, 2, a.uid))
            },
        ))

        // Immutables, each with an otherwise valid versioned edit.
        assertAllDenied("immutable changes", mapOf(
            "id" to mapOf("id" to "other"),
            "groupId" to mapOf("groupId" to uniqueId(GROUPS)),
            "currency" to mapOf("currency" to "EUR"),
            "createdBy (to another participant)" to mapOf("createdBy" to other.uid),
            "createdAt" to mapOf("createdAt" to Timestamp.now()),
            "schemaVersion" to mapOf("schemaVersion" to 3),
            "remove schemaVersion" to mapOf("schemaVersion" to FieldValue.delete()),
        ).mapValues { (_, change) -> suspend { commit(ref, bump(2, a.uid, change), revision(id, 2, a.uid)) } })

        // Positive control for all of the above, then the old version is stale.
        commit(ref, bump(2, a.uid), revision(id, 2, a.uid))
        assertAllDenied("stale writes at version 2", mapOf(
            "stale: same version again" to { commit(ref, bump(2, a.uid, mapOf("title" to "Again")), revision(id, 2, a.uid)) },
            "skips a version (4)" to { commit(ref, bump(4, a.uid), revision(id, 4, a.uid)) },
        ))
    }

    @Test
    fun softDeleteAndRestore() = runBlocking<Unit> {
        val a = newUser()
        val ref = newExpense(a.uid, uniqueId("friend"))
        val id = ref.id
        fun deleted(v: Long, value: Boolean, extra: Map<String, Any?> = emptyMap()) =
            bump(v, a.uid, mapOf("deleted" to value) + extra)

        assertAllDenied("bad deletes", mapOf(
            "hard delete by creator" to { ref.delete().awaitWithin() },
            "delete with content change" to {
                commit(ref, deleted(2, true, mapOf("title" to "Gone")), revision(id, 2, a.uid, kind = "DELETED"))
            },
            "delete with splitInputs change" to {
                commit(ref, deleted(2, true, mapOf("splitInputs" to mapOf(a.uid to 1L))), revision(id, 2, a.uid, kind = "DELETED"))
            },
            "delete as EDITED" to { commit(ref, deleted(2, true), revision(id, 2, a.uid, kind = "EDITED")) },
            "restore a live expense" to { commit(ref, deleted(2, false), revision(id, 2, a.uid, kind = "RESTORED")) },
            "delete without revision" to { commit(ref, deleted(2, true), null) },
        ))

        commit(ref, deleted(2, true), revision(id, 2, a.uid, kind = "DELETED"))
        assertTrue(ref.get().awaitWithin().getBoolean("deleted")!!)

        assertAllDenied("bad restores", mapOf(
            "edit while deleted" to { commit(ref, bump(3, a.uid), revision(id, 3, a.uid)) },
            "delete twice" to { commit(ref, deleted(3, true), revision(id, 3, a.uid, kind = "DELETED")) },
            "restore with content change" to {
                commit(ref, deleted(3, false, mapOf("totalMinor" to 1L)), revision(id, 3, a.uid, kind = "RESTORED"))
            },
            "restore as EDITED" to { commit(ref, deleted(3, false), revision(id, 3, a.uid, kind = "EDITED")) },
        ))

        commit(ref, deleted(3, false), revision(id, 3, a.uid, kind = "RESTORED"))
        assertEquals(false, ref.get().awaitWithin().getBoolean("deleted"))
        expectDenied("hard delete after restore") { ref.delete().awaitWithin() }
    }

    @Test
    fun revisions_readableLikeTheParent() = runBlocking<Unit> {
        val outsider = newUser()
        val member = newUser()
        val b = newUser()
        val a = newUser()
        val g = uniqueId(GROUPS)
        db.collection(GROUPS).document(g).set(v2Group(g, a.uid, listOf(a.uid, b.uid, member.uid))).awaitWithin()
        val ref = newExpense(a.uid, b.uid, groupId = g)
        commit(ref, bump(2, a.uid), revision(ref.id, 2, a.uid))
        commit(ref, bump(3, a.uid, mapOf("deleted" to true)), revision(ref.id, 3, a.uid, kind = "DELETED"))

        for (reader in listOf(a, b, member)) {
            signIn(reader)
            assertTrue(revisions(ref).document("2").get().awaitWithin().exists())
            assertEquals(listOf("2", "3"), revisions(ref).get().awaitWithin().documents.map { it.id })
            // Soft-deleted expenses stay readable.
            assertTrue(ref.get().awaitWithin().exists())
        }

        signIn(outsider)
        assertAllDenied("outsider revision reads", mapOf(
            "get" to { revisions(ref).document("2").get().awaitWithin() },
            "list" to { revisions(ref).get().awaitWithin() },
        ))
    }

    @Test
    fun preM5Doc_editableAtVersion2() = runBlocking<Unit> {
        val a = newUser()
        // A v2 expense written before M5: no splitMethod / splitInputs / version / deleted.
        suspend fun seeded(): DocumentReference = db.collection(EXPENSES).document(uniqueId(EXPENSES)).also { ref ->
            seedLegacyDoc(EXPENSES, ref.id, mapOf(
                "id" to ref.id, "groupId" to "", "title" to "Dinner", "currency" to "USD", "totalMinor" to 5000L,
                "paidById" to a.uid, "splits" to listOf(split(a.uid, 5000L)), "participantIds" to listOf(a.uid),
                "category" to "OTHER", "timestamp" to System.currentTimeMillis(), "notes" to "",
                "createdBy" to a.uid, "createdAt" to Timestamp.now(), "schemaVersion" to 2L,
            ))
        }
        // The app's edit adds splitMethod/splitInputs but never sends `deleted` (missing = false).
        val edit = mapOf("title" to "Dinner (fixed)", "splitMethod" to "EQUAL", "splitInputs" to emptyMap<String, Long>())

        val ref = seeded()
        assertAllDenied("pre-M5 bad edits", mapOf(
            "version 1" to { commit(ref, bump(1, a.uid, edit), revision(ref.id, 1, a.uid)) },
            "version 3" to { commit(ref, bump(3, a.uid, edit), revision(ref.id, 3, a.uid)) },
            "invalid splitMethod" to {
                commit(ref, bump(2, a.uid, edit + ("splitMethod" to "RANDOM")), revision(ref.id, 2, a.uid))
            },
        ))
        commit(ref, bump(2, a.uid, edit), revision(ref.id, 2, a.uid))
        assertEquals(2L, ref.get().awaitWithin().getLong("version"))

        // Soft delete / restore of a pre-M5 doc only touches deleted + version stamps.
        val other = seeded()
        expectDenied("pre-M5 delete that adds splitMethod") {
            commit(other, bump(2, a.uid, mapOf("deleted" to true, "splitMethod" to "EQUAL")), revision(other.id, 2, a.uid, kind = "DELETED"))
        }
        commit(other, bump(2, a.uid, mapOf("deleted" to true)), revision(other.id, 2, a.uid, kind = "DELETED"))
        commit(other, bump(3, a.uid, mapOf("deleted" to false)), revision(other.id, 3, a.uid, kind = "RESTORED"))
    }
}
