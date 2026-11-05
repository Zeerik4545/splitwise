package com.example.splitwise.data.auth

sealed interface GoogleTokenResult {
    /** [accessToken]: iOS only (GIDSignIn), which Firebase's iOS Google credential requires; null on Android. */
    data class Success(val idToken: String, val accessToken: String? = null) : GoogleTokenResult
    /** User dismissed the account picker. */
    object Cancelled : GoogleTokenResult
    /** No web client ID in google-services.json yet. See docs/GOOGLE_SIGN_IN_SETUP.md. */
    object NotConfigured : GoogleTokenResult
    data class Error(val message: String) : GoogleTokenResult
}

/**
 * Obtains a Google ID token from the system's account picker: Credential Manager on Android (built with the Activity
 * that shows it), GIDSignIn on iOS (a Swift bridge, MainViewController.kt).
 */
fun interface GoogleIdTokenProvider {
    suspend fun getIdToken(): GoogleTokenResult
}
