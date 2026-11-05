package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.ui.format.Formatters
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.app_name
import com.example.splitwise.resources.contacts_not_now
import com.example.splitwise.resources.contacts_send_sms
import com.example.splitwise.resources.contacts_send_whatsapp
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.invite_send_email
import com.example.splitwise.resources.invite_send_group_many
import com.example.splitwise.resources.invite_send_group_one
import com.example.splitwise.resources.invite_send_group_subject
import com.example.splitwise.resources.invite_send_title
import com.example.splitwise.ui.join.joinShareText
import com.example.splitwise.ui.platform.LocalPlatformActions
import kotlinx.coroutines.launch

/** [SendInviteDialog] with the group's join link, for people just added to [groupName] by email or phone. */
@Composable
internal fun SendGroupLinkDialog(
    groupName: String,
    to: List<String>,
    emails: List<String>,
    phones: List<String> = emptyList(),
    joinLink: suspend () -> Result<String>,
    onDismiss: () -> Unit,
) {
    SendInviteDialog(
        body = to.singleOrNull()?.let { stringResource(Res.string.invite_send_group_one, it, groupName) }
            ?: pluralStringResource(Res.plurals.invite_send_group_many, to.size, Formatters.count(to.size), groupName),
        subject = stringResource(Res.string.invite_send_group_subject, groupName, stringResource(Res.string.app_name)),
        emails = emails,
        phones = phones,
        message = { joinLink().map { joinShareText(groupName, it) } },
        onDismiss = onDismiss,
    )
}

/**
 * "Let them know". The app can't send email itself (no server), so after an invite the user sends [message] from
 * their own email app (to [emails]), WhatsApp or texts (to [phones]). [message] may have to create the join link,
 * so a failure (offline) stays in the dialog; it closes once the chosen app opens.
 */
@Composable
internal fun SendInviteDialog(
    body: String,
    subject: String,
    emails: List<String>,
    phones: List<String>,
    message: suspend () -> Result<String>,
    onDismiss: () -> Unit,
) {
    val platform = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(open: (String) -> Boolean) {
        scope.launch {
            busy = true
            error = null
            message().fold(
                onSuccess = { text ->
                    if (!open(text)) platform.share(text) // no email / WhatsApp / SMS app: let the user pick one
                    onDismiss()
                },
                onFailure = { error = it.userMessage ?: getString(Res.string.error_unknown) },
            )
            busy = false
        }
    }
    // wa.me opens the chat for one international number (a number the phone couldn't normalise has no "+"),
    // otherwise WhatsApp's own contact picker.
    val whatsApp = phones.singleOrNull()?.takeIf { it.startsWith("+") }?.removePrefix("+").orEmpty()
    val channels = listOfNotNull(
        if (emails.isEmpty()) null else Triple(Res.string.invite_send_email, Icons.Outlined.Email) { text: String ->
            platform.email(emails, subject, text)
        },
        Triple(Res.string.contacts_send_whatsapp, Icons.AutoMirrored.Outlined.Chat) { text: String -> platform.whatsApp(whatsApp, text) },
        Triple(Res.string.contacts_send_sms, Icons.Outlined.Sms) { text: String -> platform.sms(phones, text) },
    )
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.invite_send_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body)
                channels.forEach { (label, icon, open) ->
                    OutlinedButton(onClick = { send(open) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(label))
                    }
                }
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(Res.string.contacts_not_now)) } },
    )
}
