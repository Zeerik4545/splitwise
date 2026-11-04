package com.example.splitwise.data

import com.example.splitwise.data.email.formEncode
import java.net.URLEncoder
import kotlin.test.Test
import kotlin.test.assertEquals

/** JVM only: the common replacements for java.net.URI and URLEncoder (Phase 2, docs/IOS_PORT.md) answer as they did. */
class JvmParityTest {

    private val token = "AbCdEfGhIjKlMnOpQrSt"

    /** JoinLinks.tokenFrom before the move to common code. */
    private fun reference(link: String?): String? {
        val uri = runCatching { java.net.URI(link?.trim().orEmpty()) }.getOrNull() ?: return null
        val path = uri.path.orEmpty()
        if (!"https".equals(uri.scheme, ignoreCase = true) ||
            listOf("splitwise-9d8c08.web.app", "splitwise-9d8c08.firebaseapp.com").none { it.equals(uri.host, ignoreCase = true) }
        ) return null
        if (!path.startsWith("/join/")) return null
        return path.removePrefix("/join/").removeSuffix("/").takeIf(JoinLinks::isToken)
    }

    @Test
    fun tokenFrom_matchesJavaNetUri() {
        val host = "splitwise-9d8c08.web.app"
        listOf(
            null, "", " ", "not a url", "join/$token", "/join/$token", "mailto:a@b.c", "https:/join/$token", "https:join/$token",
            "https://$host/join/$token", "https://splitwise-9d8c08.firebaseapp.com/join/$token", "HTTPS://${host.uppercase()}/join/$token",
            "https://$host/join/$token/", "https://$host/join/$token?utm_source=whatsapp", "https://$host/join/$token#x",
            "https://$host/join/$token?a=1#b/c", "  https://$host/join/$token  ", "\thttps://$host/join/$token\n",
            "https://user@$host/join/$token", "https://$host:443/join/$token", "https://user:pw@$host:8443/join/$token",
            "http://$host/join/$token", "ftp://$host/join/$token", "https://evil.example.com/join/$token",
            "https://$host.evil.com/join/$token", "https://evil.com/$host/join/$token", "https://evil.com#@$host/join/$token",
            "https://evil.com?@$host/join/$token", "https://$host/joinx/$token", "https://$host/join/", "https://$host/join/short",
            "https://$host/join/$token/extra", "https://$host/join/$token-x", "https://$host/join/../groups/$token",
            "https://$host/join/" + "a".repeat(65), "https://$host/join/$token x", "https://$host/join/<$token>",
            "https://$host//join/$token", "https://$host/JOIN/$token", "https://$host?/join/$token", "https://$host#/join/$token",
        ).forEach { assertEquals(reference(it), JoinLinks.tokenFrom(it), "$it") }
    }

    @Test
    fun formEncode_matchesUrlEncoder() {
        listOf("", "gmail.com", "company.pk", "a b", "x+y/z?&=#%", "bücher.de", "例え.jp", "~!'()*-._", "emoji😀.io")
            .forEach { assertEquals(URLEncoder.encode(it, "UTF-8"), formEncode(it), it) }
    }
}
