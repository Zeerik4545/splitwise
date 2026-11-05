package com.example.splitwise.data

internal actual fun log(level: LogLevel, tag: String, message: String, error: Throwable?) {
    println("${level.name[0]}/$tag: $message" + (error?.let { "\n$it" } ?: ""))
}
