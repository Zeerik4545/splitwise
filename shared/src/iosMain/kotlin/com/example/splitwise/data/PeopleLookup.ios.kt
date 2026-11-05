package com.example.splitwise.data

import com.example.splitwise.iosBridges
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSLocale
import platform.Foundation.countryCode
import platform.Foundation.currentLocale

internal actual fun defaultCountry(): String = NSLocale.currentLocale.countryCode.orEmpty()

// PhoneNumberKit, from the Swift app (MainViewController's IosBridges); validates like Android's PhoneNumberUtils.
internal actual fun nationalToE164(number: String, countryIso: String): String? = iosBridges?.nationalToE164(number, countryIso)

@OptIn(ExperimentalForeignApi::class)
actual fun sha256Hex(text: String): String {
    val bytes = text.encodeToByteArray()
    return memScoped {
        val digest = allocArray<UByteVar>(CC_SHA256_DIGEST_LENGTH)
        bytes.usePinned { CC_SHA256(if (bytes.isEmpty()) null else it.addressOf(0), bytes.size.toUInt(), digest) }
        (0 until CC_SHA256_DIGEST_LENGTH).joinToString("") { digest[it].toString(16).padStart(2, '0') }
    }
}
