package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.BuiltInAffirmationsCatalog
import com.example.data.local.InspireMeShuffleBag
import com.example.data.local.InspireMeShuffleState
import com.example.data.local.InspirationCategory
import com.example.data.local.NoteEntity
import com.example.data.local.OfflineAffirmationPrompts
import com.example.data.repository.NoteFilter
import com.example.data.repository.NoteRepository
import com.example.data.repository.PendingDeleteKind
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.PendingUndoEvent
import com.example.data.repository.PreferencesRepository
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import com.example.data.preferences.AffirmationScheduleConfig
import com.example.widget.AffirmationScheduleEngine

data class AffirmationsUiState(
  val affirmations: List<NoteEntity> = emptyList(),
  val selectedAffirmationId: Long? = null,
  val selectedAffirmation: NoteEntity? = null,
  val scheduleConfig: AffirmationScheduleConfig = AffirmationScheduleConfig(),
  val scheduleSubtitle: String = "Your daily reminder · 06:00",
  val selectedInspirationCategory: InspirationCategory = InspirationCategory.AFFIRMATIONS,
  val randomSuggestion: String? = null,
  val randomSuggestionCategory: InspirationCategory = InspirationCategory.AFFIRMATIONS,
  val randomSuggestionId: String? = null,
  val randomSuggestionCategoryTitle: String? = null,
  val activeUndoEvent: PendingUndoEvent? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

private data class SuggestionState(
  val selectedCategory: InspirationCategory = InspirationCategory.AFFIRMATIONS,
  val text: String? = null,
  val suggestionCategory: InspirationCategory = InspirationCategory.AFFIRMATIONS,
  val affirmationId: String? = null,
  val topicCategoryTitle: String? = null,
)

class AffirmationsViewModel(
  private val noteRepository: NoteRepository,
  private val preferencesRepository: PreferencesRepository,
  private val onWidgetDataChanged: suspend () -> Unit = {},
  private val pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
  private val inspireMeRandom: Random = Random.Default,
) : ViewModel() {

  private val suggestionState = MutableStateFlow(SuggestionState())
  private val lastShownByCategory = mutableMapOf<InspirationCategory, String>()
  private val inspireMeDrawMutex = Mutex()
  private val shuffleStateLock = Any()
  @Volatile private var cachedShuffleState: InspireMeShuffleState? = null
  @Volatile private var latestShuffleStateToPersist: InspireMeShuffleState? = null
  private val statusMessage = MutableStateFlow<String?>(null)
  private val errorMessage = MutableStateFlow<String?>(null)

  init {
    viewModelScope.launch {
      inspireMeDrawMutex.withLock {
        val hasCached = synchronized(shuffleStateLock) { cachedShuffleState != null }
        if (!hasCached) {
          val persisted = preferencesRepository.inspireMeShuffleState.first()
          synchronized(shuffleStateLock) {
            if (cachedShuffleState == null) {
              cachedShuffleState = persisted
            }
          }
        }
      }
    }
  }

  val uiState: StateFlow<AffirmationsUiState> =
    combine(
        combine(
          noteRepository.observeNotes(NoteFilter.AFFIRMATIONS, ""),
          preferencesRepository.affirmationScheduleConfig,
          pendingDeletionManager.pendingDeletedNoteIds,
        ) { affirmations, scheduleCfg, pendingDeletedIds ->
          Triple(affirmations, scheduleCfg, pendingDeletedIds)
        },
        suggestionState,
        pendingDeletionManager.activeUndoEvent,
        statusMessage,
        errorMessage,
      ) { (affirmations, scheduleCfg, pendingDeletedIds), suggestion, undoEvent, status, error ->
        val visibleAffirmations = affirmations.filterNot { it.id in pendingDeletedIds }
        val eval = AffirmationScheduleEngine.evaluate(visibleAffirmations, scheduleCfg)
        AffirmationsUiState(
          affirmations = visibleAffirmations,
          selectedAffirmationId = eval.activeAffirmation?.id,
          selectedAffirmation = eval.activeAffirmation,
          scheduleConfig = scheduleCfg,
          scheduleSubtitle = eval.subtitle,
          selectedInspirationCategory = suggestion.selectedCategory,
          randomSuggestion = suggestion.text,
          randomSuggestionCategory = suggestion.suggestionCategory,
          randomSuggestionId = suggestion.affirmationId,
          randomSuggestionCategoryTitle = suggestion.topicCategoryTitle,
          activeUndoEvent = undoEvent?.takeIf { it.kind == PendingDeleteKind.NOTE },
          statusMessage = status,
          errorMessage = error,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AffirmationsUiState(),
      )

  fun selectDailyAffirmation(note: NoteEntity) {
    viewModelScope.launch {
      if (!note.isDailyAffirmation) {
        noteRepository.toggleDailyAffirmation(note.id, true)
      }
      val currentCfg = preferencesRepository.affirmationScheduleConfig.first()
      val updatedCfg =
        currentCfg.copy(
          dailyAffirmationId = note.id,
          activeAffirmationId = note.id,
        )
      preferencesRepository.setAffirmationScheduleConfig(updatedCfg)
      preferencesRepository.setSelectedAffirmationId(note.id)
      onWidgetDataChanged()
    }
  }

  fun updateScheduleConfig(config: AffirmationScheduleConfig) {
    viewModelScope.launch {
      val affirmations = noteRepository.getActiveAffirmationsOnce()
      val eval = AffirmationScheduleEngine.evaluate(affirmations, config)
      preferencesRepository.setAffirmationScheduleConfig(eval.updatedConfig)
      preferencesRepository.setSelectedAffirmationId(eval.activeAffirmation?.id)
      onWidgetDataChanged()
    }
  }

  fun shuffleNow() {
    viewModelScope.launch {
      val affirmations = noteRepository.getActiveAffirmationsOnce()
      val currentCfg = preferencesRepository.affirmationScheduleConfig.first()
      val shuffled = AffirmationScheduleEngine.shuffleNow(affirmations, currentCfg) ?: return@launch
      preferencesRepository.setAffirmationScheduleConfig(shuffled.updatedConfig)
      preferencesRepository.setSelectedAffirmationId(shuffled.activeAffirmation?.id)
      onWidgetDataChanged()
    }
  }

  fun toggleAffirmationEnabled(note: NoteEntity) {
    viewModelScope.launch {
      noteRepository.updateAffirmationEnabled(note.id, !note.affirmationEnabled)
      onWidgetDataChanged()
    }
  }

  fun updateAffirmationCover(noteId: Long, assetUri: String?) {
    viewModelScope.launch {
      noteRepository.updateWallpaperPath(noteId, assetUri)
      onWidgetDataChanged()
    }
  }

  fun updateAffirmationAppearance(
    noteId: Long,
    fontFamily: String?,
    alignment: String?,
    textColorArgb: Int?,
  ) {
    viewModelScope.launch {
      noteRepository.updateAffirmationAppearance(noteId, fontFamily, alignment, textColorArgb)
      onWidgetDataChanged()
    }
  }

  fun toggleFavourite(note: NoteEntity) {
    viewModelScope.launch {
      noteRepository
        .toggleFavourite(note.id, !note.isFavourite)
        .onSuccess { onWidgetDataChanged() }
        .onFailure { errorMessage.value = "Could not update favourite status." }
    }
  }

  fun deleteAffirmation(note: NoteEntity) {
    pendingDeletionManager.scheduleNoteDeletion(
      noteId = note.id,
      onCommitDelete = {
        val currentSelectedId = preferencesRepository.selectedAffirmationId.first()
        noteRepository
          .moveNoteToTrash(note.id)
          .onSuccess {
            if (currentSelectedId == note.id) {
              preferencesRepository.setSelectedAffirmationId(null)
            }
            onWidgetDataChanged()
          }
          .onFailure { errorMessage.value = "Could not move affirmation to Trash." }
      },
    )
  }

  fun undoPendingDelete(token: Long? = null) {
    pendingDeletionManager.undo(token ?: uiState.value.activeUndoEvent?.token)
  }

  fun generateRandomAffirmation() {
    generateRandomForCategory(suggestionState.value.selectedCategory)
  }

  fun selectInspirationCategory(category: InspirationCategory) {
    generateRandomForCategory(category)
  }

  fun generateRandomForCategory(category: InspirationCategory) {
    if (category != InspirationCategory.AFFIRMATIONS) {
      val lastShown = lastShownByCategory[category]
      val nextPrompt =
        OfflineAffirmationPrompts.randomPrompt(
          category = category,
          excluding = lastShown,
          random = inspireMeRandom,
        )
      lastShownByCategory[category] = nextPrompt
      suggestionState.value =
        SuggestionState(
          selectedCategory = category,
          text = nextPrompt,
          suggestionCategory = category,
          affirmationId = null,
          topicCategoryTitle = null,
        )
      return
    }

    val fastDraw =
      synchronized(shuffleStateLock) {
        val current = cachedShuffleState
        if (current != null) {
          val draw =
            InspireMeShuffleBag.drawNext(
              catalog = BuiltInAffirmationsCatalog.entries,
              state = current,
              random = inspireMeRandom,
            )
          if (draw != null) {
            cachedShuffleState = draw.nextState
            latestShuffleStateToPersist = draw.nextState
          }
          draw
        } else {
          null
        }
      }

    if (fastDraw != null) {
      lastShownByCategory[category] = fastDraw.affirmation.text
      suggestionState.value =
        SuggestionState(
          selectedCategory = category,
          text = fastDraw.affirmation.text,
          suggestionCategory = category,
          affirmationId = fastDraw.affirmation.id,
          topicCategoryTitle = fastDraw.affirmation.categoryTitle,
        )
      viewModelScope.launch {
        inspireMeDrawMutex.withLock {
          val toPersist = synchronized(shuffleStateLock) { latestShuffleStateToPersist }
          if (toPersist != null) {
            preferencesRepository.setInspireMeShuffleState(toPersist)
          }
        }
      }
      return
    }

    viewModelScope.launch {
      inspireMeDrawMutex.withLock {
        val loadedState =
          synchronized(shuffleStateLock) { cachedShuffleState }
            ?: preferencesRepository.inspireMeShuffleState.first()
        val draw =
          InspireMeShuffleBag.drawNext(
            catalog = BuiltInAffirmationsCatalog.entries,
            state = loadedState,
            random = inspireMeRandom,
          )
        if (draw != null) {
          synchronized(shuffleStateLock) {
            cachedShuffleState = draw.nextState
            latestShuffleStateToPersist = draw.nextState
          }
          preferencesRepository.setInspireMeShuffleState(draw.nextState)
          lastShownByCategory[category] = draw.affirmation.text
          suggestionState.value =
            SuggestionState(
              selectedCategory = category,
              text = draw.affirmation.text,
              suggestionCategory = category,
              affirmationId = draw.affirmation.id,
              topicCategoryTitle = draw.affirmation.categoryTitle,
            )
        }
      }
    }
  }

  fun saveRandomSuggestion(setAsDaily: Boolean) {
    val current = suggestionState.value
    val text = current.text?.trim()?.takeIf { it.isNotEmpty() } ?: return
    val saveAsAffirmation =
      current.suggestionCategory == InspirationCategory.AFFIRMATIONS || setAsDaily
    viewModelScope.launch {
      noteRepository
        .createNote(
          title =
            if (!saveAsAffirmation) "Motivational Note" else "",
          content = text,
          isFavourite = false,
          isDailyAffirmation = saveAsAffirmation,
        )
        .onSuccess { newId ->
          if (setAsDaily) {
            preferencesRepository.setSelectedAffirmationId(newId)
          }
          suggestionState.value = current.copy(text = null)
          statusMessage.value =
            if (setAsDaily) "Saved as daily affirmation"
            else if (saveAsAffirmation) "Affirmation saved"
            else "Motivational note saved to Notes"
          onWidgetDataChanged()
        }
        .onFailure { errorMessage.value = "Could not save inspiration." }
    }
  }

  fun dismissRandomSuggestion() {
    suggestionState.value = suggestionState.value.copy(text = null)
  }

  fun clearStatusMessage() {
    statusMessage.value = null
  }

  fun clearError() {
    errorMessage.value = null
  }

  companion object {
    fun provideFactory(
      noteRepository: NoteRepository,
      preferencesRepository: PreferencesRepository,
      onWidgetDataChanged: suspend () -> Unit,
      pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        AffirmationsViewModel(
          noteRepository = noteRepository,
          preferencesRepository = preferencesRepository,
          onWidgetDataChanged = onWidgetDataChanged,
          pendingDeletionManager = pendingDeletionManager,
        )
      }
    }
  }
}
