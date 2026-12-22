package com.example.data.repository

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingDeleteKind {
  NOTE,
  JOURNAL,
}

data class PendingUndoEvent(
  val token: Long,
  val kind: PendingDeleteKind,
  val targetId: Long,
  val message: String,
  val durationMs: Long = PendingDeletionManager.DEFAULT_UNDO_DURATION_MS,
)

private data class PendingDeletionEntry(
  val token: Long,
  val kind: PendingDeleteKind,
  val targetId: Long,
  val job: Job,
)

class PendingDeletionManager(
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
  private val undoDurationMs: Long = DEFAULT_UNDO_DURATION_MS,
) {
  private val tokenGenerator = AtomicLong(0L)
  private val entries = mutableMapOf<Pair<PendingDeleteKind, Long>, PendingDeletionEntry>()

  private val _pendingDeletedNoteIds = MutableStateFlow<Set<Long>>(emptySet())
  val pendingDeletedNoteIds: StateFlow<Set<Long>> = _pendingDeletedNoteIds.asStateFlow()

  private val _pendingDeletedJournalIds = MutableStateFlow<Set<Long>>(emptySet())
  val pendingDeletedJournalIds: StateFlow<Set<Long>> = _pendingDeletedJournalIds.asStateFlow()

  private val _activeUndoEvent = MutableStateFlow<PendingUndoEvent?>(null)
  val activeUndoEvent: StateFlow<PendingUndoEvent?> = _activeUndoEvent.asStateFlow()

  fun scheduleNoteDeletion(
    noteId: Long,
    message: String = NOTE_DELETED_MESSAGE,
    onCommitDelete: suspend () -> Unit,
  ): Long {
    return scheduleDeletion(
      kind = PendingDeleteKind.NOTE,
      targetId = noteId,
      message = message,
      onCommitDelete = onCommitDelete,
    )
  }

  fun scheduleJournalDeletion(
    journalId: Long,
    message: String = JOURNAL_DELETED_MESSAGE,
    onCommitDelete: suspend () -> Unit,
  ): Long {
    return scheduleDeletion(
      kind = PendingDeleteKind.JOURNAL,
      targetId = journalId,
      message = message,
      onCommitDelete = onCommitDelete,
    )
  }

  private fun scheduleDeletion(
    kind: PendingDeleteKind,
    targetId: Long,
    message: String,
    onCommitDelete: suspend () -> Unit,
  ): Long {
    val key = kind to targetId
    val token = tokenGenerator.incrementAndGet()

    synchronized(entries) {
      entries.remove(key)?.job?.cancel()
      _activeUndoEvent.value =
        PendingUndoEvent(
          token = token,
          kind = kind,
          targetId = targetId,
          message = message,
          durationMs = undoDurationMs,
        )
      when (kind) {
        PendingDeleteKind.NOTE -> _pendingDeletedNoteIds.update { it + targetId }
        PendingDeleteKind.JOURNAL -> _pendingDeletedJournalIds.update { it + targetId }
      }

      val job =
        scope.launch {
          delay(undoDurationMs)
          withContext(NonCancellable) {
            onCommitDelete()
            synchronized(entries) {
              val existing = entries[key]
              if (existing?.token == token) {
                entries.remove(key)
                when (kind) {
                  PendingDeleteKind.NOTE -> _pendingDeletedNoteIds.update { it - targetId }
                  PendingDeleteKind.JOURNAL -> _pendingDeletedJournalIds.update { it - targetId }
                }
                if (_activeUndoEvent.value?.token == token) {
                  _activeUndoEvent.value = null
                }
              }
            }
          }
        }
      entries[key] = PendingDeletionEntry(token = token, kind = kind, targetId = targetId, job = job)
    }
    return token
  }

  fun undo(token: Long? = _activeUndoEvent.value?.token): Boolean {
    if (token == null) return false
    var targetEntry: PendingDeletionEntry? = null
    synchronized(entries) {
      val match = entries.entries.firstOrNull { it.value.token == token } ?: return false
      targetEntry = match.value
      entries.remove(match.key)
      if (_activeUndoEvent.value?.token == token) {
        _activeUndoEvent.value = null
      }
      when (match.value.kind) {
        PendingDeleteKind.NOTE -> _pendingDeletedNoteIds.update { it - match.value.targetId }
        PendingDeleteKind.JOURNAL -> _pendingDeletedJournalIds.update { it - match.value.targetId }
      }
    }
    targetEntry?.job?.cancel()
    return true
  }

  fun isNotePendingDeletion(noteId: Long): Boolean = noteId in _pendingDeletedNoteIds.value

  fun isJournalPendingDeletion(journalId: Long): Boolean = journalId in _pendingDeletedJournalIds.value

  companion object {
    const val DEFAULT_UNDO_DURATION_MS = 5_000L
    const val NOTE_DELETED_MESSAGE = "Note deleted — Undo"
    const val JOURNAL_DELETED_MESSAGE = "Journal deleted — Undo"
  }
}
