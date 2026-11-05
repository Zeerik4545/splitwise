@file:OptIn(ExperimentalForeignApi::class)

package com.example.splitwise.data.firebase

import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.ios
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.timeIntervalSince1970

internal actual val FirebaseAuthWeakPasswordException.reason: String? get() = null

internal actual val FirebaseUser.lastSignInMillis: Long?
    get() = ios.metadata().lastSignInDate()?.timeIntervalSince1970?.let { (it * 1000).toLong() }

internal actual val Exception.userMessage: String? get() = null
