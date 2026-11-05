package com.example.splitwise.data.contacts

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
internal expect fun fold(s: String): String
