package com.example.data.repository

import com.example.data.local.NoteEntity
import com.example.data.preferences.WidgetSourceMode
import kotlinx.coroutines.flow.Flow

enum class NoteFilter {
  ALL,
  NOTES,
  JOURNALS,
  FAVOURITES,
  AFFIRMATIONS,
}

interface NoteRepository {
  fun observeNotes(filter: NoteFilter, query: String): Flow<List<NoteEntity>>

  fun observeNoteById(id: Long): Flow<NoteEntity?>

  suspend fun getNoteById(id: Long): Result<NoteEntity?>

  suspend fun createNote(
    title: String,
    content: String,
    isFavourite: Boolean = false,
    isDailyAffirmation: Boolean = false,
  ): Result<Long>

  suspend fun updateNote(note: NoteEntity): Result<Unit>

  suspend fun deleteNote(id: Long): Result<Unit>

  suspend fun moveNoteToTrash(id: Long, deletedAtEpochMs: Long = System.currentTimeMillis()): Result<Unit> =
    deleteNote(id)

  suspend fun restoreNoteFromTrash(id: Long): Result<Unit> = Result.success(Unit)

  fun observeTrashedNotes(): Flow<List<NoteEntity>> = kotlinx.coroutines.flow.flowOf(emptyList())

  suspend fun purgeExpiredTrashedNotes(cutoffEpochMs: Long): Result<Int> = Result.success(0)

  suspend fun getActiveAffirmationsOnce(): List<NoteEntity> = emptyList()

  suspend fun toggleFavourite(id: Long, isFavourite: Boolean): Result<Unit>

  suspend fun toggleDailyAffirmation(id: Long, isDailyAffirmation: Boolean): Result<Unit>

  suspend fun updateAffirmationEnabled(id: Long, enabled: Boolean): Result<Unit> =
    Result.success(Unit)

  suspend fun updateTextColor(id: Long, textColorArgb: Int?): Result<Unit> =
    Result.success(Unit)

  suspend fun updateAffirmationAppearance(
    id: Long,
    fontFamily: String?,
    alignment: String?,
    textColorArgb: Int?,
  ): Result<Unit> = Result.success(Unit)

  suspend fun updateWallpaperPath(id: Long, wallpaperPath: String?): Result<Unit> =
    Result.success(Unit)

  suspend fun isWallpaperPathReferencedElsewhere(
    wallpaperPath: String,
    excludeNoteId: Long,
  ): Boolean = false

  suspend fun getWidgetContent(
    mode: WidgetSourceMode,
    specificNoteId: Long? = null,
    selectedAffirmationId: Long? = null,
  ): Result<NoteEntity?>
}
