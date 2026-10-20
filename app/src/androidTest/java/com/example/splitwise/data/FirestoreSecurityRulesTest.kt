package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FirestoreSecurityRulesTest {

    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        try {
            auth.useEmulator("10.0.2.2", 9099)
            firestore.useEmulator("10.0.2.2", 8080)
        } catch (_: Exception) {
            // Emulators already configured in process
        }
    }

    @Test
    fun unauthenticatedAccess_isDenied() = runBlocking {
        // A separate, never-signed-in Firebase app: the shared instance's write stream carries state from
        // earlier tests' sign-in/sign-out, which made this rejection flaky under load.
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == "unauthenticated" }
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, "unauthenticated")
        val anonFirestore = FirebaseFirestore.getInstance(app)
        try {
            anonFirestore.useEmulator("10.0.2.2", 8080)
        } catch (_: IllegalStateException) {
            // Already configured in this process
        }

        // Timeout so a wedged emulator fails this test instead of hanging the whole run.
        try {
            anonFirestore.collection("groups").document("unauth_group").set(
                mapOf(
                    "id" to "unauth_group",
                    "name" to "Hacker Group",
                    "category" to "OTHER",
                    "memberIds" to listOf("anon"),
                    "createdAt" to System.currentTimeMillis()
                )
            ).awaitWithin()
            fail("Expected PERMISSION_DENIED for unauthenticated write")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun userWritingOwnProfile_isAllowed() = runBlocking {
        val uniqueEmail = "user_${UUID.randomUUID().toString().take(6)}@test.com"
        val authResult = auth.createUserWithEmailAndPassword(uniqueEmail, "pass123456").await()
        val uid = authResult.user!!.uid

        val userDoc = mapOf(
            "id" to uid,
            "name" to "Test User",
            "email" to uniqueEmail,
            "avatarColorHex" to 0xFF155EEF,
            "friendIds" to emptyList<String>(),
            "createdAt" to System.currentTimeMillis()
        )

        firestore.collection("users").document(uid).set(userDoc).await()

        val readDoc = firestore.collection("users").document(uid).get().await()
        assertTrue(readDoc.exists())
        assertEquals("Test User", readDoc.getString("name"))
    }

    @Test
    fun userWritingOtherUserProfile_isDenied() = runBlocking {
        val emailA = "user_a_${UUID.randomUUID().toString().take(6)}@test.com"
        val authResult = auth.createUserWithEmailAndPassword(emailA, "pass123456").await()
        val uidA = authResult.user!!.uid

        val targetOtherUid = "foreign_uid_" + UUID.randomUUID().toString().take(6)
        val maliciousDoc = mapOf(
            "id" to targetOtherUid,
            "name" to "Impostor",
            "email" to "hacked@test.com",
            "avatarColorHex" to 0xFF155EEF,
            "friendIds" to emptyList<String>()
        )

        try {
            firestore.collection("users").document(targetOtherUid).set(maliciousDoc).await()
            fail("Expected PERMISSION_DENIED when User A writes to User B's profile without creatorId")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun groupAccess_restrictedToMembers() = runBlocking {
        // Sign up User A
        val emailA = "user_a_${UUID.randomUUID().toString().take(6)}@test.com"
        val authA = auth.createUserWithEmailAndPassword(emailA, "pass123456").await()
        val uidA = authA.user!!.uid

        // Sign up User B
        val emailB = "user_b_${UUID.randomUUID().toString().take(6)}@test.com"
        val authB = auth.createUserWithEmailAndPassword(emailB, "pass123456").await()
        val uidB = authB.user!!.uid

        // Sign in as User A and create a group containing A and B
        auth.signInWithEmailAndPassword(emailA, "pass123456").await()
        val groupId = "group_" + UUID.randomUUID().toString().take(8)
        val groupData = mapOf(
            "id" to groupId,
            "name" to "Ski Trip",
            "category" to "TRIP",
            "memberIds" to listOf(uidA, uidB),
            "createdAt" to System.currentTimeMillis()
        )
        firestore.collection("groups").document(groupId).set(groupData).await()

        // User A reads group -> Success
        val readA = firestore.collection("groups").document(groupId).get().await()
        assertTrue(readA.exists())

        // Sign up User C (outsider)
        val emailC = "user_c_${UUID.randomUUID().toString().take(6)}@test.com"
        auth.createUserWithEmailAndPassword(emailC, "pass123456").await()

        // User C attempts to read group -> Fails with PERMISSION_DENIED
        try {
            firestore.collection("groups").document(groupId).get().await()
            fail("Expected PERMISSION_DENIED for outsider reading group")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // User C attempts to update group -> Fails with PERMISSION_DENIED
        try {
            firestore.collection("groups").document(groupId).update("name", "Hacked Trip").await()
            fail("Expected PERMISSION_DENIED for outsider updating group")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun expenseAccess_restrictedToParticipants() = runBlocking {
        // Sign up User A
        val emailA = "user_a_${UUID.randomUUID().toString().take(6)}@test.com"
        val authA = auth.createUserWithEmailAndPassword(emailA, "pass123456").await()
        val uidA = authA.user!!.uid

        // Sign up User B
        val emailB = "user_b_${UUID.randomUUID().toString().take(6)}@test.com"
        val authB = auth.createUserWithEmailAndPassword(emailB, "pass123456").await()
        val uidB = authB.user!!.uid

        // Sign in as User A and create expense between A and B
        auth.signInWithEmailAndPassword(emailA, "pass123456").await()
        val expenseId = "exp_" + UUID.randomUUID().toString().take(8)
        val expenseData = mapOf(
            "id" to expenseId,
            "groupId" to "",
            "title" to "Dinner",
            "totalAmount" to 50.0,
            "paidById" to uidA,
            "splits" to listOf(
                mapOf("memberId" to uidA, "amount" to 25.0),
                mapOf("memberId" to uidB, "amount" to 25.0)
            ),
            "participantIds" to listOf(uidA, uidB),
            "category" to "FOOD_AND_DRINKS",
            "timestamp" to System.currentTimeMillis(),
            "notes" to "Good food"
        )
        firestore.collection("expenses").document(expenseId).set(expenseData).await()

        // User A reads -> Success
        val readA = firestore.collection("expenses").document(expenseId).get().await()
        assertTrue(readA.exists())

        // User A lists with the app's realtime query (whereArrayContains) -> Success, includes the expense
        val listA = firestore.collection("expenses").whereArrayContains("participantIds", uidA).get().await()
        assertTrue(listA.documents.any { it.id == expenseId })

        // Sign up User C (outsider)
        val emailC = "user_c_${UUID.randomUUID().toString().take(6)}@test.com"
        auth.createUserWithEmailAndPassword(emailC, "pass123456").await()

        // User C reads -> Fails with PERMISSION_DENIED
        try {
            firestore.collection("expenses").document(expenseId).get().await()
            fail("Expected PERMISSION_DENIED for outsider reading expense")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // User C lists with their own scoped query -> allowed, but never sees A's expense
        val uidC = auth.currentUser!!.uid
        val listC = firestore.collection("expenses").whereArrayContains("participantIds", uidC).get().await()
        assertTrue(listC.documents.none { it.id == expenseId })

        // User C lists the whole collection -> Fails with PERMISSION_DENIED
        try {
            firestore.collection("expenses").get().await()
            fail("Expected PERMISSION_DENIED for unscoped expense list")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // User C deletes -> Fails with PERMISSION_DENIED
        try {
            firestore.collection("expenses").document(expenseId).delete().await()
            fail("Expected PERMISSION_DENIED for outsider deleting expense")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    private suspend fun <T> Task<T>.awaitWithin(ms: Long = 15_000): T = withTimeout(ms) { await() }
}
