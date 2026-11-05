package com.example.splitwise.data

enum class LogLevel { INFO, WARN, ERROR }

/** android.util.Log on Android (Log.i / Log.w / Log.e, with [error] when given); the console on iOS. */
internal expect fun log(level: LogLevel, tag: String, message: String, error: Throwable? = null)
