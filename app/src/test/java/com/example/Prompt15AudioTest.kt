package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AndroidMediaRecorderController
import com.example.audio.AudioPlaybackSource
import com.example.audio.AudioPlayerController
import com.example.audio.AudioRecorderController
import com.example.audio.AudioStorageHelper
import com.example.audio.InsufficientStorageException
import com.example.audio.PlaybackSnapshot
import com.example.audio.PlaybackState
import com.example.audio.RecordedAudioResult
import com.example.audio.RecordingState
import com.example.audio.RecorderSnapshot
import com.example.data.local.AppDatabase
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.JournalEntity
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetSourceMode
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.RoomAudioAttachmentRepository
import com.example.data.repository.RoomJournalRepository
import com.example.data.repository.RoomNoteRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.KeystoreBackend
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.screens.JournalLibraryScreen
import com.example.ui.screens.JournalNotebookScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.JournalAudioRecordTarget
import com.example.ui.viewmodel.JournalLibraryViewModel
import com.example.ui.viewmodel.JournalNotebookViewModel
import com.example.ui.viewmodel.NoteEditorViewModel
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
class Prompt15AudioTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `room migration 2 to 3 preserves existing journals pages notes and enables audio attachments`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "v2_upgrade_test_${System.nanoTime()}.db")

      val v2Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
      v2Db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS notes (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          title TEXT NOT NULL,
          content TEXT NOT NULL,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL,
          isFavourite INTEGER NOT NULL,
          isDailyAffirmation INTEGER NOT NULL,
          isProtected INTEGER NOT NULL DEFAULT 0,
          encryptedTitle TEXT,
          encryptedContent TEXT,
          encryptionVersion INTEGER NOT NULL DEFAULT 0
        )
        """
          .trimIndent()
      )
      v2Db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS journals (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          title TEXT NOT NULL,
          coverImagePath TEXT,
          isProtected INTEGER NOT NULL DEFAULT 0,
          encryptedMetadata TEXT,
          encryptionVersion INTEGER NOT NULL DEFAULT 0,
          lastOpenedPageId INTEGER,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL
        )
        """
          .trimIndent()
      )
      v2Db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS journal_pages (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          journalId INTEGER NOT NULL,
          pageNumber INTEGER NOT NULL,
          title TEXT NOT NULL,
          content TEXT NOT NULL,
          isProtected INTEGER NOT NULL DEFAULT 0,
          encryptedTitle TEXT,
          encryptedContent TEXT,
          encryptionVersion INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL,
          FOREIGN KEY(journalId) REFERENCES journals(id) ON DELETE CASCADE
        )
        """
          .trimIndent()
      )
      v2Db.execSQL(
        "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId ON journal_pages(journalId)"
      )
      v2Db.execSQL(
        "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId_pageNumber ON journal_pages(journalId, pageNumber)"
      )
      v2Db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS protected_records (
          recordKey TEXT PRIMARY KEY NOT NULL,
          scope TEXT NOT NULL,
          targetId INTEGER NOT NULL,
          authMethod TEXT NOT NULL,
          kdfAlgorithm TEXT NOT NULL,
          kdfSaltBase64 TEXT NOT NULL,
          kdfIterations INTEGER NOT NULL,
          kdfMemoryKiB INTEGER NOT NULL,
          kdfParallelism INTEGER NOT NULL,
          credentialWrappedDekBase64 TEXT NOT NULL,
          biometricEnabled INTEGER NOT NULL DEFAULT 0,
          biometricWrappedDekBase64 TEXT,
          biometricKeyAlias TEXT,
          hardwareBackedReported INTEGER NOT NULL DEFAULT 0,
          failedAttempts INTEGER NOT NULL DEFAULT 0,
          lockoutUntilEpochMs INTEGER NOT NULL DEFAULT 0,
          updatedAt INTEGER NOT NULL
        )
        """
          .trimIndent()
      )
      v2Db.execSQL(
        "INSERT INTO journals (id, title, coverImagePath, isProtected, encryptedMetadata, encryptionVersion, lastOpenedPageId, createdAt, updatedAt) " +
          "VALUES (10, 'Field Notes', NULL, 0, NULL, 0, 100, 1000, 2000)"
      )
      v2Db.execSQL(
        "INSERT INTO journal_pages (id, journalId, pageNumber, title, content, isProtected, encryptedTitle, encryptedContent, encryptionVersion, createdAt, updatedAt) " +
          "VALUES (100, 10, 1, 'Day 1', 'Observed cedar trees.', 0, NULL, NULL, 0, 1000, 2000)"
      )
      v2Db.execSQL(
        "INSERT INTO notes (id, title, content, createdAt, updatedAt, isFavourite, isDailyAffirmation, isProtected, encryptedTitle, encryptedContent, encryptionVersion) " +
          "VALUES (20, 'Existing Note', 'Preserved body.', 1200, 2200, 0, 0, 0, NULL, NULL, 0)"
      )
      v2Db.version = 2
      v2Db.close()

      val migratedDb =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
          .addMigrations(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
          )
          .allowMainThreadQueries()
          .build()
      try {
        val journal = migratedDb.journalDao().getJournalById(10L)
        assertNotNull(journal)
        assertEquals("Field Notes", journal?.title)
        assertEquals(JournalEntity.JOURNAL_TYPE_TEXT, journal?.journalType)

        val pages = migratedDb.journalDao().getPagesForJournalOnce(10L)
        assertEquals(1, pages.size)
        assertEquals("Observed cedar trees.", pages.first().content)

        val note = migratedDb.noteDao().getNoteById(20L)
        assertEquals("Preserved body.", note?.content)

        val insertedId =
          migratedDb
            .audioAttachmentDao()
            .insert(
              AudioAttachmentEntity(
                parentScope = AudioAttachmentEntity.SCOPE_JOURNAL_PAGE,
                parentId = 100L,
                journalId = 10L,
                displayName = "Recording 1",
                filePath = "/tmp/fake.m4a",
                durationMs = 4500L,
                createdAt = 3000L,
                updatedAt = 3000L,
              )
            )
        assertTrue(insertedId > 0L)
        assertEquals(
          1,
          migratedDb.audioAttachmentDao().getForParentOnce(AudioAttachmentEntity.SCOPE_JOURNAL_PAGE, 100L).size,
        )
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }

  @Test
  fun `journal page top right bar audio menu and multiple recordings persist alongside text and new page cancels safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    shadowOf(context.applicationContext as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    val dbFile = File(context.cacheDir, "p15_journal_${System.nanoTime()}.db")
    val db =
      Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()
    val fakeKeystore = InMemoryKeystoreBackend()
    val securityManager =
      ProtectedContentSecurityManager(
        securityDao = db.securityDao(),
        journalDao = db.journalDao(),
        keystoreBackend = fakeKeystore,
        audioAttachmentDao = db.audioAttachmentDao(),
        ioDispatcher = Dispatchers.Unconfined,
        kdfDispatcher = Dispatchers.Unconfined,
      )
    val audioRepo =
      RoomAudioAttachmentRepository(context, db.audioAttachmentDao(), securityManager, Dispatchers.Unconfined)
    val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined, audioRepo)
    val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))

    val journalId = runBlocking {
      val jId = journalRepo.createJournal("Morning Pages").getOrThrow()
      val page1 = journalRepo.getPagesForJournalOnce(jId).getOrThrow().first()
      journalRepo.updatePage(page1.copy(title = "Entry One", content = "Warm tea before sunrise.")).getOrThrow()
      jId
    }

    val recorder = FakeAudioRecorderController(context)
    val player = FakeAudioPlayerController()
    val vm =
      JournalNotebookViewModel(
        journalId = journalId,
        journalRepository = journalRepo,
        preferencesRepository = prefsRepo,
        securityManager = securityManager,
        audioAttachmentRepository = audioRepo,
        recorderController = recorder,
        playerController = player,
        autoSaveDebounceMs = 10L,
      )

    try {
        composeRule.setContent {
          val uiState by vm.uiState.collectAsStateWithLifecycle()
          val recSnap by vm.recorderSnapshot.collectAsStateWithLifecycle()
          val playSnap by vm.playbackSnapshot.collectAsStateWithLifecycle()
          MandMsTheme {
            JournalNotebookScreen(
              uiState = uiState,
              securityManager = securityManager,
              onPageTitleChange = vm::onPageTitleChange,
              onPageContentChange = vm::onPageContentChange,
              onPreviousPage = vm::previousPage,
              onNextPage = vm::nextPage,
              onSelectPage = vm::selectPage,
              onCreateNewPage = vm::createNewPage,
              onRenameJournal = vm::renameJournal,
              onUpdateCoverImage = vm::updateCoverImage,
              onFlushSaveAsync = vm::flushSaveAsync,
              onUnlockWithCredential = vm::unlockWithCredential,
              onPrepareBiometricUnlockCipher = vm::prepareBiometricEnrollmentCipher,
              onUnlockWithBiometricCipher = vm::unlockWithBiometricCipher,
              onPrepareBiometricEnrollCipher = vm::prepareBiometricEnrollmentCipher,
              onProtectJournal = vm::protectJournal,
              onLockNow = vm::lockJournalNow,
              onEnableBiometricAfterUnlock = vm::enableBiometricAfterUnlock,
              onDisableBiometric = vm::disableBiometric,
              onChangeAuthMethod = vm::changeAuthMethod,
              onRemoveProtection = vm::removeProtection,
              onNavigateBack = {},
              onErrorDismissed = vm::clearError,
              recorderSnapshot = recSnap,
              playbackSnapshot = playSnap,
              onStartAudioRecording = vm::startAudioRecording,
              onPauseAudioRecording = vm::pauseAudioRecording,
              onResumeAudioRecording = vm::resumeAudioRecording,
              onStopAndSaveAudioRecording = vm::stopAndSaveAudioRecording,
              onCancelAudioRecording = vm::cancelAudioRecording,
              onTogglePlayPauseAudio = vm::togglePlayPauseAudio,
              onSeekAudio = vm::seekAudio,
              onDeleteAudioAttachment = vm::deleteAudioAttachment,
              onHostStop = vm::onHostStop,
            )
          }
        }

        composeRule.waitUntil(5_000) {
          composeRule.onAllNodesWithTag("journal_audio_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify top-right action order: Audio button -> Lock button -> Three-dot menu
        val audioBounds = composeRule.onNodeWithTag("journal_audio_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val lockBounds = composeRule.onNodeWithTag("journal_protection_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val moreBounds = composeRule.onNodeWithTag("journal_more_options_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(audioBounds.right <= lockBounds.left)
        assertTrue(lockBounds.right <= moreBounds.left)

        // Three-dot menu retains Edit, Wallpaper, Page Management
        composeRule.onNodeWithTag("journal_more_options_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_rename_button").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_cover_button").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_pages_button").assertIsDisplayed()

        // Open audio button menu and tap "Add Audio to This Page" -> save Recording 1
        composeRule.onNodeWithTag("journal_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_audio_this_page_option").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_audio_new_page_option").assertIsDisplayed()

        recorder.nextPayload = "PAGE1_CLIP1".encodeToByteArray()
        recorder.nextDurationMs = 5_200L
        composeRule.onNodeWithTag("journal_audio_this_page_option").performClick()
        composeRule.waitForIdle()

        // Pause then resume active recording via UI buttons before Stop & Save
        composeRule.onNodeWithTag("audio_recorder_pause_button").performClick()
        composeRule.waitForIdle()
        assertEquals(RecordingState.PAUSED, recorder.snapshot.value.state)
        composeRule.onNodeWithTag("audio_recorder_resume_button").performClick()
        composeRule.waitForIdle()
        assertEquals(RecordingState.RECORDING, recorder.snapshot.value.state)

        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()
        composeRule.waitUntil(3_000) {
          Thread.sleep(10)
          vm.uiState.value.currentPageAudio.size == 1
        }

        // Save a second recording onto the SAME page without overwriting text or first clip
        recorder.nextPayload = "PAGE1_CLIP2".encodeToByteArray()
        recorder.nextDurationMs = 8_400L
        composeRule.onNodeWithTag("journal_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_audio_this_page_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()
        composeRule.waitUntil(3_000) { vm.uiState.value.currentPageAudio.size == 2 }

        assertEquals("Warm tea before sunrise.", vm.uiState.value.currentPage?.content)
        composeRule.onNodeWithTag("audio_attachments_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recording 1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recording 2").performScrollTo().assertIsDisplayed()

        // Play, pause, seek, switch clip, and confirm delete on Recording 1
        val clip1 = vm.uiState.value.currentPageAudio[0]
        val clip2 = vm.uiState.value.currentPageAudio[1]
        composeRule.onNodeWithTag("audio_play_pause_${clip1.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(clip1.id, player.snapshot.value.attachmentId)
        assertEquals(PlaybackState.PLAYING, player.snapshot.value.state)

        vm.seekAudio(clip1.id, 2_500L)
        assertEquals(2_500L, player.snapshot.value.positionMs)

        // Switching to clip 2 stops clip 1 cleanly
        composeRule.onNodeWithTag("audio_play_pause_${clip2.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(clip2.id, player.snapshot.value.attachmentId)
        assertEquals(PlaybackState.PLAYING, player.snapshot.value.state)

        // Record on a New Page -> Cancel with Discard Confirmation leaves ZERO stray pages!
        composeRule.onNodeWithTag("journal_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_audio_new_page_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_cancel_button").performClick()
        composeRule.waitForIdle()
        // Active recording must ask confirmation before discarding
        composeRule.onNodeWithTag("audio_discard_confirm_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        runBlocking {
          assertEquals(1, journalRepo.getPagesForJournalOnce(journalId).getOrThrow().size)
        }

        // Record on a New Page -> Stop & Save appends Page 2 & switches to it while preserving Page 1
        recorder.nextPayload = "PAGE2_CLIP1".encodeToByteArray()
        recorder.nextDurationMs = 11_000L
        composeRule.onNodeWithTag("journal_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_audio_new_page_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()

        composeRule.waitUntil(3_000) {
          Thread.sleep(10)
          vm.uiState.value.pages.size == 2 && vm.uiState.value.currentPageIndex == 1
        }
        composeRule.waitUntil(3_000) {
          Thread.sleep(10)
          vm.uiState.value.currentPageAudio.size == 1
        }

        // Delete clip 1 from Page 1 and verify written text on Page 1 stays intact across DB reload
        vm.selectPage(0)
        composeRule.waitUntil(3_000) {
          Thread.sleep(10)
          vm.uiState.value.currentPageIndex == 0 && vm.uiState.value.currentPageAudio.size == 2
        }
        composeRule.onNodeWithTag("audio_delete_${clip1.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_delete_confirm_button").performClick()
        composeRule.waitUntil(3_000) {
          Thread.sleep(10)
          vm.uiState.value.currentPageAudio.size == 1
        }

        runBlocking {
          val reloadedPages = journalRepo.getPagesForJournalOnce(journalId).getOrThrow()
          assertEquals(2, reloadedPages.size)
          assertEquals("Warm tea before sunrise.", reloadedPages[0].content)
          assertEquals(1, audioRepo.getForJournalPageOnce(reloadedPages[0].id).getOrThrow().size)
          assertEquals(1, audioRepo.getForJournalPageOnce(reloadedPages[1].id).getOrThrow().size)
        }
      } finally {
        runBlocking { audioRepo.deleteAllForJournal(journalId) }
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `journal library fab prioritizes Record above Text cancels cleanly and creates badged audio journal on save`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    shadowOf(context.applicationContext as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    val dbFile = File(context.cacheDir, "p15_lib_${System.nanoTime()}.db")
    val db =
      Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()
    val fakeKeystore = InMemoryKeystoreBackend()
    val securityManager =
      ProtectedContentSecurityManager(
        securityDao = db.securityDao(),
        journalDao = db.journalDao(),
        keystoreBackend = fakeKeystore,
        audioAttachmentDao = db.audioAttachmentDao(),
        ioDispatcher = Dispatchers.Unconfined,
        kdfDispatcher = Dispatchers.Unconfined,
      )
    val audioRepo =
      RoomAudioAttachmentRepository(context, db.audioAttachmentDao(), securityManager, Dispatchers.Unconfined)
    val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined, audioRepo)
    val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))
    val recorder = FakeAudioRecorderController(context)
    val vm = JournalLibraryViewModel(journalRepo, prefsRepo, audioRepo, recorder)
    var createdAudioJournalId: Long? = null

    try {
        composeRule.setContent {
          val uiState by vm.uiState.collectAsStateWithLifecycle()
          val recSnap by vm.recorderSnapshot.collectAsStateWithLifecycle()
          MandMsTheme {
            JournalLibraryScreen(
              uiState = uiState,
              onOpenJournal = {},
              onCreateJournal = { vm.createJournal(it) },
              onRenameJournal = vm::renameUnprotectedJournal,
              onDeleteJournal = vm::deleteJournal,
              onNavigateBack = {},
              onErrorDismissed = vm::clearError,
              recorderSnapshot = recSnap,
              onStartAudioJournalRecording = vm::startAudioJournalRecording,
              onPauseAudioJournalRecording = vm::pauseAudioJournalRecording,
              onResumeAudioJournalRecording = vm::resumeAudioJournalRecording,
              onStopAndSaveAudioJournal = { title ->
                vm.stopAndSaveAudioJournal(title) { id -> createdAudioJournalId = id }
              },
              onCancelAudioJournalRecording = vm::cancelAudioJournalRecording,
              onHostStop = vm::onHostStop,
            )
          }
        }

        // Open FAB menu: Record first & wider/more prominent above Text beneath it
        composeRule.onNodeWithTag("new_journal_fab").performClick()
        composeRule.waitForIdle()
        val recordNode = composeRule.onNodeWithTag("journal_fab_record_option").assertIsDisplayed()
        val textNode = composeRule.onNodeWithTag("journal_fab_text_option").assertIsDisplayed()
        val recordBounds = recordNode.getUnclippedBoundsInRoot()
        val textBounds = textNode.getUnclippedBoundsInRoot()
        assertTrue("Record option must appear above Text option", recordBounds.top < textBounds.top)
        assertTrue(
          "Record option must be wider/more prominent than Text",
          (recordBounds.right - recordBounds.left) > (textBounds.right - textBounds.left),
        )

        // Choose Record -> Enter name -> Cancel recording -> ZERO stray journals created
        recordNode.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_audio_journal_name_input").performTextInput("Evening Reflections")
        composeRule.onNodeWithTag("create_audio_journal_continue_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_cancel_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_discard_confirm_button").performClick()
        composeRule.waitForIdle()
        runBlocking { assertTrue(journalRepo.observeJournalSummaries().first().isEmpty()) }

        // Repeat and Stop & Save -> Audio Journal created with badge & recording count
        recorder.nextPayload = "AUDIO_JOURNAL_STREAM".encodeToByteArray()
        recorder.nextDurationMs = 9_000L
        composeRule.onNodeWithTag("new_journal_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_fab_record_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_audio_journal_name_input").performTextInput("Evening Voice Log")
        composeRule.onNodeWithTag("create_audio_journal_continue_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()

        val saveDeadline = System.currentTimeMillis() + 5_000L
        while (createdAudioJournalId == null && System.currentTimeMillis() < saveDeadline) {
          shadowOf(android.os.Looper.getMainLooper()).idle()
          Thread.sleep(15L)
        }
        composeRule.waitForIdle()
        val jId = createdAudioJournalId
        assertNotNull(
          "createdAudioJournalId was null; error=${vm.uiState.value.errorMessage}, rec=${recorder.snapshot.value}, journals=${runBlocking { journalRepo.observeJournalSummaries().first().size }}",
          jId,
        )
        jId!!
        runBlocking {
          val savedJournal = journalRepo.getJournalById(jId).getOrThrow()!!
          assertEquals("Evening Voice Log", savedJournal.title)
          assertEquals(JournalEntity.JOURNAL_TYPE_AUDIO, savedJournal.journalType)
          assertEquals(1, audioRepo.getForJournalOnce(jId).getOrThrow().size)
        }

        val uiDeadline = System.currentTimeMillis() + 3_000L
        while (
          vm.uiState.value.journals.none { it.id == jId } &&
            System.currentTimeMillis() < uiDeadline
        ) {
          shadowOf(android.os.Looper.getMainLooper()).idle()
          Thread.sleep(15L)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_card_$jId").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("audio_journal_badge_$jId", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 recording", substring = true, useUnmergedTree = true).assertIsDisplayed()
      } finally {
        createdAudioJournalId?.let { id -> runBlocking { audioRepo.deleteAllForJournal(id) } }
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `notes audio button supports empty voice note creation preserves note when deleting audio and is hidden on affirmations`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    shadowOf(context.applicationContext as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
    val dbFile = File(context.cacheDir, "p15_note_${System.nanoTime()}.db")
    val db =
      Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()
    val fakeKeystore = InMemoryKeystoreBackend()
    val securityManager =
      ProtectedContentSecurityManager(
        securityDao = db.securityDao(),
        journalDao = db.journalDao(),
        keystoreBackend = fakeKeystore,
        audioAttachmentDao = db.audioAttachmentDao(),
        ioDispatcher = Dispatchers.Unconfined,
        kdfDispatcher = Dispatchers.Unconfined,
      )
    val audioRepo =
      RoomAudioAttachmentRepository(context, db.audioAttachmentDao(), securityManager, Dispatchers.Unconfined)
    val noteRepo = RoomNoteRepository(db.noteDao(), Dispatchers.Unconfined, audioRepo)
    val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))
    val recorder = FakeAudioRecorderController(context)
    val player = FakeAudioPlayerController()

    val affVm =
      NoteEditorViewModel(
        initialNoteId = -1L,
        initialAsAffirmation = true,
        noteRepository = noteRepo,
        preferencesRepository = prefsRepo,
        securityManager = securityManager,
        audioAttachmentRepository = audioRepo,
        recorderController = recorder,
        playerController = player,
        autoSaveDebounceMs = 10L,
      )
    val showNoteEditorInstead = androidx.compose.runtime.mutableStateOf(false)

    val noteVm =
      NoteEditorViewModel(
        initialNoteId = -1L,
        initialAsAffirmation = false,
        noteRepository = noteRepo,
        preferencesRepository = prefsRepo,
        securityManager = securityManager,
        audioAttachmentRepository = audioRepo,
        recorderController = recorder,
        playerController = player,
        autoSaveDebounceMs = 10L,
      )

    try {
      composeRule.setContent {
        val activeVm = if (showNoteEditorInstead.value) noteVm else affVm
          val uiState by activeVm.uiState.collectAsStateWithLifecycle()
          val recSnap by activeVm.recorderSnapshot.collectAsStateWithLifecycle()
          val playSnap by activeVm.playbackSnapshot.collectAsStateWithLifecycle()
          MandMsTheme {
            NoteEditorScreen(
              uiState = uiState,
              securityManager = securityManager,
              onTitleChange = activeVm::onTitleChange,
              onContentChange = activeVm::onContentChange,
              onToggleFavourite = activeVm::toggleFavourite,
              onToggleDailyAffirmation = activeVm::toggleDailyAffirmation,
              onSetAsCurrentDailyAffirmation = activeVm::setAsCurrentDailyAffirmation,
              onDeleteNote = activeVm::deleteNote,
              onFlushSaveAsync = activeVm::flushSaveAsync,
              onNavigateBack = {},
              onErrorDismissed = activeVm::clearError,
              onUnlockWithCredential = activeVm::unlockWithCredential,
              onPrepareBiometricUnlockCipher = activeVm::prepareBiometricUnlockCipher,
              onUnlockWithBiometricCipher = activeVm::unlockWithBiometricCipher,
              onEnsureNoteIdForProtection = activeVm::ensureNoteIdForProtection,
              onPrepareBiometricEnrollCipher = { noteId ->
                securityManager.prepareBiometricEnrollmentCipher(ProtectedScope.NOTE, noteId)
              },
              onProtectNote = activeVm::protectCurrentNote,
              onLockNow = activeVm::lockNoteNow,
              onEnableBiometricAfterUnlock = activeVm::enableBiometricAfterUnlock,
              onDisableBiometric = activeVm::disableBiometric,
              onChangeAuthMethod = activeVm::changeAuthMethod,
              onRemoveProtection = activeVm::removeProtection,
              recorderSnapshot = recSnap,
              playbackSnapshot = playSnap,
              onStartAudioRecording = activeVm::startAudioRecording,
              onPauseAudioRecording = activeVm::pauseAudioRecording,
              onResumeAudioRecording = activeVm::resumeAudioRecording,
              onStopAndSaveAudioRecording = activeVm::stopAndSaveAudioRecording,
              onCancelAudioRecording = activeVm::cancelAudioRecording,
              onTogglePlayPauseAudio = activeVm::togglePlayPauseAudio,
              onSeekAudio = activeVm::seekAudio,
              onDeleteAudioAttachment = activeVm::deleteAudioAttachment,
              onHostStop = activeVm::onHostStop,
            )
          }
        }

        // Affirmation editor hides audio mic button
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_title_input").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("editor_audio_button").fetchSemanticsNodes().isEmpty())

        // Switch to blank normal Note -> audio button is displayed
        showNoteEditorInstead.value = true
        noteVm.onTitleChange("") // no initial text required
        composeRule.waitUntil(3_000) {
          composeRule.onAllNodesWithTag("editor_audio_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Cancelling audio recording on brand-new note leaves ZERO ghost note in DB
        composeRule.onNodeWithTag("editor_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_cancel_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_discard_confirm_button").performClick()
        composeRule.waitForIdle()
        assertNull(noteVm.uiState.value.noteId)
        runBlocking { assertTrue(db.noteDao().observeAllNotes().first().isEmpty()) }

        // Save first audio on empty note -> auto-creates note & attaches recording
        recorder.nextPayload = "VOICE_NOTE_ONE".encodeToByteArray()
        recorder.nextDurationMs = 6_000L
        composeRule.onNodeWithTag("editor_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()
        composeRule.waitUntil(3_000) { noteVm.uiState.value.audioAttachments.size == 1 }
        val noteId = noteVm.uiState.value.noteId!!
        runBlocking { assertEquals(1, db.noteDao().observeAllNotes().first().size) }

        // Add written text + second audio recording
        noteVm.onTitleChange("Grocery Reminder")
        noteVm.onContentChange("Pick up rosemary and lemons.")
        runBlocking { noteVm.flushSave() }
        recorder.nextPayload = "VOICE_NOTE_TWO".encodeToByteArray()
        recorder.nextDurationMs = 3_500L
        composeRule.onNodeWithTag("editor_audio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_recorder_stop_save_button").performClick()
        composeRule.waitUntil(3_000) { noteVm.uiState.value.audioAttachments.size == 2 }

        // Delete first audio attachment -> deletes file & DB row, preserves Note + written text + 2nd audio
        val firstClip = noteVm.uiState.value.audioAttachments[0]
        val firstFilePath =
          runBlocking { audioRepo.getForNoteOnce(noteId).getOrThrow().first { it.id == firstClip.id }.filePath }
        composeRule.onNodeWithTag("audio_delete_${firstClip.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_delete_confirm_button").performClick()
        composeRule.waitUntil(3_000) { noteVm.uiState.value.audioAttachments.size == 1 }
        assertFalse(File(firstFilePath).exists())
        runBlocking {
          val storedNote = noteRepo.getNoteById(noteId).getOrThrow()!!
          assertEquals("Grocery Reminder", storedNote.title)
          assertEquals("Pick up rosemary and lemons.", storedNote.content)
        }

        // Moving parent Note to Trash hides it while preserving audio for 30-day recovery; permanent delete removes both
        val remainingFilePath = runBlocking { audioRepo.getForNoteOnce(noteId).getOrThrow().single().filePath }
        assertTrue(File(remainingFilePath).exists())
        noteVm.deleteNote()
        val deleteDeadline = System.currentTimeMillis() + 5_000L
        while (!noteVm.uiState.value.isDeleted && System.currentTimeMillis() < deleteDeadline) {
          shadowOf(android.os.Looper.getMainLooper()).idle()
          Thread.sleep(15L)
        }
        composeRule.waitForIdle()
        assertTrue("noteVm.uiState.value.isDeleted must be true", noteVm.uiState.value.isDeleted)
        runBlocking<Unit> {
          val trashed = noteRepo.getNoteById(noteId).getOrThrow()
          assertTrue(trashed?.deletedAt != null)
          assertTrue(File(remainingFilePath).exists())
          noteRepo.deleteNote(noteId).getOrThrow()
        }
        assertFalse(File(remainingFilePath).exists())
        runBlocking { assertTrue(audioRepo.getForNoteOnce(noteId).getOrThrow().isEmpty()) }
      } finally {
        runBlocking { noteVm.uiState.value.noteId?.let { noteRepo.deleteNote(it) } }
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `protected notes and journals encrypt audio bytes and metadata at rest gate playback on unlock and leave zero temp plaintext files`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "p15_security_${System.nanoTime()}.db")
      val db =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
          .allowMainThreadQueries()
          .build()
      val fakeKeystore = InMemoryKeystoreBackend()
      val securityManager =
        ProtectedContentSecurityManager(
          securityDao = db.securityDao(),
          journalDao = db.journalDao(),
          keystoreBackend = fakeKeystore,
          audioAttachmentDao = db.audioAttachmentDao(),
          ioDispatcher = Dispatchers.Unconfined,
          kdfDispatcher = Dispatchers.Unconfined,
        )
      val audioRepo =
        RoomAudioAttachmentRepository(context, db.audioAttachmentDao(), securityManager, Dispatchers.Unconfined)
      val noteRepo = RoomNoteRepository(db.noteDao(), Dispatchers.Unconfined, audioRepo)
      val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined, audioRepo)
      val prefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))

      try {
        // 1. Protect a Note that already has plaintext audio -> verify encryption & plaintext wipe
        val noteId = noteRepo.createNote("Secret Memo", "Sensitive text").getOrThrow()
        val temp1 = AudioStorageHelper.createTempRecordingFile(context)
        val secretAudio1 = "SECRET_VOICE_PAYLOAD_1_0xCAFEBABE".encodeToByteArray()
        temp1.writeBytes(secretAudio1)
        val plainEntity = audioRepo.saveRecordedAudioForNote(noteId, temp1, 4_200L, isProtected = false).getOrThrow()
        val plainPath = plainEntity.filePath
        assertTrue(File(plainPath).exists())
        assertFalse(temp1.exists())

        securityManager.protectNote(noteId, PrimaryAuthMethod.PIN, "2580").getOrThrow()
        assertFalse("Old plaintext audio file must be deleted after protection", File(plainPath).exists())

        val encEntity1 = audioRepo.getForNoteOnce(noteId).getOrThrow().single()
        assertTrue(encEntity1.isProtected)
        assertEquals("", encEntity1.displayName)
        assertEquals(0L, encEntity1.durationMs)
        assertNotNull(encEntity1.encryptedMetadata)
        assertTrue(File(encEntity1.filePath).exists())
        assertFalse(
          "Ciphertext on disk must never contain plaintext audio bytes",
          File(encEntity1.filePath).readBytes().decodeToString().contains("SECRET_VOICE_PAYLOAD_1"),
        )

        // Protected note excluded from search & widget
        assertTrue(noteRepo.observeNotes(NoteFilter.ALL, "Secret").first().none { it.id == noteId })
        assertNull(noteRepo.getWidgetContent(WidgetSourceMode.SPECIFIC_NOTE, noteId, null).getOrThrow())

        // Lock note -> playback & display mapping must be blocked; NoteEditorViewModel clears & stops player
        val recorder = FakeAudioRecorderController(context)
        val player = FakeAudioPlayerController()
        val noteVm =
          NoteEditorViewModel(
            initialNoteId = noteId,
            initialAsAffirmation = false,
            noteRepository = noteRepo,
            preferencesRepository = prefsRepo,
            securityManager = securityManager,
            audioAttachmentRepository = audioRepo,
            recorderController = recorder,
            playerController = player,
            autoSaveDebounceMs = 10L,
          )
        val deadline = System.currentTimeMillis() + 3_000L
        while (
          (!noteVm.uiState.value.isUnlocked || noteVm.uiState.value.audioAttachments.size != 1) &&
            System.currentTimeMillis() < deadline
        ) {
          shadowOf(android.os.Looper.getMainLooper()).idle()
          kotlinx.coroutines.delay(20L)
        }
        assertTrue(noteVm.uiState.value.isUnlocked)
        assertEquals(1, noteVm.uiState.value.audioAttachments.size)

        // Add another audio while unlocked inside protected note -> encrypted directly on save
        val temp2 = AudioStorageHelper.createTempRecordingFile(context)
        val secretAudio2 = "SECRET_VOICE_PAYLOAD_2_0xDEADBEEF".encodeToByteArray()
        temp2.writeBytes(secretAudio2)
        val encEntity2 = audioRepo.saveRecordedAudioForNote(noteId, temp2, 7_700L, isProtected = true).getOrThrow()
        assertFalse(temp2.exists())
        assertTrue(encEntity2.isProtected)
        assertEquals("", encEntity2.displayName)

        // Playback uses in-memory DecryptedBytes (no plaintext files in audio dir!)
        val audioDirBeforePlay = AudioStorageHelper.audioDirectory(context).listFiles()?.map { it.name }?.toSet().orEmpty()
        val playbackSrc = audioRepo.resolvePlaybackSource(encEntity2).getOrThrow()
        assertTrue(playbackSrc is AudioPlaybackSource.DecryptedBytes)
        val decBytes = (playbackSrc as AudioPlaybackSource.DecryptedBytes).bytes
        assertTrue(decBytes.contentEquals(secretAudio2))
        playbackSrc.wipe()
        val audioDirAfterPlay = AudioStorageHelper.audioDirectory(context).listFiles()?.map { it.name }?.toSet().orEmpty()
        assertEquals("In-memory playback must never create disk files", audioDirBeforePlay, audioDirAfterPlay)

        // Start playback then lock -> must stop playback & clear attachments immediately
        player.play(encEntity2.id, AudioPlaybackSource.DecryptedBytes(secretAudio2.copyOf()), 7_700L)
        assertEquals(PlaybackState.PLAYING, player.snapshot.value.state)
        securityManager.lockAll()
        val lockDeadline = System.currentTimeMillis() + 3_000L
        while (noteVm.uiState.value.audioAttachments.isNotEmpty() && System.currentTimeMillis() < lockDeadline) {
          shadowOf(android.os.Looper.getMainLooper()).idle()
          kotlinx.coroutines.delay(20L)
        }
        assertEquals(PlaybackState.IDLE, player.snapshot.value.state)
        assertTrue(noteVm.uiState.value.audioAttachments.isEmpty())
        assertTrue(audioRepo.resolvePlaybackSource(encEntity1).isFailure)
        assertTrue(
          audioRepo
            .mapToDisplayModels(listOf(encEntity1), ProtectedScope.NOTE, noteId, isParentProtected = true, isParentUnlocked = false)
            .isEmpty()
        )

        // Unlock -> remove protection -> decrypts back to playable plain .m4a & wipes .enc
        assertTrue(
          securityManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "2580") is UnlockOutcome.Success
        )
        securityManager.removeNoteProtection(noteId).getOrThrow()
        assertFalse(File(encEntity1.filePath).exists())
        val restored = audioRepo.getForNoteOnce(noteId).getOrThrow()
        assertEquals(2, restored.size)
        restored.forEach { att ->
          assertFalse(att.isProtected)
          assertTrue(att.displayName.startsWith("Recording "))
          assertTrue(File(att.filePath).exists())
        }

        // 2. Protect a Journal with page audio -> unlock -> decrypt -> verify audio intact
        val journalId = journalRepo.createJournal("Locked Diary").getOrThrow()
        val pageId = journalRepo.getPagesForJournalOnce(journalId).getOrThrow().first().id
        val jTemp = AudioStorageHelper.createTempRecordingFile(context)
        val jPayload = "JOURNAL_PRIVATE_VOICE".encodeToByteArray()
        jTemp.writeBytes(jPayload)
        val jPlain = audioRepo.saveRecordedAudioForJournalPage(journalId, pageId, jTemp, 3_300L, isProtected = false).getOrThrow()

        securityManager.protectJournal(journalId, PrimaryAuthMethod.PATTERN, "0-1-2-5-8").getOrThrow()
        assertFalse(File(jPlain.filePath).exists())
        val jEnc = audioRepo.getForJournalOnce(journalId).getOrThrow().single()
        assertTrue(jEnc.isProtected)
        assertEquals("", jEnc.displayName)
        assertEquals(0L, jEnc.durationMs)

        securityManager.lockAll()
        assertTrue(audioRepo.resolvePlaybackSource(jEnc).isFailure)

        assertTrue(
          securityManager.unlockWithCredential(ProtectedScope.JOURNAL, journalId, "0-1-2-5-8")
            is UnlockOutcome.Success
        )
        val jSrc = audioRepo.resolvePlaybackSource(jEnc).getOrThrow() as AudioPlaybackSource.DecryptedBytes
        assertTrue(jSrc.bytes.contentEquals(jPayload))
        jSrc.wipe()

        audioRepo.deleteAllForNote(noteId)
        audioRepo.deleteAllForJournal(journalId)
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `storage check error state handling and secureDeleteFile work reliably`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val lowStorageRecorder =
      AndroidMediaRecorderController(
        context = context,
        storageChecker = { false },
      )
    val startRes = lowStorageRecorder.startRecording()
    assertTrue(startRes.isFailure)
    assertTrue(startRes.exceptionOrNull() is InsufficientStorageException)
    assertEquals(RecordingState.ERROR, lowStorageRecorder.snapshot.value.state)
    assertTrue(
      lowStorageRecorder.snapshot.value.errorMessage?.contains("storage", ignoreCase = true) == true
    )

    val temp = AudioStorageHelper.createTempRecordingFile(context)
    temp.writeBytes("SENSITIVE_DATA_TO_WIPE".encodeToByteArray())
    assertTrue(temp.exists())
    AudioStorageHelper.secureDeleteFile(temp)
    assertFalse("secureDeleteFile must remove file", temp.exists())
    assertEquals("00:00", AudioStorageHelper.formatDurationMs(0L))
    assertEquals("01:05", AudioStorageHelper.formatDurationMs(65_400L))
  }

  private class FakeAudioRecorderController(
    private val context: Context,
  ) : AudioRecorderController {
    private val _snapshot = MutableStateFlow(RecorderSnapshot())
    override val snapshot: StateFlow<RecorderSnapshot> = _snapshot.asStateFlow()

    var nextPayload: ByteArray = "FAKE_M4A_AAC_STREAM".encodeToByteArray()
    var nextDurationMs: Long = 4_500L
    var failOnStart: Throwable? = null
    private var activeTempFile: File? = null

    override fun startRecording(): Result<Unit> {
      failOnStart?.let { err ->
        _snapshot.value = RecorderSnapshot(state = RecordingState.ERROR, errorMessage = err.message)
        return Result.failure(err)
      }
      val temp = AudioStorageHelper.createTempRecordingFile(context)
      temp.writeBytes(nextPayload)
      activeTempFile = temp
      _snapshot.value =
        RecorderSnapshot(
          state = RecordingState.RECORDING,
          elapsedMs = nextDurationMs,
          canPauseResume = true,
        )
      return Result.success(Unit)
    }

    override fun pauseRecording(): Result<Unit> {
      _snapshot.value = _snapshot.value.copy(state = RecordingState.PAUSED)
      return Result.success(Unit)
    }

    override fun resumeRecording(): Result<Unit> {
      _snapshot.value = _snapshot.value.copy(state = RecordingState.RECORDING)
      return Result.success(Unit)
    }

    override fun stopAndSave(): Result<RecordedAudioResult> {
      val file = activeTempFile ?: AudioStorageHelper.createTempRecordingFile(context).apply { writeBytes(nextPayload) }
      activeTempFile = null
      return Result.success(RecordedAudioResult(tempFile = file, durationMs = nextDurationMs))
    }

    override fun cancelRecording() {
      activeTempFile?.let { AudioStorageHelper.secureDeleteFile(it) }
      activeTempFile = null
      _snapshot.value = RecorderSnapshot(state = RecordingState.IDLE)
    }

    override fun markSaving() {
      _snapshot.value = _snapshot.value.copy(state = RecordingState.SAVING)
    }

    override fun markSaved() {
      _snapshot.value = _snapshot.value.copy(state = RecordingState.SAVED)
    }

    override fun resetToIdle() {
      _snapshot.value = RecorderSnapshot(state = RecordingState.IDLE)
    }

    override fun release() {
      cancelRecording()
    }
  }

  private class FakeAudioPlayerController : AudioPlayerController {
    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    override val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()
    private var activeSource: AudioPlaybackSource? = null

    override fun play(attachmentId: Long, source: AudioPlaybackSource, knownDurationMs: Long) {
      stop()
      activeSource = source
      _snapshot.value =
        PlaybackSnapshot(
          attachmentId = attachmentId,
          state = PlaybackState.PLAYING,
          positionMs = 0L,
          durationMs = knownDurationMs.coerceAtLeast(1L),
        )
    }

    override fun pause() {
      if (_snapshot.value.state == PlaybackState.PLAYING) {
        _snapshot.value = _snapshot.value.copy(state = PlaybackState.PAUSED)
      }
    }

    override fun resume() {
      if (_snapshot.value.state == PlaybackState.PAUSED) {
        _snapshot.value = _snapshot.value.copy(state = PlaybackState.PLAYING)
      }
    }

    override fun seekTo(positionMs: Long) {
      val dur = _snapshot.value.durationMs
      _snapshot.value = _snapshot.value.copy(positionMs = positionMs.coerceIn(0L, dur))
    }

    override fun stop() {
      (activeSource as? AudioPlaybackSource.DecryptedBytes)?.wipe()
      activeSource = null
      _snapshot.value = PlaybackSnapshot()
    }

    override fun release() {
      stop()
    }
  }

  private class InMemoryKeystoreBackend : KeystoreBackend {
    private val keys = mutableMapOf<String, SecretKey>()

    override fun generateBiometricBoundKey(alias: String): Boolean {
      val kg = KeyGenerator.getInstance("AES").apply { init(256) }
      keys[alias] = kg.generateKey()
      return true
    }

    override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult {
      val key =
        keys[alias]
          ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { keys[alias] = it }
      val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult {
      val key = keys[alias] ?: return BiometricCipherInitResult(cipher = null, hardwareBacked = false)
      val cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
          init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun deleteKey(alias: String) {
      keys.remove(alias)
    }
  }
}
