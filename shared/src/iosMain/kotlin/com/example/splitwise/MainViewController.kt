@file:OptIn(ExperimentalNativeApi::class)

package com.example.splitwise

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.data.auth.IosAppleSignIn
import com.example.splitwise.data.auth.IosGoogleIdTokenProvider
import com.example.splitwise.data.defaultCountry
import com.example.splitwise.data.log
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.sync.ConnectivityMonitor
import com.example.splitwise.data.sync.UserDefaultsStore
import com.example.splitwise.debug.DemoSeeder
import com.example.splitwise.di.useFirebaseEmulators
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.theme.SplitwiseTheme
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.apps
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.math.abs
import kotlin.native.Platform
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSError
import platform.Foundation.NSProcessInfo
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
    // The screens pad for the keyboard themselves (ime insets, keyboardDockInset), as on Android. CMP's default,
    // FocusableAboveKeyboard, would also pan the whole view: the top bar under the status bar, the dock lifted twice.
    return ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) {
        val repository = repository
        if (repository != null) {
            SplitwiseRoot(repository, preferences, google, apple, modifier = Modifier.dismissKeyboardOnTapOrScroll())
            if (seedDemoData) LaunchedEffect(Unit) { seed(repository) }
        } else {
            NotConfigured()
        }
    }
}

/**
 * iOS has no key that hides the keyboard (Android's back does), and its number pads have no return key: a tap that
 * nothing else handled, or a vertical drag, clears the focus, like UIScrollView's keyboardDismissMode. It watches the
 * finger, not nested scrolling: a focused field brought into view scrolls too.
 */
@Composable
private fun Modifier.dismissKeyboardOnTapOrScroll(): Modifier {
    val focus = LocalFocusManager.current
    return pointerInput(focus) {
        awaitEachGesture {
            // Final pass: buttons and text fields have consumed their taps by then.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                val moved = change.position - down.position
                if (abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) > abs(moved.x)) {
                    focus.clearFocus()
                    break
                }
                if (!change.pressed) {
                    if (!change.isConsumed) focus.clearFocus()
                    break
                }
            }
        }
    }
}

/** Debug builds launched with -seedDemoData (tools/screenshots_ios.sh): Android's "Demo data", once signed in. */
private val seedDemoData get() = Platform.isDebugBinary && "-seedDemoData" in NSProcessInfo.processInfo.arguments

private suspend fun seed(repository: SplitwiseRepository) {
    val session = withTimeoutOrNull(60_000) { repository.sessionState.first { it is SessionState.SignedIn } } as? SessionState.SignedIn
    val summary = session?.let { DemoSeeder.seed(repository, it.member.id) { line -> log(LogLevel.INFO, "DemoData", line) } }
    log(LogLevel.INFO, "DemoData", summary ?: "Not signed in: nothing seeded")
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
