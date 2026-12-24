package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.JournalLibraryViewMode
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.covers.CuratedCoverCategory
import com.example.ui.util.LocalImageStorageHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CuratedCoverLibraryTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun waitUntilCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    shadowOf(Looper.getMainLooper()).idle()
  }

  @Test
  fun `catalog has 48 unique decodable webp covers across non-empty categories without duplicates`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val covers = CuratedCoverCatalog.covers
      assertEquals(48, covers.size)

      // 12 covers from each of the 4 collections
      for (collection in 1..4) {
        assertEquals(12, covers.count { it.collectionNumber == collection })
      }

      // Unique IDs and asset URIs
      assertEquals(48, covers.map { it.id }.toSet().size)
      assertEquals(48, covers.map { it.assetRelativePath }.toSet().size)
      assertEquals(48, covers.map { it.assetUri }.toSet().size)

      // Non-empty categories omit WHITE and sum to 48
      assertFalse(CuratedCoverCategory.WHITE in CuratedCoverCatalog.nonEmptyCategories)
      val sumAcrossCategories =
        CuratedCoverCatalog.nonEmptyCategories.sumOf { CuratedCoverCatalog.countForCategory(it) }
      assertEquals(48, sumAcrossCategories)

      // Every single asset file exists and decodes cleanly offline
      covers.forEach { cover ->
        val bmp =
          LocalImageStorageHelper.loadImageBitmap(
            path = cover.assetUri,
            maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
            context = context,
          )
        assertNotNull("Failed to decode ${cover.assetRelativePath}", bmp)
        assertTrue(bmp!!.width > 0 && bmp.height > 0)
        assertTrue(bmp.height >= bmp.width) // portrait orientation
      }

      // Blurred preview also works on asset:// covers
      val blurred =
        LocalImageStorageHelper.loadBlurredPreviewBitmap(
          path = covers.first().assetUri,
          maxDimPx = 180,
          blurRadius = 6,
          context = context,
        )
      assertNotNull(blurred)
      assertTrue(blurred!!.width > 0 && blurred.height > 0)
    }

  @Test
  fun `gallery browsing filters by colour opens larger preview and applies cover only to target journal`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container
    var targetId = -1L
    var otherId = -1L

    try {
      runBlocking {
        targetId = container.journalRepository.createJournal("Study Journal").getOrThrow()
        otherId = container.journalRepository.createJournal("Untouched Journal").getOrThrow()
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule
        .onNodeWithTag("journal_library_grid")
        .performScrollToNode(hasTestTag("journal_grid_card_$targetId"))
      composeRule.onNodeWithTag("journal_more_$targetId", useUnmergedTree = true).performClick()

      // Before cover is set, menu shows "Add Cover"
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithText("Add Cover").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Add Cover").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_menu_cover_$targetId").performClick()

      // Dialog distinguishes Mini M's Covers, Choose from Gallery, and Create or Customise
      composeRule.waitUntil(3_000) {
        composeRule
          .onAllNodesWithTag("journal_cover_browse_library_button")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_cover_choose_button").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_cover_customise_spine_button").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_cover_browse_library_button").performClick()

      // Minalog Covers gallery shows All (48) and omits empty White category
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("mini_ms_covers_dialog").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Minalog Covers").assertIsDisplayed()
      composeRule.onNodeWithTag("cover_category_chip_all").assertIsDisplayed()
      assertTrue(
        composeRule.onAllNodesWithTag("cover_category_chip_white").fetchSemanticsNodes().isEmpty()
      )

      // Filter by Green -> Forest Grid shown, Periwinkle Botanical hidden
      composeRule.onNodeWithTag("cover_category_chip_green").performClick()
      composeRule.waitUntil(3_000) {
        composeRule
          .onAllNodesWithTag("curated_cover_card_cover_1_1_2")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      assertTrue(
        composeRule
          .onAllNodesWithTag("curated_cover_card_cover_1_1_3")
          .fetchSemanticsNodes()
          .isEmpty()
      )

      // Tap card -> larger pre-apply preview opens before applying
      composeRule.onNodeWithTag("curated_cover_card_cover_1_1_2").performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("curated_cover_large_preview").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("curated_cover_large_preview_title").assertIsDisplayed()
      composeRule.onNodeWithTag("curated_cover_apply_button").performClick()

      waitUntilCondition {
        runBlocking {
          container.journalRepository.getJournalById(targetId).getOrNull()?.coverImagePath ==
            "asset://curated_covers/cover_1_1_2.webp"
        }
      }
      assertEquals(
        "asset://curated_covers/cover_1_1_2.webp",
        runBlocking { container.journalRepository.getJournalById(targetId).getOrNull()?.coverImagePath },
      )
      waitUntilCondition(timeoutMs = 6_000L) {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule
          .onAllNodesWithTag("journal_grid_cover_image_$targetId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule
        .onNodeWithTag("journal_grid_cover_image_$targetId", useUnmergedTree = true)
        .assertIsDisplayed()

      // Target journal updated, unrelated journal untouched
      val otherJournal = runBlocking {
        container.journalRepository.getJournalById(otherId).getOrThrow()!!
      }
      assertNull(otherJournal.coverImagePath)

      // Menu now shows "Replace Cover" because a cover is applied
      composeRule.onNodeWithTag("journal_more_$targetId", useUnmergedTree = true).performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithText("Replace Cover").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Replace Cover").assertIsDisplayed()
    } finally {
      runBlocking {
        if (targetId > 0L) container.journalRepository.deleteJournal(targetId)
        if (otherId > 0L) container.journalRepository.deleteJournal(otherId)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST)
      }
    }
  }

  @Test
  fun `curated cover stays preserved under privacy overlay when journal is locked`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container
    var journalId = -1L

    try {
      runBlocking {
        journalId = container.journalRepository.createJournal("Locked Stationery").getOrThrow()
        container.journalRepository
          .updateCoverImagePath(journalId, "asset://curated_covers/cover_3_1_6.webp")
          .getOrThrow()
        container.securityManager.protectJournal(
          journalId = journalId,
          method = PrimaryAuthMethod.PIN,
          rawCredential = "4321",
        ).getOrThrow()
        container.securityManager.lockItem(ProtectedScope.JOURNAL, journalId)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      waitUntilCondition {
        composeRule
          .onAllNodesWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
      }

      // Blurred curated cover preview + PROTECTED overlay + spine remain displayed
      composeRule
        .onNodeWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("journal_grid_protected_overlay_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("journal_grid_spine_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()

      val persisted = runBlocking { container.journalRepository.getJournalById(journalId).getOrThrow()!! }
      assertEquals("asset://curated_covers/cover_3_1_6.webp", persisted.coverImagePath)
    } finally {
      runBlocking {
        if (journalId > 0L) container.journalRepository.deleteJournal(journalId)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST)
      }
    }
  }

  @Test
  fun `notebook rim setting toggles physical edge on covers and persists across restart`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container
    var journalId = -1L

    try {
      runBlocking {
        container.preferencesRepository.setNotebookRimEnabled(true)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
        journalId = container.journalRepository.createJournal("Rim Check Journal").getOrThrow()
        container.journalRepository
          .updateCoverImagePath(journalId, "asset://curated_covers/cover_2_1_2.webp")
          .getOrThrow()
      }

      // Open Settings -> Themes & Appearance -> verify Notebook Rim option & description -> toggle OFF
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("settings_list").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_themes"))
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("theme_option_light").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_notebook_rim_section"))
      composeRule.onNodeWithText("Notebook Rim").assertIsDisplayed()
      composeRule
        .onNodeWithText("Add a subtle physical edge to your notebook covers.")
        .assertIsDisplayed()

      composeRule.onNodeWithTag("notebook_rim_toggle").performClick()
      waitUntilCondition {
        !container.themeManager.notebookRimEnabled.value &&
          runBlocking { !container.preferencesRepository.notebookRimEnabled.first() }
      }
      assertFalse(runBlocking { container.preferencesRepository.notebookRimEnabled.first() })

      // Navigate back to Hub then Home, and open Journal Library Grid -> spine rim is gone, clean cover remains
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("new_note_fab").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_card_$journalId").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      assertTrue(
        composeRule
          .onAllNodesWithTag("journal_grid_spine_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isEmpty()
      )

      // Recreate Activity -> NavController restores JOURNAL_LIBRARY with persisted rim-off preference
      composeRule.activityRule.scenario.recreate()
      waitUntilCondition(timeoutMs = 6_000L) {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("journal_grid_card_$journalId").fetchSemanticsNodes().isNotEmpty()
      }
      assertFalse(runBlocking { container.preferencesRepository.notebookRimEnabled.first() })
      composeRule
        .onNodeWithTag("journal_grid_cover_image_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      assertTrue(
        composeRule
          .onAllNodesWithTag("journal_grid_spine_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isEmpty()
      )

      // Navigate back to Home -> Settings -> Themes & Appearance -> re-enable Notebook Rim -> spine rim returns
      composeRule.onNodeWithTag("journal_library_back_button").performClick()
      waitUntilCondition(timeoutMs = 6_000L) {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("settings_list").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_themes"))
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("theme_option_light").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_notebook_rim_section"))
      composeRule.onNodeWithTag("notebook_rim_toggle").performClick()
      waitUntilCondition {
        container.themeManager.notebookRimEnabled.value &&
          runBlocking { container.preferencesRepository.notebookRimEnabled.first() }
      }

      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("new_note_fab").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("journal_grid_card_$journalId").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("journal_grid_spine_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
    } finally {
      runBlocking {
        container.preferencesRepository.setNotebookRimEnabled(true)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST)
        if (journalId > 0L) container.journalRepository.deleteJournal(journalId)
      }
    }
  }

  @Test
  fun `note editor applies curated cover from Mini Ms Covers only to target note and updates wallpaper label`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container
    var targetNoteId = -1L
    var otherNoteId = -1L

    try {
      runBlocking {
        targetNoteId =
          container.noteRepository
            .createNote(title = "Reading Notes", content = "Quiet evening entry")
            .getOrThrow()
        otherNoteId =
          container.noteRepository
            .createNote(title = "Untouched Note", content = "No wallpaper expected")
            .getOrThrow()
      }

      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("home_grid_content").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("home_grid_content")
        .performScrollToNode(hasTestTag("home_grid_note_card_$targetNoteId"))
      composeRule.onNodeWithTag("home_grid_note_card_$targetNoteId").performClick()
      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("editor_more_button").fetchSemanticsNodes().isNotEmpty()
      }

      // Open overflow menu -> "Add Cover / Wallpaper" -> "Minalog Covers" -> filter Blue -> select & apply
      composeRule.onNodeWithTag("editor_more_button").performClick()
      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithText("Add Cover / Wallpaper").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Add Cover / Wallpaper").assertIsDisplayed()
      composeRule.onNodeWithTag("editor_wallpaper_menu_item").performClick()

      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule
          .onAllNodesWithTag("note_wallpaper_browse_library_button")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithTag("note_wallpaper_choose_button").assertIsDisplayed()
      composeRule.onNodeWithTag("note_wallpaper_browse_library_button").performClick()

      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("cover_category_chip_blue").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("cover_category_chip_blue").performClick()
      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule
          .onAllNodesWithTag("curated_cover_card_cover_1_1_3")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithTag("curated_cover_card_cover_1_1_3").performClick()
      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("curated_cover_apply_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("curated_cover_apply_button").performClick()

      waitUntilCondition {
        runBlocking {
          container.noteRepository.getNoteById(targetNoteId).getOrNull()?.wallpaperPath ==
            "asset://curated_covers/cover_1_1_3.webp"
        }
      }
      assertEquals(
        "asset://curated_covers/cover_1_1_3.webp",
        runBlocking { container.noteRepository.getNoteById(targetNoteId).getOrNull()?.wallpaperPath },
      )
      assertNull(
        runBlocking { container.noteRepository.getNoteById(otherNoteId).getOrNull()?.wallpaperPath }
      )

      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithTag("editor_wallpaper_background").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_wallpaper_background").assertIsDisplayed()

      // Dismiss optional cover contrast prompt if shown for dark/saturated covers
      if (composeRule.onAllNodesWithTag("cover_contrast_keep_button").fetchSemanticsNodes().isNotEmpty()) {
        composeRule.onNodeWithTag("cover_contrast_keep_button").performClick()
        composeRule.waitForIdle()
      }

      // Menu now reads "Replace Cover / Wallpaper"
      composeRule.onNodeWithTag("editor_more_button").performClick()
      waitUntilCondition {
        composeRule.mainClock.advanceTimeBy(50)
        composeRule.onAllNodesWithText("Replace Cover / Wallpaper").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Replace Cover / Wallpaper").assertIsDisplayed()
    } finally {
      runBlocking {
        if (targetNoteId > 0L) container.noteRepository.deleteNote(targetNoteId)
        if (otherNoteId > 0L) container.noteRepository.deleteNote(otherNoteId)
      }
    }
  }
}
