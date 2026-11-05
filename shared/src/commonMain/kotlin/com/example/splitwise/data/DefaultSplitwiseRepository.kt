@file:OptIn(ExperimentalUuidApi::class)

package com.example.splitwise.data

import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.groupEvent
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.settings.MIN_PASSWORD_LENGTH
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.settings.SecurityInfo
import com.example.splitwise.data.settings.cleanProfileName
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.ledger.MembershipPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.data.sync.OfflineException
import com.example.splitwise.data.sync.OnlineOnly
import com.example.splitwise.data.sync.QueuedWrite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class DefaultSplitwiseRepository : SplitwiseRepository {

    private val userMe = Member(
        id = "user_me",
        name = "Alex",
        email = "alex@example.com",
        avatarColorHex = 0xFF1CC29F,
        isCurrentUser = true,
        friendIds = listOf("user_sarah", "user_david", "user_emma", "user_michael")
    )

    private val memberSarah = Member(
        id = "user_sarah",
        name = "Sarah Chen",
        email = "sarah.chen@example.com",
        avatarColorHex = 0xFFE91E63,
        friendIds = listOf("user_me")
    )

    private val memberDavid = Member(
        id = "user_david",
        name = "David Kim",
        email = "david.kim@example.com",
        avatarColorHex = 0xFF3F51B5,
        friendIds = listOf("user_me")
    )

    private val memberEmma = Member(
        id = "user_emma",
        name = "Emma Watson",
        email = "emma.w@example.com",
        avatarColorHex = 0xFFFF9800,
        friendIds = listOf("user_me")
    )

    private val memberMichael = Member(
        id = "user_michael",
        name = "Michael Brown",
        email = "michael.b@example.com",
        avatarColorHex = 0xFF9C27B0,
        friendIds = listOf("user_me")
    )

    /** Registered but not connected to Alex: found only by her phone number ([phones]) or exact email. */
    private val memberSara = Member(
        id = "user_sara",
        name = "Sara Malik",
        email = "sara.malik@test.dev",
        avatarColorHex = 0xFF009688
    )

    private val initialMembers = listOf(userMe, memberSarah, memberDavid, memberEmma, memberMichael, memberSara)

    /** Saved phone numbers, E.164 -> user id (the private doc + userLookup pair in Firestore). */
    private val phones = mutableMapOf("+923001234567" to memberSara.id)

    private val initialGroups = listOf(
        Group(
            id = "group_tokyo",
            name = "Trip to Tokyo 🇯🇵",
            category = GroupCategory.TRIP,
            currency = Currencies.USD,
            memberIds = listOf(userMe.id, memberSarah.id, memberDavid.id),
            createdBy = userMe.id,
            guests = listOf(Guest(id = "guest_kenji", name = "Kenji"))
        ),
        Group(
            id = "group_apt",
            name = "Apartment 4B 🏠",
            category = GroupCategory.HOME,
            currency = Currencies.USD,
            memberIds = listOf(userMe.id, memberDavid.id, memberEmma.id),
            createdBy = memberDavid.id
        ),
        Group(
            id = "group_bbq",
            name = "Weekend BBQ 🍖",
            category = GroupCategory.OTHER,
            currency = Currencies.USD,
            memberIds = listOf(userMe.id, memberSarah.id, memberEmma.id, memberMichael.id),
            createdBy = memberMichael.id
        ),
        Group(
            id = "group_lahore",
            name = "Lahore Visit 🇵🇰",
            category = GroupCategory.TRIP,
            currency = Currencies.PKR,
            memberIds = listOf(userMe.id, memberDavid.id),
            createdBy = memberDavid.id
        ),
        // Not visible to Alex until they accept David's pending invitation below.
        Group(
            id = "group_ski",
            name = "Ski Weekend ⛷️",
            category = GroupCategory.TRIP,
            currency = Currencies.USD,
            memberIds = listOf(memberDavid.id, memberSarah.id),
            createdBy = memberDavid.id
        )
    )

    private val initialInvitations = listOf(
        // Addressed to the signed-in user.
        Invitation(
            id = Invitation.groupInviteId("group_ski", userMe.email),
            email = userMe.email,
            groupId = "group_ski",
            groupName = "Ski Weekend ⛷️",
            invitedBy = memberDavid.id,
            inviterName = memberDavid.name,
            status = InvitationStatus.PENDING
        ),
        // Sent by the signed-in user.
        Invitation(
            id = Invitation.groupInviteId("group_tokyo", "mia@example.com"),
            email = "mia@example.com",
            groupId = "group_tokyo",
            groupName = "Trip to Tokyo 🇯🇵",
            invitedBy = userMe.id,
            inviterName = userMe.name,
            status = InvitationStatus.PENDING
        ),
        Invitation(
            id = Invitation.friendInviteId(userMe.id, "priya@example.com"),
            email = "priya@example.com",
            groupId = null,
            groupName = "",
            invitedBy = userMe.id,
            inviterName = userMe.name,
            status = InvitationStatus.PENDING
        )
    )

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)
    private val day = 86_400_000L
    private val hour = 3_600_000L
    private val now = Clock.System.now().toEpochMilliseconds()

    private val initialExpenses = listOf(
        Expense(
            id = "exp_1",
            groupId = "group_tokyo",
            title = "Sushi Dinner at Shibuya",
            total = usd(12_000),
            paidById = userMe.id,
            splits = listOf(Split(userMe.id, usd(4_000)), Split(memberSarah.id, usd(4_000)), Split(memberDavid.id, usd(4_000))),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = now - day * 2,
            createdBy = userMe.id
        ),
        Expense(
            id = "exp_2",
            groupId = "group_tokyo",
            title = "Bullet Train to Kyoto",
            total = usd(21_000),
            paidById = memberSarah.id,
            splits = listOf(Split(userMe.id, usd(7_000)), Split(memberSarah.id, usd(7_000)), Split(memberDavid.id, usd(7_000))),
            category = ExpenseCategory.TRANSPORT,
            timestamp = now - day,
            createdBy = memberSarah.id
        ),
        Expense(
            id = "exp_3",
            groupId = "group_apt",
            title = "High-speed Fiber Internet",
            total = usd(9_000),
            paidById = memberDavid.id,
            splits = listOf(Split(userMe.id, usd(3_000)), Split(memberDavid.id, usd(3_000)), Split(memberEmma.id, usd(3_000))),
            category = ExpenseCategory.RENT_AND_UTILITIES,
            timestamp = now - day * 3,
            createdBy = memberDavid.id
        ),
        Expense(
            id = "exp_4",
            groupId = "group_apt",
            title = "Trader Joe's Grocery Run",
            total = usd(7_500),
            paidById = userMe.id,
            splits = listOf(Split(userMe.id, usd(2_500)), Split(memberDavid.id, usd(2_500)), Split(memberEmma.id, usd(2_500))),
            category = ExpenseCategory.GROCERIES,
            timestamp = now - day * 4,
            createdBy = userMe.id
        ),
        Expense(
            id = "exp_5",
            groupId = "group_bbq",
            title = "BBQ Ribs & Grill Charcoal",
            total = usd(8_800),
            paidById = memberMichael.id,
            splits = listOf(
                Split(userMe.id, usd(2_200)),
                Split(memberSarah.id, usd(2_200)),
                Split(memberEmma.id, usd(2_200)),
                Split(memberMichael.id, usd(2_200))
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = now - hour * 5,
            createdBy = memberMichael.id
        ),
        // Direct 1-on-1 expense with friend Sarah
        Expense(
            id = "exp_6",
            groupId = null,
            title = "Blue Bottle Coffee",
            total = usd(1_400),
            paidById = userMe.id,
            splits = listOf(Split(userMe.id, usd(700)), Split(memberSarah.id, usd(700))),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = now - hour * 2,
            createdBy = userMe.id
        ),
        // PKR group: keeps a second currency in the sample ledger.
        Expense(
            id = "exp_7",
            groupId = "group_lahore",
            title = "Food Street Dinner",
            total = pkr(900_000),
            paidById = memberDavid.id,
            splits = listOf(Split(userMe.id, pkr(450_000)), Split(memberDavid.id, pkr(450_000))),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = now - day * 6,
            createdBy = memberDavid.id
        )
    )

    private val _members = MutableStateFlow(initialMembers)
    override val members: StateFlow<List<Member>> = _members.asStateFlow()

    private val _groups = MutableStateFlow(initialGroups)
    override val groups: StateFlow<List<Group>> = _groups.asStateFlow()

    private val _expenses = MutableStateFlow(initialExpenses)
    override val expenses: StateFlow<List<Expense>> = _expenses.asStateFlow()

    private val _settlements = MutableStateFlow<List<Settlement>>(emptyList())
    override val settlements: StateFlow<List<Settlement>> = _settlements.asStateFlow()

    private val _currentUser = MutableStateFlow<Member?>(userMe)
    override val currentUser: StateFlow<Member?> = _currentUser.asStateFlow()

    // In-memory data is always in sync; tests can force other states with setSyncStateForTest.
    private val syncedAt = Clock.System.now().toEpochMilliseconds()
    private val _syncState = MutableStateFlow<SyncState>(SyncState.Synced(fromCache = false, lastSyncedAt = syncedAt))
    override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()
    override fun retrySync() {
        _syncState.value = SyncState.Synced(fromCache = false, lastSyncedAt = syncedAt)
    }

    /** Test-only: puts the fake into Loading / offline / Failed so UI tests can exercise those states. */
    fun setSyncStateForTest(state: SyncState) {
        _syncState.value = state
    }

    // ---- M8: offline & sync simulation ----

    private val _isOnline = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    private val _pendingIds = MutableStateFlow<Set<String>>(emptySet())
    override val pendingIds: StateFlow<Set<String>> = _pendingIds.asStateFlow()
    private val _rejectedWrites = MutableStateFlow<List<QueuedWrite>>(emptyList())
    override val rejectedWrites: StateFlow<List<QueuedWrite>> = _rejectedWrites.asStateFlow()

    override fun discardRejectedWrite(id: String) {
        _rejectedWrites.value = _rejectedWrites.value.filterNot { it.id == id }
    }

    /**
     * Test-only. Offline: data is served "from cache", creates are applied but stay in [pendingIds], and
     * online-only operations fail with [OfflineException]. Back online: everything pending is confirmed.
     */
    fun setOnlineForTest(online: Boolean) {
        _isOnline.value = online
        _syncState.value = SyncState.Synced(fromCache = !online, lastSyncedAt = syncedAt)
        if (online) _pendingIds.value = emptySet()
    }

    /** Test-only: the server rejects the pending expense or settlement [id]; it leaves the ledger and shows under "Couldn't sync". */
    fun rejectPendingForTest(id: String, error: String = "Missing or insufficient permissions.") {
        _pendingIds.value -= id
        val expense = _expenses.value.find { it.id == id }
        _expenses.value = _expenses.value.filterNot { it.id == id }
        _settlements.value = _settlements.value.filterNot { it.id == id }
        val write = expense?.let(QueuedWrite::expense) ?: QueuedWrite(QueuedWrite.Kind.SETTLEMENT, id)
        _rejectedWrites.value = _rejectedWrites.value.filterNot { it.id == id } + write.copy(error = error)
    }

    /** A create: applied locally at once (idempotent by [id]); pending while offline; a retry clears its rejection. */
    private inline fun <T> create(id: String, block: () -> T): Result<T> = runCatching(block).onSuccess {
        discardRejectedWrite(id)
        if (!_isOnline.value) _pendingIds.value += id
    }

    private inline fun <T> online(message: String, block: () -> T): Result<T> =
        if (_isOnline.value) runCatching(block) else Result.failure(OfflineException(message))

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.SignedIn(userMe, isEmailVerified = true))
    override val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    /** Single write path so [currentUser] and [sessionState] never disagree. Keeps the verified flag unless given. */
    private fun setCurrentUser(
        member: Member?,
        verified: Boolean = (_sessionState.value as? SessionState.SignedIn)?.isEmailVerified ?: true
    ) {
        _currentUser.value = member
        _sessionState.value = if (member == null) SessionState.SignedOut else SessionState.SignedIn(member, verified)
        _invitations.value = visibleInvitations(member)
    }

    private val allInvitations = MutableStateFlow(initialInvitations)
    private val _invitations = MutableStateFlow(visibleInvitations(userMe))
    override val invitations: StateFlow<List<Invitation>> = _invitations.asStateFlow()

    /** What the rules let [user] read: pending invitations to their email, and everything they sent. */
    private fun visibleInvitations(user: Member?): List<Invitation> {
        if (user == null) return emptyList()
        val email = Invitation.normalize(user.email)
        return allInvitations.value.filter {
            (it.email == email && it.status == InvitationStatus.PENDING) || it.invitedBy == user.id
        }
    }

    /** Fake convention: [idToken] is the Google account's email address. */
    override suspend fun signInWithGoogle(idToken: String, accessToken: String?): AuthResult {
        val cleanEmail = idToken.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Google sign-in failed. Please try again.")
        }
        val existing = _members.value.find { it.email.equals(cleanEmail, ignoreCase = true) }
        val member = existing?.copy(isCurrentUser = true) ?: Member(
            id = "user_" + Uuid.random().toString().take(8),
            name = cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
            email = cleanEmail,
            avatarColorHex = 0xFF3F51B5,
            isCurrentUser = true
        ).also { _members.value = _members.value + it }
        googleOnlyIds += member.id
        setCurrentUser(member, verified = true)
        return AuthResult.Success(member)
    }

    /** Succeeds for any well-formed email so the result never reveals whether an account exists. */
    override suspend fun sendPasswordReset(email: String): Result<Unit> =
        if (isPlausibleEmail(email.trim().lowercase())) Result.success(Unit)
        else Result.failure(IllegalArgumentException("Please enter a valid email address"))

    override suspend fun resendVerificationEmail(): Result<Unit> =
        if (_currentUser.value != null) Result.success(Unit)
        else Result.failure(IllegalStateException("No user logged in"))

    /** Simulates the user having clicked the verification link. */
    override suspend fun refreshEmailVerification(): Result<Boolean> {
        val current = _currentUser.value ?: return Result.failure(IllegalStateException("No user logged in"))
        setCurrentUser(current, verified = true)
        return Result.success(true)
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthResult {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) {
            return AuthResult.Error("Please enter your name")
        }
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }
        val existing = _members.value.find { it.email.lowercase() == cleanEmail }
        if (existing != null) {
            return AuthResult.Error("An account with this email already exists")
        }

        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF3F51B5)
        val newMember = Member(
            id = "user_" + Uuid.random().toString().take(8),
            name = cleanName,
            email = cleanEmail,
            avatarColorHex = colors.random(),
            isCurrentUser = true
        )
        _members.value = _members.value + newMember
        setCurrentUser(newMember, verified = false)
        return AuthResult.Success(newMember)
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }
        val existing = _members.value.find { it.email.equals(cleanEmail, ignoreCase = true) }
        return if (existing != null) {
            val updated = existing.copy(isCurrentUser = true)
            googleOnlyIds -= existing.id
            setCurrentUser(updated, verified = true)
            AuthResult.Success(updated)
        } else {
            AuthResult.Error("No account found with this email")
        }
    }

    override fun signOut() {
        setCurrentUser(null)
    }

    // ---- M9: account & privacy (in-memory) ----

    /** Fake passwords by user id; any user without an entry has [INITIAL_PASSWORD]. */
    private val passwords = mutableMapOf<String, String>()
    private val googleOnlyIds = mutableSetOf<String>()
    private val signedInAt = Clock.System.now().toEpochMilliseconds()

    /** Test-only: makes the signed-in user a Google-only account (no password). */
    fun setGoogleOnlyForTest(googleOnly: Boolean) {
        val id = _currentUser.value?.id ?: return
        if (googleOnly) googleOnlyIds += id else googleOnlyIds -= id
    }

    private fun updateCurrent(change: (Member) -> Member): Result<Member> {
        val current = _currentUser.value ?: return Result.failure(IllegalStateException("No user logged in"))
        val updated = change(current)
        _members.value = _members.value.map { if (it.id == updated.id) updated else it }
        setCurrentUser(updated)
        return Result.success(updated)
    }

    override suspend fun updateProfile(name: String): Result<Member> {
        val clean = cleanProfileName(name) ?: return Result.failure(IllegalArgumentException("Enter a name of 1 to 100 characters"))
        return updateCurrent { it.copy(name = clean) }
    }

    override suspend fun updateDefaultCurrency(code: String): Result<Unit> {
        if (!Currencies.isSupported(code)) return Result.failure(IllegalArgumentException("Unsupported currency"))
        return updateCurrent { it.copy(defaultCurrency = code) }.map { }
    }

    override fun securityInfo(): SecurityInfo {
        val id = _currentUser.value?.id
        val google = id in googleOnlyIds
        return SecurityInfo(usesPassword = !google, usesGoogle = google, lastSignInAt = signedInAt)
    }

    override suspend fun reauthenticate(currentPassword: String): PasswordChangeResult {
        val id = _currentUser.value?.id
        return when {
            id == null || id in googleOnlyIds -> PasswordChangeResult.Failure(PasswordChangeError.NOT_PASSWORD_ACCOUNT)
            currentPassword != (passwords[id] ?: INITIAL_PASSWORD) -> PasswordChangeResult.Failure(PasswordChangeError.WRONG_PASSWORD)
            else -> PasswordChangeResult.Success
        }
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String): PasswordChangeResult {
        if (newPassword.length < MIN_PASSWORD_LENGTH) return PasswordChangeResult.Failure(PasswordChangeError.WEAK_PASSWORD)
        val reauth = reauthenticate(currentPassword)
        if (reauth is PasswordChangeResult.Success) passwords[_currentUser.value!!.id] = newPassword
        return reauth
    }

    override suspend fun loadPhone(): Result<String?> {
        val id = _currentUser.value?.id ?: return Result.failure(IllegalStateException("No user logged in"))
        return Result.success(phones.entries.find { it.value == id }?.key)
    }

    override suspend fun updatePhone(raw: String): Result<String?> = online(OnlineOnly.PHONE) {
        val id = checkNotNull(_currentUser.value?.id) { "No user logged in" }
        val new = if (raw.isBlank()) null else requireNotNull(PhoneNumbers.toE164(raw)) { "Enter a valid phone number" }
        if (new != null && phones[new].let { it != null && it != id }) throw PhoneTakenException()
        phones.values.removeAll { it == id }
        new?.also { phones[it] = id }
    }

    override suspend fun findUserByPhone(raw: String): Result<Member?> = online(OnlineOnly.LOOKUP) {
        val e164 = requireNotNull(PhoneNumbers.toE164(raw)) { "Enter a valid phone number" }
        phones[e164]?.let(::getMember)
    }

    /**
     * Mirrors [FirestoreSplitwiseRepository.deleteAccount]. Fake convention for [Reauthentication.Google]: the token is
     * the account's email (as in [signInWithGoogle]).
     */
    override suspend fun deleteAccount(proof: Reauthentication): AccountDeletionResult {
        val user = _currentUser.value ?: return AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
        accountDeletionGate(user.id, _isOnline.value, _syncState.value, _pendingIds.value, _expenses.value, _settlements.value)?.let { return it }
        val proven = when (proof) {
            is Reauthentication.Password -> reauthenticate(proof.password) == PasswordChangeResult.Success
            is Reauthentication.Google -> Invitation.normalize(proof.idToken) == Invitation.normalize(user.email)
            Reauthentication.Apple -> false // the fake has no Apple sign-in (signInWithApple: NotConfigured)
        }
        if (!proven) return AccountDeletionResult.NeedsReauth
        _members.value = _members.value.map { m ->
            if (m.id == user.id) {
                m.copy(name = DELETED_USER_NAME, email = "", avatarColorHex = DELETED_USER_COLOR, friendIds = emptyList(), defaultCurrency = null, isCurrentUser = false, deleted = true)
            } else {
                m.copy(friendIds = m.friendIds - user.id)
            }
        }
        // Leaves every group; an owned one passes to its first other member (alone in it: kept).
        _groups.value = _groups.value.map { g ->
            val heir = g.memberIds.firstOrNull { it != user.id }
            when {
                user.id !in g.memberIds -> g
                g.createdBy != user.id -> g.copy(memberIds = g.memberIds - user.id)
                heir != null -> g.copy(memberIds = g.memberIds - user.id, createdBy = heir)
                else -> g
            }
        }
        phones.values.removeAll { it == user.id }
        allInvitations.value = allInvitations.value.filterNot { it.invitedBy == user.id }
        passwords -= user.id
        googleOnlyIds -= user.id
        setCurrentUser(null)
        return AccountDeletionResult.Done
    }

    companion object {
        /** The fake accepts this as every account's password until it is changed. */
        const val INITIAL_PASSWORD = "secret123"
    }

    override suspend fun addGroup(group: Group): Result<Group> = create(group.id) {
        val stamped = prepareGroup(group, _currentUser.value?.id)
        _groups.value.find { it.id == stamped.id } ?: stamped.also {
            _groups.value = listOf(it) + _groups.value
            log(it.id, GroupEventType.GROUP_CREATED)
        }
    }

    @Deprecated("M4: placeholder people are replaced by guests (addGuest) and invitations; remove once unused")
    override suspend fun addMember(name: String, email: String): Result<Member> =
        Result.failure(UnsupportedOperationException("Placeholder people were replaced by guests and invitations"))

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult {
        val current = _currentUser.value ?: return AddFriendResult.Error("No user logged in")
        val cleanEmail = Invitation.normalize(email)
        if (!isPlausibleEmail(cleanEmail)) {
            return AddFriendResult.InvalidEmail
        }
        if (cleanEmail == Invitation.normalize(current.email)) {
            return AddFriendResult.CannotAddSelf
        }
        val existing = _members.value.find { Invitation.normalize(it.email) == cleanEmail }
        return when {
            // No account yet: an invitation, never a placeholder user.
            existing == null -> runCatching {
                upsertInvitation(Invitation.friendInviteId(current.id, cleanEmail), cleanEmail, null, current)
            }.fold({ AddFriendResult.Invited(it) }, { AddFriendResult.Error(it.userMessage ?: "Couldn't send the invitation") })
            existing.id in current.friendIds -> AddFriendResult.AlreadyFriends(existing)
            else -> {
                linkFriends(current.id, existing.id)
                AddFriendResult.Success(existing, isNewUser = false)
            }
        }
    }

    override suspend fun removeFriend(friendId: String): Result<Unit> = online(OnlineOnly.FRIEND) {
        val user = me()
        val friend = requireNotNull(getMember(friendId)) { "Person not found" }
        MembershipPolicy.requireCanUnfriend(user.id, friend, _expenses.value, _settlements.value)
        setFriends(user.id, friendId, linked = false)
    }

    /** Mutual friendship: each user's [Member.friendIds] gains the other. */
    private fun linkFriends(aId: String, bId: String) = setFriends(aId, bId, linked = true)

    /** Both sides at once: each user's [Member.friendIds] gains ([linked]) or loses the other. */
    private fun setFriends(aId: String, bId: String, linked: Boolean) {
        _members.value = _members.value.map { m ->
            when (m.id) {
                aId -> m.copy(friendIds = if (linked) (m.friendIds + bId).distinct() else m.friendIds - bId)
                bId -> m.copy(friendIds = if (linked) (m.friendIds + aId).distinct() else m.friendIds - aId)
                else -> m
            }
        }
        val me = _currentUser.value ?: return
        _members.value.find { it.id == me.id }?.let { setCurrentUser(it.copy(isCurrentUser = true)) }
    }

    override suspend fun addExpense(expense: Expense): Result<Expense> = create(expense.id) {
        val stamped = prepareExpense(expense, _currentUser.value?.id)
        stamped.groupId?.let { MembershipPolicy.requireGroupParticipants(stamped, requireGroup(it)) }
        _expenses.value.find { it.id == stamped.id } ?: stamped.also { _expenses.value = listOf(it) + _expenses.value }
    }

    // Soft-deleted expenses live here so they leave [expenses] (and every balance) but can be restored.
    private val deletedById = mutableMapOf<String, Expense>()

    // ---- M7 ----
    private val _deletedExpenses = MutableStateFlow<List<Expense>>(emptyList())
    override val deletedExpenses: StateFlow<List<Expense>> = _deletedExpenses.asStateFlow()
    private fun publishDeleted() { _deletedExpenses.value = deletedById.values.sortedByDescending { it.updatedAt ?: it.timestamp } }
    // ---- end M7 ----
    private val revisionLog = mutableMapOf<String, MutableList<ExpenseRevision>>()

    private fun findAnyExpense(id: String): Expense =
        _expenses.value.find { it.id == id } ?: deletedById[id] ?: throw IllegalArgumentException("Expense not found")

    private fun record(before: Expense, kind: RevisionKind, reason: String, editor: String) {
        revisionLog.getOrPut(before.id) { mutableListOf() }
            .add(0, ExpenseRevision(before.id, before.version + 1, kind, editor, Clock.System.now().toEpochMilliseconds(), reason, before))
    }

    override suspend fun updateExpense(updated: Expense, expectedVersion: Int, reason: String): Result<Expense> = online(OnlineOnly.EDIT) {
        val user = me()
        val current = findAnyExpense(updated.id)
        if (current.version != expectedVersion) throw ExpenseConflictException(current)
        val group = current.groupId?.let { requireGroup(it) }
        val next = updated.copy(
            title = updated.title.trim(),
            createdBy = current.createdBy,
            version = current.version + 1,
            deleted = false,
            updatedBy = user.id,
            updatedAt = Clock.System.now().toEpochMilliseconds()
        )
        ExpensePolicy.requireValidEdit(current, next, group, user.id, reason.trim())
        record(current, RevisionKind.EDITED, reason.trim(), user.id)
        _expenses.value = _expenses.value.map { if (it.id == next.id) next else it }
        next
    }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = online(OnlineOnly.EDIT) {
        val user = me()
        val current = _expenses.value.find { it.id == expenseId } ?: return@online // already deleted: no-op
        require(ExpensePolicy.canModify(current, current.groupId?.let { requireGroup(it) }, user.id)) {
            "Only the person who added this expense or the group owner can delete it"
        }
        record(current, RevisionKind.DELETED, "", user.id)
        deletedById[expenseId] = current.copy(
            version = current.version + 1, deleted = true, updatedBy = user.id, updatedAt = Clock.System.now().toEpochMilliseconds()
        )
        publishDeleted()
        _expenses.value = _expenses.value.filterNot { it.id == expenseId }
    }

    override suspend fun restoreExpense(expenseId: String): Result<Unit> = online(OnlineOnly.EDIT) {
        val user = me()
        val deleted = deletedById[expenseId] ?: return@online // not deleted: no-op
        require(ExpensePolicy.canModify(deleted, deleted.groupId?.let { requireGroup(it) }, user.id)) {
            "Only the person who added this expense or the group owner can restore it"
        }
        record(deleted, RevisionKind.RESTORED, "", user.id)
        deletedById.remove(expenseId)
        publishDeleted()
        val restored = deleted.copy(
            version = deleted.version + 1, deleted = false, updatedBy = user.id, updatedAt = Clock.System.now().toEpochMilliseconds()
        )
        _expenses.value = (listOf(restored) + _expenses.value).sortedByDescending { it.timestamp }
    }

    override suspend fun loadRevisions(expenseId: String): Result<List<ExpenseRevision>> = runCatching {
        findAnyExpense(expenseId)
        revisionLog[expenseId].orEmpty().toList()
    }

    override suspend fun addSettlement(settlement: Settlement): Result<Settlement> = create(settlement.id) {
        val stamped = prepareSettlement(settlement, _currentUser.value?.id, _expenses.value, _settlements.value)
        _settlements.value.find { it.id == stamped.id } ?: stamped.also { _settlements.value = listOf(it) + _settlements.value }
    }

    // ---- M6 ----
    override suspend fun reverseSettlement(settlementId: String, reason: String): Result<Settlement> = create("reversal__$settlementId") {
        prepareReversal(settlementId, reason, _currentUser.value?.id, _settlements.value)
            .also { _settlements.value = listOf(it) + _settlements.value }
    }

    override fun getMember(id: String): Member? = _members.value.find { it.id == id }

    override fun getGroup(id: String): Group? = _groups.value.find { it.id == id }

    override fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        val currentUserId = _currentUser.value?.id ?: return emptyList()
        return _expenses.value.sharedWith(currentUserId, friendId)
    }

    override fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        val currentUserId = _currentUser.value?.id ?: return emptyList()
        return _settlements.value.sharedWith(currentUserId, friendId)
    }

    // ---- M4: groups, guests, invitations (mirrors docs/FIRESTORE_SCHEMA.md "M4 additions") ----

    private fun me(): Member = requireNotNull(_currentUser.value) { "No user logged in" }

    private fun requireGroup(groupId: String): Group = requireNotNull(getGroup(groupId)) { "Group not found" }

    private fun requireMemberOf(groupId: String, user: Member): Group =
        requireGroup(groupId).also { require(user.id in it.memberIds) { "You're not a member of ${it.name}" } }

    private fun saveGroup(group: Group) {
        _groups.value = _groups.value.map { if (it.id == group.id) group else it }
    }

    // ---- Group activity (mirrors docs/FIRESTORE_SCHEMA.md "Group activity") ----

    private val _groupEvents = MutableStateFlow<List<GroupEvent>>(emptyList())
    override val groupEvents: StateFlow<List<GroupEvent>> = _groupEvents.asStateFlow()

    /** Records [type] by the signed-in user, newest first; called right after the change it describes. */
    private fun log(
        groupId: String, type: GroupEventType, subjectId: String? = null, subjectName: String? = null, details: Map<String, String> = emptyMap()
    ) {
        val user = me()
        _groupEvents.value = listOf(groupEvent(groupId, type, user.id, user.name, subjectId, subjectName, details)) + _groupEvents.value
    }

    private fun cleanName(name: String, label: String): String = name.trim().also {
        require(it.isNotEmpty()) { "$label can't be blank" }
        require(it.length <= LedgerValidation.MAX_NAME_LENGTH) { "$label must be at most ${LedgerValidation.MAX_NAME_LENGTH} characters" }
    }

    private fun cleanInviteEmail(email: String, inviter: Member): String = Invitation.normalize(email).also {
        require(isPlausibleEmail(it) && it.length <= 100) { "Enter a valid email address" }
        require(it != Invitation.normalize(inviter.email)) { "You can't invite yourself" }
    }

    private fun saveInvitation(invitation: Invitation) {
        allInvitations.value = allInvitations.value.filterNot { it.id == invitation.id } + invitation
        _invitations.value = visibleInvitations(_currentUser.value)
    }

    /** Same deterministic id twice = one invitation: a pending one is returned as is; the inviter may re-send a declined/cancelled one. */
    private fun upsertInvitation(id: String, email: String, group: Group?, inviter: Member): Invitation {
        val existing = allInvitations.value.find { it.id == id }
        if (existing?.status == InvitationStatus.PENDING) return existing
        if (existing != null) {
            require(existing.invitedBy == inviter.id && existing.status != InvitationStatus.ACCEPTED) {
                "$email has already been invited"
            }
        }
        val invitation = existing?.copy(status = InvitationStatus.PENDING) ?: Invitation(
            id = id,
            email = email,
            groupId = group?.id,
            groupName = group?.name.orEmpty(),
            invitedBy = inviter.id,
            inviterName = inviter.name,
            status = InvitationStatus.PENDING
        )
        saveInvitation(invitation)
        return invitation
    }

    private fun requireInvitation(invitationId: String): Invitation =
        requireNotNull(allInvitations.value.find { it.id == invitationId }) { "Invitation not found" }

    /** Invitee-only transition out of PENDING. */
    private fun respond(invitationId: String, status: InvitationStatus): Invitation {
        val user = me()
        val invitation = requireInvitation(invitationId)
        require(invitation.email == Invitation.normalize(user.email)) { "This invitation isn't addressed to you" }
        require(invitation.status == InvitationStatus.PENDING) { "This invitation is no longer pending" }
        return invitation.copy(status = status)
    }

    override suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group> = create(group.id) {
        val user = me()
        // Idempotent: retrying a create that already landed returns the stored group.
        _groups.value.find { it.id == group.id }?.let { return@create it }
        val emails = inviteEmails.map { cleanInviteEmail(it, user) }.distinct()
        val guests = group.guests.map { guest ->
            require(Guest.isGuestId(guest.id)) { "Invalid guest id" }
            guest.copy(name = cleanName(guest.name, "Guest name"))
        }
        require(guests.size <= MembershipPolicy.MAX_GUESTS) { "A group can have at most ${MembershipPolicy.MAX_GUESTS} guests" }
        require(guests.map { it.id }.toSet().size == guests.size) { "Each guest can appear only once" }
        val stamped = prepareGroup(group.copy(guests = guests), user.id)
        require(stamped.memberIds.size > 1 || guests.isNotEmpty() || emails.isNotEmpty()) {
            "Add at least one person, guest or invitation"
        }
        // Everything is validated above, so this "batch" can't half-apply.
        _groups.value = listOf(stamped) + _groups.value
        log(stamped.id, GroupEventType.GROUP_CREATED)
        emails.forEach { upsertInvitation(Invitation.groupInviteId(stamped.id, it), it, stamped, user) }
        stamped
    }

    override suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit> = online(OnlineOnly.GROUP) {
        val group = requireMemberOf(groupId, me())
        val updated = group.copy(name = cleanName(name, "Group name"), category = category)
        val changes = GroupEvent.changes(group, updated)
        if (changes.isEmpty()) return@online
        saveGroup(updated)
        log(groupId, GroupEventType.GROUP_UPDATED, details = changes)
    }

    override suspend fun addGuest(groupId: String, name: String): Result<Guest> = online(OnlineOnly.GROUP) {
        val group = requireMemberOf(groupId, me())
        require(group.guests.size < MembershipPolicy.MAX_GUESTS) { "A group can have at most ${MembershipPolicy.MAX_GUESTS} guests" }
        val guest = Guest(id = Guest.ID_PREFIX + Uuid.random(), name = cleanName(name, "Guest name"))
        saveGroup(group.copy(guests = group.guests + guest))
        log(groupId, GroupEventType.GUEST_ADDED, guest.id, guest.name)
        guest
    }

    override suspend fun addToGroup(groupId: String, memberId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        val user = me()
        val group = requireMemberOf(groupId, user)
        require(group.createdBy == user.id) { "Only the owner of ${group.name} can add members" }
        val member = requireNotNull(getMember(memberId)) { "Person not found" }
        require(memberId !in group.memberIds) { "${member.name} is already in ${group.name}" }
        require(group.memberIds.size < LedgerValidation.MAX_GROUP_MEMBERS) {
            "A group can have at most ${LedgerValidation.MAX_GROUP_MEMBERS} members"
        }
        saveGroup(group.copy(memberIds = group.memberIds + memberId))
        log(groupId, GroupEventType.MEMBER_ADDED, memberId, member.name)
    }

    override suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation> = runCatching {
        val user = me()
        val group = requireMemberOf(groupId, user)
        val clean = cleanInviteEmail(email, user)
        val member = _members.value.find { Invitation.normalize(it.email) == clean }
        require(member == null || member.id !in group.memberIds) { "${member?.name} is already in ${group.name}" }
        upsertInvitation(Invitation.groupInviteId(group.id, clean), clean, group, user)
    }

    override suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        val user = me()
        val group = requireMemberOf(groupId, user)
        require(group.createdBy == user.id) { "Only the owner of ${group.name} can remove people" }
        require(memberOrGuestId in MembershipPolicy.participantIds(group)) { "That person isn't in ${group.name}" }
        MembershipPolicy.requireCanLeave(memberOrGuestId, group, _expenses.value, _settlements.value)
        saveGroup(group.copy(memberIds = group.memberIds - memberOrGuestId, guests = group.guests.filterNot { it.id == memberOrGuestId }))
        val name = group.guests.find { it.id == memberOrGuestId }?.name ?: getMember(memberOrGuestId)?.name
        log(groupId, GroupEventType.MEMBER_REMOVED, memberOrGuestId, name)
    }

    override suspend fun leaveGroup(groupId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        val user = me()
        val group = requireMemberOf(groupId, user)
        MembershipPolicy.requireCanLeave(user.id, group, _expenses.value, _settlements.value)
        saveGroup(group.copy(memberIds = group.memberIds - user.id))
        log(groupId, GroupEventType.MEMBER_LEFT)
    }

    override suspend fun deleteGroup(groupId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        val user = me()
        MembershipPolicy.requireCanDelete(user.id, requireMemberOf(groupId, user), _expenses.value, _settlements.value)
        _groups.value = _groups.value.filterNot { it.id == groupId }
        allInvitations.value = allInvitations.value.filterNot { it.groupId == groupId && it.invitedBy == user.id }
        _invitations.value = visibleInvitations(user)
        joinLinks.values.removeAll { it == groupId }
    }

    override suspend fun acceptInvitation(invitationId: String): Result<Unit> = online(OnlineOnly.INVITATION) {
        val user = me()
        val accepted = respond(invitationId, InvitationStatus.ACCEPTED)
        val groupId = accepted.groupId
        if (groupId != null) {
            val group = requireGroup(groupId)
            if (user.id !in group.memberIds) {
                saveGroup(group.copy(memberIds = group.memberIds + user.id))
                log(groupId, GroupEventType.MEMBER_JOINED, user.id, details = mapOf(GroupEvent.VIA to GroupEvent.VIA_INVITE))
            }
        } else {
            linkFriends(user.id, accepted.invitedBy)
        }
        saveInvitation(accepted)
    }

    override suspend fun declineInvitation(invitationId: String): Result<Unit> = online(OnlineOnly.INVITATION) {
        saveInvitation(respond(invitationId, InvitationStatus.DECLINED))
    }

    // Like Firestore: works offline (the write is queued), and already gone succeeds.
    override suspend fun deleteInvitation(invitationId: String): Result<Unit> = runCatching {
        val invitation = allInvitations.value.find { it.id == invitationId } ?: return@runCatching
        require(invitation.invitedBy == me().id) { "Only the person who sent this invitation can delete it" }
        allInvitations.value -= invitation
        _invitations.value = visibleInvitations(_currentUser.value)
    }

    // ---- Join links (mirrors docs/FIRESTORE_SCHEMA.md "Join links") ----

    /** token -> groupId. A reset removes the old token, so its links stop working. */
    private val joinLinks = mutableMapOf<String, String>()

    override suspend fun joinLink(groupId: String): Result<String> =
        getGroup(groupId)?.takeIf { _currentUser.value?.id in it.memberIds }?.joinToken?.let { Result.success(JoinLinks.url(it)) }
            ?: online(OnlineOnly.GROUP) { JoinLinks.url(newJoinToken(requireMemberOf(groupId, me()))) }

    override suspend fun resetJoinLink(groupId: String): Result<String> = online(OnlineOnly.GROUP) {
        val group = requireMemberOf(groupId, me())
        require(group.createdBy == me().id) { "Only the owner of ${group.name} can reset its link" }
        JoinLinks.url(newJoinToken(group))
    }

    override suspend fun previewJoinLink(token: String): Result<JoinPreview> = online(OnlineOnly.GROUP) {
        val group = linkedGroup(token)
        JoinPreview(group.id, group.name, alreadyMember = me().id in group.memberIds)
    }

    override suspend fun joinByLink(token: String): Result<String> = online(OnlineOnly.GROUP) {
        val user = me()
        val group = linkedGroup(token)
        if (user.id !in group.memberIds) {
            require(group.memberIds.size < LedgerValidation.MAX_GROUP_MEMBERS) {
                "Couldn't join. The group is full (${LedgerValidation.MAX_GROUP_MEMBERS} people)."
            }
            saveGroup(group.copy(memberIds = group.memberIds + user.id))
            log(group.id, GroupEventType.MEMBER_JOINED, user.id, details = mapOf(GroupEvent.VIA to GroupEvent.VIA_LINK))
        }
        group.id
    }

    private fun newJoinToken(group: Group): String {
        val token = Uuid.random().toString().replace("-", "")
        group.joinToken?.let(joinLinks::remove)
        joinLinks[token] = group.id
        saveGroup(group.copy(joinToken = token))
        return token
    }

    private fun linkedGroup(token: String): Group = joinLinks[token]?.let(::getGroup) ?: throw InvalidJoinLinkException()
}
