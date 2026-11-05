package com.example.splitwise

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.data.auth.CredentialManagerGoogleIdTokenProvider
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.sync.SharedPreferencesStore
import com.example.splitwise.notifications.DeepLinks
import com.example.splitwise.notifications.NOTIFICATIONS_ASKED_KEY
import com.example.splitwise.notifications.NotificationPermissionPrompt
import com.example.splitwise.theme.SplitwiseTheme
import com.example.splitwise.ui.account.LocalAppPreferences
import com.example.splitwise.ui.account.LocalGoogleIdTokenProvider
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

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // A recreated activity (rotation, process death) gets the same intent again: its link was already taken.
    if (savedInstanceState == null) takeLink(intent)

    val container = (application as SplitwiseApp).container
    enableEdgeToEdge()
    setContent {
      // ---- M9 ----: theme preference (device-local), applied at the root.
      val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
      SplitwiseTheme(darkTheme = themeMode.useDark(isSystemInDarkTheme())) {
        // testTagsAsResourceId: lets UiAutomator (:benchmark) find Compose nodes by testTag.
        Surface(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
          CompositionLocalProvider(LocalAppPreferences provides preferences, LocalGoogleIdTokenProvider provides googleIdTokenProvider) {
            val joinToken by pendingJoin.token.collectAsStateWithLifecycle()
            val openLink by pendingOpen.collectAsStateWithLifecycle()
            MainNavigation(
              repository = container.splitwiseRepository,
              googleIdTokenProvider = googleIdTokenProvider,
              joinToken = joinToken,
              onJoinHandled = pendingJoin::clear,
              openLink = openLink,
              onOpenHandled = { pendingOpen.value = null },
            )
            if (container.push != null) {
              NotificationPermissionPrompt(
                container.splitwiseRepository,
                askedBefore = settings.getBoolean(NOTIFICATIONS_ASKED_KEY, false),
                onAsked = { settings.edit { putBoolean(NOTIFICATIONS_ASKED_KEY, true) } },
              )
            }
          }
        }
      }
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
