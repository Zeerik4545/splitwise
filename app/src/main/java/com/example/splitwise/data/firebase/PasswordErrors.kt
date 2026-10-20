package com.example.splitwise.data.firebase

import com.example.splitwise.data.settings.PasswordChangeError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

/** M9: maps a Firebase failure from re-authentication / updatePassword to a typed error. */
internal fun passwordChangeError(e: Exception): PasswordChangeError = when (e) {
    // Weak must come first: it is a subclass of invalid-credentials.
    is FirebaseAuthWeakPasswordException -> PasswordChangeError.WEAK_PASSWORD
    is FirebaseAuthInvalidCredentialsException -> PasswordChangeError.WRONG_PASSWORD
    is FirebaseTooManyRequestsException -> PasswordChangeError.TOO_MANY_REQUESTS
    is FirebaseNetworkException -> PasswordChangeError.OFFLINE
    else -> PasswordChangeError.OTHER
}
