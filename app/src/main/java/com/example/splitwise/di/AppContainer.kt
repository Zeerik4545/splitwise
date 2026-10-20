package com.example.splitwise.di

import android.content.Context
import android.util.Log
import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.CredentialManagerGoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.sync.ConnectivityMonitor
import com.example.splitwise.data.sync.SharedPreferencesStore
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
    // ---- M8: connectivity + persisted sync records ----
    private val context: Context,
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
        FirestoreSplitwiseRepository(
            auth = auth,
            firestore = firestore,
            isOnline = ConnectivityMonitor(context).isOnline,
            keyValueStore = SharedPreferencesStore(context.getSharedPreferences("sync", Context.MODE_PRIVATE)),
        )
    }
    override val splitwiseRepository: SplitwiseRepository by repositoryDelegate

    override val googleIdTokenProvider: GoogleIdTokenProvider = CredentialManagerGoogleIdTokenProvider()

    override fun close() {
        if (repositoryDelegate.isInitialized()) {
            splitwiseRepository.close()
        }
    }
}
