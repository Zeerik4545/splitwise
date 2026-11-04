package com.example.splitwise.domain.money

/** java.util.Locale on Android, NSLocale on iOS: the UI locale that [MoneyParser] reads separators and symbols from. */
expect class PlatformLocale

/** The number symbols [MoneyParser] needs (java.text.DecimalFormatSymbols on Android). */
internal class NumberSymbols(val decimalSeparator: Char, val groupingSeparator: Char, val minusSign: Char)

internal expect fun numberSymbols(locale: PlatformLocale): NumberSymbols

/** [code]'s symbol as [locale] writes it, e.g. "$" for USD in en-US. */
internal expect fun currencySymbol(code: String, locale: PlatformLocale): String

/** The ISO 4217 code of the currency of [region] (an ISO 3166 code, any case). Null or a throw when there's none. */
internal expect fun regionCurrencyCode(region: String?): String?
