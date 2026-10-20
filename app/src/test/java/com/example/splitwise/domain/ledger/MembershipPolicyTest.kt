package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MembershipPolicyTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private val guest = Guest("guest_1", "Sam")
    private val group = Group(id = "g", name = "Trip", memberIds = listOf("owner", "b"), createdBy = "owner", guests = listOf(guest))

    // b paid 10.00 for owner + b + guest: b is owed, owner and guest owe.
    private val dinner = Expense(
        "e", "g", "Dinner", usd(1_000), "b",
        listOf(Split("owner", usd(334)), Split("b", usd(333)), Split(guest.id, usd(333)))
    )

    @Test
    fun openBalance_blocksLeaving_untilSettled() {
        assertTrue(MembershipPolicy.hasOpenBalance("b", group, listOf(dinner), emptyList()))
        assertThrows(IllegalArgumentException::class.java) {
            MembershipPolicy.requireCanLeave("b", group, listOf(dinner), emptyList())
        }

        val settled = listOf(
            Settlement("s1", "g", "owner", "b", usd(334), 0L),
            Settlement("s2", "g", guest.id, "b", usd(333), 0L),
        )
        assertFalse(MembershipPolicy.hasOpenBalance("b", group, listOf(dinner), settled))
        MembershipPolicy.requireCanLeave("b", group, listOf(dinner), settled)
    }

    @Test
    fun owner_cannotLeave_andOtherGroupsDontCount() {
        assertThrows(IllegalArgumentException::class.java) {
            MembershipPolicy.requireCanLeave("owner", group, emptyList(), emptyList())
        }
        val otherGroupDebt = dinner.copy(id = "e2", groupId = "other")
        assertFalse(MembershipPolicy.hasOpenBalance("b", group, listOf(otherGroupDebt), emptyList()))
    }

    @Test
    fun groupExpense_mustOnlyInvolveMembersAndGuests() {
        MembershipPolicy.requireGroupParticipants(dinner, group)
        assertThrows(IllegalArgumentException::class.java) {
            MembershipPolicy.requireGroupParticipants(dinner.copy(paidById = "stranger"), group)
        }
    }
}
