package com.example.splitwise.data.model

import com.example.splitwise.data.sync.ExpenseDraft
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test
    fun serializesAsPlainString_oldEnumJsonStillDecodes() {
        // An offline-queue draft saved when ExpenseCategory was an enum: the category is its name.
        val old = """{"groupId":"g1","title":"Milk","totalMinor":500,"currency":"USD","paidById":"u1","splits":{"u1":500},""" +
            """"category":"GROCERIES","timestamp":1,"notes":"","splitMethod":"EQUAL","splitInputs":{}}"""
        val draft = Json.decodeFromString(ExpenseDraft.serializer(), old)
        assertEquals(ExpenseCategory.GROCERIES, draft.category)
        assertEquals(old, Json.encodeToString(ExpenseDraft.serializer(), draft))

        val custom = Json.decodeFromString(ExpenseCategory.serializer(), "\"Office chai\"")
        assertEquals(ExpenseCategory.of("Office chai"), custom)
        assertEquals("\"Office chai\"", Json.encodeToString(ExpenseCategory.serializer(), custom))
    }
}
