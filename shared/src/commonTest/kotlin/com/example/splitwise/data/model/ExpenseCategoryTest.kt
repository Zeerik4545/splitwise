package com.example.splitwise.data.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class ExpenseCategoryTest {

    @Test
    fun of_foldsPresets_keepsCustomNames_rejectsBlankAndTooLong() {
        assertEquals(ExpenseCategory.GROCERIES, ExpenseCategory.of(" groceries "))
        assertEquals(ExpenseCategory.FOOD_AND_DRINKS, ExpenseCategory.of("food & DRINKS"))
        assertEquals(ExpenseCategory.RENT_AND_UTILITIES, ExpenseCategory.of("rent_and_utilities"))
        assertEquals(ExpenseCategory.OTHER, ExpenseCategory.of("general"))
        assertEquals(ExpenseCategory.OTHER, ExpenseCategory.of("Other"))

        val chai = ExpenseCategory.of("  Office   chai ")!!
        assertEquals("Office chai", chai.value)
        assertEquals("Office chai", chai.displayName)
        assertFalse(chai.isPreset)
        assertTrue(ExpenseCategory.OTHER.isPreset)
        assertEquals("General", ExpenseCategory.OTHER.displayName)

        assertNull(ExpenseCategory.of("   "))
        assertEquals(ExpenseCategory.MAX_LENGTH, ExpenseCategory.of("x".repeat(ExpenseCategory.MAX_LENGTH))?.value?.length)
        assertNull(ExpenseCategory.of("x".repeat(ExpenseCategory.MAX_LENGTH + 1)))
    }
}
