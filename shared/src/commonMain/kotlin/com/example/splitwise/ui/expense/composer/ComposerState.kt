package com.example.splitwise.ui.expense.composer

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.domain.split.SplitEngine
import com.example.splitwise.domain.split.SplitMethod
import com.example.splitwise.domain.split.SplitResult
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.format.decimalSeparator
import com.example.splitwise.domain.money.PlatformLocale
import kotlinx.serialization.Serializable

// Pure composer state + rules (JVM unit-tested). The screen only renders these and forwards edits.

/** What the user typed. Raw text is kept so a draft restores exactly as it was left. */
@Serializable
data class ExpenseForm(
    val groupId: String? = null,
    /** The other person of a direct expense (null for a group expense). */
    val personId: String? = null,
    /** "Just me": a personal expense, only tracked; no group, no one to split with. */
    val personal: Boolean = false,
    val currency: String = Currencies.default.code,
    val title: String = "",
    val amountText: String = "",
    val payerId: String = "",
    /** Included participants, sorted so toggling off and on again isn't a change. */
    val participantIds: List<String> = emptyList(),
    val method: SplitMethodKind = SplitMethodKind.EQUAL,
    /** Raw per-member input for the current method (EXACT amount, PERCENTAGE percent, SHARES weight). */
    val inputs: Map<String, String> = emptyMap(),
    val dateMillis: Long = 0L,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val notes: String = "",
) {
    val currencyCode: CurrencyCode get() = Currencies.fromCode(currency) ?: Currencies.default
    val hasContext: Boolean get() = groupId != null || personId != null || personal
    val hasCustomValues: Boolean get() = inputs.values.any { it.isNotBlank() }

    fun total(locale: PlatformLocale): MoneyParseResult = MoneyParser.parse(amountText, currencyCode, locale)

    /** True when switching to [to] would throw away typed values (UC-04: ask first). */
    fun switchNeedsConfirm(to: SplitMethodKind): Boolean = to != method && hasCustomValues

    fun withMethod(to: SplitMethodKind): ExpenseForm = if (to == method) this else copy(method = to, inputs = emptyMap())

    fun withParticipant(id: String, included: Boolean): ExpenseForm =
        copy(participantIds = (if (included) participantIds + id else participantIds - id).distinct().sorted())

    fun withInput(id: String, text: String): ExpenseForm = copy(inputs = inputs + (id to text))

    /** Group context: the group's currency, everyone in it, the user paying when they're a member. */
    fun withGroup(groupId: String, currency: CurrencyCode, participants: List<String>, currentUserId: String): ExpenseForm = copy(
        groupId = groupId,
        personId = null,
        personal = false,
        currency = currency.code,
        payerId = if (currentUserId in participants) currentUserId else participants.firstOrNull().orEmpty(),
        participantIds = participants.distinct().sorted(),
        inputs = emptyMap(),
    )

    /** Direct context: you and the person; the currency stays as picked. */
    fun withPerson(personId: String, currentUserId: String): ExpenseForm = copy(
        groupId = null,
        personId = personId,
        personal = false,
        payerId = currentUserId,
        participantIds = listOf(currentUserId, personId).sorted(),
        inputs = emptyMap(),
    )

    /** Personal context: the user pays and owns all of it, so it moves no balance; the currency stays as picked. */
    fun withPersonal(currentUserId: String): ExpenseForm = copy(
        groupId = null,
        personId = null,
        personal = true,
        payerId = currentUserId,
        participantIds = listOf(currentUserId),
        method = SplitMethodKind.EQUAL,
        inputs = emptyMap(),
    )
}

/** The other person's version after a conflict; kept in the draft so the dialog survives rotation. */
@Serializable
data class ConflictSnapshot(val form: ExpenseForm, val version: Int, val createdBy: String, val updatedBy: String)

/**
 * Everything the composer screen persists. [expenseId] is generated once per composer (create) and is
 * the idempotency key, so a retried save stores one expense. [initial] is the prefilled form: the
 * dirty baseline, and for an edit the "before" side of the comparison.
 */
@Serializable
data class ComposerDraft(
    val expenseId: String,
    val form: ExpenseForm,
    val initial: ExpenseForm,
    val editing: Boolean = false,
    /** Edit: the version the form was loaded from (expectedVersion on save). */
    val loadedVersion: Int = 1,
    val createdBy: String = "",
    val reason: String = "",
    /** Field and reason errors show after the first Save attempt, then live. */
    val showErrors: Boolean = false,
    val saveError: String? = null,
    val conflict: ConflictSnapshot? = null,
) {
    val isDirty: Boolean get() = form != initial || reason.isNotBlank()

    /** Edit reason: required, at most [ExpensePolicy.MAX_REASON_LENGTH]. */
    val reasonValid: Boolean get() = !editing || (reason.isNotBlank() && reason.trim().length <= ExpensePolicy.MAX_REASON_LENGTH)

    fun expense(locale: PlatformLocale): Expense? = form.toExpense(expenseId, createdBy, loadedVersion, locale)

    /** Edit "before": the form as loaded, rebuilt the same way (prefill guarantees it reproduces the stored splits). */
    fun before(locale: PlatformLocale): Expense? = initial.toExpense(expenseId, createdBy, loadedVersion, locale)

    /** An edit that changes nothing yet: Save stays off. */
    fun unchanged(locale: PlatformLocale): Boolean = editing && expense(locale)?.let { it == before(locale) } == true

    /** A save hit [com.example.splitwise.data.model.ExpenseConflictException]: remember their version for the dialog. */
    fun withConflict(latest: Expense, currentUserId: String, locale: PlatformLocale): ComposerDraft = copy(
        conflict = ConflictSnapshot(
            form = formFromExpense(latest, currentUserId, locale),
            version = latest.version,
            createdBy = latest.createdBy,
            updatedBy = latest.updatedBy.ifBlank { latest.createdBy },
        ),
    )

    /** "Review their version": load the latest into the form, keep the reason the user typed. */
    fun acceptConflict(): ComposerDraft {
        val latest = conflict ?: return this
        return copy(
            form = latest.form, initial = latest.form, loadedVersion = latest.version, createdBy = latest.createdBy,
            conflict = null, saveError = null,
        )
    }

    companion object {
        fun forCreate(expenseId: String, form: ExpenseForm) = ComposerDraft(expenseId = expenseId, form = form, initial = form)

        fun forEdit(expense: Expense, currentUserId: String, locale: PlatformLocale): ComposerDraft {
            val form = formFromExpense(expense, currentUserId, locale)
            return ComposerDraft(
                expenseId = expense.id, form = form, initial = form, editing = true,
                loadedVersion = expense.version, createdBy = expense.createdBy,
            )
        }
    }
}

// ---- Split inputs ----

/** Percent with up to 2 decimals (either "." or the locale's mark) → basis points. Blank = 0; null = invalid. */
fun parsePercentBasisPoints(text: String, locale: PlatformLocale): Int? {
    val t = text.trim().removeSuffix("%").trim()
    if (t.isEmpty()) return 0
    val normalized = t.replace(decimalSeparator(locale), '.')
    if (!PERCENT.matches(normalized)) return null
    // PERCENT allows at most 3 whole digits and 2 decimals, so this is exact: "12.5" -> 1250.
    val bp = normalized.substringBefore('.').toInt() * 100 + normalized.substringAfter('.', "").padEnd(2, '0').toInt()
    return bp.takeIf { it <= SplitEngine.FULL_BASIS_POINTS }
}

/** Non-negative whole number of shares. Blank = 0; null = invalid. */
fun parseShareWeight(text: String): Int? {
    val t = text.trim()
    if (t.isEmpty()) return 0
    return if (SHARES.matches(t)) t.toInt() else null
}

/** An exact share in minor units. Blank or zero = 0 (allowed in a split); null = invalid. */
fun parseExactMinor(text: String, currency: CurrencyCode, locale: PlatformLocale): Long? {
    if (text.isBlank()) return 0L
    return when (val r = MoneyParser.parse(text, currency, locale)) {
        is MoneyParseResult.Ok -> r.money.minorUnits
        is MoneyParseResult.Invalid ->
            if (r.reason == MoneyParseResult.Invalid.Reason.NOT_POSITIVE && text.none { it == '-' || it == '−' }) 0L else null
    }
}

private val PERCENT = Regex("""\d{1,3}(\.\d{0,2})?""")
private val SHARES = Regex("""\d{1,6}""")

// ---- Live allocation ----

/** The footer's second line. */
sealed interface Remainder {
    data object NeedsAmount : Remainder
    data object NeedsParticipants : Remainder
    data object InvalidInputs : Remainder
    data object NeedsShares : Remainder
    data object Balanced : Remainder
    data class Remaining(val amount: Money) : Remainder
    data class Over(val amount: Money) : Remainder
    data class PercentLeft(val basisPoints: Int) : Remainder
    data class PercentOver(val basisPoints: Int) : Remainder
}

/**
 * [allocated] of [total] for "Allocated X of Y"; [shares] is each participant's resulting money (only
 * when the split works out); [badInputs] are members whose input couldn't be read.
 */
data class Allocation(
    val total: Money?,
    val allocated: Money?,
    val shares: Map<String, Money>,
    val badInputs: Set<String>,
    val remainder: Remainder,
) {
    val isComplete: Boolean get() = remainder == Remainder.Balanced
}

fun ExpenseForm.splitMethod(locale: PlatformLocale, bad: MutableSet<String> = mutableSetOf()): SplitMethod {
    fun <T : Any> each(zero: T, parse: (String) -> T?): Map<String, T> =
        participantIds.associateWith { id -> parse(inputs[id].orEmpty()) ?: zero.also { bad += id } }
    return when (method) {
        SplitMethodKind.EQUAL -> SplitMethod.Equal(participantIds)
        SplitMethodKind.EXACT -> SplitMethod.Exact(each(0L) { parseExactMinor(it, currencyCode, locale) })
        SplitMethodKind.PERCENTAGE -> SplitMethod.Percentage(each(0) { parsePercentBasisPoints(it, locale) })
        SplitMethodKind.SHARES -> SplitMethod.Shares(each(0) { parseShareWeight(it) })
    }
}

fun ExpenseForm.allocation(locale: PlatformLocale): Allocation {
    val bad = mutableSetOf<String>()
    val method = splitMethod(locale, bad)
    val total = (total(locale) as? MoneyParseResult.Ok)?.money
        ?: return Allocation(null, null, emptyMap(), bad, Remainder.NeedsAmount)
    if (participantIds.isEmpty()) return Allocation(total, Money.zero(total.currency), emptyMap(), bad, Remainder.NeedsParticipants)
    return when (val result = SplitEngine.allocate(total, method)) {
        is SplitResult.Allocated -> Allocation(
            total, total, result.shares.associate { it.memberId to it.amount }, bad,
            if (bad.isEmpty()) Remainder.Balanced else Remainder.InvalidInputs,
        )
        is SplitResult.Invalid -> {
            val left = result.remainingMinor
            val remainder = when {
                bad.isNotEmpty() -> Remainder.InvalidInputs
                method is SplitMethod.Percentage -> {
                    val bpLeft = SplitEngine.FULL_BASIS_POINTS - method.basisPoints.values.sum()
                    if (bpLeft >= 0) Remainder.PercentLeft(bpLeft) else Remainder.PercentOver(-bpLeft)
                }
                result.reason == SplitResult.Invalid.Reason.ALL_SHARES_ZERO -> Remainder.NeedsShares
                left > 0 -> Remainder.Remaining(Money(left, total.currency))
                left < 0 -> Remainder.Over(Money(-left, total.currency))
                else -> Remainder.InvalidInputs
            }
            Allocation(total, Money(total.minorUnits - left, total.currency), emptyMap(), bad, remainder)
        }
    }
}

// ---- Validation + building ----

/** Field-attached errors shown after the first Save attempt. [amount] is the parser's reason. */
data class FormErrors(
    val context: Boolean = false,
    val amount: MoneyParseResult.Invalid.Reason? = null,
    val payer: Boolean = false,
    val split: Boolean = false,
) {
    val hasAny: Boolean get() = context || amount != null || payer || split
}

fun ExpenseForm.validate(locale: PlatformLocale): FormErrors {
    val amount = (total(locale) as? MoneyParseResult.Invalid)?.reason
    return FormErrors(
        context = !hasContext,
        amount = amount,
        payer = payerId.isBlank(),
        split = amount == null && !allocation(locale).isComplete,
    )
}

/**
 * The expense to save, or null while the form doesn't allocate exactly. The description is optional:
 * left blank, the expense is titled with its category's name, so the stored title is never empty.
 */
fun ExpenseForm.toExpense(id: String, createdBy: String, version: Int, locale: PlatformLocale): Expense? {
    val allocation = allocation(locale)
    if (!allocation.isComplete || !hasContext || payerId.isBlank()) return null
    val inputs: Map<String, Long> = when (val m = splitMethod(locale)) {
        is SplitMethod.Equal -> emptyMap()
        is SplitMethod.Exact -> m.amountsMinor
        is SplitMethod.Percentage -> m.basisPoints.mapValues { it.value.toLong() }
        is SplitMethod.Shares -> m.weights.mapValues { it.value.toLong() }
    }
    return Expense(
        id = id,
        groupId = groupId,
        title = title.trim().ifEmpty { category.displayName },
        total = allocation.total!!,
        paidById = payerId,
        splits = allocation.shares.entries.sortedBy { it.key }.map { (member, amount) -> Split(member, amount) },
        category = category,
        timestamp = dateMillis,
        notes = notes.trim(),
        createdBy = createdBy,
        splitMethod = method,
        splitInputs = inputs,
        version = version,
    )
}

/**
 * Prefill for an edit: the stored method and inputs when they reproduce the stored splits, otherwise
 * (older records, e.g. "they owe the full amount" saved without inputs) exact amounts from the splits.
 */
fun formFromExpense(expense: Expense, currentUserId: String, locale: PlatformLocale): ExpenseForm {
    val currency = expense.total.currency
    val personId = if (expense.groupId == null) expense.participantIds.firstOrNull { it != currentUserId } else null
    val base = ExpenseForm(
        groupId = expense.groupId,
        personId = personId,
        personal = expense.groupId == null && personId == null,
        currency = currency.code,
        title = expense.title,
        amountText = Formatters.plainAmount(expense.total, locale),
        payerId = expense.paidById,
        participantIds = expense.splits.map { it.memberId }.distinct().sorted(),
        dateMillis = expense.timestamp,
        category = expense.category,
        notes = expense.notes,
    )
    val decimal = decimalSeparator(locale)
    val stored = base.copy(
        method = expense.splitMethod,
        inputs = expense.splitInputs.mapValues { (_, v) ->
            when (expense.splitMethod) {
                SplitMethodKind.EQUAL -> ""
                SplitMethodKind.EXACT -> Formatters.plainAmount(Money(v, currency), locale)
                SplitMethodKind.PERCENTAGE -> percentText(v).replace('.', decimal)
                SplitMethodKind.SHARES -> v.toString()
            }
        },
    )
    val target = expense.splits.associate { it.memberId to it.amount }
    if (stored.allocation(locale).let { it.isComplete && it.shares == target }) return stored
    return base.copy(
        method = SplitMethodKind.EXACT,
        inputs = expense.splits.associate { it.memberId to Formatters.plainAmount(it.amount, locale) },
    )
}

/** Basis points as a plain percent without trailing zeros: 1250 -> "12.5", 1000 -> "10", 5 -> "0.05", -5 -> "-0.05". */
fun percentText(basisPoints: Long): String {
    val sign = if (basisPoints < 0) "-" else ""
    val abs = kotlin.math.abs(basisPoints)
    val cents = (abs % 100).toString().padStart(2, '0').trimEnd('0')
    return sign + (abs / 100) + (if (cents.isEmpty()) "" else ".$cents")
}
