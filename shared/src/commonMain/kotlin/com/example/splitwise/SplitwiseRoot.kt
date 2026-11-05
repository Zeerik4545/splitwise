package com.example.splitwise

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.notifications.NotificationPermissionPrompt
import com.example.splitwise.theme.SplitwiseTheme
import com.example.splitwise.ui.account.LocalAppPreferences
import com.example.splitwise.ui.account.LocalAppleSignInProvider
import com.example.splitwise.ui.account.LocalGoogleIdTokenProvider

/**
 * The app's root, the same on Android (MainActivity) and iOS (MainViewController): the theme the user picked
 * (device-local, M9), the device-local providers and [MainNavigation]. [joinToken] / [openLink] are a join link and a
 * tapped notification's screen waiting for the signed-in shell. [notificationsAskedBefore] is null where there is no
 * push (no prompt); otherwise it says whether the one notification question was answered, and [onNotificationsAsked]
 * remembers the answer.
 */
@Composable
fun SplitwiseRoot(
    repository: SplitwiseRepository,
    preferences: AppPreferences,
    googleIdTokenProvider: GoogleIdTokenProvider,
    appleSignInProvider: AppleSignInProvider,
    modifier: Modifier = Modifier,
    joinToken: String? = null,
    onJoinHandled: () -> Unit = {},
    openLink: NavKey? = null,
    onOpenHandled: () -> Unit = {},
    notificationsAskedBefore: Boolean? = null,
    onNotificationsAsked: () -> Unit = {},
) {
    val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
    SplitwiseTheme(darkTheme = themeMode.useDark(isSystemInDarkTheme())) {
        Surface(modifier = Modifier.fillMaxSize().then(modifier), color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(
                LocalAppPreferences provides preferences,
                LocalGoogleIdTokenProvider provides googleIdTokenProvider,
                LocalAppleSignInProvider provides appleSignInProvider,
            ) {
                MainNavigation(
                    repository = repository,
                    googleIdTokenProvider = googleIdTokenProvider,
                    appleSignInProvider = appleSignInProvider,
                    joinToken = joinToken,
                    onJoinHandled = onJoinHandled,
                    openLink = openLink,
                    onOpenHandled = onOpenHandled,
                )
                if (notificationsAskedBefore != null) {
                    NotificationPermissionPrompt(repository, askedBefore = notificationsAskedBefore, onAsked = onNotificationsAsked)
                }
            }
        }
    }
}
