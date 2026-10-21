package com.example.splitwise.ui.main

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import com.example.splitwise.data.contacts.DeviceContact
import com.example.splitwise.data.model.Group
import com.example.splitwise.ui.contacts.ContactPickerDialog
import com.example.splitwise.ui.join.joinShareText
import com.example.splitwise.ui.join.shareText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Group detail's "Add from contacts": picked emails are invited; contacts with only a phone number get the
 * group's join link by WhatsApp (one person with an international number) or a text message.
 * [scope] must outlive this dialog (the host's), so invites finish after it closes.
 */
@Composable
internal fun AddFromContacts(group: Group, actions: GroupMemberActions, scope: CoroutineScope, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var phoneOnly by remember { mutableStateOf<List<DeviceContact>?>(null) }
    val toText = phoneOnly
    if (toText == null) {
        ContactPickerDialog(
            title = stringResource(R.string.contacts_title_group, group.name),
            includePhoneOnly = true,
            onDismiss = onDismiss,
            onPicked = { picked ->
                val (withEmail, withPhone) = picked.partition { it.email != null }
                if (withEmail.isNotEmpty()) scope.launch {
                    val results = withEmail.map { actions.invite(it.email!!) }
                    val invited = results.count { it.isSuccess }
                    actions.showMessage(
                        if (invited > 0) resources.getQuantityString(R.plurals.contacts_invited, invited, invited)
                        else results.first().exceptionOrNull()?.message ?: resources.getString(R.string.error_unknown),
                    )
                }
                if (withPhone.isEmpty()) onDismiss() else phoneOnly = withPhone
            },
        )
        return
    }

    fun send(intentFor: (String) -> Intent) {
        onDismiss()
        scope.launch {
            actions.joinLink().fold(
                onSuccess = { url ->
                    val text = joinShareText(context, group.name, url)
                    try {
                        context.startActivity(intentFor(text))
                    } catch (_: ActivityNotFoundException) {
                        shareText(context, text) // no WhatsApp / SMS app: let the user pick one
                    }
                },
                onFailure = { actions.showMessage(it.message ?: resources.getString(R.string.error_unknown)) },
            )
        }
    }
    // wa.me needs the international number; a number the phone couldn't normalise has no "+".
    val whatsApp = toText.singleOrNull()?.phone?.takeIf { it.startsWith("+") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.contacts_send_link_title)) },
        text = {
            Text(
                toText.singleOrNull()?.let { stringResource(R.string.contacts_send_link_one, it.name, group.name) }
                    ?: pluralStringResource(R.plurals.contacts_send_link_many, toText.size, toText.size, group.name),
            )
        },
        confirmButton = {
            if (whatsApp != null) {
                TextButton(onClick = {
                    send { Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${whatsApp.removePrefix("+")}?text=${Uri.encode(it)}")) }
                }) { Text(stringResource(R.string.contacts_send_whatsapp)) }
            }
            TextButton(onClick = {
                send { Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + toText.joinToString(";") { c -> c.phone.orEmpty() })).putExtra("sms_body", it) }
            }) { Text(stringResource(R.string.contacts_send_sms)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.contacts_not_now)) } },
    )
}
