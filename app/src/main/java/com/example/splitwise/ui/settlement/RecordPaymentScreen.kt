package com.example.splitwise.ui.settlement

import com.example.splitwise.ui.main.GlassIconButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.ui.components.LineBadge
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.R
import com.example.splitwise.RecordPayment
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.newId
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.components.messageRes
import com.example.splitwise.ui.expense.composer.ExpenseDatePicker
import com.example.splitwise.ui.expense.composer.FieldError
import com.example.splitwise.ui.expense.composer.SectionLabel
import com.example.splitwise.ui.format.Formatters
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Full-screen "Record payment" composer (M6, UC-08). Starts from one debt ([route] from/to/currency/
 * group); without one it lists the user's debts in scope, or says there's nothing to settle. The amount
 * defaults to the whole debt and can't exceed it; a review step comes before saving, and the debt is
 * checked again at save time. The draft is one [PaymentDraft] in rememberSerializable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentScreen(
    route: RecordPayment,
    viewModel: SplitwiseViewModel,
    onSaved: (settlementId: String) -> Unit,
    onCancel: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val me = uiState.currentUser
    if (me == null || !uiState.isLoaded || syncState is SyncState.Loading) {
        LoadingState(Modifier.fillMaxSize())
        return
    }
    val locale = Locale.getDefault()
    val routeDebt = route.fromId?.let { from ->
        val to = route.toId ?: return@let null
        val currency = route.currency?.let(Currencies::fromCode) ?: return@let null
        DebtRef(from, to, currency.code, route.groupId)
    }
    fun outstandingOf(debt: DebtRef): Money = viewModel.outstanding(debt.fromId, debt.toId, debt.currencyCode, debt.groupId)

    var draft by rememberSerializable(stateSerializer = PaymentDraft.serializer()) {
        mutableStateOf(PaymentDraft.start(newId(), System.currentTimeMillis(), routeDebt, routeDebt?.let(::outstandingOf), locale))
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    val debt = draft.debt
    val outstanding = debt?.let(::outstandingOf)
    val known = remember(uiState) { (uiState.displayMembers + me).associateBy { it.id } }
    val someone = stringResource(R.string.sdetail_someone)
    val nameOf: (String) -> String = { known[it]?.name ?: someone }
    val groupName = debt?.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }

    fun close() {
        if (draft.reviewing) draft = draft.copy(reviewing = false, saveError = null) else onCancel()
    }

    fun save() {
        val d = debt ?: return
        if (saving) return
        val fresh = outstandingOf(d)
        val checked = draft.revalidated(fresh, locale)
        if (checked != draft) {
            draft = checked // the debt moved: show the refreshed review (or the form) before saving
            return
        }
        val settlement = draft.settlement(fresh, locale) ?: return
        saving = true
        scope.launch {
            val result = viewModel.settleUp(settlement)
            saving = false
            result.fold(
                onSuccess = { onSaved(it.id) },
                onFailure = { draft = draft.copy(saveError = it.message ?: resources.getString(R.string.pay_save_failed)) },
            )
        }
    }

    BackHandler(enabled = !saving) { close() }

    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(if (draft.reviewing) R.string.pay_title_review else R.string.pay_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(
                        onClick = ::close,
                        icon = if (draft.reviewing) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
                        contentDescription = stringResource(if (draft.reviewing) R.string.pay_back_to_form else R.string.pay_cancel),
                        enabled = !saving,
                    )
                },
            )
        },
        bottomBar = {
            if (debt != null && outstanding != null && me.id in setOf(debt.fromId, debt.toId)) {
                Surface(modifier = Modifier.imePadding()) {
                    Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        if (draft.reviewing) {
                            Button(onClick = ::save, enabled = !saving, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) {
                                if (saving) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.pay_recording))
                                } else {
                                    Text(stringResource(R.string.pay_record))
                                }
                            }
                        } else {
                            Button(
                                onClick = { draft = draft.review(outstanding, locale) },
                                enabled = outstanding.isPositive,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.pay_review)) }
                        }
                    }
                    }
                }
            }
        },
    ) { padding ->
        // Scrolls under the glass top bar; stops at the pinned action footer.
        val content = Modifier
            .fillMaxSize()
            .padding(bottom = padding.calculateBottomPadding())
            .consumeWindowInsets(padding)
            .hazeSource(topBarHaze)
            .verticalScroll(scroll)
            .padding(top = padding.calculateTopPadding())
            .padding(16.dp)
        when {
            debt == null -> DebtChooser(
                debts = viewModel.settleableDebts(route.groupId, route.personId),
                meId = me.id,
                nameOf = nameOf,
                groupNameOf = { id -> uiState.groups.find { it.group.id == id }?.group?.name },
                locale = locale,
                onPick = { picked -> DebtRef.of(picked).let { draft = draft.withDebt(it, outstandingOf(it), locale) } },
                onBack = onCancel,
                modifier = content,
            )
            me.id !in setOf(debt.fromId, debt.toId) -> Message(stringResource(R.string.pay_not_party), null, onCancel, content)
            draft.reviewing && outstanding != null -> PaymentReview(draft, debt, outstanding, me.id, nameOf, groupName, locale, content)
            outstanding != null -> PaymentForm(
                draft = draft,
                debt = debt,
                outstanding = outstanding,
                meId = me.id,
                nameOf = nameOf,
                groupName = groupName,
                locale = locale,
                onChange = { draft = it.copy(saveError = null) },
                onPickDate = { pickingDate = true },
                modifier = content,
            )
        }
    }

    if (pickingDate) {
        ExpenseDatePicker(
            selected = draft.dateMillis,
            onPick = { draft = draft.copy(dateMillis = it) },
            onDismiss = { pickingDate = false },
        )
    }
}

/** "You owe Sarah $30.00" / "Sarah owes you $30.00". */
@Composable
private fun debtLine(debt: DebtRef, amount: Money, meId: String, nameOf: (String) -> String, locale: Locale): String =
    if (debt.fromId == meId) stringResource(R.string.pay_you_owe, nameOf(debt.toId), Formatters.money(amount, locale))
    else stringResource(R.string.pay_owes_you, nameOf(debt.fromId), Formatters.money(amount, locale))

@Composable
private fun DebtChooser(
    debts: List<Debt>,
    meId: String,
    nameOf: (String) -> String,
    groupNameOf: (String) -> String?,
    locale: Locale,
    onPick: (Debt) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    if (debts.isEmpty()) {
        Message(stringResource(R.string.pay_nothing_title), stringResource(R.string.pay_nothing_body), onBack, modifier)
        return
    }
    Column(modifier) {
        SectionLabel(stringResource(R.string.pay_choose_heading))
        Spacer(Modifier.height(4.dp))
        debts.forEach { debt ->
            val context = debt.groupId?.let(groupNameOf)?.let { stringResource(R.string.pay_in_group, it) } ?: stringResource(R.string.pay_direct)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { onPick(debt) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                debt.groupId?.let {
                    LineBadge(it, groupNameOf(it).orEmpty(), size = 32)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        debtLine(DebtRef.of(debt), debt.amount, meId, nameOf, locale),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TabularFigures),
                    )
                    Text(context, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PaymentForm(
    draft: PaymentDraft,
    debt: DebtRef,
    outstanding: Money,
    meId: String,
    nameOf: (String) -> String,
    groupName: String?,
    locale: Locale,
    onChange: (PaymentDraft) -> Unit,
    onPickDate: () -> Unit,
    modifier: Modifier,
) {
    val money = { m: Money -> Formatters.money(m, locale) }
    val you = stringResource(R.string.name_you)
    val line = debt.groupId?.let { lineColorFor(it).fill } ?: MaterialTheme.colorScheme.primary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Context first: which line, then who pays whom as two stations on it.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            debt.groupId?.let { LineBadge(it, groupName.orEmpty(), size = 24) }
            Text(
                groupName?.let { stringResource(R.string.pay_in_group, it) } ?: stringResource(R.string.pay_direct),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        StationPair(
            from = if (debt.fromId == meId) you else nameOf(debt.fromId),
            to = if (debt.toId == meId) you else nameOf(debt.toId),
            lineColor = line,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        if (outstanding.isPositive) {
            Text(debtLine(debt, outstanding, meId, nameOf, locale), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures))
        } else {
            Text(
                stringResource(R.string.pay_settled_now),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        val amountError = when (val check = draft.checkAmount(outstanding, locale)) {
            is AmountCheck.Invalid -> if (draft.showErrors) stringResource(check.reason.messageRes()) else null
            // Overpayment is shown as soon as it's typed, with the maximum.
            is AmountCheck.OverMax -> stringResource(R.string.pay_amount_over, money(check.max))
            else -> null
        }
        // The amount is the hero entry.
        OutlinedTextField(
            value = draft.amountText,
            onValueChange = { onChange(draft.copy(amountText = it)) },
            label = { Text(stringResource(R.string.pay_amount, debt.currency)) },
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = TabularFigures, textDirection = TextDirection.Ltr),
            isError = amountError != null,
            supportingText = {
                Text(
                    amountError ?: stringResource(R.string.pay_amount_max, money(outstanding)),
                    modifier = Modifier.semantics { if (amountError != null) liveRegion = LiveRegionMode.Polite },
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            enabled = outstanding.isPositive,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().semantics { amountError?.let { error(it) } },
        )

        val dateLabel = stringResource(R.string.pay_date, Formatters.shortDate(draft.dateMillis, locale))
        val chooseDate = stringResource(R.string.pay_date_choose)
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onPickDate,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = "$dateLabel. $chooseDate" },
            ) { Text(dateLabel) }

            OutlinedTextField(
                value = draft.note,
                onValueChange = { if (it.length <= SettlementPolicy.MAX_NOTE_LENGTH) onChange(draft.copy(note = it)) },
                label = { Text(stringResource(R.string.pay_note)) },
                supportingText = { Text(stringResource(R.string.pay_char_count, draft.note.length, SettlementPolicy.MAX_NOTE_LENGTH)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FieldError(draft.saveError)
    }
}

/** "You paid Sarah $25.00 for Beach Trip on Oct 20", what remains, and the note. */
@Composable
private fun PaymentReview(
    draft: PaymentDraft,
    debt: DebtRef,
    outstanding: Money,
    meId: String,
    nameOf: (String) -> String,
    groupName: String?,
    locale: Locale,
    modifier: Modifier,
) {
    val amount = (draft.checkAmount(outstanding, locale) as? AmountCheck.Ok)?.amount ?: return
    val money = { m: Money -> Formatters.money(m, locale) }
    val date = Formatters.shortDate(draft.dateMillis, locale)
    val youPaid = debt.fromId == meId
    val you = stringResource(R.string.name_you)
    val other = nameOf(if (youPaid) debt.toId else debt.fromId)
    val sentence = when {
        youPaid && groupName != null -> stringResource(R.string.pay_sentence_you_paid_group, other, money(amount), groupName, date)
        youPaid -> stringResource(R.string.pay_sentence_you_paid_direct, other, money(amount), date)
        groupName != null -> stringResource(R.string.pay_sentence_paid_you_group, other, money(amount), groupName, date)
        else -> stringResource(R.string.pay_sentence_paid_you_direct, other, money(amount), date)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draft.debtChanged) {
            Text(
                stringResource(R.string.pay_debt_changed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        PaymentPanel(money(amount)) {
            PanelParties(from = if (youPaid) you else other, to = if (youPaid) other else you)
        }
        Text(sentence, style = MaterialTheme.typography.bodyLarge)
        val remaining = outstanding - amount
        Text(
            if (remaining.isZero) stringResource(R.string.pay_settles_all) else stringResource(R.string.pay_remaining, money(remaining)),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures),
        )
        if (draft.note.isNotBlank()) {
            SectionLabel(stringResource(R.string.sdetail_note))
            Text(draft.note.trim(), style = MaterialTheme.typography.bodyMedium)
        }
        FieldError(draft.saveError)
    }
}

/** The composer route for settling [debt] (its group, or direct when it has none). */
fun recordPaymentFor(debt: Debt) = RecordPayment(debt.fromMemberId, debt.toMemberId, debt.amount.currency.code, debt.groupId)

@Composable
private fun Message(title: String, body: String?, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onBack, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.common_state_go_back)) }
    }
}
