package com.example.splitwise

import com.example.splitwise.domain.activity.PlatformTimeZone
import com.example.splitwise.domain.money.PlatformLocale

/** A platform locale for a BCP 47 tag such as "de-DE". */
expect fun testLocale(tag: String): PlatformLocale

/** A platform time zone for an IANA id such as "Asia/Karachi". */
expect fun testTimeZone(id: String): PlatformTimeZone
