package com.example.splitwise.domain.email

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailCheckTest {

    private fun assertIssue(expected: EmailIssue?, vararg emails: String) =
        emails.forEach { assertEquals(it, expected, checkEmail(it)) }

    @Test
    fun realLookingAddresses_pass() {
        assertIssue(
            null,
            "ayesha.khan@gmail.com", "m.hamza@company.pk", "abc.khan@gmail.com", "test.engineer@company.com",
            "ali123@hotmail.com", "sara@mail.com", "omar@ymail.com", "zain@yahoo.co.uk", "hina@yahoo.ca",
            "bilal@hotmail.fr", "dev@gmx.de", "ops@aon.com", "x@company.com", "03001234567@company.pk",
            "nadia@proton.me", "fatima@outlook.com", "hassan@line.com", "ahmed@cloud.com",
        )
    }

    @Test
    fun typo_suggestsTheProvider() {
        listOf(
            "ali@gmial.com" to "ali@gmail.com",
            "ali@gamil.com" to "ali@gmail.com",
            "ali@gmail.co" to "ali@gmail.com",
            "ali@gmail.con" to "ali@gmail.com",
            "ali@gmail.cm" to "ali@gmail.com",
            "ali@gmail.ocm" to "ali@gmail.com",
            "sara@yaho.com" to "sara@yahoo.com",
            "sara@hotmial.com" to "sara@hotmail.com",
            "sara@hotmal.co" to "sara@hotmail.com",
            "sara@outlok.com" to "sara@outlook.com",
            "sara@iclod.com" to "sara@icloud.com",
            "sara@live.co" to "sara@live.com",
        ).forEach { (typed, fixed) -> assertEquals(typed, EmailIssue.Typo(fixed), checkEmail(typed)) }
    }

    @Test
    fun testAddresses() {
        assertIssue(
            EmailIssue.TestAddress,
            "ali@example.com", "ali@example.org", "ali@test.com", "ali@domain.com", "ali@email.com",
            "ali@site.test", "ali@foo.example", "ali@x.invalid", "ali@app.localhost",
            "test@gmail.com", "test123@gmail.com", "demo@company.pk", "fake@outlook.com", "asdf@gmail.com",
            "qwerty@gmail.com", "abc@gmail.com", "user1@gmail.com", "noreply@company.com",
            "hh@hh.com", "abc@abc.com", "aaa@gmail.com", "zz@company.com", "123@gmail.com", "12345@gmail.com",
        )
    }

    @Test
    fun disposableDomains_andTheirSubdomains() {
        assertIssue(EmailIssue.Disposable, "x@mailinator.com", "ali@yopmail.com", "ali@temp-mail.org", "ali@eu.mailinator.com")
    }
}
