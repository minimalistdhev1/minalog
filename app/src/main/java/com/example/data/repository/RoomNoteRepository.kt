package com.example.data.repository

import com.example.data.local.NoteDao
import com.example.data.local.NoteEntity
import com.example.data.preferences.WidgetSourceMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomNoteRepository(
  private val noteDao: NoteDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val audioAttachmentRepository: AudioAttachmentRepository? = null,
) : NoteRepository {

  override fun observeNotes(filter: NoteFilter, query: String): Flow<List<NoteEntity>> {
    val trimmed = query.trim()
    val sourceFlow =
      if (trimmed.isEmpty()) {
        when (filter) {
          NoteFilter.ALL -> noteDao.observeAllNotes()
          NoteFilter.NOTES ->
            noteDao.observeAllNotes().map { list -> list.filter { !it.isDailyAffirmation } }
          NoteFilter.JOURNALS -> flowOf(emptyList())
          NoteFilter.FAVOURITES -> noteDao.observeFavouriteNotes()
          NoteFilter.AFFIRMATIONS -> noteDao.observeAffirmationNotes()
        }
      } else {
        val escaped = escapeLikeQuery(trimmed)
        when (filter) {
          NoteFilter.ALL -> noteDao.searchNotes(escaped)
          NoteFilter.NOTES ->
            noteDao.searchNotes(escaped).map { list -> list.filter { !it.isDailyAffirmation } }
          NoteFilter.JOURNALS -> flowOf(emptyList())
          NoteFilter.FAVOURITES -> noteDao.searchFavouriteNotes(escaped)
          NoteFilter.AFFIRMATIONS -> noteDao.searchAffirmationNotes(escaped)
        }
      }

    return sourceFlow.catch { emit(emptyList()) }.flowOn(ioDispatcher)
  }

  override fun observeNoteById(id: Long): Flow<NoteEntity?> {
    return noteDao.observeNoteById(id).catch { emit(null) }.flowOn(ioDispatcher)
  }

  override suspend fun getNoteById(id: Long): Result<NoteEntity?> =
    withContext(ioDispatcher) { runCatching { noteDao.getNoteById(id) } }

  override suspend fun createNote(
    title: String,
    content: String,
    isFavourite: Boolean,
    isDailyAffirmation: Boolean,
  ): Result<Long> =
    withContext(ioDispatcher) {
      runCatching {
        val now = System.currentTimeMillis()
        val entity =
          NoteEntity(
            title = title,
            content = content,
            createdAt = now,
            updatedAt = now,
            isFavourite = isFavourite,
            isDailyAffirmation = isDailyAffirmation,
          )
        noteDao.insertNote(entity)
      }
    }

  override suspend fun updateNote(note: NoteEntity): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val updated = note.copy(updatedAt = System.currentTimeMillis())
        val rows = noteDao.updateNote(updated)
        if (rows == 0) {
          throw IllegalStateException("Note with id=${note.id} no longer exists.")
        }
      }
    }

  override suspend fun deleteNote(id: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        audioAttachmentRepository?.deleteAllForNote(id)
        noteDao.deleteNoteAndProtection(id)
        Unit
      }
    }

  override suspend fun moveNoteToTrash(id: Long, deletedAtEpochMs: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows = noteDao.softDeleteNote(id, deletedAtEpochMs)
        check(rows > 0) { "Note with id=$id no longer exists." }
      }
    }

  override suspend fun restoreNoteFromTrash(id: Long): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows = noteDao.restoreNote(id)
        check(rows > 0) { "Note with id=$id no longer exists." }
      }
    }

  override fun observeTrashedNotes(): Flow<List<NoteEntity>> =
    noteDao.observeTrashedNotes().catch { emit(emptyList()) }.flowOn(ioDispatcher)

  override suspend fun purgeExpiredTrashedNotes(cutoffEpochMs: Long): Result<Int> =
    withContext(ioDispatcher) {
      runCatching {
        val expired = noteDao.getExpiredTrashedNotes(cutoffEpochMs)
        var removed = 0
        expired.forEach { note ->
          audioAttachmentRepository?.deleteAllForNote(note.id)
          removed += noteDao.deleteNoteAndProtection(note.id)
        }
        removed
      }
    }

  override suspend fun getActiveAffirmationsOnce(): List<NoteEntity> =
    withContext(ioDispatcher) {
      runCatching { noteDao.getAffirmationNotesOnce().filter { it.deletedAt == null && !it.isProtected } }
        .getOrDefault(emptyList())
    }

  override suspend fun toggleFavourite(id: Long, isFavourite: Boolean): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        noteDao.updateFavouriteStatus(
          id = id,
          isFavourite = isFavourite,
          updatedAt = System.currentTimeMillis(),
        )
        Unit
      }
    }

  override suspend fun toggleDailyAffirmation(id: Long, isDailyAffirmation: Boolean): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        noteDao.updateAffirmationStatus(
          id = id,
          isDailyAffirmation = isDailyAffirmation,
          updatedAt = System.currentTimeMillis(),
        )
        Unit
      }
    }

  override suspend fun updateAffirmationEnabled(id: Long, enabled: Boolean): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        noteDao.updateAffirmationEnabled(id, enabled, System.currentTimeMillis())
        Unit
      }
    }

  override suspend fun updateTextColor(id: Long, textColorArgb: Int?): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        noteDao.updateTextColor(id, textColorArgb, System.currentTimeMillis())
        Unit
      }
    }

  override suspend fun updateAffirmationAppearance(
    id: Long,
    fontFamily: String?,
    alignment: String?,
    textColorArgb: Int?,
  ): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        noteDao.updateAffirmationAppearance(
          id = id,
          fontFamily = fontFamily,
          alignment = alignment,
          textColorArgb = textColorArgb,
          updatedAt = System.currentTimeMillis(),
        )
        Unit
      }
    }

  override suspend fun updateWallpaperPath(id: Long, wallpaperPath: String?): Result<Unit> =
    withContext(ioDispatcher) {
      runCatching {
        val rows =
          noteDao.updateWallpaperPath(
            id = id,
            wallpaperPath = wallpaperPath,
            updatedAt = System.currentTimeMillis(),
          )
        check(rows > 0) { "Note with id=$id no longer exists." }
      }
    }

  override suspend fun isWallpaperPathReferencedElsewhere(
    wallpaperPath: String,
    excludeNoteId: Long,
  ): Boolean =
    withContext(ioDispatcher) {
      runCatching { noteDao.countOtherNotesUsingWallpaper(wallpaperPath, excludeNoteId) > 0 }
        .getOrDefault(false)
    }

  override suspend fun getWidgetContent(
    mode: WidgetSourceMode,
    specificNoteId: Long?,
    selectedAffirmationId: Long?,
  ): Result<NoteEntity?> =
    withContext(ioDispatcher) {
      runCatching {
        when (mode) {
          WidgetSourceMode.DAILY_AFFIRMATION -> {
            val selected =
              selectedAffirmationId
                ?.let { id -> noteDao.getNoteById(id) }
                ?.takeIf { it.deletedAt == null && it.isDailyAffirmation && !it.isProtected && it.affirmationEnabled }
            selected
              ?: noteDao.getAffirmationNotesOnce().firstOrNull {
                it.deletedAt == null && !it.isProtected && it.affirmationEnabled
              }
              ?: noteDao.getAffirmationNotesOnce().firstOrNull { it.deletedAt == null && !it.isProtected }
          }
          WidgetSourceMode.SPECIFIC_NOTE -> {
            // Never expose protected or trashed notes on home-screen widgets or previews
            specificNoteId
              ?.let { id -> noteDao.getNoteById(id) }
              ?.takeIf { it.deletedAt == null && !it.isProtected }
          }
        }
      }
    }

  private fun escapeLikeQuery(input: String): String {
    return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
  }
}
