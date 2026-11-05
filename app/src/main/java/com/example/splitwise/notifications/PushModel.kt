package com.example.splitwise.notifications

import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.Activity
import com.example.splitwise.ExpenseDetail
import com.example.splitwise.GroupDetail
import com.example.splitwise.GroupsAndPeople
import com.example.splitwise.PersonDetail
import com.example.splitwise.R
import com.example.splitwise.SettlementDetail
import com.example.splitwise.ui.main.ShellNavState
import com.example.splitwise.ui.main.TopLevelTab

// Push notifications, the pure part (docs/NOTIFICATIONS.md): how a push from the relay becomes a notification, and
// where a tap goes. What the app tells the relay (RelayEvent) is in shared commonMain. No Android framework types,
// so it is JVM unit-tested.

/** The notification channels. Muting a kind is the system's per-channel switch; the app has no toggles of its own. */
enum class PushChannel(val id: String, @StringRes val label: Int, @StringRes val description: Int) {
    EXPENSES("expenses", R.string.notif_channel_expenses, R.string.notif_channel_expenses_desc),
    PAYMENTS("payments", R.string.notif_channel_payments, R.string.notif_channel_payments_desc),
    GROUPS("groups", R.string.notif_channel_groups, R.string.notif_channel_groups_desc),
}

/** A data-only push from the relay as this device shows it. The relay writes the text; the app decides the rest. */
data class PushMessage(
    val channel: PushChannel,
    val title: String,
    val body: String,
    /** The lock screen's version (VISIBILITY_PRIVATE): no names or amounts. */
    val publicBody: String,
    /** Notifications stack under one summary per group; [DIRECT] and [PEOPLE] gather the rest. */
    val bundle: String,
    /** The summary's title: the group's name, null outside a group. */
    val bundleTitle: String?,
    /** One notification per item: a later push about it (edited, deleted) replaces the earlier one. */
    val tag: String,
    /** Where a tap goes ([DeepLinks]). */
    val link: String,
) {
    companion object {
        const val DIRECT = "direct"
        const val PEOPLE = "people"

        /**
         * [data] as the relay sends it, or null when it isn't for [signedInUid] (someone signed out since: the
         * token outlived them) or is a kind this version doesn't know.
         */
        fun parse(data: Map<String, String>, signedInUid: String?): PushMessage? {
            if (signedInUid == null || data["recipient"] != signedInUid) return null
            val title = data["title"] ?: return null
            val body = data["body"] ?: return null
            val groupId = data["groupId"]
            val expenseId = data["expenseId"]
            val settlementId = data["settlementId"]
            val personId = data["personId"]
            val channel: PushChannel
            val tag: String
            val link: String
            when (data["kind"]) {
                "expense_added", "expense_edited", "expense_restored", "expense_deleted" -> {
                    channel = PushChannel.EXPENSES
                    tag = "expense:${expenseId ?: return null}"
                    // A deleted expense has no detail to open; its group (or Activity) shows what happened.
                    link = if (data["kind"] == "expense_deleted") groupId?.let(DeepLinks::group) ?: DeepLinks.ACTIVITY
                    else DeepLinks.expense(expenseId)
                }
                "payment_added", "payment_reversed" -> {
                    channel = PushChannel.PAYMENTS
                    tag = "payment:${settlementId ?: return null}"
                    link = DeepLinks.payment(settlementId) // its ⋮ reverses it ("Not received")
                }
                "added_to_group" -> {
                    channel = PushChannel.GROUPS
                    tag = "group:${groupId ?: return null}"
                    link = DeepLinks.group(groupId)
                }
                "group_invite" -> {
                    channel = PushChannel.GROUPS
                    tag = "invite:${groupId ?: return null}"
                    link = DeepLinks.PEOPLE // invitations are answered on Groups & People
                }
                "friend_added", "friend_invite" -> {
                    channel = PushChannel.GROUPS
                    tag = "person:${personId ?: return null}"
                    link = if (data["kind"] == "friend_added") DeepLinks.person(personId) else DeepLinks.PEOPLE
                }
                else -> return null
            }
            return PushMessage(
                channel = channel,
                title = title,
                body = body,
                publicBody = data["publicBody"] ?: title,
                bundle = groupId ?: if (channel == PushChannel.GROUPS) PEOPLE else DIRECT,
                bundleTitle = data["groupName"],
                tag = tag,
                link = link,
            )
        }
    }
}

/**
 * Where a notification tap goes, carried in MainActivity's intent as [EXTRA]: "expense/<id>", "payment/<id>",
 * "group/<id>", "person/<id>", [ACTIVITY] or [PEOPLE].
 */
object DeepLinks {
    const val EXTRA = "com.example.splitwise.OPEN"
    const val ACTIVITY = "activity"
    const val PEOPLE = "people"

    fun expense(id: String) = "expense/$id"
    fun payment(id: String) = "payment/$id"
    fun group(id: String) = "group/$id"
    fun person(id: String) = "person/$id"

    /** The screen [link] opens, or null when it isn't one of ours. */
    fun parse(link: String?): NavKey? {
        if (link == ACTIVITY) return Activity
        if (link == PEOPLE) return GroupsAndPeople
        val kind = link?.substringBefore('/', "") ?: return null
        val id = link.substringAfter('/').takeIf { it.isNotEmpty() && '/' !in it } ?: return null
        return when (kind) {
            "expense" -> ExpenseDetail(id)
            "payment" -> SettlementDetail(id)
            "group" -> GroupDetail(id)
            "person" -> PersonDetail(id)
            else -> null
        }
    }
}

/** Opens [key] from a notification: groups and people on their tab (like a join link), expenses and payments over Activity. */
fun ShellNavState.open(key: NavKey) {
    val tab = when (key) {
        is GroupDetail, is PersonDetail, GroupsAndPeople -> TopLevelTab.GROUPS_AND_PEOPLE
        else -> TopLevelTab.ACTIVITY
    }
    if (selectedTab != tab) selectTab(tab)
    when {
        key == tab.root -> if (currentStack.size > 1) selectTab(tab) // re-selecting pops to the root
        currentStack.lastOrNull() != key -> push(key)
    }
}
