package com.example.splitwise.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Push devices (docs/FIRESTORE_SCHEMA.md "Push devices"): users/{uid}/devices/{installationId} =
 * { token, platform: "android" | "ios", updatedAt: server time }, owner-only. The relay uses a service account (no rules).
 */
@RunWith(AndroidJUnit4::class)
class DeviceRulesTest {

    private val db get() = Emulators.db

    private fun device(uid: String, id: String = "install-1") = db.collection(USERS).document(uid).collection("devices").document(id)

    private fun doc(token: Any? = "fcm-token", platform: Any? = "android", updatedAt: Any? = FieldValue.serverTimestamp()) =
        mapOf("token" to token, "platform" to platform, "updatedAt" to updatedAt)

    @Test
    fun owner_registersRefreshesAndRemovesTheirDevice() = runBlocking<Unit> {
        val me = newUser()
        device(me.uid).set(doc()).awaitWithin()
        device(me.uid).set(doc(token = "rotated")).awaitWithin()
        assertEquals("rotated", device(me.uid).get().awaitWithin().getString("token"))
        device(me.uid, "install-ios").set(doc(platform = "ios")).awaitWithin()
        assertEquals("ios", device(me.uid, "install-ios").get().awaitWithin().getString("platform"))
        device(me.uid).delete().awaitWithin()
        assertFalse(device(me.uid).get().awaitWithin().exists())
    }

    @Test
    fun badShapes_areDenied() = runBlocking<Unit> {
        val me = newUser()
        assertAllDenied("device writes", mapOf(
            "no token" to { device(me.uid).set(doc() - "token").awaitWithin() },
            "empty token" to { device(me.uid).set(doc(token = "")).awaitWithin() },
            "token not a string" to { device(me.uid).set(doc(token = 42L)).awaitWithin() },
            "huge token" to { device(me.uid).set(doc(token = "x".repeat(4097))).awaitWithin() },
            "unknown platform" to { device(me.uid).set(doc(platform = "web")).awaitWithin() },
            "no platform" to { device(me.uid).set(doc() - "platform").awaitWithin() },
            "client clock" to { device(me.uid).set(doc(updatedAt = com.google.firebase.Timestamp.now())).awaitWithin() },
            "extra field" to { device(me.uid).set(doc() + ("email" to "me@test.dev")).awaitWithin() },
            "id too long" to { device(me.uid, "d".repeat(129)).set(doc()).awaitWithin() },
        ))
    }

    @Test
    fun nobodyElse_readsWritesOrListsSomeonesDevices() = runBlocking<Unit> {
        val owner = newUser()
        device(owner.uid).set(doc()).awaitWithin()
        newUser() // a stranger, now signed in
        assertAllDenied("stranger", mapOf(
            "read the token" to { device(owner.uid).get().awaitWithin() },
            "list devices" to { db.collection(USERS).document(owner.uid).collection("devices").get().awaitWithin() },
            "collection-group query" to { db.collectionGroup("devices").get().awaitWithin() },
            "overwrite the token" to { device(owner.uid).set(doc(token = "hijack")).awaitWithin() },
            "add a device" to { device(owner.uid, "install-2").set(doc(token = "hijack")).awaitWithin() },
            "delete the device" to { device(owner.uid).delete().awaitWithin() },
        ))
        Emulators.auth.signOut()
        expectDenied("signed out") { device(owner.uid).set(doc()).awaitWithin() }
    }
}
