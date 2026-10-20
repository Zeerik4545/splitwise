package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Money

/**
 * A recorded payment. [id] is client-generated and doubles as the idempotency key.
 * [timestamp] is the user-selected payment date; [createdBy] is filled in by the repository.
 */
data class Settlement(
    val id: String,
    val groupId: String?,
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Money,
    val timestamp: Long = System.currentTimeMillis(),
    val createdBy: String = ""
)
