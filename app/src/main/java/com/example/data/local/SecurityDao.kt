package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

@Dao
interface SecurityDao {

  @Query("SELECT * FROM protected_records ORDER BY updatedAt DESC")
  suspend fun getAllRecords(): List<ProtectedRecordEntity>

  @Query("SELECT * FROM protected_records WHERE recordKey = :recordKey LIMIT 1")
  suspend fun getRecord(recordKey: String): ProtectedRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRecord(record: ProtectedRecordEntity)

  @Query("DELETE FROM protected_records WHERE recordKey = :recordKey")
  suspend fun deleteRecord(recordKey: String): Int

  @Query(
    """
    UPDATE protected_records
    SET failedAttempts = :failedAttempts,
        lockoutUntilEpochMs = :lockoutUntilEpochMs,
        updatedAt = :updatedAt
    WHERE recordKey = :recordKey
    """
  )
  suspend fun updateFailureState(
    recordKey: String,
    failedAttempts: Int,
    lockoutUntilEpochMs: Long,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE protected_records
    SET recoveryFailedAttempts = :recoveryFailedAttempts,
        recoveryLockoutUntilEpochMs = :recoveryLockoutUntilEpochMs,
        updatedAt = :updatedAt
    WHERE recordKey = :recordKey
    """
  )
  suspend fun updateRecoveryFailureState(
    recordKey: String,
    recoveryFailedAttempts: Int,
    recoveryLockoutUntilEpochMs: Long,
    updatedAt: Long,
  )

  @Query("SELECT * FROM notes WHERE id = :noteId LIMIT 1")
  suspend fun getNoteById(noteId: Long): NoteEntity?

  @Update
  suspend fun updateNote(note: NoteEntity): Int

  @Query("SELECT * FROM journals WHERE id = :journalId LIMIT 1")
  suspend fun getJournalById(journalId: Long): JournalEntity?

  @Update
  suspend fun updateJournal(journal: JournalEntity): Int

  @Update
  suspend fun updatePages(pages: List<JournalPageEntity>): Int

  @Update
  suspend fun updateAudioAttachments(attachments: List<AudioAttachmentEntity>): Int

  @Transaction
  suspend fun commitProtectedNote(
    note: NoteEntity,
    record: ProtectedRecordEntity,
    audioAttachments: List<AudioAttachmentEntity> = emptyList(),
  ) {
    val rows = updateNote(note)
    check(rows > 0) { "Note ${note.id} could not be updated." }
    if (audioAttachments.isNotEmpty()) {
      updateAudioAttachments(audioAttachments)
    }
    upsertRecord(record)
  }

  @Transaction
  suspend fun commitUnprotectedNote(
    note: NoteEntity,
    recordKey: String,
    audioAttachments: List<AudioAttachmentEntity> = emptyList(),
  ) {
    val rows = updateNote(note)
    check(rows > 0) { "Note ${note.id} could not be updated." }
    if (audioAttachments.isNotEmpty()) {
      updateAudioAttachments(audioAttachments)
    }
    deleteRecord(recordKey)
  }

  @Transaction
  suspend fun commitProtectedJournal(
    journal: JournalEntity,
    pages: List<JournalPageEntity>,
    record: ProtectedRecordEntity,
    audioAttachments: List<AudioAttachmentEntity> = emptyList(),
  ) {
    val rows = updateJournal(journal)
    check(rows > 0) { "Journal ${journal.id} could not be updated." }
    if (pages.isNotEmpty()) {
      updatePages(pages)
    }
    if (audioAttachments.isNotEmpty()) {
      updateAudioAttachments(audioAttachments)
    }
    upsertRecord(record)
  }

  @Transaction
  suspend fun commitUnprotectedJournal(
    journal: JournalEntity,
    pages: List<JournalPageEntity>,
    recordKey: String,
    audioAttachments: List<AudioAttachmentEntity> = emptyList(),
  ) {
    val rows = updateJournal(journal)
    check(rows > 0) { "Journal ${journal.id} could not be updated." }
    if (pages.isNotEmpty()) {
      updatePages(pages)
    }
    if (audioAttachments.isNotEmpty()) {
      updateAudioAttachments(audioAttachments)
    }
    deleteRecord(recordKey)
  }
}
