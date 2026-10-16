package com.example.splitwise.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Settlement(
    val id: String,
    val groupId: String?,
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Double,
    val timestamp: Long = System.currentTimeMillis()
)
