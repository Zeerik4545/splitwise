package com.example.splitwise.di

import android.content.Context
import com.example.splitwise.BuildConfig
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.CredentialManagerGoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.sync.ConnectivityMonitor
import com.example.splitwise.data.sync.SharedPreferencesStore
import com.example.splitwise.notifications.Push
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.android
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.android
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.runBlocking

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
    /** Push notifications (docs/NOTIFICATIONS.md); null where there is no Firebase (benchmark builds). */
    val push: Push? get() = null
}

class DefaultAppContainer(
    // ---- M8: connectivity + persisted sync records ----
    private val context: Context,
    // GitLive's wrappers of FirebaseAuth.getInstance() / FirebaseFirestore.getInstance() (the shared Firebase layer's types)
    private val auth: FirebaseAuth = Firebase.auth,
    private val firestore: FirebaseFirestore = Firebase.firestore,
    connectEmulators: Boolean = true
) : AppContainer {

    init {
        if (connectEmulators) useFirebaseEmulators(auth, firestore)
    }

    override val push: Push = Push(context, auth.android, firestore.android, BuildConfig.RELAY_URL)

    private val repositoryDelegate = lazy {
        FirestoreSplitwiseRepository(
            auth = auth,
            firestore = firestore,
            isOnline = ConnectivityMonitor(context).isOnline,
            keyValueStore = SharedPreferencesStore(context.getSharedPreferences("sync", Context.MODE_PRIVATE)),
            push = push,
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

/**
 * M10: used only by the benchmark build variants (`BuildConfig.BENCHMARK`): signed in on the in-memory
 * sample ledger, padded so the Activity list has a full page to scroll. No Firebase.
 */
class BenchmarkAppContainer : AppContainer {
    override val splitwiseRepository: SplitwiseRepository = DefaultSplitwiseRepository().apply {
        val samples = expenses.value
        runBlocking { // in-memory writes, they never suspend
            repeat(60) { i ->
                val e = samples[i % samples.size]
                addExpense(e.copy(id = "bench_$i", title = "${e.title} #$i", timestamp = e.timestamp - i * 3_600_000L))
            }
        }
    }

    override val googleIdTokenProvider: GoogleIdTokenProvider = CredentialManagerGoogleIdTokenProvider()

    override fun close() = splitwiseRepository.close()
}
