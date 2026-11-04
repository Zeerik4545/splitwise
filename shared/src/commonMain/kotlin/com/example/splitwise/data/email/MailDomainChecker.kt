package com.example.splitwise.data.email

import com.example.splitwise.data.httpGet
import com.example.splitwise.domain.email.PopularMailDomains
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class MailDomainStatus { OK, NO_DOMAIN, NO_MAIL, UNKNOWN }

/**
 * Asks public DNS-over-HTTPS whether a domain exists and has mail servers (MX). Only the domain
 * leaves the device, never the address. Answers are cached for the process; failures are not.
 */
object MailDomainChecker {
    private val lock = SynchronizedObject()
    private val cache = HashMap<String, MailDomainStatus>()

    suspend fun check(domain: String): MailDomainStatus {
        if (domain in PopularMailDomains) return MailDomainStatus.OK
        synchronized(lock) { cache[domain] }?.let { return it }
        val status = withContext(Dispatchers.IO) {
            runCatching { parseMxResponse(httpGet("https://dns.google/resolve?name=${formEncode(domain)}&type=MX")) }
                .getOrDefault(MailDomainStatus.UNKNOWN)
        }
        if (status != MailDomainStatus.UNKNOWN) synchronized(lock) { cache[domain] = status }
        return status
    }
}

/** What java.net.URLEncoder.encode(s, "UTF-8") gives: letters, digits and `.-*_` as is, space as +, other UTF-8 bytes as %XX. */
internal fun formEncode(s: String): String = buildString {
    for (byte in s.encodeToByteArray()) {
        val b = byte.toInt() and 0xFF
        val c = b.toChar()
        when {
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
            c == ' ' -> append('+')
            else -> append('%').append(b.toString(16).uppercase().padStart(2, '0'))
        }
    }
}

/** Reads a dns.google JSON answer: Status 3 is NXDOMAIN, type 15 answers are MX records. */
internal fun parseMxResponse(json: String): MailDomainStatus {
    val root = Json.parseToJsonElement(json).jsonObject
    return when (root["Status"]?.jsonPrimitive?.intOrNull) {
        0 -> {
            val mx = root["Answer"]?.jsonArray.orEmpty().map { it.jsonObject }.filter { it["type"]?.jsonPrimitive?.intOrNull == 15 }
            // A "null MX" (0 .) is the domain saying it takes no mail.
            if (mx.any { it["data"]?.jsonPrimitive?.content != "0 ." }) MailDomainStatus.OK else MailDomainStatus.NO_MAIL
        }
        3 -> MailDomainStatus.NO_DOMAIN
        else -> MailDomainStatus.UNKNOWN
    }
}
