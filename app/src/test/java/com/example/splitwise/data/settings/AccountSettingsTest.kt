package com.example.splitwise.data.settings

import android.content.SharedPreferences
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.sync.SharedPreferencesStore
import com.example.splitwise.domain.money.Currencies
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AccountSettingsTest {

    @Test
    fun profileName_isTrimmedAndBoundedTo1To100() {
        assertEquals("Ada", cleanProfileName("  Ada  "))
        assertEquals("a".repeat(100), cleanProfileName("a".repeat(100)))
        assertNull(cleanProfileName("   "))
        assertNull(cleanProfileName(""))
        assertNull(cleanProfileName("a".repeat(101)))
    }

    @Test
    fun defaultCurrency_missingOrUnsupportedFallsBackToDefault() {
        assertEquals(Currencies.default, Member(id = "u", name = "U").preferredCurrency)
        assertEquals(Currencies.default, Member(id = "u", name = "U", defaultCurrency = "XXX").preferredCurrency)
        assertEquals(Currencies.EUR, Member(id = "u", name = "U", defaultCurrency = "EUR").preferredCurrency)
    }

    @Test
    fun themeMode_persistsAndRestores_unknownValueIsSystem() {
        val store = mutableMapOf<String, String>()
        val prefs = fakePrefs(store)
        val first = AppPreferences(SharedPreferencesStore(prefs))
        assertEquals(ThemeMode.SYSTEM, first.themeMode.value)
        first.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, first.themeMode.value)

        assertEquals(ThemeMode.DARK, AppPreferences(SharedPreferencesStore(prefs)).themeMode.value)
        store["theme_mode"] = "NEON"
        assertEquals(ThemeMode.SYSTEM, AppPreferences(SharedPreferencesStore(prefs)).themeMode.value)
    }

    @Test
    fun themeMode_useDark() {
        assertTrue(ThemeMode.SYSTEM.useDark(true))
        assertFalse(ThemeMode.SYSTEM.useDark(false))
        assertFalse(ThemeMode.LIGHT.useDark(true))
        assertTrue(ThemeMode.DARK.useDark(false))
    }

    @Test
    fun fakeRepository_profileCurrencyAndPassword() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()

        assertEquals("New Name", repo.updateProfile(" New Name ").getOrThrow().name)
        assertEquals("New Name", repo.currentUser.value?.name)
        assertTrue(repo.updateProfile(" ").isFailure)

        repo.updateDefaultCurrency("GBP").getOrThrow()
        assertEquals(Currencies.GBP, repo.currentUser.value?.preferredCurrency)
        assertTrue(repo.updateDefaultCurrency("XXX").isFailure)

        val initial = DefaultSplitwiseRepository.INITIAL_PASSWORD
        assertEquals(PasswordChangeResult.Failure(PasswordChangeError.WRONG_PASSWORD), repo.changePassword("nope", "newpass1"))
        assertEquals(PasswordChangeResult.Failure(PasswordChangeError.WEAK_PASSWORD), repo.changePassword(initial, "123"))
        assertEquals(PasswordChangeResult.Success, repo.changePassword(initial, "newpass1"))
        assertEquals(PasswordChangeResult.Failure(PasswordChangeError.WRONG_PASSWORD), repo.reauthenticate(initial))
        assertEquals(PasswordChangeResult.Success, repo.reauthenticate("newpass1"))
        assertTrue(repo.securityInfo().usesPassword)
    }

    @Test
    fun fakeRepository_googleOnlyAccountHasNoPassword() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()
        repo.setGoogleOnlyForTest(true)
        assertFalse(repo.securityInfo().usesPassword)
        assertTrue(repo.securityInfo().usesGoogle)
        assertEquals(
            PasswordChangeResult.Failure(PasswordChangeError.NOT_PASSWORD_ACCOUNT),
            repo.changePassword(DefaultSplitwiseRepository.INITIAL_PASSWORD, "newpass1"),
        )
    }

    /** Just enough SharedPreferences for string get/put, backed by [store]. */
    private fun fakePrefs(store: MutableMap<String, String>): SharedPreferences {
        val cl = SharedPreferences::class.java.classLoader
        val editor = Proxy.newProxyInstance(cl, arrayOf(SharedPreferences.Editor::class.java)) { proxy, m, a ->
            if (m.name == "putString") store[a[0] as String] = a[1] as String
            if (m.name == "putString") proxy else null
        }
        return Proxy.newProxyInstance(cl, arrayOf(SharedPreferences::class.java)) { _, m, a ->
            when (m.name) {
                "getString" -> store[a[0] as String] ?: a[1]
                "edit" -> editor
                else -> null
            }
        } as SharedPreferences
    }
}
