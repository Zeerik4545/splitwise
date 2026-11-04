@file:OptIn(ExperimentalTime::class)

package com.example.splitwise.spike

import com.ionspin.kotlin.bignum.integer.BigInteger
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.EmailAuthProvider
import dev.gitlive.firebase.auth.OAuthProvider
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.ChangeType
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.QuerySnapshot
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.code
import dev.gitlive.firebase.firestore.firestore
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The document's fields as plain Kotlin values, the shape the app's hand-written DTO mappers
 * (app/.../data/firebase/dto) read: String, Long (int64), Double, Boolean, List, Map, [Timestamp], null.
 * GitLive has no untyped read (data<Map<String, Any?>>() can't decode Any), so each platform reads the native map.
 */
expect fun DocumentSnapshot.fieldMap(behavior: ServerTimestampBehavior = ServerTimestampBehavior.NONE): Map<String, Any?>

/** Ports dto/Fields.kt requireInt: a Firestore int64, never a double (even 10.0). */
private fun Map<String, Any?>.requireInt(key: String): Long = when (val v = this[key]) {
    is Long -> v
    is Int -> v.toLong()
    null -> throw IllegalArgumentException("Field '$key' is missing")
    else -> throw IllegalArgumentException("Field '$key' is not an integer (${v::class.simpleName})")
}

/** The typed alternative: works, but GitLive coerces numbers (a stored 10.0 decodes as Long 10), so it can't reject malformed docs. */
@Serializable
private data class TypedSplit(val memberId: String, val amountMinor: Long)

@Serializable
private data class TypedExpense(val title: String, val totalMinor: Long, val fx: Long, val splits: List<TypedSplit>, val splitInputs: Map<String, Long>)

/** Each check mirrors a call the Android data layer makes; [log] gets one PASS/FAIL line per check. */
suspend fun runFirebaseSpike(log: (String) -> Unit) {
    fun check(name: String, ok: Boolean, detail: Any? = "") = log("${if (ok) "PASS" else "FAIL"} $name ${detail ?: ""}")
    suspend fun step(name: String, block: suspend () -> Any?) = try {
        check(name, true, block())
    } catch (e: Throwable) {
        check(name, false, e.toString())
    }

    // Phase 0 also proves these resolve and link on iOS.
    val counter = atomic(0)
    counter.incrementAndGet()
    log("INFO libs bignum=${BigInteger.parseString("123456789012345678901234567890") * BigInteger(2)} atomicfu=${counter.value} " +
        "datetime=${Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year}")

    val auth = Firebase.auth
    val db = Firebase.firestore
    // The iOS simulator shares the Mac's network; spike ports so this never collides with the app's emulators.
    auth.useEmulator(EMULATOR_HOST, 9199)
    db.useEmulator(EMULATOR_HOST, 8180)

    val email = "spike-${Random.nextInt(1_000_000)}@example.com"
    val password = "spike-pass-1"
    step("auth.createUserWithEmailAndPassword") { auth.createUserWithEmailAndPassword(email, password).user?.uid }
    step("auth.signOut+signInWithEmailAndPassword") {
        auth.signOut()
        auth.signInWithEmailAndPassword(email, password).user!!.uid
    }
    step("user.getIdToken(forceRefresh=true)") { auth.currentUser!!.getIdToken(true)!!.take(12) + "…" }
    step("user.reauthenticate(EmailAuthProvider.credential)") { auth.currentUser!!.reauthenticate(EmailAuthProvider.credential(email, password)) }
    // Sign in with Apple: the emulator accepts an unsigned JSON id token for any IdP. GitLive iOS force-unwraps
    // rawNonce when there is no access token, so it must be passed (Apple sign-in always has one).
    step("auth.signInWithCredential(OAuthProvider apple.com)") {
        val idToken = """{"sub":"apple-spike-${Random.nextInt(1_000_000)}","email":"apple-$email","email_verified":true}"""
        val user = auth.signInWithCredential(OAuthProvider.credential("apple.com", idToken = idToken, rawNonce = "spike-nonce")).user!!
        "${user.uid} providers=${user.providerData.map { it.providerId }}"
    }
    step("back to the email user") { auth.signInWithEmailAndPassword(email, password).user!!.uid }
    val uid = auth.currentUser!!.uid

    val expenses = db.collection("spike_expenses")
    val expenseRef = expenses.document
    step("collection.document.id (auto-id)") { expenseRef.id.also { require(it.length == 20) } }

    // ExpenseDto.toMap's shape: int64s, a list of maps, a map of int64s, a server timestamp, a boolean.
    val expenseMap: Map<String, Any?> = mapOf(
        "id" to expenseRef.id, "groupId" to "", "title" to "Dinner — it's on me", "currency" to "PKR",
        "totalMinor" to 1000L, "paidById" to uid,
        "splits" to listOf(mapOf("memberId" to uid, "amountMinor" to 600L), mapOf("memberId" to "u2", "amountMinor" to 400L)),
        "splitInputs" to mapOf(uid to 60L, "u2" to 40L), "participantIds" to listOf(uid, "u2"),
        "createdBy" to uid, "createdAt" to FieldValue.serverTimestamp, "notes" to "", "version" to 1L, "deleted" to false,
        "schemaVersion" to 2L, "fx" to 10.0, "nothing" to null,
    )
    step("set(Map<String, Any?>) ExpenseDto-shaped") { expenseRef.set(expenseMap) }
    step("fieldMap() keeps ExpenseDto types") {
        val m = expenseRef.get().fieldMap()
        val splits = m["splits"] as List<*>
        val split0 = splits[0] as Map<*, *>
        val inputs = m["splitInputs"] as Map<*, *>
        require(m.requireInt("totalMinor") == 1000L)
        require(split0["amountMinor"] is Long) { "amountMinor is ${split0["amountMinor"]?.let { it::class }}" }
        require(inputs[uid] is Long)
        require(m["deleted"] == false) { "deleted is ${m["deleted"]?.let { it::class }}" }
        require(m["fx"] is Double) { "fx is ${m["fx"]?.let { it::class }}" }
        require(runCatching { m.requireInt("fx") }.isFailure) { "requireInt accepted a double" }
        require(m["createdAt"] is Timestamp) { "createdAt is ${m["createdAt"]?.let { it::class }}" }
        require(m["title"] == "Dinner — it's on me")
        require(m.containsKey("nothing") && m["nothing"] == null)
        m.entries.sortedBy { it.key }.joinToString(" ") { (k, v) -> "$k:${v?.let { it::class.simpleName }}" }
    }
    step("typed data<@Serializable>() (alternative)") {
        val typed = expenseRef.get().data<TypedExpense>()
        "fx(10.0) decoded as Long=${typed.fx} -> coerces, so mappers keep fieldMap(); $typed"
    }

    // Transaction: read, then update + set (ExpensesSource.change + a revision doc).
    step("runTransaction get+update+set") {
        db.runTransaction {
            val before = get(expenseRef)
            val version = before.get<Long>("version")
            updateFields(expenseRef) {
                "version" to version + 1
                "updatedBy" to uid
                "updatedAt" to FieldValue.serverTimestamp
            }
            set(expenseRef.collection("revisions").document("${version + 1}"), mapOf("version" to version + 1, "before" to mapOf("title" to before.get<String>("title"))))
        }
        val after = expenseRef.get()
        require(after.get<Long>("version") == 2L)
        require(expenseRef.collection("revisions").document("2").get().exists)
        "version=2, revision 2 exists"
    }

    // Batch: arrayUnion of a map, then arrayRemove of it (GroupsSource.addGuest / remove) + an activity doc.
    val group = db.collection("spike_groups").document
    val guest = mapOf("id" to "g_1", "name" to "Zara")
    step("batch arrayUnion(map) + set") {
        group.set(mapOf("guests" to emptyList<Any>(), "memberIds" to listOf(uid)))
        db.batch()
            .update(group, mapOf("guests" to FieldValue.arrayUnion(guest), "memberIds" to FieldValue.arrayUnion("u2")))
            .set(group.collection("activity").document, mapOf("type" to "GUEST_ADDED", "createdAt" to FieldValue.serverTimestamp))
            .commit()
        val m = group.get().fieldMap()
        require(m["guests"] == listOf(guest)) { "guests=${m["guests"]}" }
        require(m["memberIds"] == listOf(uid, "u2"))
        m["guests"]
    }
    step("batch arrayRemove(map)") {
        db.batch().update(group, mapOf("guests" to FieldValue.arrayRemove(guest), "memberIds" to FieldValue.arrayRemove("u2"))).commit()
        val m = group.get().fieldMap()
        require(m["guests"] == emptyList<Any>() && m["memberIds"] == listOf(uid)) { "$m" }
        m
    }

    step("get(Source.SERVER)") { "exists=${expenseRef.get(Source.SERVER).exists} fromCache=${expenseRef.get(Source.SERVER).metadata.isFromCache}" }

    // Snapshot listener with metadata changes (LedgerListeners.listen): local write -> pending, then a metadata-only confirm.
    step("snapshots(includeMetadataChanges=true)") {
        coroutineScope {
            val live = db.collection("spike_live_$uid")
            val snaps = mutableListOf<QuerySnapshot>()
            withTimeout(10_000) {
                live.snapshots(includeMetadataChanges = true).first { s ->
                    snaps += s
                    if (snaps.size == 1) launch { live.document("a").set(mapOf("n" to 1L)) }
                    s.documents.isNotEmpty() && !s.metadata.hasPendingWrites
                }
            }
            val lines = snaps.map { s ->
                "[changes=${s.documentChanges.map { "${it.type}:${it.document.id}" }} pending=${s.documents.map { it.metadata.hasPendingWrites }} " +
                    "fromCache=${s.metadata.isFromCache}]"
            }
            require(snaps.any { s -> s.documentChanges.any { it.type == ChangeType.ADDED } && s.documents.single().metadata.hasPendingWrites }) { lines }
            require(snaps.last().documentChanges.isEmpty()) { "confirmation was not metadata-only: $lines" }
            lines.joinToString(" ")
        }
    }

    // Offline: a pending write, its estimated server timestamp, UNAVAILABLE from the server, then waitForPendingWrites.
    val offline = db.collection("spike_offline").document
    step("offline write + ServerTimestampBehavior.ESTIMATE + UNAVAILABLE + waitForPendingWrites") {
        coroutineScope { offlineChecks(db, offline, log) }
    }

    step("error code PERMISSION_DENIED (write)") {
        val e = runCatching { db.document("spike_denied/x").set(mapOf("a" to 1L)) }.exceptionOrNull()
        require(e is FirebaseFirestoreException && e.code == FirestoreExceptionCode.PERMISSION_DENIED) { "$e" }
        e.code
    }
    step("error code PERMISSION_DENIED (listener)") {
        // The empty cache snapshot comes first; the denial then ends the flow, as LedgerListeners' error callback.
        val e = runCatching { withTimeout(10_000) { db.collection("spike_denied").snapshots().collect {} } }.exceptionOrNull()
        require(e is FirebaseFirestoreException && e.code == FirestoreExceptionCode.PERMISSION_DENIED) { "$e" }
        e.code
    }
    log("DONE")
}

private suspend fun CoroutineScope.offlineChecks(
    db: FirebaseFirestore,
    ref: DocumentReference,
    log: (String) -> Unit,
): String {
    db.disableNetwork()
    // GitLive's set() suspends until the server acknowledges, so the offline write runs on its own.
    val write = launch { ref.set(mapOf("createdAt" to FieldValue.serverTimestamp, "n" to 1L)) }
    delay(300)
    val cached = ref.get(Source.CACHE)
    val none = cached.fieldMap()["createdAt"]
    val estimate = cached.fieldMap(ServerTimestampBehavior.ESTIMATE)["createdAt"]
    require(cached.metadata.hasPendingWrites) { "cache copy not pending" }
    require(none == null && estimate is Timestamp) { "NONE=$none ESTIMATE=$estimate" }
    log("INFO pending: NONE=$none ESTIMATE=$estimate")
    val unavailable = runCatching { ref.get(Source.SERVER) }.exceptionOrNull()
    require(unavailable is FirebaseFirestoreException && unavailable.code == FirestoreExceptionCode.UNAVAILABLE) { "offline get(SERVER) -> $unavailable" }
    db.enableNetwork()
    withTimeout(10_000) { db.waitForPendingWrites() }
    write.join()
    val server = ref.get(Source.SERVER)
    require(server.exists && server.fieldMap()["createdAt"] is Timestamp)
    return "pending ok, ESTIMATE=$estimate, offline get(SERVER)=${unavailable.code}, flushed"
}

/** iOS simulator: the Mac's localhost. (Android would need 10.0.2.2; the spike only runs on iOS.) */
private const val EMULATOR_HOST = "localhost"
