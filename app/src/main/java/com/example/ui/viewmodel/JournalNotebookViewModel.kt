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
import com.example.data.local.JournalEntity
import com.example.data.local.JournalPageEntity
import com.example.data.local.JournalSpinePalette
import com.example.data.repository.AudioAttachmentDisplayModel
import com.example.data.repository.AudioAttachmentRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.PreferencesRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.ItemSecurityStatus
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class JournalPageDisplayModel(
  val id: Long,
  val pageNumber: Int,
  val title: String,
  val content: String,
  val createdAt: Long,
  val updatedAt: Long,
)

enum class JournalAudioRecordTarget {
  CURRENT_PAGE,
  NEW_PAGE,
}

data class JournalNotebookUiState(
  val journalId: Long = -1L,
  val journalName: String = "My Journal",
  val journalType: String = JournalEntity.JOURNAL_TYPE_TEXT,
  val coverImagePath: String? = null,
  val textColorArgb: Int? = null,
  val spineColorArgb: Int = JournalSpinePalette.DEFAULT_FALLBACK_COLOR,
  val isFavourite: Boolean = false,
  val pages: List<JournalPageDisplayModel> = emptyList(),
  val currentPageIndex: Int = 0,
  val currentPageAudio: List<AudioAttachmentDisplayModel> = emptyList(),
  val isProtected: Boolean = false,
  val isUnlocked: Boolean = true,
  val securityStatus: ItemSecurityStatus = ItemSecurityStatus(),
  val isAuthBusy: Boolean = false,
  val authErrorMessage: String? = null,
  val biometricInvalidatedNotice: String? = null,
  val isLoaded: Boolean = false,
  val saveStatus: SaveStatus = SaveStatus.IDLE,
  val errorMessage: String? = null,
) {
  val currentPage: JournalPageDisplayModel?
    get() = pages.getOrNull(currentPageIndex)
}

@OptIn(ExperimentalCoroutinesApi::class)
class JournalNotebookViewModel(
  private val journalId: Long,
  private val journalRepository: JournalRepository,
  private val preferencesRepository: PreferencesRepository,
  private val securityManager: ProtectedContentSecurityManager,
  private val audioAttachmentRepository: AudioAttachmentRepository? = null,
  private val recorderController: AudioRecorderController? = null,
  private val playerController: AudioPlayerController? = null,
  private val autoSaveDebounceMs: Long = 400L,
) : ViewModel() {

  private val _uiState = MutableStateFlow(JournalNotebookUiState(journalId = journalId))
  val uiState: StateFlow<JournalNotebookUiState> = _uiState.asStateFlow()

  val recorderSnapshot: StateFlow<RecorderSnapshot> =
    recorderController?.snapshot ?: MutableStateFlow(RecorderSnapshot()).asStateFlow()

  val playbackSnapshot: StateFlow<PlaybackSnapshot> =
    playerController?.snapshot ?: MutableStateFlow(PlaybackSnapshot()).asStateFlow()

  private val saveMutex = Mutex()
  private var autoSaveJob: Job? = null
  private var pendingDirtyPageId: Long? = null
  private var cachedJournalEntity: JournalEntity? = null
  private var cachedPageEntities: Map<Long, JournalPageEntity> = emptyMap()
  private var cachedAudioEntities: List<AudioAttachmentEntity> = emptyList()
  private var pendingUnlockedCoverPath: String? = null

  init {
    loadJournal()

    if (audioAttachmentRepository != null) {
      viewModelScope.launch {
        _uiState
          .map { Triple(it.currentPage?.id, it.isProtected, it.isUnlocked) }
          .distinctUntilChanged()
          .flatMapLatest { (pageId, isProtected, isUnlocked) ->
            if (pageId == null || (isProtected && !isUnlocked)) {
              flowOf(emptyList())
            } else {
              audioAttachmentRepository.observeForJournalPage(pageId)
            }
          }
          .collect { entities ->
            cachedAudioEntities = entities
            val state = _uiState.value
            val models =
              audioAttachmentRepository.mapToDisplayModels(
                entities = entities,
                scope = ProtectedScope.JOURNAL,
                targetId = journalId,
                isParentProtected = state.isProtected,
                isParentUnlocked = state.isUnlocked,
              )
            _uiState.update { it.copy(currentPageAudio = models) }
          }
      }
    }

    viewModelScope.launch {
      securityManager.unlockedKeys.collect { unlocked ->
        val current = _uiState.value
        if (current.isProtected && current.isUnlocked) {
          val key = securityManager.recordKey(ProtectedScope.JOURNAL, journalId)
          if (!unlocked.contains(key)) {
            clearDecryptedState()
          }
        }
      }
    }
  }

  private fun loadJournal() {
    viewModelScope.launch {
      val journal = journalRepository.getJournalById(journalId).getOrNull()
      if (journal == null) {
        _uiState.update {
          it.copy(isLoaded = true, errorMessage = "This journal could not be found.")
        }
        return@launch
      }

      preferencesRepository.setLastOpenedJournalId(journalId)
      cachedJournalEntity = journal
      val rawPages = journalRepository.getPagesForJournalOnce(journalId).getOrDefault(emptyList())
      cachedPageEntities = rawPages.associateBy { it.id }

      if (journal.isProtected) {
        val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
        val alreadyUnlocked = securityManager.isItemUnlocked(ProtectedScope.JOURNAL, journalId)
        if (alreadyUnlocked) {
          hydrateUnlockedJournal(journal, rawPages, status)
        } else {
          _uiState.update {
            it.copy(
              journalName = "",
              coverImagePath = null,
              pages = emptyList(),
              isProtected = true,
              isUnlocked = false,
              securityStatus = status,
              isLoaded = true,
              saveStatus = SaveStatus.IDLE,
            )
          }
        }
      } else {
        hydrateUnprotectedJournal(journal, rawPages)
      }
    }
  }

  private fun hydrateUnprotectedJournal(journal: JournalEntity, rawPages: List<JournalPageEntity>) {
    viewModelScope.launch {
      val effectivePages =
        if (rawPages.isEmpty()) {
          val created = journalRepository.appendPage(journalId).getOrNull()
          if (created != null) listOf(created) else emptyList()
        } else {
          rawPages
        }
      cachedPageEntities = effectivePages.associateBy { it.id }
      val displayPages =
        effectivePages.map {
          JournalPageDisplayModel(
            id = it.id,
            pageNumber = it.pageNumber,
            title = it.title,
            content = it.content,
            createdAt = it.createdAt,
            updatedAt = it.updatedAt,
          )
        }
      val restoredIndex =
        journal.lastOpenedPageId
          ?.let { savedPageId -> displayPages.indexOfFirst { it.id == savedPageId } }
          ?.takeIf { it >= 0 } ?: 0

      val resolvedSpineColor =
        if (journal.spineColorArgb != null) {
          journal.spineColorArgb
        } else {
          JournalSpinePalette.defaultColorForJournalSeed(journal.id).also { initial ->
            journalRepository.updateSpineColor(journal.id, initial)
          }
        }
      _uiState.update {
        it.copy(
          journalName = journal.title.ifBlank { "My Journal" },
          journalType = journal.journalType,
          coverImagePath = journal.coverImagePath,
          textColorArgb = journal.textColorArgb,
          spineColorArgb = resolvedSpineColor,
          isFavourite = journal.isFavourite,
          pages = displayPages,
          currentPageIndex = restoredIndex,
          isProtected = false,
          isUnlocked = true,
          securityStatus = ItemSecurityStatus(),
          isLoaded = true,
          saveStatus = SaveStatus.SAVED,
        )
      }
    }
  }

  private suspend fun hydrateUnlockedJournal(
    journal: JournalEntity,
    rawPages: List<JournalPageEntity>,
    status: ItemSecurityStatus,
  ) {
    val metaResult = securityManager.decryptJournalMetadata(journal)
    if (metaResult.isFailure) {
      _uiState.update {
        it.copy(
          isProtected = true,
          isUnlocked = false,
          securityStatus = status,
          isLoaded = true,
          authErrorMessage = "Unable to decrypt journal metadata.",
        )
      }
      return
    }
    val meta = metaResult.getOrThrow()

    val effectivePages =
      if (rawPages.isEmpty()) {
        val enc =
          securityManager.encryptJournalPageFields(journalId, 0L, "", "").getOrNull()
        val created =
          journalRepository
            .appendPage(
              journalId = journalId,
              isProtected = true,
              encryptedTitle = enc?.first,
              encryptedContent = enc?.second,
              encryptionVersion = 1,
            )
            .getOrNull()
        if (created != null) {
          // Re-encrypt using real generated pageId AAD
          val fixedEnc = securityManager.encryptJournalPageFields(journalId, created.id, "", "").getOrNull()
          val fixedPage =
            if (fixedEnc != null) {
              created.copy(encryptedTitle = fixedEnc.first, encryptedContent = fixedEnc.second)
                .also { journalRepository.updatePage(it) }
            } else created
          listOf(fixedPage)
        } else emptyList()
      } else {
        rawPages
      }

    cachedPageEntities = effectivePages.associateBy { it.id }
    val displayPages =
      effectivePages.map { page ->
        val decrypted = securityManager.decryptJournalPage(journalId, page).getOrNull()
        JournalPageDisplayModel(
          id = page.id,
          pageNumber = page.pageNumber,
          title = decrypted?.title ?: "",
          content = decrypted?.content ?: "",
          createdAt = page.createdAt,
          updatedAt = page.updatedAt,
        )
      }

    val restoredIndex =
      journal.lastOpenedPageId
        ?.let { savedPageId -> displayPages.indexOfFirst { it.id == savedPageId } }
        ?.takeIf { it >= 0 } ?: 0

    val resolvedSpineColor =
      if (journal.spineColorArgb != null) {
        journal.spineColorArgb
      } else {
        JournalSpinePalette.defaultColorForJournalSeed(journal.id).also { initial ->
          journalRepository.updateSpineColor(journal.id, initial)
        }
      }

    _uiState.update {
      it.copy(
        journalName = meta.title.ifBlank { "My Journal" },
        journalType = journal.journalType,
        coverImagePath = journal.coverImagePath ?: meta.coverImagePath,
        textColorArgb = journal.textColorArgb,
        spineColorArgb = resolvedSpineColor,
        isFavourite = journal.isFavourite,
        pages = displayPages,
        currentPageIndex = restoredIndex,
        isProtected = true,
        isUnlocked = true,
        securityStatus = status,
        isLoaded = true,
        authErrorMessage = null,
        biometricInvalidatedNotice = null,
        saveStatus = SaveStatus.SAVED,
      )
    }
  }

  private fun clearDecryptedState() {
    autoSaveJob?.cancel()
    pendingDirtyPageId = null
    playerController?.stop()
    recorderController?.cancelRecording()
    cachedAudioEntities = emptyList()
    _uiState.update {
      it.copy(
        journalName = "",
        coverImagePath = null,
        pages = emptyList(),
        currentPageAudio = emptyList(),
        isUnlocked = false,
        saveStatus = SaveStatus.IDLE,
      )
    }
  }

  fun onPageTitleChange(newTitle: String) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    val idx = state.currentPageIndex
    val current = state.pages.getOrNull(idx) ?: return
    val updatedPages =
      state.pages.toMutableList().apply {
        this[idx] = current.copy(title = newTitle, updatedAt = System.currentTimeMillis())
      }
    _uiState.update { it.copy(pages = updatedPages, saveStatus = SaveStatus.SAVING) }
    scheduleAutoSave(current.id)
  }

  fun onPageContentChange(newContent: String) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    val idx = state.currentPageIndex
    val current = state.pages.getOrNull(idx) ?: return
    val updatedPages =
      state.pages.toMutableList().apply {
        this[idx] = current.copy(content = newContent, updatedAt = System.currentTimeMillis())
      }
    _uiState.update { it.copy(pages = updatedPages, saveStatus = SaveStatus.SAVING) }
    scheduleAutoSave(current.id)
  }

  fun selectPage(index: Int) {
    val state = _uiState.value
    if (index !in state.pages.indices || index == state.currentPageIndex) return
    viewModelScope.launch {
      flushSave()
      val targetPage = _uiState.value.pages.getOrNull(index) ?: return@launch
      _uiState.update { it.copy(currentPageIndex = index) }
      journalRepository.updateLastOpenedPage(journalId, targetPage.id)
    }
  }

  fun previousPage() {
    val idx = _uiState.value.currentPageIndex
    if (idx > 0) {
      selectPage(idx - 1)
    }
  }

  fun nextPage() {
    val state = _uiState.value
    if (state.currentPageIndex < state.pages.lastIndex) {
      selectPage(state.currentPageIndex + 1)
    }
  }

  fun createNewPage() {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      flushSave()
      val createdResult =
        journalRepository.appendPage(
          journalId = journalId,
          title = "",
          content = "",
          isProtected = _uiState.value.isProtected,
        )
      createdResult
        .onSuccess { rawPage ->
          val finalPage =
            if (_uiState.value.isProtected) {
              val enc =
                securityManager
                  .encryptJournalPageFields(journalId, rawPage.id, "", "")
                  .getOrNull()
              if (enc != null) {
                rawPage
                  .copy(
                    isProtected = true,
                    encryptedTitle = enc.first,
                    encryptedContent = enc.second,
                    encryptionVersion = 1,
                  )
                  .also { journalRepository.updatePage(it) }
              } else {
                rawPage
              }
            } else {
              rawPage
            }
          cachedPageEntities = cachedPageEntities + (finalPage.id to finalPage)
          val newModel =
            JournalPageDisplayModel(
              id = finalPage.id,
              pageNumber = finalPage.pageNumber,
              title = "",
              content = "",
              createdAt = finalPage.createdAt,
              updatedAt = finalPage.updatedAt,
            )
          val updatedPages = _uiState.value.pages + newModel
          _uiState.update {
            it.copy(
              pages = updatedPages,
              currentPageIndex = updatedPages.lastIndex,
              saveStatus = SaveStatus.SAVED,
            )
          }
          journalRepository.updateLastOpenedPage(journalId, finalPage.id)
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Could not create a new page.") }
        }
    }
  }

  fun renameJournal(newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      val existing = journalRepository.getJournalById(journalId).getOrNull() ?: return@launch
      val updatedEntity =
        if (existing.isProtected) {
          val currentCoverPath = state.coverImagePath ?: existing.coverImagePath
          val encMeta =
            securityManager
              .encryptJournalMetadata(journalId, clean, currentCoverPath)
              .getOrNull() ?: return@launch
          existing.copy(
            title = "",
            coverImagePath = currentCoverPath,
            encryptedMetadata = encMeta,
          )
        } else {
          existing.copy(title = clean)
        }
      journalRepository
        .updateJournal(updatedEntity)
        .onSuccess {
          cachedJournalEntity = updatedEntity
          _uiState.update { it.copy(journalName = clean) }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Could not rename journal.") }
        }
    }
  }

  fun importCoverImage(context: Context, uri: Uri) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      LocalImageStorageHelper.saveJournalCoverFromUri(appContext, journalId, uri)
        .onSuccess { newPath ->
          val current = _uiState.value
          if (current.isProtected && !current.isUnlocked) {
            pendingUnlockedCoverPath?.let { stale ->
              if (stale != newPath) LocalImageStorageHelper.deleteJournalCoverFile(stale)
            }
            pendingUnlockedCoverPath = newPath
            _uiState.update {
              it.copy(errorMessage = "Journal locked while selecting image. Unlock to apply cover.")
            }
          } else {
            applyCoverImagePath(newPath, cleanupNewOnFailure = true)
          }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update cover picture.") }
        }
    }
  }

  fun updateCoverImage(localPath: String?) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      applyCoverImagePath(localPath, cleanupNewOnFailure = false)
    }
  }

  private suspend fun applyCoverImagePath(localPath: String?, cleanupNewOnFailure: Boolean) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) {
      if (cleanupNewOnFailure && localPath != null) {
        LocalImageStorageHelper.deleteJournalCoverFile(localPath)
      }
      return
    }
    val oldPath = state.coverImagePath
    val existing = journalRepository.getJournalById(journalId).getOrNull()
    if (existing == null) {
      if (cleanupNewOnFailure && localPath != null) {
        LocalImageStorageHelper.deleteJournalCoverFile(localPath)
      }
      _uiState.update { it.copy(errorMessage = "Unable to update cover picture.") }
      return
    }
    val updateResult =
      if (existing.isProtected) {
        val encMeta =
          securityManager
            .encryptJournalMetadata(journalId, state.journalName, localPath)
            .getOrNull()
        if (encMeta == null) {
          if (cleanupNewOnFailure && localPath != null) {
            LocalImageStorageHelper.deleteJournalCoverFile(localPath)
          }
          _uiState.update { it.copy(errorMessage = "Unable to update cover picture.") }
          return
        }
        val updatedEntity = existing.copy(title = "", coverImagePath = localPath, encryptedMetadata = encMeta)
        journalRepository.updateJournal(updatedEntity).also { res ->
          if (res.isSuccess) cachedJournalEntity = updatedEntity
        }
      } else {
        journalRepository.updateCoverImagePath(journalId, localPath).also { res ->
          if (res.isSuccess) cachedJournalEntity = existing.copy(coverImagePath = localPath)
        }
      }

    updateResult
      .onSuccess {
        _uiState.update { it.copy(coverImagePath = localPath, errorMessage = null) }
        if (
          !oldPath.isNullOrBlank() &&
            oldPath != localPath &&
            !journalRepository.isCoverPathReferencedElsewhere(oldPath, journalId)
        ) {
          LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
        }
      }
      .onFailure {
        if (cleanupNewOnFailure && localPath != null) {
          LocalImageStorageHelper.deleteJournalCoverFile(localPath)
        }
        _uiState.update { it.copy(errorMessage = "Unable to update cover picture.") }
      }
  }

  fun setSpineColor(colorArgb: Int) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      journalRepository
        .updateSpineColor(journalId, colorArgb)
        .onSuccess {
          cachedJournalEntity = cachedJournalEntity?.copy(spineColorArgb = colorArgb)
          _uiState.update { it.copy(spineColorArgb = colorArgb, errorMessage = null) }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update spine colour.") }
        }
    }
  }

  fun randomizeSpineColor() {
    val currentColor = _uiState.value.spineColorArgb
    val nextColor = JournalSpinePalette.pickRandomColor(excludingColorArgb = currentColor)
    setSpineColor(nextColor)
  }

  fun updateTextColor(colorArgb: Int?) {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    viewModelScope.launch {
      journalRepository
        .updateTextColor(journalId, colorArgb)
        .onSuccess {
          cachedJournalEntity = cachedJournalEntity?.copy(textColorArgb = colorArgb)
          _uiState.update { it.copy(textColorArgb = colorArgb, errorMessage = null) }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Unable to update text colour.") }
        }
    }
  }

  fun toggleFavourite() {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
    val nextValue = !state.isFavourite
    viewModelScope.launch {
      journalRepository
        .toggleFavourite(journalId, nextValue)
        .onSuccess {
          cachedJournalEntity = cachedJournalEntity?.copy(isFavourite = nextValue)
          _uiState.update { it.copy(isFavourite = nextValue, errorMessage = null) }
        }
        .onFailure {
          _uiState.update { it.copy(errorMessage = "Could not update favourite status.") }
        }
    }
  }

  suspend fun prepareBiometricEnrollmentCipher(): BiometricCipherInitResult =
    securityManager.prepareBiometricEnrollmentCipher(ProtectedScope.JOURNAL, journalId)

  suspend fun prepareBiometricUnlockCipher(): BiometricCipherInitResult {
    val res = securityManager.prepareBiometricUnlockCipher(ProtectedScope.JOURNAL, journalId)
    if (res.permanentlyInvalidated) {
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
      _uiState.update {
        it.copy(
          securityStatus = status,
          biometricInvalidatedNotice =
            "Device fingerprint enrollment changed. Please unlock with your primary credential.",
        )
      }
    }
    return res
  }

  fun protectJournal(
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    protectJournalWithRecovery(
      method = method,
      rawCredential = rawCredential,
      biometricCipher = biometricCipher,
      hardwareBackedBiometric = hardwareBackedBiometric,
      recoveryCode = null,
      onCompleted = onCompleted,
    )
  }

  fun protectJournalWithRecovery(
    method: PrimaryAuthMethod,
    rawCredential: String,
    biometricCipher: Cipher? = null,
    hardwareBackedBiometric: Boolean = false,
    recoveryCode: String? = null,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    viewModelScope.launch {
      flushSave()
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val result =
        securityManager.protectJournal(
          journalId = journalId,
          method = method,
          rawCredential = rawCredential,
          biometricEnrolledCipher = biometricCipher,
          hardwareBackedBiometric = hardwareBackedBiometric,
          recoveryCode = recoveryCode,
        )
      if (result.isSuccess) {
        val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
        cachedJournalEntity = journalRepository.getJournalById(journalId).getOrNull()
        cachedPageEntities =
          journalRepository.getPagesForJournalOnce(journalId).getOrDefault(emptyList()).associateBy {
            it.id
          }
        _uiState.update {
          it.copy(
            isProtected = true,
            isUnlocked = true,
            securityStatus = status,
            isAuthBusy = false,
            authErrorMessage = null,
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            authErrorMessage = result.exceptionOrNull()?.message ?: "Could not protect journal.",
          )
        }
      }
      onCompleted(result)
    }
  }

  fun unlockWithCredential(rawCredential: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val outcome = securityManager.unlockWithCredential(ProtectedScope.JOURNAL, journalId, rawCredential)
      handleUnlockOutcome(outcome)
    }
  }

  fun unlockWithBiometricCipher(cipher: Cipher) {
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val outcome =
        securityManager.unlockWithBiometricCipher(ProtectedScope.JOURNAL, journalId, cipher)
      handleUnlockOutcome(outcome)
    }
  }

  private suspend fun handleUnlockOutcome(outcome: UnlockOutcome) {
    val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
    when (outcome) {
      is UnlockOutcome.Success -> {
        val journal = journalRepository.getJournalById(journalId).getOrNull() ?: cachedJournalEntity
        val pages = journalRepository.getPagesForJournalOnce(journalId).getOrDefault(emptyList())
        if (journal != null) {
          hydrateUnlockedJournal(journal, pages, status)
          _uiState.update { it.copy(isAuthBusy = false) }
          val stagedCover = pendingUnlockedCoverPath
          if (stagedCover != null) {
            pendingUnlockedCoverPath = null
            applyCoverImagePath(stagedCover, cleanupNewOnFailure = true)
          }
        } else {
          _uiState.update {
            it.copy(isAuthBusy = false, authErrorMessage = "Journal not found.")
          }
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

  fun lockJournalNow() {
    viewModelScope.launch {
      flushSave()
      securityManager.lockItem(ProtectedScope.JOURNAL, journalId)
      clearDecryptedState()
    }
  }

  fun enableBiometricAfterUnlock(cipher: Cipher, hardwareBacked: Boolean) {
    viewModelScope.launch {
      securityManager
        .enableBiometricAfterUnlock(ProtectedScope.JOURNAL, journalId, cipher, hardwareBacked)
        .onSuccess {
          val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
          _uiState.update { it.copy(securityStatus = status) }
        }
        .onFailure { e ->
          _uiState.update { it.copy(errorMessage = e.message ?: "Unable to enable fingerprint.") }
        }
    }
  }

  fun disableBiometric() {
    viewModelScope.launch {
      securityManager.disableBiometric(ProtectedScope.JOURNAL, journalId)
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
      _uiState.update { it.copy(securityStatus = status) }
    }
  }

  suspend fun prepareDeviceCredentialEnrollmentKey(): Boolean =
    securityManager.prepareDeviceCredentialEnrollmentKey(ProtectedScope.JOURNAL, journalId)

  fun enrollDeviceCredentialAfterUnlock(onCompleted: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch {
      val result = securityManager.enrollDeviceCredentialAfterUnlock(ProtectedScope.JOURNAL, journalId)
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
      _uiState.update { it.copy(securityStatus = status) }
      onCompleted(result)
    }
  }

  fun disableDeviceCredential() {
    viewModelScope.launch {
      securityManager.disableDeviceCredential(ProtectedScope.JOURNAL, journalId)
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
      _uiState.update { it.copy(securityStatus = status) }
    }
  }

  fun enableOrRegenerateRecoveryCodeAfterUnlock(
    rawCode: String,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    viewModelScope.launch {
      val res =
        securityManager.enableOrRegenerateRecoveryCodeAfterUnlock(
          ProtectedScope.JOURNAL,
          journalId,
          rawCode,
        )
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
      _uiState.update { it.copy(securityStatus = status) }
      onCompleted(res)
    }
  }

  suspend fun verifyRecoveryCode(rawCode: String): UnlockOutcome {
    val outcome = securityManager.unlockWithRecoveryCode(ProtectedScope.JOURNAL, journalId, rawCode)
    handleUnlockOutcome(outcome)
    return outcome
  }

  suspend fun verifyDeviceCredentialForRecovery(): UnlockOutcome {
    val outcome = securityManager.unlockWithDeviceCredential(ProtectedScope.JOURNAL, journalId)
    handleUnlockOutcome(outcome)
    return outcome
  }

  suspend fun verifyBiometricForRecovery(cipher: Cipher): UnlockOutcome {
    val outcome =
      securityManager.unlockWithBiometricCipher(ProtectedScope.JOURNAL, journalId, cipher)
    handleUnlockOutcome(outcome)
    return outcome
  }

  suspend fun resetPrimaryCredentialAfterRecovery(
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<String?> {
    val result =
      securityManager.resetPrimaryCredentialWithRotation(
        ProtectedScope.JOURNAL,
        journalId,
        newMethod,
        newRawCredential,
      )
    val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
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
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val result =
        securityManager.changeAuthMethod(
          ProtectedScope.JOURNAL,
          journalId,
          currentCredential,
          newMethod,
          newCredential,
        )
      val status = securityManager.getStatus(ProtectedScope.JOURNAL, journalId)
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
    viewModelScope.launch {
      flushSave()
      val result = securityManager.removeJournalProtection(journalId)
      result
        .onSuccess {
          cachedJournalEntity = journalRepository.getJournalById(journalId).getOrNull()
          cachedPageEntities =
            journalRepository.getPagesForJournalOnce(journalId).getOrDefault(emptyList())
              .associateBy { it.id }
          _uiState.update {
            it.copy(
              coverImagePath = cachedJournalEntity?.coverImagePath ?: it.coverImagePath,
              isProtected = false,
              isUnlocked = true,
              securityStatus = ItemSecurityStatus(),
            )
          }
        }
        .onFailure { e ->
          _uiState.update {
            it.copy(errorMessage = e.message ?: "Could not remove protection.")
          }
        }
      onCompleted(result)
    }
  }

  private fun scheduleAutoSave(pageId: Long) {
    pendingDirtyPageId = pageId
    autoSaveJob?.cancel()
    autoSaveJob =
      viewModelScope.launch {
        delay(autoSaveDebounceMs)
        persistPage(pageId)
      }
  }

  suspend fun flushSave() {
    autoSaveJob?.cancel()
    val dirtyId = pendingDirtyPageId
    if (dirtyId != null) {
      persistPage(dirtyId)
    }
  }

  fun flushSaveAsync() {
    autoSaveJob?.cancel()
    val dirtyId = pendingDirtyPageId
    if (dirtyId != null) {
      CoroutineScope(Dispatchers.IO + NonCancellable).launch { persistPage(dirtyId) }
    }
  }

  private suspend fun persistPage(pageId: Long) {
    saveMutex.withLock {
      val state = _uiState.value
      if (!state.isLoaded || (state.isProtected && !state.isUnlocked)) return
      val page = state.pages.firstOrNull { it.id == pageId } ?: return
      val existingEntity = cachedPageEntities[pageId]
      val now = System.currentTimeMillis()

      val updatedEntity =
        if (state.isProtected) {
          val enc =
            securityManager
              .encryptJournalPageFields(journalId, pageId, page.title, page.content)
              .getOrNull()
          if (enc == null) {
            _uiState.update {
              it.copy(saveStatus = SaveStatus.ERROR, errorMessage = "Unable to encrypt page.")
            }
            return
          }
          JournalPageEntity(
            id = page.id,
            journalId = journalId,
            pageNumber = page.pageNumber,
            title = "",
            content = "",
            isProtected = true,
            encryptedTitle = enc.first,
            encryptedContent = enc.second,
            encryptionVersion = 1,
            createdAt = existingEntity?.createdAt ?: page.createdAt,
            updatedAt = now,
          )
        } else {
          JournalPageEntity(
            id = page.id,
            journalId = journalId,
            pageNumber = page.pageNumber,
            title = page.title,
            content = page.content,
            isProtected = false,
            createdAt = existingEntity?.createdAt ?: page.createdAt,
            updatedAt = now,
          )
        }

      journalRepository
        .updatePage(updatedEntity)
        .onSuccess {
          pendingDirtyPageId = null
          cachedPageEntities = cachedPageEntities + (pageId to updatedEntity)
          _uiState.update { it.copy(saveStatus = SaveStatus.SAVED, errorMessage = null) }
        }
        .onFailure {
          _uiState.update {
            it.copy(saveStatus = SaveStatus.ERROR, errorMessage = "Could not save page.")
          }
        }
    }
  }

  fun startAudioRecording() {
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) return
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

  fun stopAndSaveAudioRecording(
    target: JournalAudioRecordTarget,
    onCompleted: (Result<Unit>) -> Unit = {},
  ) {
    val controller = recorderController ?: return
    val repo = audioAttachmentRepository ?: return
    val state = _uiState.value
    if (state.isProtected && !state.isUnlocked) {
      controller.cancelRecording()
      onCompleted(Result.failure(SecurityException("Unlock journal before saving audio.")))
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
      val outcome =
        when (target) {
          JournalAudioRecordTarget.CURRENT_PAGE -> {
            val page = _uiState.value.currentPage
            if (page == null) {
              AudioStorageHelper.secureDeleteFile(recorded.tempFile)
              Result.failure(IllegalStateException("No active page found."))
            } else {
              repo
                .saveRecordedAudioForJournalPage(
                  journalId = journalId,
                  pageId = page.id,
                  tempFile = recorded.tempFile,
                  durationMs = recorded.durationMs,
                  isProtected = _uiState.value.isProtected,
                )
                .map {}
            }
          }
          JournalAudioRecordTarget.NEW_PAGE -> {
            flushSave()
            val isProt = _uiState.value.isProtected
            val createdPageResult =
              journalRepository.appendPage(
                journalId = journalId,
                title = "",
                content = "",
                isProtected = isProt,
              )
            createdPageResult.fold(
              onSuccess = { rawPage ->
                val finalPage =
                  if (isProt) {
                    val enc =
                      securityManager
                        .encryptJournalPageFields(journalId, rawPage.id, "", "")
                        .getOrNull()
                    if (enc != null) {
                      rawPage
                        .copy(
                          isProtected = true,
                          encryptedTitle = enc.first,
                          encryptedContent = enc.second,
                          encryptionVersion = 1,
                        )
                        .also { journalRepository.updatePage(it) }
                    } else rawPage
                  } else rawPage

                val saveRes =
                  repo.saveRecordedAudioForJournalPage(
                    journalId = journalId,
                    pageId = finalPage.id,
                    tempFile = recorded.tempFile,
                    durationMs = recorded.durationMs,
                    isProtected = isProt,
                  )
                if (saveRes.isFailure) {
                  // Roll back the new page if audio attachment persistence failed so no stray blank page remains
                  journalRepository.deletePage(finalPage.id)
                  AudioStorageHelper.secureDeleteFile(recorded.tempFile)
                  saveRes.map {}
                } else {
                  cachedPageEntities = cachedPageEntities + (finalPage.id to finalPage)
                  val newModel =
                    JournalPageDisplayModel(
                      id = finalPage.id,
                      pageNumber = finalPage.pageNumber,
                      title = "",
                      content = "",
                      createdAt = finalPage.createdAt,
                      updatedAt = finalPage.updatedAt,
                    )
                  val updatedPages = _uiState.value.pages + newModel
                  _uiState.update {
                    it.copy(
                      pages = updatedPages,
                      currentPageIndex = updatedPages.lastIndex,
                      saveStatus = SaveStatus.SAVED,
                    )
                  }
                  journalRepository.updateLastOpenedPage(journalId, finalPage.id)
                  Result.success(Unit)
                }
              },
              onFailure = { err ->
                AudioStorageHelper.secureDeleteFile(recorded.tempFile)
                Result.failure(err)
              },
            )
          }
        }

      outcome
        .onSuccess {
          controller.markSaved()
          controller.resetToIdle()
        }
        .onFailure { err ->
          controller.resetToIdle()
          _uiState.update {
            it.copy(errorMessage = err.message ?: "Could not save audio recording.")
          }
        }
      onCompleted(outcome)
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
    pendingUnlockedCoverPath?.let { LocalImageStorageHelper.deleteJournalCoverFile(it) }
    pendingUnlockedCoverPath = null
    val dirtyId = pendingDirtyPageId
    val state = _uiState.value
    if (dirtyId != null && state.isLoaded && (!state.isProtected || state.isUnlocked)) {
      CoroutineScope(Dispatchers.IO + NonCancellable).launch { persistPage(dirtyId) }
    }
    autoSaveJob?.cancel()
    recorderController?.release()
    playerController?.release()
    super.onCleared()
  }

  companion object {
    fun provideFactory(
      journalId: Long,
      journalRepository: JournalRepository,
      preferencesRepository: PreferencesRepository,
      securityManager: ProtectedContentSecurityManager,
      audioAttachmentRepository: AudioAttachmentRepository? = null,
      recorderControllerFactory: (() -> AudioRecorderController)? = null,
      playerControllerFactory: (() -> AudioPlayerController)? = null,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        JournalNotebookViewModel(
          journalId = journalId,
          journalRepository = journalRepository,
          preferencesRepository = preferencesRepository,
          securityManager = securityManager,
          audioAttachmentRepository = audioAttachmentRepository,
          recorderController = recorderControllerFactory?.invoke(),
          playerController = playerControllerFactory?.invoke(),
        )
      }
    }
  }
}
