@file:OptIn(ExperimentalNativeApi::class)

package com.example.splitwise

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.data.auth.IosAppleSignIn
import com.example.splitwise.data.auth.IosGoogleIdTokenProvider
import com.example.splitwise.data.defaultCountry
import com.example.splitwise.data.log
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.sync.ConnectivityMonitor
import com.example.splitwise.data.sync.UserDefaultsStore
import com.example.splitwise.di.useFirebaseEmulators
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.theme.SplitwiseTheme
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.apps
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.Foundation.NSError
import platform.UIKit.UIViewController

/**
 * What only Swift can reach (Swift-only SDKs, and UIKit presentation), implemented in iosApp
 * (iosApp/iosApp/Bridges.swift) and handed to [MainViewController]. Each callback is called once, on the main thread.
 */
interface IosBridges {
    /** PhoneNumberKit: a national [number] ("0300 1234567") as E.164 for [countryIso], or null when it can't exist there. */
    fun nationalToE164(number: String, countryIso: String): String?

    /** PhoneNumberKit: [phone] grouped the way [countryIso] writes it (kept international when typed with "+"), or null. */
    fun formatPhone(phone: String, countryIso: String): String?

    /**
     * Google sign-in (GIDSignIn, presented over the key window): the ID and access tokens, Cancelled, NotConfigured
     * (no CLIENT_ID: no GoogleService-Info.plist in the bundle) or an Error.
     */
    fun signInWithGoogle(onResult: (GoogleTokenResult) -> Unit)

    /** Whether this build may ask Apple: it is signed by an Apple team (DEVELOPMENT_TEAM) with the Sign in with Apple capability. */
    val appleSignInAvailable: Boolean

    /**
     * Sign in with Apple (ASAuthorizationController, name and email scopes, [hashedNonce] as the request's nonce):
     * Apple's ID token, authorization code and, on the first authorization only, the formatted name; or the NSError.
     */
    fun signInWithApple(hashedNonce: String, onResult: (idToken: String?, authorizationCode: String?, fullName: String?, error: NSError?) -> Unit)
}

/** Set by [MainViewController] before the first frame. Null in iosTest (no Swift): phone numbers stay as typed. */
@Volatile
internal var iosBridges: IosBridges? = null

private val preferences by lazy { AppPreferences(UserDefaultsStore("settings")) }

/**
 * iOS composition root (Android's is di/AppContainer.kt): the Firestore repository on the Firebase app iosApp configured
 * (FirebaseSetup.swift), with the same "sync" store and connectivity. Debug binaries use the local emulators, as
 * Android debug builds do. Null when there is no Firebase app: a Release build without GoogleService-Info.plist.
 * One per process, like Android's container. No push until Phase 6.
 */
private val repository: SplitwiseRepository? by lazy {
    if (Firebase.apps().isEmpty()) {
        log(LogLevel.ERROR, TAG, "Firebase isn't configured: add GoogleService-Info.plist to iosApp (docs/IOS_PORT.md)")
        return@lazy null
    }
    val auth = Firebase.auth
    val firestore = Firebase.firestore
    if (Platform.isDebugBinary) useFirebaseEmulators(auth, firestore)
    FirestoreSplitwiseRepository(auth, firestore, ConnectivityMonitor().isOnline, UserDefaultsStore("sync"), push = null)
}

/** iosApp's root view controller (iosApp/iosApp/iOSApp.swift): [SplitwiseRoot], edge to edge. */
fun MainViewController(bridges: IosBridges): UIViewController {
    iosBridges = bridges
    // Android picks it from the mobile network, then the SIM, then the region; iOS only has the region.
    Currencies.forCountry(defaultCountry())?.let { Currencies.default = it }
    val google = IosGoogleIdTokenProvider(bridges)
    val apple = IosAppleSignIn(bridges)
    return ComposeUIViewController {
        val repository = repository
        if (repository != null) {
            SplitwiseRoot(repository, preferences, google, apple)
        } else {
            NotConfigured()
        }
    }
}

// For whoever builds Release before the Firebase console steps; a shipped build always has the plist.
@Composable
private fun NotConfigured() = SplitwiseTheme(darkTheme = isSystemInDarkTheme()) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.padding(32.dp), contentAlignment = Alignment.Center) {
            Text("This build has no Firebase configuration (GoogleService-Info.plist), so OweOrbit can't start.")
        }
    }
}

private const val TAG = "MainViewController"
