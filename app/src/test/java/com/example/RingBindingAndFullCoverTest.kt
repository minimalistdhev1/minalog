package com.example

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.data.preferences.RuledPaperStyle
import com.example.data.preferences.ThemeMode
import com.example.security.BiometricCipherInitResult
import com.example.ui.components.BindingSafeInsets
import com.example.ui.components.CoverContrastHelper
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.screens.JournalNotebookScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.JournalNotebookUiState
import com.example.ui.viewmodel.JournalPageDisplayModel
import com.example.ui.viewmodel.NoteEditorUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RingBindingAndFullCoverTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun waitForBackgroundTag(tag: String, timeoutMs: Long = 5_000L) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      composeTestRule.waitForIdle()
      val found =
        runCatching {
            composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
            true
          }
          .getOrDefault(false)
      if (found) return
      Thread.sleep(25)
    }
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  @Test
  fun bindingSafeInsets_strictlyExceedRingAndHoleAndRailDimensions() {
    assertTrue(BindingSafeInsets.VIEWPORT_TOP > BindingSafeInsets.TOP_BINDING_EXTENT)
    assertTrue(BindingSafeInsets.VIEWPORT_BOTTOM > BindingSafeInsets.BOTTOM_BINDING_EXTENT)
    assertTrue(BindingSafeInsets.VIEWPORT_START > BindingSafeInsets.LEFT_RAIL_EXTENT)
    assertTrue(BindingSafeInsets.VIEWPORT_END > BindingSafeInsets.RIGHT_RING_EXTENT)
  }

  @Test
  fun noteEditor_ringBindingIsolatesTextFromRingsHolesAndEdgesDuringTypingWrappingScrollingAndLargeFont() {
    val longParagraph =
      List(40) { idx ->
        "Paragraph line $idx with continuous wrapped prose to test ring collision, bottom hole separation, cursor motion, and right edge containment cleanly."
      }.joinToString("\n")

    composeTestRule.setContent {
      MandMsTheme(themeMode = ThemeMode.LIGHT) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.6f)) {
          var title by remember { mutableStateOf("Short Title") }
          var content by remember { mutableStateOf("Short text") }
          Box(modifier = Modifier.size(width = 412.dp, height = 760.dp)) {
            NoteEditorScreen(
              uiState =
                NoteEditorUiState(
                  noteId = 1L,
                  title = title,
                  content = content,
                  isLoaded = true,
                ),
              writingSurfaceConfig =
                EditorWritingSurfaceConfig(
                  bindingEnabled = true,
                  ruledPaperEnabled = true,
                  ruledPaperStyle = RuledPaperStyle.EXERCISE_BOOK,
                ),
              onTitleChange = { title = it },
              onContentChange = { content = it },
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
      }
    }
    composeTestRule.waitForIdle()

    // 1. Short text check
    val decorationBounds = composeTestRule.onNodeWithTag("editor_binding_decoration_layer").getUnclippedBoundsInRoot()
    val viewportBounds = composeTestRule.onNodeWithTag("writing_safe_viewport").getUnclippedBoundsInRoot()
    val titleBounds = composeTestRule.onNodeWithTag("editor_title_input").getUnclippedBoundsInRoot()
    val contentBounds = composeTestRule.onNodeWithTag("editor_content_input").getUnclippedBoundsInRoot()

    assertTrue(viewportBounds.left >= decorationBounds.left + BindingSafeInsets.VIEWPORT_START)
    assertTrue(viewportBounds.right <= decorationBounds.right - BindingSafeInsets.VIEWPORT_END)
    assertTrue(viewportBounds.top >= decorationBounds.top + BindingSafeInsets.VIEWPORT_TOP)
    assertTrue(viewportBounds.bottom <= decorationBounds.bottom - BindingSafeInsets.VIEWPORT_BOTTOM)

    assertTrue(titleBounds.left >= viewportBounds.left)
    assertTrue(titleBounds.right <= viewportBounds.right)
    assertTrue(titleBounds.top >= viewportBounds.top)
    assertTrue(contentBounds.left >= viewportBounds.left)
    assertTrue(contentBounds.right <= viewportBounds.right)

    // 2. Replace with long wrapped multi-line text, type additional text at cursor, and scroll
    composeTestRule.onNodeWithTag("editor_content_input").performTextReplacement(longParagraph)
    composeTestRule.onNodeWithTag("editor_content_input").performTextInput(" Extra typed text.")
    composeTestRule.onNodeWithTag("writing_safe_viewport").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()

    val viewportAfterScroll = composeTestRule.onNodeWithTag("writing_safe_viewport").getUnclippedBoundsInRoot()
    assertTrue(viewportAfterScroll.left >= decorationBounds.left + BindingSafeInsets.LEFT_RAIL_EXTENT + 10.dp)
    assertTrue(viewportAfterScroll.right <= decorationBounds.right - BindingSafeInsets.RIGHT_RING_EXTENT)
    assertTrue(viewportAfterScroll.top >= decorationBounds.top + BindingSafeInsets.TOP_BINDING_EXTENT + 10.dp)
    assertTrue(viewportAfterScroll.bottom <= decorationBounds.bottom - BindingSafeInsets.BOTTOM_BINDING_EXTENT - 10.dp)
  }

  @Test
  fun journalNotebook_ringBindingIsolatesTextFromRingsHolesAndEdgesDuringTypingAndScrolling() {
    val container = ApplicationProvider.getApplicationContext<MandMsApplication>().container
    val longParagraph =
      List(35) { idx ->
        "Journal page entry $idx wrapping cleanly inside the safe writing bounds without entering holes or touching the spine or outer page edge."
      }.joinToString("\n")

    composeTestRule.setContent {
      MandMsTheme(themeMode = ThemeMode.DARK) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.4f)) {
          var pageTitle by remember { mutableStateOf("Evening reflection") }
          var pageContent by remember { mutableStateOf("Initial line") }
          Box(modifier = Modifier.size(width = 412.dp, height = 760.dp)) {
            JournalNotebookScreen(
              uiState =
                JournalNotebookUiState(
                  journalId = 10L,
                  journalName = "Bound Journal",
                  pages =
                    listOf(
                      JournalPageDisplayModel(
                        id = 100L,
                        pageNumber = 1,
                        title = pageTitle,
                        content = pageContent,
                        createdAt = 1_000L,
                        updatedAt = 2_000L,
                      )
                    ),
                  currentPageIndex = 0,
                  isLoaded = true,
                ),
              securityManager = container.securityManager,
              writingSurfaceConfig =
                EditorWritingSurfaceConfig(
                  bindingEnabled = true,
                  ruledPaperEnabled = true,
                  ruledPaperStyle = RuledPaperStyle.DIARY,
                ),
              onPageTitleChange = { pageTitle = it },
              onPageContentChange = { pageContent = it },
              onPreviousPage = {},
              onNextPage = {},
              onSelectPage = {},
              onCreateNewPage = {},
              onRenameJournal = {},
              onUpdateCoverImage = {},
              onFlushSaveAsync = {},
              onUnlockWithCredential = {},
              onPrepareBiometricUnlockCipher = { BiometricCipherInitResult(null, false) },
              onUnlockWithBiometricCipher = {},
              onPrepareBiometricEnrollCipher = { BiometricCipherInitResult(null, false) },
              onProtectJournal = { _, _, _, _ -> },
              onLockNow = {},
              onEnableBiometricAfterUnlock = { _, _ -> },
              onDisableBiometric = {},
              onChangeAuthMethod = { _, _, _, _ -> },
              onRemoveProtection = {},
              onNavigateBack = {},
              onErrorDismissed = {},
            )
          }
        }
      }
    }
    composeTestRule.waitForIdle()

    val decorationBounds = composeTestRule.onNodeWithTag("editor_binding_decoration_layer").getUnclippedBoundsInRoot()
    val viewportBounds = composeTestRule.onNodeWithTag("writing_safe_viewport").getUnclippedBoundsInRoot()
    val spineBounds = composeTestRule.onNodeWithTag("journal_notebook_spine").getUnclippedBoundsInRoot()
    val pageTitleBounds = composeTestRule.onNodeWithTag("journal_page_title_input").getUnclippedBoundsInRoot()

    assertTrue(viewportBounds.left >= spineBounds.right + BindingSafeInsets.LEFT_RAIL_EXTENT)
    assertTrue(viewportBounds.right <= decorationBounds.right - BindingSafeInsets.VIEWPORT_END)
    assertTrue(viewportBounds.top >= decorationBounds.top + BindingSafeInsets.TOP_BINDING_EXTENT + 10.dp)
    assertTrue(viewportBounds.bottom <= decorationBounds.bottom - BindingSafeInsets.BOTTOM_BINDING_EXTENT - 10.dp)
    assertTrue(pageTitleBounds.left >= viewportBounds.left)
    assertTrue(pageTitleBounds.right <= viewportBounds.right)

    composeTestRule.onNodeWithTag("journal_page_content_input").performTextReplacement(longParagraph)
    composeTestRule.onNodeWithTag("writing_safe_viewport").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()

    val contentBoundsAfter = composeTestRule.onNodeWithTag("journal_page_content_input").getUnclippedBoundsInRoot()
    assertTrue(contentBoundsAfter.left >= viewportBounds.left)
    assertTrue(contentBoundsAfter.right <= viewportBounds.right)
  }

  @Test
  fun noteEditor_selectedCoverExtendsBehindTopNavigationAndFullScreenInLightAndDarkThemes() {
    var activeMode by mutableStateOf(ThemeMode.LIGHT)
    composeTestRule.setContent {
      MandMsTheme(themeMode = activeMode) {
        Box(modifier = Modifier.size(width = 400.dp, height = 740.dp).testTag("note_test_root")) {
          NoteEditorScreen(
            uiState =
              NoteEditorUiState(
                noteId = 2L,
                title = "Cover Note",
                content = "Writing on full cover",
                wallpaperPath = CuratedCoverCatalog.covers[0].assetUri,
                isLoaded = true,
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
    }

    listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
      activeMode = mode
      waitForBackgroundTag("editor_wallpaper_background")

      val rootBounds = composeTestRule.onNodeWithTag("note_test_root").getUnclippedBoundsInRoot()
      val coverBounds = composeTestRule.onNodeWithTag("editor_wallpaper_background").getUnclippedBoundsInRoot()
      val topBarBounds = composeTestRule.onNodeWithTag("editor_top_app_bar").getUnclippedBoundsInRoot()

      // Cover starts at top edge behind TopAppBar and spans full screen width & height
      assertTrue(coverBounds.top <= rootBounds.top + 1.dp)
      assertTrue(coverBounds.top <= topBarBounds.top + 1.dp)
      assertTrue(coverBounds.bottom >= rootBounds.bottom - 1.dp)
      assertTrue(coverBounds.left <= rootBounds.left + 1.dp)
      assertTrue(coverBounds.right >= rootBounds.right - 1.dp)

      // All top navigation controls remain visible and functional
      composeTestRule.onNodeWithTag("editor_back_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("editor_share_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("editor_audio_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("editor_more_button").assertIsDisplayed().performClick()
      composeTestRule.onNodeWithTag("editor_more_menu").assertIsDisplayed()
      // Close menu by clicking a menu item so DARK pass can re-click editor_more_button cleanly
      composeTestRule.onNodeWithTag("editor_toggle_text_color_menu_item").performClick()
      composeTestRule.onNodeWithTag("text_color_cancel_button").performClick()
    }
  }

  @Test
  fun journalNotebook_selectedCoverExtendsBehindTopAndBottomNavigationInLightAndDarkThemes() {
    val container = ApplicationProvider.getApplicationContext<MandMsApplication>().container
    var activeMode by mutableStateOf(ThemeMode.LIGHT)
    composeTestRule.setContent {
      MandMsTheme(themeMode = activeMode) {
        Box(modifier = Modifier.size(width = 400.dp, height = 740.dp).testTag("journal_test_root")) {
          JournalNotebookScreen(
            uiState =
              JournalNotebookUiState(
                journalId = 20L,
                journalName = "Scenic Journal",
                coverImagePath = CuratedCoverCatalog.covers[1].assetUri,
                pages =
                  listOf(
                    JournalPageDisplayModel(
                      id = 200L,
                      pageNumber = 1,
                      title = "Morning",
                      content = "Full cover extends behind top & bottom areas.",
                      createdAt = 1_000L,
                      updatedAt = 2_000L,
                    )
                  ),
                currentPageIndex = 0,
                isLoaded = true,
              ),
            securityManager = container.securityManager,
            onPageTitleChange = {},
            onPageContentChange = {},
            onPreviousPage = {},
            onNextPage = {},
            onSelectPage = {},
            onCreateNewPage = {},
            onRenameJournal = {},
            onUpdateCoverImage = {},
            onFlushSaveAsync = {},
            onUnlockWithCredential = {},
            onPrepareBiometricUnlockCipher = { BiometricCipherInitResult(null, false) },
            onUnlockWithBiometricCipher = {},
            onPrepareBiometricEnrollCipher = { BiometricCipherInitResult(null, false) },
            onProtectJournal = { _, _, _, _ -> },
            onLockNow = {},
            onEnableBiometricAfterUnlock = { _, _ -> },
            onDisableBiometric = {},
            onChangeAuthMethod = { _, _, _, _ -> },
            onRemoveProtection = {},
            onNavigateBack = {},
            onErrorDismissed = {},
          )
        }
      }
    }

    listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
      activeMode = mode
      waitForBackgroundTag("journal_cover_background")

      val rootBounds = composeTestRule.onNodeWithTag("journal_test_root").getUnclippedBoundsInRoot()
      val coverBounds = composeTestRule.onNodeWithTag("journal_cover_background").getUnclippedBoundsInRoot()
      val topBarBounds = composeTestRule.onNodeWithTag("journal_top_app_bar").getUnclippedBoundsInRoot()
      val bottomBarBounds = composeTestRule.onNodeWithTag("journal_bottom_bar").getUnclippedBoundsInRoot()

      // Cover extends continuously behind TopAppBar AND behind bottom bar without strips
      assertTrue(coverBounds.top <= rootBounds.top + 1.dp)
      assertTrue(coverBounds.top <= topBarBounds.top + 1.dp)
      assertTrue(coverBounds.bottom >= bottomBarBounds.bottom - 1.dp)
      assertTrue(coverBounds.bottom >= rootBounds.bottom - 1.dp)

      // Navigation controls remain visible & functional
      composeTestRule.onNodeWithTag("journal_notebook_back_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("journal_audio_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("journal_new_page_button").assertIsDisplayed().assertIsEnabled()
      composeTestRule.onNodeWithTag("journal_more_options_button").assertIsDisplayed().performClick()
      composeTestRule.onNodeWithTag("journal_more_options_menu").assertIsDisplayed()
      composeTestRule.onNodeWithTag("journal_text_color_button").performClick()
      composeTestRule.onNodeWithTag("text_color_cancel_button").performClick()
    }
  }

  @Test
  fun coverContrastHelper_distinguishesTopAndBottomLuminanceRegions() {
    val splitBitmap = Bitmap.createBitmap(16, 40, Bitmap.Config.ARGB_8888)
    try {
      for (y in 0 until 40) {
        val color = if (y < 20) AndroidColor.rgb(18, 22, 26) else AndroidColor.rgb(245, 240, 232)
        for (x in 0 until 16) {
          splitBitmap.setPixel(x, y, color)
        }
      }
      val regions = CoverContrastHelper.analyzeBitmapRegions(splitBitmap)
      assertTrue("Dark top half should yield topDark = true", regions.topDark)
      assertFalse("Light bottom half should yield bottomDark = false", regions.bottomDark)
    } finally {
      splitBitmap.recycle()
    }
  }
}
