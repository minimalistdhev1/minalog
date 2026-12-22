package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface BackupDao {

  @Query("SELECT * FROM notes ORDER BY id ASC")
  suspend fun getAllNotesOnce(): List<NoteEntity>

  @Query("SELECT * FROM journals ORDER BY id ASC")
  suspend fun getAllJournalsOnce(): List<JournalEntity>

  @Query("SELECT * FROM journal_pages ORDER BY journalId ASC, pageNumber ASC, id ASC")
  suspend fun getAllPagesOnce(): List<JournalPageEntity>

  @Query("SELECT * FROM audio_attachments ORDER BY id ASC")
  suspend fun getAllAudioOnce(): List<AudioAttachmentEntity>

  @Query("SELECT * FROM protected_records ORDER BY recordKey ASC")
  suspend fun getAllProtectedRecordsOnce(): List<ProtectedRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNotes(notes: List<NoteEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertJournals(journals: List<JournalEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPages(pages: List<JournalPageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAudio(attachments: List<AudioAttachmentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertProtectedRecords(records: List<ProtectedRecordEntity>)

  @Query("DELETE FROM protected_records")
  suspend fun clearProtectedRecords()

  @Query("DELETE FROM audio_attachments")
  suspend fun clearAudioAttachments()

  @Query("DELETE FROM journal_pages")
  suspend fun clearJournalPages()

  @Query("DELETE FROM journals")
  suspend fun clearJournals()

  @Query("DELETE FROM notes")
  suspend fun clearNotes()

  @Transaction
  suspend fun replaceAllForRestore(
    notes: List<NoteEntity>,
    journals: List<JournalEntity>,
    pages: List<JournalPageEntity>,
    audio: List<AudioAttachmentEntity>,
    protectedRecords: List<ProtectedRecordEntity>,
  ) {
    clearProtectedRecords()
    clearAudioAttachments()
    clearJournalPages()
    clearJournals()
    clearNotes()

    if (notes.isNotEmpty()) insertNotes(notes)
    if (journals.isNotEmpty()) insertJournals(journals)
    if (pages.isNotEmpty()) insertPages(pages)
    if (audio.isNotEmpty()) insertAudio(audio)
    if (protectedRecords.isNotEmpty()) insertProtectedRecords(protectedRecords)
  }
}
