package com.example.splitwise.data.auth

sealed interface GoogleTokenResult {
    data class Success(val idToken: String) : GoogleTokenResult
    /** User dismissed the account picker. */
    object Cancelled : GoogleTokenResult
    /** No web client ID in google-services.json yet. See docs/GOOGLE_SIGN_IN_SETUP.md. */
    object NotConfigured : GoogleTokenResult
    data class Error(val message: String) : GoogleTokenResult
}

/**
 * Obtains a Google ID token from the system's account picker: Credential Manager on Android (built with the Activity
 * that shows it), Google Sign-In on iOS (Phase 5).
 */
fun interface GoogleIdTokenProvider {
    suspend fun getIdToken(): GoogleTokenResult
}
