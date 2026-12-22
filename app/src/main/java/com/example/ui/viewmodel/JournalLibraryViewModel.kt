package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.AudioRecorderController
import com.example.audio.AudioStorageHelper
import com.example.audio.RecorderSnapshot
import com.example.audio.RecordingState
import com.example.data.local.JournalEntity
import com.example.data.local.JournalSpinePalette
import com.example.data.local.JournalSummaryRow
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.repository.AudioAttachmentRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.PendingDeleteKind
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.PendingUndoEvent
import com.example.data.repository.PreferencesRepository
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.util.LocalImageStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JournalLibraryItem(
  val id: Long,
  val displayTitle: String,
  val journalType: String,
  val coverImagePath: String?,
  val spineColorArgb: Int,
  val isProtected: Boolean,
  val isUnlockedInSession: Boolean = false,
  val isFavourite: Boolean = false,
  val pageCount: Int,
  val audioCount: Int,
  val updatedAt: Long,
) {
  val isLockedPreview: Boolean
    get() = isProtected && !isUnlockedInSession
}

data class JournalLibraryUiState(
  val journals: List<JournalLibraryItem> = emptyList(),
  val lastOpenedJournalId: Long? = null,
  val viewMode: JournalLibraryViewMode = JournalLibraryViewMode.LIST,
  val activeUndoEvent: PendingUndoEvent? = null,
  val errorMessage: String? = null,
)

private data class LibraryCombineInput(
  val rows: List<JournalSummaryRow>,
  val lastId: Long?,
  val viewMode: JournalLibraryViewMode,
  val pendingDeletedIds: Set<Long>,
  val undoEvent: PendingUndoEvent?,
  val error: String?,
)

class JournalLibraryViewModel(
  private val journalRepository: JournalRepository,
  private val preferencesRepository: PreferencesRepository,
  private val audioAttachmentRepository: AudioAttachmentRepository? = null,
  private val recorderController: AudioRecorderController? = null,
  private val pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
  private val securityManager: ProtectedContentSecurityManager? = null,
) : ViewModel() {

  private val errorMessage = MutableStateFlow<String?>(null)

  init {
    viewModelScope.launch { journalRepository.ensureInitialSpineColors() }
  }

  val recorderSnapshot: StateFlow<RecorderSnapshot> =
    recorderController?.snapshot ?: MutableStateFlow(RecorderSnapshot()).asStateFlow()

  val uiState: StateFlow<JournalLibraryUiState> =
    combine(
        combine(
          journalRepository.observeJournalSummaries(),
          preferencesRepository.lastOpenedJournalId,
          preferencesRepository.journalLibraryViewMode,
        ) { rows, lastId, mode -> Triple(rows, lastId, mode) },
        combine(
          pendingDeletionManager.pendingDeletedJournalIds,
          pendingDeletionManager.activeUndoEvent,
          errorMessage,
        ) { pendingIds, undoEvent, error -> Triple(pendingIds, undoEvent, error) },
      ) { (rows, lastId, mode), (pendingIds, undoEvent, error) ->
        LibraryCombineInput(
          rows = rows,
          lastId = lastId,
          viewMode = mode,
          pendingDeletedIds = pendingIds,
          undoEvent = undoEvent,
          error = error,
        )
      }
      .combine(securityManager?.authenticatedKeys ?: MutableStateFlow(emptySet())) {
        input,
        authenticatedKeys ->
        val items =
          input.rows
            .filterNot { it.journal.id in input.pendingDeletedIds }
            .map { row ->
              val journal = row.journal
              val key = securityManager?.recordKey(ProtectedScope.JOURNAL, journal.id)
              val isUnlockedInSession =
                journal.isProtected && key != null && authenticatedKeys.contains(key)
              val isLocked = journal.isProtected && !isUnlockedInSession
              val resolvedTitle =
                if (isLocked) {
                  "Protected Journal"
                } else if (journal.isProtected) {
                  securityManager
                    ?.decryptJournalMetadata(journal)
                    ?.getOrNull()
                    ?.title
                    ?.ifBlank { "My Journal" } ?: "Protected Journal"
                } else {
                  journal.title.ifBlank { "My Journal" }
                }
              JournalLibraryItem(
                id = journal.id,
                displayTitle = resolvedTitle,
                journalType = journal.journalType,
                coverImagePath = journal.coverImagePath,
                spineColorArgb =
                  JournalSpinePalette.resolveDisplayColor(journal.spineColorArgb, journal.id),
                isProtected = journal.isProtected,
                isUnlockedInSession = isUnlockedInSession,
                isFavourite = journal.isFavourite,
                pageCount = row.pageCount,
                audioCount = if (isLocked) 0 else row.audioCount,
                updatedAt = journal.updatedAt,
              )
            }
        val validLastId = input.lastId?.takeIf { id -> items.any { it.id == id } }
        JournalLibraryUiState(
          journals = items,
          lastOpenedJournalId = validLastId,
          viewMode = input.viewMode,
          activeUndoEvent =
            input.undoEvent?.takeIf { it.kind == PendingDeleteKind.JOURNAL },
          errorMessage = input.error,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = JournalLibraryUiState(),
      )

  fun setViewMode(mode: JournalLibraryViewMode) {
    viewModelScope.launch { preferencesRepository.setJournalLibraryViewMode(mode) }
  }

  fun toggleViewMode() {
    val next =
      if (uiState.value.viewMode == JournalLibraryViewMode.LIST) JournalLibraryViewMode.GRID
      else JournalLibraryViewMode.LIST
    setViewMode(next)
  }

  fun createJournal(title: String, onCreated: (Long) -> Unit = {}) {
    val cleanTitle = title.trim().ifBlank { "My Journal" }
    viewModelScope.launch {
      journalRepository
        .createJournal(title = cleanTitle, journalType = JournalEntity.JOURNAL_TYPE_TEXT)
        .onSuccess { newId ->
          preferencesRepository.setLastOpenedJournalId(newId)
          onCreated(newId)
        }
        .onFailure { errorMessage.value = "Could not create journal." }
    }
  }

  fun startAudioJournalRecording() {
    recorderController?.startRecording()?.onFailure { err ->
      errorMessage.value = err.message ?: "Unable to start audio recording."
    }
  }

  fun pauseAudioJournalRecording() {
    recorderController?.pauseRecording()?.onFailure { err ->
      errorMessage.value = err.message ?: "Unable to pause audio recording."
    }
  }

  fun resumeAudioJournalRecording() {
    recorderController?.resumeRecording()?.onFailure { err ->
      errorMessage.value = err.message ?: "Unable to resume audio recording."
    }
  }

  fun cancelAudioJournalRecording() {
    recorderController?.cancelRecording()
  }

  fun stopAndSaveAudioJournal(title: String, onCreated: (Long) -> Unit) {
    val controller = recorderController ?: return
    val audioRepo = audioAttachmentRepository ?: return
    val recorded =
      controller.stopAndSave().getOrElse { err ->
        errorMessage.value = err.message ?: "Unable to save audio recording."
        return
      }
    val cleanTitle = title.trim().ifBlank { "Audio Journal" }
    viewModelScope.launch {
      controller.markSaving()
      val journalResult =
        journalRepository.createJournal(
          title = cleanTitle,
          journalType = JournalEntity.JOURNAL_TYPE_AUDIO,
        )
      journalResult.fold(
        onSuccess = { newJournalId ->
          val firstPageId =
            journalRepository.getPagesForJournalOnce(newJournalId).getOrNull()?.firstOrNull()?.id
          if (firstPageId == null) {
            journalRepository.deleteJournal(newJournalId)
            AudioStorageHelper.secureDeleteFile(recorded.tempFile)
            controller.resetToIdle()
            errorMessage.value = "Could not initialize audio journal page."
          } else {
            audioRepo
              .saveRecordedAudioForJournalPage(
                journalId = newJournalId,
                pageId = firstPageId,
                tempFile = recorded.tempFile,
                durationMs = recorded.durationMs,
                isProtected = false,
              )
              .onSuccess {
                controller.markSaved()
                controller.resetToIdle()
                preferencesRepository.setLastOpenedJournalId(newJournalId)
                onCreated(newJournalId)
              }
              .onFailure { err ->
                journalRepository.deleteJournal(newJournalId)
                AudioStorageHelper.secureDeleteFile(recorded.tempFile)
                controller.resetToIdle()
                errorMessage.value = err.message ?: "Could not save audio journal recording."
              }
          }
        },
        onFailure = {
          AudioStorageHelper.secureDeleteFile(recorded.tempFile)
          controller.resetToIdle()
          errorMessage.value = "Could not create audio journal."
        },
      )
    }
  }

  fun renameUnprotectedJournal(journalId: Long, newTitle: String) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val existing = journalRepository.getJournalById(journalId).getOrNull() ?: return@launch
      if (existing.isProtected) {
        errorMessage.value = "Open and unlock the journal to rename it."
        return@launch
      }
      journalRepository
        .updateJournal(existing.copy(title = clean))
        .onFailure { errorMessage.value = "Could not rename journal." }
    }
  }

  fun toggleFavourite(item: JournalLibraryItem) {
    viewModelScope.launch {
      journalRepository
        .toggleFavourite(item.id, !item.isFavourite)
        .onFailure { errorMessage.value = "Could not update favourite status." }
    }
  }

  fun importCoverImage(context: Context, journalId: Long, uri: Uri) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      val existing = journalRepository.getJournalById(journalId).getOrNull()
      if (existing == null) {
        errorMessage.value = "Unable to update cover picture."
        return@launch
      }
      if (existing.isProtected) {
        errorMessage.value = "Open and unlock this journal to change its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      LocalImageStorageHelper.saveJournalCoverFromUri(appContext, journalId, uri)
        .onSuccess { newPath ->
          journalRepository
            .updateCoverImagePath(journalId, newPath)
            .onSuccess {
              if (
                !oldPath.isNullOrBlank() &&
                  oldPath != newPath &&
                  !journalRepository.isCoverPathReferencedElsewhere(oldPath, journalId)
              ) {
                LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
              }
            }
            .onFailure {
              LocalImageStorageHelper.deleteJournalCoverFile(newPath)
              errorMessage.value = "Unable to update cover picture."
            }
        }
        .onFailure {
          errorMessage.value = "Unable to update cover picture."
        }
    }
  }

  fun applyCuratedCoverImage(journalId: Long, assetUri: String) {
    if (CuratedCoverCatalog.findByPath(assetUri) == null) {
      errorMessage.value = "Unable to apply selected cover."
      return
    }
    viewModelScope.launch {
      val existing = journalRepository.getJournalById(journalId).getOrNull()
      if (existing == null) {
        errorMessage.value = "Unable to update cover picture."
        return@launch
      }
      if (existing.isProtected) {
        errorMessage.value = "Open and unlock this journal to change its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      journalRepository
        .updateCoverImagePath(journalId, assetUri)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              oldPath != assetUri &&
              !journalRepository.isCoverPathReferencedElsewhere(oldPath, journalId)
          ) {
            LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
          }
        }
        .onFailure {
          errorMessage.value = "Unable to update cover picture."
        }
    }
  }

  fun removeCoverImage(journalId: Long) {
    viewModelScope.launch {
      val existing = journalRepository.getJournalById(journalId).getOrNull() ?: return@launch
      if (existing.isProtected) {
        errorMessage.value = "Open and unlock this journal to remove its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      journalRepository
        .updateCoverImagePath(journalId, null)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              !journalRepository.isCoverPathReferencedElsewhere(oldPath, journalId)
          ) {
            LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
          }
        }
        .onFailure { errorMessage.value = "Unable to update cover picture." }
    }
  }

  fun setSpineColor(journalId: Long, colorArgb: Int) {
    viewModelScope.launch {
      journalRepository
        .updateSpineColor(journalId, colorArgb)
        .onFailure { errorMessage.value = "Unable to update spine colour." }
    }
  }

  fun randomizeSpineColor(journalId: Long) {
    viewModelScope.launch {
      val currentColor =
        journalRepository.getJournalById(journalId).getOrNull()?.let {
          JournalSpinePalette.resolveDisplayColor(it.spineColorArgb, it.id)
        } ?: uiState.value.journals.firstOrNull { it.id == journalId }?.spineColorArgb
      val nextColor = JournalSpinePalette.pickRandomColor(excludingColorArgb = currentColor)
      journalRepository
        .updateSpineColor(journalId, nextColor)
        .onFailure { errorMessage.value = "Unable to update spine colour." }
    }
  }

  fun deleteJournal(item: JournalLibraryItem) {
    pendingDeletionManager.scheduleJournalDeletion(
      journalId = item.id,
      onCommitDelete = {
        val existing = journalRepository.getJournalById(item.id).getOrNull()
        val storedLastId = preferencesRepository.lastOpenedJournalId.first()
        journalRepository
          .deleteJournal(item.id)
          .onSuccess {
            val coverPath = existing?.coverImagePath
            if (
              !coverPath.isNullOrBlank() &&
                !journalRepository.isCoverPathReferencedElsewhere(coverPath, item.id)
            ) {
              LocalImageStorageHelper.deleteJournalCoverFile(coverPath)
            }
            if (storedLastId == item.id) {
              preferencesRepository.setLastOpenedJournalId(null)
            }
          }
          .onFailure { errorMessage.value = "Could not delete journal." }
      },
    )
  }

  fun undoPendingDelete(token: Long? = null) {
    pendingDeletionManager.undo(token ?: uiState.value.activeUndoEvent?.token)
  }

  fun onHostStop() {
    val snap = recorderController?.snapshot?.value
    if (snap?.state == RecordingState.RECORDING && snap.canPauseResume) {
      recorderController.pauseRecording()
    }
  }

  fun clearError() {
    errorMessage.value = null
  }

  override fun onCleared() {
    recorderController?.release()
    super.onCleared()
  }

  companion object {
    fun provideFactory(
      journalRepository: JournalRepository,
      preferencesRepository: PreferencesRepository,
      audioAttachmentRepository: AudioAttachmentRepository? = null,
      recorderControllerFactory: (() -> AudioRecorderController)? = null,
      pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
      securityManager: ProtectedContentSecurityManager? = null,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        JournalLibraryViewModel(
          journalRepository = journalRepository,
          preferencesRepository = preferencesRepository,
          audioAttachmentRepository = audioAttachmentRepository,
          recorderController = recorderControllerFactory?.invoke(),
          pendingDeletionManager = pendingDeletionManager,
          securityManager = securityManager,
        )
      }
    }
  }
}
