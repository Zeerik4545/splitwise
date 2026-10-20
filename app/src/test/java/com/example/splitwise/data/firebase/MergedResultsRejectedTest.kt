package com.example.splitwise.data.firebase

import org.junit.Assert.assertEquals
import org.junit.Test

/** M7: items filtered out by `keep` (soft-deleted expenses) are exposed, deduplicated and ordered, not dropped. */
class MergedResultsRejectedTest {
    @Test
    fun rejected_holdsWhatKeepDropped_mergedAcrossListeners() {
        val results = MergedResults<Pair<String, Boolean>>({ it.first }, compareBy { it.first }, keep = { !it.second })
        results.put("mine", listOf("a" to false, "b" to true))
        results.put("group", listOf("b" to true, "c" to true))

        assertEquals(listOf("a" to false), results.items.value)
        assertEquals(listOf("b" to true, "c" to true), results.rejected.value)

        results.remove("group")
        assertEquals(listOf("b" to true), results.rejected.value)
    }
}
