package com.example.splitwise.ui.expense.composer

// The composer's calendar arithmetic, in the device's time zone. Android: java.util.Calendar (minSdk 24 has no
// java.time); iOS: kotlinx-datetime.

/** The local calendar date of [millis] as UTC midnight (what DatePicker works in). */
expect fun localDateAsUtc(millis: Long): Long

/** A DatePicker UTC date at [keepTimeOf]'s local time of day. */
expect fun utcDateAsLocal(utcMillis: Long, keepTimeOf: Long): Long

/** Whether [a] and [b] fall on the same local calendar day. */
expect fun sameDay(a: Long, b: Long): Boolean

/** This time yesterday (one calendar day back, so the same wall-clock time across a DST change). */
expect fun thisTimeYesterday(): Long
