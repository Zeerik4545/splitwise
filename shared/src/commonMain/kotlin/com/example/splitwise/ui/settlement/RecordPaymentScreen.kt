package com.example.splitwise.ui.settlement

import com.example.splitwise.ui.platform.BackHandler
import kotlin.time.Clock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextField
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.ui.expense.composer.DateCapsules
import com.example.splitwise.ui.expense.composer.panelFieldColors
import com.example.splitwise.ui.expense.money
import com.example.splitwise.ui.main.GlassButton
import com.example.splitwise.ui.main.keyboardDockInset
import com.example.splitwise.ui.main.rememberGlassBackdrop
import com.example.splitwise.ui.main.layerBackdrop
import com.example.splitwise.ui.main.GlassIconButton
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.example.splitwise.data.model.Member
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.main.BalanceLabels
import com.example.splitwise.ui.main.GlassCapsule
import com.example.splitwise.ui.main.PanelBalance
import com.example.splitwise.ui.main.PanelNote
import com.example.splitwise.ui.main.liquidPress
import com.example.splitwise.ui.main.placeOf
import com.example.splitwise.ui.main.rememberLiquidPress
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import com.example.splitwise.theme.lineColorFor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_settle_debt
import com.example.splitwise.resources.balance_metric_owe
import com.example.splitwise.resources.balance_metric_owed
import com.example.splitwise.resources.common_state_go_back
import com.example.splitwise.resources.ecomp_date
import com.example.splitwise.resources.group_settle_up
import com.example.splitwise.resources.mg_balance_with
import com.example.splitwise.resources.name_you
import com.example.splitwise.resources.pay_amount
import com.example.splitwise.resources.pay_amount_over
import com.example.splitwise.resources.pay_cancel
import com.example.splitwise.resources.pay_char_count
import com.example.splitwise.resources.pay_direct
import com.example.splitwise.resources.pay_in_group
import com.example.splitwise.resources.pay_not_party
import com.example.splitwise.resources.pay_note
import com.example.splitwise.resources.pay_nothing_body
import com.example.splitwise.resources.pay_nothing_title
import com.example.splitwise.resources.pay_owes_you
import com.example.splitwise.resources.pay_record
import com.example.splitwise.resources.pay_recording
import com.example.splitwise.resources.pay_save_failed
import com.example.splitwise.resources.pay_settled_now
import com.example.splitwise.resources.pay_title
import com.example.splitwise.resources.pay_you_owe
import com.example.splitwise.resources.person_even
import com.example.splitwise.resources.sdetail_someone
import com.example.splitwise.resources.settle_chooser_settle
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
import com.example.splitwise.domain.money.PlatformLocale
import com.example.splitwise.ui.format.defaultLocale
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
    val locale = defaultLocale()
    val routeDebt = route.fromId?.let { from ->
        val to = route.toId ?: return@let null
        val currency = route.currency?.let(Currencies::fromCode) ?: return@let null
        DebtRef(from, to, currency.code, route.groupId)
    }
    fun outstandingOf(debt: DebtRef): Money = viewModel.outstanding(debt.fromId, debt.toId, debt.currencyCode, debt.groupId)

    var draft by rememberSerializable(stateSerializer = PaymentDraft.serializer()) {
        mutableStateOf(PaymentDraft.start(newId(), Clock.System.now().toEpochMilliseconds(), routeDebt, routeDebt?.let(::outstandingOf), locale))
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // While saving, back (and iOS's edge swipe) waits, like the disabled close button.
    BackHandler(enabled = saving) {}
    val scope = rememberCoroutineScope()

    val debt = draft.debt
    val outstanding = debt?.let(::outstandingOf)
    val known = remember(uiState) { (uiState.displayMembers + me).associateBy { it.id } }
    val someone = stringResource(Res.string.sdetail_someone)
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
                onFailure = { draft = draft.copy(saveError = it.userMessage ?: getString(Res.string.pay_save_failed)) },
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
                // "Settle up" while choosing, as the button that opened it said; the form records the payment.
                title = { Text(stringResource(if (debt == null) Res.string.group_settle_up else Res.string.pay_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(
                        onClick = onCancel,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.pay_cancel),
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
        val typingInset = if (canRecord) keyboardDockInset(dockHeight) else 0.dp
        Box(Modifier.fillMaxSize()) {
        // Scrolls under the glass top bar and the floating button; its last field still clears the button.
        val content = Modifier
            .fillMaxSize()
            .padding(bottom = typingInset)
            .hazeSource(topBarHaze)
            .layerBackdrop(backdrop)
            .verticalScroll(scroll)
            .padding(top = padding.calculateTopPadding())
            .then(if (canRecord) Modifier.padding(bottom = dockHeight - typingInset) else Modifier.navigationBarsPadding())
            .padding(16.dp)
        when {
            debt == null -> DebtChooser(
                debts = viewModel.settleableDebts(route.groupId, route.personId),
                meId = me.id,
                groupId = route.groupId,
                personId = route.personId,
                nameOf = nameOf,
                memberOf = known::get,
                groupNameOf = { id -> uiState.groups.find { it.group.id == id }?.group?.name },
                locale = locale,
                onPick = { picked -> DebtRef.of(picked).let { draft = draft.withDebt(it, outstandingOf(it), locale) } },
                onBack = onCancel,
                modifier = content,
            )
            me.id !in setOf(debt.fromId, debt.toId) -> Message(stringResource(Res.string.pay_not_party), null, onCancel, content)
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
                        Text(stringResource(Res.string.pay_recording))
                    } else {
                        Text(stringResource(Res.string.pay_record))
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
private fun debtLine(debt: DebtRef, amount: Money, meId: String, nameOf: (String) -> String, locale: PlatformLocale): String =
    if (debt.fromId == meId) stringResource(Res.string.pay_you_owe, nameOf(debt.toId), Formatters.money(amount, locale))
    else stringResource(Res.string.pay_owes_you, nameOf(debt.fromId), Formatters.money(amount, locale))

/**
 * Settle up without a debt picked: the scope once on the ink panel ([groupId]'s line, or [personId]) with the user's
 * net over what's listed (per currency, never summed across), then a card per debt to pick, "You owe" first.
 */
@Composable
private fun DebtChooser(
    debts: List<Debt>,
    meId: String,
    groupId: String?,
    personId: String?,
    nameOf: (String) -> String,
    memberOf: (String) -> Member?,
    groupNameOf: (String) -> String?,
    locale: PlatformLocale,
    onPick: (Debt) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    if (debts.isEmpty()) {
        Message(stringResource(Res.string.pay_nothing_title), stringResource(Res.string.pay_nothing_body), onBack, modifier)
        return
    }
    val (youOwe, owed) = debts.partition { it.fromMemberId == meId }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaymentPanel(Modifier.semantics(mergeDescendants = true) {}) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    groupId != null -> ContextChip(groupId, placeOf(groupId, groupNameOf), groupNameOf(groupId))
                    personId != null -> ContextChip(null, stringResource(Res.string.mg_balance_with, nameOf(personId)), null)
                }
                debts.groupBy { it.amount.currency }.forEach { (currency, inCurrency) ->
                    val net = inCurrency.fold(Money.zero(currency)) { sum, d -> if (d.toMemberId == meId) sum + d.amount else sum - d.amount }
                    if (net.isZero) PanelNote(stringResource(Res.string.person_even, currency.code)) else PanelBalance(net)
                }
            }
        }
        listOf(Res.string.balance_metric_owe to youOwe, Res.string.balance_metric_owed to owed).forEach { (title, section) ->
            if (section.isNotEmpty() && youOwe.isNotEmpty() && owed.isNotEmpty()) SectionLabel(stringResource(title))
            section.forEach { debt ->
                // The place only when the debts can span groups; a group's is on the panel.
                val place = if (groupId == null) placeOf(debt.groupId, groupNameOf) else null
                DebtCard(debt, meId, nameOf, memberOf, place, locale, onClick = { onPick(debt) })
            }
        }
    }
}

/**
 * One debt to settle, as the People tab shows a person: avatar and name, the amount coloured by who owes, and a Settle
 * capsule. The whole card is the one target (liquid press), read as "Settle up: Hana owes you €73.70".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtCard(
    debt: Debt,
    meId: String,
    nameOf: (String) -> String,
    memberOf: (String) -> Member?,
    place: String?,
    locale: PlatformLocale,
    onClick: () -> Unit,
) {
    val otherId = if (debt.fromMemberId == meId) debt.toMemberId else debt.fromMemberId
    val person = memberOf(otherId)
    val name = nameOf(otherId)
    val description = stringResource(Res.string.a11y_settle_debt, listOfNotNull(debtLine(DebtRef.of(debt), debt.amount, meId, nameOf, locale), place).joinToString(", "))
    val stacked = LocalDensity.current.fontScale >= 1.5f // large font: amount and Settle go under the name
    val press = rememberLiquidPress()
    val shape = MaterialTheme.shapes.extraLarge
    val end = @Composable {
        BalanceLabels(listOf(if (debt.toMemberId == meId) debt.amount else -debt.amount))
        Text(
            stringResource(Res.string.settle_chooser_settle),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .liquidPress(press, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onClick)
            // One stop for TalkBack: the capsule is drawn, not a second button.
            .clearAndSetSemantics { contentDescription = description }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBadge(person?.initials ?: name.take(1), person?.avatarColorHex ?: otherId.hashCode().toLong())
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            place?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (stacked) {
                FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) { end() }
            }
        }
        if (!stacked) end()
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
    locale: PlatformLocale,
    onChange: (PaymentDraft) -> Unit,
    onPickDate: () -> Unit,
    modifier: Modifier,
) {
    val money = { m: Money -> Formatters.money(m, locale) }
    val you = stringResource(Res.string.name_you)
    val line = debt.groupId?.let { lineColorFor(it).fill } ?: MaterialTheme.colorScheme.primary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldError(draft.saveError)
        // The signage panel, as on Add expense: where, who pays whom on the line, and the amount as the headline figure.
        PaymentPanel {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ContextChip(debt.groupId, groupName?.let { stringResource(Res.string.pay_in_group, it) } ?: stringResource(Res.string.pay_direct), groupName)
                StationPair(
                    from = if (debt.fromId == meId) you else nameOf(debt.fromId),
                    to = if (debt.toId == meId) you else nameOf(debt.toId),
                    lineColor = line,
                    textColor = PanelText,
                    mutedColor = PanelMuted,
                )
                Text(
                    if (outstanding.isPositive) debtLine(debt, outstanding, meId, nameOf, locale) else stringResource(Res.string.pay_settled_now),
                    style = MaterialTheme.typography.bodyLarge.money(),
                    color = PanelMuted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (outstanding.isPositive) {
                val amountError = when (val check = draft.checkAmount(outstanding, locale)) {
                    is AmountCheck.Invalid -> if (draft.showErrors) stringResource(check.reason.messageRes()) else null
                    // Overpayment is shown as soon as it's typed, with the maximum.
                    is AmountCheck.OverMax -> stringResource(Res.string.pay_amount_over, money(check.max))
                    else -> null
                }
                TextField(
                    value = draft.amountText,
                    onValueChange = {
                        if (MoneyParser.isTypable(it, Currencies.minorDigits(debt.currencyCode), locale)) onChange(draft.copy(amountText = it))
                    },
                    label = { Text(stringResource(Res.string.pay_amount, debt.currency)) },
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

        SectionLabel(stringResource(Res.string.ecomp_date))
        DateCapsules(draft.dateMillis, locale, onPick = { onChange(draft.copy(dateMillis = it)) }, onChoose = onPickDate)

        OutlinedTextField(
            value = draft.note,
            onValueChange = { if (it.length <= SettlementPolicy.MAX_NOTE_LENGTH) onChange(draft.copy(note = it)) },
            label = { Text(stringResource(Res.string.pay_note)) },
            supportingText = { Text(stringResource(Res.string.pay_char_count, Formatters.count(draft.note.length), Formatters.count(SettlementPolicy.MAX_NOTE_LENGTH))) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** The composer route for settling [debt] (its group, or direct when it has none). */
fun recordPaymentFor(debt: Debt) = RecordPayment(debt.fromMemberId, debt.toMemberId, debt.amount.currency.code, debt.groupId)

/** Nothing to do here (nothing to settle, not the user's payment): why, on the ink panel, then a glass Go back. */
@Composable
internal fun Message(title: String, body: String?, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PaymentPanel(Modifier.semantics(mergeDescendants = true) {}) {
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = PanelText)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
            }
        }
        GlassCapsule(stringResource(Res.string.common_state_go_back), Icons.AutoMirrored.Filled.ArrowBack, onBack)
    }
}
