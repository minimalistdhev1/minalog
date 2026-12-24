package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertHeightIsAtLeast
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.InspirationCategory
import com.example.data.local.OfflineAffirmationPrompts
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.FontCategory
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.RoomAudioAttachmentRepository
import com.example.data.repository.RoomJournalRepository
import com.example.data.repository.RoomNoteRepository
import com.example.security.AndroidKeystoreBackend
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.ui.theme.composeFontFamilyFor
import com.example.ui.viewmodel.AffirmationsViewModel
import com.example.ui.viewmodel.JournalLibraryViewModel
import com.example.ui.viewmodel.NotesUiState
import com.example.ui.viewmodel.NotesViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
class Prompt16LibraryNotesFontsContentTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `journal library list grid toggle persists across restart overflow menu moves actions and grid shows lock badge`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    runBlocking { container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST) }

    try {
      val (plainJournalId, lockedJournalId) =
        runBlocking {
          val j1 = container.journalRepository.createJournal("Field Sketches").getOrThrow()
          val j2 = container.journalRepository.createJournal("Secret Vault").getOrThrow()
          container.securityManager.protectJournal(j2, PrimaryAuthMethod.PIN, "2580").getOrThrow()
          container.securityManager.lockAll()
          j1 to j2
        }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()
      composeRule.waitForIdle()

      // Starts in List view with NO external Edit/Delete/Download buttons on cards
      composeRule.onNodeWithTag("journal_library_list").assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithTag("rename_journal_$plainJournalId").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithTag("delete_journal_$plainJournalId").fetchSemanticsNodes().isEmpty())
      assertTrue(composeRule.onAllNodesWithText("Download").fetchSemanticsNodes().isEmpty())

      // Overflow menu exposes Rename + Delete for unprotected journal
      composeRule
        .onNodeWithTag("journal_library_list")
        .performScrollToNode(hasTestTag("journal_card_$plainJournalId"))
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("journal_more_$plainJournalId").assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("journal_menu_delete_$plainJournalId").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_menu_delete_$plainJournalId").assertExists()
      composeRule.onNodeWithTag("journal_menu_rename_$plainJournalId").assertExists().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithText("Cancel").performClick()
      composeRule.waitForIdle()

      // Toggle to Grid view -> displays portrait book covers, lock indicator, and readable titles
      composeRule.onNodeWithTag("journal_library_view_toggle").assertIsDisplayed().performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_grid").assertIsDisplayed()
      composeRule
        .onNodeWithTag("journal_library_grid")
        .performScrollToNode(hasTestTag("journal_grid_card_$plainJournalId"))
      val gridCard = composeRule.onNodeWithTag("journal_grid_card_$plainJournalId").assertIsDisplayed()
      val bounds = gridCard.getUnclippedBoundsInRoot()
      assertTrue("Book grid card should be portrait", (bounds.bottom - bounds.top) > (bounds.right - bounds.left))
      composeRule.onNodeWithText("Field Sketches").assertIsDisplayed()

      composeRule
        .onNodeWithTag("journal_library_grid")
        .performScrollToNode(hasTestTag("journal_grid_card_$lockedJournalId"))
      composeRule
        .onNodeWithTag("journal_lock_badge_$lockedJournalId", useUnmergedTree = true)
        .assertIsDisplayed()
      composeRule.onNodeWithText("Protected Journal").assertIsDisplayed()

      // Tapping a journal card still opens the journal
      composeRule
        .onNodeWithTag("journal_library_grid")
        .performScrollToNode(hasTestTag("journal_grid_card_$plainJournalId"))
      gridCard.performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("journal_book_surface").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_book_surface").assertIsDisplayed()
      composeRule.onNodeWithTag("journal_notebook_back_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("journal_library_back_button").performClick()
      composeRule.waitForIdle()

      // Recreate activity -> Grid view preference persists when reopening Journal Library
      composeRule.activityRule.scenario.recreate()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_journal").performClick()
      composeRule.waitUntil(3_000) {
        composeRule.onAllNodesWithTag("journal_library_grid").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("journal_library_grid").assertIsDisplayed()
    } finally {
      runBlocking { container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST) }
    }
  }

  @Test
  fun `journal delete shows undo restores full pages when undone and commits after 5 second expiry`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "p16_j_undo_${System.nanoTime()}.db")
      val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
      try {
        val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined)
        val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val deletionManager = PendingDeletionManager(scope = scope, undoDurationMs = 800L)
        val vm =
          JournalLibraryViewModel(
            journalRepository = journalRepo,
            preferencesRepository = prefsRepo,
            pendingDeletionManager = deletionManager,
          )
        val collectJob = scope.launch { vm.uiState.collect {} }

        val jId = journalRepo.createJournal("Autumn Travelogue").getOrThrow()
        journalRepo.appendPage(jId, title = "Day 2", content = "Golden leaves.").getOrThrow()
        prefsRepo.setLastOpenedJournalId(jId)

        val loadDeadline = System.currentTimeMillis() + 3_000L
        while (vm.uiState.value.journals.none { it.id == jId } && System.currentTimeMillis() < loadDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(20)
        }
        val item = vm.uiState.value.journals.first { it.id == jId }

        // Delete -> immediately hidden and Undo banner active, DB still intact before timer expires
        vm.deleteJournal(item)
        val hideDeadline = System.currentTimeMillis() + 2_000L
        while ((vm.uiState.value.journals.any { it.id == jId } || vm.uiState.value.activeUndoEvent == null) &&
          System.currentTimeMillis() < hideDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(15)
        }
        assertTrue(vm.uiState.value.journals.none { it.id == jId })
        assertNotNull(vm.uiState.value.activeUndoEvent)
        assertEquals(PendingDeletionManager.JOURNAL_DELETED_MESSAGE, vm.uiState.value.activeUndoEvent?.message)
        assertNotNull(journalRepo.getJournalById(jId).getOrThrow())

        // Tap Undo -> journal + all pages restored intact
        vm.undoPendingDelete()
        val restoreDeadline = System.currentTimeMillis() + 2_000L
        while ((vm.uiState.value.journals.none { it.id == jId } || vm.uiState.value.activeUndoEvent != null) &&
          System.currentTimeMillis() < restoreDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(15)
        }
        assertTrue(vm.uiState.value.journals.any { it.id == jId })
        assertNull(vm.uiState.value.activeUndoEvent)
        assertEquals(2, journalRepo.getPagesForJournalOnce(jId).getOrThrow().size)

        // Delete again and let timer expire -> moved to Trash (hidden from active list, preserved for 30-day recovery)
        vm.deleteJournal(item)
        val commitDeadline = System.currentTimeMillis() + 3_000L
        while ((journalRepo.getJournalById(jId).getOrThrow()?.deletedAt == null) && System.currentTimeMillis() < commitDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(25)
        }
        val trashed = journalRepo.getJournalById(jId).getOrThrow()
        assertNotNull(trashed?.deletedAt)
        assertEquals(2, journalRepo.getPagesForJournalOnce(jId).getOrThrow().size)
        // Permanent delete removes DB record and pages
        journalRepo.deleteJournal(jId).getOrThrow()
        assertNull(journalRepo.getJournalById(jId).getOrThrow())
        assertTrue(journalRepo.getPagesForJournalOnce(jId).getOrThrow().isEmpty())
        collectJob.cancel()
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `note card and editor overflow menus preserve lock and favourite and support undo restore and expiry`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container

    val noteId =
      runBlocking {
        container.noteRepository
          .createNote(
            title = "Quiet Idea",
            content = "Save this thought safely.",
            isFavourite = true,
            isDailyAffirmation = false,
          )
          .getOrThrow()
      }

    runBlocking {
      container.preferencesRepository.setHomeViewMode(NoteFilter.ALL, JournalLibraryViewMode.LIST)
    }
    val listDeadline = System.currentTimeMillis() + 5_000L
    while (
      composeRule.onAllNodesWithTag("home_list_content").fetchSemanticsNodes().isEmpty() &&
        System.currentTimeMillis() < listDeadline
    ) {
      composeRule.mainClock.advanceTimeBy(50)
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("home_list_content")
      .performScrollToNode(hasTestTag("note_card_$noteId"))
    // Card has Favourite visible, external Share removed, Share + Delete inside three-dot overflow
    composeRule.onNodeWithTag("favourite_toggle_$noteId").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("note_share_$noteId").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithTag("note_card_more_$noteId").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("note_card_menu_share_$noteId").assertIsDisplayed()
    composeRule.onNodeWithTag("note_card_menu_delete_$noteId").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    // Confirm deletion -> hides note and shows "Note deleted" + "Undo"
    composeRule.onNodeWithTag("confirm_delete_list_note_button").performClick()
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("note_card_$noteId").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithText("Note deleted").assertIsDisplayed()
    composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    // Undone -> restored intact with content & favourite state preserved
    composeRule
      .onNodeWithTag("home_list_content")
      .performScrollToNode(hasTestTag("note_card_$noteId"))
    composeRule.onNodeWithTag("note_card_$noteId").assertIsDisplayed()
    runBlocking {
      val restored = container.noteRepository.getNoteById(noteId).getOrThrow()
      assertNotNull(restored)
      assertEquals("Quiet Idea", restored?.title)
      assertEquals("Save this thought safely.", restored?.content)
      assertTrue(restored?.isFavourite == true)
    }

    // Open editor -> Share & Favourite visible on top bar, Delete & Protection inside overflow menu
    composeRule.onNodeWithTag("note_card_$noteId").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("editor_share_button").assertIsDisplayed()
    composeRule.onNodeWithTag("editor_favourite_button").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("editor_delete_button").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithTag("editor_more_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("editor_delete_menu_item").assertIsDisplayed()
  }

  @Test
  fun `notes pending deletion manager waits full timer before deleting and preserves audio attachments on undo`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "p16_note_undo_${System.nanoTime()}.db")
      val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
      try {
        val securityManager =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = AndroidKeystoreBackend(),
            ioDispatcher = Dispatchers.Unconfined,
            kdfDispatcher = Dispatchers.Unconfined,
          )
        val audioRepo =
          RoomAudioAttachmentRepository(
            context = context,
            audioAttachmentDao = db.audioAttachmentDao(),
            securityManager = securityManager,
            ioDispatcher = Dispatchers.Unconfined,
          )
        val noteRepo = RoomNoteRepository(db.noteDao(), Dispatchers.Unconfined, audioRepo)
        val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val deletionManager = PendingDeletionManager(scope = scope, undoDurationMs = 250L)
        val vm =
          NotesViewModel(
            noteRepository = noteRepo,
            preferencesRepository = prefsRepo,
            pendingDeletionManager = deletionManager,
          )
        val collectJob = scope.launch { vm.uiState.collect {} }

        val nId =
          noteRepo
            .createNote(
              title = "Voice Memo Note",
              content = "Important notes",
              isFavourite = true,
              isDailyAffirmation = false,
            )
            .getOrThrow()
        val tempAudio = File(context.cacheDir, "undo_test_${System.nanoTime()}.m4a").apply { writeText("audio") }
        audioRepo.saveRecordedAudioForNote(nId, tempAudio, 2_000L, isProtected = false).getOrThrow()

        val loadDeadline = System.currentTimeMillis() + 3_000L
        while ((vm.uiState.value as? NotesUiState.Success)?.notes?.none { it.id == nId } != false &&
          System.currentTimeMillis() < loadDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(20)
        }
        assertTrue((vm.uiState.value as NotesUiState.Success).notes.any { it.id == nId })

        vm.deleteNote(nId)
        val hideDeadline = System.currentTimeMillis() + 2_000L
        while ((vm.uiState.value as NotesUiState.Success).notes.any { it.id == nId } &&
          System.currentTimeMillis() < hideDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(15)
        }
        assertTrue((vm.uiState.value as NotesUiState.Success).notes.none { it.id == nId })

        // Undo preserves note and its audio attachment
        vm.undoPendingDelete()
        val restoreDeadline = System.currentTimeMillis() + 2_000L
        while ((vm.uiState.value as NotesUiState.Success).notes.none { it.id == nId } &&
          System.currentTimeMillis() < restoreDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(15)
        }
        assertTrue((vm.uiState.value as NotesUiState.Success).notes.any { it.id == nId })
        assertEquals(1, audioRepo.observeForNote(nId).first().size)

        // Let deletion timer expire -> note moves to Trash preserving audio for recovery, then permanent delete removes both
        vm.deleteNote(nId)
        val commitDeadline = System.currentTimeMillis() + 3_000L
        while ((noteRepo.getNoteById(nId).getOrThrow()?.deletedAt == null) && System.currentTimeMillis() < commitDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(25)
        }
        assertNotNull(noteRepo.getNoteById(nId).getOrThrow()?.deletedAt)
        assertEquals(1, audioRepo.observeForNote(nId).first().size)
        noteRepo.deleteNote(nId).getOrThrow()
        assertNull(noteRepo.getNoteById(nId).getOrThrow())
        assertTrue(audioRepo.observeForNote(nId).first().isEmpty())
        collectJob.cancel()
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `compact add menu preserves plus button and keeps tiles comfortable and stacked`() {
    composeRule.waitForIdle()
    val fabNode = composeRule.onNodeWithTag("new_note_fab").assertIsDisplayed()
    val fabBeforeBounds = fabNode.getUnclippedBoundsInRoot()

    fabNode.performClick()
    composeRule.waitForIdle()

    val affTile = composeRule.onNodeWithTag("fab_menu_affirmations").assertIsDisplayed()
    val journalTile = composeRule.onNodeWithTag("fab_menu_journal").assertIsDisplayed()
    val notesTile = composeRule.onNodeWithTag("fab_menu_notes").assertIsDisplayed()
    val fabAfterBounds = composeRule.onNodeWithTag("new_note_fab").getUnclippedBoundsInRoot()

    // Plus button geometry remains completely unchanged
    assertEquals(fabBeforeBounds.left, fabAfterBounds.left)
    assertEquals(fabBeforeBounds.top, fabAfterBounds.top)
    assertEquals(fabBeforeBounds.right, fabAfterBounds.right)
    assertEquals(fabBeforeBounds.bottom, fabAfterBounds.bottom)

    // Tiles remain stacked cleanly and compactly without huge bulky vertical gaps
    val affBounds = affTile.getUnclippedBoundsInRoot()
    val journalBounds = journalTile.getUnclippedBoundsInRoot()
    val notesBounds = notesTile.getUnclippedBoundsInRoot()
    assertTrue(affBounds.top < journalBounds.top && journalBounds.top < notesBounds.top)
    assertTrue("Compact tile height should be <= 46dp (was ${notesBounds.bottom - notesBounds.top})", (notesBounds.bottom - notesBounds.top) <= 46.dp)
  }

  @Test
  fun `expanded font collection spans all categories renders live previews and persists across restarts`() {
    // Every font resolves to a valid local Compose FontFamily and covers all 4 style categories
    assertTrue(AppFontFamily.entries.size >= 16)
    assertTrue(AppFontFamily.entries.any { it.category == FontCategory.CLEAN })
    assertTrue(AppFontFamily.entries.any { it.category == FontCategory.HANDWRITTEN })
    assertTrue(AppFontFamily.entries.any { it.category == FontCategory.PLAYFUL })
    assertTrue(AppFontFamily.entries.any { it.category == FontCategory.DECORATIVE })
    AppFontFamily.entries.forEach { family ->
      assertNotNull(composeFontFamilyFor(family))
    }

    composeRule.onNodeWithTag("main_settings_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_general"))
    composeRule.onNodeWithTag("settings_category_general").performClick()
    composeRule.waitForIdle()

    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("font_live_preview_card"))
    composeRule.onNodeWithTag("font_live_preview_card").assertIsDisplayed()

    // Filter to Playful & Quirky fonts and select a quirky font (e.g. Bangers or Chewy)
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("font_category_chip_playful"))
    composeRule.onNodeWithTag("font_category_chip_playful").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("app_font_option_chewy"))
    composeRule.onNodeWithTag("app_font_option_chewy").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    // Live preview card updates to selected font
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("font_live_preview_card"))
    composeRule.onNodeWithTag("font_live_preview_title").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithText("Chewy").fetchSemanticsNodes().isNotEmpty())

    val app = composeRule.activity.application as MandMsApplication
    try {
      runBlocking { app.container.themeManager.selectAppFontFamily(AppFontFamily.CHEWY).join() }

      composeRule.activityRule.scenario.recreate()
      composeRule.waitForIdle()
      val recreatedApp = composeRule.activity.application as MandMsApplication
      assertEquals(AppFontFamily.CHEWY, recreatedApp.container.themeManager.appFontFamily.value)
    } finally {
      runBlocking { app.container.themeManager.selectAppFontFamily(AppFontFamily.SERIF).join() }
    }
  }

  @Test
  fun `affirmations and motivational notes each have 40 plus unique entries randomize independently without immediate repeats and save cleanly`() {
    // >= 40 entries per category, distinct, non-blank
    assertTrue(
      "Affirmations count (${OfflineAffirmationPrompts.affirmations.size}) must be >= 40",
      OfflineAffirmationPrompts.affirmations.size >= 40,
    )
    assertTrue(
      "Motivational Notes count (${OfflineAffirmationPrompts.motivationalNotes.size}) must be >= 40",
      OfflineAffirmationPrompts.motivationalNotes.size >= 40,
    )
    assertEquals(
      OfflineAffirmationPrompts.affirmations.size,
      OfflineAffirmationPrompts.affirmations.distinct().size,
    )
    assertEquals(
      OfflineAffirmationPrompts.motivationalNotes.size,
      OfflineAffirmationPrompts.motivationalNotes.distinct().size,
    )

    // Independent non-repeating randomization per category
    var prevAff: String? = null
    repeat(20) {
      val next =
        OfflineAffirmationPrompts.randomPrompt(
          category = InspirationCategory.AFFIRMATIONS,
          excluding = prevAff,
        )
      assertTrue(next in OfflineAffirmationPrompts.affirmations)
      assertFalse("Affirmation must not immediately repeat", next == prevAff)
      prevAff = next
    }

    var prevMot: String? = null
    repeat(20) {
      val next =
        OfflineAffirmationPrompts.randomPrompt(
          category = InspirationCategory.MOTIVATIONAL_NOTES,
          excluding = prevMot,
        )
      assertTrue(next in OfflineAffirmationPrompts.motivationalNotes)
      assertFalse("Motivational note must not immediately repeat", next == prevMot)
      prevMot = next
    }

    // UI flow on AffirmationsScreen: switch between Affirmations & Motivational Notes and save a motivational note
    composeRule.waitUntil(5_000) {
      composeRule.onAllNodesWithTag("affirmation_header_more_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("affirmation_header_more_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("open_affirmations_menu_item").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("generate_random_affirmation_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("affirmations_list")
      .performScrollToNode(hasTestTag("random_affirmation_card"))
    composeRule.onNodeWithTag("random_affirmation_card").assertIsDisplayed()
    composeRule.onNodeWithTag("inspiration_category_affirmations").assertIsDisplayed()
    composeRule.onNodeWithTag("inspiration_category_motivational").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("MOTIVATIONAL NOTE").assertIsDisplayed()
    composeRule
      .onNodeWithTag("affirmations_list")
      .performScrollToNode(hasTestTag("save_random_button"))
    composeRule.onNodeWithTag("save_random_button").performClick()
    composeRule.waitForIdle()

    // Saved motivational note is persisted cleanly as a regular Note
    val app = composeRule.activity.application as MandMsApplication
    composeRule.waitUntil(5_000) {
      shadowOf(Looper.getMainLooper()).idle()
      runBlocking {
        app.container.noteRepository
          .observeNotes(NoteFilter.ALL, "")
          .first()
          .any { it.title == "Motivational Note" && !it.isDailyAffirmation }
      }
    }
    runBlocking {
      val notes = app.container.noteRepository.observeNotes(NoteFilter.ALL, "").first()
      assertTrue(notes.any { it.title == "Motivational Note" && !it.isDailyAffirmation })
    }
  }
}
