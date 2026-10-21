package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode

enum class GroupCategory(val displayName: String) {
    TRIP("Trip"),
    HOME("Apartment / Home"),
    COUPLE("Couple"),
    OTHER("Other")
}

/** A group-scoped participant without an account. [id] starts with "guest_" and is never a user id. */
data class Guest(val id: String, val name: String) {
    companion object {
        const val ID_PREFIX = "guest_"
        fun isGuestId(id: String) = id.startsWith(ID_PREFIX)
    }
}

/**
 * [id] is client-generated (idempotency key). [currency] is fixed at creation; [createdBy] is set by the repository.
 * [joinToken]: the current shareable join link's token (`groupLinks/{token}`), null until a member creates one.
 */
data class Group(
    val id: String,
    val name: String,
    val category: GroupCategory = GroupCategory.OTHER,
    val currency: CurrencyCode = Currencies.default,
    val memberIds: List<String>,
    val createdBy: String = "",
    val guests: List<Guest> = emptyList(),
    val joinToken: String? = null
)
