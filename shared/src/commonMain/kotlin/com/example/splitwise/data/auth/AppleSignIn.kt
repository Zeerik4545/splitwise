package com.example.splitwise.data.auth

import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseUser

sealed interface AppleSignInResult {
    /**
     * Firebase Auth is signed in (or re-authenticated) with Apple. [fullName]: what Apple shares on the first
     * authorization only, and only on iOS (Android's web flow hands it to Firebase, which stores it as the user's display
     * name). [revocationToken]: what Firebase's revoke call takes when the account is deleted: Apple's authorization code
     * on iOS, the web flow credential's access token on Android.
     */
    data class Success(val fullName: String? = null, val revocationToken: String? = null) : AppleSignInResult
    /** The user closed Apple's sheet or page. */
    object Cancelled : AppleSignInResult
    /** This build or Firebase project has no Sign in with Apple yet (docs/IOS_PORT.md, Phase 5 step B). */
    object NotConfigured : AppleSignInResult
    data class Error(val message: String) : AppleSignInResult
}

/**
 * Sign in with Apple, per platform. It signs Firebase Auth in itself, because Android has no Apple token without doing
 * so: Firebase's web flow over an Activity (`startActivityForSignInWithProvider`, :app). iOS: Apple's sheet
 * (ASAuthorizationController, Swift) gives an ID token for an "apple.com" credential with the raw nonce.
 * Firebase's own failures (an account with this email and another sign-in method, offline, a different user on
 * re-authentication) are thrown, so the repository words them as it words Google's.
 */
interface AppleSignInProvider {
    /**
     * False hides the Apple button. Android: BuildConfig.APPLE_SIGN_IN, off until the Firebase Apple provider is set up
     * (docs/GOOGLE_SIGN_IN_SETUP.md); what the web flow shows for a disabled provider was never seen. iOS: always true
     * (App Store guideline 4.8 wants Apple next to Google); a build without an Apple team answers NotConfigured on tap.
     */
    val available: Boolean
    suspend fun signIn(auth: FirebaseAuth): AppleSignInResult
    /** For deleting the account: the signed-in [user] proves it again. */
    suspend fun reauthenticate(user: FirebaseUser): AppleSignInResult
}

/** Where no platform provider is given (UI tests, previews): Apple says it isn't set up. */
object NotConfiguredAppleSignIn : AppleSignInProvider {
    override val available = false
    override suspend fun signIn(auth: FirebaseAuth) = AppleSignInResult.NotConfigured
    override suspend fun reauthenticate(user: FirebaseUser) = AppleSignInResult.NotConfigured
}
