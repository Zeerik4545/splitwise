package com.example.splitwise.di

import android.util.Log
import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleTokenResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Application composition root.
 *
 * Dependencies are created once at the Android application boundary and passed down explicitly.
 * Keeping Firebase construction here prevents UI code and tests from reaching through a global
 * service locator.
 */
interface AppContainer : AutoCloseable {
    val splitwiseRepository: SplitwiseRepository
    val googleIdTokenProvider: GoogleIdTokenProvider
}

class DefaultAppContainer(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    connectEmulators: Boolean = true
) : AppContainer {

    init {
        if (connectEmulators) {
            try {
                auth.useEmulator("10.0.2.2", 9099)
                firestore.useEmulator("10.0.2.2", 8080)
                Log.i("DefaultAppContainer", "Successfully pointed FirebaseAuth & Firestore to 10.0.2.2 emulators!")
            } catch (e: Exception) {
                Log.w("DefaultAppContainer", "Failed to connect to Firebase emulators: ${e.message}")
            }
        }
    }

    private val repositoryDelegate = lazy {
        FirestoreSplitwiseRepository(auth = auth, firestore = firestore)
    }
    override val splitwiseRepository: SplitwiseRepository by repositoryDelegate

    // M1 scaffold: replaced with the Credential Manager implementation by the google-signin agent.
    override val googleIdTokenProvider: GoogleIdTokenProvider =
        GoogleIdTokenProvider { GoogleTokenResult.NotConfigured }

    override fun close() {
        if (repositoryDelegate.isInitialized()) {
            splitwiseRepository.close()
        }
    }
}
