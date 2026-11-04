package com.example.splitwise

import com.example.splitwise.domain.activity.PlatformTimeZone
import com.example.splitwise.domain.money.PlatformLocale
import java.util.Locale
import java.util.TimeZone

actual fun testLocale(tag: String): PlatformLocale = Locale.forLanguageTag(tag)

actual fun testTimeZone(id: String): PlatformTimeZone = TimeZone.getTimeZone(id)
