package com.example.splitwise.ui.main

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.contacts.DeviceContact
import com.example.splitwise.data.model.Group
import com.example.splitwise.ui.contacts.ContactPickerDialog
import com.example.splitwise.ui.join.joinShareText
import com.example.splitwise.ui.join.shareText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Group detail's "Add from contacts": picked emails are invited, then everyone picked can be sent the group's
 * join link from the user's email, WhatsApp or texts. [scope] must outlive this dialog (the host's), so invites
 * finish after it closes.
 */
@Composable
internal fun AddFromContacts(group: Group, actions: GroupMemberActions, scope: CoroutineScope, onDismiss: () -> Unit) {
    val resources = LocalResources.current
    var picked by remember { mutableStateOf<List<DeviceContact>?>(null) }
    val people = picked
    if (people == null) {
        ContactPickerDialog(
            title = stringResource(R.string.contacts_title_group, group.name),
            includePhoneOnly = true,
            onDismiss = onDismiss,
            onPicked = { contacts ->
                val emails = contacts.mapNotNull { it.email }
                if (emails.isNotEmpty()) scope.launch {
                    val results = emails.map { actions.invite(it) }
                    val invited = results.count { it.isSuccess }
                    actions.showMessage(
                        if (invited > 0) resources.getQuantityString(R.plurals.contacts_invited, invited, invited)
                        else results.first().exceptionOrNull()?.message ?: resources.getString(R.string.error_unknown),
                    )
                }
                if (contacts.isEmpty()) onDismiss() else picked = contacts
            },
        )
        return
    }
    SendGroupLinkDialog(
        groupName = group.name,
        to = people.map { it.name },
        emails = people.mapNotNull { it.email },
        phones = people.mapNotNull { it.phone },
        joinLink = actions.joinLink,
        onDismiss = onDismiss,
    )
}

/** [SendInviteDialog] with the group's join link, for people just invited (by email or from contacts) to [groupName]. */
@Composable
internal fun SendGroupLinkDialog(
    groupName: String,
    to: List<String>,
    emails: List<String>,
    phones: List<String> = emptyList(),
    joinLink: suspend () -> Result<String>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    SendInviteDialog(
        body = to.singleOrNull()?.let { stringResource(R.string.invite_send_group_one, it, groupName) }
            ?: pluralStringResource(R.plurals.invite_send_group_many, to.size, to.size, groupName),
        subject = stringResource(R.string.invite_send_group_subject, groupName, stringResource(R.string.app_name)),
        emails = emails,
        phones = phones,
        message = { joinLink().map { joinShareText(context, groupName, it) } },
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
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(intentFor: (String) -> Intent) {
        scope.launch {
            busy = true
            error = null
            message().fold(
                onSuccess = { text ->
                    try {
                        context.startActivity(intentFor(text))
                    } catch (_: ActivityNotFoundException) {
                        shareText(context, text) // no email / WhatsApp / SMS app: let the user pick one
                    }
                    onDismiss()
                },
                onFailure = { error = it.message ?: resources.getString(R.string.error_unknown) },
            )
            busy = false
        }
    }
    // wa.me opens the chat for one international number (a number the phone couldn't normalise has no "+"),
    // otherwise WhatsApp's own contact picker.
    val whatsApp = phones.singleOrNull()?.takeIf { it.startsWith("+") }?.removePrefix("+").orEmpty()
    val channels = listOfNotNull(
        if (emails.isEmpty()) null else Triple(R.string.invite_send_email, Icons.Outlined.Email) { text: String ->
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_EMAIL, emails.toTypedArray())
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .putExtra(Intent.EXTRA_TEXT, text)
        },
        Triple(R.string.contacts_send_whatsapp, Icons.AutoMirrored.Outlined.Chat) { text: String ->
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$whatsApp?text=${Uri.encode(text)}"))
        },
        Triple(R.string.contacts_send_sms, Icons.Outlined.Sms) { text: String ->
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + phones.joinToString(";"))).putExtra("sms_body", text)
        },
    )
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.invite_send_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body)
                channels.forEach { (label, icon, intentFor) ->
                    OutlinedButton(onClick = { send(intentFor) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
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
        confirmButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.contacts_not_now)) } },
    )
}
