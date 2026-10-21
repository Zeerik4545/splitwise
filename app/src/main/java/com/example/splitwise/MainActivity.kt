package com.example.splitwise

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

class MainActivity : ComponentActivity() {
  // Application context: shares the prefs path cache SplitwiseApp warms off the main thread (StrictMode).
  private val preferences by lazy { AppPreferences(applicationContext.getSharedPreferences("settings", MODE_PRIVATE)) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val container = (application as SplitwiseApp).container
    enableEdgeToEdge()
    setContent {
      // ---- M9 ----: theme preference (device-local), applied at the root.
      val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
      SplitwiseTheme(darkTheme = themeMode.useDark(isSystemInDarkTheme())) {
        // testTagsAsResourceId: lets UiAutomator (:benchmark) find Compose nodes by testTag.
        Surface(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
          CompositionLocalProvider(LocalAppPreferences provides preferences) {
            MainNavigation(
              repository = container.splitwiseRepository,
              googleIdTokenProvider = container.googleIdTokenProvider,
            )
          }
        }
      }
    }
  }
}
