package com.example.splitwise.data.firebase

import com.example.splitwise.data.AccountDeletionResult
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.Reauthentication
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.AppleSignInResult
import com.example.splitwise.data.firebase.dto.UserDto
import com.example.splitwise.data.firebase.dto.field
import com.example.splitwise.data.firebase.dto.fieldMap
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.log
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.settings.MIN_PASSWORD_LENGTH
import com.example.splitwise.data.settings.PROFILE_NAME_MAX
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.settings.SecurityInfo
import com.example.splitwise.data.settings.cleanProfileName
import com.example.splitwise.domain.money.Currencies
import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.FirebaseTooManyRequestsException
import dev.gitlive.firebase.auth.EmailAuthProvider
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseAuthInvalidCredentialsException
import dev.gitlive.firebase.auth.FirebaseAuthInvalidUserException
import dev.gitlive.firebase.auth.FirebaseAuthUserCollisionException
import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.GoogleAuthProvider
import dev.gitlive.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.time.Clock

internal const val OFFLINE_MESSAGE = "You're offline. Check your connection and try again."
internal const val DELETED_ACCOUNT_MESSAGE = "This account was deleted."

/** Firebase Auth's provider ids (GoogleAuthProvider.PROVIDER_ID / EmailAuthProvider.PROVIDER_ID on Android). */
private const val GOOGLE_PROVIDER = "google.com"
private const val APPLE_PROVIDER = "apple.com"
private const val PASSWORD_PROVIDER = "password"

/**
 * Firebase Auth session plus the signed-in user's profile (users/{uid}): sign-in/up/out, password
 * reset, email verification, and the [currentUser] / [sessionState] pair. Reacting to auth-state
 * changes (which also drives the ledger listeners) is wired by the facade through [restoreSession].
 */
internal class FirebaseIdentitySource(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    /** Runs before a tombstoned account's session is ended (see [endDeletedAccount]); the facade unregisters push. */
    private val onDeletedAccount: suspend (uid: String) -> Unit = {},
) : AuthenticationRepository {

    private val profileColors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF155EEF)

    private val _currentUser = MutableStateFlow<Member?>(null)
    override val currentUser: StateFlow<Member?> = _currentUser.asStateFlow()

    // Restoring until the auth listener reports the persisted session (or its absence).
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    // Main-thread scope for the auth listener's profile load; cancelled in close().
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var profileJob: Job? = null
    // Set by an Apple re-authentication for deletion; revoked in deleteSignIn (Apple requires it, App Store 5.1.1(v)).
    private var appleRevocationToken: String? = null
    // The uid a successful Apple re-authentication proved, consumed by reauthenticateForDeletion(Apple): the proof itself carries nothing.
    private var appleReauthUid: String? = null

    val authUid: String? get() = auth.currentUser?.uid

    /** The signed-in user's lowercased email once verified (what the rules' `email_verified` needs); else null. */
    val verifiedEmail: String? get() = auth.currentUser?.takeIf { it.isVerified() }?.email?.let(Invitation::normalize)

    fun cancelProfileLoad() {
        profileJob?.cancel()
    }

    /** Auth listener reported [user]: publish [cached] (from the members listener) or load the profile. */
    fun restoreSession(user: FirebaseUser, cached: Member?) {
        if (cached != null) {
            publishSignedIn(cached.copy(isCurrentUser = true), user)
            return
        }
        // Load only: signUp/signIn/signInWithGoogle create a missing profile themselves. Creating it
        // here too would race signUp's write (and the rules reject the second write's new createdAt).
        profileJob = scope.launch {
            val member = loadOrCreateProfile(user, fallbackName = null, create = false)
            if (auth.currentUser?.uid != user.uid) return@launch
            if (member == null) endDeletedAccount(user) else publishSignedIn(member, user)
        }
    }

    fun markSignedOut() {
        _sessionState.value = SessionState.SignedOut
    }

    fun clearCurrentUser() {
        _currentUser.value = null
    }

    /** The current user's profile changed locally (e.g. friend list); the session keeps its member. */
    fun setCurrentUser(member: Member) {
        _currentUser.value = member
    }

    /** Keeps [currentUser] and the signed-in session's member in step with the members listener. */
    fun onMembersSnapshot(members: List<Member>) {
        val currentUid = auth.currentUser?.uid
        if (currentUid == null) {
            _currentUser.value = null
            return
        }
        val found = members.find { it.id == currentUid } ?: return
        val session = _sessionState.value
        if (session is SessionState.SignedIn && session.member.id == found.id) {
            val me = found.copy(isCurrentUser = true)
            _currentUser.value = me
            _sessionState.value = session.copy(member = me)
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun FirebaseUser.isVerified(): Boolean =
        // Google and Apple vouch for the address (Apple's relay address included).
        isEmailVerified || providerData.any { it.providerId == GOOGLE_PROVIDER || it.providerId == APPLE_PROVIDER }

    /** Single write path for a signed-in session, so [currentUser] and [sessionState] never disagree. */
    private fun publishSignedIn(member: Member, user: FirebaseUser) {
        // An explicit sign-in supersedes any listener load still in flight for the same user.
        profileJob?.cancel()
        _currentUser.value = member
        _sessionState.value = SessionState.SignedIn(member, user.isVerified())
    }

    /**
     * Reads users/{uid}. When it is missing and [create] is set, writes a new profile from
     * [fallbackName] / the auth profile. Any Firestore failure falls back to a Member built from
     * FirebaseUser fields, so the session never gets stuck in Restoring. Null: the profile is an account-deletion
     * tombstone (the app stopped between the deletion batch and deleting the sign-in); see [endDeletedAccount].
     */
    private suspend fun loadOrCreateProfile(user: FirebaseUser, fallbackName: String?, create: Boolean = true): Member? {
        val fallback = Member(
            id = user.uid,
            name = (fallbackName?.trim()?.ifBlank { null }
                ?: user.displayName?.trim()?.ifBlank { null }
                ?: user.email?.substringBefore("@")?.trim()?.ifBlank { null }
                ?: "User").take(100),
            email = user.email?.trim()?.lowercase().orEmpty(),
            avatarColorHex = profileColors.random(),
            isCurrentUser = true
        )
        return try {
            val ref = firestore.collection(UserDto.COLLECTION).document(user.uid)
            val doc = ref.get()
            val data = doc.fieldMap()
            if (data.field<Boolean>(UserDto.DELETED) == true) {
                null
            } else if (doc.exists) {
                UserDto.mergeProfile(fallback, data)
            } else {
                if (create) ref.set(UserDto.toMap(fallback, createdAt = Clock.System.now().toEpochMilliseconds()))
                fallback
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Unable to load or create profile for ${user.uid}", e)
            fallback
        }
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthResult {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) {
            return AuthResult.Error("Please enter your full name")
        }
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }

        return try {
            val authResult = auth.createUserWithEmailAndPassword(cleanEmail, password)
            val user = authResult.user ?: return AuthResult.Error("Failed to create user account")

            try {
                user.setDisplayName(cleanName)
            } catch (e: Exception) {
                log(LogLevel.WARN, LOG_TAG, "Could not update display name in Firebase Auth", e)
            }

            try {
                user.sendEmailVerification()
            } catch (e: Exception) {
                // Not fatal: the verify screen offers a resend.
                log(LogLevel.WARN, LOG_TAG, "Could not send verification email", e)
            }

            val member = loadOrCreateProfile(user, fallbackName = cleanName) ?: return endDeletedAccount(user)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: FirebaseAuthWeakPasswordException) {
            AuthResult.Error(e.reason ?: "Password is too weak. Please use at least 6 characters.")
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists. Please log in instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("The email address is improperly formatted.")
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Signup failed", e)
            AuthResult.Error(e.userMessage ?: "Failed to create account. Please try again.")
        }
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.isBlank()) {
            return AuthResult.Error("Please enter your password")
        }

        return try {
            val authResult = auth.signInWithEmailAndPassword(cleanEmail, password)
            val user = authResult.user ?: return AuthResult.Error("Authentication failed")

            val member = loadOrCreateProfile(user, fallbackName = null) ?: return endDeletedAccount(user)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("Incorrect email or password. Please try again.")
        } catch (e: FirebaseAuthInvalidUserException) {
            AuthResult.Error("No account found with this email. Please sign up.")
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Sign-in failed", e)
            AuthResult.Error(e.userMessage ?: "Failed to log in. Please check your credentials.")
        }
    }

    override suspend fun signInWithGoogle(idToken: String, accessToken: String?): AuthResult {
        val failed = "Google sign-in failed. Please try again."
        if (idToken.isBlank()) {
            return AuthResult.Error(failed)
        }

        return try {
            val credential = GoogleAuthProvider.credential(idToken, accessToken)
            val user = auth.signInWithCredential(credential).user ?: return AuthResult.Error(failed)
            if (user.email.isNullOrBlank()) {
                signOut()
                return AuthResult.Error("This Google account has no email address. Please use a different account.")
            }

            // Same email as an existing email/password account → Firebase returns the same UID,
            // so this loads the existing profile instead of creating a duplicate.
            val member = loadOrCreateProfile(user, fallbackName = null) ?: return endDeletedAccount(user)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists with a different sign-in method. Sign in with your email and password instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error(failed)
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Google sign-in failed", e)
            AuthResult.Error(failed)
        }
    }

    /**
     * Same policy as [signInWithGoogle]: one account per email, so an Apple ID with the email of an existing account gets
     * that account (or the collision message). Apple shares the name only on the first authorization: it names a new
     * profile (and the Auth user, as signUp does), and an existing profile keeps its name. A "Hide My Email" user's email
     * is an @privaterelay.appleid.com address, so email invitations to their real address don't find them.
     */
    override suspend fun signInWithApple(apple: AppleSignInProvider): AuthResult {
        val failed = "Apple sign-in failed. Please try again."
        return try {
            val result = when (val outcome = apple.signIn(auth)) {
                is AppleSignInResult.Success -> outcome
                AppleSignInResult.Cancelled -> return AuthResult.Cancelled
                AppleSignInResult.NotConfigured -> return AuthResult.NotConfigured
                is AppleSignInResult.Error -> return AuthResult.Error(outcome.message)
            }
            val user = auth.currentUser ?: return AuthResult.Error(failed)
            if (user.email.isNullOrBlank()) {
                signOut()
                return AuthResult.Error("This Apple ID didn't share an email address. Please use a different sign-in method.")
            }
            val name = result.fullName?.trim()?.ifBlank { null }?.take(PROFILE_NAME_MAX)
            if (name != null && user.displayName.isNullOrBlank()) {
                try {
                    user.setDisplayName(name)
                } catch (e: Exception) {
                    log(LogLevel.WARN, LOG_TAG, "Could not update display name in Firebase Auth", e)
                }
            }
            val member = loadOrCreateProfile(user, fallbackName = name) ?: return endDeletedAccount(user)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists with a different sign-in method. Sign in with your email and password instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error(failed)
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Apple sign-in failed", e)
            AuthResult.Error(failed)
        }
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address"))
        }
        return try {
            auth.sendPasswordResetEmail(cleanEmail)
            Result.success(Unit)
        } catch (e: FirebaseAuthInvalidUserException) {
            // Never reveal whether an account exists for this email.
            Result.success(Unit)
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Password reset failed", e)
            Result.failure(Exception("Couldn't send the reset email. Please try again.", e))
        }
    }

    override suspend fun resendVerificationEmail(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            user.sendEmailVerification()
            Result.success(Unit)
        } catch (e: FirebaseTooManyRequestsException) {
            Result.failure(Exception("Too many requests. Please wait a moment and try again.", e))
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Resending verification email failed", e)
            Result.failure(Exception("Couldn't send the verification email. Please try again.", e))
        }
    }

    override suspend fun refreshEmailVerification(): Result<Boolean> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            user.reload()
            val verified = user.isVerified()
            // The cached ID token still says email_verified=false; refresh it so security rules see the change.
            if (verified) user.getIdToken(true)
            val session = _sessionState.value
            if (session is SessionState.SignedIn && session.member.id == user.uid) {
                _sessionState.value = session.copy(isEmailVerified = verified)
            }
            Result.success(verified)
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Refreshing email verification failed", e)
            Result.failure(e)
        }
    }

    override fun signOut() {
        // Cancel any in-flight profile load so a stale SignedIn can't land after this.
        profileJob?.cancel()
        try {
            // GitLive's signOut is a suspend fun that never suspends (Android's and iOS's signOut are synchronous).
            runBlocking { auth.signOut() }
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Error signing out", e)
        }
        _currentUser.value = null
        _sessionState.value = SessionState.SignedOut
    }

    // ---- M9: account & privacy ----

    /** Writes one field of users/{uid} and mirrors it into [currentUser] / [sessionState] on success. */
    private suspend fun updateOwnField(field: String, value: String, apply: (Member) -> Member): Result<Member> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            firestore.collection(UserDto.COLLECTION).document(uid).update(mapOf(field to value))
            val me = apply(_currentUser.value ?: return Result.failure(IllegalStateException("No user logged in")))
            _currentUser.value = me
            val session = _sessionState.value
            if (session is SessionState.SignedIn && session.member.id == uid) _sessionState.value = session.copy(member = me)
            Result.success(me)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Updating $field failed", e)
            Result.failure(Exception("Couldn't save your change. Please try again.", e))
        }
    }

    override suspend fun updateProfile(name: String): Result<Member> {
        val clean = cleanProfileName(name) ?: return Result.failure(IllegalArgumentException("Enter a name of 1 to $PROFILE_NAME_MAX characters"))
        return updateOwnField(UserDto.NAME_FIELD, clean) { it.copy(name = clean) }.also {
            if (it.isSuccess) runCatching {
                auth.currentUser?.setDisplayName(clean)
            }
        }
    }

    override suspend fun updateDefaultCurrency(code: String): Result<Unit> {
        if (!Currencies.isSupported(code)) return Result.failure(IllegalArgumentException("Unsupported currency"))
        return updateOwnField(UserDto.DEFAULT_CURRENCY, code) { it.copy(defaultCurrency = code) }.map { }
    }

    override fun securityInfo(): SecurityInfo {
        val user = auth.currentUser
        val ids = user?.providerData?.map { it.providerId }.orEmpty()
        return SecurityInfo(
            usesPassword = PASSWORD_PROVIDER in ids,
            usesGoogle = GOOGLE_PROVIDER in ids,
            usesApple = APPLE_PROVIDER in ids,
            lastSignInAt = user?.lastSignInMillis?.takeIf { it > 0 },
        )
    }

    /** Reusable re-auth for sensitive actions (password change today; email change / deletion later). */
    override suspend fun reauthenticate(currentPassword: String): PasswordChangeResult {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email.isNullOrBlank() || !securityInfo().usesPassword) {
            return PasswordChangeResult.Failure(PasswordChangeError.NOT_PASSWORD_ACCOUNT)
        }
        if (currentPassword.isEmpty()) return PasswordChangeResult.Failure(PasswordChangeError.WRONG_PASSWORD)
        return try {
            user.reauthenticate(EmailAuthProvider.credential(email, currentPassword))
            PasswordChangeResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PasswordChangeResult.Failure(passwordChangeError(e))
        }
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String): PasswordChangeResult {
        if (newPassword.length < MIN_PASSWORD_LENGTH) return PasswordChangeResult.Failure(PasswordChangeError.WEAK_PASSWORD)
        val reauth = reauthenticate(currentPassword)
        if (reauth !is PasswordChangeResult.Success) return reauth
        return try {
            auth.currentUser!!.updatePassword(newPassword)
            PasswordChangeResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PasswordChangeResult.Failure(passwordChangeError(e))
        }
    }

    // ---- Account deletion (orchestrated by the facade; docs/PLAN.md M9) ----

    /** Null once [proof] re-authenticated the signed-in user (Firebase then allows delete()); else the result to return. */
    suspend fun reauthenticateForDeletion(proof: Reauthentication): AccountDeletionResult? {
        val user = auth.currentUser ?: return AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
        val credential = when (proof) {
            is Reauthentication.Password -> {
                val email = user.email
                if (email.isNullOrBlank() || proof.password.isEmpty()) return AccountDeletionResult.NeedsReauth
                EmailAuthProvider.credential(email, proof.password)
            }
            is Reauthentication.Google -> GoogleAuthProvider.credential(proof.idToken, proof.accessToken)
            // reauthenticateWithApple proved it for this user (and kept the revocation token); otherwise nothing did.
            Reauthentication.Apple ->
                return if (appleReauthUid == user.uid) null.also { appleReauthUid = null } else AccountDeletionResult.NeedsReauth
        }
        appleRevocationToken = null
        appleReauthUid = null
        return reauthFailure { user.reauthenticate(credential); null }
    }

    /** Apple's re-authentication before [reauthenticateForDeletion] with [Reauthentication.Apple]; null once proven. */
    override suspend fun reauthenticateWithApple(apple: AppleSignInProvider): AccountDeletionResult? {
        val user = auth.currentUser ?: return AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
        appleRevocationToken = null
        appleReauthUid = null
        return reauthFailure {
            when (val outcome = apple.reauthenticate(user)) {
                is AppleSignInResult.Success -> null.also { appleRevocationToken = outcome.revocationToken; appleReauthUid = user.uid }
                AppleSignInResult.Cancelled -> AccountDeletionResult.NeedsReauth
                AppleSignInResult.NotConfigured, is AppleSignInResult.Error ->
                    AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
            }
        }
    }

    /** [reauthenticate]'s result, or what its Firebase failure means for the deletion. */
    private suspend fun reauthFailure(reauthenticate: suspend () -> AccountDeletionResult?): AccountDeletionResult? =
        try {
            reauthenticate()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            AccountDeletionResult.NeedsReauth // a different account than the signed-in one
        } catch (e: Exception) {
            when (val error = passwordChangeError(e)) {
                PasswordChangeError.WRONG_PASSWORD -> AccountDeletionResult.NeedsReauth
                else -> AccountDeletionResult.Failed(error, dataRemoved = false)
            }
        }

    /**
     * The signed-in [user]'s profile is a tombstone: the app stopped after the deletion batch. Finishes the deletion
     * (delete() works when the sign-in is recent, as after signing in again; otherwise the next sign-in finishes it)
     * and never leaves that session signed in. Returns what a sign-in attempt shows.
     */
    private suspend fun endDeletedAccount(user: FirebaseUser): AuthResult {
        withContext(NonCancellable) {
            runCatching { onDeletedAccount(user.uid) }
            runCatching { user.delete() }.onFailure { log(LogLevel.WARN, LOG_TAG, "Deleting a tombstoned sign-in failed; the next sign-in retries", it) }
            signOut()
        }
        return AuthResult.Error(DELETED_ACCOUNT_MESSAGE)
    }

    /** Last step: deletes the Firebase Auth user and ends the session. The profile tombstone is already written. */
    suspend fun deleteSignIn(): AccountDeletionResult {
        val user = auth.currentUser ?: return AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = true)
        // Apple: revoke the app's Apple tokens first (it needs the signed-in user). A failure doesn't stop the deletion;
        // the user can still remove OweOrbit under Apple ID > Sign in with Apple.
        appleRevocationToken?.let { token ->
            try {
                auth.revokeAppleToken(token)
                appleRevocationToken = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log(LogLevel.WARN, LOG_TAG, "Revoking the Sign in with Apple token failed", e)
            }
        }
        return try {
            user.delete()
            signOut()
            AccountDeletionResult.Done
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log(LogLevel.ERROR, LOG_TAG, "Deleting the sign-in failed", e)
            AccountDeletionResult.Failed(passwordChangeError(e), dataRemoved = true)
        }
    }

    private fun <T> offline(cause: Exception): Result<T> = Result.failure(Exception(OFFLINE_MESSAGE, cause))

    /**
     * Sets only the display name. GitLive's updateProfile also sets the photo (null clears it), so the current photo goes
     * back unchanged, as the Android UserProfileChangeRequest with only a display name left it.
     */
    private suspend fun FirebaseUser.setDisplayName(name: String) = updateProfile(displayName = name, photoUrl = photoURL)
}
