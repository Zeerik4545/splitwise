package com.example.splitwise.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalAccessorScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.window.DialogProperties
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSMutableCharacterSet
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleDefault
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.UITextContentTypeName
import platform.UIKit.UITextContentTypeNewPassword
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UIKit.setStatusBarStyle
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal actual fun CompositionLocalAccessorScope.platformActions(): PlatformActions = IosPlatformActions

object IosPlatformActions : PlatformActions {
    override fun share(text: String) {
        val top = topViewController() ?: return
        val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        // iPad shows the sheet as a popover, which needs an anchor.
        sheet.popoverPresentationController?.sourceView = top.view
        top.presentViewController(sheet, animated = true, completion = null)
    }

    override fun openUrl(url: String): Boolean = open(url)

    // mailto:/sms: may have no app behind them (no Mail account): the share sheet takes over, like Android's fallback.
    override fun email(to: List<String>, subject: String, body: String): Boolean =
        open("mailto:${to.joinToString(",") { it.encoded() }}?subject=${subject.encoded()}&body=${body.encoded()}", orShare = body)

    override fun sms(to: List<String>, body: String): Boolean =
        open("sms:/open?addresses=${to.joinToString(",") { it.encoded() }}&body=${body.encoded()}", orShare = body)

    override fun whatsApp(number: String, text: String): Boolean = open("https://wa.me/$number?text=${text.encoded()}", orShare = text)

    override fun openAppSettings() {
        open(UIApplicationOpenSettingsURLString)
    }

    override fun openNotificationSettings() {
        open(UIApplicationOpenNotificationSettingsURLString)
    }

    // The app's own page in Settings has a Language row only once the app ships a second language.
    override val hasLanguageSettings: Boolean = false

    override fun openLanguageSettings() = openAppSettings()

    override fun notificationsEnabled(result: (Boolean) -> Unit) {
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val on = settings?.authorizationStatus in setOf(
                UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral,
            )
            dispatch_async(dispatch_get_main_queue()) { result(on) }
        }
    }

    override fun showToast(text: String) {
        val alert = UIAlertController.alertControllerWithTitle(null, text, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle("OK", UIAlertActionStyleDefault, null))
        topViewController()?.presentViewController(alert, animated = true, completion = null)
    }

    private fun open(url: String, orShare: String? = null): Boolean {
        val nsUrl = NSURL.URLWithString(url) ?: return false
        UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>()) { opened ->
            if (!opened && orShare != null) share(orShare)
        }
        return true
    }

    /** Percent-encoded for a URL query value: also "&", "+", "=", "?", "#" and ",", which the query set allows. */
    private fun String.encoded(): String {
        val allowed = (NSCharacterSet.URLQueryAllowedCharacterSet.mutableCopy() as NSMutableCharacterSet).apply { removeCharactersInString("&+=?#,") }
        @Suppress("CAST_NEVER_SUCCEEDS")
        return (this as NSString).stringByAddingPercentEncodingWithAllowedCharacters(allowed) ?: this
    }
}

/** The view controller on top: where sheets and alerts are presented. */
private fun topViewController(): UIViewController? {
    val window = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<UIWindow>() }
        .firstOrNull { it.isKeyWindow() }
    var top = window?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.compose.ui.backhandler.BackHandler(enabled, onBack)

// ponytail: the app-wide status bar style, which iOS applies only with UIViewControllerBasedStatusBarAppearance = NO
// in Info.plist (docs/IOS_PORT.md, Phase 4 step B); a per-controller style needs the Phase 5 Swift host. iOS has no
// navigation bar icons to colour.
// The newest screen still asking wins, and none asking is the system default (dark icons in light mode, light in dark).
// Not "restore what was there before": during a push or pop both screens ask, and they leave in no fixed order, so a
// restore could leave the auth screens' light icons on the white Overview.
@Composable
actual fun SystemBarStyle(lightIcons: Boolean) {
    DisposableEffect(lightIcons) {
        val request = BarStyleRequest(lightIcons)
        barStyleRequests += request
        applyBarStyle()
        onDispose {
            barStyleRequests -= request
            applyBarStyle()
        }
    }
}

private class BarStyleRequest(val lightIcons: Boolean)

private val barStyleRequests = mutableListOf<BarStyleRequest>()

@Suppress("DEPRECATION")
private fun applyBarStyle() {
    val style = when (barStyleRequests.lastOrNull()?.lightIcons) {
        true -> UIStatusBarStyleLightContent
        false -> UIStatusBarStyleDarkContent
        null -> UIStatusBarStyleDefault
    }
    UIApplication.sharedApplication.setStatusBarStyle(style, animated = true)
}

// The content pads for the bars and the keyboard itself (windowInsetsPadding), as on Android.
actual fun edgeToEdgeDialogProperties() =
    DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false, useSoftwareKeyboardInset = false)

// Email, Password and phone fields get emailAddress / password / telephoneNumber from their keyboard type already.
@OptIn(ExperimentalComposeUiApi::class)
actual fun autofillImeOptions(contentType: ContentType): PlatformImeOptions? {
    val type = when (contentType) {
        ContentType.NewPassword -> UITextContentTypeNewPassword
        ContentType.PersonFullName -> UITextContentTypeName
        else -> return null
    }
    return PlatformImeOptions { textContentType(type) }
}

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null

@Composable
actual fun rememberNotificationPermission(): NotificationPermission? = remember { IosNotificationPermission() }

private class IosNotificationPermission : NotificationPermission {
    override var granted by mutableStateOf(false)
        private set

    init {
        IosPlatformActions.notificationsEnabled { granted = it }
    }

    override fun request() {
        val options = UNAuthorizationOptionAlert or UNAuthorizationOptionBadge or UNAuthorizationOptionSound
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(options) { ok, _ ->
            dispatch_async(dispatch_get_main_queue()) { granted = ok }
        }
    }
}

@Composable
actual fun rememberStringSetStore(key: String): StringSetStore = remember(key) {
    // One suite per Android prefs file, as UserDefaultsStore does.
    val defaults = NSUserDefaults(suiteName = "settings")
    object : StringSetStore {
        override fun get(): Set<String> = defaults.stringArrayForKey(key)?.filterIsInstance<String>()?.toSet().orEmpty()
        override fun put(values: Set<String>) = defaults.setObject(values.toList(), key)
    }
}
