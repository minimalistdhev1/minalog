package com.example.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import com.example.BuildConfig
import com.example.audio.AudioStorageHelper
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.BackupDao
import com.example.data.local.JournalEntity
import com.example.data.local.ProtectedRecordEntity
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.repository.NoteFilter
import com.example.data.repository.PreferencesRepository
import com.example.security.AndroidKeystoreBackend
import com.example.security.KeystoreBackend
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.ui.util.LocalImageStorageHelper
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class InsufficientBackupStorageException(message: String) : IOException(message)

class DeviceBackupManager(
  private val context: Context,
  private val backupDao: BackupDao,
  private val preferencesRepository: PreferencesRepository,
  private val securityManager: ProtectedContentSecurityManager,
  private val keystoreBackend: KeystoreBackend = AndroidKeystoreBackend(),
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext = context.applicationContext

  suspend fun createBackupToUri(
    destUri: Uri,
    passwordChars: CharArray,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<BackupCreateReport> =
    withContext(ioDispatcher) {
      val secretCopy = passwordChars.copyOf()
      val stagingDir = File(appContext.cacheDir, "backup_stage_${UUID.randomUUID()}").apply {
        mkdirs()
      }
      try {
        runCatching {
          require(secretCopy.size >= BackupConstants.MIN_BACKUP_PASSWORD_LENGTH) {
            "Backup password must be at least ${BackupConstants.MIN_BACKUP_PASSWORD_LENGTH} characters."
          }
          checkNotCancelled(isCancelled)

          onProgress(OperationProgress("Gathering notes, journals, and media…", 1, 5))
          val prepared = buildArchiveAndStageEncrypted(secretCopy, stagingDir, isCancelled, onProgress)

          checkNotCancelled(isCancelled)
          onProgress(OperationProgress("Writing backup to device storage…", 3, 5))
          val outStream =
            appContext.contentResolver.openOutputStream(destUri, "w")
              ?: appContext.contentResolver.openOutputStream(destUri)
              ?: throw IOException("Unable to open selected backup destination.")

          outStream.use { dest ->
            FileInputStream(prepared.encryptedFile).buffered().use { src ->
              copyWithCancellation(src, dest, isCancelled)
            }
            dest.flush()
          }

          checkNotCancelled(isCancelled)
          onProgress(OperationProgress("Verifying written backup integrity…", 4, 5))
          verifyWrittenArchiveAtUri(destUri, secretCopy, prepared.manifest, isCancelled)

          onProgress(OperationProgress("Backup complete", 5, 5))
          BackupCreateReport(
            formatVersion = prepared.manifest.formatVersion,
            createdAtEpochMs = prepared.manifest.createdAtEpochMs,
            archiveSizeBytes = prepared.encryptedFile.length(),
            notesCount = prepared.manifest.notesCount,
            affirmationsCount = prepared.manifest.affirmationsCount,
            journalsCount = prepared.manifest.journalsCount,
            pagesCount = prepared.manifest.journalPagesCount,
            mediaFilesCount = prepared.manifest.mediaEntries.size,
            protectedItemsCount = prepared.manifest.protectedItemsCount,
            skippedMissingMediaCount = prepared.manifest.skippedMissingMediaCount,
            verified = true,
          )
        }
      } finally {
        secretCopy.fill('\u0000')
        stagingDir.deleteRecursively()
      }
    }

  suspend fun createBackupToFile(
    destFile: File,
    passwordChars: CharArray,
    allowOverwrite: Boolean = false,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<BackupCreateReport> =
    withContext(ioDispatcher) {
      if (destFile.exists() && destFile.length() > 0L && !allowOverwrite) {
        return@withContext Result.failure(
          IOException("A backup file already exists at this location. Choose a different filename.")
        )
      }
      val tempOut =
        File(
          destFile.parentFile ?: appContext.cacheDir,
          ".${destFile.name}.${System.nanoTime()}.tmp",
        )
      val secretCopy = passwordChars.copyOf()
      val stagingDir = File(appContext.cacheDir, "backup_stage_${UUID.randomUUID()}").apply {
        mkdirs()
      }
      try {
        runCatching {
          require(secretCopy.size >= BackupConstants.MIN_BACKUP_PASSWORD_LENGTH) {
            "Backup password must be at least ${BackupConstants.MIN_BACKUP_PASSWORD_LENGTH} characters."
          }
          val prepared = buildArchiveAndStageEncrypted(secretCopy, stagingDir, isCancelled, onProgress)
          ensureAvailableStorage(destFile.parentFile ?: appContext.filesDir, prepared.encryptedFile.length() + 512 * 1024L)
          tempOut.parentFile?.mkdirs()
          FileOutputStream(tempOut).use { dest ->
            FileInputStream(prepared.encryptedFile).buffered().use { src ->
              copyWithCancellation(src, dest, isCancelled)
            }
            dest.flush()
            runCatching { dest.fd.sync() }
          }
          if (!tempOut.renameTo(destFile)) {
            tempOut.copyTo(destFile, overwrite = allowOverwrite)
            tempOut.delete()
          }
          FileInputStream(destFile).use { verifyIn ->
            verifyStreamAndManifest(verifyIn, secretCopy, prepared.manifest, isCancelled)
          }
          BackupCreateReport(
            formatVersion = prepared.manifest.formatVersion,
            createdAtEpochMs = prepared.manifest.createdAtEpochMs,
            archiveSizeBytes = destFile.length(),
            notesCount = prepared.manifest.notesCount,
            affirmationsCount = prepared.manifest.affirmationsCount,
            journalsCount = prepared.manifest.journalsCount,
            pagesCount = prepared.manifest.journalPagesCount,
            mediaFilesCount = prepared.manifest.mediaEntries.size,
            protectedItemsCount = prepared.manifest.protectedItemsCount,
            skippedMissingMediaCount = prepared.manifest.skippedMissingMediaCount,
            verified = true,
          )
        }.also { result ->
          if (result.isFailure) {
            runCatching { if (tempOut.exists()) tempOut.delete() }
          }
        }
      } finally {
        secretCopy.fill('\u0000')
        stagingDir.deleteRecursively()
        runCatching { if (tempOut.exists()) tempOut.delete() }
      }
    }

  suspend fun inspectAndVerifyBackup(
    sourceUri: Uri,
    passwordChars: CharArray,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<StagedRestoreSession> =
    withContext(ioDispatcher) {
      val inputProvider = {
        appContext.contentResolver.openInputStream(sourceUri)
          ?: throw IOException("Unable to read the selected backup file.")
      }
      inspectAndVerifyBackupFromStream(inputProvider, passwordChars, isCancelled, onProgress)
    }

  suspend fun inspectAndVerifyBackupFile(
    sourceFile: File,
    passwordChars: CharArray,
    isCancelled: () -> Boolean = { false },
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<StagedRestoreSession> =
    withContext(ioDispatcher) {
      if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
        return@withContext Result.failure(IOException("Selected backup file could not be found."))
      }
      inspectAndVerifyBackupFromStream(
        inputProvider = { FileInputStream(sourceFile) },
        passwordChars = passwordChars,
        isCancelled = isCancelled,
        onProgress = onProgress,
      )
    }

  private suspend fun inspectAndVerifyBackupFromStream(
    inputProvider: () -> java.io.InputStream,
    passwordChars: CharArray,
    isCancelled: () -> Boolean,
    onProgress: (OperationProgress) -> Unit,
  ): Result<StagedRestoreSession> {
    val secretCopy = passwordChars.copyOf()
    val workingDir = File(appContext.cacheDir, "restore_stage_${UUID.randomUUID()}").apply {
      mkdirs()
    }
    var keepWorkingDir = false
    return try {
      runCatching {
        checkNotCancelled(isCancelled)
        onProgress(OperationProgress("Reading encrypted backup…", 1, 4))
        val stagedEncrypted = File(workingDir, "backup.mmbackup")
        inputProvider().use { src ->
          FileOutputStream(stagedEncrypted).use { out ->
            copyWithCancellation(src, out, isCancelled)
            out.flush()
          }
        }
        ensureAvailableStorage(appContext.cacheDir, stagedEncrypted.length() * 2 + 2L * 1024L * 1024L)

        checkNotCancelled(isCancelled)
        onProgress(OperationProgress("Decrypting & verifying backup…", 2, 4))
        val decryptedZip = File(workingDir, "archive.zip")
        FileInputStream(stagedEncrypted).use { encIn ->
          FileOutputStream(decryptedZip).use { zipOut ->
            BackupCrypto.decryptStream(secretCopy, encIn, zipOut, isCancelled)
          }
        }
        stagedEncrypted.delete()

        checkNotCancelled(isCancelled)
        onProgress(OperationProgress("Checking manifest & media checksums…", 3, 4))
        val extractedDir = File(workingDir, "extracted").apply { mkdirs() }
        extractZipSafely(decryptedZip, extractedDir, isCancelled)
        decryptedZip.delete()

        val manifestFile = File(extractedDir, BackupConstants.MANIFEST_ENTRY)
        val dataFile = File(extractedDir, BackupConstants.DATA_ENTRY)
        require(manifestFile.exists() && dataFile.exists()) {
          "Backup archive is missing required manifest or database records."
        }

        val manifest = BackupJsonCodec.decodeManifest(manifestFile.readText(StandardCharsets.UTF_8))
        if (manifest.formatVersion > BackupConstants.BACKUP_FORMAT_VERSION) {
          throw BackupCryptoException(
            context.getString(com.example.R.string.backup_error_newer_version, manifest.formatVersion)
          )
        }
        val actualDataSha = BackupCrypto.sha256Hex(dataFile)
        if (!actualDataSha.equals(manifest.dataSha256, ignoreCase = true)) {
          throw BackupCryptoException("Backup integrity check failed (data checksum mismatch).")
        }

        manifest.mediaEntries.forEach { entry ->
          checkNotCancelled(isCancelled)
          val mediaFile = BackupCrypto.sanitizeZipEntryPath(extractedDir, entry.archivePath)
          if (!mediaFile.exists() || !mediaFile.isFile) {
            throw BackupCryptoException("Backup integrity check failed: missing ${entry.originalFileName}.")
          }
          val actualSha = BackupCrypto.sha256Hex(mediaFile)
          if (!actualSha.equals(entry.sha256, ignoreCase = true)) {
            throw BackupCryptoException(
              "Backup integrity check failed: corrupted media (${entry.originalFileName})."
            )
          }
        }

        val decoded = BackupJsonCodec.decodePayload(dataFile.readText(StandardCharsets.UTF_8))
        val preview =
          BackupPreviewSummary(
            formatVersion = manifest.formatVersion,
            appVersionName = manifest.appVersionName,
            createdAtEpochMs = manifest.createdAtEpochMs,
            notesCount = manifest.notesCount,
            affirmationsCount = manifest.affirmationsCount,
            favouritesCount = manifest.favouritesCount,
            journalsCount = manifest.journalsCount,
            pagesCount = manifest.journalPagesCount,
            coverImagesCount = manifest.coverImagesCount,
            audioCount = manifest.audioCount,
            protectedItemsCount = manifest.protectedItemsCount,
            hasWallpaper = manifest.hasTransparentWallpaper,
            skippedMissingMediaInBackup = manifest.skippedMissingMediaCount,
          )

        onProgress(OperationProgress("Backup verified", 4, 4))
        keepWorkingDir = true
        StagedRestoreSession(
          workingDir = workingDir,
          preview = preview,
          manifest = manifest,
          payload = decoded.payload,
          hadBiometricHints = decoded.hadBiometricHints,
        )
      }
    } finally {
      secretCopy.fill('\u0000')
      if (!keepWorkingDir) {
        workingDir.deleteRecursively()
      }
    }
  }

  suspend fun commitRestore(
    session: StagedRestoreSession,
    onProgress: (OperationProgress) -> Unit = {},
  ): Result<RestoreReport> =
    withContext(ioDispatcher) {
      val newlyWrittenFiles = mutableListOf<File>()
      val extractedDir = File(session.workingDir, "extracted")
      runCatching {
        onProgress(OperationProgress("Preparing local storage…", 1, 4))
        val coversDir = File(appContext.filesDir, "journal_covers").apply { mkdirs() }
        val noteWallpapersDir = File(appContext.filesDir, "note_wallpapers").apply { mkdirs() }
        val wallpapersDir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
        val audioDir = AudioStorageHelper.audioDirectory(appContext)

        val estimatedMediaBytes =
          session.manifest.mediaEntries.sumOf { it.sizeBytes } + 2L * 1024L * 1024L
        ensureAvailableStorage(appContext.filesDir, estimatedMediaBytes)

        val skippedMissing = mutableListOf<String>()
        var coversRestored = 0
        var audioRestored = 0

        onProgress(OperationProgress("Restoring media files…", 2, 4))
        val restoredCoverPathsByJournalId = mutableMapOf<Long, String>()
        session.payload.coverFileMapByJournalId.forEach { (journalId, archivePath) ->
          val src = BackupCrypto.sanitizeZipEntryPath(extractedDir, archivePath)
          if (src.exists() && src.isFile) {
            val fileName =
              session.manifest.mediaEntries
                .firstOrNull { it.archivePath == archivePath }
                ?.originalFileName ?: src.name
            val dest = File(coversDir, sanitizeFileName(fileName))
            val staging = File(coversDir, ".restore_${System.nanoTime()}_${dest.name}")
            src.copyTo(staging, overwrite = true)
            if (!staging.renameTo(dest)) {
              staging.copyTo(dest, overwrite = true)
              staging.delete()
            }
            newlyWrittenFiles.add(dest)
            restoredCoverPathsByJournalId[journalId] = dest.absolutePath
            coversRestored++
          } else {
            skippedMissing.add("Journal #$journalId cover image")
          }
        }

        val restoredAudioPathsById = mutableMapOf<Long, String>()
        session.payload.audioFileMapByAttachmentId.forEach { (attachmentId, archivePath) ->
          val src = BackupCrypto.sanitizeZipEntryPath(extractedDir, archivePath)
          if (src.exists() && src.isFile) {
            val fileName =
              session.manifest.mediaEntries
                .firstOrNull { it.archivePath == archivePath }
                ?.originalFileName ?: src.name
            val dest = File(audioDir, sanitizeFileName(fileName))
            val staging = File(audioDir, ".restore_${System.nanoTime()}_${dest.name}")
            src.copyTo(staging, overwrite = true)
            if (!staging.renameTo(dest)) {
              staging.copyTo(dest, overwrite = true)
              staging.delete()
            }
            newlyWrittenFiles.add(dest)
            restoredAudioPathsById[attachmentId] = dest.absolutePath
            audioRestored++
          } else {
            skippedMissing.add("Audio attachment #$attachmentId")
          }
        }

        var restoredWallpaperPath: String? = null
        val wallpaperArchive = session.payload.wallpaperArchivePath
        if (!wallpaperArchive.isNullOrBlank()) {
          val src = BackupCrypto.sanitizeZipEntryPath(extractedDir, wallpaperArchive)
          if (src.exists() && src.isFile) {
            val fileName =
              session.manifest.mediaEntries
                .firstOrNull { it.archivePath == wallpaperArchive }
                ?.originalFileName
                ?: session.payload.preferences.transparentWallpaperFileName
                ?: src.name
            val dest = File(wallpapersDir, sanitizeFileName(fileName))
            val staging = File(wallpapersDir, ".restore_${System.nanoTime()}_${dest.name}")
            src.copyTo(staging, overwrite = true)
            if (!staging.renameTo(dest)) {
              staging.copyTo(dest, overwrite = true)
              staging.delete()
            }
            newlyWrittenFiles.add(dest)
            restoredWallpaperPath = dest.absolutePath
          } else {
            skippedMissing.add("Transparent theme wallpaper")
          }
        }

        val restoredNoteWallpaperPathsById = mutableMapOf<Long, String>()
        session.payload.noteWallpaperMapByNoteId.forEach { (noteId, archivePath) ->
          val src = BackupCrypto.sanitizeZipEntryPath(extractedDir, archivePath)
          if (src.exists() && src.isFile) {
            val fileName =
              session.manifest.mediaEntries
                .firstOrNull { it.archivePath == archivePath }
                ?.originalFileName ?: src.name
            val dest = File(noteWallpapersDir, sanitizeFileName(fileName))
            val staging = File(noteWallpapersDir, ".restore_${System.nanoTime()}_${dest.name}")
            src.copyTo(staging, overwrite = true)
            if (!staging.renameTo(dest)) {
              staging.copyTo(dest, overwrite = true)
              staging.delete()
            }
            newlyWrittenFiles.add(dest)
            restoredNoteWallpaperPathsById[noteId] = dest.absolutePath
          } else {
            skippedMissing.add("Note #$noteId wallpaper")
          }
        }

        val updatedNotes =
          session.payload.notes.map { note ->
            val newWallpaper = restoredNoteWallpaperPathsById[note.id] ?: note.wallpaperPath
            note.copy(wallpaperPath = newWallpaper)
          }

        val updatedJournals =
          session.payload.journals.map { journal ->
            val newCover = restoredCoverPathsByJournalId[journal.id] ?: journal.coverImagePath
            journal.copy(coverImagePath = newCover)
          }

        val updatedAudio =
          session.payload.audioAttachments.map { audio ->
            val newPath = restoredAudioPathsById[audio.id].orEmpty()
            audio.copy(filePath = newPath)
          }

        // Capture old files before DB replacement so obsolete files are cleaned up ONLY after DB commit
        val previousProtected = backupDao.getAllProtectedRecordsOnce()
        val previousWallpaperPath = preferencesRepository.transparentWallpaper.first().filePath
        val oldFilesToPotentiallyClean =
          collectOwnedMediaPaths(
            coversDir,
            noteWallpapersDir,
            wallpapersDir,
            audioDir,
            previousWallpaperPath,
          )

        onProgress(OperationProgress("Restoring database & preferences…", 3, 4))
        securityManager.lockAll()

        backupDao.replaceAllForRestore(
          notes = updatedNotes,
          journals = updatedJournals,
          pages = session.payload.pages,
          audio = updatedAudio,
          protectedRecords = session.payload.protectedRecords,
        )

        restorePreferences(session.payload.preferences, restoredWallpaperPath)

        // Remove stale Keystore aliases for both previous and restored protected items
        previousProtected.forEach { rec ->
          rec.biometricKeyAlias?.let { runCatching { keystoreBackend.deleteKey(it) } }
          rec.deviceCredentialKeyAlias?.let { runCatching { keystoreBackend.deleteKey(it) } }
          runCatching {
            val scope = ProtectedScope.valueOf(rec.scope)
            keystoreBackend.deleteKey(securityManager.biometricAlias(scope, rec.targetId))
            keystoreBackend.deleteKey(securityManager.deviceCredentialAlias(scope, rec.targetId))
          }
        }
        session.payload.protectedRecords.forEach { rec ->
          runCatching {
            val scope = ProtectedScope.valueOf(rec.scope)
            keystoreBackend.deleteKey(securityManager.biometricAlias(scope, rec.targetId))
            keystoreBackend.deleteKey(securityManager.deviceCredentialAlias(scope, rec.targetId))
          }
        }

        // Clean up obsolete files from prior device state without deleting newly restored files
        val keepSet = newlyWrittenFiles.map { it.canonicalPath }.toSet()
        oldFilesToPotentiallyClean.forEach { oldFile ->
          if (oldFile.canonicalPath !in keepSet) {
            runCatching {
              LocalImageStorageHelper.evictCacheForPath(oldFile.absolutePath)
              AudioStorageHelper.secureDeleteFile(oldFile)
            }
          }
        }
        newlyWrittenFiles.forEach { LocalImageStorageHelper.evictCacheForPath(it.absolutePath) }

        val restoredProtectedInfo =
          session.payload.protectedRecords.map { rec ->
            RestoredProtectedItemInfo(
              scope = rec.scope,
              targetId = rec.targetId,
              authMethod = PrimaryAuthMethod.fromStoredName(rec.authMethod),
              hadBiometricBeforeBackup = session.hadBiometricHints[rec.recordKey] == true,
            )
          }

        onProgress(OperationProgress("Restore complete", 4, 4))
        RestoreReport(
          notesRestored = session.payload.notes.size,
          affirmationsRestored = session.payload.notes.count { it.isDailyAffirmation },
          journalsRestored = updatedJournals.size,
          pagesRestored = session.payload.pages.size,
          coverImagesRestored = coversRestored,
          audioFilesRestored = audioRestored,
          protectedItemsRestored = restoredProtectedInfo,
          skippedMissingMedia = skippedMissing,
          biometricBindingsReset =
            restoredProtectedInfo.any { it.hadBiometricBeforeBackup } ||
              restoredProtectedInfo.isNotEmpty(),
        )
      }.onFailure {
        // Atomic cleanup of newly staged media if commit failed
        newlyWrittenFiles.forEach { f -> runCatching { AudioStorageHelper.secureDeleteFile(f) } }
      }.also {
        session.cleanup()
      }
    }

  private data class StagedEncryptedArchive(
    val encryptedFile: File,
    val manifest: BackupManifest,
  )

  private suspend fun buildArchiveAndStageEncrypted(
    passwordChars: CharArray,
    stagingDir: File,
    isCancelled: () -> Boolean,
    onProgress: (OperationProgress) -> Unit,
  ): StagedEncryptedArchive {
    val notes = backupDao.getAllNotesOnce()
    val journals = backupDao.getAllJournalsOnce()
    val pages = backupDao.getAllPagesOnce()
    val audioList = backupDao.getAllAudioOnce()
    val rawProtected = backupDao.getAllProtectedRecordsOnce()

    val themeMode = preferencesRepository.themeMode.first()
    val appFontFamily = preferencesRepository.appFontFamily.first()
    val wallpaperConfig = preferencesRepository.transparentWallpaper.first()
    val selectedAffirmationId = preferencesRepository.selectedAffirmationId.first()
    val lastOpenedJournalId = preferencesRepository.lastOpenedJournalId.first()
    val libraryViewMode = preferencesRepository.journalLibraryViewMode.first()
    val homeSortOrder = preferencesRepository.homeSortOrder.first()
    val homeViewModes =
      NoteFilter.entries.associate { filter ->
        filter.name to preferencesRepository.observeHomeViewMode(filter).first().name
      }
    val widgetDefaults = preferencesRepository.widgetDefaults.first()

    val savedCustomTextColors = preferencesRepository.savedCustomTextColors.first()
    val affirmationSchedule = preferencesRepository.affirmationScheduleConfig.first()

    val mediaToPack = mutableListOf<Pair<BackupMediaManifestEntry, File>>()
    val coverMap = mutableMapOf<Long, String>()
    val noteWallpaperMap = mutableMapOf<Long, String>()
    val audioMap = mutableMapOf<Long, String>()
    var skippedMissing = 0

    // Gather per-note wallpaper images (skipping bundled asset:// covers which are preserved as URIs)
    notes.forEach { note ->
      val path = note.wallpaperPath
      if (!path.isNullOrBlank() && !path.startsWith(LocalImageStorageHelper.ASSET_URI_PREFIX)) {
        val file = LocalImageStorageHelper.resolveReadableImageFile(path, appContext)
        if (file != null && file.exists() && file.isFile && file.length() > 0L) {
          val archivePath = "${BackupConstants.MEDIA_NOTE_WALLPAPERS_DIR}${note.id}_${file.name}"
          val sha = BackupCrypto.sha256Hex(file)
          mediaToPack.add(
            BackupMediaManifestEntry(
              archivePath = archivePath,
              category = "note_wallpaper",
              originalFileName = file.name,
              sizeBytes = file.length(),
              sha256 = sha,
            ) to file
          )
          noteWallpaperMap[note.id] = archivePath
        } else {
          skippedMissing++
        }
      }
    }

    // Gather journal cover pictures (including locked protected journals via naming convention; skip bundled asset:// covers)
    journals.forEach { journal ->
      val coverPath = journal.coverImagePath
      if (coverPath?.startsWith(LocalImageStorageHelper.ASSET_URI_PREFIX) == true) {
        return@forEach
      }
      val file = resolveJournalCoverFileForBackup(journal)
      if (file != null && file.exists() && file.isFile && file.length() > 0L) {
        val archivePath = "${BackupConstants.MEDIA_COVERS_DIR}${journal.id}_${file.name}"
        val sha = BackupCrypto.sha256Hex(file)
        mediaToPack.add(
          BackupMediaManifestEntry(
            archivePath = archivePath,
            category = "journal_cover",
            originalFileName = file.name,
            sizeBytes = file.length(),
            sha256 = sha,
          ) to file
        )
        coverMap[journal.id] = archivePath
      } else if (!coverPath.isNullOrBlank()) {
        skippedMissing++
      }
    }

    // Gather audio attachments
    audioList.forEach { audio ->
      val file = resolveAudioFileForBackup(audio)
      if (file != null && file.exists() && file.isFile && file.length() > 0L) {
        val archivePath = "${BackupConstants.MEDIA_AUDIO_DIR}${audio.id}_${file.name}"
        val sha = BackupCrypto.sha256Hex(file)
        mediaToPack.add(
          BackupMediaManifestEntry(
            archivePath = archivePath,
            category = "audio",
            originalFileName = file.name,
            sizeBytes = file.length(),
            sha256 = sha,
          ) to file
        )
        audioMap[audio.id] = archivePath
      } else if (audio.filePath.isNotBlank()) {
        skippedMissing++
      }
    }

    // Gather transparent theme wallpaper
    var wallpaperArchivePath: String? = null
    var wallpaperFileName: String? = null
    if (!wallpaperConfig.filePath.isNullOrBlank()) {
      val wpFile = LocalImageStorageHelper.resolveReadableImageFile(wallpaperConfig.filePath, appContext)
      if (wpFile != null && wpFile.exists() && wpFile.isFile && wpFile.length() > 0L) {
        val archivePath = "${BackupConstants.MEDIA_WALLPAPER_DIR}${wpFile.name}"
        val sha = BackupCrypto.sha256Hex(wpFile)
        mediaToPack.add(
          BackupMediaManifestEntry(
            archivePath = archivePath,
            category = "wallpaper",
            originalFileName = wpFile.name,
            sizeBytes = wpFile.length(),
            sha256 = sha,
          ) to wpFile
        )
        wallpaperArchivePath = archivePath
        wallpaperFileName = wpFile.name
      } else {
        skippedMissing++
      }
    }

    val totalMediaBytes = mediaToPack.sumOf { it.first.sizeBytes }
    ensureAvailableStorage(stagingDir, totalMediaBytes * 2 + 2L * 1024L * 1024L)

    val sanitizedProtected = mutableListOf<ProtectedRecordEntity>()
    val bioHints = mutableMapOf<String, Boolean>()
    rawProtected.forEach { rec ->
      bioHints[rec.recordKey] = rec.biometricEnabled
      sanitizedProtected.add(
        rec.copy(
          biometricEnabled = false,
          biometricWrappedDekBase64 = null,
          biometricKeyAlias = null,
          hardwareBackedReported = false,
          failedAttempts = 0,
          lockoutUntilEpochMs = 0L,
          recoveryFailedAttempts = 0,
          recoveryLockoutUntilEpochMs = 0L,
          deviceCredentialEnabled = false,
          deviceCredentialWrappedDekBase64 = null,
          deviceCredentialKeyAlias = null,
        )
      )
    }

    val prefsPayload =
      BackupPreferencesPayload(
        themeMode = themeMode.name,
        appFontFamily = appFontFamily.name,
        transparentWallpaperFileName = wallpaperFileName,
        transparentWallpaperVersion = wallpaperConfig.version,
        selectedAffirmationId = selectedAffirmationId,
        lastOpenedJournalId = lastOpenedJournalId,
        journalLibraryViewMode = libraryViewMode.name,
        homeSortOrder = homeSortOrder.name,
        homeViewModes = homeViewModes,
        widgetDefaultsColorPreset = widgetDefaults.colorPreset.name,
        widgetDefaultsCustomColorArgb = widgetDefaults.customColorArgb,
        widgetDefaultsTextSizeSp = widgetDefaults.textSizeSp,
        widgetDefaultsFontFamily = widgetDefaults.fontFamily.name,
        widgetDefaultsLayoutPreset = widgetDefaults.layoutPreset.name,
        widgetDefaultsAppearanceMode = widgetDefaults.appearanceMode.name,
        savedCustomTextColorsHex =
          savedCustomTextColors.map { com.example.ui.components.formatHexColor(it) },
        affirmationHeaderTextColorArgb = affirmationSchedule.headerTextColorArgb,
        affirmationHeaderCoverAssetUri =
          affirmationSchedule.headerCoverPath?.takeIf {
            it.startsWith(LocalImageStorageHelper.ASSET_URI_PREFIX)
          },
      )

    val payload =
      BackupPayloadData(
        notes = notes,
        journals = journals,
        pages = pages,
        audioAttachments = audioList,
        protectedRecords = sanitizedProtected,
        preferences = prefsPayload,
        coverFileMapByJournalId = coverMap,
        audioFileMapByAttachmentId = audioMap,
        wallpaperArchivePath = wallpaperArchivePath,
        noteWallpaperMapByNoteId = noteWallpaperMap,
      )

    val dataBytes = BackupJsonCodec.encodePayload(payload, bioHints).toByteArray(StandardCharsets.UTF_8)
    val dataSha = BackupCrypto.sha256Hex(dataBytes)
    val manifest =
      BackupManifest(
        formatVersion = BackupConstants.BACKUP_FORMAT_VERSION,
        appVersionName = resolveAppVersionName(),
        createdAtEpochMs = System.currentTimeMillis(),
        dataSha256 = dataSha,
        notesCount = notes.size,
        affirmationsCount = notes.count { it.isDailyAffirmation },
        favouritesCount = notes.count { it.isFavourite } + journals.count { it.isFavourite },
        journalsCount = journals.size,
        journalPagesCount = pages.size,
        coverImagesCount = coverMap.size,
        audioCount = audioMap.size,
        protectedItemsCount = sanitizedProtected.size,
        hasTransparentWallpaper = wallpaperArchivePath != null,
        skippedMissingMediaCount = skippedMissing,
        mediaEntries = mediaToPack.map { it.first },
      )

    val zipFile = File(stagingDir, "plain_payload.zip")
    val encryptedFile = File(stagingDir, "backup.mmbackup")
    try {
      ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
        zos.putNextEntry(ZipEntry(BackupConstants.MANIFEST_ENTRY))
        zos.write(BackupJsonCodec.encodeManifest(manifest).toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()

        zos.putNextEntry(ZipEntry(BackupConstants.DATA_ENTRY))
        zos.write(dataBytes)
        zos.closeEntry()

        mediaToPack.forEach { (entry, file) ->
          checkNotCancelled(isCancelled)
          zos.putNextEntry(ZipEntry(entry.archivePath))
          FileInputStream(file).buffered().use { fis -> copyWithCancellation(fis, zos, isCancelled) }
          zos.closeEntry()
        }
      }

      checkNotCancelled(isCancelled)
      onProgress(OperationProgress("Encrypting backup archive…", 2, 5))
      FileInputStream(zipFile).use { zipIn ->
        FileOutputStream(encryptedFile).use { encOut ->
          BackupCrypto.encryptStream(
            passwordChars = passwordChars,
            plaintextZipInput = zipIn,
            encryptedOutput = encOut,
            isCancelled = isCancelled,
          )
        }
      }
    } finally {
      runCatching { if (zipFile.exists()) zipFile.delete() }
    }
    return StagedEncryptedArchive(encryptedFile = encryptedFile, manifest = manifest)
  }

  private fun verifyWrittenArchiveAtUri(
    destUri: Uri,
    passwordChars: CharArray,
    expectedManifest: BackupManifest,
    isCancelled: () -> Boolean,
  ) {
    val input =
      appContext.contentResolver.openInputStream(destUri)
        ?: throw IOException("Backup could not be opened for post-write verification.")
    input.use { stream ->
      verifyStreamAndManifest(stream, passwordChars, expectedManifest, isCancelled)
    }
  }

  private fun verifyStreamAndManifest(
    encryptedStream: java.io.InputStream,
    passwordChars: CharArray,
    expectedManifest: BackupManifest,
    isCancelled: () -> Boolean,
  ) {
    val verifyDir = File(appContext.cacheDir, "backup_verify_${UUID.randomUUID()}").apply {
      mkdirs()
    }
    try {
      val decryptedZip = File(verifyDir, "verify.zip")
      FileOutputStream(decryptedZip).use { out ->
        BackupCrypto.decryptStream(passwordChars, encryptedStream, out, isCancelled)
      }
      val extracted = File(verifyDir, "extracted").apply { mkdirs() }
      extractZipSafely(decryptedZip, extracted, isCancelled)
      val manifestFile = File(extracted, BackupConstants.MANIFEST_ENTRY)
      val dataFile = File(extracted, BackupConstants.DATA_ENTRY)
      if (!manifestFile.exists() || !dataFile.exists()) {
        throw BackupCryptoException("Written backup verification failed: archive incomplete.")
      }
      val parsed = BackupJsonCodec.decodeManifest(manifestFile.readText(StandardCharsets.UTF_8))
      if (
        !parsed.dataSha256.equals(expectedManifest.dataSha256, ignoreCase = true) ||
          !BackupCrypto.sha256Hex(dataFile).equals(expectedManifest.dataSha256, ignoreCase = true)
      ) {
        throw BackupCryptoException("Written backup verification failed: checksum mismatch.")
      }
      expectedManifest.mediaEntries.forEach { entry ->
        val f = BackupCrypto.sanitizeZipEntryPath(extracted, entry.archivePath)
        if (!f.exists() || !BackupCrypto.sha256Hex(f).equals(entry.sha256, ignoreCase = true)) {
          throw BackupCryptoException("Written backup verification failed: ${entry.originalFileName}.")
        }
      }
    } finally {
      verifyDir.deleteRecursively()
    }
  }

  private fun extractZipSafely(
    zipFile: File,
    destDir: File,
    isCancelled: () -> Boolean,
  ) {
    ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
      val buffer = ByteArray(16 * 1024)
      while (true) {
        checkNotCancelled(isCancelled)
        val entry = zis.nextEntry ?: break
        if (entry.isDirectory) {
          val dir = BackupCrypto.sanitizeZipEntryPath(destDir, entry.name)
          dir.mkdirs()
          zis.closeEntry()
          continue
        }
        val outFile = BackupCrypto.sanitizeZipEntryPath(destDir, entry.name)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { out ->
          while (true) {
            checkNotCancelled(isCancelled)
            val read = zis.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
          }
          out.flush()
        }
        zis.closeEntry()
      }
    }
  }

  private fun resolveJournalCoverFileForBackup(journal: JournalEntity): File? {
    if (!journal.coverImagePath.isNullOrBlank()) {
      LocalImageStorageHelper.resolveReadableImageFile(journal.coverImagePath, appContext)?.let {
        return it
      }
    }
    if (journal.isProtected) {
      val coversDir = File(appContext.filesDir, "journal_covers")
      if (coversDir.exists() && coversDir.isDirectory) {
        val prefix = "journal_cover_${journal.id}_"
        return coversDir
          .listFiles()
          ?.filter { it.isFile && it.name.startsWith(prefix) && it.length() > 0L }
          ?.maxByOrNull { it.lastModified() }
      }
    }
    return null
  }

  private fun resolveAudioFileForBackup(audio: AudioAttachmentEntity): File? {
    if (audio.filePath.isNotBlank()) {
      val direct = File(audio.filePath)
      if (direct.exists() && direct.isFile && direct.length() > 0L) return direct
      val basename = direct.name
      if (basename.isNotBlank()) {
        val fallback = File(AudioStorageHelper.audioDirectory(appContext), basename)
        if (fallback.exists() && fallback.isFile && fallback.length() > 0L) return fallback
      }
    }
    return null
  }

  private fun collectOwnedMediaPaths(
    coversDir: File,
    noteWallpapersDir: File,
    wallpapersDir: File,
    audioDir: File,
    currentWallpaperPath: String?,
  ): List<File> {
    val result = mutableListOf<File>()
    listOf(coversDir, noteWallpapersDir, wallpapersDir, audioDir).forEach { dir ->
      dir.listFiles()?.filter { it.isFile }?.forEach { result.add(it) }
    }
    if (!currentWallpaperPath.isNullOrBlank()) {
      val f = File(currentWallpaperPath)
      if (f.exists() && f.isFile) result.add(f)
    }
    return result
  }

  private suspend fun restorePreferences(
    prefs: BackupPreferencesPayload,
    restoredWallpaperPath: String?,
  ) {
    val theme = ThemeMode.entries.firstOrNull { it.name == prefs.themeMode } ?: ThemeMode.LIGHT
    val font = AppFontFamily.fromStoredName(prefs.appFontFamily)
    val libraryMode = JournalLibraryViewMode.fromStoredName(prefs.journalLibraryViewMode)
    val sortOrder = HomeSortOrder.fromStoredName(prefs.homeSortOrder)
    val widgetDefaults =
      WidgetDefaultsConfig(
        colorPreset = WidgetColorPreset.fromStoredName(prefs.widgetDefaultsColorPreset),
        customColorArgb = prefs.widgetDefaultsCustomColorArgb,
        textSizeSp = prefs.widgetDefaultsTextSizeSp,
        fontFamily = WidgetFontFamily.fromStoredName(prefs.widgetDefaultsFontFamily),
        layoutPreset = WidgetLayoutPreset.fromStoredName(prefs.widgetDefaultsLayoutPreset),
        appearanceMode = WidgetAppearanceMode.fromStoredName(prefs.widgetDefaultsAppearanceMode),
      )

    preferencesRepository.setThemeMode(theme)
    preferencesRepository.setAppFontFamily(font)
    preferencesRepository.setTransparentWallpaper(
      restoredWallpaperPath,
      if (restoredWallpaperPath != null) System.currentTimeMillis() else 0L,
    )
    preferencesRepository.setSelectedAffirmationId(prefs.selectedAffirmationId)
    preferencesRepository.setLastOpenedJournalId(prefs.lastOpenedJournalId)
    preferencesRepository.setJournalLibraryViewMode(libraryMode)
    preferencesRepository.setHomeSortOrder(sortOrder)
    NoteFilter.entries.forEach { filter ->
      val modeName = prefs.homeViewModes[filter.name]
      preferencesRepository.setHomeViewMode(filter, JournalLibraryViewMode.fromStoredName(modeName))
    }
    preferencesRepository.setWidgetDefaults(widgetDefaults)
    val restoredCustomColors =
      prefs.savedCustomTextColorsHex.mapNotNull { com.example.ui.components.parseHexColorArgb(it) }
    preferencesRepository.setSavedCustomTextColors(restoredCustomColors)
    if (prefs.affirmationHeaderTextColorArgb != null || prefs.affirmationHeaderCoverAssetUri != null) {
      val currentAff = preferencesRepository.affirmationScheduleConfig.first()
      preferencesRepository.setAffirmationScheduleConfig(
        currentAff.copy(
          headerTextColorArgb = prefs.affirmationHeaderTextColorArgb ?: currentAff.headerTextColorArgb,
          headerCoverPath = prefs.affirmationHeaderCoverAssetUri ?: currentAff.headerCoverPath,
        )
      )
    }
  }

  private fun ensureAvailableStorage(targetDir: File, requiredBytes: Long) {
    val existingDir = targetDir.takeIf { it.exists() } ?: appContext.filesDir
    val available = runCatching { StatFs(existingDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
    if (available in 1L until requiredBytes) {
      val neededMb = ((requiredBytes + 1024L * 1024L - 1L) / (1024L * 1024L)).coerceAtLeast(1L)
      throw InsufficientBackupStorageException(
        "Insufficient device storage (about ${neededMb} MB free space required)."
      )
    }
  }

  private fun copyWithCancellation(
    input: java.io.InputStream,
    output: OutputStream,
    isCancelled: () -> Boolean,
  ) {
    val buffer = ByteArray(16 * 1024)
    while (true) {
      checkNotCancelled(isCancelled)
      val read = input.read(buffer)
      if (read <= 0) break
      output.write(buffer, 0, read)
    }
  }

  private fun checkNotCancelled(isCancelled: () -> Boolean) {
    if (isCancelled()) throw CancellationException("Operation cancelled.")
  }

  private fun sanitizeFileName(raw: String): String {
    val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\u0000]"), "_").trim()
    return cleaned.ifBlank { "restored_file_${System.nanoTime()}" }
  }

  private fun resolveAppVersionName(): String {
    return runCatching {
      val pm = appContext.packageManager
      val pkgInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(
            appContext.packageName,
            android.content.pm.PackageManager.PackageInfoFlags.of(0),
          )
        } else {
          @Suppress("DEPRECATION") pm.getPackageInfo(appContext.packageName, 0)
        }
      pkgInfo.versionName ?: BuildConfig.VERSION_NAME
    }.getOrElse { BuildConfig.VERSION_NAME }
  }
}
