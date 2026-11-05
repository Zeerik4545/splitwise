package com.example.splitwise.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalAccessorScope
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.window.DialogProperties

// What the UI asks of the operating system (docs/IOS_PORT.md, Phase 4 step B). Android: Intents, the Activity's
// window and SharedPreferences, exactly as the screens did before; iOS: UIKit, UserNotifications, NSUserDefaults.

/** The system's apps and settings screens, from a click handler. */
interface PlatformActions {
    /** The share sheet with plain [text]. */
    fun share(text: String)

    /** Opens [url] in the app that handles it (usually the browser). False when it couldn't. */
    fun openUrl(url: String): Boolean

    /** A new email to [to]. False when there's no email app (the caller offers [share] instead). */
    fun email(to: List<String>, subject: String, body: String): Boolean

    /** A new text message to [to]. False when there's no messaging app. */
    fun sms(to: List<String>, body: String): Boolean

    /** WhatsApp with [text], for [number] (international, without "+") or, when blank, its own contact picker. */
    fun whatsApp(number: String, text: String): Boolean

    /** This app's page in the system settings (permissions). */
    fun openAppSettings()

    /** The system's notification settings for this app, where each kind (channel) is switched on or off. */
    fun openNotificationSettings()

    /** Whether the system has a per-app language screen ([openLanguageSettings]): Android 13+. */
    val hasLanguageSettings: Boolean

    fun openLanguageSettings()

    /** Whether the app may post notifications. Android answers before returning; iOS a moment later, on the main thread. */
    fun notificationsEnabled(result: (Boolean) -> Unit)

    /** A short message that outlives the screen (and the session): a toast on Android, an alert on iOS. */
    fun showToast(text: String)
}

/** The platform's [PlatformActions]; tests may provide their own. */
val LocalPlatformActions = compositionLocalWithComputedDefaultOf { platformActions() }

internal expect fun CompositionLocalAccessorScope.platformActions(): PlatformActions

/** System back (Android's back button and gesture; iOS's edge swipe, through Compose Multiplatform). */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * Light or dark status- and navigation-bar icons for the window this composes in (a dialog's own window too), restored
 * when it leaves.
 */
@Composable
expect fun SystemBarStyle(lightIcons: Boolean)

/** A full-width dialog drawn under the system bars; its content pads for them itself. */
expect fun edgeToEdgeDialogProperties(): DialogProperties

/**
 * Keyboard options that tell iOS AutoFill what a field holds (saved passwords, the strong-password suggestion, the
 * name from the contact card): Compose on iOS reads UITextContentType from here, not from the contentType semantics
 * that Android's autofill reads. Null on Android, and for types iOS gets from the keyboard type already.
 */
expect fun autofillImeOptions(contentType: ContentType): PlatformImeOptions?

/** The wallpaper-based colour scheme (Android 12+), or null where there is none (older Android, iOS). */
@Composable
expect fun dynamicColorScheme(dark: Boolean): ColorScheme?

/** The system's permission to post notifications, where the app must ask for it. */
interface NotificationPermission {
    /** Whether it's granted (read in composition: iOS's answer arrives a moment after the first frame). */
    val granted: Boolean

    /** Shows the system prompt. */
    fun request()
}

/** Android 13+ and iOS ask before posting notifications; null where the system doesn't (Android 12 and below). */
@Composable
expect fun rememberNotificationPermission(): NotificationPermission?

/** A set of strings kept on this device, in the "settings" store. */
interface StringSetStore {
    fun get(): Set<String>
    fun put(values: Set<String>)
}

/** The "settings" store's [key]: a SharedPreferences StringSet on Android (as before), an NSUserDefaults array on iOS. */
@Composable
expect fun rememberStringSetStore(key: String): StringSetStore
