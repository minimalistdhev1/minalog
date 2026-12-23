package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class JournalSummaryRow(
  @Embedded val journal: JournalEntity,
  val pageCount: Int,
  val audioCount: Int = 0,
)

@Dao
interface JournalDao {

  @Query(
    """
    SELECT j.*,
      COUNT(DISTINCT p.id) AS pageCount,
      (SELECT COUNT(*) FROM audio_attachments a WHERE a.journalId = j.id) AS audioCount
    FROM journals j
    LEFT JOIN journal_pages p ON p.journalId = j.id
    WHERE j.deletedAt IS NULL
    GROUP BY j.id
    ORDER BY j.updatedAt DESC
    """
  )
  fun observeJournalSummaries(): Flow<List<JournalSummaryRow>>

  @Query(
    """
    SELECT j.*,
      COUNT(DISTINCT p.id) AS pageCount,
      (SELECT COUNT(*) FROM audio_attachments a WHERE a.journalId = j.id) AS audioCount
    FROM journals j
    LEFT JOIN journal_pages p ON p.journalId = j.id
    WHERE j.deletedAt IS NOT NULL
    GROUP BY j.id
    ORDER BY j.deletedAt DESC
    """
  )
  fun observeTrashedJournalSummaries(): Flow<List<JournalSummaryRow>>

  @Query("SELECT * FROM journals WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
  suspend fun getTrashedJournalsOnce(): List<JournalEntity>

  @Query("SELECT * FROM journals WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffEpochMs")
  suspend fun getExpiredTrashedJournals(cutoffEpochMs: Long): List<JournalEntity>

  @Query("SELECT * FROM journals WHERE id = :journalId LIMIT 1")
  fun observeJournalById(journalId: Long): Flow<JournalEntity?>

  @Query("SELECT * FROM journals WHERE id = :journalId LIMIT 1")
  suspend fun getJournalById(journalId: Long): JournalEntity?

  @Query("SELECT * FROM journal_pages WHERE journalId = :journalId ORDER BY pageNumber ASC, id ASC")
  fun observePagesForJournal(journalId: Long): Flow<List<JournalPageEntity>>

  @Query("SELECT * FROM journal_pages WHERE journalId = :journalId ORDER BY pageNumber ASC, id ASC")
  suspend fun getPagesForJournalOnce(journalId: Long): List<JournalPageEntity>

  @Query("SELECT * FROM journal_pages WHERE id = :pageId LIMIT 1")
  suspend fun getPageById(pageId: Long): JournalPageEntity?

  @Query("SELECT COALESCE(MAX(pageNumber), 0) FROM journal_pages WHERE journalId = :journalId")
  suspend fun getMaxPageNumber(journalId: Long): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertJournal(journal: JournalEntity): Long

  @Update
  suspend fun updateJournal(journal: JournalEntity): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPage(page: JournalPageEntity): Long

  @Update
  suspend fun updatePage(page: JournalPageEntity): Int

  @Query("DELETE FROM journal_pages WHERE id = :pageId")
  suspend fun deletePageById(pageId: Long): Int

  @Query("DELETE FROM journals WHERE id = :journalId")
  suspend fun deleteJournalById(journalId: Long): Int

  @Query("UPDATE journals SET lastOpenedPageId = :pageId WHERE id = :journalId")
  suspend fun updateLastOpenedPage(journalId: Long, pageId: Long?)

  @Query("DELETE FROM protected_records WHERE scope = 'JOURNAL' AND targetId = :journalId")
  suspend fun deleteProtectionForJournal(journalId: Long): Int

  @Transaction
  suspend fun createJournalWithFirstPage(journal: JournalEntity, firstPage: JournalPageEntity): Pair<Long, Long> {
    val journalId = insertJournal(journal)
    if (journal.spineColorArgb == null) {
      updateSpineColorIfUnset(journalId, JournalSpinePalette.defaultColorForJournalSeed(journalId))
    }
    val pageId = insertPage(firstPage.copy(journalId = journalId, pageNumber = 1))
    updateLastOpenedPage(journalId, pageId)
    return journalId to pageId
  }

  @Transaction
  suspend fun appendNewPage(journalId: Long, pageTemplate: JournalPageEntity): JournalPageEntity {
    val nextPageNumber = getMaxPageNumber(journalId) + 1
    val insertedId = insertPage(pageTemplate.copy(journalId = journalId, pageNumber = nextPageNumber))
    val now = System.currentTimeMillis()
    val existing = getJournalById(journalId)
    if (existing != null) {
      updateJournal(existing.copy(lastOpenedPageId = insertedId, updatedAt = now))
    }
    return getPageById(insertedId) ?: pageTemplate.copy(id = insertedId, pageNumber = nextPageNumber)
  }

  @Query("UPDATE journals SET coverImagePath = :coverPath, updatedAt = :updatedAt WHERE id = :journalId AND isProtected = 0")
  suspend fun updateUnprotectedCoverImagePath(journalId: Long, coverPath: String?, updatedAt: Long): Int

  @Query("UPDATE journals SET spineColorArgb = :spineColorArgb, updatedAt = :updatedAt WHERE id = :journalId")
  suspend fun updateSpineColor(journalId: Long, spineColorArgb: Int, updatedAt: Long): Int

  @Query("UPDATE journals SET spineColorArgb = :spineColorArgb WHERE id = :journalId AND spineColorArgb IS NULL")
  suspend fun updateSpineColorIfUnset(journalId: Long, spineColorArgb: Int): Int

  @Query("SELECT * FROM journals WHERE spineColorArgb IS NULL")
  suspend fun getJournalsMissingSpineColor(): List<JournalEntity>

  @Query("SELECT COUNT(*) FROM journals WHERE coverImagePath = :coverPath AND id != :excludeJournalId")
  suspend fun countOtherJournalsUsingCover(coverPath: String, excludeJournalId: Long): Int

  @Query("UPDATE journals SET isFavourite = :isFavourite, updatedAt = :updatedAt WHERE id = :journalId")
  suspend fun updateFavouriteStatus(journalId: Long, isFavourite: Boolean, updatedAt: Long): Int

  @Query("UPDATE journals SET textColorArgb = :textColorArgb, updatedAt = :updatedAt WHERE id = :journalId")
  suspend fun updateTextColor(journalId: Long, textColorArgb: Int?, updatedAt: Long): Int

  @Query("UPDATE journals SET deletedAt = :deletedAt WHERE id = :journalId")
  suspend fun softDeleteJournal(journalId: Long, deletedAt: Long): Int

  @Query("UPDATE journals SET deletedAt = NULL WHERE id = :journalId")
  suspend fun restoreJournal(journalId: Long): Int

  @Transaction
  suspend fun deleteJournalAndProtection(journalId: Long): Int {
    deleteProtectionForJournal(journalId)
    return deleteJournalById(journalId)
  }
}
