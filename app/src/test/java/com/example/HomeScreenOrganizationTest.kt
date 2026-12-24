package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupJsonCodec
import com.example.backup.BackupPayloadData
import com.example.backup.BackupPreferencesPayload
import com.example.data.local.AppDatabase
import com.example.data.local.JournalSpinePalette
import com.example.data.local.OfflineAffirmationPrompts
import com.example.data.local.SpineColorFamily
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.repository.NoteFilter
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import com.example.ui.util.HomeDateFormatter
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.HomeContentItem
import com.example.ui.viewmodel.NoteEditorViewModel
import com.example.ui.viewmodel.NotesUiState
import com.example.ui.viewmodel.NotesViewModel
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class HomeScreenOrganizationTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun waitUntilCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      composeRule.mainClock.advanceTimeBy(50)
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    composeRule.mainClock.advanceTimeBy(50)
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun createSampleImage(dir: File, name: String): File {
    val file = File(dir, name)
    val w = 160
    val h = 160
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    try {
      val pixels = IntArray(w * h)
      for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
          pixels[row + x] = if (x < w / 2) Color.rgb(210, 60, 60) else Color.rgb(40, 120, 220)
        }
      }
      bmp.setPixels(pixels, 0, w, 0, 0, w, h)
      FileOutputStream(file).use { out ->
        assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
      }
    } finally {
      bmp.recycle()
    }
    return file
  }

  @Test
  fun `relative date formatter produces Today, Yesterday, Day Month, and Day ShortMonth Year without time`() {
    val zone = ZoneId.of("UTC")
    val now = LocalDateTime.of(2026, 12, 3, 14, 30).atZone(zone).toInstant().toEpochMilli()
    val todayTs = LocalDateTime.of(2026, 12, 3, 8, 15).atZone(zone).toInstant().toEpochMilli()
    val yesterdayTs = LocalDateTime.of(2026, 12, 2, 22, 45).atZone(zone).toInstant().toEpochMilli()
    val sameYearOlderTs = LocalDateTime.of(2026, 11, 2, 9, 5).atZone(zone).toInstant().toEpochMilli()
    val prevYearTs = LocalDateTime.of(2025, 12, 2, 18, 20).atZone(zone).toInstant().toEpochMilli()

    assertEquals("Today", HomeDateFormatter.formatRelativeDate(todayTs, todayTs, now, zone, Locale.UK))
    assertEquals("Yesterday", HomeDateFormatter.formatRelativeDate(yesterdayTs, yesterdayTs, now, zone, Locale.UK))
    assertEquals("2 November", HomeDateFormatter.formatRelativeDate(sameYearOlderTs, sameYearOlderTs, now, zone, Locale.UK))
    assertEquals("2 Dec 2025", HomeDateFormatter.formatRelativeDate(prevYearTs, prevYearTs, now, zone, Locale.UK))
    // Fallback to createdAt when updatedAt is 0
    assertEquals("Yesterday", HomeDateFormatter.formatRelativeDate(0L, yesterdayTs, now, zone, Locale.UK))
  }

  @Test
  fun `home navigation order, mixed All collection, exclusive filters, favourites, sorting, search bar geometry, and persistence work end to end`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container

    var noteAlphaId = 0L
    var noteZebraId = 0L
    var journalId = 0L
    var affirmationId = 0L

    try {
      runBlocking {
        container.preferencesRepository.setHomeSortOrder(HomeSortOrder.NEWEST_FIRST)
        NoteFilter.entries.forEach {
          container.preferencesRepository.setHomeViewMode(it, JournalLibraryViewMode.LIST)
        }
        noteAlphaId =
          container.noteRepository
            .createNote(
              title = "Alpha Field Note",
              content = "Morning fog over the valley",
              isFavourite = true,
              isDailyAffirmation = false,
            )
            .getOrThrow()
        Thread.sleep(15)
        journalId = container.journalRepository.createJournal("Beta Travel Journal").getOrThrow()
        container.journalRepository.toggleFavourite(journalId, true).getOrThrow()
        Thread.sleep(15)
        affirmationId =
          container.noteRepository
            .createNote(
              title = "Calm Mind",
              content = "I move with clarity today.",
              isFavourite = true,
              isDailyAffirmation = true,
            )
            .getOrThrow()
        Thread.sleep(15)
        noteZebraId =
          container.noteRepository
            .createNote(
              title = "Zebra Checklist",
              content = "Pack wool sweater and sketchbook",
              isFavourite = false,
              isDailyAffirmation = false,
            )
            .getOrThrow()
      }

      composeRule.waitForIdle()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("note_card_$noteZebraId").fetchSemanticsNodes().isNotEmpty()
    }

    // 1. Exact filter order: All | Notes | Journals | Favourites | Affirmations
    val xAll = composeRule.onNodeWithTag("filter_chip_all").getUnclippedBoundsInRoot().left
    val xNotes = composeRule.onNodeWithTag("filter_chip_notes").getUnclippedBoundsInRoot().left
    val xJournals = composeRule.onNodeWithTag("filter_chip_journals").getUnclippedBoundsInRoot().left
    val xFavourites = composeRule.onNodeWithTag("filter_chip_favourites").getUnclippedBoundsInRoot().left
    val xAffirmations = composeRule.onNodeWithTag("filter_chip_affirmations").getUnclippedBoundsInRoot().left
    assertTrue(xAll < xNotes)
    assertTrue(xNotes < xJournals)
    assertTrue(xJournals < xFavourites)
    assertTrue(xFavourites < xAffirmations)

    // 2. Search bar left-aligned, ~82% width, and comfortable >= 48dp height
    val searchBounds = composeRule.onNodeWithTag("search_bar_container").getUnclippedBoundsInRoot()
    val headerBounds = composeRule.onNodeWithTag("collapsible_affirmation_header").getUnclippedBoundsInRoot()
    val widthRatio = searchBounds.width.value / headerBounds.width.value
    assertTrue("Expected ~82% width ratio, was $widthRatio", widthRatio in 0.74f..0.88f)
    assertTrue("Expected left-aligned search bar", kotlin.math.abs(searchBounds.left.value - headerBounds.left.value) <= 2f)
    assertTrue("Search height >= 48dp", searchBounds.height.value >= 47.5f)

    // 3. All shows mixed Note + Journal + user-saved Affirmation (and does NOT dump 45 built-in prompts)
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteZebraId"))
    composeRule.onNodeWithTag("note_card_$noteZebraId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$affirmationId"))
    composeRule.onNodeWithTag("note_card_$affirmationId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_journal_card_$journalId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteAlphaId"))
    composeRule.onNodeWithTag("note_card_$noteAlphaId").assertIsDisplayed()
    assertTrue(
      composeRule.onAllNodesWithText(OfflineAffirmationPrompts.affirmations[3]).fetchSemanticsNodes().isEmpty()
    )

    // Scroll back up to top controls
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("collapsible_affirmation_header"))

    // 4. Newest First is default; Z (newest) appears above Affirmation (older)
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteZebraId"))
    val zTopNewest = composeRule.onNodeWithTag("note_card_$noteZebraId").getUnclippedBoundsInRoot().top
    val affTopNewest = composeRule.onNodeWithTag("note_card_$affirmationId").getUnclippedBoundsInRoot().top
    assertTrue("Newest note must appear above older affirmation", zTopNewest < affTopNewest)

    // Switch Sort to Alphabetical (A-Z): Alpha -> Beta Journal -> Calm Affirmation -> Zebra
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_sort_button"))
    composeRule.onNodeWithTag("home_sort_button").performClick()
    composeRule.onNodeWithTag("home_sort_option_alphabetical").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteAlphaId"))
    waitUntilCondition {
      composeRule.onAllNodesWithTag("note_card_$noteAlphaId").fetchSemanticsNodes().isNotEmpty() &&
        composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isNotEmpty() &&
        composeRule.onNodeWithTag("note_card_$noteAlphaId").getUnclippedBoundsInRoot().top <
        composeRule.onNodeWithTag("home_journal_card_$journalId").getUnclippedBoundsInRoot().top
    }
    val aTopAlpha = composeRule.onNodeWithTag("note_card_$noteAlphaId").getUnclippedBoundsInRoot().top
    val bTopAlpha = composeRule.onNodeWithTag("home_journal_card_$journalId").getUnclippedBoundsInRoot().top
    assertTrue("Alpha must appear before Beta Journal in A-Z sort", aTopAlpha < bTopAlpha)

    // 5. Switch to Notes tab: only Notes visible (no Journals, no Affirmations)
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("filter_chip_notes"))
    composeRule.onNodeWithTag("filter_chip_notes").performClick()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("note_card_$noteAlphaId").fetchSemanticsNodes().isNotEmpty() &&
        composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isEmpty() &&
        composeRule.onAllNodesWithTag("note_card_$affirmationId").fetchSemanticsNodes().isEmpty()
    }
    composeRule.onNodeWithTag("note_card_$noteAlphaId").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("note_card_$affirmationId").fetchSemanticsNodes().isEmpty())

    // 6. Switch to Journals tab and toggle Grid view independently
    composeRule.onNodeWithTag("filter_chip_journals").performClick()
    waitUntilCondition {
      composeRule
        .onAllNodesWithText(context.getString(R.string.search_journals_placeholder))
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_journal_card_$journalId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_view_mode_toggle"))
    composeRule.onNodeWithTag("home_view_mode_toggle").performClick()
    composeRule.waitForIdle()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("home_grid_journal_card_$journalId").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_grid_journal_card_$journalId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_grid_journal_spine_$journalId", useUnmergedTree = true).assertIsDisplayed()

    // Switch to Favourites tab: remains LIST (independent view mode) and shows favourite Note, Journal, & Affirmation
    composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("filter_chip_favourites"))
    composeRule.onNodeWithTag("filter_chip_favourites").performClick()
    composeRule.waitForIdle()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("home_list_content").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("home_list_content").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteAlphaId"))
    composeRule.onNodeWithTag("note_card_$noteAlphaId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_journal_card_$journalId").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$affirmationId"))
    composeRule.onNodeWithTag("note_card_$affirmationId").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("note_card_$noteZebraId").fetchSemanticsNodes().isEmpty())

    // Switch back to Journals tab: still GRID
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("filter_chip_journals"))
    composeRule.onNodeWithTag("filter_chip_journals").performClick()
    composeRule.waitForIdle()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("home_grid_content").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_grid_journal_card_$journalId").assertIsDisplayed()

    // 7. Affirmations tab: only saved Affirmations, Daily Affirmation preserved
    composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("filter_chip_affirmations"))
    composeRule.onNodeWithTag("filter_chip_affirmations").performClick()
    composeRule.waitForIdle()
    waitUntilCondition {
      composeRule.onAllNodesWithTag("home_list_content").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("collapsible_affirmation_header").assertIsDisplayed()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$affirmationId"))
    composeRule.onNodeWithTag("note_card_$affirmationId").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("note_card_$noteAlphaId").fetchSemanticsNodes().isEmpty())

    // 8. Search within selected collection (Notes only should NOT return Journals)
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("filter_chip_notes"))
    composeRule.onNodeWithTag("filter_chip_notes").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("search_notes_input").performTextInput("Beta")
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithTag("search_notes_input").performTextClearance()

    // Back to All -> search "Beta" finds the journal
    composeRule.onNodeWithTag("filter_chip_all").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("search_notes_input").performTextInput("Beta")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_journal_card_$journalId"))
    composeRule.onNodeWithTag("home_journal_card_$journalId").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("note_card_$noteAlphaId").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithTag("clear_search_button").performClick()
    composeRule.waitForIdle()

    // 9. Preferences persistence across recreated ViewModel
    val restoredVm =
      NotesViewModel(
        noteRepository = container.noteRepository,
        preferencesRepository = container.preferencesRepository,
        journalRepository = container.journalRepository,
        securityManager = container.securityManager,
      )
    val savedSort = runBlocking { container.preferencesRepository.homeSortOrder.first() }
    val savedJournalsMode =
      runBlocking { container.preferencesRepository.observeHomeViewMode(NoteFilter.JOURNALS).first() }
    val savedNotesMode =
      runBlocking { container.preferencesRepository.observeHomeViewMode(NoteFilter.NOTES).first() }
    assertEquals(HomeSortOrder.ALPHABETICAL, savedSort)
    assertEquals(JournalLibraryViewMode.GRID, savedJournalsMode)
    assertEquals(JournalLibraryViewMode.LIST, savedNotesMode)
    assertNotNull(restoredVm)

    // 10. Expandable FAB -> Journal navigates cleanly to JournalLibraryScreen
    composeRule.onNodeWithTag("new_note_fab").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fab_menu_journal").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("journal_library_back_button").assertIsDisplayed()
    } finally {
      runBlocking {
        listOf(noteAlphaId, noteZebraId, affirmationId).filter { it > 0L }.forEach {
          runCatching { container.noteRepository.deleteNote(it) }
        }
        if (journalId > 0L) {
          runCatching { container.journalRepository.deleteJournal(journalId) }
        }
        container.preferencesRepository.setHomeSortOrder(HomeSortOrder.NEWEST_FIRST)
        NoteFilter.entries.forEach {
          container.preferencesRepository.setHomeViewMode(it, JournalLibraryViewMode.GRID)
        }
      }
    }
  }

  @Test
  fun `protected note wallpaper and protected journal cover keep images behind blurred PROTECTED overlay, hide secrets from UI and search, and restore crisp images on unlock`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    val tempFiles = mutableListOf<File>()
    var createdNoteId = 0L
    var createdJournalId = 0L
    var savedNoteWp: String? = null
    var savedJournalCov: String? = null

    try {
      runBlocking {
        container.preferencesRepository.setHomeSortOrder(HomeSortOrder.NEWEST_FIRST)
        NoteFilter.entries.forEach {
          container.preferencesRepository.setHomeViewMode(it, JournalLibraryViewMode.LIST)
        }
      }
      val srcNoteImg = createSampleImage(context.cacheDir, "note_wp_${System.nanoTime()}.png").also {
        tempFiles.add(it)
      }
      val srcJournalImg = createSampleImage(context.cacheDir, "journal_cov_${System.nanoTime()}.png").also {
        tempFiles.add(it)
      }
      val indigoColor = JournalSpinePalette.swatches.first { it.family == SpineColorFamily.BLUE }.argb

      var noteId = 0L
      var journalId = 0L

      runBlocking {
        noteId =
          container.noteRepository
            .createNote(
              title = "Top Secret Vault Note",
              content = "Confidential passphrase apricot-sunset",
              isFavourite = true,
            )
            .getOrThrow()
        createdNoteId = noteId
        val savedNoteWallpaper =
          LocalImageStorageHelper.saveNoteWallpaperFromUri(context, noteId, Uri.fromFile(srcNoteImg))
            .getOrThrow()
        savedNoteWp = savedNoteWallpaper
        container.noteRepository.updateWallpaperPath(noteId, savedNoteWallpaper).getOrThrow()

        journalId = container.journalRepository.createJournal("Secret Expedition Diary").getOrThrow()
        createdJournalId = journalId
        val page = container.journalRepository.getPagesForJournalOnce(journalId).getOrThrow().first()
        container.journalRepository.updatePage(
          page.copy(title = "Camp 4", content = "Private coordinates 48.85")
        ).getOrThrow()
        val savedJournalCover =
          LocalImageStorageHelper.saveJournalCoverFromUri(context, journalId, Uri.fromFile(srcJournalImg))
            .getOrThrow()
        savedJournalCov = savedJournalCover
        container.journalRepository.updateCoverImagePath(journalId, savedJournalCover).getOrThrow()
        container.journalRepository.updateSpineColor(journalId, indigoColor).getOrThrow()

        container.securityManager.protectNote(noteId, PrimaryAuthMethod.PIN, "2468").getOrThrow()
        container.securityManager.protectJournal(journalId, PrimaryAuthMethod.PIN, "2468").getOrThrow()
        container.securityManager.lockAll()
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("note_card_$noteId"))
      waitUntilCondition {
        composeRule
          .onAllNodesWithTag("note_list_wallpaper_image_$noteId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty() &&
          composeRule
            .onAllNodesWithTag("note_list_protected_overlay_$noteId", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }

      // Locked List view: blurred previews + PROTECTED overlays shown; zero secret text leaked
      composeRule
        .onNodeWithTag("note_list_wallpaper_image_$noteId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("note_list_protected_overlay_$noteId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("note_protected_label_$noteId", useUnmergedTree = true)
        .assertIsDisplayed()

      composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_journal_card_$journalId"))
      waitUntilCondition {
        composeRule
          .onAllNodesWithTag("home_journal_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty() &&
          composeRule
            .onAllNodesWithTag("home_journal_protected_overlay_$journalId", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeRule
        .onNodeWithTag("home_journal_cover_image_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("home_journal_spine_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("home_journal_protected_overlay_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("home_journal_protected_label_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()

      assertTrue(composeRule.onAllNodesWithText("Top Secret Vault Note").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithText("Confidential passphrase apricot-sunset").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithText("Secret Expedition Diary").fetchSemanticsNodes().isEmpty())

      // Search must NEVER leak protected titles or body text
      composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("search_notes_input"))
      composeRule.onNodeWithTag("search_notes_input").performTextInput("apricot-sunset")
      waitUntilCondition {
        composeRule.onAllNodesWithTag("note_card_$noteId").fetchSemanticsNodes().isEmpty()
      }
      assertTrue(composeRule.onAllNodesWithTag("note_card_$noteId").fetchSemanticsNodes().isEmpty())
      composeRule.onNodeWithTag("clear_search_button").performClick()

      composeRule.onNodeWithTag("search_notes_input").performTextInput("Expedition")
      waitUntilCondition {
        composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isEmpty()
      }
      assertTrue(composeRule.onAllNodesWithTag("home_journal_card_$journalId").fetchSemanticsNodes().isEmpty())
      composeRule.onNodeWithTag("clear_search_button").performClick()

      // Switch to Grid view: both protected Note and protected Journal preserve wallpaper/cover + blurred PROTECTED overlay
      composeRule.onNodeWithTag("home_list_content").performScrollToNode(hasTestTag("home_view_mode_toggle"))
      composeRule.onNodeWithTag("home_view_mode_toggle").performClick()
      composeRule.waitForIdle()
      waitUntilCondition {
        composeRule.onAllNodesWithTag("home_grid_content").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_note_card_$noteId"))
      waitUntilCondition {
        composeRule
          .onAllNodesWithTag("home_grid_note_wallpaper_$noteId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty() &&
          composeRule
            .onAllNodesWithTag("home_grid_note_protected_label_$noteId", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeRule
        .onNodeWithTag("home_grid_note_wallpaper_$noteId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("home_grid_note_protected_label_$noteId", useUnmergedTree = true)
        .assertIsDisplayed()

      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_journal_card_$journalId"))
      waitUntilCondition {
        composeRule
          .onAllNodesWithTag("home_grid_journal_cover_image_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty() &&
          composeRule
            .onAllNodesWithTag("home_grid_journal_protected_label_$journalId", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("home_grid_journal_cover_image_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule
        .onNodeWithTag("home_grid_journal_protected_label_$journalId", useUnmergedTree = true)
        .assertIsDisplayed()

      // Unlocking in session restores decrypted titles and removes locked overlay
      runBlocking {
        container.securityManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "2468")
        container.securityManager.unlockWithCredential(ProtectedScope.JOURNAL, journalId, "2468")
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_note_card_$noteId"))
      waitUntilCondition {
        composeRule.onAllNodesWithText("Top Secret Vault Note").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("Top Secret Vault Note").assertIsDisplayed()
      composeRule.onNodeWithTag("home_grid_content").performScrollToNode(hasTestTag("home_grid_journal_card_$journalId"))
      composeRule.onNodeWithText("Secret Expedition Diary").assertIsDisplayed()
      assertTrue(
        composeRule
          .onAllNodesWithTag("home_grid_note_protected_label_$noteId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isEmpty()
      )
      assertTrue(
        composeRule
          .onAllNodesWithTag("home_grid_journal_protected_label_$journalId", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isEmpty()
      )
    } finally {
      runBlocking {
        container.securityManager.lockAll()
        if (createdNoteId > 0L) {
          runCatching { container.noteRepository.deleteNote(createdNoteId) }
        }
        if (createdJournalId > 0L) {
          runCatching { container.journalRepository.deleteJournal(createdJournalId) }
        }
        LocalImageStorageHelper.deleteNoteWallpaperFile(savedNoteWp)
        LocalImageStorageHelper.deleteJournalCoverFile(savedJournalCov)
        NoteFilter.entries.forEach {
          container.preferencesRepository.setHomeViewMode(it, JournalLibraryViewMode.GRID)
        }
      }
      tempFiles.forEach { it.delete() }
    }
  }

  @Test
  fun `NoteEditorViewModel persists and cleans up note wallpapers and v4 to v5 migration preserves schema safely`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = (composeRule.activity.application as MandMsApplication).container
      val srcWp = createSampleImage(context.cacheDir, "editor_wp_${System.nanoTime()}.png")
      var createdNoteId = 0L
      var savedWpPath: String? = null
      try {
        val id = container.noteRepository.createNote("Editor Wallpaper Note", "Quiet morning").getOrThrow()
        createdNoteId = id
        val editorVm =
          NoteEditorViewModel(
            initialNoteId = id,
            initialAsAffirmation = false,
            noteRepository = container.noteRepository,
            preferencesRepository = container.preferencesRepository,
            securityManager = container.securityManager,
          )
        waitUntilCondition { editorVm.uiState.value.isLoaded }
        editorVm.importWallpaperImage(context, Uri.fromFile(srcWp))
        waitUntilCondition { editorVm.uiState.value.wallpaperPath != null }

        val wpPath = editorVm.uiState.value.wallpaperPath!!
        assertTrue(File(wpPath).exists())

        // Editing text must preserve wallpaperPath
        editorVm.onContentChange("Updated evening thought")
        editorVm.flushSave()
        val savedNote = container.noteRepository.getNoteById(id).getOrThrow()!!
        assertEquals(wpPath, savedNote.wallpaperPath)

        // Protecting note preserves wallpaperPath
        container.securityManager.protectNote(id, PrimaryAuthMethod.PIN, "1234").getOrThrow()
        val protectedNote = container.noteRepository.getNoteById(id).getOrThrow()!!
        assertEquals(wpPath, protectedNote.wallpaperPath)

        // Room MIGRATION_4_5 preserves existing rows with null wallpaperPath and isFavourite=0
        val dbFile = context.getDatabasePath("test_v4_to_v5_${System.nanoTime()}.db")
        val helper =
          FrameworkSQLiteOpenHelperFactory()
            .create(
              SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(
                  object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                      db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS notes (
                          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                          title TEXT NOT NULL,
                          content TEXT NOT NULL,
                          createdAt INTEGER NOT NULL,
                          updatedAt INTEGER NOT NULL,
                          isFavourite INTEGER NOT NULL DEFAULT 0,
                          isDailyAffirmation INTEGER NOT NULL DEFAULT 0
                        )
                        """.trimIndent()
                      )
                      AppDatabase.MIGRATION_1_2.migrate(db)
                      AppDatabase.MIGRATION_2_3.migrate(db)
                      AppDatabase.MIGRATION_3_4.migrate(db)
                      db.execSQL(
                        "INSERT INTO notes (id, title, content, createdAt, updatedAt, isFavourite, isDailyAffirmation, isProtected, encryptedTitle, encryptedContent, encryptionVersion) VALUES (50, 'V4 Note', 'Legacy body', 1000, 2000, 1, 0, 0, NULL, NULL, 0)"
                      )
                      db.execSQL(
                        "INSERT INTO journals (id, title, coverImagePath, isProtected, encryptedMetadata, encryptionVersion, lastOpenedPageId, journalType, spineColorArgb, createdAt, updatedAt) VALUES (60, 'V4 Journal', NULL, 0, NULL, 0, NULL, 'TEXT', NULL, 1000, 2000)"
                      )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                  }
                )
                .build()
            )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb =
          Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
        try {
          val n = migratedDb.noteDao().getNoteById(50L)!!
          val j = migratedDb.journalDao().getJournalById(60L)!!
          assertEquals("V4 Note", n.title)
          assertEquals(null, n.wallpaperPath)
          assertEquals("V4 Journal", j.title)
          assertFalse(j.isFavourite)
        } finally {
          migratedDb.close()
          dbFile.delete()
        }

        // Backup codec round-trip for new home sort & per-filter view modes
        val prefsPayload =
          BackupPreferencesPayload(
            themeMode = "LIGHT",
            appFontFamily = "SERIF",
            transparentWallpaperFileName = null,
            transparentWallpaperVersion = 0L,
            selectedAffirmationId = null,
            lastOpenedJournalId = null,
            journalLibraryViewMode = "LIST",
            homeSortOrder = HomeSortOrder.ALPHABETICAL.name,
            homeViewModes = mapOf(NoteFilter.JOURNALS.name to JournalLibraryViewMode.GRID.name),
            widgetDefaultsColorPreset = "WHITE",
            widgetDefaultsCustomColorArgb = -1,
            widgetDefaultsTextSizeSp = 17f,
            widgetDefaultsFontFamily = "SERIF",
            widgetDefaultsLayoutPreset = "DEFAULT",
            widgetDefaultsAppearanceMode = "NO_BACKGROUND",
          )
        val payload =
          BackupPayloadData(
            notes = listOf(protectedNote),
            journals = emptyList(),
            pages = emptyList(),
            audioAttachments = emptyList(),
            protectedRecords = emptyList(),
            preferences = prefsPayload,
            coverFileMapByJournalId = emptyMap(),
            audioFileMapByAttachmentId = emptyMap(),
            wallpaperArchivePath = null,
            noteWallpaperMapByNoteId = mapOf(protectedNote.id to "note_wallpapers/n_$id.jpg"),
          )
        val decoded = BackupJsonCodec.decodePayload(BackupJsonCodec.encodePayload(payload, emptyMap()))
        assertEquals(HomeSortOrder.ALPHABETICAL.name, decoded.payload.preferences.homeSortOrder)
        assertEquals(
          JournalLibraryViewMode.GRID.name,
          decoded.payload.preferences.homeViewModes[NoteFilter.JOURNALS.name],
        )
        assertEquals(
          "note_wallpapers/n_$id.jpg",
          decoded.payload.noteWallpaperMapByNoteId[protectedNote.id],
        )
      } finally {
        if (createdNoteId > 0L) {
          runCatching { container.noteRepository.deleteNote(createdNoteId) }
        }
        LocalImageStorageHelper.deleteNoteWallpaperFile(savedWpPath)
        srcWp.delete()
      }
      Unit
    }

  @Test
  fun `dynamic home filters, protected item visibility, undo retention, context search placeholders, and minimalist empty state work end to end`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    var noteId = 0L
    var journalId = 0L
    var affirmationId = 0L

    try {
      // Ensure clean DB baseline for this test (no stray notes/journals/favourites)
      runBlocking {
        val existingNotes = container.noteRepository.observeNotes(NoteFilter.ALL, "").first()
        existingNotes.forEach { container.noteRepository.deleteNote(it.id) }
        val existingJournals = container.journalRepository.observeJournalSummaries().first()
        existingJournals.forEach { container.journalRepository.deleteJournal(it.journal.id) }
      }

      composeRule.waitForIdle()
      waitUntilCondition {
        composeRule.onAllNodesWithTag("home_empty_state").fetchSemanticsNodes().isNotEmpty()
      }

      // 1. Empty state: only All and Affirmations visible; no large writing desk illustration
      composeRule.onNodeWithTag("filter_chip_all").assertIsDisplayed()
      composeRule.onNodeWithTag("filter_chip_affirmations").assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithTag("filter_chip_notes").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithTag("filter_chip_journals").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithTag("filter_chip_favourites").fetchSemanticsNodes().isEmpty())
      composeRule.onNodeWithTag("home_empty_state").assertIsDisplayed()
      composeRule.onNodeWithText(context.getString(R.string.empty_all_title)).assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithText("Quiet writing desk illustration").fetchSemanticsNodes().isEmpty())
      composeRule.onNodeWithText(context.getString(R.string.search_all_placeholder)).assertIsDisplayed()

      // Switch to Affirmations while empty -> context-aware placeholder updates cleanly
      composeRule.onNodeWithTag("filter_chip_affirmations").performClick()
      waitUntilCondition {
        composeRule
          .onAllNodesWithText(context.getString(R.string.search_affirmations_placeholder))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithText(context.getString(R.string.search_affirmations_placeholder)).assertIsDisplayed()
      composeRule.onNodeWithTag("filter_chip_all").performClick()
      waitUntilCondition {
        composeRule
          .onAllNodesWithText(context.getString(R.string.search_all_placeholder))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }

      // 2. Adding a Note reveals Notes; Journal reveals Journals; Favourite reveals Favourites; Affirmation alone does not reveal Notes
      runBlocking {
        affirmationId =
          container.noteRepository
            .createNote("Morning Affirmation", "I move steadily.", isFavourite = false, isDailyAffirmation = true)
            .getOrThrow()
      }
      waitUntilCondition {
        composeRule.onAllNodesWithTag("note_card_$affirmationId").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(composeRule.onAllNodesWithTag("filter_chip_notes").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithTag("filter_chip_favourites").fetchSemanticsNodes().isEmpty())

      runBlocking {
        noteId =
          container.noteRepository
            .createNote("Locked Thought", "Secret note text", isFavourite = true, isDailyAffirmation = false)
            .getOrThrow()
        journalId = container.journalRepository.createJournal("Locked Diary").getOrThrow()
        container.securityManager.protectNote(noteId, PrimaryAuthMethod.PIN, "1234").getOrThrow()
        container.securityManager.protectJournal(journalId, PrimaryAuthMethod.PIN, "1234").getOrThrow()
        container.securityManager.lockAll()
      }

      waitUntilCondition {
        composeRule.onAllNodesWithTag("filter_chip_notes").fetchSemanticsNodes().isNotEmpty() &&
          composeRule.onAllNodesWithTag("filter_chip_journals").fetchSemanticsNodes().isNotEmpty() &&
          composeRule.onAllNodesWithTag("filter_chip_favourites").fetchSemanticsNodes().isNotEmpty()
      }

      // 3. Protected Note / Journal still count toward chip availability and each filter updates search placeholder
      composeRule.onNodeWithTag("filter_chip_notes").performClick()
      waitUntilCondition {
        composeRule
          .onAllNodesWithText(context.getString(R.string.search_notes_placeholder))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithText(context.getString(R.string.search_notes_placeholder)).assertIsDisplayed()

      composeRule.onNodeWithTag("filter_chip_journals").performClick()
      waitUntilCondition {
        composeRule
          .onAllNodesWithText(context.getString(R.string.search_journals_placeholder))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithText(context.getString(R.string.search_journals_placeholder)).assertIsDisplayed()

      composeRule.onNodeWithTag("filter_chip_favourites").performClick()
      waitUntilCondition {
        composeRule
          .onAllNodesWithText(context.getString(R.string.search_favourites_placeholder))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithText(context.getString(R.string.search_favourites_placeholder)).assertIsDisplayed()

      // 4. Unfavouriting the only favourite hides Favourites and resets active filter to All
      runBlocking { container.noteRepository.toggleFavourite(noteId, false).getOrThrow() }
      waitUntilCondition {
        composeRule.onAllNodesWithTag("filter_chip_favourites").fetchSemanticsNodes().isEmpty() &&
          composeRule
            .onAllNodesWithText(context.getString(R.string.search_all_placeholder))
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeRule.onNodeWithText(context.getString(R.string.search_all_placeholder)).assertIsDisplayed()

      // 5. Temporary deletion keeps category chip visible until committed; Undo restores item; permanent commit hides chip & falls back to All
      val controlledUndoManager = com.example.data.repository.PendingDeletionManager(undoDurationMs = 150L)
      val vm =
        NotesViewModel(
          noteRepository = container.noteRepository,
          preferencesRepository = container.preferencesRepository,
          pendingDeletionManager = controlledUndoManager,
          journalRepository = container.journalRepository,
          securityManager = container.securityManager,
        )
      val vmCollectorJob =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch {
          vm.uiState.collect {}
        }
      try {
        vm.onFilterSelected(NoteFilter.NOTES)
        waitUntilCondition {
          val s = vm.uiState.value as? NotesUiState.Success
          s != null && s.selectedFilter == NoteFilter.NOTES
        }
        val initialState = vm.uiState.value as NotesUiState.Success
        assertTrue(NoteFilter.NOTES in initialState.availableFilters)

        // Schedule temp deletion -> Notes chip must remain during undo window, while item is hidden
        vm.deleteNote(noteId)
        waitUntilCondition {
          val s = vm.uiState.value as? NotesUiState.Success
          s != null && s.activeUndoEvent != null && s.items.isEmpty()
        }
        val duringUndoState = vm.uiState.value as NotesUiState.Success
        assertTrue(
          "Notes chip must stay visible during undo window",
          NoteFilter.NOTES in duringUndoState.availableFilters,
        )

        // Undo restores the note cleanly
        vm.undoPendingDelete()
        waitUntilCondition {
          val s = vm.uiState.value as? NotesUiState.Success
          s != null && s.activeUndoEvent == null && s.items.any { item -> item.itemId == noteId }
        }
        val afterUndoState = vm.uiState.value as NotesUiState.Success
        assertTrue(NoteFilter.NOTES in afterUndoState.availableFilters)

        // Delete again and wait for commit -> Notes chip disappears and selectedFilter resets to ALL
        vm.deleteNote(noteId)
        noteId = 0L
        waitUntilCondition {
          val s = vm.uiState.value as? NotesUiState.Success
          s != null && s.activeUndoEvent == null && NoteFilter.NOTES !in s.availableFilters
        }
        val afterCommitState = vm.uiState.value as NotesUiState.Success
        assertEquals(NoteFilter.ALL, afterCommitState.selectedFilter)
      } finally {
        vmCollectorJob.cancel()
      }
    } finally {
      runBlocking {
        container.securityManager.lockAll()
        listOf(noteId, affirmationId).filter { it > 0L }.forEach {
          runCatching { container.noteRepository.deleteNote(it) }
        }
        if (journalId > 0L) {
          runCatching { container.journalRepository.deleteJournal(journalId) }
        }
      }
    }
  }
}
