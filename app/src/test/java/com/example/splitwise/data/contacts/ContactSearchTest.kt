package com.example.splitwise.data.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactSearchTest {
    private val jose = DeviceContact("e:1:jose@example.com", "José Müller", "jose@example.com", null)
    private val sara = DeviceContact("e:2:sara.k@work.pk", "Sara Khan", "sara.k@work.pk", null)
    private val ali = DeviceContact("p:3", "Ali Raza", null, "+923001234567")
    private val local = DeviceContact("p:4", "Plumber", null, "03215550000")
    private val all = listOf(jose, sara, ali, local)

    private fun keys(query: String) = filterContacts(all, query).map { it.key }

    @Test
    fun blankQueryKeepsEveryone() {
        assertEquals(all, filterContacts(all, "  "))
    }

    @Test
    fun nameMatchIgnoresCaseAndAccents() {
        assertEquals(listOf(jose.key), keys("jose"))
        assertEquals(listOf(jose.key), keys("MULLER"))
        assertEquals(listOf(jose.key), keys("Müll"))
    }

    @Test
    fun everyWordMustMatchInAnyOrder() {
        assertEquals(listOf(sara.key), keys("khan sara"))
        assertEquals(emptyList<String>(), keys("sara raza"))
    }

    @Test
    fun matchesEmail() {
        assertEquals(listOf(sara.key), keys("work.pk"))
    }

    @Test
    fun nationalNumberFindsInternationalOne() {
        assertEquals(listOf(ali.key), keys("0300 12"))
        assertEquals(listOf(ali.key), keys("+92 300-123"))
        assertEquals(listOf(local.key), keys("0321 555"))
    }

    @Test
    fun digitsInsideTextAreNotAPhoneSearch() {
        assertEquals(emptyList<String>(), keys("room 300"))
    }

    @Test
    fun dialableKeepsDigitsAndLeadingPlus() {
        assertEquals("+923001234567", dialable(" +92 (300) 123-4567"))
        assertEquals("03001234567", dialable("0300 1234567"))
        assertNull(dialable("n/a"))
    }
}
