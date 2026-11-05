@file:OptIn(ExperimentalForeignApi::class)

package com.example.splitwise.data.firebase

import dev.gitlive.firebase.FirebaseException
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.ios
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import platform.Foundation.timeIntervalSince1970

internal actual val FirebaseAuthWeakPasswordException.reason: String? get() = null

internal actual val FirebaseUser.lastSignInMillis: Long?
    get() = ios.metadata().lastSignInDate()?.timeIntervalSince1970?.let { (it * 1000).toLong() }

// GitLive's Firebase exceptions (auth, firestore) carry the NSError description; the app's own exceptions are readable.
internal actual val Exception.userMessage: String? get() = if (this is FirebaseException) null else message

internal actual suspend fun FirebaseAuth.revokeAppleToken(token: String) = suspendCancellableCoroutine { done ->
    ios.revokeTokenWithAuthorizationCode(token) { error ->
        if (error == null) done.resume(Unit) else done.resumeWithException(Exception(error.localizedDescription))
    }
}
