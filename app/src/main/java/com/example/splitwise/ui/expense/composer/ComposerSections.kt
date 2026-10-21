package com.example.splitwise.ui.expense.composer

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
import androidx.compose.material3.SelectableDates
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
import androidx.compose.ui.res.stringResource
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
import com.example.splitwise.R
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.lineColorFor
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
) {
    fun name(id: String): String = if (id == currentUserId) youLabel else known[id]?.name ?: formerLabel

    fun isGuest(id: String): Boolean = known[id]?.isGuest == true

    fun group(id: String?): GroupUiModel? = groups.find { it.group.id == id }

    fun member(id: String): Member? = known[id]

    fun contextName(form: ExpenseForm): String? =
        form.groupId?.let { group(it)?.group?.name ?: formerLabel } ?: form.personId?.let(::name)

    /** Everyone who may pay or share in the form's context, plus anyone the form already has. */
    fun candidates(form: ExpenseForm): List<String> {
        val base = when {
            form.groupId != null -> group(form.groupId)?.members?.map { it.id }.orEmpty()
            form.personId != null -> listOf(currentUserId, form.personId)
            else -> emptyList()
        }
        return (base + form.participantIds + listOfNotNull(form.payerId.takeIf { it.isNotBlank() })).distinct()
    }
}

private enum class Pick { CONTEXT, PAYER }

private const val GROUP_PREFIX = "g:"
private const val PERSON_PREFIX = "p:"

/** More people than this and Paid by becomes a searchable picker instead of chips. */
private const val MAX_PAYER_CHIPS = 6

/** The scrolling form: context, amount (the hero), description, payer, split, date, category, notes. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ComposerFormSections(
    draft: ComposerDraft,
    people: ComposerPeople,
    allocation: Allocation,
    locale: Locale,
    onChange: (ExpenseForm) -> Unit,
    onMethod: (SplitMethodKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = draft.form
    val errors = if (draft.showErrors) form.validate(locale) else FormErrors()
    var picking by rememberSaveable { mutableStateOf<Pick?>(null) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val guestBadge = stringResource(R.string.badge_guest)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Context, marked with its line badge (or the person's avatar).
        SectionLabel(stringResource(R.string.ecomp_context), top = 0.dp)
        val contextName = people.contextName(form)
        if (draft.editing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ContextBadge(form, people)
                Text(contextName.orEmpty(), style = MaterialTheme.typography.titleMedium)
            }
            Hint(stringResource(R.string.ecomp_context_fixed))
        } else {
            val contextError = if (errors.context) stringResource(R.string.ecomp_context_error) else null
            PickerField(
                value = contextName ?: stringResource(R.string.ecomp_context_choose),
                actionDescription = stringResource(R.string.ecomp_context_choose),
                onClick = { picking = Pick.CONTEXT },
                modifier = Modifier.semantics { contextError?.let { error(it) } },
                leading = if (form.hasContext) { { ContextBadge(form, people) } } else null,
            )
            FieldError(contextError)
        }

        // Amount: the hero, large tabular figures in the context's currency.
        val amountError = errors.amount?.let { stringResource(it.messageRes()) }
        TextField(
            value = form.amountText,
            onValueChange = { onChange(form.copy(amountText = it)) },
            label = { Text(stringResource(R.string.ecomp_amount, form.currency)) },
            prefix = {
                Text(
                    form.currency,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
            },
            textStyle = MaterialTheme.typography.displaySmall.money(),
            isError = amountError != null,
            supportingText = amountError?.let { { SupportingText(it, null) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { amountError?.let { error(it) } },
        )
        if (form.groupId == null && form.personId != null) {
            if (draft.editing) {
                Hint(stringResource(R.string.ecomp_currency_fixed))
            } else {
                CurrencyPicker(selected = form.currencyCode, onSelect = { onChange(form.copy(currency = it.code)) })
            }
        }

        // Description
        val titleError = if (errors.title) stringResource(R.string.ecomp_description_error) else null
        OutlinedTextField(
            value = form.title,
            onValueChange = { if (it.length <= LedgerValidation.MAX_TITLE_LENGTH) onChange(form.copy(title = it)) },
            label = { Text(stringResource(R.string.ecomp_description)) },
            isError = titleError != null,
            supportingText = {
                SupportingText(titleError, stringResource(R.string.ecomp_char_count, form.title.length, LedgerValidation.MAX_TITLE_LENGTH))
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { titleError?.let { error(it) } },
        )

        // Paid by: one chip per person; a searchable picker for big groups.
        if (form.hasContext) {
            SectionLabel(stringResource(R.string.ecomp_paid_by))
            val payerError = if (errors.payer) stringResource(R.string.ecomp_paid_by_choose) else null
            val candidates = people.candidates(form)
            if (candidates.size <= MAX_PAYER_CHIPS) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.semantics { payerError?.let { error(it) } },
                ) {
                    candidates.forEach { id ->
                        val name = people.name(id)
                        val selected = form.payerId == id
                        val label = stringResource(R.string.metro_exp_paid_by_option, name)
                        FilterChip(
                            selected = selected,
                            onClick = { onChange(form.copy(payerId = id)) },
                            label = { Text(name) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
                        )
                    }
                }
            } else {
                PickerField(
                    value = form.payerId.takeIf { it.isNotBlank() }?.let(people::name) ?: stringResource(R.string.ecomp_paid_by_choose),
                    actionDescription = stringResource(R.string.ecomp_paid_by_choose),
                    onClick = { picking = Pick.PAYER },
                    modifier = Modifier.semantics { payerError?.let { error(it) } },
                )
            }
            FieldError(payerError)

            SplitSection(form, people, allocation, errors.split, locale, onChange, onMethod)
        }

        // Date
        SectionLabel(stringResource(R.string.ecomp_date))
        PickerField(
            value = Formatters.shortDate(form.dateMillis, locale),
            actionDescription = stringResource(R.string.ecomp_date_choose),
            onClick = { pickingDate = true },
            leading = { Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        )

        // Category
        SectionLabel(stringResource(R.string.ecomp_category))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpenseCategory.presets.forEach { category ->
                FilterChip(
                    selected = form.category == category,
                    onClick = { onChange(form.copy(category = category)) },
                    label = { Text(category.displayName) },
                    leadingIcon = { Icon(category.icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        // Notes
        OutlinedTextField(
            value = form.notes,
            onValueChange = { if (it.length <= LedgerValidation.MAX_NOTES_LENGTH) onChange(form.copy(notes = it)) },
            label = { Text(stringResource(R.string.ecomp_notes)) },
            supportingText = { Text(stringResource(R.string.ecomp_char_count, form.notes.length, LedgerValidation.MAX_NOTES_LENGTH)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }

    when (picking) {
        null -> Unit
        Pick.CONTEXT -> SearchablePickerDialog(
            title = stringResource(R.string.ecomp_context_choose),
            options = people.groups.map { PickerOption(GROUP_PREFIX + it.group.id, it.group.name, stringResource(R.string.ecomp_option_group, it.group.currency.code)) } +
                people.friends.map { PickerOption(PERSON_PREFIX + it.id, it.name, stringResource(R.string.ecomp_option_person)) },
            selectedIds = setOfNotNull(form.groupId?.let { GROUP_PREFIX + it }, form.personId?.let { PERSON_PREFIX + it }),
            multiSelect = false,
            onDismiss = { picking = null },
            onConfirm = { ids ->
                val id = ids.first()
                val group = people.group(id.removePrefix(GROUP_PREFIX))
                onChange(
                    if (id.startsWith(GROUP_PREFIX) && group != null) {
                        form.withGroup(group.group.id, group.group.currency, group.members.map { it.id }, people.currentUserId)
                    } else {
                        form.withPerson(id.removePrefix(PERSON_PREFIX), people.currentUserId)
                    },
                )
                picking = null
            },
        )
        Pick.PAYER -> SearchablePickerDialog(
            title = stringResource(R.string.ecomp_paid_by),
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
internal fun ContextBadge(form: ExpenseForm, people: ComposerPeople, size: Int = 32) {
    val group = people.group(form.groupId)
    when {
        group != null -> LineBadge(group.group.id, group.group.name, size = size)
        form.personId != null -> people.member(form.personId)?.let {
            Box(Modifier.clearAndSetSemantics {}) { AvatarBadge(it.initials, it.avatarColorHex, size = size.dp) }
        }
    }
}

/** The context's line colour for routes; direct expenses ride the primary line. */
@Composable
internal fun contextLine(groupId: String?): Color =
    if (groupId != null) lineColorFor(groupId).fill else MaterialTheme.colorScheme.primary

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
    SectionLabel(stringResource(R.string.ecomp_split_method))
    val methods = listOf(
        SplitMethodKind.EQUAL to R.string.ecomp_method_equal,
        SplitMethodKind.EXACT to R.string.ecomp_method_exact,
        SplitMethodKind.PERCENTAGE to R.string.ecomp_method_percent,
        SplitMethodKind.SHARES to R.string.ecomp_method_shares,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        methods.forEachIndexed { index, (kind, label) ->
            SegmentedButton(
                selected = form.method == kind,
                onClick = { onMethod(kind) },
                shape = SegmentedButtonDefaults.itemShape(index, methods.size),
                // No check mark: the filled segment already says which, and four labels need the width.
                icon = {},
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(label)) }
        }
    }

    SectionLabel(stringResource(R.string.ecomp_split_between))
    Column {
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
                        text = if (people.isGuest(id)) stringResource(R.string.member_name_guest, name) else name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    allocation.shares[id]?.takeIf { included }?.let {
                        Text(Formatters.money(it, locale), style = MaterialTheme.typography.titleSmall.money())
                    }
                }
                if (included && form.method != SplitMethodKind.EQUAL) {
                    SplitInput(form, id, people, allocation, onChange)
                }
            }
        }
    }
    equalLeftover(form, allocation)?.let { (unit, ids) ->
        Hint(stringResource(R.string.metro_exp_rounding, Formatters.money(unit, locale), ids.joinToString(", ", transform = people::name)))
    }
    FieldError(if (showSplitError) stringResource(R.string.ecomp_split_error) else null)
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
private fun SplitInput(form: ExpenseForm, id: String, people: ComposerPeople, allocation: Allocation, onChange: (ExpenseForm) -> Unit) {
    val you = id == people.currentUserId
    val name = people.name(id)
    val (label, invalid, keyboard) = when (form.method) {
        SplitMethodKind.EXACT -> Triple(
            if (you) stringResource(R.string.ecomp_input_exact_you) else stringResource(R.string.ecomp_input_exact, name),
            R.string.ecomp_input_invalid_exact, KeyboardType.Decimal,
        )
        SplitMethodKind.PERCENTAGE -> Triple(
            if (you) stringResource(R.string.ecomp_input_percent_you) else stringResource(R.string.ecomp_input_percent, name),
            R.string.ecomp_input_invalid_percent, KeyboardType.Decimal,
        )
        else -> Triple(
            if (you) stringResource(R.string.ecomp_input_shares_you) else stringResource(R.string.ecomp_input_shares, name),
            R.string.ecomp_input_invalid_shares, KeyboardType.Number,
        )
    }
    val inputError = if (id in allocation.badInputs) stringResource(invalid) else null
    OutlinedTextField(
        value = form.inputs[id].orEmpty(),
        onValueChange = { onChange(form.withInput(id, it)) },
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

/** Material 3 date picker; future dates can't be picked. Keeps the draft's time of day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseDatePicker(selected: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val today = localDateAsUtc(System.currentTimeMillis())
    val state = rememberDatePickerState(
        initialSelectedDateMillis = localDateAsUtc(selected),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
            override fun isSelectableYear(year: Int) = year <= Calendar.getInstance().get(Calendar.YEAR)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(utcDateAsLocal(it, keepTimeOf = selected)) }
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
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

/** A DatePicker UTC date at [keepTimeOf]'s local time of day, never later than now. */
internal fun utcDateAsLocal(utcMillis: Long, keepTimeOf: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val result = Calendar.getInstance().apply {
        timeInMillis = keepTimeOf
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
    return minOf(result, System.currentTimeMillis())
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
