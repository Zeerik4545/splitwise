package com.example.splitwise

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

// Auth flow (own back stack, shown only while signed out).
@Serializable data object SignIn : NavKey

@Serializable data object CreateAccount : NavKey

@Serializable data class ForgotPassword(val email: String = "") : NavKey

// Signed-in app shell (M2). Top-level destinations each keep their own back stack.
@Serializable data object Overview : NavKey

@Serializable data object GroupsAndPeople : NavKey

@Serializable data object Activity : NavKey

@Serializable data object Account : NavKey

// Detail routes carry stable IDs so they survive process death and can be deep-linked later.
@Serializable data class GroupDetail(val groupId: String) : NavKey

@Serializable data class PersonDetail(val personId: String) : NavKey

/** A group's name, members, invite link and leaving. [atMembers]: open scrolled to the members ("N people"). */
@Serializable data class GroupSettings(val groupId: String, val atMembers: Boolean = false) : NavKey

/** A group's full summary: the user's position, who owes whom, who spent how much. */
@Serializable data class GroupBalances(val groupId: String) : NavKey

// M4: full-screen group composer (create). Opened from Groups & People / Overview.
@Serializable data object NewGroup : NavKey

// M5: expenses. Composer creates (expenseId == null, optional group/person context) or edits (expenseId set).
@Serializable data class ExpenseComposer(
    val expenseId: String? = null,
    val groupId: String? = null,
    val personId: String? = null,
    /** M8: reopen a create the server rejected (its draft and id) for "Edit and retry". */
    val retryOf: String? = null,
) : NavKey

@Serializable data class ExpenseDetail(val expenseId: String) : NavKey

// ---- M7 ----
@Serializable data object Search : NavKey

// ---- M9 ----: Account hub sub-screens (pushed on the Account tab's stack).
@Serializable data object AccountProfile : NavKey

@Serializable data object AccountCurrency : NavKey

@Serializable data object AccountAppearance : NavKey

@Serializable data object AccountSecurity : NavKey

@Serializable data object AccountPrivacy : NavKey

// ---- M6: settlements ----
// Record a payment against one debt (from/to/currency; groupId null = direct). Without a debt it lists
// what the user can settle, within [groupId] or with [personId] when given.
@Serializable data class RecordPayment(
    val fromId: String? = null,
    val toId: String? = null,
    val currency: String? = null,
    val groupId: String? = null,
    val personId: String? = null,
) : NavKey

@Serializable data class SettlementDetail(val settlementId: String) : NavKey

/** "Settle up with" a person everywhere: one payment per group and direct debt between you, recorded together. */
@Serializable data class SettleUpWith(val personId: String) : NavKey

/**
 * How every back stack saves its keys (rememberNavBackStack). iOS has no reflection, so each key above must be listed
 * here: a missing one only fails when its stack is saved. NavigationKeysTest round-trips each one.
 */
val NavKeys = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(SignIn::class)
            subclass(CreateAccount::class)
            subclass(ForgotPassword::class)
            subclass(Overview::class)
            subclass(GroupsAndPeople::class)
            subclass(Activity::class)
            subclass(Account::class)
            subclass(GroupDetail::class)
            subclass(PersonDetail::class)
            subclass(GroupSettings::class)
            subclass(GroupBalances::class)
            subclass(NewGroup::class)
            subclass(ExpenseComposer::class)
            subclass(ExpenseDetail::class)
            subclass(Search::class)
            subclass(AccountProfile::class)
            subclass(AccountCurrency::class)
            subclass(AccountAppearance::class)
            subclass(AccountSecurity::class)
            subclass(AccountPrivacy::class)
            subclass(RecordPayment::class)
            subclass(SettlementDetail::class)
            subclass(SettleUpWith::class)
        }
    }
}
