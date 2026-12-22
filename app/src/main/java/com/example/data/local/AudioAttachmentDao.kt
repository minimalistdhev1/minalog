package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioAttachmentDao {

  @Query(
    """
    SELECT * FROM audio_attachments
    WHERE parentScope = :parentScope AND parentId = :parentId
    ORDER BY createdAt ASC, id ASC
    """
  )
  fun observeForParent(parentScope: String, parentId: Long): Flow<List<AudioAttachmentEntity>>

  @Query(
    """
    SELECT * FROM audio_attachments
    WHERE parentScope = :parentScope AND parentId = :parentId
    ORDER BY createdAt ASC, id ASC
    """
  )
  suspend fun getForParentOnce(parentScope: String, parentId: Long): List<AudioAttachmentEntity>

  @Query(
    """
    SELECT * FROM audio_attachments
    WHERE journalId = :journalId
    ORDER BY createdAt ASC, id ASC
    """
  )
  suspend fun getForJournalOnce(journalId: Long): List<AudioAttachmentEntity>

  @Query("SELECT * FROM audio_attachments WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): AudioAttachmentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(attachment: AudioAttachmentEntity): Long

  @Update
  suspend fun update(attachment: AudioAttachmentEntity): Int

  @Update
  suspend fun updateAll(attachments: List<AudioAttachmentEntity>): Int

  @Query("DELETE FROM audio_attachments WHERE id = :id")
  suspend fun deleteById(id: Long): Int

  @Query("DELETE FROM audio_attachments WHERE parentScope = :parentScope AND parentId = :parentId")
  suspend fun deleteForParent(parentScope: String, parentId: Long): Int

  @Query("DELETE FROM audio_attachments WHERE journalId = :journalId")
  suspend fun deleteForJournal(journalId: Long): Int
}
