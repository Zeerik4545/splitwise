package com.example.splitwise.data.contacts

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.text.Normalizer

/**
 * One pickable address from the phone's contacts: one row per (contact, email), or, for a contact with no
 * email, one row with its first phone number. Exactly one of [email] and [phone] is set.
 */
data class DeviceContact(
    val key: String,
    val name: String,
    /** Lowercased and trimmed. */
    val email: String?,
    /** Digits only, with a leading + kept when the contact had one: ready for dialing, SMS or WhatsApp. */
    val phone: String?,
)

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

/** "+92 (300) 123-4567" -> "+923001234567"; null when there are no digits. */
internal fun dialable(raw: String): String? {
    val digits = raw.filter { it in '0'..'9' }
    if (digits.isEmpty()) return null
    return if (raw.trimStart().startsWith("+")) "+$digits" else digits
}

/**
 * Contacts matching [query]: every word must appear in the name or email, ignoring case and accents. A query of
 * only phone characters ("0300 12", "+92-300") matches phone digits instead; leading zeros are dropped so a
 * national "0300..." finds "+92300...".
 */
fun filterContacts(contacts: List<DeviceContact>, query: String): List<DeviceContact> {
    val q = fold(query.trim())
    if (q.isEmpty()) return contacts
    if (q.all { it.isDigit() || it in " +-()." }) {
        // ponytail: substring on digits; a "+92..." query won't find a number stored only as "0300...". Use libphonenumber if that matters.
        val digits = q.filter { it in '0'..'9' }.trimStart('0')
        if (digits.isNotEmpty()) return contacts.filter { it.phone?.contains(digits) == true }
    }
    val words = q.split(' ').filter { it.isNotEmpty() }
    return contacts.filter { c ->
        val haystack = fold(c.name) + " " + c.email.orEmpty()
        words.all { it in haystack }
    }
}

/** Lowercase without accents: "José Müller" -> "jose muller". */
private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
