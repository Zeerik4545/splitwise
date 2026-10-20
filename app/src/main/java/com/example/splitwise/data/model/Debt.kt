package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Money

/** [fromMemberId] owes [toMemberId] a positive [amount]; a debt is always within one currency. */
data class Debt(
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Money,
    val groupId: String? = null
)
