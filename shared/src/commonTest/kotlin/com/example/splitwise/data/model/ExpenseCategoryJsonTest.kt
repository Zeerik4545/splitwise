package com.example.splitwise.data.model

import com.example.splitwise.data.sync.ExpenseDraft
import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.Test

/** The part of ExpenseCategoryTest that needs ExpenseDraft. */
class ExpenseCategoryJsonTest {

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
