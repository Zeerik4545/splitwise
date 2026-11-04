package com.example.splitwise.data

import java.net.HttpURLConnection
import java.net.URL

actual suspend fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 3_000
    connection.readTimeout = 3_000
    return try {
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
