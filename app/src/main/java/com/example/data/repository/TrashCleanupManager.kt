package com.example.data.repository

import com.example.data.local.NoteEntity
import com.example.data.local.JournalSummaryRow
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages 30-day Trash retention, remaining-day calculations, and automatic cleanup
 * without requiring a permanent background service.
 */
class TrashCleanupManager(
  private val noteRepository: NoteRepository,
  private val journalRepository: JournalRepository,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  suspend fun purgeExpiredItems(nowEpochMs: Long = System.currentTimeMillis()): Result<Int> =
    withContext(ioDispatcher) {
      runCatching {
        val cutoffEpochMs = nowEpochMs - RETENTION_WINDOW_MS
        val purgedNotes = noteRepository.purgeExpiredTrashedNotes(cutoffEpochMs).getOrDefault(0)
        val purgedJournals =
          journalRepository.purgeExpiredTrashedJournals(cutoffEpochMs).getOrDefault(0)
        purgedNotes + purgedJournals
      }
    }

  companion object {
    const val RETENTION_DAYS = 30L
    val RETENTION_WINDOW_MS: Long = TimeUnit.DAYS.toMillis(RETENTION_DAYS)

    fun remainingDays(deletedAtEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Int {
      val elapsedMs = (nowEpochMs - deletedAtEpochMs).coerceAtLeast(0L)
      val elapsedDays = TimeUnit.MILLISECONDS.toDays(elapsedMs)
      return (RETENTION_DAYS - elapsedDays).coerceIn(0L, RETENTION_DAYS).toInt()
    }

    fun isExpired(deletedAtEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
      return (nowEpochMs - deletedAtEpochMs) >= RETENTION_WINDOW_MS
    }

    fun isTrashedNote(note: NoteEntity): Boolean = note.deletedAt != null

    fun isTrashedJournal(summary: JournalSummaryRow): Boolean = summary.journal.deletedAt != null
  }
}
