package com.example.splitwise.data.firebase

import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.firestore.FieldValue
import android.util.Log
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.firebase.dto.UserDto
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.example.splitwise.data.settings.MIN_PASSWORD_LENGTH
import com.example.splitwise.data.settings.PROFILE_NAME_MAX
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.settings.RecentSignInRequiredException
import com.example.splitwise.data.settings.SecurityInfo
import com.example.splitwise.data.settings.cleanProfileName
import com.example.splitwise.domain.money.Currencies
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal const val OFFLINE_MESSAGE = "You're offline. Check your connection and try again."

/**
 * Firebase Auth session plus the signed-in user's profile (users/{uid}): sign-in/up/out, password
 * reset, email verification, and the [currentUser] / [sessionState] pair. Reacting to auth-state
 * changes (which also drives the ledger listeners) is wired by the facade through [restoreSession].
 */
internal class FirebaseIdentitySource(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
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
            if (auth.currentUser?.uid == user.uid) publishSignedIn(member, user)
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
        isEmailVerified || providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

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
     * FirebaseUser fields, so the session never gets stuck in Restoring.
     */
    private suspend fun loadOrCreateProfile(user: FirebaseUser, fallbackName: String?, create: Boolean = true): Member {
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
            val doc = ref.get().await()
            if (doc.exists()) {
                UserDto.mergeProfile(fallback, doc.data.orEmpty())
            } else {
                if (create) ref.set(UserDto.toMap(fallback, createdAt = System.currentTimeMillis())).await()
                fallback
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Unable to load or create profile for ${user.uid}", e)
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
            val authResult = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: return AuthResult.Error("Failed to create user account")

            try {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                user.updateProfile(profileUpdates).await()
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Could not update display name in Firebase Auth", e)
            }

            try {
                user.sendEmailVerification().await()
            } catch (e: Exception) {
                // Not fatal: the verify screen offers a resend.
                Log.w(LOG_TAG, "Could not send verification email", e)
            }

            val member = loadOrCreateProfile(user, fallbackName = cleanName)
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
            Log.e(LOG_TAG, "Signup failed", e)
            AuthResult.Error(e.localizedMessage ?: "Failed to create account. Please try again.")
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
            val authResult = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: return AuthResult.Error("Authentication failed")

            val member = loadOrCreateProfile(user, fallbackName = null)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("Incorrect email or password. Please try again.")
        } catch (e: FirebaseAuthInvalidUserException) {
            AuthResult.Error("No account found with this email. Please sign up.")
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Sign-in failed", e)
            AuthResult.Error(e.localizedMessage ?: "Failed to log in. Please check your credentials.")
        }
    }

    override suspend fun signInWithGoogle(idToken: String): AuthResult {
        val failed = "Google sign-in failed. Please try again."
        if (idToken.isBlank()) {
            return AuthResult.Error(failed)
        }

        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val user = auth.signInWithCredential(credential).await().user ?: return AuthResult.Error(failed)
            if (user.email.isNullOrBlank()) {
                signOut()
                return AuthResult.Error("This Google account has no email address. Please use a different account.")
            }

            // Same email as an existing email/password account → Firebase returns the same UID,
            // so this loads the existing profile instead of creating a duplicate.
            val member = loadOrCreateProfile(user, fallbackName = null)
            publishSignedIn(member, user)
            AuthResult.Success(member)
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists with a different sign-in method. Sign in with your email and password instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error(failed)
        } catch (e: FirebaseNetworkException) {
            AuthResult.Error(OFFLINE_MESSAGE)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Google sign-in failed", e)
            AuthResult.Error(failed)
        }
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address"))
        }
        return try {
            auth.sendPasswordResetEmail(cleanEmail).await()
            Result.success(Unit)
        } catch (e: FirebaseAuthInvalidUserException) {
            // Never reveal whether an account exists for this email.
            Result.success(Unit)
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Password reset failed", e)
            Result.failure(Exception("Couldn't send the reset email. Please try again.", e))
        }
    }

    override suspend fun resendVerificationEmail(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: FirebaseTooManyRequestsException) {
            Result.failure(Exception("Too many requests. Please wait a moment and try again.", e))
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Resending verification email failed", e)
            Result.failure(Exception("Couldn't send the verification email. Please try again.", e))
        }
    }

    override suspend fun refreshEmailVerification(): Result<Boolean> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            user.reload().await()
            val verified = user.isVerified()
            // The cached ID token still says email_verified=false; refresh it so security rules see the change.
            if (verified) user.getIdToken(true).await()
            val session = _sessionState.value
            if (session is SessionState.SignedIn && session.member.id == user.uid) {
                _sessionState.value = session.copy(isEmailVerified = verified)
            }
            Result.success(verified)
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Refreshing email verification failed", e)
            Result.failure(e)
        }
    }

    override fun signOut() {
        // Cancel any in-flight profile load so a stale SignedIn can't land after this.
        profileJob?.cancel()
        try {
            auth.signOut()
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Error signing out", e)
        }
        _currentUser.value = null
        _sessionState.value = SessionState.SignedOut
    }

    // ---- M9: account & privacy ----

    /** Writes one field of users/{uid} and mirrors it into [currentUser] / [sessionState] on success. */
    private suspend fun updateOwnField(field: String, value: String, apply: (Member) -> Member): Result<Member> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            firestore.collection(UserDto.COLLECTION).document(uid).update(field, value).await()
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
            Log.e(LOG_TAG, "Updating $field failed", e)
            Result.failure(Exception("Couldn't save your change. Please try again.", e))
        }
    }

    override suspend fun updateProfile(name: String): Result<Member> {
        val clean = cleanProfileName(name) ?: return Result.failure(IllegalArgumentException("Enter a name of 1 to $PROFILE_NAME_MAX characters"))
        return updateOwnField(UserDto.NAME_FIELD, clean) { it.copy(name = clean) }.also {
            if (it.isSuccess) runCatching {
                auth.currentUser?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(clean).build())?.await()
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
            usesPassword = EmailAuthProvider.PROVIDER_ID in ids,
            usesGoogle = GoogleAuthProvider.PROVIDER_ID in ids,
            lastSignInAt = user?.metadata?.lastSignInTimestamp?.takeIf { it > 0 },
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
            user.reauthenticate(EmailAuthProvider.getCredential(email, currentPassword)).await()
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
            auth.currentUser!!.updatePassword(newPassword).await()
            PasswordChangeResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PasswordChangeResult.Failure(passwordChangeError(e))
        }
    }

    /**
     * Firebase deletes only a user who signed in recently. A password account proves it with [password]; a Google-only
     * one must have signed in within [RECENT_SIGN_IN_MS] (checked up front, so nothing is erased and then refused).
     */
    fun requireRecentSignIn(): Result<Unit> {
        val last = securityInfo().lastSignInAt ?: 0L
        return if (System.currentTimeMillis() - last < RECENT_SIGN_IN_MS) Result.success(Unit)
        else Result.failure(RecentSignInRequiredException())
    }

    /**
     * Last step of account deletion: users/{uid} stays, marked [UserDto.DELETED], so the people this user shared
     * expenses with still see a name ("Sam (deleted)"); the email, friend list and currency are erased. Then the
     * Firebase user is deleted and the session ends.
     */
    suspend fun deleteAccount(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
        return try {
            firestore.collection(UserDto.COLLECTION).document(user.uid).update(
                mapOf(
                    UserDto.DELETED to true,
                    UserDto.EMAIL to "",
                    UserDto.FRIEND_IDS to emptyList<String>(),
                    UserDto.DEFAULT_CURRENCY to FieldValue.delete(),
                ),
            ).await()
            // ponytail: if this throws after the profile write, the account is marked deleted but still signs in;
            // deleting again finishes it (both steps are idempotent).
            user.delete().await()
            signOut()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(RecentSignInRequiredException())
        } catch (e: FirebaseNetworkException) {
            offline(e)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Deleting the account failed", e)
            Result.failure(e)
        }
    }

    private fun <T> offline(cause: Exception): Result<T> = Result.failure(Exception(OFFLINE_MESSAGE, cause))

    private companion object {
        /** Firebase's window is 5 minutes; a margin for the time the rest of the deletion takes. */
        const val RECENT_SIGN_IN_MS = 4 * 60_000L
    }
}
