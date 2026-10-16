package com.example.splitwise.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Debt(
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Double,
    val groupId: String? = null
)
