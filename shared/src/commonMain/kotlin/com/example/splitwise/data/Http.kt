package com.example.splitwise.data

/**
 * The body of a GET to [url], with 3 s connect and read timeouts. Throws on any failure, an HTTP error status
 * included: HttpURLConnection on Android (blocking, so call it off the main thread), NSURLSession on iOS.
 */
expect suspend fun httpGet(url: String): String
