package com.example.splitwise.data.email

import com.example.splitwise.domain.email.PopularMailDomains
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

enum class MailDomainStatus { OK, NO_DOMAIN, NO_MAIL, UNKNOWN }

/**
 * Asks public DNS-over-HTTPS whether a domain exists and has mail servers (MX). Only the domain
 * leaves the device, never the address. Answers are cached for the process; failures are not.
 */
object MailDomainChecker {
    private val cache = ConcurrentHashMap<String, MailDomainStatus>()

    suspend fun check(domain: String): MailDomainStatus {
        if (domain in PopularMailDomains) return MailDomainStatus.OK
        cache[domain]?.let { return it }
        val status = withContext(Dispatchers.IO) {
            runCatching { parseMxResponse(fetch(domain)) }.getOrDefault(MailDomainStatus.UNKNOWN)
        }
        if (status != MailDomainStatus.UNKNOWN) cache[domain] = status
        return status
    }

    private fun fetch(domain: String): String {
        val url = URL("https://dns.google/resolve?name=${URLEncoder.encode(domain, "UTF-8")}&type=MX")
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 3_000
        connection.readTimeout = 3_000
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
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
