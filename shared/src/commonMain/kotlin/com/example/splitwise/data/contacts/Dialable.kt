package com.example.splitwise.data.contacts

/** "+92 (300) 123-4567" -> "+923001234567"; null when there are no digits. */
fun dialable(raw: String): String? {
    val digits = raw.filter { it in '0'..'9' }
    if (digits.isEmpty()) return null
    return if (raw.trimStart().startsWith("+")) "+$digits" else digits
}
