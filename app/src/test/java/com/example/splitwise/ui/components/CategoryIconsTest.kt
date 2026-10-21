package com.example.splitwise.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Work
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryIconsTest {

    @Test
    fun earliestNamingWordWins_elseGenericIcon() {
        assertEquals(Icons.Outlined.LocalCafe, iconForCustomCategory("Chai with team"))
        assertEquals(Icons.Outlined.Work, iconForCustomCategory("Office lunch"))
        assertEquals(Icons.Outlined.Category, iconForCustomCategory("Misc stuff"))
    }
}
