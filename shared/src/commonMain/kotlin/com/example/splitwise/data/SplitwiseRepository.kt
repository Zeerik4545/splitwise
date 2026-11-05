package com.example.splitwise.data

import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.settings.SecurityInfo
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.LedgerCalculator
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.jvm.JvmName
import kotlin.time.Clock

sealed class AddFriendResult {
    data class Success(val friend: Member, val isNewUser: Boolean) : AddFriendResult()
    data class AlreadyFriends(val friend: Member) : AddFriendResult()
    /** No account uses this email yet: a friend invitation was created instead. */
    data class Invited(val invitation: Invitation) : AddFriendResult()
    object CannotAddSelf : AddFriendResult()
    object InvalidEmail : AddFriendResult()
    data class Error(val message: String) : AddFriendResult()
}

sealed class AuthResult {
    data class Success(val member: Member) : AuthResult()
    data class Error(val message: String) : AuthResult()
    /** User backed out of an interactive flow (e.g. closed the Google account picker). Show nothing. */
    object Cancelled : AuthResult()
    /** Sign in with Apple isn't set up in this build or project; the caller shows its "not set up" text. */
    object NotConfigured : AuthResult()
}

/** Drives the top-level gate: launch screen → auth flow → verify email → app. */
sealed interface SessionState {
    /** Firebase is still restoring the persisted session; never render signed-out UI yet. */
    object Restoring : SessionState
    object SignedOut : SessionState
    data class SignedIn(val member: Member, val isEmailVerified: Boolean) : SessionState
}

/** Identity/session operations. Kept separate from ledger access so auth can evolve independently. */
interface AuthenticationRepository {
    val currentUser: StateFlow<Member?>
    val sessionState: StateFlow<SessionState>

    /** Creates the account and sends a verification email. */
    suspend fun signUp(name: String, email: String, password: String): AuthResult
    suspend fun signIn(email: String, password: String): AuthResult
    /**
     * Exchanges a Google ID token (Credential Manager on Android, GIDSignIn on iOS) for a Firebase session. iOS also needs
     * the [accessToken] (Firebase's iOS Google credential requires both); Android passes null.
     */
    suspend fun signInWithGoogle(idToken: String, accessToken: String? = null): AuthResult
    /** Runs Sign in with Apple through [apple] and opens (or first creates) the profile, as Google sign-in does. */
    suspend fun signInWithApple(apple: AppleSignInProvider): AuthResult = AuthResult.NotConfigured
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun resendVerificationEmail(): Result<Unit>
    /** Reloads the Firebase user; returns the fresh verified flag and updates [sessionState]. */
    suspend fun refreshEmailVerification(): Result<Boolean>
    fun signOut()

    // ---- M9: account & privacy ---- (defaults keep older test doubles compiling; both real repositories override)

    /** Renames the signed-in user (trimmed, 1..100 chars). Fails with a readable message otherwise. */
    suspend fun updateProfile(name: String): Result<Member> = unsupportedM9()
    /** Stores the default currency on the user's profile; [code] must be a supported currency. */
    suspend fun updateDefaultCurrency(code: String): Result<Unit> = unsupportedM9()
    /** Sign-in methods and last sign-in time of this device's session. */
    fun securityInfo(): SecurityInfo = SecurityInfo(usesPassword = false, usesGoogle = false, lastSignInAt = null)
    /** Re-authenticates the email/password account with [currentPassword]; reuse before any sensitive action. */
    suspend fun reauthenticate(currentPassword: String): PasswordChangeResult = PasswordChangeResult.Failure(PasswordChangeError.OTHER)
    /** Re-authenticates with [currentPassword], then sets [newPassword]. */
    suspend fun changePassword(currentPassword: String, newPassword: String): PasswordChangeResult =
        PasswordChangeResult.Failure(PasswordChangeError.OTHER)

    // ---- Phone lookup (docs/FIRESTORE_SCHEMA.md "Phone lookup") ----

    /** The signed-in user's phone number (E.164), readable only by them; null when none is saved. */
    suspend fun loadPhone(): Result<String?> = Result.success(null)
    /**
     * Saves [raw] (normalised to E.164) so people who have the number can find this account; blank removes it.
     * Returns the saved number. Fails with [PhoneTakenException] when another account already uses it.
     */
    suspend fun updatePhone(raw: String): Result<String?> = unsupportedM9()

    // ---- Account deletion (docs/PLAN.md M9 "Account deletion") ----

    /**
     * Deletes the signed-in account, in this order: refused until the server has confirmed the ledger, then blocked
     * while any balance is open ([accountDeletionGate]);
     * re-authenticates with [proof]; one batch replaces the profile with a tombstone and deletes the phone number, push
     * devices and sent invitations; push is unregistered; the sign-in is deleted and the session ends. Needs a
     * connection. Safe to retry after any failure. Never throws.
     */
    suspend fun deleteAccount(proof: Reauthentication): AccountDeletionResult =
        AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)

    /** Apple's sheet or web flow for deleting the account: null once proven (then [Reauthentication.Apple]); else the result. */
    suspend fun reauthenticateWithApple(apple: AppleSignInProvider): AccountDeletionResult? =
        AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
}

/** A fresh sign-in, which deleting an account needs. */
sealed interface Reauthentication {
    data class Password(val password: String) : Reauthentication
    /** An ID token from [com.example.splitwise.data.auth.GoogleIdTokenProvider], for the same Google account. */
    data class Google(val idToken: String, val accessToken: String? = null) : Reauthentication
    /**
     * Apple already re-authenticated through [AuthenticationRepository.reauthenticateWithApple]. Its sheet or web flow
     * runs in the screen's scope, not the deletion's: on Android it holds the Activity, which must not outlive the screen.
     */
    data object Apple : Reauthentication
}

sealed interface AccountDeletionResult {
    /** Nothing changed: settle these first. Each is a debt the user is part of, in a group or direct. */
    data class Blocked(val openBalances: List<Debt>) : AccountDeletionResult
    /** Nothing changed: the server hasn't confirmed the balances yet (still loading, or a write still syncing). */
    object NotSynced : AccountDeletionResult
    /** Nothing changed: the password was wrong, the Google account or Apple ID wasn't this one, or Apple's sheet was closed. */
    object NeedsReauth : AccountDeletionResult
    /** The account is gone and the session has ended. */
    object Done : AccountDeletionResult
    /** [dataRemoved]: the profile is already a tombstone but the sign-in still exists; retrying finishes the job. */
    data class Failed(val error: PasswordChangeError, val dataRemoved: Boolean) : AccountDeletionResult
}

/** What a deleted account's profile shows to the people it shared history with (the rules require this name). */
const val DELETED_USER_NAME = "Deleted user"
const val DELETED_USER_COLOR = 0xFF757575

/**
 * The check before anything changes (both repositories). Balances count only when the server has confirmed the whole
 * ledger: every listener synced not from cache ([SyncState.Synced]) and no write still pending. Otherwise a half-loaded
 * or stale cache could look settled while a real balance is open. Null: go on.
 */
fun accountDeletionGate(
    userId: String, isOnline: Boolean, syncState: SyncState, pendingIds: Set<String>, expenses: List<Expense>, settlements: List<Settlement>,
): AccountDeletionResult? = when {
    !isOnline -> AccountDeletionResult.Failed(PasswordChangeError.OFFLINE, dataRemoved = false)
    (syncState as? SyncState.Synced)?.fromCache != false || pendingIds.isNotEmpty() -> AccountDeletionResult.NotSynced
    else -> accountDeletionBlockers(userId, expenses, settlements).takeIf { it.isNotEmpty() }?.let(AccountDeletionResult::Blocked)
}

/**
 * What blocks deleting [userId]'s account: every debt they are part of, simplified per group (what the group screen
 * shows) plus the direct ones. Empty = settled up everywhere.
 */
fun accountDeletionBlockers(userId: String, expenses: List<Expense>, settlements: List<Settlement>): List<Debt> {
    val groupIds = (expenses.mapNotNull { it.groupId } + settlements.mapNotNull { it.groupId }).distinct()
    val inGroups = groupIds.flatMap { groupId ->
        LedgerCalculator().simplifiedDebts(expenses.filter { it.groupId == groupId }, settlements.filter { it.groupId == groupId }, groupId)
    }
    return SettlementPolicy.directDebts(userId, expenses, settlements) +
        inGroups.filter { it.fromMemberId == userId || it.toMemberId == userId }
}

private fun <T> unsupportedM9(): Result<T> = Result.failure(UnsupportedOperationException("Not supported"))

/** Health of the realtime ledger data, so screens can tell loading, offline and failure apart from empty. */
sealed interface SyncState {
    /** No snapshot received yet for the current session. */
    object Loading : SyncState
    /** Data is usable. [fromCache] = served from the local cache (offline or not yet confirmed by the server). */
    data class Synced(val fromCache: Boolean, val lastSyncedAt: Long?) : SyncState
    /** A listener failed. [permissionDenied] = the user lost access (rules rejected the query). */
    data class Failed(val message: String, val permissionDenied: Boolean) : SyncState
}

/** Shared-ledger reads, writes, and queries. */
interface LedgerRepository {
    val syncState: StateFlow<SyncState>
    /** Re-attaches realtime listeners after a failure. */
    fun retrySync()
    val members: StateFlow<List<Member>>
    val groups: StateFlow<List<Group>>
    val expenses: StateFlow<List<Expense>>
    val settlements: StateFlow<List<Settlement>>

    // Creates take a model built by the caller with a client-generated id ([newId]). The id is the
    // document ID and the idempotency key: creating the same id twice stores one record and succeeds
    // both times. The repository sets `createdBy` to the signed-in user and validates the record with
    // [LedgerValidation] before anything is written.

    /** The signed-in user is always added to [Group.memberIds]. */
    suspend fun addGroup(group: Group): Result<Group>
    @Deprecated("M4: placeholder people are replaced by guests (addGuest) and invitations; remove once unused")
    suspend fun addMember(name: String, email: String = ""): Result<Member>
    suspend fun addFriendByEmail(email: String, nameIfNew: String = ""): AddFriendResult
    /** Ends the friendship on both sides. Fails while anything is open between you outside groups. Needs a connection. */
    suspend fun removeFriend(friendId: String): Result<Unit>
    /** The registered user who saved [raw] (normalised to E.164) as their phone number, or null. Needs a connection. */
    suspend fun findUserByPhone(raw: String): Result<Member?>
    /** [Expense.timestamp] is the user-selected date. The signed-in user must be the payer or in the split. */
    suspend fun addExpense(expense: Expense): Result<Expense>
    /**
     * Corrects an expense (creator or group owner, [com.example.splitwise.domain.ledger.ExpensePolicy]).
     * Fails with [com.example.splitwise.data.model.ExpenseConflictException] when the stored version
     * isn't [expectedVersion]. Records a revision with [reason] and the previous values.
     */
    suspend fun updateExpense(updated: Expense, expectedVersion: Int, reason: String): Result<Expense>
    /** Soft delete (creator or group owner): leaves [expenses] and balances, keeps history; [restoreExpense] undoes it. */
    suspend fun deleteExpense(expenseId: String): Result<Unit>
    suspend fun restoreExpense(expenseId: String): Result<Unit>
    /** Newest first. */
    suspend fun loadRevisions(expenseId: String): Result<List<ExpenseRevision>>
    /**
     * The signed-in user must be the payer or the recipient. M6: overpayment is blocked: the amount
     * may not exceed [com.example.splitwise.domain.ledger.SettlementPolicy.outstanding] (checked before writing).
     */
    suspend fun addSettlement(settlement: Settlement): Result<Settlement>

    // ---- M6: settlements (docs/FIRESTORE_SCHEMA.md "M6 additions") ----

    /**
     * Linked reversal of a payment, by its payer or recipient, at most once: a new settlement
     * `reversal__{settlementId}` with the parties swapped and [reason]. The original is never changed.
     */
    suspend fun reverseSettlement(settlementId: String, reason: String): Result<Settlement>

    // ---- M4: groups, guests, invitations (see docs/FIRESTORE_SCHEMA.md "M4 additions") ----

    /** Pending invitations addressed to the signed-in user's email, plus invitations they sent (any status). */
    val invitations: StateFlow<List<Invitation>>
    /** Creates the group (guests ride in [Group.guests]) and one invitation per email in one atomic batch. */
    suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group>
    suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit>
    suspend fun addGuest(groupId: String, name: String): Result<Guest>
    /** Owner only: [memberId], a friend or co-member with an account, joins the group as a member. */
    suspend fun addToGroup(groupId: String, memberId: String): Result<Unit>
    suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation>
    /** Owner only. Fails with a readable message while that member/guest has a non-zero balance in the group. */
    suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit>
    /** Fails while the user has a non-zero balance in the group; the owner can't leave. */
    suspend fun leaveGroup(groupId: String): Result<Unit>
    /**
     * Owner only, once every balance in the group is settled: gone for everyone, with its join link and the owner's
     * invitations to it. Its expenses and payments stay in each participant's history.
     */
    suspend fun deleteGroup(groupId: String): Result<Unit>
    /** Group invite: joins the group. Friend invite: links both users as friends. */
    suspend fun acceptInvitation(invitationId: String): Result<Unit>
    suspend fun declineInvitation(invitationId: String): Result<Unit>
    /** Inviter only, any status: gone for good (a pending one for the invitee too). Works offline; already gone succeeds. */
    suspend fun deleteInvitation(invitationId: String): Result<Unit>

    // ---- Join links (docs/FIRESTORE_SCHEMA.md "Join links"; build and parse URLs with [JoinLinks]) ----

    /** The group's shareable join URL; creates its token (any member) when it has none yet. */
    suspend fun joinLink(groupId: String): Result<String>
    /** Owner only: a new token, so every earlier link stops working. Returns the new URL. */
    suspend fun resetJoinLink(groupId: String): Result<String>
    /** What [token] points to. Fails with [InvalidJoinLinkException] when it doesn't exist (malformed or reset). */
    suspend fun previewJoinLink(token: String): Result<JoinPreview>
    /** Joins the group behind [token] (a no-op when already a member). Returns the group id. Needs a connection. */
    suspend fun joinByLink(token: String): Result<String>

    // ---- Group activity (docs/FIRESTORE_SCHEMA.md "Group activity") ----

    /**
     * The activity logs (created, joined, left, removed, guest added, renamed) of the user's groups,
     * newest first. Every group and membership write above logs its event atomically.
     */
    val groupEvents: StateFlow<List<GroupEvent>>

    // ---- M7 ----

    /** Soft-deleted expenses the user can still read (kept for Activity history); never part of [expenses] or balances. */
    val deletedExpenses: StateFlow<List<Expense>>

    // ---- end M7 ----
    // ---- M8: offline & sync (docs/PLAN.md M8) ----

    /**
     * True while the device has a network connection. While false, creates are applied locally and
     * queued ([pendingIds]); online-only operations (expense edit/delete/restore, group and membership
     * changes, invitation answers) fail at once with [com.example.splitwise.data.sync.OfflineException].
     */
    val isOnline: StateFlow<Boolean> get() = ALWAYS_ONLINE
    /** Ids of records written on this device that the server hasn't acknowledged yet ("Waiting to sync"). */
    val pendingIds: StateFlow<Set<String>> get() = NOTHING_PENDING
    /** Queued writes the server rejected ("Couldn't sync"). Expenses carry their draft for "Edit and retry". */
    val rejectedWrites: StateFlow<List<QueuedWrite>> get() = NOTHING_REJECTED
    fun discardRejectedWrite(id: String) = Unit

    fun getMember(id: String): Member?
    fun getGroup(id: String): Group?
    fun getSharedExpensesWithFriend(friendId: String): List<Expense>
    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement>
}

/** A join link's target, for the "Join <group>?" prompt. [groupName] is a snapshot from when the link was made. */
data class JoinPreview(val groupId: String, val groupName: String, val alreadyMember: Boolean)

/** The join link doesn't exist: it's malformed, or the group owner reset it. */
class InvalidJoinLinkException : Exception("This link doesn't work anymore. Ask a group member for a new one.")

/**
 * Shareable group links on Firebase Hosting: `https://splitwise-9d8c08.web.app/join/<token>`. The
 * web page sends people without the app to the Play Store; App Links open the app directly.
 */
object JoinLinks {
    private val HOSTS = listOf("splitwise-9d8c08.web.app", "splitwise-9d8c08.firebaseapp.com")
    private val TOKEN = Regex("[A-Za-z0-9]{20,64}")

    /** The app's web page: what it does and where to get it. */
    val HOME = "https://${HOSTS.first()}"

    fun url(token: String): String = "$HOME/join/$token"

    /** Same shape the rules accept: a Firestore auto-ID (20 chars) or longer, letters and digits only. */
    fun isToken(token: String): Boolean = TOKEN.matches(token)

    /** The token in [link] (either host; trailing slash, query and fragment ignored), or null when it isn't a join link. */
    fun tokenFrom(link: String?): String? {
        val uri = parseUrl(link?.trim().orEmpty()) ?: return null
        val path = uri.path
        if (!"https".equals(uri.scheme, ignoreCase = true) || HOSTS.none { it.equals(uri.host, ignoreCase = true) }) return null
        if (!path.startsWith("/join/")) return null
        return path.removePrefix("/join/").removeSuffix("/").takeIf(::isToken)
    }
}

/** The parts of a hierarchical URL that [JoinLinks.tokenFrom] reads; [host] is null without an authority. */
private class ParsedUrl(val scheme: String, val host: String?, val path: String)

/**
 * The scheme, host and path of [s] as java.net.URI splits them (scheme://userinfo@host:port/path?query#fragment).
 * Null where URI throws on a character it never allows (spaces, controls, `"<>\^`{|}`) or when there's no scheme.
 * ponytail: no percent-decoding of the path (URI.getPath decodes); an escaped token is refused, never a wrong one accepted.
 */
private fun parseUrl(s: String): ParsedUrl? {
    if (s.any { it <= ' ' || it in "\"<>\\^`{|}" }) return null
    val colon = s.indexOf(':')
    if (colon < 1 || !s[0].isLetter() || s.substring(0, colon).any { !(it.isLetterOrDigit() || it in "+-.") }) return null
    val rest = s.substring(colon + 1).substringBefore('#').substringBefore('?')
    if (!rest.startsWith("//")) return ParsedUrl(s.substring(0, colon), null, if (rest.startsWith("/")) rest else "")
    val authority = rest.substring(2).substringBefore('/')
    val host = authority.substringAfterLast('@').substringBefore(':').takeIf { it.isNotEmpty() }
    return ParsedUrl(s.substring(0, colon), host, rest.substring(2 + authority.length))
}

private val ALWAYS_ONLINE: StateFlow<Boolean> = MutableStateFlow(true)
private val NOTHING_PENDING: StateFlow<Set<String>> = MutableStateFlow(emptySet())
private val NOTHING_REJECTED: StateFlow<List<QueuedWrite>> = MutableStateFlow(emptyList())

/** Creator-scoped checks shared by both repositories; returns the record stamped with [creatorId]. */
fun prepareGroup(group: Group, creatorId: String?): Group {
    requireNotNull(creatorId) { "No user logged in" }
    val stamped = group.copy(name = group.name.trim(), memberIds = (group.memberIds + creatorId).distinct(), createdBy = creatorId)
    LedgerValidation.requireValid(stamped, creatorId)
    return stamped
}

fun prepareExpense(expense: Expense, creatorId: String?): Expense {
    requireNotNull(creatorId) { "No user logged in" }
    val stamped = expense.copy(title = expense.title.trim(), createdBy = creatorId)
    LedgerValidation.requireValid(stamped, creatorId)
    return stamped
}

/** M6: also blocks overpayment against the current ledger ([expenses], [settlements]). */
fun prepareSettlement(settlement: Settlement, creatorId: String?, expenses: List<Expense>, settlements: List<Settlement>): Settlement {
    requireNotNull(creatorId) { "No user logged in" }
    val stamped = settlement.copy(createdBy = creatorId, note = settlement.note.trim())
    LedgerValidation.requireValid(stamped, creatorId)
    require(!stamped.isReversal) { "Use reverseSettlement to reverse a payment" }
    SettlementPolicy.requireWithinDebt(stamped, expenses, settlements)
    return stamped
}

/** M6: the reversal of [settlementId] by [userId], validated against the visible [settlements]. */
fun prepareReversal(settlementId: String, reason: String, userId: String?, settlements: List<Settlement>): Settlement {
    requireNotNull(userId) { "No user logged in" }
    val original = requireNotNull(settlements.find { it.id == settlementId }) { "Payment not found" }
    return SettlementPolicy.reversal(original, userId, reason, settlements, Clock.System.now().toEpochMilliseconds())
        .also { LedgerValidation.requireValid(it, userId) }
}

/** Expenses that involve both the current user and [friendId] (group or direct). */
fun List<Expense>.sharedWith(currentUserId: String, friendId: String): List<Expense> =
    filter { currentUserId in it.participantIds && friendId in it.participantIds }

/** Settlements between the current user and [friendId], either direction. */
@JvmName("settlementsSharedWith")
fun List<Settlement>.sharedWith(currentUserId: String, friendId: String): List<Settlement> =
    filter { setOf(it.fromMemberId, it.toMemberId) == setOf(currentUserId, friendId) }

/**
 * Compatibility facade for the current single-backend implementation.
 *
 * Presentation code depends on the focused parent contracts; the facade lets one implementation
 * provide both until authentication and ledger storage are split into separate adapters.
 */
interface SplitwiseRepository : AuthenticationRepository, LedgerRepository {
    fun close() = Unit
}

private val plausibleEmail = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Basic shape check (x@y.z) shared by both repositories; the backend is the real validator. */
fun isPlausibleEmail(email: String): Boolean = plausibleEmail.matches(email)
