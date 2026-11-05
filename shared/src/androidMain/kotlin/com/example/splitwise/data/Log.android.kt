package com.example.splitwise.data

import android.util.Log

internal actual fun log(level: LogLevel, tag: String, message: String, error: Throwable?) {
    when (level) {
        LogLevel.INFO -> if (error == null) Log.i(tag, message) else Log.i(tag, message, error)
        LogLevel.WARN -> if (error == null) Log.w(tag, message) else Log.w(tag, message, error)
        LogLevel.ERROR -> if (error == null) Log.e(tag, message) else Log.e(tag, message, error)
    }
}
