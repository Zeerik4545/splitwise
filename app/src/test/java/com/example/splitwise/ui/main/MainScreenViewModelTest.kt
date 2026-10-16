package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.flow.filter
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
        val state = viewModel.uiState.filter { it.friends.isNotEmpty() }.first()

        assertNotNull(state.currentUser)
        assertEquals("user_me", state.currentUser?.id)
        assertTrue(state.friends.isNotEmpty())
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

    @Test
    fun viewModel_selectFriend_updatesSelectedFriendId() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)

        viewModel.selectFriend("user_sarah")
        assertEquals("user_sarah", viewModel.selectedFriendId.value)

        viewModel.selectFriend(null)
        assertEquals(null, viewModel.selectedFriendId.value)
    }
}
