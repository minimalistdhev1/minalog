package com.example

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.repository.NoteFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuickCreateNoteTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `quick create note button sits beside settings opens blank focused note saves text and discards empty backout`() {
    val container = (composeRule.activity.application as MandMsApplication).container
    var createdNoteId: Long? = null

    try {
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("quick_create_note_button").fetchSemanticsNodes().isNotEmpty()
      }

      val quickBtn =
        composeRule
          .onNodeWithTag("quick_create_note_button")
          .assertIsDisplayed()
          .assertContentDescriptionEquals("Create note")
      val settingsBtn =
        composeRule.onNodeWithTag("main_settings_button").assertIsDisplayed()

      val quickBounds = quickBtn.getUnclippedBoundsInRoot()
      val settingsBounds = settingsBtn.getUnclippedBoundsInRoot()
      assertTrue(
        "Quick-create-note icon must sit beside (left of) Settings icon",
        quickBounds.left < settingsBounds.left && quickBounds.right <= settingsBounds.left,
      )

      val countBefore = runBlocking { container.noteRepository.observeNotes(NoteFilter.ALL, "").first().size }

      // 1. Tap quick-create-note and immediately press Back without typing -> no empty note saved
      quickBtn.performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_content_input").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_content_input").assertIsFocused()
      composeRule.onNodeWithTag("editor_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("quick_create_note_button").fetchSemanticsNodes().isNotEmpty()
      }
      assertEquals(
        countBefore,
        runBlocking { container.noteRepository.observeNotes(NoteFilter.ALL, "").first().size },
      )

      // 2. Tap quick-create-note again, type immediately without tapping editor -> note persists
      composeRule.onNodeWithTag("quick_create_note_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_content_input").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_content_input").assertIsFocused()
      composeRule.onNodeWithTag("editor_content_input").performTextInput("Instant toolbar note")
      composeRule.onNodeWithTag("editor_back_button").performClick()

      composeRule.waitUntil(5_000) {
        runBlocking {
          container.noteRepository.observeNotes(NoteFilter.ALL, "").first().any { it.content == "Instant toolbar note" }
        }
      }
      val savedNote =
        runBlocking {
          container.noteRepository.observeNotes(NoteFilter.ALL, "").first().first { it.content == "Instant toolbar note" }
        }
      createdNoteId = savedNote.id
      assertEquals("Instant toolbar note", savedNote.content)
    } finally {
      createdNoteId?.let { id -> runBlocking { container.noteRepository.deleteNote(id) } }
    }
  }
}
