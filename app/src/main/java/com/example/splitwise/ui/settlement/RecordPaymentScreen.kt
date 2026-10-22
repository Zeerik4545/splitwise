package com.example.splitwise.ui.settlement

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.ui.expense.composer.DateCapsules
import com.example.splitwise.ui.expense.composer.panelFieldColors
import com.example.splitwise.ui.expense.money
import com.example.splitwise.ui.main.GlassButton
import com.example.splitwise.ui.main.rememberGlassBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.example.splitwise.ui.main.GlassIconButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.ui.components.LineBadge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.example.splitwise.domain.money.MoneyParser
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
 * defaults to the whole debt and can't exceed it; "Record payment" saves straight from the form, checking
 * the amount against the debt as it is at that moment. The draft is one [PaymentDraft] in rememberSerializable.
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

    fun save() {
        val d = debt ?: return
        if (saving) return
        val settlement = draft.settlement(outstandingOf(d), locale)
        if (settlement == null) {
            draft = draft.copy(showErrors = true)
            return
        }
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

    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(R.string.pay_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(
                        onClick = onCancel,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.pay_cancel),
                        enabled = !saving,
                    )
                },
            )
        },
        // No inset padding from the Scaffold: the form runs to the bottom edge under the floating button.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val backdrop = rememberGlassBackdrop()
        val density = LocalDensity.current
        var dockHeight by remember { mutableStateOf(0.dp) }
        val canRecord = debt != null && outstanding != null && me.id in setOf(debt.fromId, debt.toId)
        Box(Modifier.fillMaxSize()) {
        // Scrolls under the glass top bar and the floating button; its last field still clears the button.
        val content = Modifier
            .fillMaxSize()
            .hazeSource(topBarHaze)
            .layerBackdrop(backdrop)
            .verticalScroll(scroll)
            .padding(top = padding.calculateTopPadding())
            .then(if (canRecord) Modifier.padding(bottom = dockHeight) else Modifier.navigationBarsPadding())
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

        if (canRecord) {
            // The primary action as orange glass, floating over the form like Add expense's.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                GlassButton(onClick = ::save, backdrop = backdrop, enabled = !saving && outstanding?.isPositive == true) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.pay_recording))
                    } else {
                        Text(stringResource(R.string.pay_record))
                    }
                }
            }
        }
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldError(draft.saveError)
        // The signage panel, as on Add expense: where, who pays whom on the line, and the amount as the headline figure.
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(if (dark) InkSoft else Ink)
                .padding(horizontal = 8.dp, vertical = 16.dp),
        ) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ContextChip(debt.groupId, groupName?.let { stringResource(R.string.pay_in_group, it) } ?: stringResource(R.string.pay_direct), groupName)
                StationPair(
                    from = if (debt.fromId == meId) you else nameOf(debt.fromId),
                    to = if (debt.toId == meId) you else nameOf(debt.toId),
                    lineColor = line,
                    textColor = PanelText,
                    mutedColor = PanelMuted,
                )
                Text(
                    if (outstanding.isPositive) debtLine(debt, outstanding, meId, nameOf, locale) else stringResource(R.string.pay_settled_now),
                    style = MaterialTheme.typography.bodyLarge.money(),
                    color = PanelMuted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (outstanding.isPositive) {
                val amountError = when (val check = draft.checkAmount(outstanding, locale)) {
                    is AmountCheck.Invalid -> if (draft.showErrors) stringResource(check.reason.messageRes()) else null
                    // Overpayment is shown as soon as it's typed, with the maximum.
                    is AmountCheck.OverMax -> stringResource(R.string.pay_amount_over, money(check.max))
                    else -> null
                }
                TextField(
                    value = draft.amountText,
                    onValueChange = {
                        if (MoneyParser.isTypable(it, Currencies.minorDigits(debt.currencyCode), locale)) onChange(draft.copy(amountText = it))
                    },
                    label = { Text(stringResource(R.string.pay_amount, debt.currency)) },
                    placeholder = { Text("0", style = MaterialTheme.typography.displayMedium.money(), color = PanelMuted.copy(alpha = 0.6f)) },
                    textStyle = MaterialTheme.typography.displayMedium.money(),
                    isError = amountError != null,
                    supportingText = amountError?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = panelFieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics { amountError?.let { error(it) } },
                )
            }
        }

        SectionLabel(stringResource(R.string.ecomp_date))
        DateCapsules(draft.dateMillis, locale, onPick = { onChange(draft.copy(dateMillis = it)) }, onChoose = onPickDate)

        OutlinedTextField(
            value = draft.note,
            onValueChange = { if (it.length <= SettlementPolicy.MAX_NOTE_LENGTH) onChange(draft.copy(note = it)) },
            label = { Text(stringResource(R.string.pay_note)) },
            supportingText = { Text(stringResource(R.string.pay_char_count, draft.note.length, SettlementPolicy.MAX_NOTE_LENGTH)) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** Where the payment belongs, as a glass capsule on the ink: the group's line badge and "In <group>" (or "Direct"). */
@Composable
private fun ContextChip(groupId: String?, label: String, groupName: String?) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .heightIn(min = 44.dp)
            .padding(start = if (groupId != null) 8.dp else 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groupId?.let { LineBadge(it, groupName.orEmpty(), size = 28) }
        Text(label, style = MaterialTheme.typography.titleSmall, color = PanelText)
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
