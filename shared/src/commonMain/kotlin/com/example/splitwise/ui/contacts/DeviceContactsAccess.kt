package com.example.splitwise.ui.contacts

import androidx.compose.runtime.Composable
import com.example.splitwise.data.contacts.DeviceContact

enum class ContactsAccess { Ask, Granted, Denied }

/** Contacts [access] and, once granted, the phone's [contacts] (null while loading). [ask] shows the system prompt. */
class DeviceContactsState(val access: ContactsAccess, val contacts: List<DeviceContact>?, val ask: () -> Unit)

/**
 * Contacts access for a picker: re-checked on every fresh composition and on resume, since it can change in Settings.
 * Android: READ_CONTACTS and the ContentResolver; iOS: CNContactStore.
 */
@Composable
expect fun rememberDeviceContacts(): DeviceContactsState

/** "+923001234567" -> "+92 300 1234567", kept left-to-right inside RTL text so the digits don't reorder. */
expect fun phoneForDisplay(phone: String): String
