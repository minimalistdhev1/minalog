package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.JournalEntity
import com.example.data.local.JournalSummaryRow
import com.example.data.local.NoteEntity
import com.example.data.preferences.WidgetSourceMode
import com.example.data.repository.NoteFilter
import com.example.data.repository.RoomJournalRepository
import com.example.data.repository.RoomNoteRepository
import com.example.data.repository.TrashCleanupManager
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.MandMsTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrashAndRetentionTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var db: AppDatabase
  private lateinit var noteRepo: RoomNoteRepository
  private lateinit var journalRepo: RoomJournalRepository
  private lateinit var cleanupManager: TrashCleanupManager

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    noteRepo = RoomNoteRepository(db.noteDao())
    journalRepo = RoomJournalRepository(db.journalDao())
    cleanupManager = TrashCleanupManager(noteRepo, journalRepo)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun softDeleteAndRestore_hidesFromActiveSearchAndWidgetsThenPreservesLockAndFields() = runBlocking {
    val noteId = noteRepo.createNote("Secret Diary", "Hidden body", isFavourite = true, isDailyAffirmation = false).getOrThrow()
    val affId = noteRepo.createNote("", "I am calm", isFavourite = false, isDailyAffirmation = true).getOrThrow()
    val journalId = journalRepo.createJournal("Travel Log").getOrThrow()
    journalRepo.updateJournal(
      journalRepo.getJournalById(journalId).getOrThrow()!!.copy(isProtected = true)
    )

    val now = 1_700_000_000_000L
    noteRepo.moveNoteToTrash(noteId, now).getOrThrow()
    noteRepo.moveNoteToTrash(affId, now).getOrThrow()
    journalRepo.moveJournalToTrash(journalId, now).getOrThrow()

    assertTrue(noteRepo.observeNotes(NoteFilter.ALL, "").first().isEmpty())
    assertTrue(noteRepo.observeNotes(NoteFilter.ALL, "Secret").first().isEmpty())
    assertTrue(journalRepo.observeJournalSummaries().first().isEmpty())
    assertNull(noteRepo.getWidgetContent(WidgetSourceMode.DAILY_AFFIRMATION, selectedAffirmationId = affId).getOrNull())

    assertEquals(2, noteRepo.observeTrashedNotes().first().size)
    assertEquals(1, journalRepo.observeTrashedJournalSummaries().first().size)

    // Restore keeps fields and lock state intact
    noteRepo.restoreNoteFromTrash(noteId).getOrThrow()
    journalRepo.restoreJournalFromTrash(journalId).getOrThrow()

    val restoredNote = noteRepo.getNoteById(noteId).getOrThrow()
    assertNotNull(restoredNote)
    assertNull(restoredNote!!.deletedAt)
    assertEquals("Secret Diary", restoredNote.title)
    assertTrue(restoredNote.isFavourite)

    val restoredJournal = journalRepo.getJournalById(journalId).getOrThrow()
    assertNotNull(restoredJournal)
    assertNull(restoredJournal!!.deletedAt)
    assertTrue(restoredJournal.isProtected)
  }

  @Test
  fun retentionMathAndPurgeExpiredItems_removesOnlyExpiredTrashedItems() = runBlocking {
    val dayMs = java.util.concurrent.TimeUnit.DAYS.toMillis(1)
    val now = 100L * dayMs
    val expiredAt = now - 31L * dayMs
    val recentAt = now - 5L * dayMs

    assertEquals(25, TrashCleanupManager.remainingDays(recentAt, now))
    assertEquals(0, TrashCleanupManager.remainingDays(expiredAt, now))
    assertFalse(TrashCleanupManager.isExpired(recentAt, now))
    assertTrue(TrashCleanupManager.isExpired(expiredAt, now))

    val activeNoteId = noteRepo.createNote("Active", "Keep me").getOrThrow()
    val recentTrashNoteId = noteRepo.createNote("Recent", "Still recoverable").getOrThrow()
    val expiredTrashNoteId = noteRepo.createNote("Old", "Purge me").getOrThrow()
    val expiredJournalId = journalRepo.createJournal("Old Journal").getOrThrow()

    noteRepo.moveNoteToTrash(recentTrashNoteId, recentAt)
    noteRepo.moveNoteToTrash(expiredTrashNoteId, expiredAt)
    journalRepo.moveJournalToTrash(expiredJournalId, expiredAt)

    val purgedCount = cleanupManager.purgeExpiredItems(now).getOrThrow()
    assertEquals(2, purgedCount)

    assertNotNull(noteRepo.getNoteById(activeNoteId).getOrThrow())
    assertNotNull(noteRepo.getNoteById(recentTrashNoteId).getOrThrow())
    assertNull(noteRepo.getNoteById(expiredTrashNoteId).getOrThrow())
    assertNull(journalRepo.getJournalById(expiredJournalId).getOrThrow())
  }

  @Test
  fun trashScreen_hidesLockedItemTitlesAndContents() {
    val lockedNote =
      NoteEntity(
        id = 10L,
        title = "TOP_SECRET_TITLE",
        content = "TOP_SECRET_BODY",
        isProtected = true,
        deletedAt = System.currentTimeMillis(),
      )
    val lockedJournal =
      JournalSummaryRow(
        journal =
          JournalEntity(
            id = 20L,
            title = "PRIVATE_JOURNAL_NAME",
            isProtected = true,
            deletedAt = System.currentTimeMillis(),
            createdAt = 1L,
            updatedAt = 1L,
          ),
        pageCount = 2,
        audioCount = 0,
      )

    composeTestRule.setContent {
      MandMsTheme {
        TrashScreen(
          trashedNotes = listOf(lockedNote),
          trashedJournals = listOf(lockedJournal),
          onNavigateBack = {},
          onRestoreNote = {},
          onPermanentlyDeleteNote = {},
          onRestoreJournal = {},
          onPermanentlyDeleteJournal = {},
          onEmptyTrash = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Locked Note").assertIsDisplayed()
    composeTestRule.onNodeWithText("Locked Journal").assertIsDisplayed()
    composeTestRule.onNodeWithText("TOP_SECRET_TITLE", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("PRIVATE_JOURNAL_NAME", substring = true).assertDoesNotExist()
  }
}
