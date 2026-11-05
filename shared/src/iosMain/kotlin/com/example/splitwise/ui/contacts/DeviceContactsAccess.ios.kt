package com.example.splitwise.ui.contacts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.splitwise.data.contacts.DeviceContact
import com.example.splitwise.data.defaultCountry
import com.example.splitwise.iosBridges
import com.example.splitwise.data.contacts.loadDeviceContacts
import platform.Contacts.CNAuthorizationStatusDenied
import platform.Contacts.CNAuthorizationStatusNotDetermined
import platform.Contacts.CNAuthorizationStatusRestricted
import platform.Contacts.CNContactStore
import platform.Contacts.CNEntityType
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleLanguageDirectionRightToLeft
import platform.Foundation.characterDirectionForLanguage
import platform.Foundation.currentLocale
import platform.Foundation.languageCode
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// Unlike Android, iOS tells a denial apart from "not asked yet", so a denied picker opens on the way to Settings.
private fun currentAccess(): ContactsAccess = when (CNContactStore.authorizationStatusForEntityType(CNEntityType.CNEntityTypeContacts)) {
    CNAuthorizationStatusNotDetermined -> ContactsAccess.Ask
    CNAuthorizationStatusDenied, CNAuthorizationStatusRestricted -> ContactsAccess.Denied
    else -> ContactsAccess.Granted // authorized, or limited to the contacts the user chose (iOS 18)
}

@Composable
actual fun rememberDeviceContacts(): DeviceContactsState {
    var access by remember { mutableStateOf(currentAccess()) }
    // Back from Settings with Contacts now allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (access != ContactsAccess.Granted) access = currentAccess() }
    var all by remember { mutableStateOf<List<DeviceContact>?>(null) }
    LaunchedEffect(access) { if (access == ContactsAccess.Granted) all = loadDeviceContacts() }
    return DeviceContactsState(access, all) {
        CNContactStore().requestAccessForEntityType(CNEntityType.CNEntityTypeContacts) { granted, _ ->
            dispatch_async(dispatch_get_main_queue()) { access = if (granted) ContactsAccess.Granted else ContactsAccess.Denied }
        }
    }
}

// Grouped by PhoneNumberKit (Android: PhoneNumberUtils.formatNumber, in the original format) for the device's country.
// The bidi wrap is what Android's BidiFormatter adds for an LTR string in an RTL locale (RLM, LRE … PDF, RLM), and
// nothing in an LTR one.
actual fun phoneForDisplay(phone: String): String {
    val formatted = iosBridges?.formatPhone(phone, defaultCountry()) ?: phone
    val language = NSLocale.currentLocale.languageCode
    val rtl = NSLocale.characterDirectionForLanguage(language) == NSLocaleLanguageDirectionRightToLeft
    return if (rtl) "‏‪$formatted‬‏" else formatted
}
