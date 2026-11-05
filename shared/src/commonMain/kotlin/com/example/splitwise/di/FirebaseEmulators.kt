package com.example.splitwise.di

import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.log
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.firestore.FirebaseFirestore

/** The development machine as the device sees it: "10.0.2.2" from the Android emulator, "localhost" from the iOS simulator. */
expect val emulatorHost: String

/** Debug builds: [auth] and [firestore] talk to the local Firebase emulators (Auth 9099, Firestore 8080). */
fun useFirebaseEmulators(auth: FirebaseAuth, firestore: FirebaseFirestore) {
    try {
        auth.useEmulator(emulatorHost, 9099)
        firestore.useEmulator(emulatorHost, 8080)
        log(LogLevel.INFO, TAG, "Successfully pointed FirebaseAuth & Firestore to $emulatorHost emulators!")
    } catch (e: Exception) {
        log(LogLevel.WARN, TAG, "Failed to connect to Firebase emulators: ${e.message}")
    }
}

private const val TAG = "DefaultAppContainer"
