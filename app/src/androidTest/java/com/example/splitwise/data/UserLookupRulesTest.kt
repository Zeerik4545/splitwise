package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Phone lookup (docs/FIRESTORE_SCHEMA.md "Phone lookup"): users/{uid}/private/profile = { phone } is owner-only, and
 * userLookup/{p_<sha256 hex>} = { uid } is claimed in the same batch, read by id only, one account per number.
 * Keys come from the app's [PhoneNumbers.lookupKey], so these also check that the app and the rules hash alike.
 */
@RunWith(AndroidJUnit4::class)
class UserLookupRulesTest {

    private val db get() = Emulators.db

    private fun privateRef(uid: String) = db.collection(USERS).document(uid).collection("private").document("profile")
    private fun lookupRef(phone: String) = db.collection(LOOKUP).document(PhoneNumbers.lookupKey(phone))

    /** A number no earlier run has claimed (the emulator keeps data between runs). */
    private fun newPhone() = "+1" + (2_000_000_000L + Random.nextLong(7_000_000_000L))

    /** The app's batch (UsersSource.setPhone): private doc, [old] lookup deleted, [phone]'s lookup claimed for [uid]. */
    private fun claim(uid: String, phone: String, old: String? = null, lookupUid: String = uid, key: String = PhoneNumbers.lookupKey(phone)): WriteBatch =
        db.batch().set(privateRef(uid), mapOf("phone" to phone)).apply {
            old?.let { delete(lookupRef(it)) }
            set(db.collection(LOOKUP).document(key), mapOf("uid" to lookupUid))
        }

    @Test
    fun owner_claimsTheirNumber_othersFindItByIdOnly() = runBlocking<Unit> {
        val owner = newUser()
        val phone = newPhone()
        claim(owner.uid, phone).commit().awaitWithin()
        assertEquals(phone, privateRef(owner.uid).get().awaitWithin().getString("phone"))

        newUser() // a stranger, now signed in
        assertEquals(owner.uid, lookupRef(phone).get().awaitWithin().getString("uid"))
        assertFalse("an unclaimed number is simply not found", lookupRef(newPhone()).get().awaitWithin().exists())
        assertAllDenied("stranger", mapOf(
            "list every lookup" to { db.collection(LOOKUP).get().awaitWithin() },
            "query lookups by uid" to { db.collection(LOOKUP).whereEqualTo("uid", owner.uid).get().awaitWithin() },
            "read the private phone" to { privateRef(owner.uid).get().awaitWithin() },
            "list private docs" to { db.collection(USERS).document(owner.uid).collection("private").get().awaitWithin() },
            "overwrite the private phone" to { privateRef(owner.uid).set(mapOf("phone" to newPhone())).awaitWithin() },
            "delete the private phone" to { privateRef(owner.uid).delete().awaitWithin() },
            "delete the owner's lookup" to { lookupRef(phone).delete().awaitWithin() },
            "repoint the lookup" to { lookupRef(phone).set(mapOf("uid" to Emulators.auth.currentUser!!.uid)).awaitWithin() },
        ))

        Emulators.auth.signOut()
        expectDenied("signed-out get") { lookupRef(phone).get().awaitWithin() }
    }

    @Test
    fun claim_mustMatchTheCallersOwnPrivatePhone() = runBlocking<Unit> {
        val other = newUser()
        val me = newUser()
        val phone = newPhone()
        assertAllDenied("claims", mapOf(
            "lookup for another number than the private one" to { claim(me.uid, phone, key = PhoneNumbers.lookupKey(newPhone())).commit().awaitWithin() },
            "uppercase hex key" to { claim(me.uid, phone, key = "p_" + PhoneNumbers.lookupKey(phone).removePrefix("p_").uppercase()).commit().awaitWithin() },
            "unhashed key" to { claim(me.uid, phone, key = phone).commit().awaitWithin() },
            "lookup pointing at someone else" to { claim(me.uid, phone, lookupUid = other.uid).commit().awaitWithin() },
            "lookup without the private doc" to { lookupRef(phone).set(mapOf("uid" to me.uid)).awaitWithin() },
            "private doc without the lookup" to { privateRef(me.uid).set(mapOf("phone" to phone)).awaitWithin() },
            "someone else's private doc" to {
                db.batch().set(privateRef(other.uid), mapOf("phone" to phone)).set(lookupRef(phone), mapOf("uid" to other.uid)).commit().awaitWithin()
            },
            "not E.164" to { claim(me.uid, "03001234567").commit().awaitWithin() },
            "extra private field" to {
                db.batch().set(privateRef(me.uid), mapOf("phone" to phone, "name" to "x")).set(lookupRef(phone), mapOf("uid" to me.uid)).commit().awaitWithin()
            },
            "extra lookup field" to {
                db.batch().set(privateRef(me.uid), mapOf("phone" to phone)).set(lookupRef(phone), mapOf("uid" to me.uid, "phone" to phone)).commit().awaitWithin()
            },
            "another private doc id" to {
                db.batch().set(db.collection(USERS).document(me.uid).collection("private").document("other"), mapOf("phone" to phone))
                    .set(lookupRef(phone), mapOf("uid" to me.uid)).commit().awaitWithin()
            },
        ))
        assertFalse(lookupRef(phone).get().awaitWithin().exists())
    }

    @Test
    fun aNumber_belongsToOneAccount_untilItsOwnerLetsGo() = runBlocking<Unit> {
        val first = newUser()
        val phone = newPhone()
        claim(first.uid, phone).commit().awaitWithin()

        val second = newUser()
        expectDenied("taking a claimed number") { claim(second.uid, phone).commit().awaitWithin() }
        assertEquals(first.uid, lookupRef(phone).get().awaitWithin().getString("uid"))

        // The owner moves to another number: one batch frees the old key.
        signIn(first)
        val next = newPhone()
        expectDenied("a second number while keeping the first") { claim(first.uid, next).commit().awaitWithin() }
        claim(first.uid, next, old = phone).commit().awaitWithin()
        assertFalse(lookupRef(phone).get().awaitWithin().exists())

        // Removing it: the private doc can't go while its lookup stays.
        expectDenied("removing the phone but staying findable") { privateRef(first.uid).delete().awaitWithin() }
        db.batch().delete(privateRef(first.uid)).delete(lookupRef(next)).commit().awaitWithin()
        assertNull(privateRef(first.uid).get().awaitWithin().getString("phone"))

        // The freed number can now be claimed by someone else.
        signIn(second)
        claim(second.uid, phone).commit().awaitWithin()
        assertEquals(second.uid, lookupRef(phone).get().awaitWithin().getString("uid"))
    }

    private companion object {
        const val LOOKUP = "userLookup"
    }
}
