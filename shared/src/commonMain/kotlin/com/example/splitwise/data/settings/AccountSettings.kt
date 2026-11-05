package com.example.splitwise.data.settings

import com.example.splitwise.data.model.Member
import com.example.splitwise.data.sync.InMemoryStore
import com.example.splitwise.data.sync.KeyValueStore
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// ---- M9: account & privacy: pure rules and local preferences ----

const val PROFILE_NAME_MAX = 100
const val MIN_PASSWORD_LENGTH = 6

/** The display name to store (trimmed, 1..100 chars), or null when [raw] isn't acceptable. Mirrors the rules. */
fun cleanProfileName(raw: String): String? = raw.trim().takeIf { it.length in 1..PROFILE_NAME_MAX }

/** The user's default currency; a missing or unsupported stored code falls back to [Currencies.default]. */
val Member.preferredCurrency: CurrencyCode
    get() = defaultCurrency?.let(Currencies::fromCode) ?: Currencies.default

enum class PasswordChangeError { WRONG_PASSWORD, WEAK_PASSWORD, TOO_MANY_REQUESTS, OFFLINE, NOT_PASSWORD_ACCOUNT, OTHER }

sealed interface PasswordChangeResult {
    object Success : PasswordChangeResult
    data class Failure(val error: PasswordChangeError) : PasswordChangeResult
}

/** What the signed-in session knows about itself. Firebase client SDKs can't list other devices' sessions. */
data class SecurityInfo(val usesPassword: Boolean, val usesGoogle: Boolean, val lastSignInAt: Long?, val usesApple: Boolean = false)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromStored(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }

    /** Whether to render dark given whether the device is currently dark. */
    fun useDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/**
 * Device-local preferences. Never synced and never leave the device. [store] is the "settings" prefs file on
 * Android (SharedPreferencesStore); the default keeps them in memory (tests, previews).
 */
class AppPreferences(private val store: KeyValueStore = InMemoryStore()) {
    private val _themeMode = MutableStateFlow(ThemeMode.fromStored(store.get(KEY_THEME)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        store.put(KEY_THEME, mode.name)
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
    }
}
