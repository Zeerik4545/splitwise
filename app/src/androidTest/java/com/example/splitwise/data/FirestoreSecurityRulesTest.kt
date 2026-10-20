package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cross-cutting rules: unauthenticated access and the users collection.
 * Per-collection v2 matrices live in GroupRulesTest, ExpenseRulesTest and SettlementRulesTest.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreSecurityRulesTest {

    private val db get() = Emulators.db

    @Test
    fun unauthenticatedAccess_isDenied() = runBlocking<Unit> {
        // A separate, never-signed-in Firebase app: the shared instance's write stream carries state from
        // earlier tests' sign-in/sign-out, which made this rejection flaky under load.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == "unauthenticated" }
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, "unauthenticated")
        val anon = FirebaseFirestore.getInstance(app)
        try {
            anon.useEmulator(EMULATOR_HOST, 8080)
        } catch (_: IllegalStateException) {
            // Already configured in this process
        }

        val g = uniqueId(GROUPS)
        val e = uniqueId(EXPENSES)
        val s = uniqueId(SETTLEMENTS)
        expectDenied("anon create group") { anon.collection(GROUPS).document(g).set(v2Group(g, "anon")).awaitWithin() }
        expectDenied("anon create expense") { anon.collection(EXPENSES).document(e).set(v2Expense(e, "anon", "x")).awaitWithin() }
        expectDenied("anon create settlement") {
            anon.collection(SETTLEMENTS).document(s).set(v2Settlement(s, "anon", "x")).awaitWithin()
        }
        for (collection in listOf(GROUPS, EXPENSES, SETTLEMENTS, "users")) {
            expectDenied("anon get $collection") { anon.collection(collection).document("any").get().awaitWithin() }
        }
        expectDenied("anon list expenses") {
            anon.collection(EXPENSES).whereArrayContains("participantIds", "anon").get().awaitWithin()
        }
    }

    @Test
    fun userWritingOwnProfile_isAllowed() = runBlocking<Unit> {
        val me = newUser()
        db.collection("users").document(me.uid).set(
            mapOf(
                "id" to me.uid,
                "name" to "Test User",
                "email" to me.email,
                "avatarColorHex" to 0xFF155EEF,
                "friendIds" to emptyList<String>(),
                "createdAt" to System.currentTimeMillis(),
            )
        ).awaitWithin()

        val read = db.collection("users").document(me.uid).get().awaitWithin()
        assertTrue(read.exists())
        assertEquals("Test User", read.getString("name"))
    }

    @Test
    fun userWritingOtherUserProfile_isDenied() = runBlocking<Unit> {
        newUser()
        val otherUid = uniqueId("foreign_uid")
        expectDenied("write another user's profile without creatorId") {
            db.collection("users").document(otherUid).set(
                mapOf(
                    "id" to otherUid,
                    "name" to "Impostor",
                    "email" to "hacked@test.com",
                    "avatarColorHex" to 0xFF155EEF,
                    "friendIds" to emptyList<String>(),
                )
            ).awaitWithin()
        }
    }

    // ---- M9: users.defaultCurrency ----

    @Test
    fun defaultCurrency_ownUpdateWithSupportedCodeIsAllowed_unsupportedDenied() = runBlocking<Unit> {
        val me = newUser()
        val doc = db.collection(USERS).document(me.uid)
        doc.set(userDoc(me)).awaitWithin()

        doc.update("defaultCurrency", "EUR").awaitWithin()
        assertEquals("EUR", doc.get().awaitWithin().getString("defaultCurrency"))
        expectDenied("unsupported code") { doc.update("defaultCurrency", "XXX").awaitWithin() }
        expectDenied("non-string") { doc.update("defaultCurrency", 5).awaitWithin() }
        assertEquals("EUR", doc.get().awaitWithin().getString("defaultCurrency"))
    }

    @Test
    fun defaultCurrency_someoneElsesIsDenied_andFriendLinkStillWorks() = runBlocking<Unit> {
        val owner = newUser()
        val ownerDoc = db.collection(USERS).document(owner.uid)
        ownerDoc.set(userDoc(owner)).awaitWithin()
        val other = newUser() // signed in as `other` now

        expectDenied("another user's defaultCurrency") { ownerDoc.update("defaultCurrency", "GBP").awaitWithin() }
        // The mutual-add exception is unchanged: add your own uid to their friendIds, nothing else.
        ownerDoc.update("friendIds", FieldValue.arrayUnion(other.uid)).awaitWithin()
        assertTrue((ownerDoc.get().awaitWithin().get("friendIds") as List<*>).contains(other.uid))
    }
}
