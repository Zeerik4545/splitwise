package com.example.splitwise.domain.money

import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale

actual typealias PlatformLocale = Locale

internal actual fun numberSymbols(locale: PlatformLocale): NumberSymbols =
    DecimalFormatSymbols.getInstance(locale).let { NumberSymbols(it.decimalSeparator, it.groupingSeparator, it.minusSign) }

internal actual fun currencySymbol(code: String, locale: PlatformLocale): String = Currency.getInstance(code).getSymbol(locale)

internal actual fun regionCurrencyCode(region: String?): String? =
    Currency.getInstance(Locale.Builder().setRegion(region).build()).currencyCode
