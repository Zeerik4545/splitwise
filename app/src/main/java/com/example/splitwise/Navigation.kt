package com.example.splitwise

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.main.MainScreen

@Composable
fun MainNavigation(
  repository: SplitwiseRepository,
  googleIdTokenProvider: GoogleIdTokenProvider,
) {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          val screenViewModel = viewModel<SplitwiseViewModel> {
            SplitwiseViewModel(repository)
          }
          MainScreen(
            viewModel = screenViewModel,
            modifier = Modifier.fillMaxSize(),
          )
        }
      },
  )
}
