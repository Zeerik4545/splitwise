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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.theme.SplitwiseTheme
import com.example.splitwise.ui.account.LocalAppPreferences
import com.example.splitwise.ui.join.PendingJoin

class MainActivity : ComponentActivity() {
  // Application context: shares the prefs path cache SplitwiseApp warms off the main thread (StrictMode).
  private val preferences by lazy { AppPreferences(applicationContext.getSharedPreferences("settings", MODE_PRIVATE)) }
  // A join link (App Link) waits here until a signed-in user answers it, across sign-up and process death.
  private val pendingJoin by lazy { PendingJoin(applicationContext.getSharedPreferences("settings", MODE_PRIVATE)) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // A recreated activity (rotation, process death) gets the same intent again: its link was already taken.
    if (savedInstanceState == null) takeJoinLink(intent)

    val container = (application as SplitwiseApp).container
    enableEdgeToEdge()
    setContent {
      // ---- M9 ----: theme preference (device-local), applied at the root.
      val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
      SplitwiseTheme(darkTheme = themeMode.useDark(isSystemInDarkTheme())) {
        // testTagsAsResourceId: lets UiAutomator (:benchmark) find Compose nodes by testTag.
        Surface(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
          CompositionLocalProvider(LocalAppPreferences provides preferences) {
            val joinToken by pendingJoin.token.collectAsStateWithLifecycle()
            MainNavigation(
              repository = container.splitwiseRepository,
              googleIdTokenProvider = container.googleIdTokenProvider,
              joinToken = joinToken,
              onJoinHandled = pendingJoin::clear,
            )
          }
        }
      }
    }
  }

  // singleTop: a link opened while the app is running arrives here.
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    takeJoinLink(intent)
  }

  private fun takeJoinLink(intent: Intent) {
    // Reopening from Recents replays the launch intent; that link was already handled.
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
    intent.data?.let { pendingJoin.offer(it.toString()) }
  }
}
