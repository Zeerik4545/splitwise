package com.example.splitwise.notifications

import androidx.annotation.StringRes
import com.example.splitwise.R

// PushChannel's system-settings name and description: Android resources (app/res values/strings.xml), since the
// channels are created from a Context in Push.kt.

@get:StringRes
val PushChannel.label: Int
    get() = when (this) {
        PushChannel.EXPENSES -> R.string.notif_channel_expenses
        PushChannel.PAYMENTS -> R.string.notif_channel_payments
        PushChannel.GROUPS -> R.string.notif_channel_groups
    }

@get:StringRes
val PushChannel.description: Int
    get() = when (this) {
        PushChannel.EXPENSES -> R.string.notif_channel_expenses_desc
        PushChannel.PAYMENTS -> R.string.notif_channel_payments_desc
        PushChannel.GROUPS -> R.string.notif_channel_groups_desc
    }
