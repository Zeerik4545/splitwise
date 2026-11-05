package com.example.splitwise

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.auth.NotConfiguredGoogleIdTokenProvider
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.sync.UserDefaultsStore
import com.example.splitwise.theme.SplitwiseTheme
import com.example.splitwise.ui.account.LocalAppPreferences
import com.example.splitwise.ui.account.LocalGoogleIdTokenProvider

// Phase 4: the in-memory sample repository. Phase 5 swaps in the Firebase repository and the real composition root.
private val repository by lazy { DefaultSplitwiseRepository() }
private val preferences by lazy { AppPreferences(UserDefaultsStore("settings")) }

/** iosApp's root view controller (iosApp/iosApp/iOSApp.swift): the same root as MainActivity, edge to edge. */
fun MainViewController() = ComposeUIViewController {
    val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
    SplitwiseTheme(darkTheme = themeMode.useDark(isSystemInDarkTheme())) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(
                LocalAppPreferences provides preferences,
                LocalGoogleIdTokenProvider provides NotConfiguredGoogleIdTokenProvider,
            ) {
                MainNavigation(repository = repository, googleIdTokenProvider = NotConfiguredGoogleIdTokenProvider)
            }
        }
    }
}
