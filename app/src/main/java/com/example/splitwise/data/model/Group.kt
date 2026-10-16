package com.example.splitwise.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class GroupCategory(val displayName: String) {
    TRIP("Trip"),
    HOME("Apartment / Home"),
    COUPLE("Couple"),
    OTHER("Other")
}

@Serializable
data class Group(
    val id: String,
    val name: String,
    val category: GroupCategory = GroupCategory.OTHER,
    val memberIds: List<String>,
    val createdAt: Long = System.currentTimeMillis()
)
