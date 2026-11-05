package com.example.splitwise.ui.expense.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.ui.expense.PanelMuted
import com.example.splitwise.ui.main.GlassSegmentedRow
import com.example.splitwise.ui.main.liquidPress
import com.example.splitwise.ui.main.rememberLiquidPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.action_ok
import com.example.splitwise.resources.activity_day_today
import com.example.splitwise.resources.activity_day_yesterday
import com.example.splitwise.resources.badge_guest
import com.example.splitwise.resources.ecomp_amount
import com.example.splitwise.resources.ecomp_category
import com.example.splitwise.resources.ecomp_char_count
import com.example.splitwise.resources.ecomp_context_choose
import com.example.splitwise.resources.ecomp_context_error
import com.example.splitwise.resources.ecomp_context_fixed
import com.example.splitwise.resources.ecomp_currency_fixed
import com.example.splitwise.resources.ecomp_date
import com.example.splitwise.resources.ecomp_date_choose
import com.example.splitwise.resources.ecomp_description
import com.example.splitwise.resources.ecomp_description_optional
import com.example.splitwise.resources.ecomp_input_exact
import com.example.splitwise.resources.ecomp_input_exact_you
import com.example.splitwise.resources.ecomp_input_invalid_exact
import com.example.splitwise.resources.ecomp_input_invalid_percent
import com.example.splitwise.resources.ecomp_input_invalid_shares
import com.example.splitwise.resources.ecomp_input_percent
import com.example.splitwise.resources.ecomp_input_percent_you
import com.example.splitwise.resources.ecomp_input_shares
import com.example.splitwise.resources.ecomp_input_shares_you
import com.example.splitwise.resources.ecomp_method_equal
import com.example.splitwise.resources.ecomp_method_exact
import com.example.splitwise.resources.ecomp_method_percent
import com.example.splitwise.resources.ecomp_method_shares
import com.example.splitwise.resources.ecomp_notes
import com.example.splitwise.resources.ecomp_option_group
import com.example.splitwise.resources.ecomp_option_person
import com.example.splitwise.resources.ecomp_paid_by
import com.example.splitwise.resources.ecomp_paid_by_choose
import com.example.splitwise.resources.ecomp_personal
import com.example.splitwise.resources.ecomp_personal_hint
import com.example.splitwise.resources.ecomp_reason
import com.example.splitwise.resources.ecomp_reason_error
import com.example.splitwise.resources.ecomp_split_between
import com.example.splitwise.resources.ecomp_split_error
import com.example.splitwise.resources.ecomp_split_method
import com.example.splitwise.resources.member_name_guest
import com.example.splitwise.resources.metro_exp_paid_by_option
import com.example.splitwise.resources.metro_exp_rounding
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.CurrencyPicker
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.components.PickerField
import com.example.splitwise.ui.components.PickerOption
import com.example.splitwise.ui.components.SearchablePickerDialog
import com.example.splitwise.ui.components.icon
import com.example.splitwise.ui.components.messageRes
import com.example.splitwise.ui.expense.money
import com.example.splitwise.ui.format.Formatters
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Who can appear in the composer and how they're named. */
internal class ComposerPeople(
    val currentUserId: String,
    val groups: List<GroupUiModel>,
    val friends: List<Member>,
    private val known: Map<String, Member>,
    private val youLabel: String,
    private val formerLabel: String,
    private val personalLabel: String,
) {
    fun name(id: String): String = if (id == currentUserId) youLabel else known[id]?.name ?: formerLabel

    fun isGuest(id: String): Boolean = known[id]?.isGuest == true

    fun group(id: String?): GroupUiModel? = groups.find { it.group.id == id }

    fun member(id: String): Member? = known[id]

    fun contextName(form: ExpenseForm): String? =
        form.groupId?.let { group(it)?.group?.name ?: formerLabel } ?: form.personId?.let(::name) ?: personalLabel.takeIf { form.personal }

    /** Everyone who may pay or share in the form's context, plus anyone the form already has. */
    fun candidates(form: ExpenseForm): List<String> {
        val base = when {
            form.groupId != null -> group(form.groupId)?.members?.map { it.id }.orEmpty()
            form.personId != null -> listOf(currentUserId, form.personId)
            form.personal -> listOf(currentUserId)
            else -> emptyList()
        }
        return (base + form.participantIds + listOfNotNull(form.payerId.takeIf { it.isNotBlank() })).distinct()
    }
}

private enum class Pick { CONTEXT, PAYER }

private const val GROUP_PREFIX = "g:"
private const val PERSON_PREFIX = "p:"
private const val PERSONAL_ID = "me"

/** More people than this and Paid by becomes a searchable picker instead of chips. */
private const val MAX_PAYER_CHIPS = 6

/**
 * The scrolling form: a save error, context, amount (the hero), description, payer, split, date, category, notes,
 * and for an edit the required reason (last, so the screen scrolls there when it's missing).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ComposerFormSections(
    draft: ComposerDraft,
    people: ComposerPeople,
    allocation: Allocation,
    locale: Locale,
    onChange: (ExpenseForm) -> Unit,
    onMethod: (SplitMethodKind) -> Unit,
    onReason: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = draft.form
    val errors = if (draft.showErrors) form.validate(locale) else FormErrors()
    var picking by rememberSaveable { mutableStateOf<Pick?>(null) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val guestBadge = stringResource(Res.string.badge_guest)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldError(draft.saveError)
        HeroPanel(draft, people, errors, locale, onChange, onPickContext = { picking = Pick.CONTEXT })
        if (form.groupId == null && form.hasContext) {
            if (draft.editing) {
                Hint(stringResource(Res.string.ecomp_currency_fixed))
            } else {
                CurrencyPicker(selected = form.currencyCode, onSelect = { onChange(form.copy(currency = it.code)) })
            }
        }

        // Paid by: one chip per person; a searchable picker for big groups. "Just me" has no one else to pay or split.
        if (form.hasContext && !form.personal) {
            SectionLabel(stringResource(Res.string.ecomp_paid_by))
            val payerError = if (errors.payer) stringResource(Res.string.ecomp_paid_by_choose) else null
            val candidates = people.candidates(form)
            if (candidates.size <= MAX_PAYER_CHIPS) {
                Row(
                    Modifier
                        .bleed(16.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .selectableGroup()
                        .semantics { payerError?.let { error(it) } },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { id ->
                        val name = people.name(id)
                        val member = people.member(id)
                        Capsule(
                            label = name,
                            selected = form.payerId == id,
                            description = stringResource(Res.string.metro_exp_paid_by_option, name),
                            leading = { AvatarBadge(member?.initials ?: name.take(1), member?.avatarColorHex ?: id.hashCode().toLong(), size = 32.dp) },
                            onClick = { onChange(form.copy(payerId = id)) },
                        )
                    }
                }
            } else {
                PickerField(
                    value = form.payerId.takeIf { it.isNotBlank() }?.let(people::name) ?: stringResource(Res.string.ecomp_paid_by_choose),
                    actionDescription = stringResource(Res.string.ecomp_paid_by_choose),
                    onClick = { picking = Pick.PAYER },
                    modifier = Modifier.semantics { payerError?.let { error(it) } },
                )
            }
            FieldError(payerError)

            SplitSection(form, people, allocation, errors.split, locale, onChange, onMethod)
        }

        // Date
        SectionLabel(stringResource(Res.string.ecomp_date))
        DateCapsules(form.dateMillis, locale, onPick = { onChange(form.copy(dateMillis = it)) }, onChoose = { pickingDate = true })

        // Category: one swipeable row of capsules, plus "New category" for the user's own.
        SectionLabel(stringResource(Res.string.ecomp_category))
        ExpenseCategoryPicker(selected = form.category, onSelect = { onChange(form.copy(category = it)) }, modifier = Modifier.bleed(16.dp))

        // Notes
        OutlinedTextField(
            value = form.notes,
            onValueChange = { if (it.length <= LedgerValidation.MAX_NOTES_LENGTH) onChange(form.copy(notes = it)) },
            label = { Text(stringResource(Res.string.ecomp_notes)) },
            supportingText = { Text(stringResource(Res.string.ecomp_char_count, Formatters.count(form.notes.length), Formatters.count(LedgerValidation.MAX_NOTES_LENGTH))) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        if (draft.editing) {
            val reasonError = if (draft.showErrors && !draft.reasonValid) stringResource(Res.string.ecomp_reason_error) else null
            OutlinedTextField(
                value = draft.reason,
                onValueChange = { if (it.length <= ExpensePolicy.MAX_REASON_LENGTH) onReason(it) },
                label = { Text(stringResource(Res.string.ecomp_reason)) },
                isError = reasonError != null,
                supportingText = {
                    SupportingText(reasonError, stringResource(Res.string.ecomp_char_count, Formatters.count(draft.reason.length), Formatters.count(ExpensePolicy.MAX_REASON_LENGTH)))
                },
                modifier = Modifier.fillMaxWidth().semantics { reasonError?.let { error(it) } },
            )
        }
    }

    when (picking) {
        null -> Unit
        Pick.CONTEXT -> SearchablePickerDialog(
            title = stringResource(Res.string.ecomp_context_choose),
            options = listOf(PickerOption(PERSONAL_ID, stringResource(Res.string.ecomp_personal), stringResource(Res.string.ecomp_personal_hint))) +
                people.groups.map { PickerOption(GROUP_PREFIX + it.group.id, it.group.name, stringResource(Res.string.ecomp_option_group, it.group.currency.code)) } +
                people.friends.map { PickerOption(PERSON_PREFIX + it.id, it.name, stringResource(Res.string.ecomp_option_person)) },
            selectedIds = setOfNotNull(form.groupId?.let { GROUP_PREFIX + it }, form.personId?.let { PERSON_PREFIX + it }, PERSONAL_ID.takeIf { form.personal }),
            multiSelect = false,
            onDismiss = { picking = null },
            onConfirm = { ids ->
                val id = ids.first()
                val group = people.group(id.removePrefix(GROUP_PREFIX))
                onChange(
                    if (id == PERSONAL_ID) {
                        form.withPersonal(people.currentUserId)
                    } else if (id.startsWith(GROUP_PREFIX) && group != null) {
                        form.withGroup(group.group.id, group.group.currency, group.members.map { it.id }, people.currentUserId)
                    } else {
                        form.withPerson(id.removePrefix(PERSON_PREFIX), people.currentUserId)
                    },
                )
                picking = null
            },
        )
        Pick.PAYER -> SearchablePickerDialog(
            title = stringResource(Res.string.ecomp_paid_by),
            options = people.candidates(form).map { PickerOption(it, people.name(it), badge = if (people.isGuest(it)) guestBadge else null) },
            selectedIds = setOf(form.payerId),
            multiSelect = false,
            onDismiss = { picking = null },
            onConfirm = { ids ->
                onChange(form.copy(payerId = ids.first()))
                picking = null
            },
        )
    }

    if (pickingDate) {
        ExpenseDatePicker(
            selected = form.dateMillis,
            onPick = { onChange(form.copy(dateMillis = it)) },
            onDismiss = { pickingDate = false },
        )
    }
}

/** The expense's context mark: the group's line badge, or the other person's avatar. Decorative. */
@Composable
private fun ContextBadge(form: ExpenseForm, people: ComposerPeople, size: Int = 32) {
    val group = people.group(form.groupId)
    when {
        group != null -> LineBadge(group.group.id, group.group.name, size = size)
        form.personId != null -> people.member(form.personId)?.let {
            Box(Modifier.clearAndSetSemantics {}) { AvatarBadge(it.initials, it.avatarColorHex, size = size.dp) }
        }
        form.personal -> Icon(Icons.Outlined.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size.dp))
    }
}

@Composable
private fun SplitSection(
    form: ExpenseForm,
    people: ComposerPeople,
    allocation: Allocation,
    showSplitError: Boolean,
    locale: Locale,
    onChange: (ExpenseForm) -> Unit,
    onMethod: (SplitMethodKind) -> Unit,
) {
    SectionLabel(stringResource(Res.string.ecomp_split_method))
    val methods = listOf(
        SplitMethodKind.EQUAL to Res.string.ecomp_method_equal,
        SplitMethodKind.EXACT to Res.string.ecomp_method_exact,
        SplitMethodKind.PERCENTAGE to Res.string.ecomp_method_percent,
        SplitMethodKind.SHARES to Res.string.ecomp_method_shares,
    )
    GlassSegmentedRow(
        options = methods.map { stringResource(it.second) },
        selected = methods.indexOfFirst { it.first == form.method }.coerceAtLeast(0),
        onSelect = { onMethod(methods[it].first) },
    )

    SectionLabel(stringResource(Res.string.ecomp_split_between))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        people.candidates(form).forEachIndexed { index, id ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val included = id in form.participantIds
            val name = people.name(id)
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = included, role = Role.Checkbox) { onChange(form.withParticipant(id, it)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = included, onCheckedChange = null)
                    Text(
                        text = if (people.isGuest(id)) stringResource(Res.string.member_name_guest, name) else name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    allocation.shares[id]?.takeIf { included }?.let {
                        Text(Formatters.money(it, locale), style = MaterialTheme.typography.titleSmall.money())
                    }
                }
                if (included && form.method != SplitMethodKind.EQUAL) {
                    SplitInput(form, id, people, allocation, locale, onChange)
                }
            }
        }
    }
    equalLeftover(form, allocation)?.let { (unit, ids) ->
        Hint(stringResource(Res.string.metro_exp_rounding, Formatters.money(unit, locale), ids.joinToString(", ", transform = people::name)))
    }
    FieldError(if (showSplitError) stringResource(Res.string.ecomp_split_error) else null)
}

/**
 * An equal split that doesn't divide evenly: one minor unit, and who gets it on top of the even
 * share (the split engine hands leftovers out one each). Null when every share is the same.
 */
internal fun equalLeftover(form: ExpenseForm, allocation: Allocation): Pair<Money, List<String>>? {
    if (form.method != SplitMethodKind.EQUAL || allocation.shares.size < 2) return null
    val floor = allocation.shares.values.minOf { it.minorUnits }
    val extra = allocation.shares.filterValues { it.minorUnits > floor }.keys.sorted()
    if (extra.isEmpty()) return null
    return Money(1, allocation.shares.values.first().currency) to extra
}

@Composable
private fun SplitInput(form: ExpenseForm, id: String, people: ComposerPeople, allocation: Allocation, locale: Locale, onChange: (ExpenseForm) -> Unit) {
    val you = id == people.currentUserId
    val name = people.name(id)
    val (label, invalid, keyboard) = when (form.method) {
        SplitMethodKind.EXACT -> Triple(
            if (you) stringResource(Res.string.ecomp_input_exact_you) else stringResource(Res.string.ecomp_input_exact, name),
            Res.string.ecomp_input_invalid_exact, KeyboardType.Decimal,
        )
        SplitMethodKind.PERCENTAGE -> Triple(
            if (you) stringResource(Res.string.ecomp_input_percent_you) else stringResource(Res.string.ecomp_input_percent, name),
            Res.string.ecomp_input_invalid_percent, KeyboardType.Decimal,
        )
        else -> Triple(
            if (you) stringResource(Res.string.ecomp_input_shares_you) else stringResource(Res.string.ecomp_input_shares, name),
            Res.string.ecomp_input_invalid_shares, KeyboardType.Number,
        )
    }
    // Exact amounts take the currency's minor digits, percents two decimals (basis points), shares whole numbers.
    val maxDecimals = when (form.method) {
        SplitMethodKind.EXACT -> Currencies.minorDigits(form.currencyCode)
        SplitMethodKind.PERCENTAGE -> 2
        else -> 0
    }
    val inputError = if (id in allocation.badInputs) stringResource(invalid) else null
    OutlinedTextField(
        value = form.inputs[id].orEmpty(),
        onValueChange = { if (MoneyParser.isTypable(it, maxDecimals, locale)) onChange(form.withInput(id, it)) },
        label = { Text(label) },
        placeholder = { Text("0") },
        isError = inputError != null,
        supportingText = inputError?.let { { SupportingText(it, null) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.money(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.dp, bottom = 4.dp)
            .semantics { inputError?.let { error(it) } },
    )
}

/** Material 3 date picker. Keeps the draft's time of day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseDatePicker(selected: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = localDateAsUtc(selected))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(utcDateAsLocal(it, keepTimeOf = selected)) }
                onDismiss()
            }) { Text(stringResource(Res.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    ) { DatePicker(state = state) }
}

/** The local calendar date of [millis] as UTC midnight (what DatePicker works in). */
internal fun localDateAsUtc(millis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = millis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** A DatePicker UTC date at [keepTimeOf]'s local time of day. */
internal fun utcDateAsLocal(utcMillis: Long, keepTimeOf: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        timeInMillis = keepTimeOf
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/**
 * The signage panel: what the expense belongs to (a glass capsule), its amount as the screen's headline figure, and
 * what it was for. Ink like the balance panels (InkSoft in dark theme), white text, muted captions.
 */
@Composable
private fun HeroPanel(
    draft: ComposerDraft,
    people: ComposerPeople,
    errors: FormErrors,
    locale: Locale,
    onChange: (ExpenseForm) -> Unit,
    onPickContext: () -> Unit,
) {
    val form = draft.form
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(if (dark) InkSoft else Ink)
            .padding(horizontal = 8.dp, vertical = 16.dp),
    ) {
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val contextName = people.contextName(form)
            if (draft.editing) {
                ContextCapsule(form, people, contextName.orEmpty(), onClick = null)
                PanelText(stringResource(Res.string.ecomp_context_fixed), PanelMuted)
            } else {
                val contextError = if (errors.context) stringResource(Res.string.ecomp_context_error) else null
                val choose = stringResource(Res.string.ecomp_context_choose)
                ContextCapsule(
                    form, people, contextName ?: choose,
                    onClick = onPickContext,
                    actionDescription = choose,
                    modifier = Modifier.semantics { contextError?.let { error(it) } },
                )
                contextError?.let { PanelText(it, OwesOrangeOnDark, announce = true) }
            }
        }

        val amountError = errors.amount?.let { stringResource(it.messageRes()) }
        TextField(
            value = form.amountText,
            onValueChange = { if (MoneyParser.isTypable(it, Currencies.minorDigits(form.currencyCode), locale)) onChange(form.copy(amountText = it)) },
            label = { Text(stringResource(Res.string.ecomp_amount, form.currency)) },
            // The label carries the currency; the figure stands alone, like the balance panels'.
            placeholder = { Text("0", style = MaterialTheme.typography.displayMedium.money(), color = PanelMuted.copy(alpha = 0.6f)) },
            textStyle = MaterialTheme.typography.displayMedium.money(),
            isError = amountError != null,
            supportingText = amountError?.let { { SupportingText(it, null) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            colors = panelFieldColors(),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { amountError?.let { error(it) } },
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(alpha = 0.12f))
        TextField(
            value = form.title,
            onValueChange = { if (it.length <= LedgerValidation.MAX_TITLE_LENGTH) onChange(form.copy(title = it)) },
            label = { Text(stringResource(Res.string.ecomp_description)) },
            // Optional: left blank, the category's name is saved (see toExpense).
            supportingText = {
                Text(
                    if (form.title.isBlank()) stringResource(Res.string.ecomp_description_optional, form.category.displayName)
                    else stringResource(Res.string.ecomp_char_count, Formatters.count(form.title.length), Formatters.count(LedgerValidation.MAX_TITLE_LENGTH)),
                )
            },
            textStyle = MaterialTheme.typography.titleMedium,
            singleLine = true,
            colors = panelFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Light text on the ink panel: white, muted captions, the dark-theme error tone (all >= 4.5:1 on Ink and InkSoft). */
@Composable
internal fun panelFieldColors() = TextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White, errorTextColor = Color.White,
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
    focusedLabelColor = PanelMuted, unfocusedLabelColor = PanelMuted, errorLabelColor = OwesOrangeOnDark,
    focusedPrefixColor = PanelMuted, unfocusedPrefixColor = PanelMuted, errorPrefixColor = PanelMuted,
    focusedSupportingTextColor = PanelMuted, unfocusedSupportingTextColor = PanelMuted, errorSupportingTextColor = OwesOrangeOnDark,
    cursorColor = PanelAccent, errorCursorColor = OwesOrangeOnDark,
    selectionColors = TextSelectionColors(handleColor = PanelAccent, backgroundColor = PanelAccent.copy(alpha = 0.4f)),
)

/** The orange line as it reads on ink: cursor and selection on the panel. */
private val PanelAccent = Color(0xFFFF9A5C)

/**
 * The group or person on a glass capsule over the ink: its badge, its name, and a chevron when it can change. It swells
 * and lights under a finger ([liquidPress]).
 */
@Composable
private fun ContextCapsule(
    form: ExpenseForm,
    people: ComposerPeople,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actionDescription: String? = null,
) {
    // 24dp corners: a capsule at one line, still a pill when a long name or a large font wraps it.
    val shape = MaterialTheme.shapes.extraLarge
    val press = rememberLiquidPress()
    Row(
        modifier
            .liquidPress(press, shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(start = if (form.hasContext) 8.dp else 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (form.hasContext) ContextBadge(form, people, size = 28)
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onClick != null) {
            // No description when it would only repeat the label.
            Icon(Icons.Default.ArrowDropDown, contentDescription = actionDescription.takeIf { it != label }, tint = PanelMuted)
        }
    }
}

@Composable
private fun PanelText(text: String, color: Color, announce: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(horizontal = 8.dp).then(if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
    )
}

/**
 * A choice capsule (payer, date): 48dp, filled in the primary container when chosen, outlined when not; it swells
 * under a finger like glass ([liquidPress]). One of a selectable group; [description] replaces the label for TalkBack
 * when the label alone is ambiguous.
 */
@Composable
private fun Capsule(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    description: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val press = rememberLiquidPress()
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .liquidPress(press, CircleShape)
            .background(if (selected) scheme.primaryContainer else scheme.surface)
            .border(1.dp, if (selected) scheme.primaryContainer else scheme.outlineVariant, CircleShape)
            .selectable(selected = selected, interactionSource = null, indication = press, role = Role.RadioButton, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(start = if (leading != null) 6.dp else 18.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (selected) scheme.onPrimaryContainer else scheme.onSurface) {
            leading?.invoke()
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Today / Yesterday / Choose date as capsules in one swipeable row (it runs to the screen edges past a 16dp form
 * padding). The third shows the picked date once it's neither; [onChoose] opens the date picker.
 */
@Composable
internal fun DateCapsules(selected: Long, locale: Locale, onPick: (Long) -> Unit, onChoose: () -> Unit) {
    val yesterday = remember { Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis }
    val isToday = sameDay(selected, System.currentTimeMillis())
    val isYesterday = sameDay(selected, yesterday)
    Row(
        Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Capsule(stringResource(Res.string.activity_day_today), isToday, onClick = { onPick(System.currentTimeMillis()) })
        Capsule(stringResource(Res.string.activity_day_yesterday), isYesterday, onClick = { onPick(yesterday) })
        val other = !isToday && !isYesterday
        Capsule(
            label = if (other) Formatters.shortDate(selected, locale) else stringResource(Res.string.ecomp_date_choose),
            selected = other,
            // Only when a date is showing; otherwise the label already says it.
            description = if (other) stringResource(Res.string.ecomp_date_choose) else null,
            leading = { Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(20.dp)) },
            onClick = onChoose,
        )
    }
}

/** Lets a horizontally scrolling row run to the screen edges, past the form's [by] side padding. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val extra = (by * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(placeable.width - extra, placeable.height) { placeable.place(-by.roundToPx(), 0) }
}

private fun sameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

/** Section header in Overview's SectionHeader style: titleMedium, a heading, more space above than below. */
@Composable
internal fun SectionLabel(text: String, top: Dp = 8.dp) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = top).semantics { heading() })
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Error below a non-text field; polite live region so TalkBack announces it. */
@Composable
internal fun FieldError(text: String?) {
    if (text != null) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun SupportingText(error: String?, fallback: String?) {
    when {
        error != null -> Text(error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        fallback != null -> Text(fallback)
    }
}
