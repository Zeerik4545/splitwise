package com.example.splitwise.data.firebase

import com.example.splitwise.data.settings.PasswordChangeError
import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.FirebaseTooManyRequestsException
import dev.gitlive.firebase.auth.FirebaseAuthInvalidCredentialsException
import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseUser

/** M9: maps a Firebase failure from re-authentication / updatePassword to a typed error. */
fun passwordChangeError(e: Exception): PasswordChangeError = when (e) {
    // Weak must come first: it is a subclass of invalid-credentials.
    is FirebaseAuthWeakPasswordException -> PasswordChangeError.WEAK_PASSWORD
    is FirebaseAuthInvalidCredentialsException -> PasswordChangeError.WRONG_PASSWORD
    is FirebaseTooManyRequestsException -> PasswordChangeError.TOO_MANY_REQUESTS
    is FirebaseNetworkException -> PasswordChangeError.OFFLINE
    else -> PasswordChangeError.OTHER
}

/** Why the password was refused (Android's `reason`); null on iOS, which then shows the generic message. */
internal expect val FirebaseAuthWeakPasswordException.reason: String?

/** When [this] user last signed in, in epoch millis. GitLive's `metaData.lastSignInTime` uses other units on iOS. */
internal expect val FirebaseUser.lastSignInMillis: Long?

/**
 * What a catch-all auth failure tells the user, or null for the caller's generic text. Android: the exception's message,
 * Firebase's readable English. iOS: null for GitLive's FirebaseException family, whose message is raw NSError text
 * (domain, code, userInfo); the app's own exceptions (e.g. InvitationsSource's) keep their message.
 * The log still gets the exception itself.
 */
internal expect val Exception.userMessage: String?
