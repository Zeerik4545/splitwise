package com.example.splitwise.ui.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.telephony.PhoneNumberUtils
import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.splitwise.data.contacts.DeviceContact
import com.example.splitwise.data.contacts.loadDeviceContacts
import java.util.Locale

@Composable
actual fun rememberDeviceContacts(): DeviceContactsState {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    // Not saveable: access can be revoked while we're away.
    var access by remember { mutableStateOf(if (granted()) ContactsAccess.Granted else ContactsAccess.Ask) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        access = if (it) ContactsAccess.Granted else ContactsAccess.Denied
    }
    // Back from Settings with Contacts now allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (access != ContactsAccess.Granted && granted()) access = ContactsAccess.Granted }
    var all by remember { mutableStateOf<List<DeviceContact>?>(null) }
    LaunchedEffect(access) { if (access == ContactsAccess.Granted) all = loadDeviceContacts(context) }
    return DeviceContactsState(access, all) { launcher.launch(Manifest.permission.READ_CONTACTS) }
}

actual fun phoneForDisplay(phone: String): String {
    val formatted = PhoneNumberUtils.formatNumber(phone, Locale.getDefault().country) ?: phone
    return BidiFormatter.getInstance().unicodeWrap(formatted, TextDirectionHeuristics.LTR)
}
