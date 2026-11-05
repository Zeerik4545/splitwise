package com.example.splitwise.ui.main

import kotlin.time.Clock
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.ui.platform.rememberStringSetStore
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.ExpenseDetail
import com.example.splitwise.ExpenseComposer
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Alignment
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.async
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.example.splitwise.Account
import com.example.splitwise.AccountAppearance
import com.example.splitwise.AccountCurrency
import com.example.splitwise.AccountPrivacy
import com.example.splitwise.AccountProfile
import com.example.splitwise.AccountSecurity
import com.example.splitwise.ui.account.AccountScreen
import com.example.splitwise.ui.account.AppearanceScreen
import com.example.splitwise.ui.account.DefaultCurrencyScreen
import com.example.splitwise.ui.account.PrivacyScreen
import com.example.splitwise.ui.account.ProfileScreen
import com.example.splitwise.ui.account.SecurityScreen
import com.example.splitwise.Activity
import com.example.splitwise.GroupBalances
import com.example.splitwise.GroupDetail
import com.example.splitwise.GroupSettings
import com.example.splitwise.GroupsAndPeople
import com.example.splitwise.NewGroup
import com.example.splitwise.Overview
import com.example.splitwise.PersonDetail
import com.example.splitwise.Search
import com.example.splitwise.ui.activity.ActivityScreen
import com.example.splitwise.ui.search.SearchScreen
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.friend_removed
import com.example.splitwise.resources.group_deleted
import com.example.splitwise.resources.group_left
import com.example.splitwise.resources.nav_account
import com.example.splitwise.resources.nav_activity
import com.example.splitwise.resources.nav_groups_people
import com.example.splitwise.resources.nav_overview
import com.example.splitwise.resources.pcheck_reason
import com.example.splitwise.resources.pcheck_reversed
import com.example.splitwise.resources.search_action
import com.example.splitwise.resources.shell_add_expense
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Member
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.ExpenseComposerScreen
import com.example.splitwise.ui.expense.ExpenseDetailScreen
import com.example.splitwise.ui.join.JoinGroupPrompt
import com.example.splitwise.notifications.open
import androidx.compose.runtime.LaunchedEffect
import com.example.splitwise.ui.common.PermissionLostState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.sync.LocalPendingIds
import com.example.splitwise.ui.sync.RejectedWritesBanner
// M6
import com.example.splitwise.RecordPayment
import com.example.splitwise.SettlementDetail
import com.example.splitwise.SettleUpWith
import com.example.splitwise.domain.ledger.personBalance
import com.example.splitwise.ui.settlement.SettleAllScreen
import com.example.splitwise.ui.settlement.RecordPaymentScreen
import com.example.splitwise.ui.settlement.SettlementDetailScreen
import com.example.splitwise.ui.settlement.recordPaymentFor
import kotlinx.coroutines.launch

/**
 * Signed-in app shell: bottom navigation over four top-level destinations, each with its own
 * back stack, plus one shell-level snackbar host and dialog host shared by every destination.
 * [joinToken]: a group join link waiting to be answered (MainActivity keeps it until [onJoinHandled]).
 */
@Composable
fun AppShell(
    viewModel: SplitwiseViewModel,
    modifier: Modifier = Modifier,
    joinToken: String? = null,
    onJoinHandled: () -> Unit = {},
    openLink: NavKey? = null, // a tapped notification's screen (MainActivity keeps it until onOpenHandled)
    onOpenHandled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val repoSyncState by viewModel.syncState.collectAsStateWithLifecycle()
    val nav = rememberShellNavState()
    LaunchedEffect(openLink) { openLink?.let { nav.open(it); onOpenHandled() } }
    val snackbarHostState = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<ShellDialog?>(null) }

    val currentUser = uiState.currentUser
    // Until the first ledger state is computed, show loading rather than empty lists or "no access".
    val syncState = if (uiState.isLoaded) repoSyncState else SyncState.Loading
    // The shell's "+" is Overview's Add expense. Groups & People (New group / Add friend) and the group and person
    // details (Add expense there) float their own GlassFab, since only they know their segment or subject.
    val showFab = nav.isAtRoot && nav.selectedTab == TopLevelTab.OVERVIEW
    // The full-screen composer hides the bottom bar so tab switches can't strand a half-made draft.
    val inComposer = nav.currentStack.lastOrNull().let { it is NewGroup || it is ExpenseComposer || it is RecordPayment || it is SettleUpWith }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message -> scope.launch { snackbarHostState.showSnackbar(message) } }

    // Liquid Glass chrome: content is the backdrop; the tab pill and FAB float over it, and menus over all of it.
    val backdrop = rememberGlassBackdrop()
    // The tab bar folds away as the content scrolls on, after 24dp of it; a new screen or tab brings it back.
    val density = LocalDensity.current
    val tabBar = remember(density) { TabBarMinimize(with(density) { 24.dp.toPx() }) }
    LaunchedEffect(nav.selectedTab, nav.currentStack.lastOrNull()) { tabBar.minimized = false }
    // Every screen scrolls under the pill: each adds this to its scroll's bottom padding (screens with a
    // FAB use FabClearance, which includes it) so its last item can scroll clear of the glass.
    val bottomGlassPadding = if (inComposer) 0.dp else GlassBarReserve
    Scaffold(
        modifier = modifier,
        // Status bar excluded: each screen's (glass) top bar draws behind it and pads its own content.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.statusBars),
        snackbarHost = {
            SnackbarHost(snackbarHostState, Modifier.padding(bottom = if (inComposer) 0.dp else GlassBarReserve))
        },
    ) { innerPadding ->
        // The shell leaves the status bar to each screen's own top bar, so a frosted bar can extend behind it.
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        if (currentUser == null) {
            // The session gate owns sign-in; this only covers the gap before the ledger catches up.
            LoadingState(contentModifier.statusBarsPadding())
        } else {
            // ---- M8: "Couldn't sync" above every screen but composers; "Waiting to sync" ids for any row ----
            val pendingIds by viewModel.pendingIds.collectAsStateWithLifecycle()
            val rejectedWrites by viewModel.rejectedWrites.collectAsStateWithLifecycle()
            GlassOverlayHost(backdrop, contentModifier) {
            Column(
                Modifier
                    .fillMaxSize()
                    .minimizeOnScroll(tabBar)
                    .layerBackdrop(backdrop),
            ) {
                // When the banner shows it takes the status bar inset, so the screen below must not add it again.
                val bannerShown = !inComposer && rejectedWrites.isNotEmpty()
                if (bannerShown) {
                    RejectedWritesBanner(
                        writes = rejectedWrites,
                        onRetry = { nav.push(ExpenseComposer(retryOf = it.id)) },
                        onDiscard = { viewModel.discardRejectedWrite(it.id) },
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                CompositionLocalProvider(
                    LocalPendingIds provides pendingIds,
                    LocalBottomGlassPadding provides bottomGlassPadding,
                    LocalFindUser provides viewModel::findUser, // Add people: someone found by email or phone
                ) {
                    ShellNavDisplay(
                        nav = nav,
                        uiState = uiState,
                        currentUser = currentUser,
                        syncState = syncState,
                        viewModel = viewModel,
                        openDialog = { dialog = it },
                        showMessage = showMessage,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .then(if (bannerShown) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                    )
                }
            }
            if (!inComposer) {
                if (showFab) {
                    GlassFab(
                        backdrop = backdrop,
                        label = stringResource(Res.string.shell_add_expense),
                        onClick = { nav.push(ExpenseComposer()) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(GlassFabPadding),
                    )
                }
                GlassTabBar(
                    backdrop = backdrop,
                    selected = nav.selectedTab,
                    onSelect = { nav.selectTab(it) },
                    minimized = tabBar.minimized,
                    onExpand = { tabBar.minimized = false },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                )
            }
            }
        }
    }

    if (currentUser != null) {
        ShellDialogHost(
            dialog = dialog,
            onDismiss = { dialog = null },
            uiState = uiState,
            currentUser = currentUser,
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
        )
        if (joinToken != null) {
            JoinGroupPrompt(
                token = joinToken,
                preview = viewModel::previewJoinLink,
                join = viewModel::joinByLink,
                // Group detail lives on the Groups & People tab.
                onOpenGroup = { groupId ->
                    if (nav.selectedTab != TopLevelTab.GROUPS_AND_PEOPLE) nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)
                    if (nav.currentStack.lastOrNull() != GroupDetail(groupId)) nav.push(GroupDetail(groupId))
                },
                showMessage = showMessage,
                onDone = onJoinHandled,
            )
        }
    }
}

@Composable
private fun ShellNavDisplay(
    nav: ShellNavState,
    uiState: SplitwiseUiState,
    currentUser: Member,
    syncState: SyncState,
    viewModel: SplitwiseViewModel,
    openDialog: (ShellDialog) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier,
) {
    val retry = viewModel::retrySync
    val newGroup = { nav.push(NewGroup) }
    val openSearch = { nav.push(Search) } // M7
    val openExpense: (com.example.splitwise.data.model.Expense) -> Unit = { nav.push(ExpenseDetail(it.id)) }
    // M6: settle from a debt row (full-screen composer); open a payment's detail.
    val settleDebt: (com.example.splitwise.data.model.Debt) -> Unit = { nav.push(recordPaymentFor(it)) }
    val openSettlement: (com.example.splitwise.data.model.Settlement) -> Unit = { nav.push(SettlementDetail(it.id)) }
    // The group vanishes from local data as soon as the leave (or delete) is written; show progress
    // (not "no access") on its screens until it returns and we navigate back.
    var leavingGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    // Outlives the group settings screen, which leaves composition as soon as the leave is applied locally.
    val shellScope = rememberCoroutineScope()

    /** A group's screens: [content] with the group, progress while it's being left, else "no access" (deleted, or removed). */
    @Composable
    fun WithGroup(groupId: String, content: @Composable (GroupUiModel) -> Unit) {
        SyncStateContainer(
            syncState = syncState,
            isEmpty = false,
            onRetry = retry,
            onPermissionLost = nav::goBack,
            empty = {},
        ) {
            val groupUi = uiState.groups.find { it.group.id == groupId }
            when {
                groupUi != null -> content(groupUi)
                groupId == leavingGroupId -> LoadingState()
                else -> PermissionLostState(onBack = nav::goBack)
            }
        }
    }
    /** Leaves or deletes [groupId] ([action]); on success, backs out of its screens and says [done] about [groupName]. */
    suspend fun exitGroup(groupId: String, groupName: String, done: StringResource, action: suspend () -> Result<Unit>): Result<Unit> {
        leavingGroupId = groupId
        return shellScope.async {
            action().also { result ->
                if (result.isSuccess) {
                    // Out of the group's screens (these settings, its detail) to where it was opened from.
                    while (nav.currentStack.size > 1 && nav.currentStack.last().belongsToGroup(groupId)) nav.goBack()
                    showMessage(getString(done, groupName))
                }
                leavingGroupId = null
            }
        }.await()
    }
    // Payments someone else recorded as paying the user: Overview asks "Looks right" / "Not received".
    val confirmedStore = rememberStringSetStore(ConfirmedPayments.KEY)
    val confirmedPayments = remember { ConfirmedPayments(confirmedStore) }
    val confirmed by confirmedPayments.ids.collectAsStateWithLifecycle()
    val paymentChecks = remember(uiState.allSettlements, confirmed, currentUser.id) {
        SettlementPolicy.toConfirm(currentUser.id, uiState.allSettlements, confirmed, Clock.System.now().toEpochMilliseconds())
    }
    val notReceived: (com.example.splitwise.data.model.Settlement) -> Unit = { payment ->
        shellScope.launch {
            viewModel.reverseSettlement(payment.id, getString(Res.string.pcheck_reason)).fold(
                onSuccess = { showMessage(getString(Res.string.pcheck_reversed)) },
                onFailure = { showMessage(it.userMessage ?: getString(Res.string.error_unknown)) },
            )
        }
    }
    val provider = entryProvider<NavKey> {
        entry<Overview> {
            val list = rememberLazyListState()
            TopLevelScaffold(Res.string.nav_overview, onSearch = openSearch, scrollState = list) { top ->
                OverviewScreen(
                    listState = list,
                    topPadding = top,
                    uiState = uiState,
                    currentUserId = currentUser.id,
                    syncState = syncState,
                    onRetry = retry,
                    onSettleDebt = settleDebt,
                    onNewGroup = newGroup,
                    onExpenseClick = openExpense,
                    onSettlementClick = openSettlement,
                    onSeeAllActivity = { nav.selectTab(TopLevelTab.ACTIVITY) },
                    onGroupClick = { nav.push(GroupDetail(it)) },
                    paymentChecks = paymentChecks,
                    onPaymentLooksRight = { confirmedPayments.confirm(it.id) },
                    onPaymentNotReceived = notReceived,
                )
            }
        }
        entry<GroupsAndPeople> {
            val list = rememberLazyListState()
            // No global search here: the screen has its own search field.
            TopLevelScaffold(Res.string.nav_groups_people, scrollState = list) { top ->
                GroupsAndPeopleScreen(
                    listState = list,
                    topPadding = top,
                    uiState = uiState,
                    syncState = syncState,
                    onRetry = retry,
                    onGroupClick = { nav.push(GroupDetail(it)) },
                    onPersonClick = { nav.push(PersonDetail(it)) },
                    onNewGroup = newGroup,
                    openDialog = openDialog,
                    invitationActions = InvitationActions(
                        accept = { viewModel.acceptInvitation(it.id) },
                        decline = { viewModel.declineInvitation(it.id) },
                        delete = { viewModel.deleteInvitation(it.id) },
                        joinLink = viewModel::joinLink,
                        showMessage = showMessage,
                    ),
                )
            }
        }
        entry<NewGroup> {
            GroupComposerScreen(
                currentUser = currentUser,
                people = uiState.members,
                onCreate = viewModel::createGroup,
                onCreated = { nav.replaceTop(GroupDetail(it)) },
                onCancel = nav::goBack,
                joinLink = viewModel::joinLink,
            )
        }
        entry<Activity> {
            TopLevelScaffold(Res.string.nav_activity) {
                // ---- M7 ----
                ActivityScreen(
                    uiState = uiState,
                    syncState = syncState,
                    onRetry = retry,
                    onExpenseClick = openExpense,
                    onSettlementClick = openSettlement, // M6
                    onAddExpense = { nav.push(ExpenseComposer()) },
                )
            }
        }
        entry<Search> {
            SearchScreen(
                uiState = uiState,
                onBack = nav::goBack,
                onGroupClick = { nav.push(GroupDetail(it)) },
                onPersonClick = { nav.push(PersonDetail(it)) },
                onExpenseClick = openExpense,
            )
        }
        // ---- end M7 ----
        entry<Account> {
            val scroll = rememberScrollState()
            TopLevelScaffold(Res.string.nav_account, scrollState = scroll) { top ->
                AccountScreen(member = currentUser, onSignOut = viewModel::signOut, onOpen = nav::push, scrollState = scroll, topPadding = top)
            }
        }
        // ---- M9 ----: account sub-screens
        entry<AccountProfile> { ProfileScreen(currentUser, viewModel, nav::goBack, showMessage) }
        entry<AccountCurrency> { DefaultCurrencyScreen(currentUser, viewModel, nav::goBack, showMessage) }
        entry<AccountAppearance> { AppearanceScreen(nav::goBack) }
        entry<AccountSecurity> { SecurityScreen(viewModel, nav::goBack, viewModel::signOut, showMessage) }
        entry<AccountPrivacy> { PrivacyScreen(viewModel, nav::goBack) }
        entry<GroupDetail> { key ->
            WithGroup(key.groupId) { groupUi ->
                GroupDetailScreen(
                    groupUi = groupUi,
                    expenses = uiState.allExpenses.filter { it.groupId == key.groupId },
                    settlements = uiState.allSettlements.filter { it.groupId == key.groupId },
                    debts = viewModel.getGroupDebts(key.groupId),
                    currentUserId = currentUser.id,
                    onBack = nav::goBack,
                    onAddExpense = { nav.push(ExpenseComposer(groupId = key.groupId)) },
                    onSettleUp = { nav.push(it?.let(::recordPaymentFor) ?: RecordPayment(groupId = key.groupId)) },
                    onExpenseClick = openExpense,
                    onSettlementClick = openSettlement,
                    onOpenSettings = { atMembers -> nav.push(GroupSettings(key.groupId, atMembers)) },
                    onOpenBalances = { nav.push(GroupBalances(key.groupId)) },
                )
            }
        }
        entry<GroupBalances> { key ->
            WithGroup(key.groupId) { groupUi ->
                GroupBalancesScreen(
                    groupUi = groupUi,
                    expenses = uiState.allExpenses.filter { it.groupId == key.groupId },
                    settlements = uiState.allSettlements.filter { it.groupId == key.groupId },
                    debts = viewModel.getGroupDebts(key.groupId),
                    currentUserId = currentUser.id,
                    onBack = nav::goBack,
                    onSettle = settleDebt,
                )
            }
        }
        entry<GroupSettings> { key ->
            WithGroup(key.groupId) { groupUi ->
                GroupSettingsScreen(
                    groupUi = groupUi,
                    memberBalances = viewModel.getGroupBalances(key.groupId),
                    currentUserId = currentUser.id,
                    onBack = nav::goBack,
                    atMembers = key.atMembers,
                    actions = GroupMemberActions(
                        people = uiState.members,
                        myEmail = currentUser.email,
                        addMember = { viewModel.addToGroup(key.groupId, it) },
                        addGuest = { viewModel.addGuest(key.groupId, it) },
                        invite = { viewModel.inviteToGroup(key.groupId, it) },
                        update = { name, category -> viewModel.updateGroup(key.groupId, name, category) },
                        remove = { viewModel.removeFromGroup(key.groupId, it) },
                        leave = { exitGroup(key.groupId, groupUi.group.name, Res.string.group_left) { viewModel.leaveGroup(key.groupId) } },
                        delete = { exitGroup(key.groupId, groupUi.group.name, Res.string.group_deleted) { viewModel.deleteGroup(key.groupId) } },
                        deleteInvite = { viewModel.deleteInvitation(it) },
                        joinLink = { viewModel.joinLink(key.groupId) },
                        resetJoinLink = { viewModel.resetJoinLink(key.groupId) },
                        hasOpenBalance = { viewModel.hasOpenBalance(key.groupId, it) },
                        leaveBlockedReason = { viewModel.leaveBlockedReason(key.groupId) },
                        deleteBlockedReason = { viewModel.deleteBlockedReason(key.groupId) },
                        onLeft = {}, // navigation + message happen in the shell-scoped exitGroup above
                        showMessage = showMessage,
                    ),
                )
            }
        }
        entry<ExpenseComposer> { key ->
            ExpenseComposerScreen(
                route = key,
                viewModel = viewModel,
                // Saved: show the expense instead of the composer (back returns to where "Add" was tapped).
                // New expense: show it in place of the composer. Edit: the detail it came from is underneath.
                onSaved = { expenseId -> if (key.expenseId != null) nav.goBack() else nav.replaceTop(ExpenseDetail(expenseId)) },
                onCancel = nav::goBack,
            )
        }
        entry<ExpenseDetail> { key ->
            ExpenseDetailScreen(
                expenseId = key.expenseId,
                viewModel = viewModel,
                onEdit = { nav.push(ExpenseComposer(expenseId = key.expenseId)) },
                onBack = nav::goBack,
                openDialog = openDialog,
                showMessage = showMessage,
            )
        }
        // ---- M6 ----
        entry<RecordPayment> { key ->
            RecordPaymentScreen(
                route = key,
                viewModel = viewModel,
                // Show the recorded payment in place of the composer; back returns to where "Settle" was tapped.
                onSaved = { nav.replaceTop(SettlementDetail(it)) },
                onCancel = nav::goBack,
            )
        }
        entry<SettleUpWith> { key ->
            SettleAllScreen(
                personId = key.personId,
                viewModel = viewModel,
                onSaved = nav::goBack, // to the person, now settled up everywhere
                onCancel = nav::goBack,
            )
        }
        entry<SettlementDetail> { key ->
            SettlementDetailScreen(
                settlementId = key.settlementId,
                viewModel = viewModel,
                onOpenSettlement = { nav.push(SettlementDetail(it)) },
                onBack = nav::goBack,
            )
        }
        entry<PersonDetail> { key ->
            SyncStateContainer(
                syncState = syncState,
                isEmpty = false,
                onRetry = retry,
                onPermissionLost = nav::goBack,
                empty = {},
            ) {
                val person = uiState.members.find { it.id == key.personId && it.id != currentUser.id }
                if (person == null) {
                    PermissionLostState(onBack = nav::goBack)
                } else {
                    FriendDetailScreen(
                        friend = person,
                        balances = personBalance(currentUser.id, person.id, uiState.overallDebts),
                        sharedExpenses = viewModel.getSharedExpensesWithFriend(person.id),
                        sharedSettlements = viewModel.getSharedSettlementsWithFriend(person.id),
                        currentUserId = currentUser.id,
                        allMembers = uiState.displayMembers,
                        allGroups = uiState.groups.map { it.group },
                        onBack = nav::goBack,
                        onAddExpenseWithFriend = { nav.push(ExpenseComposer(personId = person.id)) },
                        // One open debt: its Record payment, as anywhere else. More: all of them in one go.
                        onSettleUp = { nav.push(viewModel.settleableDebts(null, person.id).singleOrNull()?.let(::recordPaymentFor) ?: SettleUpWith(person.id)) },
                        onExpenseClick = openExpense,
                        onSettlementClick = openSettlement,
                        onGroupClick = { nav.push(GroupDetail(it)) },
                        onRemoveFriend = if (uiState.friends.none { it.member.id == person.id }) null else {
                            {
                                shellScope.launch {
                                    viewModel.removeFriend(person.id).fold(
                                        onSuccess = {
                                            if (nav.currentStack.lastOrNull() == key) nav.goBack()
                                            showMessage(getString(Res.string.friend_removed, person.name))
                                        },
                                        onFailure = { showMessage(it.userMessage ?: getString(Res.string.error_unknown)) },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    // Every screen on the page colour, so the black behind them shows only through the one underneath as it dims.
    val ground = MaterialTheme.colorScheme.background
    val opaque = remember(ground) { NavEntryDecorator<NavKey> { Box(Modifier.fillMaxSize().background(ground)) { it.Content() } } }
    // Decorate each tab's stack separately so its saved UI state outlives being off screen.
    val entriesByTab: Map<TopLevelTab, List<NavEntry<NavKey>>> = TopLevelTab.entries.associateWith { tab ->
        rememberDecoratedNavEntries(
            backStack = nav.stacks[tab.ordinal],
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), opaque),
            entryProvider = provider,
        )
    }

    // A tab change swaps screens in place, as iOS's tab bar does; only pushes and pops within a tab slide.
    val tab = nav.selectedTab
    val shownTab = remember { arrayOf(tab) }
    val tabSwitch = tab != shownTab[0]
    SideEffect { shownTab[0] = tab }
    NavDisplay(
        entries = nav.visibleTabs.flatMap { entriesByTab.getValue(it) },
        onBack = nav::goBack,
        modifier = modifier.background(Color.Black),
        transitionSpec = { if (tabSwitch) Swap else push() },
        popTransitionSpec = { if (tabSwitch) Swap else pop(NavSlide, NavFade) },
        // The finger drives it: linear, so the screen stays under the finger, and it finishes from where it's let go.
        predictivePopTransitionSpec = { pop(tween(NavFollowMillis, easing = LinearEasing), tween(NavFollowMillis, easing = LinearEasing)) },
    )
}

/**
 * iOS's push: the new screen slides in from the trailing edge while the one it covers drifts 30% the other way and
 * dims 10% (fading over the black behind NavDisplay). Start/End slides mirror in RTL. With animations off (Android's
 * "Remove animations") Compose runs none of it: the screens just swap.
 */
private fun AnimatedContentTransitionScope<*>.push(): ContentTransform =
    slideIntoContainer(SlideDirection.Start, NavSlide) togetherWith
        (slideOutOfContainer(SlideDirection.Start, NavSlide) { it * 3 / 10 } + fadeOut(NavFade, targetAlpha = UnderAlpha))

/** iOS's pop, [push] reversed: the top screen slides off to the trailing edge, uncovering the one beneath as it brightens. */
private fun AnimatedContentTransitionScope<*>.pop(slide: FiniteAnimationSpec<IntOffset>, fade: FiniteAnimationSpec<Float>): ContentTransform =
    (slideIntoContainer(SlideDirection.End, slide) { it * 3 / 10 } + fadeIn(fade, initialAlpha = UnderAlpha)) togetherWith
        slideOutOfContainer(SlideDirection.End, slide)

private val Swap = ContentTransform(EnterTransition.None, ExitTransition.None)
private const val UnderAlpha = 0.9f
private const val NavFollowMillis = 350

// Critically damped, as UIKit's navigation springs: no bounce, settled in about 0.4s.
private val NavSlide = spring(dampingRatio = 1f, stiffness = 400f, visibilityThreshold = IntOffset.VisibilityThreshold)
private val NavFade = spring<Float>(dampingRatio = 1f, stiffness = 400f)

/** Group detail and the screens it opens, for [groupId]: what leaving the group pops. */
private fun NavKey.belongsToGroup(groupId: String): Boolean = when (this) {
    is GroupDetail -> this.groupId == groupId
    is GroupSettings -> this.groupId == groupId
    is GroupBalances -> this.groupId == groupId
    else -> false
}

/**
 * Top bar for a bottom-bar destination, with iOS's large title that collapses into the bar as the content scrolls;
 * detail screens bring their own bar with a back button.
 * With a [scrollState] the content fills the area under the glass bar and gets the bar's height as `top`
 * to pad inside its scroll; without one (screens with a fixed search header) it sits below the bar and `top` is 0.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopLevelScaffold(
    title: StringResource,
    onSearch: (() -> Unit)? = null,
    scrollState: ScrollableState? = null,
    content: @Composable (top: Dp) -> Unit,
) {
    val topBarHaze = remember { HazeState() }
    // Content that can't scroll leaves the large title be, as on iOS.
    val largeTitle = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState == null || scrollState.canScrollForward || scrollState.canScrollBackward },
    )
    Scaffold(
        topBar = {
            GlassLargeTopAppBar(
                title = { Text(stringResource(title), Modifier.semantics { heading() }) },
                hazeState = topBarHaze,
                scrolled = scrollState?.canScrollBackward == true,
                collapse = largeTitle,
                actions = { // M7: global search entry
                    if (onSearch != null) {
                        GlassIconButton(onClick = onSearch, icon = Icons.Default.Search, contentDescription = stringResource(Res.string.search_action))
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .nestedScroll(largeTitle.nestedScrollConnection)
                .then(if (scrollState != null) Modifier.hazeSource(topBarHaze) else Modifier.padding(padding))
                .consumeWindowInsets(padding),
        ) { content(if (scrollState != null) padding.calculateTopPadding() else 0.dp) }
    }
}
