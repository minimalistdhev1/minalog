package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

  @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
  fun observeAllNotes(): Flow<List<NoteEntity>>

  @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isFavourite = 1 ORDER BY updatedAt DESC")
  fun observeFavouriteNotes(): Flow<List<NoteEntity>>

  @Query(
    "SELECT * FROM notes WHERE deletedAt IS NULL AND isDailyAffirmation = 1 AND isProtected = 0 ORDER BY updatedAt DESC"
  )
  fun observeAffirmationNotes(): Flow<List<NoteEntity>>

  @Query(
    """
    SELECT * FROM notes
    WHERE deletedAt IS NULL
      AND isProtected = 0
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR content LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY updatedAt DESC
    """
  )
  fun searchNotes(escapedQuery: String): Flow<List<NoteEntity>>

  @Query(
    """
    SELECT * FROM notes
    WHERE deletedAt IS NULL
      AND isProtected = 0
      AND isFavourite = 1
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR content LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY updatedAt DESC
    """
  )
  fun searchFavouriteNotes(escapedQuery: String): Flow<List<NoteEntity>>

  @Query(
    """
    SELECT * FROM notes
    WHERE deletedAt IS NULL
      AND isProtected = 0
      AND isDailyAffirmation = 1
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR content LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY updatedAt DESC
    """
  )
  fun searchAffirmationNotes(escapedQuery: String): Flow<List<NoteEntity>>

  @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
  fun observeTrashedNotes(): Flow<List<NoteEntity>>

  @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
  suspend fun getTrashedNotesOnce(): List<NoteEntity>

  @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffEpochMs")
  suspend fun getExpiredTrashedNotes(cutoffEpochMs: Long): List<NoteEntity>

  @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
  fun observeNoteById(id: Long): Flow<NoteEntity?>

  @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
  suspend fun getNoteById(id: Long): NoteEntity?

  @Query(
    "SELECT * FROM notes WHERE deletedAt IS NULL AND isDailyAffirmation = 1 AND isProtected = 0 ORDER BY updatedAt DESC"
  )
  suspend fun getAffirmationNotesOnce(): List<NoteEntity>

  @Query(
    "SELECT * FROM notes WHERE deletedAt IS NULL AND isFavourite = 1 ORDER BY updatedAt DESC"
  )
  suspend fun getFavouriteNotesOnce(): List<NoteEntity>

  @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY updatedAt DESC LIMIT 1")
  suspend fun getLatestNoteOnce(): NoteEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNote(note: NoteEntity): Long

  @Update
  suspend fun updateNote(note: NoteEntity): Int

  @Query("UPDATE notes SET deletedAt = :deletedAt WHERE id = :id")
  suspend fun softDeleteNote(id: Long, deletedAt: Long): Int

  @Query("UPDATE notes SET deletedAt = NULL WHERE id = :id")
  suspend fun restoreNote(id: Long): Int

  @Query("DELETE FROM notes WHERE id = :id")
  suspend fun deleteNoteById(id: Long): Int

  @Query("DELETE FROM protected_records WHERE scope = 'NOTE' AND targetId = :id")
  suspend fun deleteProtectionForNote(id: Long): Int

  @Transaction
  suspend fun deleteNoteAndProtection(id: Long): Int {
    deleteProtectionForNote(id)
    return deleteNoteById(id)
  }

  @Query("UPDATE notes SET isFavourite = :isFavourite, updatedAt = :updatedAt WHERE id = :id")
  suspend fun updateFavouriteStatus(id: Long, isFavourite: Boolean, updatedAt: Long): Int

  @Query(
    "UPDATE notes SET isDailyAffirmation = :isDailyAffirmation, updatedAt = :updatedAt WHERE id = :id AND isProtected = 0"
  )
  suspend fun updateAffirmationStatus(
    id: Long,
    isDailyAffirmation: Boolean,
    updatedAt: Long,
  ): Int

  @Query("UPDATE notes SET wallpaperPath = :wallpaperPath, updatedAt = :updatedAt WHERE id = :id")
  suspend fun updateWallpaperPath(id: Long, wallpaperPath: String?, updatedAt: Long): Int

  @Query("UPDATE notes SET textColorArgb = :textColorArgb, updatedAt = :updatedAt WHERE id = :id")
  suspend fun updateTextColor(id: Long, textColorArgb: Int?, updatedAt: Long): Int

  @Query(
    "UPDATE notes SET affirmationEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id"
  )
  suspend fun updateAffirmationEnabled(id: Long, enabled: Boolean, updatedAt: Long): Int

  @Query(
    "UPDATE notes SET affirmationFontFamily = :fontFamily, affirmationAlignment = :alignment, textColorArgb = :textColorArgb, updatedAt = :updatedAt WHERE id = :id"
  )
  suspend fun updateAffirmationAppearance(
    id: Long,
    fontFamily: String?,
    alignment: String?,
    textColorArgb: Int?,
    updatedAt: Long,
  ): Int

  @Query("SELECT COUNT(*) FROM notes WHERE wallpaperPath = :wallpaperPath AND id != :excludeNoteId")
  suspend fun countOtherNotesUsingWallpaper(wallpaperPath: String, excludeNoteId: Long): Int
}
