package com.example.splitwise

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationKeysTest {
    // Every key in NavigationKeys.kt. A key added there must be added here and to NavKeys.
    private val keys: List<NavKey> = listOf(
        SignIn, CreateAccount, ForgotPassword("a@b.co"),
        Overview, GroupsAndPeople, Activity, Account,
        GroupDetail("g"), PersonDetail("p"), GroupSettings("g", atMembers = true), GroupBalances("g"), NewGroup,
        ExpenseComposer(expenseId = "e", groupId = "g", personId = "p", retryOf = "r"), ExpenseDetail("e"),
        Search, AccountProfile, AccountCurrency, AccountAppearance, AccountSecurity, AccountPrivacy,
        RecordPayment(fromId = "a", toId = "b", currency = "USD", groupId = "g", personId = "p"),
        SettlementDetail("s"), SettleUpWith("p"),
    )

    @Test
    fun everyKey_roundTripsThroughTheBackStackConfiguration() {
        // NavKeys' polymorphic module, through Json: a SavedState is an android.os.Bundle, which host tests don't have.
        val json = Json { serializersModule = NavKeys.serializersModule }
        val serializer = PolymorphicSerializer(NavKey::class)
        for (key in keys) assertEquals(key, json.decodeFromString(serializer, json.encodeToString(serializer, key)))
        assertEquals(23, keys.map { it::class }.toSet().size)
    }
}
