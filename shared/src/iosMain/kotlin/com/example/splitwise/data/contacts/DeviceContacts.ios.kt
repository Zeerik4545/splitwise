package com.example.splitwise.data.contacts

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Contacts.CNContact
import platform.Contacts.CNContactEmailAddressesKey
import platform.Contacts.CNContactFetchRequest
import platform.Contacts.CNContactFormatter
import platform.Contacts.CNContactFormatterStyle
import platform.Contacts.CNContactPhoneNumbersKey
import platform.Contacts.CNContactStore
import platform.Contacts.CNLabeledValue
import platform.Contacts.CNPhoneNumber
import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.localizedCompare

/**
 * Reads the phone's contacts (needs Contacts access), sorted by name for the current locale, the way the Android
 * version does: one row per (contact, email), then one row with the first phone number of each contact without one.
 */
@OptIn(ExperimentalForeignApi::class)
suspend fun loadDeviceContacts(): List<DeviceContact> = withContext(Dispatchers.IO) {
    val keys = listOf(
        CNContactEmailAddressesKey,
        CNContactPhoneNumbersKey,
        CNContactFormatter.descriptorForRequiredKeysForStyle(CNContactFormatterStyle.CNContactFormatterStyleFullName),
    )
    val emailRows = LinkedHashMap<String, DeviceContact>()
    val phoneRows = ArrayList<DeviceContact>()
    CNContactStore().enumerateContactsWithFetchRequest(CNContactFetchRequest(keysToFetch = keys), error = null) { contact: CNContact?, _ ->
        if (contact == null) return@enumerateContactsWithFetchRequest
        val id = contact.identifier
        val name = CNContactFormatter.stringFromContact(contact, CNContactFormatterStyle.CNContactFormatterStyleFullName)?.trim().orEmpty()
        val emails = contact.emailAddresses.mapNotNull { (it as? CNLabeledValue)?.value as? String }
            .mapNotNull { it.trim().lowercase().takeIf { e -> e.isNotEmpty() } }
        emails.forEach { email ->
            val key = "e:$id:$email"
            if (key !in emailRows) emailRows[key] = DeviceContact(key, name.ifEmpty { email }, email, null)
        }
        if (emails.isEmpty()) {
            val phone = contact.phoneNumbers.firstNotNullOfOrNull { ((it as? CNLabeledValue)?.value as? CNPhoneNumber)?.stringValue?.let(::dialable) }
            if (phone != null) phoneRows += DeviceContact("p:$id", name.ifEmpty { phone }, null, phone)
        }
    }
    @Suppress("CAST_NEVER_SUCCEEDS")
    (emailRows.values + phoneRows).sortedWith { a, b -> (a.name as NSString).localizedCompare(b.name).toInt() }
}

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun fold(s: String): String = (s as NSString).decomposedStringWithCanonicalMapping.replace(Regex("\\p{Mn}+"), "").lowercase()
