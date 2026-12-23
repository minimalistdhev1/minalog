package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.AudioPlayerController
import com.example.audio.AudioRecorderController
import com.example.audio.AudioStorageHelper
import com.example.audio.PlaybackSnapshot
import com.example.audio.PlaybackState
import com.example.audio.RecorderSnapshot
import com.example.audio.RecordingState
import com.example.data.local.AudioAttachmentEntity
import com.example.data.local.NoteEntity
import com.example.data.repository.AudioAttachmentDisplayModel
import com.example.data.repository.AudioAttachmentRepository
import com.example.data.repository.NoteRepository
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.PreferencesRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.ItemSecurityStatus
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.util.LocalImageStorageHelper
import javax.crypto.Cipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SaveStatus {
  IDLE,
  SAVING,
  SAVED,
  ERROR,
}

data class NoteEditorUiState(
  val noteId: Long? = null,
  val title: String = "",
  val content: String = "",
  val audioAttachments: List<AudioAttachmentDisplayModel> = emptyList(),
  val createdAt: Long? = null,
  val updatedAt: Long? = null,
  val wallpaperPath: String? = null,
  val textColorArgb: Int? = null,
  val isFavourite: Boolean = false,
  val isDailyAffirmation: Boolean = false,
  val isSelectedDailyAffirmation: Boolean = false,
  val isProtected: Boolean = false,
  val isUnlocked: Boolean = true,
  val securityStatus: ItemSecurityStatus = ItemSecurityStatus(),
  val isAuthBusy: Boolean = false,
  val authErrorMessage: String? = null,
  val biometricInvalidatedNotice: String? = null,
  val isLoaded: Boolean = false,
  val isDeleted: Boolean = false,
  val saveStatus: SaveStatus = SaveStatus.IDLE,
  val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorViewModel(
  initialNoteId: Long,
  initialAsAffirmation: Boolean,
  private val noteRepository: NoteRepository,
  private val preferencesRepository: PreferencesRepository,
  private val securityManager: ProtectedContentSecurityManager? = null,
  private val onWidgetDataChanged: suspend () -> Unit = {},
  private val autoSaveDebounceMs: Long = 400L,
  private val audioAttachmentRepository: AudioAttachmentRepository? = null,
  private val recorderController: AudioRecorderController? = null,
  private val playerController: AudioPlayerController? = null,
  private val pendingDeletionManager: PendingDeletionManager? = null,
) : ViewModel() {

  constructor(
    initialNoteId: Long,
    initialAsAffirmation: Boolean,
    noteRepository: NoteRepository,
    preferencesRepository: PreferencesRepository,
    onWidgetDataChanged: suspend () -> Unit = {},
    autoSaveDebounceMs: Long = 400L,
  ) : this(
    initialNoteId = initialNoteId,
    initialAsAffirmation = initialAsAffirmation,
    noteRepository = noteRepository,
    preferencesRepository = preferencesRepository,
    securityManager = null,
    onWidgetDataChanged = onWidgetDataChanged,
    autoSaveDebounceMs = autoSaveDebounceMs,
  )

  private val _uiState = MutableStateFlow(NoteEditorUiState())
  val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

  val recorderSnapshot: StateFlow<RecorderSnapshot> =
    recorderController?.snapshot ?: MutableStateFlow(RecorderSnapshot()).asStateFlow()

  val playbackSnapshot: StateFlow<PlaybackSnapshot> =
    playerController?.snapshot ?: MutableStateFlow(PlaybackSnapshot()).asStateFlow()

  private val saveMutex = Mutex()
  private var autoSaveJob: Job? = null
  private var hasPendingChanges = false
  private var cachedEncryptedNote: NoteEntity? = null
  private var cachedAudioEntities: List<AudioAttachmentEntity> = emptyList()

  init {
    if (initialNoteId > 0L) {
      loadExistingNote(initialNoteId)
    } else {
      _uiState.update {
        it.copy(
          isLoaded = true,
          isDailyAffirmation = initialAsAffirmation,
        )
      }
    }

    if (audioAttachmentRepository != null) {
      viewModelScope.launch {
        _uiState
          .map { Triple(it.noteId, it.isProtected, it.isUnlocked) }
          .distinctUntilChanged()
          .flatMapLatest { (noteId, isProtected, isUnlocked) ->
            if (noteId == null || (isProtected && !isUnlocked)) {
              flowOf(emptyList())
            } else {
              audioAttachmentRepository.observeForNote(noteId)
            }
          }
          .collect { entities ->
            cachedAudioEntities = entities
            val state = _uiState.value
            val noteId = state.noteId
            val models =
              if (noteId == null) emptyList()
              else
                audioAttachmentRepository.mapToDisplayModels(
                  entities = entities,
                  scope = ProtectedScope.NOTE,
                  targetId = noteId,
                  isParentProtected = state.isProtected,
                  isParentUnlocked = state.isUnlocked,
                )
            _uiState.update { it.copy(audioAttachments = models) }
          }
      }
    }

    if (securityManager != null) {
      viewModelScope.launch {
        securityManager.unlockedKeys.collect { unlocked ->
          val current = _uiState.value
          val id = current.noteId ?: return@collect
          if (current.isProtected && current.isUnlocked) {
            val key = securityManager.recordKey(ProtectedScope.NOTE, id)
            if (!unlocked.contains(key)) {
              clearDecryptedInState()
            }
          }
        }
      }
    }
  }

  private fun loadExistingNote(id: Long) {
    viewModelScope.launch {
      val selectedId = preferencesRepository.selectedAffirmationId.first()
      noteRepository
        .getNoteById(id)
        .onSuccess { note ->
          if (note != null) {
            if (note.isProtected && securityManager != null) {
              cachedEncryptedNote = note
              val status = securityManager.getStatus(ProtectedScope.NOTE, note.id)
              val alreadyUnlocked = securityManager.isItemUnlocked(ProtectedScope.NOTE, note.id)
              if (alreadyUnlocked) {
                val decrypted =
                  securityManager
                    .decryptNote(note.id, note.encryptedTitle, note.encryptedContent)
                    .getOrNull()
                if (decrypted != null) {
                  _uiState.update {
                    it.copy(
                      noteId = note.id,
                      title = decrypted.title,
                      content = decrypted.content,
                      createdAt = note.createdAt,
                      updatedAt = note.updatedAt,
                      wallpaperPath = note.wallpaperPath,
                      textColorArgb = note.textColorArgb,
                      isFavourite = note.isFavourite,
                      isDailyAffirmation = false,
                      isSelectedDailyAffirmation = false,
                      isProtected = true,
                      isUnlocked = true,
                      securityStatus = status,
                      isLoaded = true,
                      saveStatus = SaveStatus.SAVED,
                    )
                  }
                  return@onSuccess
                }
              }
              _uiState.update {
                it.copy(
                  noteId = note.id,
                  title = "",
                  content = "",
                  createdAt = note.createdAt,
                  updatedAt = note.updatedAt,
                  wallpaperPath = note.wallpaperPath,
                  textColorArgb = note.textColorArgb,
                  isFavourite = note.isFavourite,
                  isDailyAffirmation = false,
                  isSelectedDailyAffirmation = false,
                  isProtected = true,
                  isUnlocked = false,
                  securityStatus = status,
                  isLoaded = true,
                  saveStatus = SaveStatus.IDLE,
                )
              }
            } else {
              _uiState.update {
                it.copy(
                  noteId = note.id,
                  title = note.title,
                  content = note.content,
                  createdAt = note.createdAt,
                  updatedAt = note.updatedAt,
                  wallpaperPath = note.wallpaperPath,
                  textColorArgb = note.textColorArgb,
                  isFavourite = note.isFavourite,
                  isDailyAffirmation = note.isDailyAffirmation,
                  isSelectedDailyAffirmation = note.isDailyAffirmation && selectedId == note.id,
                  isProtected = false,
                  isUnlocked = true,
                  isLoaded = true,
                  saveStatus = SaveStatus.SAVED,
                )
              }
            }
          } else {
            _uiState.update {
              it.copy(
                isLoaded = true,
                errorMessage = "This note could not be found.",
              )
            }
          }
        }
        .onFailure {
          _uiState.update {
            it.copy(
              isLoaded = true,
              errorMessage = "Unable to open note.",
            )
          }
        }
    }
  }

  private fun clearDecryptedInState() {
    autoSaveJob?.cancel()
    hasPendingChanges = false
    playerController?.stop()
    recorderController?.cancelRecording()
    cachedAudioEntities = emptyList()
    _uiState.update {
      it.copy(
        title = "",
        content = "",
        audioAttachments = emptyList(),
        isUnlocked = false,
        saveStatus = SaveStatus.IDLE,
      )
    }
  }

  fun onTitleChange(newTitle: String) {
    if (_uiState.value.isProtected && !_uiState.value.isUnlocked) return
    _uiState.update {
      it.copy(title = newTitle, saveStatus = SaveStatus.SAVING, errorMessage = null)
    }
    scheduleAutoSave()
  }

  fun onContentChange(newContent: String) {
    if (_uiState.value.isProtected && !_uiState.value.isUnlocked) return
    _uiState.update {
      it.copy(content = newContent, saveStatus = SaveStatus.SAVING, errorMessage = null)
    }
    scheduleAutoSave()
  }

  fun toggleFavourite() {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    _uiState.update {
      it.copy(
        isFavourite = !it.isFavourite,
        saveStatus = SaveStatus.SAVING,
        errorMessage = null,
      )
    }
    hasPendingChanges = true
    viewModelScope.launch { persistChanges() }
  }

  fun toggleDailyAffirmation() {
    if (_uiState.value.isProtected) return
    val nextAffirmation = !_uiState.value.isDailyAffirmation
    _uiState.update {
      it.copy(
        isDailyAffirmation = nextAffirmation,
        isSelectedDailyAffirmation = if (nextAffirmation) it.isSelectedDailyAffirmation else false,
        saveStatus = SaveStatus.SAVING,
        errorMessage = null,
      )
    }
    hasPendingChanges = true
    viewModelScope.launch {
      persistChanges()
      if (!nextAffirmation) {
        val currentId = _uiState.value.noteId
        if (currentId != null && preferencesRepository.selectedAffirmationId.first() == currentId) {
          preferencesRepository.setSelectedAffirmationId(null)
          onWidgetDataChanged()
        }
      }
    }
  }

  fun setAsCurrentDailyAffirmation() {
    if (_uiState.value.isProtected) return
    _uiState.update {
      it.copy(
        isDailyAffirmation = true,
        isSelectedDailyAffirmation = true,
        saveStatus = SaveStatus.SAVING,
        errorMessage = null,
      )
    }
    hasPendingChanges = true
    viewModelScope.launch {
      persistChanges()
      val savedId = _uiState.value.noteId
      if (savedId != null) {
        preferencesRepository.setSelectedAffirmationId(savedId)
        onWidgetDataChanged()
      }
    }
  }

  fun importWallpaperImage(context: Context, uri: Uri) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    val appContext = context.applicationContext
    viewModelScope.launch {
      val targetId =
        ensureNoteIdForProtection().getOrElse {
          _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
          return@launch
        }
      val oldPath = _uiState.value.wallpaperPath
      LocalImageStorageHelper.saveNoteWallpaperFromUri(appContext, targetId, uri)
        .onSuccess { newPath ->
          noteRepository
            .updateWallpaperPath(targetId, newPath)
            .onSuccess {
              cachedEncryptedNote = cachedEncryptedNote?.copy(wallpaperPath = newPath)
              _uiState.update {
                it.copy(
                  wallpaperPath = newPath,
                  saveStatus = SaveStatus.SAVED,
                  errorMessage = null,
                )
              }
              if (
                !oldPath.isNullOrBlank() &&
                  oldPath != newPath &&
                  !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, targetId)
              ) {
                LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
              }
            }
            .onFailure {
              LocalImageStorageHelper.deleteNoteWallpaperFile(newPath)
              _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
            }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
        }
    }
  }

  fun applyCuratedWallpaper(assetUri: String) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    if (CuratedCoverCatalog.findByPath(assetUri) == null) {
      _uiState.update { it.copy(errorMessage = "Unable to apply selected wallpaper.") }
      return
    }
    viewModelScope.launch {
      val targetId =
        ensureNoteIdForProtection().getOrElse {
          _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
          return@launch
        }
      val oldPath = _uiState.value.wallpaperPath
      noteRepository
        .updateWallpaperPath(targetId, assetUri)
        .onSuccess {
          cachedEncryptedNote = cachedEncryptedNote?.copy(wallpaperPath = assetUri)
          _uiState.update {
            it.copy(
              wallpaperPath = assetUri,
              saveStatus = SaveStatus.SAVED,
              errorMessage = null,
            )
          }
          if (
            !oldPath.isNullOrBlank() &&
              oldPath != assetUri &&
              !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, targetId)
          ) {
            LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
          }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
        }
    }
  }

  fun updateTextColor(colorArgb: Int?) {
    viewModelScope.launch {
      val id = _uiState.value.noteId
      _uiState.update { it.copy(textColorArgb = colorArgb) }
      if (id != null) {
        noteRepository.updateTextColor(id, colorArgb)
      }
      onWidgetDataChanged()
    }
  }

  fun removeWallpaperImage() {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    val targetId = state.noteId ?: return
    val oldPath = state.wallpaperPath
    viewModelScope.launch {
      noteRepository
        .updateWallpaperPath(targetId, null)
        .onSuccess {
          cachedEncryptedNote = cachedEncryptedNote?.copy(wallpaperPath = null)
          _uiState.update {
            it.copy(
              wallpaperPath = null,
              saveStatus = SaveStatus.SAVED,
              errorMessage = null,
            )
          }
          if (
            !oldPath.isNullOrBlank() &&
              !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, targetId)
          ) {
            LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
          }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update note wallpaper.") }
        }
    }
  }

  suspend fun prepareBiometricEnrollmentCipher(noteId: Long): BiometricCipherInitResult? {
    val manager = securityManager ?: return null
    return manager.prepareBiometricEnrollmentCipher(ProtectedScope.NOTE, noteId)
  }

  suspend fun prepareBiometricUnlockCipher(): BiometricCipherInitResult? {
    val manager = securityManager ?: return null
    val noteId = _uiState.value.noteId ?: return null
    val res = manager.prepareBiometricUnlockCipher(ProtectedScope.NOTE, noteId)
    if (res.permanentlyInvalidated) {
      val updatedStatus = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update {
        it.copy(
          securityStatus = updatedStatus,
          biometricInvalidatedNotice =
            "Device fingerprint enrollment changed. Please unlock with your primary credential.",
        )
      }
    }
    return res
  }

  suspend fun ensureNoteIdForProtection(): Result<Long> {
    val currentId = _uiState.value.noteId
    if (currentId != null) {
      flushSave()
      return Result.success(currentId)
    }
    return saveMutex.withLock {
      val snapshot = _uiState.value
      val existingId = snapshot.noteId
      if (existingId != null) return@withLock Result.success(existingId)
      noteRepository
        .createNote(
          title = snapshot.title,
          content = snapshot.content,
          isFavourite = snapshot.isFavourite,
          isDailyAffirmation = false,
        )
        .onSuccess { newId ->
          val now = System.currentTimeMillis()
          _uiState.update {
            it.copy(
              noteId = newId,
              createdAt = it.createdAt ?: now,
              updatedAt = now,
              saveStatus = SaveStatus.SAVED,
            )
          }
        }
    }
  }

  fun protectCurrentNote(
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    protectNoteWithRecovery(
      method = method,
      rawCredential = rawCredential,
      biometricCipher = biometricCipher,
      hardwareBackedBiometric = hardwareBackedBiometric,
      recoveryCode = null,
      onCompleted = onCompleted,
    )
  }

  fun protectNoteWithRecovery(
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    recoveryCode: String? = null,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    val manager = securityManager ?: return
    if (_uiState.value.isDailyAffirmation) {
      onCompleted(Result.failure(IllegalStateException("Affirmations cannot be protected.")))
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val idResult = ensureNoteIdForProtection()
      val noteId = idResult.getOrNull()
      if (noteId == null) {
        val err = idResult.exceptionOrNull() ?: IllegalStateException("Unable to save note.")
        _uiState.update {
          it.copy(isAuthBusy = false, authErrorMessage = err.message ?: "Unable to protect note.")
        }
        onCompleted(Result.failure(err))
        return@launch
      }

      val result =
        manager.protectNote(
          noteId = noteId,
          method = method,
          rawCredential = rawCredential,
          biometricEnrolledCipher = biometricCipher,
          hardwareBackedBiometric = hardwareBackedBiometric,
          recoveryCode = recoveryCode,
        )
      if (result.isSuccess) {
        val updatedEntity = noteRepository.getNoteById(noteId).getOrNull()
        cachedEncryptedNote = updatedEntity
        val status = manager.getStatus(ProtectedScope.NOTE, noteId)
        _uiState.update {
          it.copy(
            isProtected = true,
            isUnlocked = true,
            securityStatus = status,
            isAuthBusy = false,
            authErrorMessage = null,
          )
        }
        onWidgetDataChanged()
      } else {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            authErrorMessage = result.exceptionOrNull()?.message ?: "Protection failed.",
          )
        }
      }
      onCompleted(result)
    }
  }

  fun unlockWithCredential(rawCredential: String) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val outcome = manager.unlockWithCredential(ProtectedScope.NOTE, noteId, rawCredential)
      handleUnlockOutcome(noteId, outcome)
    }
  }

  fun unlockWithBiometricCipher(cipher: Cipher) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val outcome = manager.unlockWithBiometricCipher(ProtectedScope.NOTE, noteId, cipher)
      handleUnlockOutcome(noteId, outcome)
    }
  }

  private suspend fun handleUnlockOutcome(noteId: Long, outcome: UnlockOutcome) {
    val manager = securityManager ?: return
    val status = manager.getStatus(ProtectedScope.NOTE, noteId)
    when (outcome) {
      is UnlockOutcome.Success -> {
        val note = noteRepository.getNoteById(noteId).getOrNull() ?: cachedEncryptedNote
        if (note != null) {
          val decrypted =
            manager.decryptNote(note.id, note.encryptedTitle, note.encryptedContent).getOrNull()
          if (decrypted != null) {
            cachedEncryptedNote = note
            _uiState.update {
              it.copy(
                title = decrypted.title,
                content = decrypted.content,
                wallpaperPath = note.wallpaperPath,
                isUnlocked = true,
                securityStatus = status,
                isAuthBusy = false,
                authErrorMessage = null,
                biometricInvalidatedNotice = null,
                saveStatus = SaveStatus.SAVED,
              )
            }
            return
          }
        }
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            securityStatus = status,
            authErrorMessage = "Unable to decrypt note content.",
          )
        }
      }
      is UnlockOutcome.InvalidCredential -> {
        val msg =
          if (outcome.lockoutRemainingMs > 0L) {
            "Incorrect credential. Locked for ${(outcome.lockoutRemainingMs / 1000L).coerceAtLeast(1)}s."
          } else {
            "Incorrect credential (attempt ${outcome.failedAttempts})."
          }
        _uiState.update {
          it.copy(isAuthBusy = false, securityStatus = status, authErrorMessage = msg)
        }
      }
      is UnlockOutcome.LockedOut -> {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            securityStatus = status,
            authErrorMessage =
              "Locked out. Wait ${(outcome.remainingMs / 1000L).coerceAtLeast(1)}s.",
          )
        }
      }
      UnlockOutcome.BiometricKeyInvalidated -> {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            securityStatus = status,
            authErrorMessage = "Fingerprint changed. Use your primary credential.",
          )
        }
      }
      is UnlockOutcome.BiometricUnavailable -> {
        _uiState.update {
          it.copy(isAuthBusy = false, securityStatus = status, authErrorMessage = outcome.message)
        }
      }
      is UnlockOutcome.Error -> {
        _uiState.update {
          it.copy(isAuthBusy = false, securityStatus = status, authErrorMessage = outcome.message)
        }
      }
    }
  }

  fun lockNoteNow() {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      flushSave()
      manager.lockItem(ProtectedScope.NOTE, noteId)
      clearDecryptedInState()
    }
  }

  fun enableBiometricAfterUnlock(cipher: Cipher, hardwareBacked: Boolean) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      manager
        .enableBiometricAfterUnlock(ProtectedScope.NOTE, noteId, cipher, hardwareBacked)
        .onSuccess {
          val status = manager.getStatus(ProtectedScope.NOTE, noteId)
          _uiState.update { it.copy(securityStatus = status) }
        }
        .onFailure { e ->
          _uiState.update { it.copy(errorMessage = e.message ?: "Unable to enable fingerprint.") }
        }
    }
  }

  fun disableBiometric() {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      manager.disableBiometric(ProtectedScope.NOTE, noteId)
      val status = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update { it.copy(securityStatus = status) }
    }
  }

  suspend fun prepareDeviceCredentialEnrollmentKey(): Boolean {
    val manager = securityManager ?: return false
    val noteId = _uiState.value.noteId ?: return false
    return manager.prepareDeviceCredentialEnrollmentKey(ProtectedScope.NOTE, noteId)
  }

  fun enrollDeviceCredentialAfterUnlock(onCompleted: (Result<Unit>) -> Unit = {}) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      val result = manager.enrollDeviceCredentialAfterUnlock(ProtectedScope.NOTE, noteId)
      val status = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update { it.copy(securityStatus = status) }
      onCompleted(result)
    }
  }

  fun disableDeviceCredential() {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      manager.disableDeviceCredential(ProtectedScope.NOTE, noteId)
      val status = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update { it.copy(securityStatus = status) }
    }
  }

  fun enableOrRegenerateRecoveryCodeAfterUnlock(
    rawCode: String,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      val res = manager.enableOrRegenerateRecoveryCodeAfterUnlock(ProtectedScope.NOTE, noteId, rawCode)
      val status = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update { it.copy(securityStatus = status) }
      onCompleted(res)
    }
  }

  suspend fun verifyRecoveryCode(rawCode: String): UnlockOutcome {
    val manager = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val noteId = _uiState.value.noteId ?: return UnlockOutcome.Error("Note ID missing.")
    val outcome = manager.unlockWithRecoveryCode(ProtectedScope.NOTE, noteId, rawCode)
    handleUnlockOutcome(noteId, outcome)
    return outcome
  }

  suspend fun verifyDeviceCredentialForRecovery(): UnlockOutcome {
    val manager = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val noteId = _uiState.value.noteId ?: return UnlockOutcome.Error("Note ID missing.")
    val outcome = manager.unlockWithDeviceCredential(ProtectedScope.NOTE, noteId)
    handleUnlockOutcome(noteId, outcome)
    return outcome
  }

  suspend fun verifyBiometricForRecovery(cipher: Cipher): UnlockOutcome {
    val manager = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val noteId = _uiState.value.noteId ?: return UnlockOutcome.Error("Note ID missing.")
    val outcome = manager.unlockWithBiometricCipher(ProtectedScope.NOTE, noteId, cipher)
    handleUnlockOutcome(noteId, outcome)
    return outcome
  }

  suspend fun resetPrimaryCredentialAfterRecovery(
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<String?> {
    val manager = securityManager ?: return Result.failure(IllegalStateException("Unavailable."))
    val noteId = _uiState.value.noteId ?: return Result.failure(IllegalStateException("Note ID missing."))
    val result =
      manager.resetPrimaryCredentialWithRotation(
        ProtectedScope.NOTE,
        noteId,
        newMethod,
        newRawCredential,
      )
    val status = manager.getStatus(ProtectedScope.NOTE, noteId)
    _uiState.update {
      it.copy(
        securityStatus = status,
        authErrorMessage = result.exceptionOrNull()?.message,
      )
    }
    return result
  }

  fun changeAuthMethod(
    currentCredential: String,
    newMethod: PrimaryAuthMethod,
    newCredential: String,
    onCompleted: (Result<Unit>) -> Unit,
  ) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val result =
        manager.changeAuthMethod(
          ProtectedScope.NOTE,
          noteId,
          currentCredential,
          newMethod,
          newCredential,
        )
      val status = manager.getStatus(ProtectedScope.NOTE, noteId)
      _uiState.update {
        it.copy(
          isAuthBusy = false,
          securityStatus = status,
          authErrorMessage = result.exceptionOrNull()?.message,
        )
      }
      onCompleted(result)
    }
  }

  fun removeProtection(onCompleted: (Result<Unit>) -> Unit = {}) {
    val manager = securityManager ?: return
    val noteId = _uiState.value.noteId ?: return
    viewModelScope.launch {
      flushSave()
      val result = manager.removeNoteProtection(noteId)
      result
        .onSuccess {
          cachedEncryptedNote = null
          _uiState.update {
            it.copy(
              isProtected = false,
              isUnlocked = true,
              securityStatus = ItemSecurityStatus(),
            )
          }
          onWidgetDataChanged()
        }
        .onFailure { e ->
          _uiState.update {
            it.copy(errorMessage = e.message ?: "Could not remove protection.")
          }
        }
      onCompleted(result)
    }
  }

  private fun scheduleAutoSave() {
    hasPendingChanges = true
    autoSaveJob?.cancel()
    autoSaveJob =
      viewModelScope.launch {
        delay(autoSaveDebounceMs)
        persistChanges()
      }
  }

  suspend fun flushSave() {
    autoSaveJob?.cancel()
    if (hasPendingChanges) {
      persistChanges()
    }
  }

  fun flushSaveAsync() {
    autoSaveJob?.cancel()
    if (hasPendingChanges) {
      CoroutineScope(Dispatchers.IO + NonCancellable).launch { persistChanges() }
    }
  }

  private suspend fun persistChanges() {
    saveMutex.withLock {
      val snapshot = _uiState.value
      if (!snapshot.isLoaded || snapshot.isDeleted) return
      if (snapshot.isProtected && !snapshot.isUnlocked) return

      val currentId = snapshot.noteId
      val hasAnyContent =
        snapshot.title.isNotBlank() ||
          snapshot.content.isNotBlank() ||
          !snapshot.wallpaperPath.isNullOrBlank() ||
          snapshot.audioAttachments.isNotEmpty()

      if (currentId == null) {
        if (!hasAnyContent) {
          hasPendingChanges = false
          _uiState.update { it.copy(saveStatus = SaveStatus.IDLE) }
          return
        }

        val now = System.currentTimeMillis()
        noteRepository
          .createNote(
            title = snapshot.title,
            content = snapshot.content,
            isFavourite = snapshot.isFavourite,
            isDailyAffirmation = snapshot.isDailyAffirmation,
          )
          .onSuccess { newId ->
            hasPendingChanges = false
            _uiState.update {
              it.copy(
                noteId = newId,
                createdAt = it.createdAt ?: now,
                updatedAt = System.currentTimeMillis(),
                saveStatus = SaveStatus.SAVED,
                errorMessage = null,
              )
            }
            onWidgetDataChanged()
          }
          .onFailure {
            _uiState.update {
              it.copy(
                saveStatus = SaveStatus.ERROR,
                errorMessage = "Could not save note.",
              )
            }
          }
      } else if (snapshot.isProtected && securityManager != null) {
        val now = System.currentTimeMillis()
        val encrypted = securityManager.encryptNoteFields(currentId, snapshot.title, snapshot.content)
        if (encrypted.isFailure) {
          _uiState.update {
            it.copy(
              saveStatus = SaveStatus.ERROR,
              errorMessage = "Could not encrypt note changes.",
            )
          }
          return
        }
        val (encTitle, encContent) = encrypted.getOrThrow()
        val entity =
          NoteEntity(
            id = currentId,
            title = "",
            content = "",
            createdAt = snapshot.createdAt ?: now,
            updatedAt = now,
            isFavourite = snapshot.isFavourite,
            isDailyAffirmation = false,
            isProtected = true,
            encryptedTitle = encTitle,
            encryptedContent = encContent,
            encryptionVersion = 1,
            wallpaperPath = snapshot.wallpaperPath ?: cachedEncryptedNote?.wallpaperPath,
          )
        noteRepository
          .updateNote(entity)
          .onSuccess {
            hasPendingChanges = false
            cachedEncryptedNote = entity
            _uiState.update {
              it.copy(
                updatedAt = now,
                saveStatus = SaveStatus.SAVED,
                errorMessage = null,
              )
            }
          }
          .onFailure {
            _uiState.update {
              it.copy(
                saveStatus = SaveStatus.ERROR,
                errorMessage = "Could not save encrypted note.",
              )
            }
          }
      } else {
        val now = System.currentTimeMillis()
        val entity =
          NoteEntity(
            id = currentId,
            title = snapshot.title,
            content = snapshot.content,
            createdAt = snapshot.createdAt ?: now,
            updatedAt = now,
            isFavourite = snapshot.isFavourite,
            isDailyAffirmation = snapshot.isDailyAffirmation,
            wallpaperPath = snapshot.wallpaperPath,
          )
        noteRepository
          .updateNote(entity)
          .onSuccess {
            hasPendingChanges = false
            _uiState.update {
              it.copy(
                updatedAt = now,
                saveStatus = SaveStatus.SAVED,
                errorMessage = null,
              )
            }
            onWidgetDataChanged()
          }
          .onFailure {
            _uiState.update {
              it.copy(
                saveStatus = SaveStatus.ERROR,
                errorMessage = "Could not save changes.",
              )
            }
          }
      }
    }
  }

  fun deleteNote() {
    autoSaveJob?.cancel()
    viewModelScope.launch {
      if (hasPendingChanges && _uiState.value.noteId != null) {
        persistChanges()
      }
      hasPendingChanges = false
      saveMutex.withLock {
        val id = _uiState.value.noteId
        if (id == null) {
          _uiState.update { it.copy(isDeleted = true) }
          return@withLock
        }
        val commitDelete: suspend () -> Unit = {
          val currentSelectedId = preferencesRepository.selectedAffirmationId.first()
          noteRepository
            .moveNoteToTrash(id)
            .onSuccess {
              securityManager?.lockItem(ProtectedScope.NOTE, id)
              if (currentSelectedId == id) {
                preferencesRepository.setSelectedAffirmationId(null)
              }
              onWidgetDataChanged()
            }
        }
        val deletionManager = pendingDeletionManager
        if (deletionManager != null) {
          deletionManager.scheduleNoteDeletion(noteId = id, onCommitDelete = commitDelete)
          _uiState.update { it.copy(isDeleted = true) }
        } else {
          commitDelete()
          _uiState.update { it.copy(isDeleted = true) }
        }
      }
    }
  }

  fun startAudioRecording() {
    val state = _uiState.value
    if (state.isDailyAffirmation || (state.isProtected && !state.isUnlocked)) return
    recorderController?.startRecording()?.onFailure { err ->
      _uiState.update { it.copy(errorMessage = err.message ?: "Unable to start recording.") }
    }
  }

  fun pauseAudioRecording() {
    recorderController?.pauseRecording()?.onFailure { err ->
      _uiState.update { it.copy(errorMessage = err.message ?: "Unable to pause recording.") }
    }
  }

  fun resumeAudioRecording() {
    recorderController?.resumeRecording()?.onFailure { err ->
      _uiState.update { it.copy(errorMessage = err.message ?: "Unable to resume recording.") }
    }
  }

  fun cancelAudioRecording() {
    recorderController?.cancelRecording()
  }

  fun stopAndSaveAudioRecording(onCompleted: (Result<Unit>) -> Unit = {}) {
    val controller = recorderController ?: return
    val repo = audioAttachmentRepository ?: return
    val state = _uiState.value
    if (state.isDailyAffirmation || (state.isProtected && !state.isUnlocked)) {
      controller.cancelRecording()
      onCompleted(Result.failure(SecurityException("Cannot attach audio here.")))
      return
    }

    val recorded =
      controller.stopAndSave().getOrElse { err ->
        _uiState.update { it.copy(errorMessage = err.message ?: "Unable to save recording.") }
        onCompleted(Result.failure(err))
        return
      }

    viewModelScope.launch {
      controller.markSaving()
      val noteIdResult = ensureNoteIdForProtection()
      val noteId = noteIdResult.getOrNull()
      if (noteId == null) {
        AudioStorageHelper.secureDeleteFile(recorded.tempFile)
        controller.resetToIdle()
        val err = noteIdResult.exceptionOrNull() ?: IllegalStateException("Could not create note.")
        _uiState.update { it.copy(errorMessage = err.message ?: "Could not save audio note.") }
        onCompleted(Result.failure(err))
        return@launch
      }

      val saveResult =
        repo.saveRecordedAudioForNote(
          noteId = noteId,
          tempFile = recorded.tempFile,
          durationMs = recorded.durationMs,
          isProtected = _uiState.value.isProtected,
        )
      saveResult
        .onSuccess {
          val now = System.currentTimeMillis()
          _uiState.update { it.copy(updatedAt = now, saveStatus = SaveStatus.SAVED) }
          controller.markSaved()
          controller.resetToIdle()
          onCompleted(Result.success(Unit))
        }
        .onFailure { err ->
          AudioStorageHelper.secureDeleteFile(recorded.tempFile)
          controller.resetToIdle()
          _uiState.update {
            it.copy(errorMessage = err.message ?: "Could not save audio recording.")
          }
          onCompleted(Result.failure(err))
        }
    }
  }

  fun togglePlayPauseAudio(attachment: AudioAttachmentDisplayModel) {
    val player = playerController ?: return
    val repo = audioAttachmentRepository ?: return
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return

    val snap = player.snapshot.value
    if (snap.attachmentId == attachment.id) {
      when (snap.state) {
        PlaybackState.PLAYING -> {
          player.pause()
          return
        }
        PlaybackState.PAUSED,
        PlaybackState.COMPLETED -> {
          player.resume()
          return
        }
        else -> Unit
      }
    }

    val entity = cachedAudioEntities.firstOrNull { it.id == attachment.id } ?: return
    viewModelScope.launch {
      repo
        .resolvePlaybackSource(entity)
        .onSuccess { source ->
          player.play(attachment.id, source, attachment.durationMs)
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(errorMessage = err.message ?: "Unable to open audio recording.")
          }
        }
    }
  }

  fun seekAudio(attachmentId: Long, positionMs: Long) {
    val player = playerController ?: return
    if (player.snapshot.value.attachmentId == attachmentId) {
      player.seekTo(positionMs)
    }
  }

  fun deleteAudioAttachment(attachment: AudioAttachmentDisplayModel) {
    val repo = audioAttachmentRepository ?: return
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      if (playerController?.snapshot?.value?.attachmentId == attachment.id) {
        playerController.stop()
      }
      repo
        .deleteAttachment(attachment.id)
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Could not delete audio recording.") }
        }
    }
  }

  fun onHostStop() {
    val snap = recorderController?.snapshot?.value
    if (snap?.state == RecordingState.RECORDING && snap.canPauseResume) {
      recorderController.pauseRecording()
    }
    if (playerController?.snapshot?.value?.state == PlaybackState.PLAYING) {
      playerController.pause()
    }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null, authErrorMessage = null) }
  }

  override fun onCleared() {
    if (hasPendingChanges) {
      val snapshot = _uiState.value
      if (snapshot.isLoaded && !snapshot.isDeleted && (!snapshot.isProtected || snapshot.isUnlocked)) {
        CoroutineScope(Dispatchers.IO + NonCancellable).launch { persistChanges() }
      }
    }
    autoSaveJob?.cancel()
    recorderController?.release()
    playerController?.release()
    super.onCleared()
  }

  companion object {
    fun provideFactory(
      noteId: Long,
      initialAsAffirmation: Boolean,
      noteRepository: NoteRepository,
      preferencesRepository: PreferencesRepository,
      securityManager: ProtectedContentSecurityManager? = null,
      onWidgetDataChanged: suspend () -> Unit = {},
      audioAttachmentRepository: AudioAttachmentRepository? = null,
      recorderControllerFactory: (() -> AudioRecorderController)? = null,
      playerControllerFactory: (() -> AudioPlayerController)? = null,
      pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        NoteEditorViewModel(
          initialNoteId = noteId,
          initialAsAffirmation = initialAsAffirmation,
          noteRepository = noteRepository,
          preferencesRepository = preferencesRepository,
          securityManager = securityManager,
          onWidgetDataChanged = onWidgetDataChanged,
          audioAttachmentRepository = audioAttachmentRepository,
          recorderController = recorderControllerFactory?.invoke(),
          playerController = playerControllerFactory?.invoke(),
          pendingDeletionManager = pendingDeletionManager,
        )
      }
    }
  }
}
