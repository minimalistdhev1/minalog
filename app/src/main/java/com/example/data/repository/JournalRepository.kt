package com.example.data.repository

import com.example.data.local.JournalDao
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.JournalSummaryRow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

interface JournalRepository {
  fun observeJournalSummaries(): Flow<List<JournalSummaryRow>>

  fun observeJournalById(journalId: Long): Flow<JournalEntity?>

  fun observePagesForJournal(journalId: Long): Flow<List<JournalPageEntity>>

  suspend fun getJournalById(journalId: Long): Result<JournalEntity?>

  suspend fun getPagesForJournalOnce(journalId: Long): Result<List<JournalPageEntity>>

  suspend fun createJournal(
    title: String,
    coverImagePath: String? = null,
    journalType: String = JournalEntity.JOURNAL_TYPE_TEXT,
    spineColorArgb: Int? = null,
  ): Result<Long>

  suspend fun updateJournal(journal: JournalEntity): Result<Unit>

  suspend fun updateCoverImagePath(journalId: Long, coverImagePath: String?): Result<Unit> =
    Result.success(Unit)

  suspend fun updateSpineColor(journalId: Long, spineColorArgb: Int): Result<Unit> =
    Result.success(Unit)

  suspend fun toggleFavourite(journalId: Long, isFavourite: Boolean): Result<Unit> =
    Result.success(Unit)

  suspend fun ensureInitialSpineColors(): Result<Unit> = Result.success(Unit)

  suspend fun deleteJournal(journalId: Long): Result<Unit>

  suspend fun moveJournalToTrash(
    journalId: Long,
    deletedAtEpochMs: Long = System.currentTimeMillis(),
  ): Result<Unit> = deleteJournal(journalId)

  suspend fun restoreJournalFromTrash(journalId: Long): Result<Unit> = Result.success(Unit)

  fun observeTrashedJournalSummaries(): Flow<List<JournalSummaryRow>> =
    kotlinx.coroutines.flow.flowOf(emptyList())

  suspend fun purgeExpiredTrashedJournals(cutoffEpochMs: Long): Result<Int> = Result.success(0)

  suspend fun updateTextColor(journalId: Long, textColorArgb: Int?): Result<Unit> =
    Result.success(Unit)

  suspend fun appendPage(
    journalId: Long,
    title: String = "",
    content: String = "",
    isProtected: Boolean = false,
    encryptedTitle: String? = null,
    encryptedContent: String? = null,
    encryptionVersion: Int = 0,
  ): Result<JournalPageEntity>

  suspend fun updatePage(page: JournalPageEntity): Result<Unit>

  suspend fun deletePage(pageId: Long): Result<Unit>

  suspend fun updateLastOpenedPage(journalId: Long, pageId: Long?): Result<Unit>

  suspend fun isCoverPathReferencedElsewhere(coverPath: String, excludeJournalId: Long): Boolean =
    false
}

class RoomJournalRepository(
  private val journalDao: JournalDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val audioAttachmentRepository: AudioAttachmentRepository? = null,
) : JournalRepository {

  override fun observeJournalSummaries(): Flow<List<JournalSummaryRow>> =
    journalDao.observeJournalSummaries().catch { emit(emptyList()) }.flowOn(ioDispatcher)

  override fun observeJournalById(journalId: Long): Flow<JournalEntity?> =
    journalDao.observeJournalById(journalId).catch { emit(null) }.flowOn(ioDispatcher)

  override fun observePagesForJournal(journalId: Long): Flow<List<JournalPageEntity>> =
    journalDao.observePagesForJournal(journalId).catch { emit(emptyList()) }.flowOn(ioDispatcher)

  override suspend fun getJournalById(journalId: Long): Result<JournalEntity?> =
    withContext(ioDispatcher) { runCatching { journalDao.getJournalById(journalId) } }

  override suspend fun getPagesForJournalOnce(journalId: Long): Result<List<JournalPageEntity>> =
    withContext(ioDispatcher) { runCatching { journalDao.getPagesForJournalOnce(journalId) } }

  override suspend fun createJournal(
    title: String,
    coverImagePath: String?,
    journalType: String,
    spineColorArgb: Int?,
  ): Result<Long> =
    withContext(ioDispatcher) {
      runCatching {
        val now = System.currentTimeMillis()
        val journal =
          JournalEntity(
            title = title.trim().ifBlank { "My Journal" },
            coverImagePath = coverImagePath,
            journalType = journalType,
            spineColorArgb = spineColorArgb,
            createdAt = now,
            updatedAt = now,
          )
        val firstPage =
          JournalPageEntity(
            journalId = 0L,
            pageNumber = 1,
            title = "",
            content = "",
            createdAt = now,
            updatedAt = now,
          )
        val (journalId, _) = journalDao.createJournalWithFirstPage(journal, firstPage)
        journalId
      }
    }

  override suspend fun updateJournal(journal: JournalEntity): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows = journalDao.updateJournal(journal.copy(updatedAt = System.currentTimeMillis()))
        check(rows > 0) { "Journal with id=${journal.id} no longer exists." }
      }
    }

  override suspend fun updateCoverImagePath(journalId: Long, coverImagePath: String?): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows =
          journalDao.updateUnprotectedCoverImagePath(
            journalId = journalId,
            coverPath = coverImagePath,
            updatedAt = System.currentTimeMillis(),
          )
        check(rows > 0) { "Journal with id=$journalId could not be updated." }
      }
    }

  override suspend fun updateSpineColor(journalId: Long, spineColorArgb: Int): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows =
          journalDao.updateSpineColor(
            journalId = journalId,
            spineColorArgb = spineColorArgb,
            updatedAt = System.currentTimeMillis(),
          )
        check(rows > 0) { "Journal with id=$journalId no longer exists." }
      }
    }

  override suspend fun toggleFavourite(journalId: Long, isFavourite: Boolean): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows =
          journalDao.updateFavouriteStatus(
            journalId = journalId,
            isFavourite = isFavourite,
            updatedAt = System.currentTimeMillis(),
          )
        check(rows > 0) { "Journal with id=$journalId no longer exists." }
      }
    }

  override suspend fun ensureInitialSpineColors(): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val missing = journalDao.getJournalsMissingSpineColor()
        missing.forEach { journal ->
          val initialColor =
            com.example.data.local.JournalSpinePalette.defaultColorForJournalSeed(journal.id)
          journalDao.updateSpineColorIfUnset(journal.id, initialColor)
        }
      }
    }

  override suspend fun deleteJournal(journalId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        audioAttachmentRepository?.deleteAllForJournal(journalId)
        journalDao.deleteJournalAndProtection(journalId)
        Unit
      }
    }

  override suspend fun moveJournalToTrash(
    journalId: Long,
    deletedAtEpochMs: Long,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows = journalDao.softDeleteJournal(journalId, deletedAtEpochMs)
        check(rows > 0) { "Journal with id=$journalId no longer exists." }
      }
    }

  override suspend fun restoreJournalFromTrash(journalId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows = journalDao.restoreJournal(journalId)
        check(rows > 0) { "Journal with id=$journalId no longer exists." }
      }
    }

  override fun observeTrashedJournalSummaries(): Flow<List<JournalSummaryRow>> =
    journalDao.observeTrashedJournalSummaries().catch { emit(emptyList()) }.flowOn(ioDispatcher)

  override suspend fun purgeExpiredTrashedJournals(cutoffEpochMs: Long): Result<Int> =
    withContext(ioDispatcher) {
      runCatching {
        val expired = journalDao.getExpiredTrashedJournals(cutoffEpochMs)
        var removed = 0
        expired.forEach { journal ->
          audioAttachmentRepository?.deleteAllForJournal(journal.id)
          removed += journalDao.deleteJournalAndProtection(journal.id)
        }
        removed
      }
    }

  override suspend fun updateTextColor(journalId: Long, textColorArgb: Int?): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        journalDao.updateTextColor(journalId, textColorArgb, System.currentTimeMillis())
        Unit
      }
    }

  override suspend fun appendPage(
    journalId: Long,
    title: String,
    content: String,
    isProtected: Boolean,
    encryptedTitle: String?,
    encryptedContent: String?,
    encryptionVersion: Int,
  ): Result<JournalPageEntity> =
    withContext(ioDispatcher) {
      runCatching {
        val now = System.currentTimeMillis()
        val template =
          JournalPageEntity(
            journalId = journalId,
            pageNumber = 1,
            title = title,
            content = content,
            isProtected = isProtected,
            encryptedTitle = encryptedTitle,
            encryptedContent = encryptedContent,
            encryptionVersion = encryptionVersion,
            createdAt = now,
            updatedAt = now,
          )
        journalDao.appendNewPage(journalId, template)
      }
    }

  override suspend fun updatePage(page: JournalPageEntity): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val now = System.currentTimeMillis()
        val rows = journalDao.updatePage(page.copy(updatedAt = now))
        check(rows > 0) { "Journal page with id=${page.id} no longer exists." }
        val existingJournal = journalDao.getJournalById(page.journalId)
        if (existingJournal != null) {
          journalDao.updateJournal(existingJournal.copy(updatedAt = now))
        }
      }
    }

  override suspend fun deletePage(pageId: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        journalDao.deletePageById(pageId)
        Unit
      }
    }

  override suspend fun updateLastOpenedPage(journalId: Long, pageId: Long?): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching { journalDao.updateLastOpenedPage(journalId, pageId) }
    }

  override suspend fun isCoverPathReferencedElsewhere(
    coverPath: String,
    excludeJournalId: Long,
  ): Boolean =
    withContext(ioDispatcher) {
      runCatching { journalDao.countOtherJournalsUsingCover(coverPath, excludeJournalId) > 0 }
        .getOrDefault(false)
    }
}
