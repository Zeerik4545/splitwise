@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.splitwise.data.auth

import com.example.splitwise.IosBridges
import cocoapods.FirebaseAuth.FIROAuthCredential
import com.example.splitwise.data.sha256Hex
import dev.gitlive.firebase.auth.AuthCredential
import dev.gitlive.firebase.auth.ios
import kotlinx.coroutines.test.runTest
import platform.AuthenticationServices.ASAuthorizationErrorCanceled
import platform.AuthenticationServices.ASAuthorizationErrorDomain
import platform.AuthenticationServices.ASAuthorizationErrorFailed
import platform.AuthenticationServices.ASAuthorizationErrorUnknown
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorDomain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sign in with Apple's Kotlin half on iOS: the nonce, the sheet's answer, and the credential it becomes. */
class AppleSignInIosTest {

    private class FakeBridges(
        override val appleSignInAvailable: Boolean = true,
        val reply: (String) -> Array<Any?> = { arrayOf("id-token", "auth-code", "Ada Lovelace", null) },
    ) : IosBridges {
        val hashedNonces = mutableListOf<String>()
        override fun nationalToE164(number: String, countryIso: String): String? = null
        override fun formatPhone(phone: String, countryIso: String): String? = null
        override fun signInWithGoogle(onResult: (GoogleTokenResult) -> Unit) = onResult(GoogleTokenResult.NotConfigured)
        override fun signInWithApple(hashedNonce: String, onResult: (String?, String?, String?, NSError?) -> Unit) {
            hashedNonces += hashedNonce
            val r = reply(hashedNonce)
            onResult(r[0] as String?, r[1] as String?, r[2] as String?, r[3] as NSError?)
        }
    }

    private fun error(domain: String?, code: Long) = AppleReply(null, null, null, domain, code).failure()

    @Test
    fun nonce_is64RandomHexChars_andApple_getsItsSha256() = runTest {
        val a = newNonce()
        val b = newNonce()
        assertTrue(Regex("^[0-9a-f]{64}$").matches(a), a)
        assertNotEquals(a, b)

        val bridges = FakeBridges()
        IosAppleSignIn(bridges).authorize {}
        IosAppleSignIn(bridges).authorize {}
        val (first, second) = bridges.hashedNonces
        assertTrue(Regex("^[0-9a-f]{64}$").matches(first), first)
        assertNotEquals(first, second) // a fresh nonce each time
        // sha256Hex is what the bridge gets: the known vector of "abc".
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
    }

    @Test
    fun reply_mapsAppleErrors() {
        assertEquals(AppleSignInResult.Cancelled, error(ASAuthorizationErrorDomain, ASAuthorizationErrorCanceled))
        assertEquals(AppleSignInResult.NotConfigured, error(ASAuthorizationErrorDomain, ASAuthorizationErrorUnknown))
        assertIs<AppleSignInResult.Error>(error(ASAuthorizationErrorDomain, ASAuthorizationErrorFailed))
        assertIs<AppleSignInResult.Error>(error(NSURLErrorDomain, ASAuthorizationErrorCanceled))
        assertIs<AppleSignInResult.Error>(AppleReply(null, "code", null, null, 0).failure()) // no token, no error
        assertNull(AppleReply("token", null, null, null, 0).failure())
    }

    @Test
    fun success_becomesAnAppleCredential_withTheNameAndCode() = runTest {
        var credential: AuthCredential? = null
        val result = IosAppleSignIn(FakeBridges()).authorize { credential = it }

        assertEquals(AppleSignInResult.Success(fullName = "Ada Lovelace", revocationToken = "auth-code"), result)
        assertEquals("apple.com", credential!!.providerId)
        assertEquals("id-token", (credential!!.ios as FIROAuthCredential).IDToken())
    }

    @Test
    fun laterSignIns_haveNoName_andBlankNamesAreDropped() = runTest {
        val bridges = FakeBridges(reply = { arrayOf("id-token", "auth-code", " ", null) })
        assertEquals(AppleSignInResult.Success(fullName = null, revocationToken = "auth-code"), IosAppleSignIn(bridges).authorize {})
    }

    @Test
    fun noTeam_isNotConfigured_withoutAskingApple() = runTest {
        val bridges = FakeBridges(appleSignInAvailable = false)
        var used = false
        assertEquals(AppleSignInResult.NotConfigured, IosAppleSignIn(bridges).authorize { used = true })
        assertTrue(bridges.hashedNonces.isEmpty())
        assertTrue(!used)
    }

    @Test
    fun cancelledSheet_signsNothingIn() = runTest {
        val cancelled = NSError.errorWithDomain(ASAuthorizationErrorDomain, ASAuthorizationErrorCanceled, null)
        var used = false
        val result = IosAppleSignIn(FakeBridges(reply = { arrayOf(null, null, null, cancelled) })).authorize { used = true }
        assertEquals(AppleSignInResult.Cancelled, result)
        assertTrue(!used)
    }
}
