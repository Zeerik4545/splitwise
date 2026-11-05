package com.example.splitwise.ui.expense

import kotlin.time.Clock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.ui.main.GlassButton
import com.example.splitwise.ui.main.keyboardDockInset
import com.example.splitwise.ui.main.liquidGlass
import com.example.splitwise.ui.main.rememberGlassBackdrop
import com.example.splitwise.ui.main.GlassBackdrop
import com.example.splitwise.ui.main.layerBackdrop
import com.example.splitwise.ui.main.GlassIconButton
import com.example.splitwise.ui.platform.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.example.splitwise.theme.TabularFigures
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.splitwise.ui.main.GlassTopAppBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.ExpenseComposer
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.common_state_go_back
import com.example.splitwise.resources.ecomp_balanced
import com.example.splitwise.resources.ecomp_cancel
import com.example.splitwise.resources.ecomp_conflict_body
import com.example.splitwise.resources.ecomp_conflict_discard
import com.example.splitwise.resources.ecomp_conflict_review
import com.example.splitwise.resources.ecomp_conflict_title
import com.example.splitwise.resources.ecomp_discard_body
import com.example.splitwise.resources.ecomp_discard_confirm
import com.example.splitwise.resources.ecomp_discard_title
import com.example.splitwise.resources.ecomp_former_member
import com.example.splitwise.resources.ecomp_invalid_inputs
import com.example.splitwise.resources.ecomp_keep_editing
import com.example.splitwise.resources.ecomp_missing
import com.example.splitwise.resources.ecomp_needs_amount
import com.example.splitwise.resources.ecomp_needs_participants
import com.example.splitwise.resources.ecomp_needs_shares
import com.example.splitwise.resources.ecomp_over
import com.example.splitwise.resources.ecomp_percent_left
import com.example.splitwise.resources.ecomp_percent_over
import com.example.splitwise.resources.ecomp_personal
import com.example.splitwise.resources.ecomp_read_only
import com.example.splitwise.resources.ecomp_remaining
import com.example.splitwise.resources.ecomp_save
import com.example.splitwise.resources.ecomp_save_changes
import com.example.splitwise.resources.ecomp_save_failed
import com.example.splitwise.resources.ecomp_saving
import com.example.splitwise.resources.ecomp_switch_body
import com.example.splitwise.resources.ecomp_switch_confirm
import com.example.splitwise.resources.ecomp_switch_title
import com.example.splitwise.resources.ecomp_title_edit
import com.example.splitwise.resources.ecomp_title_new
import com.example.splitwise.resources.m8_retry_missing
import com.example.splitwise.resources.m8_retry_reason
import com.example.splitwise.resources.name_you
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.composer.Allocation
import com.example.splitwise.ui.expense.composer.ComposerDraft
import com.example.splitwise.ui.expense.composer.ComposerFormSections
import com.example.splitwise.ui.expense.composer.ComposerPeople
import com.example.splitwise.ui.expense.composer.ConflictSnapshot
import com.example.splitwise.ui.expense.composer.ExpenseForm
import com.example.splitwise.ui.expense.composer.Remainder
import com.example.splitwise.ui.expense.composer.allocation
import com.example.splitwise.ui.expense.composer.formFromExpense
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.domain.money.PlatformLocale
import com.example.splitwise.ui.format.defaultLocale
import kotlinx.coroutines.launch

/**
 * Full-screen expense composer. [route].expenseId == null creates (prefilled from groupId/personId);
 * otherwise edits that expense (requires a reason; conflicts surface the latest version). The dock's
 * button saves straight from the form; there's no separate review step.
 *
 * The whole draft (form, reason, pending conflict) is one serializable [ComposerDraft]
 * in `rememberSaveable`, so it survives rotation and process death.
 */
@Composable
fun ExpenseComposerScreen(
    route: ExpenseComposer,
    viewModel: SplitwiseViewModel,
    onSaved: (expenseId: String) -> Unit,
    onCancel: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val currentUser = uiState.currentUser
    val locale = defaultLocale()

    if (currentUser == null || !uiState.isLoaded || syncState is SyncState.Loading) {
        LoadingState(Modifier.fillMaxSize())
        return
    }
    val people = ComposerPeople(
        currentUserId = currentUser.id,
        groups = uiState.groups,
        friends = uiState.friends.map { it.member },
        known = (uiState.displayMembers + currentUser).associateBy { it.id },
        youLabel = stringResource(Res.string.name_you),
        formerLabel = stringResource(Res.string.ecomp_former_member),
        personalLabel = stringResource(Res.string.ecomp_personal),
    )

    val initial: () -> ComposerDraft
    val retryReason = stringResource(Res.string.m8_retry_reason)
    // Locals: smart casts don't cross modules (the nav keys are in shared).
    val retryOf = route.retryOf
    val expenseId = route.expenseId
    val personId = route.personId
    if (retryOf != null) {
        // M8: same id (idempotency key), prefilled from the rejected draft; saving again replaces the rejection.
        val rejected = viewModel.rejectedExpense(retryOf) ?: return Unavailable(Res.string.m8_retry_missing, onCancel)
        // Opens with the rejection reason above the form.
        initial = {
            ComposerDraft.forCreate(rejected.id, formFromExpense(rejected, currentUser.id, locale))
                .copy(showErrors = true, saveError = retryReason)
        }
    } else if (expenseId != null) {
        val expense = viewModel.findExpense(expenseId)
        when {
            expense == null -> return Unavailable(Res.string.ecomp_missing, onCancel)
            !viewModel.canModifyExpense(expense) -> return Unavailable(Res.string.ecomp_read_only, onCancel)
        }
        initial = { ComposerDraft.forEdit(expense, currentUser.id, locale) }
    } else {
        initial = {
            val blank = ExpenseForm(payerId = currentUser.id, currency = currentUser.preferredCurrency.code, dateMillis = Clock.System.now().toEpochMilliseconds())
            val group = people.group(route.groupId)
            val form = when {
                group != null -> blank.withGroup(group.group.id, group.group.currency, group.members.map { it.id }, currentUser.id)
                personId != null -> blank.withPerson(personId, currentUser.id)
                else -> blank
            }
            ComposerDraft.forCreate(newId(), form)
        }
    }
    ComposerContent(initial, people, locale, viewModel, onSaved, onCancel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposerContent(
    initial: () -> ComposerDraft,
    people: ComposerPeople,
    locale: PlatformLocale,
    viewModel: SplitwiseViewModel,
    onSaved: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by rememberSerializable(stateSerializer = ComposerDraft.serializer()) { mutableStateOf(initial()) }
    var pendingMethod by rememberSaveable { mutableStateOf<SplitMethodKind?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val allocation = draft.form.allocation(locale)
    val scroll = rememberScrollState()

    fun edit(form: ExpenseForm) {
        draft = draft.copy(form = form, saveError = null)
    }

    fun close() {
        if (draft.isDirty) confirmDiscard = true else onCancel()
    }

    /** Saves straight from the form; a form that isn't ready shows its field errors instead. */
    fun save() {
        val d = draft.copy(showErrors = true, saveError = null)
        draft = d
        val expense = d.expense(locale)
        if (saving || expense == null || d.unchanged(locale)) return
        if (!d.reasonValid) {
            scope.launch { scroll.animateScrollTo(scroll.maxValue) } // the reason is the form's last field
            return
        }
        saving = true
        scope.launch {
            val result = if (d.editing) {
                viewModel.updateExpense(expense, expectedVersion = d.loadedVersion, reason = d.reason.trim())
            } else {
                viewModel.addExpense(expense)
            }
            saving = false
            result.fold(
                // An edit is opened from the expense's detail screen; going back shows it updated.
                onSuccess = { if (d.editing) onCancel() else onSaved(it.id) },
                onFailure = { e ->
                    if (e is ExpenseConflictException) {
                        draft = draft.withConflict(e.latest, people.currentUserId, locale)
                    } else {
                        draft = draft.copy(saveError = e.userMessage ?: getString(Res.string.ecomp_save_failed))
                        scroll.animateScrollTo(0) // the error shows above the form
                    }
                },
            )
        }
    }

    // While saving, back (and iOS's edge swipe) does nothing, like the disabled close button; disabled, it would pop.
    BackHandler { if (!saving) close() }

    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = {
                    Text(
                        stringResource(if (draft.editing) Res.string.ecomp_title_edit else Res.string.ecomp_title_new),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    GlassIconButton(
                        onClick = ::close,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.ecomp_cancel),
                        enabled = !saving,
                    )
                },
            )
        },
        // No inset padding from the Scaffold: the form runs to the bottom edge under the floating dock.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val backdrop = rememberGlassBackdrop()
        val density = LocalDensity.current
        var dockHeight by remember { mutableStateOf(0.dp) }
        val typingInset = keyboardDockInset(dockHeight)
        Box(Modifier.fillMaxSize()) {
            // Scrolls under the glass top bar and the floating dock; its last field still clears the dock.
            val content = Modifier
                .fillMaxSize()
                .padding(bottom = typingInset)
                .hazeSource(topBarHaze)
                .layerBackdrop(backdrop)
                .verticalScroll(scroll)
                .padding(top = padding.calculateTopPadding(), bottom = dockHeight - typingInset)
                .padding(16.dp)
            ComposerFormSections(
                draft = draft,
                people = people,
                allocation = allocation,
                locale = locale,
                onChange = ::edit,
                onMethod = { method ->
                    if (draft.form.switchNeedsConfirm(method)) pendingMethod = method else edit(draft.form.withMethod(method))
                },
                onReason = { draft = draft.copy(reason = it) },
                modifier = content,
            )

            // Floating dock: what's wrong with the split (only while something is), on a glass pill, and the primary action as orange glass.
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (allocation.remainder != Remainder.Balanced && allocation.remainder != Remainder.NeedsAmount) {
                    AllocationPill(allocation, locale, backdrop)
                }
                GlassButton(onClick = ::save, backdrop = backdrop, enabled = !saving && !draft.unchanged(locale)) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.ecomp_saving))
                    } else {
                        Text(stringResource(if (draft.editing) Res.string.ecomp_save_changes else Res.string.ecomp_save))
                    }
                }
            }
        }
    }

    pendingMethod?.let { method ->
        AlertDialog(
            onDismissRequest = { pendingMethod = null },
            title = { Text(stringResource(Res.string.ecomp_switch_title)) },
            text = { Text(stringResource(Res.string.ecomp_switch_body)) },
            confirmButton = {
                TextButton(onClick = {
                    edit(draft.form.withMethod(method))
                    pendingMethod = null
                }) { Text(stringResource(Res.string.ecomp_switch_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pendingMethod = null }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(Res.string.ecomp_discard_title)) },
            text = { Text(stringResource(Res.string.ecomp_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onCancel()
                }) { Text(stringResource(Res.string.ecomp_discard_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(Res.string.ecomp_keep_editing)) } },
        )
    }
    draft.conflict?.let { conflict ->
        ConflictDialog(conflict, people, locale, onReview = { draft = draft.acceptConflict() }, onDiscard = onCancel)
    }
}

/** "Someone else changed this expense": review their version (keeps the reason) or discard. */
@Composable
private fun ConflictDialog(
    conflict: ConflictSnapshot,
    people: ComposerPeople,
    locale: PlatformLocale,
    onReview: () -> Unit,
    onDiscard: () -> Unit,
) {
    val form = conflict.form
    val total = (form.total(locale) as? MoneyParseResult.Ok)?.money
    AlertDialog(
        onDismissRequest = {}, // a choice is required
        title = { Text(stringResource(Res.string.ecomp_conflict_title)) },
        text = {
            Text(
                stringResource(
                    Res.string.ecomp_conflict_body,
                    people.name(conflict.updatedBy), form.title, total?.let { Formatters.money(it, locale) } ?: form.amountText,
                    people.name(form.payerId),
                ),
            )
        },
        confirmButton = { TextButton(onClick = onReview) { Text(stringResource(Res.string.ecomp_conflict_review)) } },
        dismissButton = { TextButton(onClick = onDiscard) { Text(stringResource(Res.string.ecomp_conflict_discard)) } },
    )
}

/** What's left (or over) to split; a polite live region so TalkBack hears the remainder change. */
@Composable
private fun AllocationPill(allocation: Allocation, locale: PlatformLocale, backdrop: GlassBackdrop) {
    val money = { m: Money -> Formatters.money(m, locale) }
    val percent = { bp: Int -> Formatters.percent(bp, locale) }
    // Denser glass than the bars (0.9): the status can be error red, which needs 4.5:1 over whatever scrolls by.
    Column(
        Modifier
            .liquidGlass(backdrop, MaterialTheme.shapes.extraLarge, surfaceAlpha = 0.9f)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val remainder = when (val r = allocation.remainder) {
            Remainder.NeedsAmount -> stringResource(Res.string.ecomp_needs_amount)
            Remainder.NeedsParticipants -> stringResource(Res.string.ecomp_needs_participants)
            Remainder.InvalidInputs -> stringResource(Res.string.ecomp_invalid_inputs)
            Remainder.NeedsShares -> stringResource(Res.string.ecomp_needs_shares)
            Remainder.Balanced -> stringResource(Res.string.ecomp_balanced)
            is Remainder.Remaining -> stringResource(Res.string.ecomp_remaining, money(r.amount))
            is Remainder.Over -> stringResource(Res.string.ecomp_over, money(r.amount))
            is Remainder.PercentLeft -> stringResource(Res.string.ecomp_percent_left, percent(r.basisPoints))
            is Remainder.PercentOver -> stringResource(Res.string.ecomp_percent_over, percent(r.basisPoints))
        }
        Text(
            remainder,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TabularFigures),
            color = if (allocation.isComplete) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Unavailable(message: StringResource, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(message), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(16.dp))
        Button(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.common_state_go_back)) }
    }
}
