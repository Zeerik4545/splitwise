package com.example.splitwise.data.contacts

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.text.Normalizer

/**
 * Reads the phone's contacts (needs READ_CONTACTS), sorted by name for the current locale. Phone-only rows are
 * always included, so a caller that can only invite by email filters `email != null` and knows how many it hid.
 */
suspend fun loadDeviceContacts(context: Context): List<DeviceContact> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val rows = LinkedHashMap<String, DeviceContact>()
    val hasEmail = HashSet<Long>()
    resolver.query(Email.CONTENT_URI, arrayOf(Email.CONTACT_ID, Email.DISPLAY_NAME_PRIMARY, Email.ADDRESS), null, null, null)?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val email = c.getString(2)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: continue
            hasEmail += id
            val key = "e:$id:$email"
            if (key !in rows) rows[key] = DeviceContact(key, c.getString(1)?.trim().orEmpty().ifEmpty { email }, email, null)
        }
    }
    val phoneColumns = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NORMALIZED_NUMBER, Phone.NUMBER)
    // Primary number first, so "first phone" is the one the user marked as default.
    resolver.query(Phone.CONTENT_URI, phoneColumns, null, null, "${Phone.IS_PRIMARY} DESC")?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val key = "p:$id"
            if (id in hasEmail || key in rows) continue
            // E.164 when the provider could normalize it, so a local "0300..." still carries its country code.
            val phone = dialable(c.getString(2) ?: c.getString(3).orEmpty()) ?: continue
            rows[key] = DeviceContact(key, c.getString(1)?.trim().orEmpty().ifEmpty { phone }, null, phone)
        }
    }
    val collator = Collator.getInstance()
    rows.values.sortedWith(compareBy(collator) { it.name })
}

/** Lowercase without accents: "José Müller" -> "jose muller". */
internal actual fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
