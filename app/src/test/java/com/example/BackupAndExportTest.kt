package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.StatFs
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioStorageHelper
import com.example.backup.BackupConstants
import com.example.backup.BackupCrypto
import com.example.backup.BackupCryptoException
import com.example.backup.BackupJsonCodec
import com.example.backup.DeviceBackupManager
import com.example.backup.DeviceExportManager
import com.example.backup.ExportFormat
import com.example.backup.ExportItemKind
import com.example.backup.ExportRequest
import com.example.backup.FileDirectoryExportWriter
import com.example.backup.InsufficientBackupStorageException
import com.example.data.local.AppDatabase
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.NoteEntity
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.repository.DefaultPreferencesRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.KeystoreBackend
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.util.LocalImageStorageHelper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStatFs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndExportTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private class FakeKeystoreBackend : KeystoreBackend {
    val keys = mutableMapOf<String, SecretKey>()
    val deletedAliases = mutableListOf<String>()

    override fun generateBiometricBoundKey(alias: String): Boolean {
      val kg = KeyGenerator.getInstance("AES")
      kg.init(256)
      keys[alias] = kg.generateKey()
      return true
    }

    override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult {
      val key = keys[alias] ?: return BiometricCipherInitResult(null, false, errorMessage = "Missing")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key)
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult {
      val key = keys[alias] ?: return BiometricCipherInitResult(null, false, errorMessage = "Missing")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun deleteKey(alias: String) {
      deletedAliases.add(alias)
      keys.remove(alias)
    }
  }

  private fun createImageFile(dir: File, name: String, color: Int, usePng: Boolean = false): File {
    dir.mkdirs()
    val f = File(dir, name)
    val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    try {
      FileOutputStream(f).use { out ->
        val fmt = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        assertTrue(bmp.compress(fmt, 92, out))
      }
    } finally {
      bmp.recycle()
    }
    return f
  }

  private fun buildTestDb(context: Context): AppDatabase {
    return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  private fun createTestPrefsRepo(context: Context): DefaultPreferencesRepository {
    return DefaultPreferencesRepository(UserPreferencesDataStore(context))
  }

  @Test
  fun `full backup preserves all entities media protected items without keystore keys and verifies end to end`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildTestDb(context)
      val prefsRepo = createTestPrefsRepo(context)
      val keystore = FakeKeystoreBackend()
      val sec =
        ProtectedContentSecurityManager(
          securityDao = db.securityDao(),
          journalDao = db.journalDao(),
          keystoreBackend = keystore,
          ioDispatcher = Dispatchers.IO,
          kdfDispatcher = Dispatchers.IO,
          audioAttachmentDao = db.audioAttachmentDao(),
        )
      val backupMgr =
        DeviceBackupManager(
          context = context,
          backupDao = db.backupDao(),
          preferencesRepository = prefsRepo,
          securityManager = sec,
          keystoreBackend = keystore,
        )

      val coversDir = File(context.filesDir, "journal_covers").apply { mkdirs() }
      val wallpapersDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
      val audioDir = AudioStorageHelper.audioDirectory(context)
      val backupFile = File(context.cacheDir, "test_full_backup_${System.nanoTime()}.mmbackup")

      val createdFiles = mutableListOf<File>(backupFile)
      try {
        // Seed preferences
        prefsRepo.setThemeMode(ThemeMode.TRANSPARENT)
        prefsRepo.setAppFontFamily(AppFontFamily.CAVEAT)
        prefsRepo.setJournalLibraryViewMode(JournalLibraryViewMode.GRID)
        prefsRepo.setWidgetDefaults(
          WidgetDefaultsConfig(
            colorPreset = WidgetColorPreset.CUSTOM,
            customColorArgb = Color.MAGENTA,
            textSizeSp = 22f,
            fontFamily = WidgetFontFamily.ELEGANT_SERIF,
            layoutPreset = WidgetLayoutPreset.MEDIUM_SQUARE,
            appearanceMode = WidgetAppearanceMode.AMOLED,
          )
        )
        val wpFile = createImageFile(wallpapersDir, "mandms_transparent_wallpaper_test.jpg", Color.BLUE)
        createdFiles.add(wpFile)
        prefsRepo.setTransparentWallpaper(wpFile.absolutePath, 42L)

        // Seed Notes (regular, favourite, daily affirmation, protected note)
        val noteId =
          db.noteDao()
            .insertNote(
              NoteEntity(
                title = "Garden Ideas",
                content = "Plant lavender along the path.",
                isFavourite = true,
                isDailyAffirmation = false,
              )
            )
        val affId =
          db.noteDao()
            .insertNote(
              NoteEntity(
                title = "Morning Calm",
                content = "I move through the day with steadiness.",
                isFavourite = true,
                isDailyAffirmation = true,
              )
            )
        prefsRepo.setSelectedAffirmationId(affId)

        val secretNoteId =
          db.noteDao()
            .insertNote(
              NoteEntity(
                title = "Private Thoughts",
                content = "TOP_SECRET_NOTE_BODY_XYZ",
              )
            )
        val bioInitOk = keystore.generateBiometricBoundKey(sec.biometricAlias(ProtectedScope.NOTE, secretNoteId))
        assertTrue(bioInitOk)
        val bioCipher = keystore.createBiometricEncryptCipher(sec.biometricAlias(ProtectedScope.NOTE, secretNoteId)).cipher!!
        assertTrue(
          sec.protectNote(secretNoteId, PrimaryAuthMethod.PIN, "2580", bioCipher, true).isSuccess
        )

        // Seed Plain Journal + Protected Journal (locked during backup!) with covers & audio
        val plainJId = db.journalDao().insertJournal(JournalEntity(title = "Travel Log"))
        val plainCover = createImageFile(coversDir, "journal_cover_${plainJId}_100.jpg", Color.GREEN)
        createdFiles.add(plainCover)
        db.journalDao().updateJournal(JournalEntity(id = plainJId, title = "Travel Log", coverImagePath = plainCover.absolutePath))
        val plainPageId =
          db.journalDao().insertPage(JournalPageEntity(journalId = plainJId, pageNumber = 1, title = "Day 1", content = "Arrived in Kyoto."))
        prefsRepo.setLastOpenedJournalId(plainJId)

        val plainAudioFile = File(audioDir, "aud_plain_backup_test.m4a").apply {
          writeBytes(byteArrayOf(0, 0, 0, 24, 102, 116, 121, 112, 77, 52, 65, 32, 99, 88))
        }
        createdFiles.add(plainAudioFile)
        val plainAudioId =
          db.audioAttachmentDao().insert(
            AudioAttachmentEntity(
              parentScope = AudioAttachmentEntity.SCOPE_JOURNAL_PAGE,
              parentId = plainPageId,
              journalId = plainJId,
              displayName = "Station Ambience",
              filePath = plainAudioFile.absolutePath,
              durationMs = 4500L,
            )
          )

        val lockedJId = db.journalDao().insertJournal(JournalEntity(title = "Locked Vault"))
        val lockedCover = createImageFile(coversDir, "journal_cover_${lockedJId}_200.png", Color.RED, usePng = true)
        createdFiles.add(lockedCover)
        db.journalDao().updateJournal(JournalEntity(id = lockedJId, title = "Locked Vault", coverImagePath = lockedCover.absolutePath))
        db.journalDao().insertPage(JournalPageEntity(journalId = lockedJId, pageNumber = 1, title = "Vault P1", content = "LOCKED_JOURNAL_SECRET_BODY"))
        val lockedAudioFile = File(audioDir, "aud_locked_backup_test.m4a").apply {
          writeBytes(byteArrayOf(11, 22, 33, 44, 55, 66, 77, 88))
        }
        createdFiles.add(lockedAudioFile)
        db.audioAttachmentDao().insert(
          AudioAttachmentEntity(
            parentScope = AudioAttachmentEntity.SCOPE_JOURNAL_PAGE,
            parentId = 999L,
            journalId = lockedJId,
            displayName = "Vault Memo",
            filePath = lockedAudioFile.absolutePath,
            durationMs = 1200L,
          )
        )
        assertTrue(sec.protectJournal(lockedJId, PrimaryAuthMethod.PASSWORD, "VaultPass99!").isSuccess)
        sec.lockAll() // Backup while everything protected is LOCKED

        // Create backup via SAF Uri
        val backupUri = Uri.fromFile(backupFile)
        val password = "StrongBackupPassword!2026".toCharArray()
        val createRes = backupMgr.createBackupToUri(backupUri, password)
        assertTrue("Backup create failed: ${createRes.exceptionOrNull()}", createRes.isSuccess)
        val report = createRes.getOrThrow()
        assertTrue(report.verified)
        assertEquals(3, report.notesCount)
        assertEquals(1, report.affirmationsCount)
        assertEquals(2, report.journalsCount)
        assertEquals(2, report.pagesCount)
        assertEquals(2, report.protectedItemsCount)
        assertEquals(5, report.mediaFilesCount)
        assertEquals(0, report.skippedMissingMediaCount)

        // Ensure ciphertext contains no plaintext private text or raw secrets
        val rawArchiveBytes = backupFile.readBytes()
        val rawAsStr = String(rawArchiveBytes, StandardCharsets.ISO_8859_1)
        assertFalse(rawAsStr.contains("Plant lavender"))
        assertFalse(rawAsStr.contains("TOP_SECRET_NOTE_BODY_XYZ"))
        assertFalse(rawAsStr.contains("LOCKED_JOURNAL_SECRET_BODY"))
        assertFalse(rawAsStr.contains("2580"))
        assertFalse(rawAsStr.contains("VaultPass99!"))

        // Inspect decrypted ZIP contents directly to confirm NO Keystore aliases / biometric keys leaked
        val decryptedZip = File(context.cacheDir, "inspect_${System.nanoTime()}.zip")
        createdFiles.add(decryptedZip)
        FileInputStream(backupFile).use { encIn ->
          FileOutputStream(decryptedZip).use { zipOut ->
            BackupCrypto.decryptStream("StrongBackupPassword!2026".toCharArray(), encIn, zipOut)
          }
        }
        var dataJsonText: String? = null
        ZipInputStream(FileInputStream(decryptedZip)).use { zis ->
          while (true) {
            val e = zis.nextEntry ?: break
            if (e.name == BackupConstants.DATA_ENTRY) {
              dataJsonText = String(zis.readBytes(), StandardCharsets.UTF_8)
            }
            zis.closeEntry()
          }
        }
        val json = assertNotNull(dataJsonText).let { dataJsonText!! }
        assertFalse(json.contains("biometricWrappedDekBase64"))
        assertFalse(json.contains("biometricKeyAlias"))
        assertFalse(json.contains("TOP_SECRET_NOTE_BODY_XYZ"))
        assertFalse(json.contains("LOCKED_JOURNAL_SECRET_BODY"))
        val decoded = BackupJsonCodec.decodePayload(json)
        assertEquals(2, decoded.payload.protectedRecords.size)
        decoded.payload.protectedRecords.forEach { rec ->
          assertFalse(rec.biometricEnabled)
          assertNull(rec.biometricWrappedDekBase64)
          assertNull(rec.biometricKeyAlias)
        }

        // Verify duplicate backup file overwrite protection
        val noOverwrite = backupMgr.createBackupToFile(backupFile, "AnotherPass123!".toCharArray(), allowOverwrite = false)
        assertTrue(noOverwrite.isFailure)

        // Verify wrong password restore rejection preserves DB intact
        val wrongPwdRes = backupMgr.inspectAndVerifyBackup(backupUri, "WrongPassword999".toCharArray())
        assertTrue(wrongPwdRes.isFailure)
        assertTrue(wrongPwdRes.exceptionOrNull() is BackupCryptoException)
        assertEquals(3, db.backupDao().getAllNotesOnce().size)

        // Verify tamper detection
        val tampered = File(context.cacheDir, "tampered_${System.nanoTime()}.mmbackup")
        createdFiles.add(tampered)
        val brokenBytes = rawArchiveBytes.copyOf()
        brokenBytes[brokenBytes.size - 10] = (brokenBytes[brokenBytes.size - 10].toInt() xor 0xFF).toByte()
        tampered.writeBytes(brokenBytes)
        val tamperRes = backupMgr.inspectAndVerifyBackupFile(tampered, "StrongBackupPassword!2026".toCharArray())
        assertTrue(tamperRes.isFailure)

        // Wipe DB + mutate preferences + delete original media files to simulate fresh device restore
        db.backupDao().replaceAllForRestore(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        prefsRepo.setThemeMode(ThemeMode.LIGHT)
        prefsRepo.setAppFontFamily(AppFontFamily.SERIF)
        prefsRepo.setTransparentWallpaper(null, 0L)
        wpFile.delete()
        plainCover.delete()
        lockedCover.delete()
        plainAudioFile.delete()

        // Verify cancel preview leaves DB empty
        val previewCancelSession =
          backupMgr.inspectAndVerifyBackup(backupUri, "StrongBackupPassword!2026".toCharArray()).getOrThrow()
        assertEquals(3, previewCancelSession.preview.notesCount)
        assertEquals(2, previewCancelSession.preview.journalsCount)
        previewCancelSession.cleanup()
        assertEquals(0, db.backupDao().getAllNotesOnce().size)

        // Full Restore
        val session =
          backupMgr.inspectAndVerifyBackup(backupUri, "StrongBackupPassword!2026".toCharArray()).getOrThrow()
        val restoreRes = backupMgr.commitRestore(session)
        assertTrue("Restore failed: ${restoreRes.exceptionOrNull()}", restoreRes.isSuccess)
        val rReport = restoreRes.getOrThrow()
        assertEquals(3, rReport.notesRestored)
        assertEquals(1, rReport.affirmationsRestored)
        assertEquals(2, rReport.journalsRestored)
        assertEquals(2, rReport.pagesRestored)
        assertEquals(2, rReport.coverImagesRestored)
        assertEquals(2, rReport.audioFilesRestored)
        assertTrue(rReport.biometricBindingsReset)
        assertEquals(2, rReport.protectedItemsRestored.size)

        // Verify restored DB, Preferences, Media & Protected locks
        assertEquals(ThemeMode.TRANSPARENT, prefsRepo.themeMode.first())
        assertEquals(AppFontFamily.CAVEAT, prefsRepo.appFontFamily.first())
        assertEquals(JournalLibraryViewMode.GRID, prefsRepo.journalLibraryViewMode.first())
        assertEquals(affId, prefsRepo.selectedAffirmationId.first())
        assertEquals(plainJId, prefsRepo.lastOpenedJournalId.first())
        val restoredWp = prefsRepo.transparentWallpaper.first()
        assertNotNull(restoredWp.filePath)
        assertNotNull(LocalImageStorageHelper.loadImageBitmap(restoredWp.filePath, context = context))
        createdFiles.add(File(restoredWp.filePath!!))

        val restoredPlainJournal = db.journalDao().getJournalById(plainJId)!!
        assertEquals("Travel Log", restoredPlainJournal.title)
        assertNotNull(LocalImageStorageHelper.loadImageBitmap(restoredPlainJournal.coverImagePath, context = context))
        createdFiles.add(File(restoredPlainJournal.coverImagePath!!))

        // Protected Note remains locked; unlocks ONLY with PIN 2580 & biometric disabled
        assertFalse(sec.isItemUnlocked(ProtectedScope.NOTE, secretNoteId))
        val noteSecStatus = sec.getStatus(ProtectedScope.NOTE, secretNoteId)
        assertTrue(noteSecStatus.isProtected)
        assertFalse(noteSecStatus.biometricEnabled)
        assertTrue(sec.unlockWithCredential(ProtectedScope.NOTE, secretNoteId, "2580") is UnlockOutcome.Success)
        val restoredNoteEntity = db.securityDao().getNoteById(secretNoteId)!!
        val decNote = sec.decryptNote(secretNoteId, restoredNoteEntity.encryptedTitle, restoredNoteEntity.encryptedContent).getOrThrow()
        assertEquals("TOP_SECRET_NOTE_BODY_XYZ", decNote.content)

        // Protected Journal remains locked; unlocks with VaultPass99! and its cover resolves via basename fallback!
        assertFalse(sec.isItemUnlocked(ProtectedScope.JOURNAL, lockedJId))
        assertTrue(sec.unlockWithCredential(ProtectedScope.JOURNAL, lockedJId, "VaultPass99!") is UnlockOutcome.Success)
        val restoredLockedJournal = db.journalDao().getJournalById(lockedJId)!!
        val decJournalMeta = sec.decryptJournalMetadata(restoredLockedJournal).getOrThrow()
        assertEquals("Locked Vault", decJournalMeta.title)
        assertNotNull(
          LocalImageStorageHelper.loadImageBitmap(decJournalMeta.coverImagePath, context = context)
        )
        createdFiles.add(File(coversDir, File(decJournalMeta.coverImagePath!!).name))

        // Restored audio file exists & is playable/readable
        val restoredAudio = db.backupDao().getAllAudioOnce().first { it.id == plainAudioId }
        assertTrue(File(restoredAudio.filePath).exists())
        createdFiles.add(File(restoredAudio.filePath))
      } finally {
        prefsRepo.setThemeMode(ThemeMode.LIGHT)
        prefsRepo.setAppFontFamily(AppFontFamily.SERIF)
        prefsRepo.setTransparentWallpaper(null, 0L)
        prefsRepo.setSelectedAffirmationId(null)
        prefsRepo.setLastOpenedJournalId(null)
        prefsRepo.setJournalLibraryViewMode(JournalLibraryViewMode.LIST)
        prefsRepo.setWidgetDefaults(WidgetDefaultsConfig())
        db.close()
        createdFiles.forEach { runCatching { it.delete() } }
      }
      Unit
    }

  @Test
  fun `restoring simulates different device filesDir path prefix seamlessly`(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = buildTestDb(context)
    val prefsRepo = createTestPrefsRepo(context)
    val sec =
      ProtectedContentSecurityManager(
        securityDao = db.securityDao(),
        journalDao = db.journalDao(),
        keystoreBackend = FakeKeystoreBackend(),
        ioDispatcher = Dispatchers.IO,
        kdfDispatcher = Dispatchers.IO,
        audioAttachmentDao = db.audioAttachmentDao(),
      )
    val backupMgr =
      DeviceBackupManager(
        context = context,
        backupDao = db.backupDao(),
        preferencesRepository = prefsRepo,
        securityManager = sec,
        keystoreBackend = FakeKeystoreBackend(),
      )
    val coversDir = File(context.filesDir, "journal_covers").apply { mkdirs() }
    val audioDir = AudioStorageHelper.audioDirectory(context)
    val backupFile = File(context.cacheDir, "cross_device_${System.nanoTime()}.mmbackup")

    try {
      // Seed protected journal whose encrypted metadata references a foreign device's filesDir path!
      val jId = db.journalDao().insertJournal(JournalEntity(title = "Old Phone Journal"))
      val coverOnDisk = createImageFile(coversDir, "journal_cover_${jId}_999.jpg", Color.CYAN)
      val foreignCoverPath = "/data/user/0/other.device.package/files/journal_covers/${coverOnDisk.name}"
      db.journalDao().updateJournal(JournalEntity(id = jId, title = "Old Phone Journal", coverImagePath = foreignCoverPath))
      val foreignAudioFile = File(audioDir, "aud_cross_device_1.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
      val aId =
        db.audioAttachmentDao().insert(
          AudioAttachmentEntity(
            parentScope = AudioAttachmentEntity.SCOPE_NOTE,
            parentId = 1L,
            displayName = "Cross Audio",
            filePath = foreignAudioFile.absolutePath,
            durationMs = 1000L,
          )
        )
      assertTrue(sec.protectJournal(jId, PrimaryAuthMethod.PIN, "4321").isSuccess)
      sec.lockAll()

      assertTrue(backupMgr.createBackupToFile(backupFile, "MigratePass88".toCharArray()).isSuccess)

      // Wipe & delete files
      db.backupDao().replaceAllForRestore(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
      coverOnDisk.delete()
      foreignAudioFile.delete()

      val session = backupMgr.inspectAndVerifyBackupFile(backupFile, "MigratePass88".toCharArray()).getOrThrow()
      assertTrue(backupMgr.commitRestore(session).isSuccess)

      // Unlock journal and verify foreign cover path still resolves via basename fallback!
      assertTrue(sec.unlockWithCredential(ProtectedScope.JOURNAL, jId, "4321") is UnlockOutcome.Success)
      val meta = sec.decryptJournalMetadata(db.journalDao().getJournalById(jId)!!).getOrThrow()
      assertEquals(foreignCoverPath, meta.coverImagePath)
      val loaded = LocalImageStorageHelper.loadImageBitmap(meta.coverImagePath, context = context)
      assertNotNull("Cross-device protected cover should resolve inside current filesDir", loaded)

      val restoredAudio = db.backupDao().getAllAudioOnce().first { it.id == aId }
      assertTrue(File(restoredAudio.filePath).exists())
      assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), File(restoredAudio.filePath).readBytes())
      File(restoredAudio.filePath).delete()
      coverOnDisk.delete()
    } finally {
      db.close()
      backupFile.delete()
    }
    Unit
  }

  @Test
  fun `export generates PDF TXT Markdown images and audio, enforces auth on locked items, and avoids overwriting duplicates`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildTestDb(context)
      val sec =
        ProtectedContentSecurityManager(
          securityDao = db.securityDao(),
          journalDao = db.journalDao(),
          keystoreBackend = FakeKeystoreBackend(),
          ioDispatcher = Dispatchers.IO,
          kdfDispatcher = Dispatchers.IO,
          audioAttachmentDao = db.audioAttachmentDao(),
        )
      val exportMgr =
        DeviceExportManager(
          context = context,
          backupDao = db.backupDao(),
          securityManager = sec,
        )

      val exportDir = File(context.cacheDir, "export_out_${System.nanoTime()}").apply { mkdirs() }
      val coversDir = File(context.filesDir, "journal_covers").apply { mkdirs() }
      val audioDir = AudioStorageHelper.audioDirectory(context)
      val coverFile = createImageFile(coversDir, "journal_cover_export_test.jpg", Color.DKGRAY)
      val plainAudioBytes = byteArrayOf(0, 0, 0, 20, 102, 116, 121, 112, 77, 52, 65, 32, 42)
      val secretAudioBytes = byteArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1)
      val plainAudioFile = File(audioDir, "aud_export_plain.m4a").apply { writeBytes(plainAudioBytes) }
      val secretPlainTemp = File(audioDir, "aud_export_secret_src.m4a").apply { writeBytes(secretAudioBytes) }

      try {
        val noteId =
          db.noteDao()
            .insertNote(
              NoteEntity(
                title = "Focus / Sprint: Notes?",
                content = "First paragraph.\nSecond line of reflection.",
                isFavourite = true,
              )
            )
        val affId =
          db.noteDao()
            .insertNote(
              NoteEntity(
                title = "Steadiness",
                content = "Every small step counts.",
                isDailyAffirmation = true,
              )
            )
        val jId =
          db.journalDao()
            .insertJournal(JournalEntity(title = "Field Journal", coverImagePath = coverFile.absolutePath))
        val p1 =
          db.journalDao()
            .insertPage(JournalPageEntity(journalId = jId, pageNumber = 1, title = "Morning", content = "Crisp mountain air."))
        db.journalDao()
          .insertPage(JournalPageEntity(journalId = jId, pageNumber = 2, title = "Evening", content = "Quiet campfire notes."))
        db.audioAttachmentDao().insert(
          AudioAttachmentEntity(
            parentScope = AudioAttachmentEntity.SCOPE_JOURNAL_PAGE,
            parentId = p1,
            journalId = jId,
            displayName = "Trail Audio",
            filePath = plainAudioFile.absolutePath,
            durationMs = 3000L,
          )
        )

        // Protected note with encrypted audio attachment
        val lockedNoteId = db.noteDao().insertNote(NoteEntity(title = "Locked Secret", content = "SECRET_EXPORT_CONTENT"))
        val encAudioFile = File(audioDir, "enc_export_secret.enc")
        db.audioAttachmentDao().insert(
          AudioAttachmentEntity(
            parentScope = AudioAttachmentEntity.SCOPE_NOTE,
            parentId = lockedNoteId,
            displayName = "Voice Secret",
            filePath = secretPlainTemp.absolutePath,
            durationMs = 2000L,
          )
        )
        assertTrue(sec.protectNote(lockedNoteId, PrimaryAuthMethod.PIN, "1357").isSuccess)
        sec.lockAll()

        // Locked item in catalog hides title & blocks export without auth!
        val lockedCatalog = exportMgr.loadExportableCatalog()
        val lockedItem = lockedCatalog.first { it.id == lockedNoteId && it.kind == ExportItemKind.NOTE }
        assertTrue(lockedItem.isProtected)
        assertFalse(lockedItem.isUnlocked)
        assertEquals("Protected Note", lockedItem.displayTitle)

        val blockedResult =
          exportMgr.exportToDestination(
            request = ExportRequest(listOf(lockedItem), ExportFormat.TXT),
            destinationWriter = FileDirectoryExportWriter(exportDir),
          )
        assertTrue("Export of locked note MUST fail", blockedResult.isFailure)
        assertTrue(blockedResult.exceptionOrNull() is SecurityException)

        // Export unlocked multi-item batch as PDF (notes + affirmation + journal + cover + audio)
        val batchItems =
          lockedCatalog.filter {
            (it.kind == ExportItemKind.NOTE && it.id == noteId) ||
              (it.kind == ExportItemKind.AFFIRMATION && it.id == affId) ||
              (it.kind == ExportItemKind.JOURNAL && it.id == jId)
          }
        val writer = FileDirectoryExportWriter(exportDir)
        val pdfReport =
          exportMgr.exportToDestination(
            ExportRequest(batchItems, ExportFormat.PDF, includeCoverImages = true, includeAudioRecordings = true),
            writer,
          ).getOrThrow()
        assertEquals(5, pdfReport.totalFilesCount) // 3 PDFs + 1 Cover + 1 Audio

        val journalPdf = File(exportDir, "Field Journal.pdf")
        assertTrue(journalPdf.exists() && journalPdf.length() > 100L)
        assertTrue(String(journalPdf.readBytes().copyOf(5), StandardCharsets.US_ASCII) == "%PDF-")

        val exportedCover = File(exportDir, "Field Journal - Cover.jpg")
        assertTrue(exportedCover.exists() && exportedCover.length() > 0L)
        assertNotNull(BitmapFactory.decodeFile(exportedCover.absolutePath))

        val exportedAudio = File(exportDir, "Field Journal - Trail Audio.m4a")
        assertTrue(exportedAudio.exists())
        assertArrayEquals(plainAudioBytes, exportedAudio.readBytes())

        // Duplicate filename check on re-export PDF: creates "Field Journal (1).pdf" instead of overwriting!
        val pdfReportDup =
          exportMgr.exportToDestination(
            ExportRequest(batchItems.filter { it.kind == ExportItemKind.JOURNAL }, ExportFormat.PDF),
            writer,
          ).getOrThrow()
        assertTrue(pdfReportDup.exportedFiles.any { it.fileName == "Field Journal (1).pdf" })

        // Export TXT & Markdown and verify readable content
        exportMgr.exportToDestination(ExportRequest(batchItems, ExportFormat.TXT, includeCoverImages = false, includeAudioRecordings = false), writer).getOrThrow()
        val txtFile = File(exportDir, "Field Journal.txt")
        assertTrue(txtFile.exists())
        val txtText = txtFile.readText()
        assertTrue(txtText.contains("Field Journal"))
        assertTrue(txtText.contains("Crisp mountain air."))
        assertTrue(txtText.contains("Quiet campfire notes."))

        exportMgr.exportToDestination(ExportRequest(batchItems, ExportFormat.MARKDOWN, includeCoverImages = false, includeAudioRecordings = false), writer).getOrThrow()
        val mdFile = File(exportDir, "Field Journal.md")
        assertTrue(mdFile.exists())
        val mdText = mdFile.readText()
        assertTrue(mdText.contains("# Field Journal"))
        assertTrue(mdText.contains("## Page 1 — Morning"))

        // Unlock protected note with PIN 1357 and verify its Markdown + encrypted audio export!
        assertTrue(sec.unlockWithCredential(ProtectedScope.NOTE, lockedNoteId, "1357") is UnlockOutcome.Success)
        val unlockedCatalog = exportMgr.loadExportableCatalog()
        val unlockedSecretItem = unlockedCatalog.first { it.id == lockedNoteId && it.kind == ExportItemKind.NOTE }
        assertTrue(unlockedSecretItem.isUnlocked)
        assertEquals("Locked Secret", unlockedSecretItem.displayTitle)
        val secretReport =
          exportMgr.exportToDestination(
            ExportRequest(listOf(unlockedSecretItem), ExportFormat.MARKDOWN, includeAudioRecordings = true),
            writer,
          ).getOrThrow()
        assertEquals(2, secretReport.totalFilesCount)
        assertTrue(File(exportDir, "Locked Secret.md").readText().contains("SECRET_EXPORT_CONTENT"))
        assertArrayEquals(secretAudioBytes, File(exportDir, "Locked Secret - Voice Secret.m4a").readBytes())
        encAudioFile.delete()
      } finally {
        db.close()
        exportDir.deleteRecursively()
        coverFile.delete()
        plainAudioFile.delete()
        secretPlainTemp.delete()
      }
      Unit
    }

  @Test
  fun `handles cancellation and insufficient storage safely without corrupting files`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildTestDb(context)
      val prefsRepo = createTestPrefsRepo(context)
      val sec =
        ProtectedContentSecurityManager(
          securityDao = db.securityDao(),
          journalDao = db.journalDao(),
          keystoreBackend = FakeKeystoreBackend(),
          audioAttachmentDao = db.audioAttachmentDao(),
        )
      val backupMgr =
        DeviceBackupManager(
          context = context,
          backupDao = db.backupDao(),
          preferencesRepository = prefsRepo,
          securityManager = sec,
          keystoreBackend = FakeKeystoreBackend(),
        )

      val cancelFile = File(context.cacheDir, "cancelled_${System.nanoTime()}.mmbackup")
      val lowSpaceFile = File(context.cacheDir, "lowspace_${System.nanoTime()}.mmbackup")
      try {
        db.noteDao().insertNote(NoteEntity(title = "Hello", content = "World"))

        // Cancellation leaves no partial destination file
        val cancelFlag = AtomicBoolean(true)
        val cancelledRes = backupMgr.createBackupToFile(cancelFile, "ValidPass123!".toCharArray(), isCancelled = { cancelFlag.get() })
        assertTrue(cancelledRes.isFailure)
        assertTrue(cancelledRes.exceptionOrNull() is CancellationException)
        assertFalse(cancelFile.exists())

        // Simulated insufficient storage via ShadowStatFs
        ShadowStatFs.registerStats(context.cacheDir.absolutePath, 100, 10, 10)
        val lowRes = backupMgr.createBackupToFile(lowSpaceFile, "ValidPass123!".toCharArray())
        assertTrue(lowRes.isFailure)
        assertTrue(lowRes.exceptionOrNull() is InsufficientBackupStorageException)
        assertFalse(lowSpaceFile.exists())
      } finally {
        ShadowStatFs.reset()
        db.close()
        cancelFile.delete()
        lowSpaceFile.delete()
      }
      Unit
    }

  @Test
  fun `app has zero internet permission for strictly offline privacy`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertFalse("App must not request INTERNET", perms.contains(android.Manifest.permission.INTERNET))
    assertFalse(
      "App must not request ACCESS_NETWORK_STATE",
      perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE),
    )
    assertFalse(
      "App must not request READ_EXTERNAL_STORAGE",
      perms.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE),
    )
    assertFalse(
      "App must not request WRITE_EXTERNAL_STORAGE",
      perms.contains(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
    )
  }

  @Test
  fun `settings screen shows Backup & Export options and enforces password and export lock gate`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context as MandMsApplication).container
    var lockedNoteId = -1L
    runBlocking {
      val note = NoteEntity(title = "UI Protected Note", content = "UI_SECRET_CONTENT")
      lockedNoteId = container.database.noteDao().insertNote(note)
      container.securityManager.protectNote(lockedNoteId, PrimaryAuthMethod.PIN, "2468").getOrThrow()
      container.securityManager.lockAll()
    }

    try {
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_backup"))
      composeRule.onNodeWithTag("settings_category_backup").performClick()
      composeRule.waitForIdle()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_backup_export_section"))
      composeRule.onNodeWithTag("backup_to_device_card").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("create_backup_button").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("restore_backup_button").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("export_to_device_card").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("export_to_device_button").performScrollTo().assertIsDisplayed()

      // Test Create Backup password mismatch validation
      composeRule.onNodeWithTag("create_backup_button").performScrollTo().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("backup_password_input").performScrollTo().performTextInput("StrongPass1")
      composeRule.onNodeWithTag("backup_password_confirm").performScrollTo().performTextInput("DifferentPass2")
      composeRule.onNodeWithTag("backup_password_continue").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("backup_password_error").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("backup_password_cancel").performClick()
      composeRule.waitForIdle()

      // Test Export to Device -> locked note triggers PIN gate -> after unlock, warns about unencrypted export
      composeRule.onNodeWithTag("export_to_device_button").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule
          .onAllNodes(hasTestTag("export_item_note_$lockedNoteId"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("export_format_txt").performClick()
      composeRule
        .onNodeWithTag("export_items_list")
        .performScrollToNode(hasTestTag("export_item_note_$lockedNoteId"))
      composeRule.onNodeWithTag("export_item_note_$lockedNoteId").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule
          .onAllNodes(hasTestTag("security_unlock_gate"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.waitForIdle()

      // SecurityUnlockGate appeared!
      composeRule.onNodeWithTag("security_unlock_gate").assertIsDisplayed()
      composeRule.onNodeWithTag("unlock_pin_input").performScrollTo().performTextInput("2468")
      composeRule.onNodeWithTag("unlock_submit_button").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(hasTestTag("security_unlock_gate")).fetchSemanticsNodes().isEmpty()
      }
      composeRule.waitForIdle()

      // Warning banner appears because unlocked protected note is selected
      composeRule.onNodeWithTag("export_unprotected_warning").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("export_dialog_cancel").performClick()
      composeRule.waitForIdle()
    } finally {
      runBlocking {
        container.securityManager.lockAll()
        if (lockedNoteId > 0L) {
          container.database.noteDao().deleteNoteAndProtection(lockedNoteId)
        }
      }
    }
  }
}
