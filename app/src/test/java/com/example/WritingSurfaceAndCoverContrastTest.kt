package com.example

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.local.JournalEntity
import com.example.data.local.NoteEntity
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.RuledPaperStyle
import com.example.data.repository.NoteFilter
import com.example.ui.components.AffirmationHeaderCoverScopeDialog
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesListScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.HomeContentItem
import com.example.ui.viewmodel.NoteEditorUiState
import com.example.ui.viewmodel.NotesUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WritingSurfaceAndCoverContrastTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun writingSurfaceConfig_defaultsOffAndStyleLookupWorks() {
    val defaults = EditorWritingSurfaceConfig()
    assertFalse(defaults.bindingEnabled)
    assertFalse(defaults.ruledPaperEnabled)

    val custom =
      EditorWritingSurfaceConfig(
        bindingEnabled = true,
        ruledPaperEnabled = true,
        ruledPaperStyle = RuledPaperStyle.EXERCISE_BOOK,
        lineSpacingExtraDp = 4f,
      )
    assertTrue(custom.bindingEnabled)
    assertTrue(custom.ruledPaperEnabled)
    assertEquals(RuledPaperStyle.EXERCISE_BOOK, RuledPaperStyle.fromStoredName(custom.ruledPaperStyle.name))
    assertEquals(4f, custom.lineSpacingExtraDp, 0.01f)
  }

  @Test
  fun coverContrastHelper_classifiesDarkAndLightBitmapsAndExactPrompts() {
    val darkBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.rgb(20, 24, 28))
    }
    val lightBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.rgb(245, 242, 235))
    }

    val darkWithDarkText = CoverContrastHelper.analyzeBitmap(darkBmp, CoverContrastHelper.DARK_INK_ARGB)
    assertTrue(darkWithDarkText.isDarkBackground)
    assertTrue(darkWithDarkText.needsAdjustment)
    assertEquals(CoverContrastHelper.LIGHT_INK_ARGB, darkWithDarkText.recommendedTextColorArgb)

    val lightWithLightText = CoverContrastHelper.analyzeBitmap(lightBmp, CoverContrastHelper.LIGHT_INK_ARGB)
    assertFalse(lightWithLightText.isDarkBackground)
    assertTrue(lightWithLightText.needsAdjustment)
    assertEquals(CoverContrastHelper.DARK_INK_ARGB, lightWithLightText.recommendedTextColorArgb)

    assertEquals(
      "Your selected cover may affect text visibility. Would you like to adjust your text colour for better readability?",
      CoverContrastHelper.CONTRAST_PROMPT_MESSAGE,
    )
    assertEquals(
      "Would you like this cover to be the background of your entire app, or only the background of your affirmation card?",
      CoverContrastHelper.HEADER_COVER_SCOPE_PROMPT,
    )
  }

  @Test
  fun dialogs_displayExactWordingAndChoices() {
    composeTestRule.setContent {
      MandMsTheme {
        AffirmationHeaderCoverScopeDialog(
          onApplyToEntireApp = {},
          onApplyToAffirmationOnly = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(CoverContrastHelper.HEADER_COVER_SCOPE_PROMPT).assertIsDisplayed()
    composeTestRule.onNodeWithText("Entire app background/theme").assertIsDisplayed()
    composeTestRule.onNodeWithText("Affirmation").assertIsDisplayed()
  }

  @Test
  fun contrastPromptDialog_displaysExactWording() {
    composeTestRule.setContent {
      MandMsTheme {
        CoverContrastPromptDialog(
          recommendedColorArgb = CoverContrastHelper.LIGHT_INK_ARGB,
          onAccept = {},
          onDecline = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(CoverContrastHelper.CONTRAST_PROMPT_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun noteEditorScreen_showsVisibleShareButtonInTopToolbar() {
    composeTestRule.setContent {
      MandMsTheme {
        NoteEditorScreen(
          uiState =
            NoteEditorUiState(
              noteId = 1L,
              title = "Sample Note",
              content = "Writing on clean paper.",
              isLoaded = true,
            ),
          writingSurfaceConfig =
            EditorWritingSurfaceConfig(
              bindingEnabled = true,
              ruledPaperEnabled = true,
              ruledPaperStyle = RuledPaperStyle.EXERCISE_BOOK,
            ),
          onTitleChange = {},
          onContentChange = {},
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
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("editor_share_button").assertIsDisplayed()
  }

  @Test
  fun notesListScreen_showsCollapsibleHeaderAndPreservesSearchBar() {
    val note = NoteEntity(id = 1L, title = "Morning Note", content = "Fresh start")
    val journal = JournalEntity(id = 2L, title = "Daily Journal", createdAt = 1L, updatedAt = 1L)
    val state =
      NotesUiState.Success(
        notes = listOf(note),
        searchQuery = "",
        selectedFilter = NoteFilter.ALL,
        featuredAffirmation = NoteEntity(id = 3L, content = "I am becoming the person I want to be.", isDailyAffirmation = true),
        items =
          listOf(
            HomeContentItem.NoteItem(note, isLockedPreview = false, isUnlockedInSession = false, activityTimestamp = 100L),
            HomeContentItem.JournalItem(journal, "Daily Journal", 1, 0, 0xFF2D5A3D.toInt(), isLockedPreview = false, isUnlockedInSession = false, activityTimestamp = 90L),
          ),
        sortOrder = HomeSortOrder.NEWEST_FIRST,
        viewMode = JournalLibraryViewMode.GRID,
      )

    composeTestRule.setContent {
      MandMsTheme {
        NotesListScreen(
          uiState = state,
          onSearchQueryChange = {},
          onFilterSelected = {},
          onNoteClick = {},
          onCreateNoteClick = {},
          onCreateAffirmationClick = {},
          onOpenAffirmations = {},
          onOpenSettings = {},
          onToggleFavourite = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("collapsible_affirmation_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_bar_container").assertIsDisplayed()
  }
}
