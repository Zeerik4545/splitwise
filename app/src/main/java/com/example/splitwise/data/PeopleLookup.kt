package com.example.splitwise.data

import android.telephony.PhoneNumberUtils
import com.example.splitwise.data.contacts.dialable
import java.security.MessageDigest
import java.util.Locale

/** Thrown when saving a phone number another account already uses (its `userLookup` doc exists). */
class PhoneTakenException : Exception("This number is already used by another account.")

/**
 * Finding registered people by phone (docs/FIRESTORE_SCHEMA.md "Phone lookup"): E.164 normalisation and the
 * `userLookup/{key}` document id. The number itself only ever sits in the owner's private doc.
 */
object PhoneNumbers {
    /** The device's country (mobile network, then SIM, then language region); SplitwiseApp sets it at start-up. */
    @Volatile var country: String = Locale.getDefault().country

    private val E164 = Regex("\\+[1-9][0-9]{6,14}")

    /**
     * True when a typed query is a phone number rather than a name or email: only phone characters, with at least
     * [minDigits] digits (searching waits for a whole number; a form field can call a short one invalid).
     */
    fun looksLikePhone(query: String, minDigits: Int = 7): Boolean {
        val q = query.trim()
        return q.all { it.isDigit() || it in " +-()." } && q.count(Char::isDigit) >= maxOf(minDigits, 1)
    }

    /**
     * [raw] as E.164 ("+923001234567"), or null when it isn't a plausible number. A number typed with "+" is kept
     * as is; a national one ("0300 1234567") gets [country]'s calling code from [national] (Android's
     * PhoneNumberUtils, which also rejects numbers that can't exist there).
     */
    fun toE164(
        raw: String,
        country: String = this.country,
        national: (number: String, countryIso: String) -> String? = PhoneNumberUtils::formatNumberToE164,
    ): String? {
        val number = dialable(raw) ?: return null
        val e164 = if (number.startsWith("+")) number else country.takeIf { it.isNotBlank() }?.let { national(number, it.uppercase(Locale.ROOT)) }
        return e164?.takeIf(E164::matches)
    }

    /** `userLookup` doc id: "p_" + lowercase hex SHA-256 of [e164], exactly what the rules compute from the private doc. */
    fun lookupKey(e164: String): String =
        "p_" + MessageDigest.getInstance("SHA-256").digest(e164.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** "sara.malik@test.dev" -> "s•••@test.dev": enough to recognise someone found by phone without showing their address. */
fun maskEmail(email: String): String {
    val at = email.lastIndexOf('@')
    if (at < 1) return "•••"
    return email.take(1) + "•••" + email.substring(at)
}
