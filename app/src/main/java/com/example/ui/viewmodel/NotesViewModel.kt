package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.JournalEntity
import com.example.data.local.JournalSpinePalette
import com.example.data.local.JournalSummaryRow
import com.example.data.local.NoteEntity
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.repository.JournalRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.NoteRepository
import com.example.data.repository.PendingDeletionManager
import com.example.data.repository.PendingUndoEvent
import com.example.data.repository.PreferencesRepository
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.util.HomeDateFormatter
import com.example.ui.util.LocalImageStorageHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeContentItem {
  val stableKey: String
  val itemId: Long
  val displayTitle: String
  val sortTitleKey: String
  val activityTimestamp: Long
  val createdAt: Long
  val updatedAt: Long
  val isFavourite: Boolean
  val isProtected: Boolean
  val isLockedPreview: Boolean

  data class NoteItem(
    val note: NoteEntity,
    override val isLockedPreview: Boolean,
    val isUnlockedInSession: Boolean,
    override val activityTimestamp: Long,
  ) : HomeContentItem {
    override val stableKey: String = "note_${note.id}"
    override val itemId: Long = note.id
    override val displayTitle: String =
      when {
        isLockedPreview -> "Protected Note"
        note.title.isNotBlank() -> note.title
        else -> "Untitled note"
      }
    override val sortTitleKey: String =
      when {
        isLockedPreview -> "Protected Note"
        note.title.isNotBlank() -> note.title
        note.content.isNotBlank() -> note.content.trim().lineSequence().firstOrNull().orEmpty()
        else -> "Untitled note"
      }
    override val createdAt: Long = note.createdAt
    override val updatedAt: Long = note.updatedAt
    override val isFavourite: Boolean = note.isFavourite
    override val isProtected: Boolean = note.isProtected
  }

  data class JournalItem(
    val journal: JournalEntity,
    override val displayTitle: String,
    val pageCount: Int,
    val audioCount: Int,
    val spineColorArgb: Int,
    override val isLockedPreview: Boolean,
    val isUnlockedInSession: Boolean,
    override val activityTimestamp: Long,
  ) : HomeContentItem {
    override val stableKey: String = "journal_${journal.id}"
    override val itemId: Long = journal.id
    override val sortTitleKey: String =
      if (isLockedPreview) "Protected Journal" else displayTitle
    override val createdAt: Long = journal.createdAt
    override val updatedAt: Long = journal.updatedAt
    override val isFavourite: Boolean = journal.isFavourite
    override val isProtected: Boolean = journal.isProtected
  }

  data class AffirmationItem(
    val note: NoteEntity,
    override val activityTimestamp: Long,
  ) : HomeContentItem {
    override val stableKey: String = "affirmation_${note.id}"
    override val itemId: Long = note.id
    override val displayTitle: String =
      note.title.ifBlank { note.content.trim().lineSequence().firstOrNull().orEmpty() }
        .ifBlank { "Affirmation" }
    override val sortTitleKey: String = displayTitle
    override val createdAt: Long = note.createdAt
    override val updatedAt: Long = note.updatedAt
    override val isFavourite: Boolean = note.isFavourite
    override val isProtected: Boolean = false
    override val isLockedPreview: Boolean = false
  }
}

sealed interface NotesUiState {
  data object Loading : NotesUiState

  data class Success(
    val notes: List<NoteEntity>,
    val searchQuery: String,
    val selectedFilter: NoteFilter,
    val featuredAffirmation: NoteEntity?,
    val activeUndoEvent: PendingUndoEvent? = null,
    val items: List<HomeContentItem> = emptyList(),
    val sortOrder: HomeSortOrder = HomeSortOrder.NEWEST_FIRST,
    val viewMode: JournalLibraryViewMode = JournalLibraryViewMode.GRID,
    val availableFilters: List<NoteFilter> = NoteFilter.entries,
  ) : NotesUiState
}

private data class HomeFilterStateInput(
  val filter: NoteFilter,
  val query: String,
  val sortOrder: HomeSortOrder,
  val viewMode: JournalLibraryViewMode,
)

private data class HomeStreamsInput(
  val notes: List<NoteEntity>,
  val allNotesForFilterAvailability: List<NoteEntity>,
  val journals: List<JournalSummaryRow>,
  val featuredAffirmation: NoteEntity?,
  val pendingDeletedNoteIds: Set<Long>,
  val pendingDeletedJournalIds: Set<Long>,
  val undoEvent: PendingUndoEvent?,
  val authenticatedKeys: Set<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(
  private val noteRepository: NoteRepository,
  private val preferencesRepository: PreferencesRepository,
  private val onWidgetDataChanged: suspend () -> Unit = {},
  private val pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
  private val journalRepository: JournalRepository? = null,
  private val securityManager: ProtectedContentSecurityManager? = null,
) : ViewModel() {

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedFilter = MutableStateFlow(NoteFilter.ALL)
  val selectedFilter: StateFlow<NoteFilter> = _selectedFilter.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  init {
    if (journalRepository != null) {
      viewModelScope.launch { journalRepository.ensureInitialSpineColors() }
    }
  }

  private val featuredAffirmationFlow =
    combine(
      noteRepository.observeNotes(NoteFilter.AFFIRMATIONS, ""),
      preferencesRepository.affirmationScheduleConfig,
      pendingDeletionManager.pendingDeletedNoteIds,
    ) { affirmations, scheduleCfg, pendingDeletedIds ->
      val visible = affirmations.filterNot { it.id in pendingDeletedIds }
      val eval = com.example.widget.AffirmationScheduleEngine.evaluate(visible, scheduleCfg)
      eval.activeAffirmation
    }

  private val filterAndViewModeFlow =
    _selectedFilter.flatMapLatest { filter ->
      preferencesRepository.observeHomeViewMode(filter).map { viewMode -> filter to viewMode }
    }

  private val filterConfigFlow =
    combine(
      filterAndViewModeFlow,
      _searchQuery,
      preferencesRepository.homeSortOrder,
    ) { (filter, viewMode), query, sortOrder ->
      HomeFilterStateInput(
        filter = filter,
        query = query,
        sortOrder = sortOrder,
        viewMode = viewMode,
      )
    }

  val uiState: StateFlow<NotesUiState> =
    filterConfigFlow
      .flatMapLatest { config ->
        val notesFlow = noteRepository.observeNotes(config.filter, config.query)
        val allNotesFlow =
          if (config.filter == NoteFilter.ALL && config.query.isEmpty()) {
            notesFlow
          } else {
            noteRepository.observeNotes(NoteFilter.ALL, "")
          }
        val journalsFlow =
          journalRepository?.observeJournalSummaries() ?: flowOf(emptyList())
        val authFlow = securityManager?.authenticatedKeys ?: MutableStateFlow(emptySet())

        val deletionAndAuthFlow =
          combine(
            pendingDeletionManager.pendingDeletedNoteIds,
            pendingDeletionManager.pendingDeletedJournalIds,
            pendingDeletionManager.activeUndoEvent,
            authFlow,
          ) { delNotes, delJournals, undoEvent, authKeys ->
            Tuple4(delNotes, delJournals, undoEvent, authKeys)
          }

        combine(
          notesFlow,
          allNotesFlow,
          journalsFlow,
          featuredAffirmationFlow,
          deletionAndAuthFlow,
        ) { notes, allNotes, journals, featuredAffirmation, delAuth ->
          HomeStreamsInput(
            notes = notes,
            allNotesForFilterAvailability = allNotes,
            journals = journals,
            featuredAffirmation = featuredAffirmation,
            pendingDeletedNoteIds = delAuth.first,
            pendingDeletedJournalIds = delAuth.second,
            undoEvent = delAuth.third,
            authenticatedKeys = delAuth.fourth,
          )
        }
          .let { combinedFlow ->
            combinedFlow.mapWithConfig(config)
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState.Loading,
      )

  private fun kotlinx.coroutines.flow.Flow<HomeStreamsInput>.mapWithConfig(
    config: HomeFilterStateInput
  ): kotlinx.coroutines.flow.Flow<NotesUiState.Success> {
    return kotlinx.coroutines.flow.flow {
      collect { input ->
        val availableFilters = buildList {
          add(NoteFilter.ALL)
          if (input.allNotesForFilterAvailability.any { !it.isDailyAffirmation }) {
            add(NoteFilter.NOTES)
          }
          if (input.journals.isNotEmpty()) {
            add(NoteFilter.JOURNALS)
          }
          if (
            input.allNotesForFilterAvailability.any { it.isFavourite } ||
              input.journals.any { it.journal.isFavourite }
          ) {
            add(NoteFilter.FAVOURITES)
          }
          add(NoteFilter.AFFIRMATIONS)
        }

        if (config.filter !in availableFilters) {
          if (_selectedFilter.value == config.filter) {
            _selectedFilter.value = NoteFilter.ALL
          }
          return@collect
        }

        val trimmedQuery = config.query.trim()
        val visibleRawNotes = input.notes.filterNot { it.id in input.pendingDeletedNoteIds }

        val mappedNotes: List<HomeContentItem> =
          visibleRawNotes.mapNotNull { note ->
            if (note.isDailyAffirmation) {
              if (note.isProtected) {
                null
              } else {
                HomeContentItem.AffirmationItem(
                  note = note,
                  activityTimestamp =
                    HomeDateFormatter.effectiveActivityTimestamp(note.updatedAt, note.createdAt),
                )
              }
            } else {
              val key = securityManager?.recordKey(ProtectedScope.NOTE, note.id)
              val isUnlockedInSession =
                note.isProtected && key != null && input.authenticatedKeys.contains(key)
              val isLocked = note.isProtected && !isUnlockedInSession
              if (trimmedQuery.isNotEmpty() && isLocked) {
                return@mapNotNull null
              }
              val resolvedNote =
                if (note.isProtected && isUnlockedInSession && securityManager != null) {
                  val dec =
                    securityManager
                      .decryptNote(note.id, note.encryptedTitle, note.encryptedContent)
                      .getOrNull()
                  if (dec != null) {
                    note.copy(title = dec.title, content = dec.content)
                  } else {
                    note.copy(title = "", content = "")
                  }
                } else if (note.isProtected) {
                  note.copy(title = "", content = "")
                } else {
                  note
                }
              if (
                trimmedQuery.isNotEmpty() &&
                  resolvedNote.isProtected &&
                  !resolvedNote.title.contains(trimmedQuery, ignoreCase = true) &&
                  !resolvedNote.content.contains(trimmedQuery, ignoreCase = true)
              ) {
                return@mapNotNull null
              }
              HomeContentItem.NoteItem(
                note = resolvedNote,
                isLockedPreview = isLocked,
                isUnlockedInSession = isUnlockedInSession,
                activityTimestamp =
                  HomeDateFormatter.effectiveActivityTimestamp(note.updatedAt, note.createdAt),
              )
            }
          }

        val includeJournalsForFilter =
          when (config.filter) {
            NoteFilter.ALL,
            NoteFilter.JOURNALS,
            NoteFilter.FAVOURITES -> true
            NoteFilter.NOTES,
            NoteFilter.AFFIRMATIONS -> false
          }

        val mappedJournals: List<HomeContentItem.JournalItem> =
          if (!includeJournalsForFilter) {
            emptyList()
          } else {
            input.journals
              .filterNot { it.journal.id in input.pendingDeletedJournalIds }
              .filter { row ->
                config.filter != NoteFilter.FAVOURITES || row.journal.isFavourite
              }
              .mapNotNull { row ->
                val journal = row.journal
                val key = securityManager?.recordKey(ProtectedScope.JOURNAL, journal.id)
                val isUnlockedInSession =
                  journal.isProtected && key != null && input.authenticatedKeys.contains(key)
                val isLocked = journal.isProtected && !isUnlockedInSession

                if (trimmedQuery.isNotEmpty() && isLocked) {
                  return@mapNotNull null
                }

                val resolvedTitle =
                  when {
                    isLocked -> "Protected Journal"
                    journal.isProtected ->
                      securityManager
                        ?.decryptJournalMetadata(journal)
                        ?.getOrNull()
                        ?.title
                        ?.ifBlank { "My Journal" } ?: "Protected Journal"
                    else -> journal.title.ifBlank { "My Journal" }
                  }

                if (
                  trimmedQuery.isNotEmpty() &&
                    !resolvedTitle.contains(trimmedQuery, ignoreCase = true)
                ) {
                  return@mapNotNull null
                }

                HomeContentItem.JournalItem(
                  journal = journal,
                  displayTitle = resolvedTitle,
                  pageCount = row.pageCount,
                  audioCount = if (isLocked) 0 else row.audioCount,
                  spineColorArgb =
                    JournalSpinePalette.resolveDisplayColor(journal.spineColorArgb, journal.id),
                  isLockedPreview = isLocked,
                  isUnlockedInSession = isUnlockedInSession,
                  activityTimestamp =
                    HomeDateFormatter.effectiveActivityTimestamp(
                      journal.updatedAt,
                      journal.createdAt,
                    ),
                )
              }
          }

        val combinedItems = sortItems(mappedNotes + mappedJournals, config.sortOrder)
        val sortedNoteEntities =
          combinedItems.mapNotNull { item ->
            when (item) {
              is HomeContentItem.NoteItem -> item.note
              is HomeContentItem.AffirmationItem -> item.note
              is HomeContentItem.JournalItem -> null
            }
          }

        emit(
          NotesUiState.Success(
            notes = sortedNoteEntities,
            searchQuery = config.query,
            selectedFilter = config.filter,
            featuredAffirmation = input.featuredAffirmation,
            activeUndoEvent = input.undoEvent,
            items = combinedItems,
            sortOrder = config.sortOrder,
            viewMode = config.viewMode,
            availableFilters = availableFilters,
          )
        )
      }
    }
  }

  private fun sortItems(
    items: List<HomeContentItem>,
    sortOrder: HomeSortOrder,
  ): List<HomeContentItem> {
    return when (sortOrder) {
      HomeSortOrder.NEWEST_FIRST ->
        items.sortedWith(
          compareByDescending<HomeContentItem> { it.activityTimestamp }
            .thenByDescending { it.createdAt }
            .thenBy { it.stableKey }
        )
      HomeSortOrder.ALPHABETICAL ->
        items.sortedWith(
          compareBy<HomeContentItem>(
            { it.sortTitleKey.trim().lowercase() },
            { -it.activityTimestamp },
            { it.stableKey },
          )
        )
    }
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun onFilterSelected(filter: NoteFilter) {
    _selectedFilter.value = filter
  }

  fun setSortOrder(order: HomeSortOrder) {
    viewModelScope.launch { preferencesRepository.setHomeSortOrder(order) }
  }

  fun toggleCurrentFilterViewMode() {
    val activeFilter = _selectedFilter.value
    val currentMode =
      (uiState.value as? NotesUiState.Success)?.viewMode ?: JournalLibraryViewMode.GRID
    val nextMode =
      if (currentMode == JournalLibraryViewMode.LIST) JournalLibraryViewMode.GRID
      else JournalLibraryViewMode.LIST
    viewModelScope.launch { preferencesRepository.setHomeViewMode(activeFilter, nextMode) }
  }

  fun setViewModeForFilter(filter: NoteFilter, mode: JournalLibraryViewMode) {
    viewModelScope.launch { preferencesRepository.setHomeViewMode(filter, mode) }
  }

  fun toggleFavourite(note: NoteEntity) {
    viewModelScope.launch {
      noteRepository
        .toggleFavourite(note.id, !note.isFavourite)
        .onSuccess { onWidgetDataChanged() }
        .onFailure { _errorMessage.value = "Could not update favourite status." }
    }
  }

  fun toggleJournalFavourite(journal: JournalEntity) {
    val repo = journalRepository ?: return
    viewModelScope.launch {
      repo
        .toggleFavourite(journal.id, !journal.isFavourite)
        .onFailure { _errorMessage.value = "Could not update favourite status." }
    }
  }

  fun importNoteWallpaper(context: Context, noteId: Long, uri: Uri) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      val existing = noteRepository.getNoteById(noteId).getOrNull()
      if (existing == null) {
        _errorMessage.value = "Unable to update note wallpaper."
        return@launch
      }
      if (existing.isProtected) {
        _errorMessage.value = "Unlock this note to change its wallpaper."
        return@launch
      }
      val oldPath = existing.wallpaperPath
      LocalImageStorageHelper.saveNoteWallpaperFromUri(appContext, noteId, uri)
        .onSuccess { newPath ->
          noteRepository
            .updateWallpaperPath(noteId, newPath)
            .onSuccess {
              if (
                !oldPath.isNullOrBlank() &&
                  oldPath != newPath &&
                  !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, noteId)
              ) {
                LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
              }
            }
            .onFailure {
              LocalImageStorageHelper.deleteNoteWallpaperFile(newPath)
              _errorMessage.value = "Unable to update note wallpaper."
            }
        }
        .onFailure { _errorMessage.value = "Unable to update note wallpaper." }
    }
  }

  fun applyCuratedNoteWallpaper(noteId: Long, assetUri: String) {
    if (CuratedCoverCatalog.findByPath(assetUri) == null) {
      _errorMessage.value = "Unable to apply selected wallpaper."
      return
    }
    viewModelScope.launch {
      val existing = noteRepository.getNoteById(noteId).getOrNull()
      if (existing == null) {
        _errorMessage.value = "Unable to update note wallpaper."
        return@launch
      }
      if (existing.isProtected) {
        _errorMessage.value = "Unlock this note to change its wallpaper."
        return@launch
      }
      val oldPath = existing.wallpaperPath
      noteRepository
        .updateWallpaperPath(noteId, assetUri)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              oldPath != assetUri &&
              !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, noteId)
          ) {
            LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
          }
        }
        .onFailure { _errorMessage.value = "Unable to update note wallpaper." }
    }
  }

  fun removeNoteWallpaper(noteId: Long) {
    viewModelScope.launch {
      val existing = noteRepository.getNoteById(noteId).getOrNull() ?: return@launch
      if (existing.isProtected) {
        _errorMessage.value = "Unlock this note to remove its wallpaper."
        return@launch
      }
      val oldPath = existing.wallpaperPath
      noteRepository
        .updateWallpaperPath(noteId, null)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              !noteRepository.isWallpaperPathReferencedElsewhere(oldPath, noteId)
          ) {
            LocalImageStorageHelper.deleteNoteWallpaperFile(oldPath)
          }
        }
        .onFailure { _errorMessage.value = "Unable to update note wallpaper." }
    }
  }

  fun renameUnprotectedJournal(journalId: Long, newTitle: String) {
    val repo = journalRepository ?: return
    val clean = newTitle.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val existing = repo.getJournalById(journalId).getOrNull() ?: return@launch
      if (existing.isProtected) {
        _errorMessage.value = "Open and unlock the journal to rename it."
        return@launch
      }
      repo
        .updateJournal(existing.copy(title = clean))
        .onFailure { _errorMessage.value = "Could not rename journal." }
    }
  }

  fun importJournalCoverImage(context: Context, journalId: Long, uri: Uri) {
    val repo = journalRepository ?: return
    val appContext = context.applicationContext
    viewModelScope.launch {
      val existing = repo.getJournalById(journalId).getOrNull()
      if (existing == null) {
        _errorMessage.value = "Unable to update cover picture."
        return@launch
      }
      if (existing.isProtected) {
        _errorMessage.value = "Open and unlock this journal to change its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      LocalImageStorageHelper.saveJournalCoverFromUri(appContext, journalId, uri)
        .onSuccess { newPath ->
          repo
            .updateCoverImagePath(journalId, newPath)
            .onSuccess {
              if (
                !oldPath.isNullOrBlank() &&
                  oldPath != newPath &&
                  !repo.isCoverPathReferencedElsewhere(oldPath, journalId)
              ) {
                LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
              }
            }
            .onFailure {
              LocalImageStorageHelper.deleteJournalCoverFile(newPath)
              _errorMessage.value = "Unable to update cover picture."
            }
        }
        .onFailure { _errorMessage.value = "Unable to update cover picture." }
    }
  }

  fun applyCuratedJournalCover(journalId: Long, assetUri: String) {
    val repo = journalRepository ?: return
    if (CuratedCoverCatalog.findByPath(assetUri) == null) {
      _errorMessage.value = "Unable to apply selected cover."
      return
    }
    viewModelScope.launch {
      val existing = repo.getJournalById(journalId).getOrNull()
      if (existing == null) {
        _errorMessage.value = "Unable to update cover picture."
        return@launch
      }
      if (existing.isProtected) {
        _errorMessage.value = "Open and unlock this journal to change its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      repo
        .updateCoverImagePath(journalId, assetUri)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              oldPath != assetUri &&
              !repo.isCoverPathReferencedElsewhere(oldPath, journalId)
          ) {
            LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
          }
        }
        .onFailure { _errorMessage.value = "Unable to update cover picture." }
    }
  }

  fun removeJournalCoverImage(journalId: Long) {
    val repo = journalRepository ?: return
    viewModelScope.launch {
      val existing = repo.getJournalById(journalId).getOrNull() ?: return@launch
      if (existing.isProtected) {
        _errorMessage.value = "Open and unlock this journal to remove its cover picture."
        return@launch
      }
      val oldPath = existing.coverImagePath
      repo
        .updateCoverImagePath(journalId, null)
        .onSuccess {
          if (
            !oldPath.isNullOrBlank() &&
              !repo.isCoverPathReferencedElsewhere(oldPath, journalId)
          ) {
            LocalImageStorageHelper.deleteJournalCoverFile(oldPath)
          }
        }
        .onFailure { _errorMessage.value = "Unable to update cover picture." }
    }
  }

  fun setJournalSpineColor(journalId: Long, colorArgb: Int) {
    val repo = journalRepository ?: return
    viewModelScope.launch {
      repo
        .updateSpineColor(journalId, colorArgb)
        .onFailure { _errorMessage.value = "Unable to update spine colour." }
    }
  }

  fun randomizeJournalSpineColor(journalId: Long) {
    val repo = journalRepository ?: return
    viewModelScope.launch {
      val currentColor =
        repo.getJournalById(journalId).getOrNull()?.let {
          JournalSpinePalette.resolveDisplayColor(it.spineColorArgb, it.id)
        }
      val nextColor = JournalSpinePalette.pickRandomColor(excludingColorArgb = currentColor)
      repo
        .updateSpineColor(journalId, nextColor)
        .onFailure { _errorMessage.value = "Unable to update spine colour." }
    }
  }

  fun toggleDailyAffirmation(note: NoteEntity) {
    viewModelScope.launch {
      val nextValue = !note.isDailyAffirmation
      val currentSelectedId = preferencesRepository.selectedAffirmationId.first()
      noteRepository
        .toggleDailyAffirmation(note.id, nextValue)
        .onSuccess {
          if (!nextValue && currentSelectedId == note.id) {
            preferencesRepository.setSelectedAffirmationId(null)
          }
          onWidgetDataChanged()
        }
        .onFailure { _errorMessage.value = "Could not update daily affirmation." }
    }
  }

  fun deleteNote(noteId: Long) {
    pendingDeletionManager.scheduleNoteDeletion(
      noteId = noteId,
      onCommitDelete = {
        val currentSelectedId = preferencesRepository.selectedAffirmationId.first()
        noteRepository
          .moveNoteToTrash(noteId)
          .onSuccess {
            if (currentSelectedId == noteId) {
              preferencesRepository.setSelectedAffirmationId(null)
            }
            onWidgetDataChanged()
          }
          .onFailure { _errorMessage.value = "Could not move note to Trash." }
      },
    )
  }

  fun deleteJournal(journalId: Long) {
    val repo = journalRepository ?: return
    pendingDeletionManager.scheduleJournalDeletion(
      journalId = journalId,
      onCommitDelete = {
        val storedLastId = preferencesRepository.lastOpenedJournalId.first()
        repo
          .moveJournalToTrash(journalId)
          .onSuccess {
            if (storedLastId == journalId) {
              preferencesRepository.setLastOpenedJournalId(null)
            }
          }
          .onFailure { _errorMessage.value = "Could not move journal to Trash." }
      },
    )
  }

  fun toggleAffirmationHeaderCollapsed() {
    viewModelScope.launch {
      val current = preferencesRepository.affirmationScheduleConfig.first()
      preferencesRepository.setAffirmationScheduleConfig(
        current.copy(headerCollapsed = !current.headerCollapsed)
      )
    }
  }

  fun shuffleFeaturedAffirmation() {
    viewModelScope.launch {
      val affirmations = noteRepository.getActiveAffirmationsOnce()
      val current = preferencesRepository.affirmationScheduleConfig.first()
      val shuffled =
        com.example.widget.AffirmationScheduleEngine.shuffleNow(affirmations, current)
          ?: return@launch
      preferencesRepository.setAffirmationScheduleConfig(shuffled.updatedConfig)
      preferencesRepository.setSelectedAffirmationId(shuffled.activeAffirmation?.id)
      onWidgetDataChanged()
    }
  }

  fun setAffirmationHeaderCover(coverPath: String?, textColorArgb: Int? = null) {
    viewModelScope.launch {
      val current = preferencesRepository.affirmationScheduleConfig.first()
      val activeId = current.activeAffirmationId ?: preferencesRepository.selectedAffirmationId.first()
      preferencesRepository.setAffirmationScheduleConfig(
        current.copy(headerCoverPath = coverPath, headerTextColorArgb = textColorArgb)
      )
      if (activeId != null) {
        noteRepository.updateWallpaperPath(activeId, coverPath)
        if (textColorArgb != null) {
          noteRepository.updateTextColor(activeId, textColorArgb)
        }
      }
      onWidgetDataChanged()
    }
  }

  fun setAffirmationHeaderTextColor(textColorArgb: Int?) {
    viewModelScope.launch {
      val current = preferencesRepository.affirmationScheduleConfig.first()
      val activeId = current.activeAffirmationId ?: preferencesRepository.selectedAffirmationId.first()
      preferencesRepository.setAffirmationScheduleConfig(
        current.copy(headerTextColorArgb = textColorArgb)
      )
      if (activeId != null) {
        noteRepository.updateTextColor(activeId, textColorArgb)
      }
      onWidgetDataChanged()
    }
  }

  fun undoPendingDelete(token: Long? = null) {
    val activeToken = (uiState.value as? NotesUiState.Success)?.activeUndoEvent?.token
    pendingDeletionManager.undo(token ?: activeToken)
  }

  fun clearError() {
    _errorMessage.value = null
  }

  companion object {
    fun provideFactory(
      noteRepository: NoteRepository,
      preferencesRepository: PreferencesRepository,
      onWidgetDataChanged: suspend () -> Unit,
      pendingDeletionManager: PendingDeletionManager = PendingDeletionManager(),
      journalRepository: JournalRepository? = null,
      securityManager: ProtectedContentSecurityManager? = null,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        NotesViewModel(
          noteRepository = noteRepository,
          preferencesRepository = preferencesRepository,
          onWidgetDataChanged = onWidgetDataChanged,
          pendingDeletionManager = pendingDeletionManager,
          journalRepository = journalRepository,
          securityManager = securityManager,
        )
      }
    }
  }
}

private data class Tuple4<A, B, C, D>(
  val first: A,
  val second: B,
  val third: C,
  val fourth: D,
)
