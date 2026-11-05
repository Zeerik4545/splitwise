package com.example.splitwise.data.firebase

import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.android

// FirebaseAuthWeakPasswordException is a typealias of the Android SDK's class: its own getReason().
internal actual val FirebaseAuthWeakPasswordException.reason: String? get() = getReason()

internal actual val FirebaseUser.lastSignInMillis: Long? get() = android.metadata?.lastSignInTimestamp

internal actual val Exception.userMessage: String? get() = message
