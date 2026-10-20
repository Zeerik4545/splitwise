package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode

enum class GroupCategory(val displayName: String) {
    TRIP("Trip"),
    HOME("Apartment / Home"),
    COUPLE("Couple"),
    OTHER("Other")
}

/** [id] is client-generated (idempotency key). [currency] is fixed at creation; [createdBy] is set by the repository. */
data class Group(
    val id: String,
    val name: String,
    val category: GroupCategory = GroupCategory.OTHER,
    val currency: CurrencyCode = Currencies.default,
    val memberIds: List<String>,
    val createdBy: String = ""
)
