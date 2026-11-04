package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Money
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline
import kotlin.time.Clock

/**
 * An expense's category: a preset, stored by its code ("GROCERIES"), or a name the user made up, stored as typed.
 * Build one from user input with [of], which folds "groceries" or "Food & drinks" into the preset.
 * Serializes as the plain string, so drafts saved when this was an enum (by name) still decode.
 */
@Serializable
@JvmInline
value class ExpenseCategory private constructor(val value: String) : PlatformSerializable {
    val isPreset: Boolean get() = value in PRESET_NAMES
    val displayName: String get() = PRESET_NAMES[value] ?: value

    companion object {
        const val MAX_LENGTH = 30
        private val PRESET_NAMES = mapOf(
            "FOOD_AND_DRINKS" to "Food & Drinks", "GROCERIES" to "Groceries", "TRANSPORT" to "Transport",
            "ENTERTAINMENT" to "Entertainment", "RENT_AND_UTILITIES" to "Rent & Utilities", "SHOPPING" to "Shopping",
            "OTHER" to "General",
        )

        val FOOD_AND_DRINKS = ExpenseCategory("FOOD_AND_DRINKS")
        val GROCERIES = ExpenseCategory("GROCERIES")
        val TRANSPORT = ExpenseCategory("TRANSPORT")
        val ENTERTAINMENT = ExpenseCategory("ENTERTAINMENT")
        val RENT_AND_UTILITIES = ExpenseCategory("RENT_AND_UTILITIES")
        val SHOPPING = ExpenseCategory("SHOPPING")
        val OTHER = ExpenseCategory("OTHER")
        val presets = listOf(FOOD_AND_DRINKS, GROCERIES, TRANSPORT, ENTERTAINMENT, RENT_AND_UTILITIES, SHOPPING, OTHER)

        /** [raw] trimmed with inner spaces collapsed: the preset it names, else a custom category; null if blank or too long. */
        fun of(raw: String): ExpenseCategory? {
            val name = raw.trim().replace(Regex("\\s+"), " ")
            if (name.isEmpty() || name.length > MAX_LENGTH) return null
            return presets.firstOrNull { it.value.equals(name, ignoreCase = true) || it.displayName.equals(name, ignoreCase = true) }
                ?: ExpenseCategory(name)
        }
    }
}

/** How the split was entered, so an edit reopens the same editor. */
enum class SplitMethodKind { EQUAL, EXACT, PERCENTAGE, SHARES }

/** One member's share of an expense, in the expense's currency. */
data class Split(
    val memberId: String,
    val amount: Money
)

/**
 * [id] is client-generated and doubles as the idempotency key. [groupId] is null for a direct
 * (person-to-person) expense. [timestamp] is the user-selected date; [createdBy] is set by the repository.
 */
data class Expense(
    val id: String,
    val groupId: String?,
    val title: String,
    val total: Money,
    val paidById: String,
    val splits: List<Split>,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val timestamp: Long = Clock.System.now().toEpochMilliseconds(),
    val notes: String = "",
    val createdBy: String = "",
    val splitMethod: SplitMethodKind = SplitMethodKind.EQUAL,
    /** Inputs for non-equal methods (EXACT: minor units, PERCENTAGE: basis points, SHARES: weights) by member id. */
    val splitInputs: Map<String, Long> = emptyMap(),
    /** Starts at 1; every edit, delete or restore increments it (optimistic concurrency). */
    val version: Int = 1,
    /** Soft-deleted: hidden from lists and balances, kept for history and undo. */
    val deleted: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long? = null
) {
    /** Payer + split members, deduplicated. Stored as `participantIds`. */
    val participantIds: List<String> get() = (listOf(paidById) + splits.map { it.memberId }).distinct()
}

enum class RevisionKind { EDITED, DELETED, RESTORED }

/** One change to an expense. [before] is the expense as it was at version [version] - 1. */
data class ExpenseRevision(
    val expenseId: String,
    val version: Int,
    val kind: RevisionKind,
    val editedBy: String,
    val editedAt: Long?,
    val reason: String,
    val before: Expense
)

/** Someone else changed the expense since it was loaded; [latest] is the current version. */
class ExpenseConflictException(val latest: Expense) :
    IllegalStateException("Someone else changed this expense. Review their version and try again.")
