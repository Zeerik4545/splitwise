package com.example.splitwise.notifications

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
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.notif_prompt_allow
import com.example.splitwise.resources.notif_prompt_body
import com.example.splitwise.resources.notif_prompt_not_now
import com.example.splitwise.resources.notif_prompt_title
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.platform.rememberNotificationPermission

/**
 * Android 13+ and iOS: asks for permission to notify once, at a moment that explains itself rather than at launch:
 * right after the user's circle grows (a group created or joined, a friend added), with a short explanation first.
 * The system dialog only follows "Turn on". Either answer is final here ([askedBefore], then [onAsked]); the Account
 * screen's Notifications row opens the system settings after that.
 */
@Composable
fun NotificationPermissionPrompt(repository: SplitwiseRepository, askedBefore: Boolean, onAsked: () -> Unit) {
    val permission = rememberNotificationPermission() ?: return
    var asked by remember { mutableStateOf(askedBefore) }
    if (asked || permission.granted) return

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
    val answer = { allow: Boolean ->
        asked = true
        onAsked()
        if (allow) permission.request()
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

/** The "settings" store's flag for [NotificationPermissionPrompt]'s one question. */
const val NOTIFICATIONS_ASKED_KEY = "notifications_asked"
