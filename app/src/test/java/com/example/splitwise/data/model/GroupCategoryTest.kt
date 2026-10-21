package com.example.splitwise.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupCategoryTest {

    @Test
    fun of_foldsPresets_keepsCustomNames_rejectsBlankAndTooLong() {
        assertEquals(GroupCategory.TRIP, GroupCategory.of(" trip "))
        assertEquals(GroupCategory.HOME, GroupCategory.of("apartment / home"))
        assertEquals(GroupCategory.COUPLE, GroupCategory.of("COUPLE"))

        val office = GroupCategory.of("  Office   lunch ")!!
        assertEquals("Office lunch", office.value)
        assertEquals("Office lunch", office.displayName)
        assertFalse(office.isPreset)
        assertTrue(GroupCategory.TRIP.isPreset)

        assertNull(GroupCategory.of("   "))
        assertEquals(GroupCategory.MAX_LENGTH, GroupCategory.of("x".repeat(GroupCategory.MAX_LENGTH))?.value?.length)
        assertNull(GroupCategory.of("x".repeat(GroupCategory.MAX_LENGTH + 1)))
    }
}
