package com.example.splitwise.data.auth

import android.content.Context

sealed interface GoogleTokenResult {
    data class Success(val idToken: String) : GoogleTokenResult
    /** User dismissed the account picker. */
    object Cancelled : GoogleTokenResult
    /** No web client ID in google-services.json yet. See docs/GOOGLE_SIGN_IN_SETUP.md. */
    object NotConfigured : GoogleTokenResult
    data class Error(val message: String) : GoogleTokenResult
}

/**
 * Obtains a Google ID token via Credential Manager. Needs an Activity context because it shows
 * the system account picker.
 */
fun interface GoogleIdTokenProvider {
    suspend fun getIdToken(activityContext: Context): GoogleTokenResult
}
