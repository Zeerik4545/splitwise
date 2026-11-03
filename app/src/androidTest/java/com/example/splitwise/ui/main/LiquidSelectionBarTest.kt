package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The liquid selection's drag, on [GlassSegmentedRow] (the tab bar runs the same bar). Slot centres: 1/6, 3/6, 5/6. */
class LiquidSelectionBarTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private var selected by mutableIntStateOf(0)

  private fun drag(from: Float, to: Float) {
    composeTestRule.setContent {
      GlassSegmentedRow(listOf("A", "B", "C"), selected, { selected = it }, Modifier.testTag("bar"))
    }
    composeTestRule.onNodeWithTag("bar").performTouchInput {
      swipe(Offset(width * from, centerY), Offset(width * to, centerY), durationMillis = 400)
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun dragFromTheCapsule_carriesIt() {
    drag(from = 1f / 6, to = 5f / 6)
    assertEquals(2, selected)
  }

  @Test
  fun dragBegunOffTheCapsule_grabsItAndCarriesIt() {
    // Starts on B (A is selected) and ends on C: the capsule comes to the finger, then follows it.
    drag(from = 3f / 6, to = 5f / 6)
    assertEquals(2, selected)
  }

  @Test
  fun dragBegunOffTheCapsule_backTheOtherWay() {
    drag(from = 5f / 6, to = 3f / 6)
    assertEquals(1, selected)
  }
}
