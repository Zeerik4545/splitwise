package com.example.splitwise.data.auth

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.OAuthCredential
import com.google.firebase.auth.OAuthProvider
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.android
import kotlinx.coroutines.tasks.await

/**
 * Sign in with Apple on Android: Firebase's web flow (a Custom Tab on appleid.apple.com, back through
 * https://<project>.firebaseapp.com/__/auth/handler) over [activity]. Firebase stores the name Apple shares on the first
 * sign-in as the user's display name, so [AppleSignInResult.Success.fullName] stays null here.
 */
class WebFlowAppleSignInProvider(
    private val activity: Activity,
    override val available: Boolean,
) : AppleSignInProvider {

    override suspend fun signIn(auth: FirebaseAuth) = run {
        // A flow that outlived this Activity (the system reclaimed it while the Custom Tab showed) finishes here.
        auth.android.pendingAuthResult ?: auth.android.startActivityForSignInWithProvider(activity, apple(OAuthProvider.newBuilder(APPLE, auth.android)))
    }

    override suspend fun reauthenticate(user: FirebaseUser) = run {
        // The pending result also covers re-authentication; the app only uses the default FirebaseAuth instance.
        com.google.firebase.auth.FirebaseAuth.getInstance().pendingAuthResult
            ?: user.android.startActivityForReauthenticateWithProvider(activity, apple(OAuthProvider.newBuilder(APPLE)))
    }

    private fun apple(builder: OAuthProvider.Builder) = builder.setScopes(listOf("email", "name")).build()

    private suspend fun run(flow: () -> Task<AuthResult>): AppleSignInResult = try {
        val result = flow().await()
        // Firebase's Android docs: revokeAccessToken takes this credential's access token.
        AppleSignInResult.Success(revocationToken = (result.credential as? OAuthCredential)?.accessToken)
    } catch (e: FirebaseAuthException) {
        when (e.errorCode) {
            "ERROR_WEB_CONTEXT_CANCELED" -> AppleSignInResult.Cancelled
            "ERROR_OPERATION_NOT_ALLOWED" -> AppleSignInResult.NotConfigured // the Apple provider is off in Firebase
            else -> throw e // collision, invalid credential, user mismatch: FirebaseIdentitySource words them
        }
    }

    private companion object {
        const val APPLE = "apple.com"
    }
}
