package com.example.splitwise.ui.settlement

import com.example.splitwise.ui.platform.BackHandler
import kotlin.time.Clock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.getString
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.ecomp_date
import com.example.splitwise.resources.pay_char_count
import com.example.splitwise.resources.pay_note
import com.example.splitwise.resources.pay_nothing_body
import com.example.splitwise.resources.pay_nothing_title
import com.example.splitwise.resources.pay_recording
import com.example.splitwise.resources.pay_save_failed
import com.example.splitwise.resources.sdetail_someone
import com.example.splitwise.resources.settle_all_cancel
import com.example.splitwise.resources.settle_all_even
import com.example.splitwise.resources.settle_all_failed
import com.example.splitwise.resources.settle_all_line_they_pay
import com.example.splitwise.resources.settle_all_line_you_pay
import com.example.splitwise.resources.settle_all_panel
import com.example.splitwise.resources.settle_all_record
import com.example.splitwise.resources.settle_all_saved
import com.example.splitwise.resources.settle_all_they_pay
import com.example.splitwise.resources.settle_all_title
import com.example.splitwise.resources.settle_all_you_pay
import com.example.splitwise.data.SyncState
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.ledger.personBalance
import com.example.splitwise.theme.OwedGreenOnDark
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.composer.DateCapsules
import com.example.splitwise.ui.expense.composer.ExpenseDatePicker
import com.example.splitwise.ui.expense.composer.FieldError
import com.example.splitwise.ui.expense.composer.SectionLabel
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.GlassButton
import com.example.splitwise.ui.main.keyboardDockInset
import com.example.splitwise.ui.main.GlassIconButton
import com.example.splitwise.ui.main.GlassTopAppBar
import com.example.splitwise.ui.main.InkPanel
import com.example.splitwise.ui.main.PanelBalance
import com.example.splitwise.ui.main.PanelDebtLine
import com.example.splitwise.ui.main.PanelNote
import com.example.splitwise.ui.main.loadPlaceOf
import com.example.splitwise.ui.main.placeOf
import com.example.splitwise.ui.main.rememberGlassBackdrop
import com.example.splitwise.ui.main.layerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.example.splitwise.domain.money.PlatformLocale
import com.example.splitwise.ui.format.defaultLocale
import kotlinx.coroutines.launch

/**
 * "Settle up with <person>" everywhere: the cash that changes hands per currency, the payment it records in each group
 * and direct ([SettlementPolicy.settleAllWith]), a date and an optional note, then one "Record all". The payments are
 * planned again from the ledger at save time, each through the normal payment path. If some fail, it says which were
 * and weren't recorded and stays; the recorded ones drop off the plan, so Record all tries only what's still open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettleAllScreen(
    personId: String,
    viewModel: SplitwiseViewModel,
    /** Everything recorded: back to the person, whose panel now says you're settled up. */
    onSaved: () -> Unit,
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
    val name = uiState.displayMembers.find { it.id == personId }?.name ?: stringResource(Res.string.sdetail_someone)
    val balances = personBalance(me.id, personId, uiState.overallDebts)
    val groupNameOf = { id: String -> uiState.groups.find { it.group.id == id }?.group?.name }

    var dateMillis by rememberSaveable { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    var note by rememberSaveable { mutableStateOf("") }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var saveError by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    // While saving, back (and iOS's edge swipe) waits, like the disabled close button.
    BackHandler(enabled = saving) {}
    val scope = rememberCoroutineScope()

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            val result = viewModel.settleAllWith(personId, dateMillis, note)
            saving = false
            if (result.failed.isEmpty()) {
                onSaved()
            } else {
                // Never a silent half-success: where it was recorded, and where it wasn't with why.
                val places = (result.saved.map { it.groupId } + result.failed.map { it.first.groupId })
                    .distinct().associateWith { loadPlaceOf(it, groupNameOf) }
                val place = { groupId: String? -> places.getValue(groupId) }
                val unknown = getString(Res.string.pay_save_failed)
                saveError = listOfNotNull(
                    result.saved.takeIf { it.isNotEmpty() }
                        ?.let { saved -> getString(Res.string.settle_all_saved, saved.joinToString { place(it.groupId) }) },
                    getString(
                        Res.string.settle_all_failed,
                        result.failed.joinToString("; ") { (payment, error) -> "${place(payment.groupId)} (${error.userMessage ?: unknown})" },
                    ),
                ).joinToString(" ")
            }
        }
    }

    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(Res.string.settle_all_title, name), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(
                        onClick = onCancel,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.settle_all_cancel),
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
        val canRecord = balances.isNotEmpty()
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
            if (!canRecord) {
                Message(stringResource(Res.string.pay_nothing_title), stringResource(Res.string.pay_nothing_body), onCancel, content)
            } else {
                Column(content, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldError(saveError)
                    // What changes hands, per currency (never added together), then the payment recorded in each place.
                    InkPanel(stringResource(Res.string.settle_all_panel, name)) {
                        balances.forEach { balance ->
                            if (balance.net.isZero) {
                                PanelNote(stringResource(Res.string.settle_all_even, balance.net.currency.code))
                            } else {
                                PanelBalance(
                                    net = balance.net,
                                    owedCaption = stringResource(Res.string.settle_all_they_pay, name),
                                    oweCaption = stringResource(Res.string.settle_all_you_pay, name),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        balances.flatMap { it.contexts }.forEach { context ->
                            val place = placeOf(context.groupId, groupNameOf)
                            if (context.amount.isPositive) {
                                val line = stringResource(Res.string.settle_all_line_they_pay, place, name, Formatters.money(context.amount, locale))
                                PanelDebtLine(line, OwedGreenOnDark)
                            } else {
                                val line = stringResource(Res.string.settle_all_line_you_pay, place, name, Formatters.money(-context.amount, locale))
                                PanelDebtLine(line, OwesOrangeOnDark)
                            }
                        }
                    }

                    SectionLabel(stringResource(Res.string.ecomp_date))
                    DateCapsules(dateMillis, locale, onPick = { dateMillis = it }, onChoose = { pickingDate = true })

                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= SettlementPolicy.MAX_NOTE_LENGTH) note = it },
                        label = { Text(stringResource(Res.string.pay_note)) },
                        supportingText = { Text(stringResource(Res.string.pay_char_count, Formatters.count(note.length), Formatters.count(SettlementPolicy.MAX_NOTE_LENGTH))) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }

                // The primary action as orange glass, floating over the form like Record payment's.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    GlassButton(onClick = ::save, backdrop = backdrop, enabled = !saving) {
                        if (saving) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.pay_recording))
                        } else {
                            Text(stringResource(Res.string.settle_all_record))
                        }
                    }
                }
            }
        }
    }

    if (pickingDate) {
        ExpenseDatePicker(
            selected = dateMillis,
            onPick = { dateMillis = it },
            onDismiss = { pickingDate = false },
        )
    }
}
