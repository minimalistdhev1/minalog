package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.journal.EditorTextFieldState
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.NoteEditorUiState
import com.example.ui.viewmodel.SaveStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditorCursorStabilityTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun rapidSequentialTyping_keepsCursorAtInsertionPoint() {
    val state =
      EditorTextFieldState(
        initialText = "",
        initialDocumentKey = null,
        initialLoaded = true,
        initialUnlocked = true,
      )

    for ((index, ch) in "WHAT".withIndex()) {
      val nextText = state.latestValue.text + ch
      val nextSelection = TextRange(index + 1)
      val changed = state.applyLocalEdit(TextFieldValue(text = nextText, selection = nextSelection))
      assertTrue(changed)
      assertEquals(nextSelection, state.latestValue.selection)
      assertEquals(nextSelection, state.value.selection)
    }

    assertEquals("WHAT", state.value.text)
    assertEquals(TextRange(4), state.value.selection)
  }

  @Test
  fun newNoteAutosaveIdTransition_neverResetsTextCursorOrComposition() {
    val state =
      EditorTextFieldState(
        initialText = "",
        initialDocumentKey = null,
        initialLoaded = true,
        initialUnlocked = true,
      )

    state.applyLocalEdit(
      TextFieldValue(
        text = "WH",
        selection = TextRange(2),
        composition = TextRange(0, 2),
      )
    )

    // Simulate Room autosave assigning ID 42L while carrying the earlier "W" snapshot
    state.syncFromExternal(
      documentKey = 42L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "W",
      isFocused = false,
    )

    assertEquals("WH", state.value.text)
    assertEquals(TextRange(2), state.value.selection)
    assertEquals(TextRange(0, 2), state.value.composition)

    // Next keystroke must append after "WH", not jump between "W" and "H"
    state.applyLocalEdit(TextFieldValue(text = "WHA", selection = TextRange(3)))
    assertEquals("WHA", state.value.text)
    assertEquals(TextRange(3), state.value.selection)
  }

  @Test
  fun staleViewModelEchoWhileFocusFlickers_neverClampsSelectionBackwards() {
    val state =
      EditorTextFieldState(
        initialText = "W",
        initialDocumentKey = 7L,
        initialLoaded = true,
        initialUnlocked = true,
      )

    // User types "H" and "A" rapidly before ViewModel finishes emitting
    state.applyLocalEdit(TextFieldValue(text = "WH", selection = TextRange(2)))
    state.applyLocalEdit(TextFieldValue(text = "WHA", selection = TextRange(3)))

    // Stale echo with "W" arrives while isFocused transiently reports false
    state.syncFromExternal(
      documentKey = 7L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "W",
      isFocused = false,
    )

    assertEquals("WHA", state.value.text)
    assertEquals(TextRange(3), state.value.selection)

    // Even when the intermediate "WH" echo arrives, newer local "WHA" must remain intact
    state.syncFromExternal(
      documentKey = 7L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "WH",
      isFocused = false,
    )

    assertEquals("WHA", state.value.text)
    assertEquals(TextRange(3), state.value.selection)
  }

  @Test
  fun deliberateMiddleOfTextEdit_preservesCursorAcrossAutosaveAndSync() {
    val state =
      EditorTextFieldState(
        initialText = "HELLO",
        initialDocumentKey = 10L,
        initialLoaded = true,
        initialUnlocked = true,
      )

    // User moves cursor between "HE" and "LLO"
    state.applyLocalEdit(TextFieldValue(text = "HELLO", selection = TextRange(2)))
    // User types 'X' in the middle
    state.applyLocalEdit(TextFieldValue(text = "HEXLLO", selection = TextRange(3)))

    // Matching ViewModel echo arrives
    state.syncFromExternal(
      documentKey = 10L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "HEXLLO",
      isFocused = true,
    )

    assertEquals("HEXLLO", state.value.text)
    assertEquals(TextRange(3), state.value.selection)
  }

  @Test
  fun switchExistingDocumentAndLockWipe_behaveCleanly() {
    val state =
      EditorTextFieldState(
        initialText = "Page one",
        initialDocumentKey = 1L,
        initialLoaded = true,
        initialUnlocked = true,
      )

    // Switch to existing journal page 2
    state.syncFromExternal(
      documentKey = 2L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "Page two",
      isFocused = false,
    )
    assertEquals("Page two", state.value.text)
    assertEquals(TextRange.Zero, state.value.selection)

    // Lock wipes decrypted text immediately
    state.syncFromExternal(
      documentKey = 2L,
      isLoaded = true,
      isUnlocked = false,
      externalText = "Page two",
      isFocused = false,
    )
    assertEquals("", state.value.text)
    assertEquals(TextRange.Zero, state.value.selection)
    assertNull(state.value.composition)

    // Unlock restores text cleanly
    state.syncFromExternal(
      documentKey = 2L,
      isLoaded = true,
      isUnlocked = true,
      externalText = "Page two",
      isFocused = false,
    )
    assertEquals("Page two", state.value.text)
  }

  @Test
  fun applySuggestionReplacement_replacesMatchedRangeAndMovesCursorAfterReplacement() {
    val state =
      EditorTextFieldState(
        initialText = "I liek coffee",
        initialDocumentKey = 3L,
        initialLoaded = true,
        initialUnlocked = true,
      )

    val updated =
      state.applySuggestionReplacement(
        start = 2,
        end = 6,
        expectedOriginal = "liek",
        replacement = "like",
      )
    assertEquals("I like coffee", updated)
    assertEquals("I like coffee", state.value.text)
    assertEquals(TextRange(6), state.value.selection)

    // Mismatched range must safely no-op
    val rejected =
      state.applySuggestionReplacement(
        start = 2,
        end = 6,
        expectedOriginal = "wrong",
        replacement = "love",
      )
    assertNull(rejected)
    assertEquals("I like coffee", state.value.text)
  }

  @Test
  fun noteEditorScreen_typingAcrossAutosaveIdAssignment_preservesTextAndCursor() {
    var uiState by
      mutableStateOf(
        NoteEditorUiState(
          noteId = null,
          title = "",
          content = "",
          isLoaded = true,
          isUnlocked = true,
          saveStatus = SaveStatus.IDLE,
        )
      )

    composeTestRule.setContent {
      MandMsTheme {
        NoteEditorScreen(
          uiState = uiState,
          onTitleChange = { title -> uiState = uiState.copy(title = title) },
          onContentChange = { content ->
            uiState =
              uiState.copy(
                content = content,
                saveStatus = SaveStatus.SAVING,
              )
          },
          onToggleFavourite = {},
          onToggleDailyAffirmation = {},
          onSetAsCurrentDailyAffirmation = {},
          onDeleteNote = {},
          onFlushSaveAsync = {},
          onNavigateBack = {},
          onErrorDismissed = {},
        )
      }
    }

    val input = composeTestRule.onNodeWithTag("editor_content_input")
    input.performClick()
    input.performTextInput("W")
    input.performTextInput("H")

    // Simulate autosave assigning a real Room ID mid-typing while holding a stale snapshot
    composeTestRule.runOnIdle {
      uiState =
        uiState.copy(
          noteId = 99L,
          content = "W",
          saveStatus = SaveStatus.SAVED,
        )
    }

    input.performTextInput("A")
    input.performTextInput("T")

    val node = input.fetchSemanticsNode()
    val editable = node.config[SemanticsProperties.EditableText].text
    val selection = node.config[SemanticsProperties.TextSelectionRange]
    assertEquals("WHAT", editable)
    assertEquals(TextRange(4, 4), selection)
  }

  @Test
  fun noteEditorScreen_middleOfTextInsertion_keepsDeliberateCursorPlacement() {
    var uiState by
      mutableStateOf(
        NoteEditorUiState(
          noteId = 12L,
          title = "Test",
          content = "HELLO",
          isLoaded = true,
          isUnlocked = true,
        )
      )

    composeTestRule.setContent {
      MandMsTheme {
        NoteEditorScreen(
          uiState = uiState,
          onTitleChange = { title -> uiState = uiState.copy(title = title) },
          onContentChange = { content -> uiState = uiState.copy(content = content) },
          onToggleFavourite = {},
          onToggleDailyAffirmation = {},
          onSetAsCurrentDailyAffirmation = {},
          onDeleteNote = {},
          onFlushSaveAsync = {},
          onNavigateBack = {},
          onErrorDismissed = {},
        )
      }
    }

    val input = composeTestRule.onNodeWithTag("editor_content_input")
    input.performClick()
    input.performTextInputSelection(TextRange(2, 2))
    input.performTextInput("X")

    val node = input.fetchSemanticsNode()
    val editable = node.config[SemanticsProperties.EditableText].text
    val selection = node.config[SemanticsProperties.TextSelectionRange]
    assertNotNull(editable)
    assertEquals("HEXLLO", editable)
    assertEquals(TextRange(3, 3), selection)
  }
}
