package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import kotlin.jvm.JvmInline

/**
 * A group's category: a preset, stored by its code ("TRIP"), or a name the user made up, stored as typed.
 * Build one from user input with [of], which folds "trip" or "Couple" into the preset.
 * Serializable so a screen can hold one in rememberSaveable.
 */
@JvmInline
value class GroupCategory private constructor(val value: String) : PlatformSerializable {
    val isPreset: Boolean get() = value in PRESET_NAMES
    val displayName: String get() = PRESET_NAMES[value] ?: value

    companion object {
        const val MAX_LENGTH = 30
        private val PRESET_NAMES = mapOf("TRIP" to "Trip", "HOME" to "Apartment / Home", "COUPLE" to "Couple", "OTHER" to "Other")

        val TRIP = GroupCategory("TRIP")
        val HOME = GroupCategory("HOME")
        val COUPLE = GroupCategory("COUPLE")
        val OTHER = GroupCategory("OTHER")
        val presets = listOf(TRIP, HOME, COUPLE, OTHER)

        /** [raw] trimmed with inner spaces collapsed: the preset it names, else a custom category; null if blank or too long. */
        fun of(raw: String): GroupCategory? {
            val name = raw.trim().replace(Regex("\\s+"), " ")
            if (name.isEmpty() || name.length > MAX_LENGTH) return null
            return presets.firstOrNull { it.value.equals(name, ignoreCase = true) || it.displayName.equals(name, ignoreCase = true) }
                ?: GroupCategory(name)
        }
    }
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
 * [createdAt]: server creation time (epoch millis); null until the server has stamped it.
 */
data class Group(
    val id: String,
    val name: String,
    val category: GroupCategory = GroupCategory.OTHER,
    val currency: CurrencyCode = Currencies.default,
    val memberIds: List<String>,
    val createdBy: String = "",
    val guests: List<Guest> = emptyList(),
    val joinToken: String? = null,
    val createdAt: Long? = null
)
