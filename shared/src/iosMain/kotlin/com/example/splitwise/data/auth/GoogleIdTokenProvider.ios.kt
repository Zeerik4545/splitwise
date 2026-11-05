package com.example.splitwise.data.auth

/** Until Phase 5 bridges GIDSignIn from Swift: the app says Google sign-in isn't set up. */
object NotConfiguredGoogleIdTokenProvider : GoogleIdTokenProvider {
    override suspend fun getIdToken(): GoogleTokenResult = GoogleTokenResult.NotConfigured
}
