package com.example.splitwise.data

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Shared helpers for the Firestore rules tests (schema v2, docs/FIRESTORE_SCHEMA.md).
 * Talks to the Auth/Firestore emulators with the raw SDK and plain maps, never app models.
 */
internal const val EMULATOR_HOST = "10.0.2.2"
internal const val GROUPS = "groups"
internal const val EXPENSES = "expenses"
internal const val SETTLEMENTS = "settlements"
internal const val INVITATIONS = "invitations"
internal const val USERS = "users"
private const val PASSWORD = "pass123456"

internal data class TestUser(val email: String, val uid: String)

internal object Emulators {
    val auth: FirebaseAuth by lazy {
        // useEmulator throws once the instance is in use: another test class already configured it.
        FirebaseAuth.getInstance().also { runCatching { it.useEmulator(EMULATOR_HOST, 9099) } }
    }
    val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().also { runCatching { it.useEmulator(EMULATOR_HOST, 8080) } }
    }
}

/** Every await is bounded so a wedged emulator fails the test instead of hanging the run. */
internal suspend fun <T> Task<T>.awaitWithin(ms: Long = 15_000): T = withTimeout(ms) { await() }

internal fun uniqueId(prefix: String) = "${prefix}_${UUID.randomUUID()}"

/** Creates a fresh auth user; the SDK leaves it signed in. */
internal suspend fun newUser(): TestUser {
    val email = "rules_${UUID.randomUUID().toString().take(12)}@test.com"
    val uid = Emulators.auth.createUserWithEmailAndPassword(email, PASSWORD).awaitWithin().user!!.uid
    return TestUser(email, uid)
}

internal suspend fun signIn(user: TestUser) {
    Emulators.auth.signInWithEmailAndPassword(user.email, PASSWORD).awaitWithin()
}

/**
 * Marks [user] email-verified through the Auth emulator's admin REST API ("owner" token,
 * emulator-only), then, if they are signed in, force-refreshes the ID token so Firestore sees
 * `email_verified == true` (the app must do the same after a real verification).
 */
internal suspend fun verifyEmail(user: TestUser) {
    withContext(Dispatchers.IO) {
        val url = URL("http://$EMULATOR_HOST:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=any")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer owner")
            conn.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("localId", user.uid).put("emailVerified", true)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            assertEquals("verifying ${user.email}", 200, conn.responseCode)
        } finally {
            conn.disconnect()
        }
    }
    Emulators.auth.currentUser?.takeIf { it.uid == user.uid }?.getIdToken(true)?.awaitWithin()
}

/** A fresh, signed-in user whose token carries email_verified == true. */
internal suspend fun newVerifiedUser(): TestUser = newUser().also { verifyEmail(it) }

internal suspend fun expectDenied(label: String, block: suspend () -> Unit) {
    try {
        block()
    } catch (e: FirebaseFirestoreException) {
        assertEquals(label, FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        return
    }
    fail("$label: expected PERMISSION_DENIED but it was allowed")
}

/** Each case builds a doc for a fresh ID; every one of them must be rejected as a create. */
internal suspend fun assertCreatesDenied(
    collection: String,
    cases: Map<String, (String) -> Map<String, Any?>>,
) {
    val wronglyAllowed = mutableListOf<String>()
    for ((label, build) in cases) {
        val id = uniqueId(collection)
        try {
            Emulators.db.collection(collection).document(id).set(build(id)).awaitWithin()
            wronglyAllowed += label
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) wronglyAllowed += "$label (${e.code})"
        }
    }
    assertTrue("$collection creates that should be denied: $wronglyAllowed", wronglyAllowed.isEmpty())
}

/** Each case is any write/read; every one must be rejected with PERMISSION_DENIED. */
internal suspend fun assertAllDenied(what: String, cases: Map<String, suspend () -> Unit>) {
    val wronglyAllowed = mutableListOf<String>()
    for ((label, op) in cases) {
        try {
            op()
            wronglyAllowed += label
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) wronglyAllowed += "$label (${e.code})"
        }
    }
    assertTrue("$what that should be denied: $wronglyAllowed", wronglyAllowed.isEmpty())
}

/** Each case is a partial update() on an existing doc; every one must be rejected. */
internal suspend fun assertUpdatesDenied(ref: DocumentReference, cases: Map<String, Map<String, Any?>>) {
    val wronglyAllowed = mutableListOf<String>()
    for ((label, changes) in cases) {
        try {
            ref.update(changes).awaitWithin()
            wronglyAllowed += label
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) wronglyAllowed += "$label (${e.code})"
        }
    }
    assertTrue("${ref.path} updates that should be denied: $wronglyAllowed", wronglyAllowed.isEmpty())
}

// ---------------------------------------------------------------------------------------------
// Valid v2 documents (what the phase-2 app must write). createdAt is always the server timestamp.
// ---------------------------------------------------------------------------------------------

internal fun v2Group(id: String, creator: String, members: List<String> = listOf(creator)): Map<String, Any?> = mapOf(
    "id" to id,
    "name" to "Ski Trip",
    "category" to "TRIP",
    "currency" to "USD",
    "memberIds" to members,
    "createdBy" to creator,
    "createdAt" to FieldValue.serverTimestamp(),
    "schemaVersion" to 2,
)

internal fun guest(name: String = "Sam", id: String = uniqueId("guest")) = mapOf("id" to id, "name" to name)

internal fun groupInviteId(groupId: String, email: String) = "${groupId}__$email"
internal fun friendInviteId(inviterUid: String, email: String) = "friend__${inviterUid}__$email"

/** A PENDING invitation as the inviter creates it; [groupId] "" makes it a friend invite. */
internal fun v2Invitation(email: String, invitedBy: String, groupId: String = ""): Map<String, Any?> = mapOf(
    "id" to if (groupId.isEmpty()) friendInviteId(invitedBy, email) else groupInviteId(groupId, email),
    "email" to email,
    "groupId" to groupId,
    "groupName" to if (groupId.isEmpty()) "" else "Ski Trip",
    "invitedBy" to invitedBy,
    "inviterName" to "Alice",
    "status" to "PENDING",
    "createdAt" to FieldValue.serverTimestamp(),
    "schemaVersion" to 2,
)

internal fun userDoc(user: TestUser, friendIds: List<String> = emptyList()): Map<String, Any?> = mapOf(
    "id" to user.uid,
    "name" to "Test User",
    "email" to user.email,
    "avatarColorHex" to 0xFF155EEF,
    "friendIds" to friendIds,
    "createdAt" to System.currentTimeMillis(),
)

internal fun split(memberId: String, amountMinor: Any?) = mapOf("memberId" to memberId, "amountMinor" to amountMinor)

internal fun v2Expense(id: String, creator: String, other: String): Map<String, Any?> = mapOf(
    "id" to id,
    "groupId" to "",
    "title" to "Dinner",
    "currency" to "USD",
    "totalMinor" to 5000L,
    "paidById" to creator,
    "splits" to listOf(split(creator, 2500L), split(other, 2500L)),
    "participantIds" to listOf(creator, other),
    "category" to "FOOD_AND_DRINKS",
    "timestamp" to System.currentTimeMillis(),
    "notes" to "",
    "splitMethod" to "EQUAL",
    "splitInputs" to emptyMap<String, Long>(),
    "version" to 1L,
    "deleted" to false,
    "createdBy" to creator,
    "createdAt" to FieldValue.serverTimestamp(),
    "schemaVersion" to 2,
)

internal fun v2Settlement(id: String, from: String, to: String, creator: String = from): Map<String, Any?> = mapOf(
    "id" to id,
    "groupId" to "",
    "currency" to "USD",
    "amountMinor" to 2500L,
    "fromMemberId" to from,
    "toMemberId" to to,
    "participantIds" to listOf(from, to),
    "timestamp" to System.currentTimeMillis(),
    "createdBy" to creator,
    "createdAt" to FieldValue.serverTimestamp(),
    "schemaVersion" to 2,
    "note" to "", // M6: required on create
)

/** M6: the linked reversal of [original] (a [v2Settlement] map): id reversal__{id}, parties swapped. */
internal fun v2Reversal(original: Map<String, Any?>, creator: String, reason: String = "Paid by mistake"): Map<String, Any?> {
    val id = "reversal__${original["id"]}"
    return original + mapOf(
        "id" to id,
        "fromMemberId" to original["toMemberId"],
        "toMemberId" to original["fromMemberId"],
        "createdBy" to creator,
        "createdAt" to FieldValue.serverTimestamp(),
        "reversalOf" to original["id"],
        "reason" to reason,
    )
}

// ---------------------------------------------------------------------------------------------
// Legacy seeding (v1 docs, pre-M5 v2 docs). Rules forbid creating them, so seed through the emulator REST API with
// the "owner" token, which bypasses rules (emulator-only).
// ---------------------------------------------------------------------------------------------

internal suspend fun seedLegacyDoc(collection: String, id: String, fields: Map<String, Any>) = withContext(Dispatchers.IO) {
    val projectId = FirebaseApp.getInstance().options.projectId
    val url = URL("http://$EMULATOR_HOST:8080/v1/projects/$projectId/databases/(default)/documents/$collection?documentId=$id")
    val body = JSONObject().put("fields", JSONObject().apply { fields.forEach { (k, v) -> put(k, restValue(v)) } })
    val conn = url.openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer owner")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        assertEquals("seeding $collection/$id", 200, conn.responseCode)
    } finally {
        conn.disconnect()
    }
}

private val rfc3339 = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

private fun restValue(v: Any): JSONObject = when (v) {
    is String -> JSONObject().put("stringValue", v)
    is Double -> JSONObject().put("doubleValue", v)
    is Long -> JSONObject().put("integerValue", v.toString())
    is Int -> JSONObject().put("integerValue", v.toString())
    is Boolean -> JSONObject().put("booleanValue", v)
    is Timestamp -> JSONObject().put("timestampValue", rfc3339.format(v.toDate()))
    is Map<*, *> -> JSONObject().put(
        "mapValue",
        JSONObject().put("fields", JSONObject().apply { v.forEach { (k, x) -> put(k as String, restValue(x!!)) } }),
    )
    is List<*> -> JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(v.map { restValue(it!!) })))
    else -> error("unsupported seed value $v")
}
