package com.example.splitwise.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Member(
    val id: String,
    val name: String,
    val email: String = "",
    val avatarColorHex: Long = 0xFF1CC29F,
    val isCurrentUser: Boolean = false,
    val friendIds: List<String> = emptyList(),
    /** True for a group [Guest] shown alongside members (no account). */
    val isGuest: Boolean = false,
    /** M9: ISO code of the user's preferred currency; null = not chosen (the location-based Currencies.default). Read via `preferredCurrency`. */
    val defaultCurrency: String? = null,
    /** M9: an account-deletion tombstone ("Deleted user"). Kept for names in shared history; never offered as a pick. */
    val deleted: Boolean = false
) {
    val initials: String
        get() = name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .map { it.first().uppercase() }
            .joinToString("")
            .ifEmpty { "?" }
}
