package com.example.splitwise.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.jetbrains.compose.resources.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.notif_prompt_allow
import com.example.splitwise.resources.notif_prompt_body
import com.example.splitwise.resources.notif_prompt_not_now
import com.example.splitwise.resources.notif_prompt_title
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.SyncState

/** Whether the app may post notifications: the Android 13+ permission and the app-wide system switch. */
fun notificationsEnabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

/** The system's notification settings for this app, where each kind (channel) is switched on or off. */
fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 26) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    context.startActivity(intent)
}

/**
 * Android 13+: asks for POST_NOTIFICATIONS once, at a moment that explains itself rather than at launch: right after
 * the user's circle grows (a group created or joined, a friend added), with a short explanation first. The system
 * dialog only follows "Turn on". Either answer is final here; the Account screen's Notifications row opens the
 * system settings after that.
 */
@Composable
fun NotificationPermissionPrompt(repository: SplitwiseRepository, prefs: SharedPreferences) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    var asked by remember { mutableStateOf(prefs.getBoolean(KEY_ASKED, false)) }
    if (asked || notificationsEnabled(context)) return

    val me by repository.currentUser.collectAsStateWithLifecycle()
    val groups by repository.groups.collectAsStateWithLifecycle()
    val sync by repository.syncState.collectAsStateWithLifecycle()
    val circle = groups.size + (me?.friendIds?.size ?: 0)
    // What the user already had once the server answered; growing past it is the moment to ask.
    var baseline by remember(me?.id) { mutableStateOf<Int?>(null) }
    val serverSynced = (sync as? SyncState.Synced)?.fromCache == false
    LaunchedEffect(me?.id, serverSynced) {
        if (me != null && serverSynced && baseline == null) baseline = circle
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val answer = { allow: Boolean ->
        asked = true
        prefs.edit { putBoolean(KEY_ASKED, true) }
        if (allow) request.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    if (me != null && circle > (baseline ?: Int.MAX_VALUE)) {
        AlertDialog(
            onDismissRequest = { answer(false) },
            title = { Text(stringResource(Res.string.notif_prompt_title)) },
            text = { Text(stringResource(Res.string.notif_prompt_body)) },
            confirmButton = { Button(onClick = { answer(true) }) { Text(stringResource(Res.string.notif_prompt_allow)) } },
            dismissButton = { TextButton(onClick = { answer(false) }) { Text(stringResource(Res.string.notif_prompt_not_now)) } },
        )
    }
}

private const val KEY_ASKED = "notifications_asked"
