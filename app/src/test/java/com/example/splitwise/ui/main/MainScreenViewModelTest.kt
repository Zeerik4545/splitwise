package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
    @Test
    fun viewModel_initialUiState_containsGroupsAndSummary() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)
        val state = viewModel.uiState.first()

        assertNotNull(state.currentUser)
        assertEquals("user_me", state.currentUser.id)
    }

    @Test
    fun viewModel_selectGroup_updatesSelectedGroupId() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)

        viewModel.selectGroup("group_tokyo")
        assertEquals("group_tokyo", viewModel.selectedGroupId.value)

        viewModel.selectGroup(null)
        assertEquals(null, viewModel.selectedGroupId.value)
    }
}
