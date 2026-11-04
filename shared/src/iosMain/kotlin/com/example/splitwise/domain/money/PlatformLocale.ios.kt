package com.example.splitwise.domain.money

import platform.Foundation.NSLocale
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.currencyCode

actual typealias PlatformLocale = NSLocale

internal actual fun numberSymbols(locale: PlatformLocale): NumberSymbols {
    val f = NSNumberFormatter().apply {
        this.locale = locale
        numberStyle = NSNumberFormatterDecimalStyle
    }
    // Strings on iOS; the minus sign may carry a bidi mark before it (ar), so take its last character.
    return NumberSymbols(
        decimalSeparator = f.decimalSeparator.firstOrNull() ?: '.',
        groupingSeparator = f.groupingSeparator.firstOrNull() ?: ',',
        minusSign = f.minusSign.lastOrNull() ?: '-',
    )
}

internal actual fun currencySymbol(code: String, locale: PlatformLocale): String = NSNumberFormatter().apply {
    this.locale = locale
    numberStyle = NSNumberFormatterCurrencyStyle
    currencyCode = code
}.currencySymbol

internal actual fun regionCurrencyCode(region: String?): String? =
    if (region.isNullOrBlank()) null else NSLocale(localeIdentifier = "en_${region.uppercase()}").currencyCode
