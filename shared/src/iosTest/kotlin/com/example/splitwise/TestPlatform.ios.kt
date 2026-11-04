package com.example.splitwise

import com.example.splitwise.domain.activity.PlatformTimeZone
import com.example.splitwise.domain.activity.asPlatform
import com.example.splitwise.domain.money.PlatformLocale
import kotlinx.datetime.TimeZone
import platform.Foundation.NSLocale

actual fun testLocale(tag: String): PlatformLocale = NSLocale(localeIdentifier = tag.replace('-', '_'))

actual fun testTimeZone(id: String): PlatformTimeZone = TimeZone.of(id).asPlatform()
