package com.example.splitwise.ui.activity

import kotlin.time.Clock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import com.example.splitwise.ui.main.SectionHeader
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.activity_badge_group
import com.example.splitwise.resources.activity_badge_person
import com.example.splitwise.resources.activity_dates_title
import com.example.splitwise.resources.activity_day_today
import com.example.splitwise.resources.activity_day_yesterday
import com.example.splitwise.resources.activity_empty_body
import com.example.splitwise.resources.activity_empty_title
import com.example.splitwise.resources.activity_filter_clear
import com.example.splitwise.resources.activity_filter_context
import com.example.splitwise.resources.activity_filter_currency
import com.example.splitwise.resources.activity_filter_dates
import com.example.splitwise.resources.activity_filter_dates_range
import com.example.splitwise.resources.activity_filter_deleted
import com.example.splitwise.resources.activity_filter_expenses
import com.example.splitwise.resources.activity_filter_members
import com.example.splitwise.resources.activity_filter_payments
import com.example.splitwise.resources.activity_load_more
import com.example.splitwise.resources.activity_no_matches_body
import com.example.splitwise.resources.activity_no_matches_title
import com.example.splitwise.resources.activity_pick_all_context
import com.example.splitwise.resources.activity_pick_all_currencies
import com.example.splitwise.resources.activity_pick_context
import com.example.splitwise.resources.activity_pick_currency
import com.example.splitwise.resources.activity_search_hint
import com.example.splitwise.resources.illus_empty_activity
import com.example.splitwise.resources.picker_done
import com.example.splitwise.resources.search_clear
import com.example.splitwise.resources.shell_add_expense
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.activity.ActivityFilter
import com.example.splitwise.domain.activity.ActivityType
import com.example.splitwise.domain.activity.filtered
import com.example.splitwise.domain.activity.groupByDay
import com.example.splitwise.domain.activity.localDayRange
import com.example.splitwise.domain.activity.pageWindow
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.components.PickerOption
import com.example.splitwise.ui.components.SearchablePickerDialog
import com.example.splitwise.ui.format.Formatters

/** Survives rotation and process death, so filters stay put while a detail is open. */
private val ActivityFilterSaver = listSaver<ActivityFilter, Any?>(
    save = { listOf(it.types.joinToString(",") { t -> t.name }, it.groupId, it.personId, it.currency, it.fromMillis, it.toMillis) },
    restore = {
        ActivityFilter(
            types = (it[0] as String).split(",").filter(String::isNotEmpty).map(ActivityType::valueOf).toSet(),
            groupId = it[1] as String?,
            personId = it[2] as String?,
            currency = it[3] as String?,
            fromMillis = it[4] as Long?,
            toMillis = it[5] as Long?,
        )
    },
)

private enum class FilterDialog { CONTEXT, CURRENCY, DATES }

/** The Activity tab: date-grouped timeline with type/context/currency/date filters, search and paging. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActivityScreen(
    uiState: SplitwiseUiState,
    syncState: SyncState,
    onRetry: () -> Unit,
    onExpenseClick: (Expense) -> Unit,
    onAddExpense: () -> Unit,
    onSettlementClick: (com.example.splitwise.data.model.Settlement) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val me = uiState.currentUser?.id.orEmpty()
    val events = remember(uiState) { uiState.activityEvents() }
    var filter by rememberSaveable(stateSaver = ActivityFilterSaver) { mutableStateOf(ActivityFilter()) }
    var query by rememberSaveable { mutableStateOf("") }
    var pages by rememberSaveable { mutableIntStateOf(1) }
    var dialog by remember { mutableStateOf<FilterDialog?>(null) }
    var deletedId by rememberSaveable { mutableStateOf<String?>(null) }

    fun changeFilter(next: ActivityFilter) { filter = next; pages = 1 }
    fun changeQuery(next: String) { query = next; pages = 1 }

    SyncStateContainer(
        syncState = syncState,
        isEmpty = events.isEmpty(),
        onRetry = onRetry,
        modifier = modifier.fillMaxSize(),
        empty = {
            EmptyState(
                title = stringResource(Res.string.activity_empty_title),
                body = stringResource(Res.string.activity_empty_body),
                actionLabel = stringResource(Res.string.shell_add_expense),
                onAction = onAddExpense,
                illustration = Res.drawable.illus_empty_activity,
            )
        },
    ) {
        val matches = events.filtered(filter, query)
        val visible = matches.pageWindow(pages)
        val days = groupByDay(visible, Clock.System.now().toEpochMilliseconds())
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = ::changeQuery,
                label = { Text(stringResource(Res.string.activity_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { changeQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(Res.string.search_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            FilterRow(
                filter = filter,
                uiState = uiState,
                onChange = ::changeFilter,
                onOpen = { dialog = it },
                clearable = filter.isActive,
            )
            if (matches.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.activity_no_matches_title),
                    body = stringResource(Res.string.activity_no_matches_body),
                    actionLabel = stringResource(Res.string.activity_filter_clear),
                    onAction = { changeFilter(ActivityFilter()); changeQuery("") },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).testTag("activity_list"), // :benchmark scroll target
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalBottomGlassPadding.current),
                ) {
                    // The network's timetable: each day is one track, its events the stations on it.
                    days.forEach { day ->
                        stickyHeader(key = "day-${day.dayStartMillis}") { DayHeader(day.daysAgo, day.dayStartMillis) }
                        itemsIndexed(day.events, key = { _, it -> it.id }) { index, event ->
                            TimelineRow(
                                event = event,
                                currentUserId = me,
                                trackAbove = index > 0,
                                trackBelow = index < day.events.lastIndex,
                                dividerAbove = index > 0,
                                onClick = when (event) {
                                    is ActivityEvent.ExpenseAdded -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseEdited -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseDeleted -> { { deletedId = event.id } }
                                    is ActivityEvent.SettlementRecorded -> { { onSettlementClick(event.settlement) } }
                                    is ActivityEvent.GroupChanged -> null
                                },
                            )
                        }
                    }
                    if (matches.size > visible.size) {
                        item(key = "load-more") {
                            OutlinedButton(
                                onClick = { pages++ },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            ) {
                                Text(stringResource(Res.string.activity_load_more))
                            }
                        }
                    }
                }
            }
        }
    }

    when (dialog) {
        FilterDialog.CONTEXT -> {
            val all = stringResource(Res.string.activity_pick_all_context)
            val groupBadge = stringResource(Res.string.activity_badge_group)
            val personBadge = stringResource(Res.string.activity_badge_person)
            val options = listOf(PickerOption("", all)) +
                uiState.groups.map { PickerOption("g:${it.group.id}", it.group.name, badge = groupBadge) } +
                uiState.members.filter { it.id != me }.map { PickerOption("p:${it.id}", it.name, it.email.ifBlank { null }, personBadge) }
            val selected = filter.groupId?.let { "g:$it" } ?: filter.personId?.let { "p:$it" } ?: ""
            SearchablePickerDialog(
                title = stringResource(Res.string.activity_pick_context),
                options = options,
                selectedIds = setOf(selected),
                multiSelect = false,
                onDismiss = { dialog = null },
                onConfirm = {
                    val id = it.firstOrNull().orEmpty()
                    changeFilter(
                        filter.copy(
                            groupId = id.removePrefix("g:").takeIf { id.startsWith("g:") },
                            personId = id.removePrefix("p:").takeIf { id.startsWith("p:") },
                        ),
                    )
                    dialog = null
                },
            )
        }
        FilterDialog.CURRENCY -> {
            val options = listOf(PickerOption("", stringResource(Res.string.activity_pick_all_currencies))) +
                events.mapNotNull { it.currency }.distinct().sorted().map { PickerOption(it, it) }
            SearchablePickerDialog(
                title = stringResource(Res.string.activity_pick_currency),
                options = options,
                selectedIds = setOf(filter.currency.orEmpty()),
                multiSelect = false,
                onDismiss = { dialog = null },
                onConfirm = {
                    changeFilter(filter.copy(currency = it.firstOrNull()?.takeIf(String::isNotEmpty)))
                    dialog = null
                },
            )
        }
        FilterDialog.DATES -> DateRangeDialog(
            onDismiss = { dialog = null },
            onConfirm = { from, to ->
                val (start, end) = localDayRange(from, to)
                changeFilter(filter.copy(fromMillis = start, toMillis = end))
                dialog = null
            },
        )
        null -> Unit
    }

    (events.find { it.id == deletedId } as? ActivityEvent.ExpenseDeleted)?.let {
        DeletedExpenseDialog(it, me, onDismiss = { deletedId = null })
    }
}

@Composable
private fun DayHeader(daysAgo: Int, dayStartMillis: Long) {
    val label = when (daysAgo) {
        0 -> stringResource(Res.string.activity_day_today)
        1 -> stringResource(Res.string.activity_day_yesterday)
        else -> Formatters.shortDate(dayStartMillis)
    }
    // Opaque, so rows scrolling under the sticky header don't show through.
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) { SectionHeader(label) }
}

@Composable
private fun FilterRow(
    filter: ActivityFilter,
    uiState: SplitwiseUiState,
    onChange: (ActivityFilter) -> Unit,
    onOpen: (FilterDialog) -> Unit,
    clearable: Boolean,
) {
    fun toggle(type: ActivityType) =
        onChange(filter.copy(types = if (type in filter.types) filter.types - type else filter.types + type))

    val contextLabel = filter.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }
        ?: filter.personId?.let { id -> uiState.displayMembers.find { it.id == id }?.name }
    val from = filter.fromMillis
    val to = filter.toMillis
    val datesLabel = if (from != null && to != null) {
        stringResource(
            Res.string.activity_filter_dates_range,
            Formatters.shortDate(from), Formatters.shortDate(to - 1),
        )
    } else null
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        @Composable
        fun TypeChip(type: ActivityType, label: StringResource) {
            val on = type in filter.types
            FilterChip(
                selected = on,
                onClick = { toggle(type) },
                label = { Text(stringResource(label)) },
                leadingIcon = if (on) { { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) } } else null,
            )
        }

        // Picker chips open a dialog: the drop-down arrow says so.
        @Composable
        fun PickerChip(selected: Boolean, text: String, dialog: FilterDialog) = FilterChip(
            selected = selected,
            onClick = { onOpen(dialog) },
            label = { Text(text) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
        )

        TypeChip(ActivityType.EXPENSES, Res.string.activity_filter_expenses)
        TypeChip(ActivityType.PAYMENTS, Res.string.activity_filter_payments)
        TypeChip(ActivityType.DELETED, Res.string.activity_filter_deleted)
        TypeChip(ActivityType.MEMBERS, Res.string.activity_filter_members)
        PickerChip(contextLabel != null, contextLabel ?: stringResource(Res.string.activity_filter_context), FilterDialog.CONTEXT)
        PickerChip(filter.currency != null, filter.currency ?: stringResource(Res.string.activity_filter_currency), FilterDialog.CURRENCY)
        PickerChip(datesLabel != null, datesLabel ?: stringResource(Res.string.activity_filter_dates), FilterDialog.DATES)
        if (clearable) TextButton(onClick = { onChange(ActivityFilter()) }) { Text(stringResource(Res.string.activity_filter_clear)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(onDismiss: () -> Unit, onConfirm: (fromUtc: Long, toUtc: Long) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val from = state.selectedStartDateMillis ?: return@TextButton
                    onConfirm(from, state.selectedEndDateMillis ?: from)
                },
            ) { Text(stringResource(Res.string.picker_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = { Text(stringResource(Res.string.activity_dates_title), Modifier.padding(16.dp)) },
            modifier = Modifier.height(500.dp),
        )
    }
}
