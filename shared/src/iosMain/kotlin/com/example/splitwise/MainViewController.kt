package com.example.splitwise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.domain.split.SplitEngine
import com.example.splitwise.domain.split.SplitMethod
import com.example.splitwise.domain.split.SplitResult
import platform.Foundation.NSLocale
import platform.Foundation.countryCode
import platform.Foundation.currentLocale

/** iosApp's root view controller (hosted by iosApp/iosApp/iOSApp.swift). Phase 1: a placeholder over the shared domain code. */
fun MainViewController() = ComposeUIViewController {
    val parsed = MoneyParser.parse("1,234.56", Currencies.USD, NSLocale(localeIdentifier = "en_US"))
    val split = (parsed as? MoneyParseResult.Ok)?.let { SplitEngine.allocate(it.money, SplitMethod.Equal(listOf("ali", "sara", "zara"))) }
    val lines = listOf(
        "OweOrbit",
        "Parsed: $parsed",
        "Split three ways: " + ((split as? SplitResult.Allocated)?.shares?.joinToString { "${it.memberId} ${it.amount.minorUnits}" } ?: "$split"),
        "Device currency: ${Currencies.forCountry(NSLocale.currentLocale.countryCode) ?: Currencies.default}",
    )
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                lines.forEach { Text(it) }
            }
        }
    }
}
