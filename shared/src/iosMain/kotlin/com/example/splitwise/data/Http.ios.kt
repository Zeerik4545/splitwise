package com.example.splitwise.data

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual suspend fun httpGet(url: String): String = suspendCancellableCoroutine { cont ->
    val request = NSMutableURLRequest(NSURL.URLWithString(url) ?: throw IllegalArgumentException("Bad URL: $url"))
    request.setTimeoutInterval(3.0)
    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
        val status = (response as? NSHTTPURLResponse)?.statusCode ?: 0L
        // Like HttpURLConnection.getInputStream: a status of 400 or more is a failure.
        val body = data?.takeIf { error == null && status < 400 }?.let { NSString.create(it, NSUTF8StringEncoding) as String? }
        if (body != null) cont.resume(body) else cont.resumeWithException(IllegalStateException(error?.localizedDescription ?: "HTTP $status"))
    }
    cont.invokeOnCancellation { task.cancel() }
    task.resume()
}
