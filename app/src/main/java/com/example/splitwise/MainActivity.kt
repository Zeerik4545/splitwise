package com.example.splitwise

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.runtime.getValue
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.data.auth.CredentialManagerGoogleIdTokenProvider
import com.example.splitwise.data.auth.WebFlowAppleSignInProvider
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.sync.SharedPreferencesStore
import com.example.splitwise.notifications.DeepLinks
import com.example.splitwise.notifications.NOTIFICATIONS_ASKED_KEY
import com.example.splitwise.ui.join.PendingJoin
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
  // Application context: shares the prefs path cache SplitwiseApp warms off the main thread (StrictMode).
  private val settings by lazy { applicationContext.getSharedPreferences("settings", MODE_PRIVATE) }
  private val preferences by lazy { AppPreferences(SharedPreferencesStore(settings)) }
  // A join link (App Link) waits here until a signed-in user answers it, across sign-up and process death.
  private val pendingJoin by lazy { PendingJoin(SharedPreferencesStore(settings)) }
  // A tapped notification's screen (DeepLinks) waits here until the signed-in shell opens it.
  private val pendingOpen = MutableStateFlow<NavKey?>(null)
  // Google's account picker shows over this Activity (sign-in, and re-authentication before deleting the account).
  private val googleIdTokenProvider by lazy { CredentialManagerGoogleIdTokenProvider(this) }
  // Sign in with Apple's web flow (a Custom Tab) starts from this Activity too.
  private val appleSignInProvider by lazy { WebFlowAppleSignInProvider(this, available = BuildConfig.APPLE_SIGN_IN) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // A recreated activity (rotation, process death) gets the same intent again: its link was already taken.
    if (savedInstanceState == null) takeLink(intent)

    val container = (application as SplitwiseApp).container
    enableEdgeToEdge()
    setContent {
      val joinToken by pendingJoin.token.collectAsStateWithLifecycle()
      val openLink by pendingOpen.collectAsStateWithLifecycle()
      SplitwiseRoot(
        repository = container.splitwiseRepository,
        preferences = preferences,
        googleIdTokenProvider = googleIdTokenProvider,
        appleSignInProvider = appleSignInProvider,
        // testTagsAsResourceId: lets UiAutomator (:benchmark) find Compose nodes by testTag.
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        joinToken = joinToken,
        onJoinHandled = pendingJoin::clear,
        openLink = openLink,
        onOpenHandled = { pendingOpen.value = null },
        notificationsAskedBefore = if (container.push != null) settings.getBoolean(NOTIFICATIONS_ASKED_KEY, false) else null,
        onNotificationsAsked = { settings.edit { putBoolean(NOTIFICATIONS_ASKED_KEY, true) } },
      )
    }
  }

  // singleTop: a link or notification opened while the app is running arrives here.
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    takeLink(intent)
  }

  private fun takeLink(intent: Intent) {
    // Reopening from Recents replays the launch intent; that link was already handled.
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
    DeepLinks.parse(intent.getStringExtra(DeepLinks.EXTRA))?.let {
      pendingOpen.value = it
      return
    }
    intent.data?.let { pendingJoin.offer(it.toString()) }
  }
}
