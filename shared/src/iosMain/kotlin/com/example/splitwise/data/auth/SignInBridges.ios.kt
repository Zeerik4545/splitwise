@file:OptIn(ExperimentalUuidApi::class)

package com.example.splitwise.data.auth

import com.example.splitwise.IosBridges
import com.example.splitwise.data.sha256Hex
import dev.gitlive.firebase.auth.AuthCredential
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.OAuthProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASAuthorizationErrorCanceled
import platform.AuthenticationServices.ASAuthorizationErrorDomain
import platform.AuthenticationServices.ASAuthorizationErrorUnknown
import kotlin.coroutines.resume
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Google sign-in through GIDSignIn (Bridges.swift), which reports a [GoogleTokenResult] once. */
internal class IosGoogleIdTokenProvider(private val bridges: IosBridges) : GoogleIdTokenProvider {
    override suspend fun getIdToken(): GoogleTokenResult = suspendCancellableCoroutine { done ->
        bridges.signInWithGoogle { if (done.isActive) done.resume(it) }
    }
}

/**
 * Sign in with Apple on iOS: Apple's sheet (Bridges.swift, ASAuthorizationController) with the SHA-256 of a fresh nonce,
 * then an "apple.com" credential with the raw nonce (GitLive needs it: docs/IOS_PORT.md gap 5).
 */
internal class IosAppleSignIn(private val bridges: IosBridges) : AppleSignInProvider {
    override val available = true
    override suspend fun signIn(auth: FirebaseAuth) = authorize { auth.signInWithCredential(it) }
    override suspend fun reauthenticate(user: FirebaseUser) = authorize { user.reauthenticate(it) }

    internal suspend fun authorize(use: suspend (AuthCredential) -> Unit): AppleSignInResult {
        if (!bridges.appleSignInAvailable) return AppleSignInResult.NotConfigured
        val rawNonce = newNonce()
        val reply = suspendCancellableCoroutine { done ->
            bridges.signInWithApple(sha256Hex(rawNonce)) { idToken, code, fullName, error ->
                if (done.isActive) done.resume(AppleReply(idToken, code, fullName, error?.domain, error?.code ?: 0))
            }
        }
        reply.failure()?.let { return it }
        use(OAuthProvider.credential(APPLE_PROVIDER_ID, idToken = reply.idToken, rawNonce = rawNonce))
        return AppleSignInResult.Success(reply.fullName?.trim()?.ifBlank { null }, reply.authorizationCode)
    }
}

/** What Apple's sheet answered: a token (and, the first time, a name) or an NSError's domain and code. */
internal data class AppleReply(
    val idToken: String?,
    val authorizationCode: String?,
    val fullName: String?,
    val errorDomain: String?,
    val errorCode: Long,
) {
    /** Null when there is a token to sign in with. */
    fun failure(): AppleSignInResult? = when {
        errorDomain == ASAuthorizationErrorDomain && errorCode == ASAuthorizationErrorCanceled -> AppleSignInResult.Cancelled
        // What Apple answers when the app isn't entitled (no team / capability / App ID) for Sign in with Apple.
        errorDomain == ASAuthorizationErrorDomain && errorCode == ASAuthorizationErrorUnknown -> AppleSignInResult.NotConfigured
        errorDomain != null || idToken.isNullOrBlank() -> AppleSignInResult.Error("Sign in with Apple didn't finish. Please try again.")
        else -> null
    }
}

/** 64 hex characters from two random v4 UUIDs (CSPRNG on every platform): 244 random bits, the raw nonce Apple hashes. */
internal fun newNonce(): String = Uuid.random().toHexString() + Uuid.random().toHexString()

internal const val APPLE_PROVIDER_ID = "apple.com"
