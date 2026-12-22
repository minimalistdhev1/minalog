package com.example.data.repository

import android.content.Context
import com.example.audio.AudioPlaybackSource
import com.example.audio.AudioStorageHelper
import com.example.data.local.AudioAttachmentDao
import com.example.data.local.AudioAttachmentEntity
import com.example.security.CryptoEngine
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

data class AudioAttachmentDisplayModel(
  val id: Long,
  val displayName: String,
  val durationMs: Long,
  val isProtected: Boolean,
  val createdAt: Long,
)

interface AudioAttachmentRepository {
  fun observeForNote(noteId: Long): Flow<List<AudioAttachmentEntity>>

  fun observeForJournalPage(pageId: Long): Flow<List<AudioAttachmentEntity>>

  suspend fun getForNoteOnce(noteId: Long): Result<List<AudioAttachmentEntity>>

  suspend fun getForJournalPageOnce(pageId: Long): Result<List<AudioAttachmentEntity>>

  suspend fun getForJournalOnce(journalId: Long): Result<List<AudioAttachmentEntity>>

  suspend fun saveRecordedAudioForNote(
    noteId: Long,
    tempFile: File,
    durationMs: Long,
    isProtected: Boolean,
  ): Result<AudioAttachmentEntity>

  suspend fun saveRecordedAudioForJournalPage(
    journalId: Long,
    pageId: Long,
    tempFile: File,
    durationMs: Long,
    isProtected: Boolean,
  ): Result<AudioAttachmentEntity>

  suspend fun deleteAttachment(attachmentId: Long): Result<Unit>

  suspend fun deleteAllForNote(noteId: Long): Result<Unit>

  suspend fun deleteAllForJournal(journalId: Long): Result<Unit>

  suspend fun resolvePlaybackSource(attachment: AudioAttachmentEntity): Result<AudioPlaybackSource>

  fun mapToDisplayModels(
    entities: List<AudioAttachmentEntity>,
    scope: ProtectedScope,
    targetId: Long,
    isParentProtected: Boolean,
    isParentUnlocked: Boolean,
  ): List<AudioAttachmentDisplayModel>
}

class RoomAudioAttachmentRepository(
  private val context: Context,
  private val audioAttachmentDao: AudioAttachmentDao,
  private val securityManager: ProtectedContentSecurityManager,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AudioAttachmentRepository {

  override fun observeForNote(noteId: Long): Flow<List<AudioAttachmentEntity>> =
    audioAttachmentDao
      .observeForParent(AudioAttachmentEntity.SCOPE_NOTE, noteId)
      .catch { emit(emptyList()) }
      .flowOn(ioDispatcher)

  override fun observeForJournalPage(pageId: Long): Flow<List<AudioAttachmentEntity>> =
    audioAttachmentDao
      .observeForParent(AudioAttachmentEntity.SCOPE_JOURNAL_PAGE, pageId)
      .catch { emit(emptyList()) }
      .flowOn(ioDispatcher)

  override suspend fun getForNoteOnce(noteId: Long): Result<List<AudioAttachmentEntity>> =
    withContext(ioDispatcher) {
      runCatching {
        audioAttachmentDao.getForParentOnce(AudioAttachmentEntity.SCOPE_NOTE, noteId)
      }
    }

  override suspend fun getForJournalPageOnce(pageId: Long): Result<List<AudioAttachmentEntity>> =
    withContext(ioDispatcher) {
      runCatching {
        audioAttachmentDao.getForParentOnce(AudioAttachmentEntity.SCOPE_JOURNAL_PAGE, pageId)
      }
    }

  override suspend fun getForJournalOnce(journalId: Long): Result<List<AudioAttachmentEntity>> =
    withContext(ioDispatcher) {
      runCatching { audioAttachmentDao.getForJournalOnce(journalId) }
    }

  override suspend fun saveRecordedAudioForNote(
    noteId: Long,
    tempFile: File,
    durationMs: Long,
    isProtected: Boolean,
  ): Result<AudioAttachmentEntity> =
    saveAttachmentInternal(
      parentScope = AudioAttachmentEntity.SCOPE_NOTE,
      parentId = noteId,
      journalId = null,
      securityScope = ProtectedScope.NOTE,
      securityTargetId = noteId,
      tempFile = tempFile,
      durationMs = durationMs,
      isProtected = isProtected,
    )

  override suspend fun saveRecordedAudioForJournalPage(
    journalId: Long,
    pageId: Long,
    tempFile: File,
    durationMs: Long,
    isProtected: Boolean,
  ): Result<AudioAttachmentEntity> =
    saveAttachmentInternal(
      parentScope = AudioAttachmentEntity.SCOPE_JOURNAL_PAGE,
      parentId = pageId,
      journalId = journalId,
      securityScope = ProtectedScope.JOURNAL,
      securityTargetId = journalId,
      tempFile = tempFile,
      durationMs = durationMs,
      isProtected = isProtected,
    )

  private suspend fun saveAttachmentInternal(
    parentScope: String,
    parentId: Long,
    journalId: Long?,
    securityScope: ProtectedScope,
    securityTargetId: Long,
    tempFile: File,
    durationMs: Long,
    isProtected: Boolean,
  ): Result<AudioAttachmentEntity> =
    withContext(ioDispatcher) {
      runCatching {
        require(tempFile.exists() && tempFile.isFile && tempFile.length() > 0L) {
          "Recorded audio file is missing or empty."
        }
        val existingCount = audioAttachmentDao.getForParentOnce(parentScope, parentId).size
        val defaultName = "Recording ${existingCount + 1}"
        val now = System.currentTimeMillis()

        if (isProtected) {
          val placeholderId =
            audioAttachmentDao.insert(
              AudioAttachmentEntity(
                parentScope = parentScope,
                parentId = parentId,
                journalId = journalId,
                displayName = "",
                filePath = "",
                durationMs = 0L,
                isProtected = true,
                encryptedMetadata = null,
                encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
                createdAt = now,
                updatedAt = now,
              )
            )
          val destEncFile = AudioStorageHelper.createEncryptedAudioFile(context, placeholderId)
          val plainBytes = tempFile.readBytes()
          try {
            val encMeta =
              securityManager
                .encryptAndStoreAudioAttachment(
                  scope = securityScope,
                  targetId = securityTargetId,
                  attachmentId = placeholderId,
                  plainAudioBytes = plainBytes,
                  displayName = defaultName,
                  durationMs = durationMs,
                  destEncryptedFile = destEncFile,
                )
                .getOrElse { err ->
                  audioAttachmentDao.deleteById(placeholderId)
                  AudioStorageHelper.secureDeleteFile(destEncFile)
                  throw err
                }
            val finalized =
              AudioAttachmentEntity(
                id = placeholderId,
                parentScope = parentScope,
                parentId = parentId,
                journalId = journalId,
                displayName = "",
                filePath = destEncFile.absolutePath,
                durationMs = 0L,
                isProtected = true,
                encryptedMetadata = encMeta,
                encryptionVersion = CryptoEngine.CURRENT_ENCRYPTION_VERSION,
                createdAt = now,
                updatedAt = now,
              )
            audioAttachmentDao.update(finalized)
            AudioStorageHelper.secureDeleteFile(tempFile)
            finalized
          } finally {
            plainBytes.fill(0)
          }
        } else {
          val placeholderId =
            audioAttachmentDao.insert(
              AudioAttachmentEntity(
                parentScope = parentScope,
                parentId = parentId,
                journalId = journalId,
                displayName = defaultName,
                filePath = "",
                durationMs = durationMs,
                isProtected = false,
                createdAt = now,
                updatedAt = now,
              )
            )
          val destFile = AudioStorageHelper.createPlainAudioFile(context, placeholderId)
          try {
            destFile.parentFile?.mkdirs()
            if (!tempFile.renameTo(destFile)) {
              tempFile.copyTo(destFile, overwrite = true)
              AudioStorageHelper.secureDeleteFile(tempFile)
            }
            val finalized =
              AudioAttachmentEntity(
                id = placeholderId,
                parentScope = parentScope,
                parentId = parentId,
                journalId = journalId,
                displayName = defaultName,
                filePath = destFile.absolutePath,
                durationMs = durationMs,
                isProtected = false,
                createdAt = now,
                updatedAt = now,
              )
            audioAttachmentDao.update(finalized)
            finalized
          } catch (e: Exception) {
            audioAttachmentDao.deleteById(placeholderId)
            AudioStorageHelper.secureDeleteFile(destFile)
            throw e
          }
        }
      }
    }

  override suspend fun deleteAttachment(attachmentId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val existing = audioAttachmentDao.getById(attachmentId) ?: return@runCatching
        AudioStorageHelper.secureDeleteFile(existing.filePath)
        audioAttachmentDao.deleteById(attachmentId)
        Unit
      }
    }

  override suspend fun deleteAllForNote(noteId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val items = audioAttachmentDao.getForParentOnce(AudioAttachmentEntity.SCOPE_NOTE, noteId)
        items.forEach { AudioStorageHelper.secureDeleteFile(it.filePath) }
        audioAttachmentDao.deleteForParent(AudioAttachmentEntity.SCOPE_NOTE, noteId)
        Unit
      }
    }

  override suspend fun deleteAllForJournal(journalId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val items = audioAttachmentDao.getForJournalOnce(journalId)
        items.forEach { AudioStorageHelper.secureDeleteFile(it.filePath) }
        audioAttachmentDao.deleteForJournal(journalId)
        Unit
      }
    }

  override suspend fun resolvePlaybackSource(
    attachment: AudioAttachmentEntity,
  ): Result<AudioPlaybackSource> =
    withContext(ioDispatcher) {
      if (!attachment.isProtected) {
        runCatching { AudioPlaybackSource.PlainFile(attachment.filePath) }
      } else {
        val (scope, targetId) =
          when (attachment.parentScope) {
            AudioAttachmentEntity.SCOPE_NOTE -> ProtectedScope.NOTE to attachment.parentId
            AudioAttachmentEntity.SCOPE_JOURNAL_PAGE ->
              ProtectedScope.JOURNAL to (attachment.journalId ?: -1L)
            else -> return@withContext Result.failure(IllegalArgumentException("Unknown scope"))
          }
        securityManager
          .decryptAudioBytes(scope, targetId, attachment)
          .map { bytes -> AudioPlaybackSource.DecryptedBytes(bytes) }
      }
    }

  override fun mapToDisplayModels(
    entities: List<AudioAttachmentEntity>,
    scope: ProtectedScope,
    targetId: Long,
    isParentProtected: Boolean,
    isParentUnlocked: Boolean,
  ): List<AudioAttachmentDisplayModel> {
    if (isParentProtected && !isParentUnlocked) return emptyList()
    return entities.mapNotNull { entity ->
      if (!entity.isProtected) {
        AudioAttachmentDisplayModel(
          id = entity.id,
          displayName = entity.displayName.ifBlank { "Recording" },
          durationMs = entity.durationMs,
          isProtected = false,
          createdAt = entity.createdAt,
        )
      } else {
        val meta =
          securityManager.decryptAudioMetadata(scope, targetId, entity).getOrNull()
            ?: return@mapNotNull null
        AudioAttachmentDisplayModel(
          id = entity.id,
          displayName = meta.displayName,
          durationMs = meta.durationMs,
          isProtected = true,
          createdAt = entity.createdAt,
        )
      }
    }
  }
}
