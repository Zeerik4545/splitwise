package com.example.splitwise.ui.platform

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalAccessorScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat

internal actual fun CompositionLocalAccessorScope.platformActions(): PlatformActions = AndroidPlatformActions(LocalContext.currentValue)

/** [context] is the Activity's: the system screens open in its task. */
class AndroidPlatformActions(private val context: Context) : PlatformActions {
    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
    }

    override fun openUrl(url: String): Boolean = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.isSuccess

    override fun email(to: List<String>, subject: String, body: String): Boolean = start(
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            .putExtra(Intent.EXTRA_EMAIL, to.toTypedArray())
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body),
    )

    override fun sms(to: List<String>, body: String): Boolean =
        start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + to.joinToString(";"))).putExtra("sms_body", body))

    override fun whatsApp(number: String, text: String): Boolean =
        start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")))

    override fun openAppSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    override fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        }
        context.startActivity(intent)
    }

    // ponytail: no AppCompat dependency, so no in-app picker; the system per-app language screen (API 33+) is the only switch.
    override val hasLanguageSettings: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun openLanguageSettings() {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: ActivityNotFoundException) {
            // No handler on this device; the screen's text already explains the current behaviour.
        }
    }

    override fun notificationsEnabled(result: (Boolean) -> Unit) = result(enabled(context))

    override fun showToast(text: String) = Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()

    /** False when no app takes [intent]. */
    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** The Android 13+ permission and the app-wide system switch. */
private fun enabled(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun SystemBarStyle(lightIcons: Boolean) {
    val view = LocalView.current
    // A dialog's own window (a full-screen one draws behind the bars): set on every composition, gone with the dialog.
    val dialog = (view.parent as? DialogWindowProvider)?.window
    if (dialog != null) {
        SideEffect {
            WindowCompat.getInsetsController(dialog, dialog.decorView).apply {
                isAppearanceLightStatusBars = !lightIcons
                isAppearanceLightNavigationBars = !lightIcons
            }
        }
        return
    }
    DisposableEffect(view, lightIcons) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val nav = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = !lightIcons
        bars.isAppearanceLightNavigationBars = !lightIcons
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = nav
        }
    }
}

actual fun edgeToEdgeDialogProperties() = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

actual fun autofillImeOptions(contentType: ContentType): PlatformImeOptions? = null

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

@Composable
actual fun rememberNotificationPermission(): NotificationPermission? {
    if (Build.VERSION.SDK_INT < 33) return null
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(context, launcher) {
        object : NotificationPermission {
            override val granted: Boolean get() = enabled(context)
            override fun request() = launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
actual fun rememberStringSetStore(key: String): StringSetStore {
    val context = LocalContext.current
    return remember(key) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        object : StringSetStore {
            override fun get(): Set<String> = prefs.getStringSet(key, emptySet()).orEmpty()
            override fun put(values: Set<String>) = prefs.edit().putStringSet(key, values).apply()
        }
    }
}
