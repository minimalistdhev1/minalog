package com.example

import android.content.Context
import com.example.backup.DeviceBackupManager
import com.example.backup.DeviceExportManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.AudioAttachmentRepository
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.NoteRepository
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.RoomAudioAttachmentRepository
import com.example.data.repository.RoomJournalRepository
import com.example.data.repository.RoomNoteRepository
import com.example.data.repository.TrashCleanupManager
import com.example.security.AndroidKeystoreBackend
import com.example.security.ProtectedContentSecurityManager
import com.example.ui.theme.ThemeManager

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }

  private val preferencesDataStore: UserPreferencesDataStore by lazy {
    UserPreferencesDataStore(appContext)
  }

  val pendingDeletionManager: PendingDeletionManager by lazy { PendingDeletionManager() }

  private val keystoreBackend: AndroidKeystoreBackend by lazy { AndroidKeystoreBackend() }

  val securityManager: ProtectedContentSecurityManager by lazy {
    ProtectedContentSecurityManager(
      securityDao = database.securityDao(),
      journalDao = database.journalDao(),
      keystoreBackend = keystoreBackend,
      audioAttachmentDao = database.audioAttachmentDao(),
    )
  }

  val audioAttachmentRepository: AudioAttachmentRepository by lazy {
    RoomAudioAttachmentRepository(
      context = appContext,
      audioAttachmentDao = database.audioAttachmentDao(),
      securityManager = securityManager,
    )
  }

  val noteRepository: NoteRepository by lazy {
    RoomNoteRepository(
      noteDao = database.noteDao(),
      audioAttachmentRepository = audioAttachmentRepository,
    )
  }

  val journalRepository: JournalRepository by lazy {
    RoomJournalRepository(
      journalDao = database.journalDao(),
      audioAttachmentRepository = audioAttachmentRepository,
    )
  }

  val trashCleanupManager: TrashCleanupManager by lazy {
    TrashCleanupManager(
      noteRepository = noteRepository,
      journalRepository = journalRepository,
    )
  }

  val preferencesRepository: PreferencesRepository by lazy {
    DefaultPreferencesRepository(preferencesDataStore)
  }

  val themeManager: ThemeManager by lazy { ThemeManager(preferencesRepository) }

  val deviceBackupManager: DeviceBackupManager by lazy {
    DeviceBackupManager(
      context = appContext,
      backupDao = database.backupDao(),
      preferencesRepository = preferencesRepository,
      securityManager = securityManager,
      keystoreBackend = keystoreBackend,
    )
  }

  val hunspellDictionaryEngine: com.example.ui.journal.HunspellDictionaryEngine by lazy {
    com.example.ui.journal.HunspellDictionaryEngine(appContext)
  }

  val writingFeedbackEngine: com.example.ui.journal.JournalWritingFeedbackEngine by lazy {
    com.example.ui.journal.JournalWritingFeedbackEngine(
      spellCheckerClient = com.example.ui.journal.AndroidSystemSpellCheckerClient(appContext),
      localeProvider = com.example.ui.journal.AndroidWritingLocaleProvider(appContext),
      hunspellEngine = hunspellDictionaryEngine,
    )
  }

  val deviceExportManager: DeviceExportManager by lazy {
    DeviceExportManager(
      context = appContext,
      backupDao = database.backupDao(),
      securityManager = securityManager,
    )
  }
}
