package com.example

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MandMsUiFlowTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `main screen shows core elements and navigates to settings and affirmations`() {
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Minalog").assertIsDisplayed()
    composeRule.onNodeWithTag("welcoming_heading").assertIsDisplayed()
    composeRule.onNodeWithTag("collapsible_affirmation_header").assertIsDisplayed()
    composeRule.onNodeWithTag("new_note_fab").assertIsDisplayed()
    composeRule.onNodeWithTag("main_settings_button").assertIsDisplayed()

    // Open Settings, enter Themes & Appearance, verify themes switch cleanly, and return
    composeRule.onNodeWithTag("main_settings_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_themes"))
    composeRule.onNodeWithTag("settings_category_themes").performClick()
    composeRule.waitForIdle()
    listOf(
      "theme_option_light",
      "theme_option_paper_white",
      "theme_option_dark",
      "theme_option_black",
      "theme_option_follow_system",
      "theme_option_transparent",
      "theme_option_light",
    ).forEach { tag ->
      composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
      composeRule.onNodeWithTag(tag).assertIsDisplayed().performClick()
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()

    // Open Affirmations via header overflow menu and return
    composeRule.onNodeWithTag("affirmation_header_more_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("open_affirmations_menu_item").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("new_affirmation_fab").assertIsDisplayed()
    composeRule.onNodeWithTag("affirmations_back_button").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `creating a note auto-saves and persists when returning home`() {
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("new_note_fab").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fab_menu_notes").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("editor_title_input").performTextInput("Evening Reflection")
    composeRule.onNodeWithTag("editor_content_input").performTextInput("Calm and grateful tonight.")
    composeRule.onNodeWithTag("editor_favourite_button").performClick()
    composeRule.onNodeWithTag("editor_share_button").assertIsDisplayed()
    composeRule.onNodeWithTag("editor_more_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("editor_delete_menu_item").assertIsDisplayed()
    @OptIn(ExperimentalTestApi::class)
    composeRule.onNodeWithTag("editor_more_menu").performKeyInput { pressKey(Key.Escape) }
    composeRule.waitForIdle()

    composeRule.waitUntil(timeoutMillis = 3_000) {
      composeRule.onAllNodesWithText("Saved").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("editor_back_button").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("home_grid_content")
      .performScrollToNode(androidx.compose.ui.test.hasText("Evening Reflection"))
    composeRule.onNodeWithText("Evening Reflection").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w840dp-h600dp")
  fun `main screen renders responsively on tablet width`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Minalog").assertIsDisplayed()
    composeRule.onNodeWithTag("collapsible_affirmation_header").assertIsDisplayed()
    composeRule.onNodeWithTag("new_note_fab").assertIsDisplayed()
  }
}
