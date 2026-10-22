package com.example.splitwise.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phone lookup: what counts as a number, E.164 normalisation, the userLookup key, and the fake repository. */
class PeopleLookupTest {

    @Test
    fun lookupKey_isLowercaseHexSha256OfE164_likeTheRules() {
        // printf '%s' '+923001234567' | shasum -a 256; the rules lower() hashing.sha256(phone).toHexString().
        assertEquals("p_e422fcdcdca08ddd52cb07d33fae3617e5dc5f0ea6bcbfac1506754d045678fc", PhoneNumbers.lookupKey("+923001234567"))
    }

    @Test
    fun looksLikePhone_needsSevenDigitsAndOnlyPhoneCharacters() {
        assertTrue(PhoneNumbers.looksLikePhone("+92 (300) 123-4567"))
        assertTrue(PhoneNumbers.looksLikePhone(" 0300 1234567 "))
        assertFalse(PhoneNumbers.looksLikePhone("0300 12")) // still typing
        assertTrue(PhoneNumbers.looksLikePhone("0300 12", minDigits = 1)) // a form field: a number, just too short
        assertFalse(PhoneNumbers.looksLikePhone("sara@test.dev"))
        assertFalse(PhoneNumbers.looksLikePhone("Flat 12345678"))
        assertFalse(PhoneNumbers.looksLikePhone(""))
    }

    @Test
    fun toE164_keepsInternationalNumbers_andAsksTheCountryForNationalOnes() {
        val never = { _: String, _: String -> error("international numbers aren't reformatted") }
        assertEquals("+923001234567", PhoneNumbers.toE164("+92 (300) 123-4567", "PK", never))

        var asked: Pair<String, String>? = null
        val pk = { number: String, country: String -> asked = number to country; "+92" + number.drop(1) }
        assertEquals("+923001234567", PhoneNumbers.toE164("0300 1234567", "pk", pk))
        assertEquals("03001234567" to "PK", asked)

        assertNull("no country to read it with", PhoneNumbers.toE164("0300 1234567", "", pk))
        assertNull("the country says it can't exist", PhoneNumbers.toE164("0300 1234567", "PK") { _, _ -> null })
        assertNull("too short", PhoneNumbers.toE164("+12345", "PK", never))
        assertNull("too long", PhoneNumbers.toE164("+1234567890123456", "PK", never))
        assertNull("no digits", PhoneNumbers.toE164("n/a", "PK", never))
    }

    @Test
    fun maskEmail_showsFirstLetterAndDomain() {
        assertEquals("s•••@test.dev", maskEmail("sara.malik@test.dev"))
        assertEquals("•••", maskEmail("not-an-email"))
    }

    @Test
    fun fake_phoneIsFoundOnlyByItsOwner_oneAccountPerNumber() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertEquals("Sara Malik", repo.findUserByPhone("+92 300 1234567").getOrThrow()?.name)
        assertNull(repo.findUserByPhone("+447700900123").getOrThrow())

        assertTrue(repo.updatePhone("+923001234567").exceptionOrNull() is PhoneTakenException)
        assertNull(repo.loadPhone().getOrThrow())

        assertEquals("+447700900123", repo.updatePhone("+44 7700 900123").getOrThrow())
        assertEquals("user_me", repo.findUserByPhone("+447700900123").getOrThrow()?.id)
        // Changing the number frees the old one; clearing it frees the new one.
        assertEquals("+447700900124", repo.updatePhone("+447700900124").getOrThrow())
        assertNull(repo.findUserByPhone("+447700900123").getOrThrow())
        assertNull(repo.updatePhone(" ").getOrThrow())
        assertNull(repo.findUserByPhone("+447700900124").getOrThrow())
        assertNull(repo.loadPhone().getOrThrow())

        repo.setOnlineForTest(false)
        assertTrue(repo.findUserByPhone("+923001234567").isFailure)
    }
}
