package com.example.splitwise.data

import android.telephony.PhoneNumberUtils
import java.security.MessageDigest
import java.util.Locale

internal actual fun defaultCountry(): String = Locale.getDefault().country

internal actual fun nationalToE164(number: String, countryIso: String): String? = PhoneNumberUtils.formatNumberToE164(number, countryIso)

actual fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
