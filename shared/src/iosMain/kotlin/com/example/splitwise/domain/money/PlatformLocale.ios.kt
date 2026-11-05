package com.example.splitwise.domain.money

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.Foundation.NSCurrentLocaleDidChangeNotification
import platform.Foundation.NSLocale
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.currencyCode

actual typealias PlatformLocale = NSLocale

private val formattersLock = SynchronizedObject()

// ponytail: only emptied when the user's locale settings change; the keys in use are a few locales × the currencies
// shown × a handful of styles. The clear also covers a changed setting (e.g. 24-hour time) that the NSLocale key's
// isEqual: might not see.
private val formatters = HashMap<List<Any>, Any>().also { cache ->
    NSNotificationCenter.defaultCenter.addObserverForName(NSCurrentLocaleDidChangeNotification, `object` = null, queue = null) {
        synchronized(formattersLock) { cache.clear() }
    }
}

/**
 * One formatter per distinct [key], made by [make] the first time. Allocating NSNumberFormatter/NSDateFormatter per call
 * is slow in scrolling lists. The key holds everything the formatter depends on (the NSLocale itself, the currency,
 * the style, the time zone). Formatting is thread-safe, mutating is not: never change a formatter this returns.
 */
@Suppress("UNCHECKED_CAST")
internal fun <T : Any> cachedFormatter(vararg key: Any, make: () -> T): T =
    synchronized(formattersLock) { formatters.getOrPut(key.toList(), make) as T }

/** Decimal style, nothing else set: the locale's symbols, and Formatters.percent. */
internal fun decimalFormatter(locale: NSLocale): NSNumberFormatter = cachedFormatter("decimal", locale) {
    NSNumberFormatter().apply {
        this.locale = locale
        numberStyle = NSNumberFormatterDecimalStyle
    }
}

internal actual fun numberSymbols(locale: PlatformLocale): NumberSymbols {
    val f = decimalFormatter(locale)
    // Strings on iOS; the minus sign may carry a bidi mark before it (ar), so take its last character.
    return NumberSymbols(
        decimalSeparator = f.decimalSeparator.firstOrNull() ?: '.',
        groupingSeparator = f.groupingSeparator.firstOrNull() ?: ',',
        minusSign = f.minusSign.lastOrNull() ?: '-',
    )
}

internal actual fun currencySymbol(code: String, locale: PlatformLocale): String = cachedFormatter("currency", locale, code) {
    NSNumberFormatter().apply {
        this.locale = locale
        numberStyle = NSNumberFormatterCurrencyStyle
        currencyCode = code
    }
}.currencySymbol

internal actual fun regionCurrencyCode(region: String?): String? =
    if (region.isNullOrBlank()) null else NSLocale(localeIdentifier = "en_${region.uppercase()}").currencyCode
