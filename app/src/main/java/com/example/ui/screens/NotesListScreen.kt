package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.JournalEntity
import com.example.data.local.NoteEntity
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.repository.NoteFilter
import com.example.data.repository.PendingDeleteKind
import com.example.ui.components.HomeAffirmationGridCard
import com.example.ui.components.HomeAffirmationListCard
import com.example.ui.components.HomeJournalGridCard
import com.example.ui.components.HomeJournalListCard
import com.example.ui.components.HomeNoteGridCard
import com.example.ui.components.JournalCoverPickerDialog
import com.example.ui.components.JournalSpineColorDialog
import com.example.ui.components.MinalogSplashCard
import com.example.data.preferences.AffirmationScheduleConfig
import com.example.ui.components.AffirmationHeaderCoverScopeDialog
import com.example.ui.components.CollapsibleAffirmationHeader
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.components.MiniMsCoverLibraryDialog
import com.example.ui.components.NoteCard
import com.example.ui.components.NoteWallpaperPickerDialog
import com.example.ui.util.NoteShareHelper
import com.example.ui.util.ShareResult
import com.example.ui.viewmodel.HomeContentItem
import com.example.ui.viewmodel.NotesUiState
import kotlinx.coroutines.launch

@Composable
fun NotesListScreen(
  uiState: NotesUiState,
  onSearchQueryChange: (String) -> Unit,
  onFilterSelected: (NoteFilter) -> Unit,
  onNoteClick: (Long) -> Unit,
  onCreateNoteClick: () -> Unit,
  onCreateAffirmationClick: () -> Unit,
  onOpenJournalLibrary: () -> Unit = {},
  onOpenAffirmations: () -> Unit,
  onOpenSettings: () -> Unit,
  onToggleFavourite: (NoteEntity) -> Unit,
  onDeleteNote: (Long) -> Unit = {},
  onUndoDelete: (Long?) -> Unit = {},
  onSortOrderSelected: (HomeSortOrder) -> Unit = {},
  onToggleViewMode: () -> Unit = {},
  onJournalClick: (Long) -> Unit = {},
  onToggleJournalFavourite: (JournalEntity) -> Unit = {},
  onRenameJournal: (Long, String) -> Unit = { _, _ -> },
  onImportJournalCoverUri: (Long, Uri) -> Unit = { _, _ -> },
  onApplyCuratedJournalCover: (Long, String) -> Unit = { _, _ -> },
  onRemoveJournalCover: (Long) -> Unit = {},
  onSetJournalSpineColor: (Long, Int) -> Unit = { _, _ -> },
  onRandomizeJournalSpineColor: (Long) -> Unit = {},
  onDeleteJournal: (Long) -> Unit = {},
  onImportNoteWallpaperUri: (Long, Uri) -> Unit = { _, _ -> },
  onApplyCuratedNoteWallpaper: (Long, String) -> Unit = { _, _ -> },
  onRemoveNoteWallpaper: (Long) -> Unit = {},
  affirmationScheduleConfig: AffirmationScheduleConfig = AffirmationScheduleConfig(),
  affirmationScheduleSubtitle: String = "Your daily reminder · 06:00",
  onToggleAffirmationHeaderCollapse: () -> Unit = {},
  onShuffleFeaturedAffirmation: () -> Unit = {},
  onSetAffirmationHeaderCover: (String?, Int?) -> Unit = { _, _ -> },
  onSetAffirmationHeaderTextColor: (Int?) -> Unit = {},
  savedCustomTextColors: List<Int> = emptyList(),
  onSaveCustomTextColor: (Int) -> Unit = {},
  onRemoveCustomTextColor: (Int) -> Unit = {},
  onApplyCoverToEntireApp: (String) -> Unit = {},
  onToggleNoteLockClick: (NoteEntity) -> Unit = {},
  onToggleJournalLockClick: (JournalEntity) -> Unit = {},
  errorMessage: String? = null,
  onErrorDismissed: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var fabMenuExpanded by remember { mutableStateOf(false) }
  var pendingDeleteNote by remember { mutableStateOf<NoteEntity?>(null) }
  var pendingDeleteJournal by remember { mutableStateOf<HomeContentItem.JournalItem?>(null) }
  var renamingJournalItem by remember { mutableStateOf<HomeContentItem.JournalItem?>(null) }
  var renameJournalInput by remember { mutableStateOf("") }
  var coverDialogJournalId by remember { mutableStateOf<Long?>(null) }
  var spineColorDialogJournalId by remember { mutableStateOf<Long?>(null) }
  var wallpaperDialogNoteId by remember { mutableStateOf<Long?>(null) }
  var showHeaderCoverPicker by remember { mutableStateOf(false) }
  var showHeaderTextColorDialog by remember { mutableStateOf(false) }
  var pendingHeaderCoverUri by remember { mutableStateOf<String?>(null) }
  var pendingHeaderContrast by remember { mutableStateOf<Pair<String, Int>?>(null) }

  var pendingCoverPickerJournalId by remember { mutableStateOf<Long?>(null) }
  var pendingGalleryCoverPreview by remember { mutableStateOf<Pair<Long, Uri>?>(null) }
  var pendingNoteWallpaperPickerId by remember { mutableStateOf<Long?>(null) }

  val handlePickedJournalCoverUri: (Uri?) -> Unit = { uri ->
    val targetId = pendingCoverPickerJournalId
    pendingCoverPickerJournalId = null
    if (uri != null && targetId != null) {
      pendingGalleryCoverPreview = targetId to uri
    }
  }
  val journalCoverPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = handlePickedJournalCoverUri,
    )
  val fallbackJournalCoverPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = handlePickedJournalCoverUri,
    )
  val launchJournalCoverPickerFor: (Long) -> Unit = { journalId ->
    pendingCoverPickerJournalId = journalId
    try {
      journalCoverPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackJournalCoverPickerLauncher.launch(arrayOf("image/*")) }
        .onFailure { pendingCoverPickerJournalId = null }
    }
  }

  val handlePickedNoteWallpaperUri: (Uri?) -> Unit = { uri ->
    val targetId = pendingNoteWallpaperPickerId
    pendingNoteWallpaperPickerId = null
    if (uri != null && targetId != null) {
      onImportNoteWallpaperUri(targetId, uri)
    }
  }
  val noteWallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = handlePickedNoteWallpaperUri,
    )
  val fallbackNoteWallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = handlePickedNoteWallpaperUri,
    )
  val launchNoteWallpaperPickerFor: (Long) -> Unit = { noteId ->
    pendingNoteWallpaperPickerId = noteId
    try {
      noteWallpaperPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackNoteWallpaperPickerLauncher.launch(arrayOf("image/*")) }
        .onFailure { pendingNoteWallpaperPickerId = null }
    }
  }

  val fabRotation by
    animateFloatAsState(
      targetValue = if (fabMenuExpanded) 45f else 0f,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "fab_rotation",
    )

  val activeUndoEvent = (uiState as? NotesUiState.Success)?.activeUndoEvent

  LaunchedEffect(activeUndoEvent?.token) {
    val event = activeUndoEvent
    if (event != null) {
      snackbarHostState.currentSnackbarData?.dismiss()
      val msg =
        if (event.kind == PendingDeleteKind.JOURNAL) "Journal deleted" else "Note deleted"
      val res =
        snackbarHostState.showSnackbar(
          message = msg,
          actionLabel = "Undo",
          duration = SnackbarDuration.Indefinite,
        )
      if (res == SnackbarResult.ActionPerformed) {
        onUndoDelete(event.token)
      }
    } else {
      snackbarHostState.currentSnackbarData?.dismiss()
    }
  }

  LaunchedEffect(errorMessage) {
    if (errorMessage != null) {
      snackbarHostState.showSnackbar(errorMessage)
      onErrorDismissed()
    }
  }

  pendingDeleteNote?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteNote = null },
      title = { Text(stringResource(R.string.delete_dialog_title)) },
      text = { Text(stringResource(R.string.delete_dialog_message)) },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteNote(target.id)
            pendingDeleteNote = null
          },
          modifier = Modifier.testTag("confirm_delete_list_note_button"),
        ) {
          Text(
            text = stringResource(R.string.action_confirm_delete),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteNote = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  pendingDeleteJournal?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteJournal = null },
      title = { Text("Delete journal?") },
      text = {
        Text(
          "\"${target.displayTitle}\" and all ${target.pageCount} page(s) inside it will be deleted. You can undo within 5 seconds."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteJournal(target.journal.id)
            pendingDeleteJournal = null
          },
          modifier = Modifier.testTag("confirm_delete_home_journal_button"),
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteJournal = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  renamingJournalItem?.let { item ->
    AlertDialog(
      onDismissRequest = { renamingJournalItem = null },
      title = { Text("Rename Journal") },
      text = {
        OutlinedTextField(
          value = renameJournalInput,
          onValueChange = { renameJournalInput = it },
          label = { Text("Journal name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("home_rename_journal_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameJournal(item.journal.id, renameJournalInput)
            renamingJournalItem = null
          },
          modifier = Modifier.testTag("home_rename_journal_confirm_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingJournalItem = null }) { Text("Cancel") }
      },
    )
  }

  val successState = uiState as? NotesUiState.Success

  coverDialogJournalId?.let { targetId ->
    val liveJournal =
      successState
        ?.items
        ?.filterIsInstance<HomeContentItem.JournalItem>()
        ?.firstOrNull { it.journal.id == targetId }
    if (liveJournal != null) {
      JournalCoverPickerDialog(
        journalTitle = liveJournal.displayTitle,
        coverImagePath = liveJournal.journal.coverImagePath,
        spineColorArgb = liveJournal.spineColorArgb,
        onChooseOrReplaceCover = {
          coverDialogJournalId = null
          launchJournalCoverPickerFor(liveJournal.journal.id)
        },
        onSelectCuratedCover = { assetUri ->
          coverDialogJournalId = null
          onApplyCuratedJournalCover(liveJournal.journal.id, assetUri)
        },
        onOpenSpineCustomizer = {
          coverDialogJournalId = null
          spineColorDialogJournalId = liveJournal.journal.id
        },
        onRemoveCover = {
          coverDialogJournalId = null
          onRemoveJournalCover(liveJournal.journal.id)
        },
        onDismiss = { coverDialogJournalId = null },
      )
    }
  }

  pendingGalleryCoverPreview?.let { (targetId, pickedUri) ->
    val liveJournal =
      successState
        ?.items
        ?.filterIsInstance<HomeContentItem.JournalItem>()
        ?.firstOrNull { it.journal.id == targetId }
    if (liveJournal != null) {
      com.example.ui.components.GalleryCoverConfirmDialog(
        journalTitle = liveJournal.displayTitle,
        imageUri = pickedUri,
        spineColorArgb = liveJournal.spineColorArgb,
        onConfirmApply = {
          pendingGalleryCoverPreview = null
          onImportJournalCoverUri(targetId, pickedUri)
        },
        onDismiss = { pendingGalleryCoverPreview = null },
      )
    } else {
      pendingGalleryCoverPreview = null
    }
  }

  spineColorDialogJournalId?.let { targetId ->
    val liveJournal =
      successState
        ?.items
        ?.filterIsInstance<HomeContentItem.JournalItem>()
        ?.firstOrNull { it.journal.id == targetId }
    if (liveJournal != null) {
      JournalSpineColorDialog(
        journalTitle = liveJournal.displayTitle,
        currentColorArgb = liveJournal.spineColorArgb,
        coverImagePath = liveJournal.journal.coverImagePath,
        isProtectedLocked = liveJournal.isLockedPreview,
        onSelectColor = { argb -> onSetJournalSpineColor(liveJournal.journal.id, argb) },
        onRandomizeColor = { onRandomizeJournalSpineColor(liveJournal.journal.id) },
        onDismiss = { spineColorDialogJournalId = null },
      )
    }
  }

  wallpaperDialogNoteId?.let { targetId ->
    val liveNote =
      successState
        ?.items
        ?.filterIsInstance<HomeContentItem.NoteItem>()
        ?.firstOrNull { it.note.id == targetId }
    if (liveNote != null) {
      NoteWallpaperPickerDialog(
        noteTitle = liveNote.displayTitle,
        wallpaperPath = liveNote.note.wallpaperPath,
        onChooseOrReplaceWallpaper = {
          wallpaperDialogNoteId = null
          launchNoteWallpaperPickerFor(liveNote.note.id)
        },
        onSelectCuratedWallpaper = { assetUri ->
          wallpaperDialogNoteId = null
          onApplyCuratedNoteWallpaper(liveNote.note.id, assetUri)
        },
        onRemoveWallpaper = {
          wallpaperDialogNoteId = null
          onRemoveNoteWallpaper(liveNote.note.id)
        },
        onDismiss = { wallpaperDialogNoteId = null },
      )
    }
  }

  if (showHeaderCoverPicker) {
    MiniMsCoverLibraryDialog(
      targetTitle = "Daily Affirmation",
      currentCoverPath = affirmationScheduleConfig.headerCoverPath,
      onApplyCover = { cover ->
        showHeaderCoverPicker = false
        pendingHeaderCoverUri = cover.assetUri
      },
      onDismiss = { showHeaderCoverPicker = false },
    )
  }

  pendingHeaderCoverUri?.let { assetUri ->
    AffirmationHeaderCoverScopeDialog(
      onApplyToEntireApp = {
        pendingHeaderCoverUri = null
        onApplyCoverToEntireApp(assetUri)
      },
      onApplyToAffirmationOnly = {
        pendingHeaderCoverUri = null
        val currentInk =
          affirmationScheduleConfig.headerTextColorArgb
            ?: android.graphics.Color.WHITE
        scope.launch {
          val analysis = CoverContrastHelper.analyzeCoverPath(context, assetUri, currentInk)
          if (analysis != null && analysis.needsAdjustment) {
            pendingHeaderContrast = assetUri to analysis.recommendedTextColorArgb
          } else {
            onSetAffirmationHeaderCover(assetUri, affirmationScheduleConfig.headerTextColorArgb)
          }
        }
      },
      onDismiss = { pendingHeaderCoverUri = null },
    )
  }

  pendingHeaderContrast?.let { (assetUri, recommendedArgb) ->
    CoverContrastPromptDialog(
      recommendedColorArgb = recommendedArgb,
      onAccept = {
        pendingHeaderContrast = null
        onSetAffirmationHeaderCover(assetUri, affirmationScheduleConfig.headerTextColorArgb)
        showHeaderTextColorDialog = true
      },
      onDecline = {
        pendingHeaderContrast = null
        onSetAffirmationHeaderCover(assetUri, affirmationScheduleConfig.headerTextColorArgb)
      },
    )
  }

  if (showHeaderTextColorDialog) {
    val activeFeatured = (uiState as? NotesUiState.Success)?.featuredAffirmation
    val effectiveCover =
      activeFeatured?.wallpaperPath?.takeIf { it.isNotBlank() }
        ?: affirmationScheduleConfig.headerCoverPath
    val currentTextColor = activeFeatured?.textColorArgb ?: affirmationScheduleConfig.headerTextColorArgb
    com.example.ui.components.TextColorCustomizerDialog(
      title = "Adjust Affirmation Text Colour",
      currentTextColorArgb = currentTextColor,
      coverPath = effectiveCover,
      previewText = activeFeatured?.content?.ifBlank { activeFeatured.title }.orEmpty(),
      savedCustomColors = savedCustomTextColors,
      onApplyColor = { chosen ->
        showHeaderTextColorDialog = false
        onSetAffirmationHeaderTextColor(chosen)
      },
      onSaveCustomColor = onSaveCustomTextColor,
      onRemoveCustomColor = onRemoveCustomTextColor,
      onDismiss = { showHeaderTextColorDialog = false },
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    floatingActionButton = {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AnimatedVisibility(
          visible = fabMenuExpanded,
          enter =
            fadeIn() +
              slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
              ) +
              scaleIn(
                initialScale = 0.9f,
                transformOrigin = TransformOrigin(1f, 1f),
              ),
          exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }) + scaleOut(),
        ) {
          Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.testTag("fab_expanded_menu"),
          ) {
            ExpandableMenuTile(
              label = stringResource(R.string.nav_affirmations),
              icon = Icons.Rounded.Spa,
              targetWidth = 172.dp,
              testTag = "fab_menu_affirmations",
              onClick = {
                fabMenuExpanded = false
                onCreateAffirmationClick()
              },
            )
            ExpandableMenuTile(
              label = stringResource(R.string.nav_journal),
              icon = Icons.Outlined.Book,
              targetWidth = 138.dp,
              testTag = "fab_menu_journal",
              onClick = {
                fabMenuExpanded = false
                onOpenJournalLibrary()
              },
            )
            ExpandableMenuTile(
              label = stringResource(R.string.nav_notes),
              icon = Icons.Outlined.Description,
              targetWidth = 110.dp,
              testTag = "fab_menu_notes",
              onClick = {
                fabMenuExpanded = false
                onCreateNoteClick()
              },
            )
          }
        }

        FloatingActionButton(
          onClick = { fabMenuExpanded = !fabMenuExpanded },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("new_note_fab"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.action_open_create_menu),
            modifier = Modifier.rotate(fabRotation),
          )
        }
      }
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWide = maxWidth >= 720.dp

      when (uiState) {
        NotesUiState.Loading -> {
          Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            MinalogSplashCard()
          }
        }
        is NotesUiState.Success -> {
          val maxContentWidth = if (isWide) 840.dp else 640.dp
          val handleShareNote: (NoteEntity) -> Unit = { note ->
            if (note.isProtected) {
              scope.launch {
                snackbarHostState.showSnackbar("Unlock a protected note before sharing.")
              }
            } else {
              when (NoteShareHelper.shareNote(context, note.title, note.content)) {
                ShareResult.Success -> Unit
                ShareResult.EmptyNote -> {
                  scope.launch {
                    snackbarHostState.showSnackbar("Write a title or note before sharing.")
                  }
                }
                ShareResult.NoShareAppAvailable -> {
                  scope.launch {
                    snackbarHostState.showSnackbar("No compatible sharing app is available.")
                  }
                }
              }
            }
          }

          if (uiState.viewMode == JournalLibraryViewMode.GRID) {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 152.dp),
              modifier = Modifier.fillMaxSize().widthIn(max = maxContentWidth).testTag("home_grid_content"),
              contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                HomeTopHeader(
                  onCreateNoteClick = onCreateNoteClick,
                  onOpenSettings = onOpenSettings,
                )
              }
              item(key = "daily_affirmation_section", span = { GridItemSpan(maxLineSpan) }) {
                CollapsibleAffirmationHeader(
                  affirmation = uiState.featuredAffirmation,
                  subtitle = affirmationScheduleSubtitle,
                  collapsed = affirmationScheduleConfig.headerCollapsed,
                  headerCoverPath = affirmationScheduleConfig.headerCoverPath,
                  headerTextColorArgb = affirmationScheduleConfig.headerTextColorArgb,
                  onToggleCollapse = onToggleAffirmationHeaderCollapse,
                  onToggleFavourite = onToggleFavourite,
                  onShuffle = onShuffleFeaturedAffirmation,
                  onOpenAffirmation = { onNoteClick(it.id) },
                  onOpenAffirmationsScreen = onOpenAffirmations,
                  onPickCover = { showHeaderCoverPicker = true },
                  onRemoveCover = {
                    onSetAffirmationHeaderCover(null, affirmationScheduleConfig.headerTextColorArgb)
                  },
                  onAdjustTextColor = { showHeaderTextColorDialog = true },
                )
              }
              item(key = "search_and_filters", span = { GridItemSpan(maxLineSpan) }) {
                SearchAndFiltersSection(
                  searchQuery = uiState.searchQuery,
                  selectedFilter = uiState.selectedFilter,
                  availableFilters = uiState.availableFilters,
                  onSearchQueryChange = onSearchQueryChange,
                  onFilterSelected = onFilterSelected,
                )
              }
              item(key = "content_toolbar", span = { GridItemSpan(maxLineSpan) }) {
                ContentControlsRow(
                  selectedFilter = uiState.selectedFilter,
                  sortOrder = uiState.sortOrder,
                  viewMode = uiState.viewMode,
                  onSortOrderSelected = onSortOrderSelected,
                  onToggleViewMode = onToggleViewMode,
                  onOpenJournalLibrary = onOpenJournalLibrary,
                )
              }
              if (uiState.items.isEmpty()) {
                item(key = "empty_state", span = { GridItemSpan(maxLineSpan) }) {
                  NotesEmptyState(
                    selectedFilter = uiState.selectedFilter,
                    isSearching = uiState.searchQuery.isNotBlank(),
                    onOpenJournalLibrary = onOpenJournalLibrary,
                  )
                }
              } else {
                gridItems(items = uiState.items, key = { it.stableKey }) { item ->
                  when (item) {
                    is HomeContentItem.NoteItem -> {
                      HomeNoteGridCard(
                        item = item,
                        onClick = { onNoteClick(item.note.id) },
                        onToggleFavourite = { onToggleFavourite(item.note) },
                        onShareClick = { handleShareNote(item.note) },
                        onWallpaperClick =
                          if (!item.isLockedPreview && !item.note.isProtected) {
                            { wallpaperDialogNoteId = item.note.id }
                          } else null,
                        onDeleteClick = { pendingDeleteNote = item.note },
                        onToggleLockClick = { onToggleNoteLockClick(item.note) },
                      )
                    }
                    is HomeContentItem.JournalItem -> {
                      HomeJournalGridCard(
                        item = item,
                        onClick = { onJournalClick(item.journal.id) },
                        onToggleFavourite = { onToggleJournalFavourite(item.journal) },
                        onRename = {
                          renameJournalInput = item.displayTitle
                          renamingJournalItem = item
                        },
                        onChangeCover = { coverDialogJournalId = item.journal.id },
                        onChangeSpineColor = { spineColorDialogJournalId = item.journal.id },
                        onRandomizeSpineColor = { onRandomizeJournalSpineColor(item.journal.id) },
                        onDelete = { pendingDeleteJournal = item },
                        onToggleLock = { onToggleJournalLockClick(item.journal) },
                      )
                    }
                    is HomeContentItem.AffirmationItem -> {
                      HomeAffirmationGridCard(
                        item = item,
                        onClick = { onNoteClick(item.note.id) },
                        onToggleFavourite = { onToggleFavourite(item.note) },
                        onShareClick = { handleShareNote(item.note) },
                        onDeleteClick = { pendingDeleteNote = item.note },
                      )
                    }
                  }
                }
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize().widthIn(max = maxContentWidth).testTag("home_list_content"),
              contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item(key = "header") {
                HomeTopHeader(
                  onCreateNoteClick = onCreateNoteClick,
                  onOpenSettings = onOpenSettings,
                )
              }
              item(key = "daily_affirmation_section") {
                CollapsibleAffirmationHeader(
                  affirmation = uiState.featuredAffirmation,
                  subtitle = affirmationScheduleSubtitle,
                  collapsed = affirmationScheduleConfig.headerCollapsed,
                  headerCoverPath = affirmationScheduleConfig.headerCoverPath,
                  headerTextColorArgb = affirmationScheduleConfig.headerTextColorArgb,
                  onToggleCollapse = onToggleAffirmationHeaderCollapse,
                  onToggleFavourite = onToggleFavourite,
                  onShuffle = onShuffleFeaturedAffirmation,
                  onOpenAffirmation = { onNoteClick(it.id) },
                  onOpenAffirmationsScreen = onOpenAffirmations,
                  onPickCover = { showHeaderCoverPicker = true },
                  onRemoveCover = {
                    onSetAffirmationHeaderCover(null, affirmationScheduleConfig.headerTextColorArgb)
                  },
                  onAdjustTextColor = { showHeaderTextColorDialog = true },
                )
              }
              item(key = "search_and_filters") {
                SearchAndFiltersSection(
                  searchQuery = uiState.searchQuery,
                  selectedFilter = uiState.selectedFilter,
                  availableFilters = uiState.availableFilters,
                  onSearchQueryChange = onSearchQueryChange,
                  onFilterSelected = onFilterSelected,
                )
              }
              item(key = "content_toolbar") {
                ContentControlsRow(
                  selectedFilter = uiState.selectedFilter,
                  sortOrder = uiState.sortOrder,
                  viewMode = uiState.viewMode,
                  onSortOrderSelected = onSortOrderSelected,
                  onToggleViewMode = onToggleViewMode,
                  onOpenJournalLibrary = onOpenJournalLibrary,
                )
              }
              if (uiState.items.isEmpty()) {
                item(key = "empty_state") {
                  NotesEmptyState(
                    selectedFilter = uiState.selectedFilter,
                    isSearching = uiState.searchQuery.isNotBlank(),
                    onOpenJournalLibrary = onOpenJournalLibrary,
                  )
                }
              } else {
                items(items = uiState.items, key = { it.stableKey }) { item ->
                  when (item) {
                    is HomeContentItem.NoteItem -> {
                      NoteCard(
                        note = item.note,
                        isLockedPreview = item.isLockedPreview,
                        onClick = { onNoteClick(item.note.id) },
                        onToggleFavourite = { onToggleFavourite(item.note) },
                        onShareClick = { handleShareNote(item.note) },
                        onWallpaperClick =
                          if (!item.isLockedPreview && !item.note.isProtected) {
                            { wallpaperDialogNoteId = item.note.id }
                          } else null,
                        onDeleteClick = { pendingDeleteNote = item.note },
                        onToggleLockClick = { onToggleNoteLockClick(item.note) },
                      )
                    }
                    is HomeContentItem.JournalItem -> {
                      HomeJournalListCard(
                        item = item,
                        onClick = { onJournalClick(item.journal.id) },
                        onToggleFavourite = { onToggleJournalFavourite(item.journal) },
                        onRename = {
                          renameJournalInput = item.displayTitle
                          renamingJournalItem = item
                        },
                        onChangeCover = { coverDialogJournalId = item.journal.id },
                        onChangeSpineColor = { spineColorDialogJournalId = item.journal.id },
                        onRandomizeSpineColor = { onRandomizeJournalSpineColor(item.journal.id) },
                        onDelete = { pendingDeleteJournal = item },
                        onToggleLock = { onToggleJournalLockClick(item.journal) },
                      )
                    }
                    is HomeContentItem.AffirmationItem -> {
                      HomeAffirmationListCard(
                        item = item,
                        onClick = { onNoteClick(item.note.id) },
                        onToggleFavourite = { onToggleFavourite(item.note) },
                        onShareClick = { handleShareNote(item.note) },
                        onDeleteClick = { pendingDeleteNote = item.note },
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (fabMenuExpanded) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.28f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { fabMenuExpanded = false },
              )
              .testTag("fab_menu_scrim")
        )
      }
    }
  }
}

@Composable
private fun HomeTopHeader(
  onCreateNoteClick: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.welcoming_heading),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("welcoming_heading"),
      )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onCreateNoteClick,
        modifier =
          Modifier.minimumInteractiveComponentSize().testTag("quick_create_note_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.EditNote,
          contentDescription = stringResource(R.string.action_create_note),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("main_settings_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.nav_settings),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun SearchAndFiltersSection(
  searchQuery: String,
  selectedFilter: NoteFilter,
  availableFilters: List<NoteFilter>,
  onSearchQueryChange: (String) -> Unit,
  onFilterSelected: (NoteFilter) -> Unit,
) {
  val chipColors =
    FilterChipDefaults.filterChipColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

  val searchPlaceholder =
    when (selectedFilter) {
      NoteFilter.ALL -> stringResource(R.string.search_all_placeholder)
      NoteFilter.NOTES -> stringResource(R.string.search_notes_placeholder)
      NoteFilter.JOURNALS -> stringResource(R.string.search_journals_placeholder)
      NoteFilter.FAVOURITES -> stringResource(R.string.search_favourites_placeholder)
      NoteFilter.AFFIRMATIONS -> stringResource(R.string.search_affirmations_placeholder)
    }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Left-aligned compact search bar occupying ~82% of available content width
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier =
          Modifier.fillMaxWidth(0.82f)
            .heightIn(min = 48.dp)
            .testTag("search_bar_container"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (searchQuery.isEmpty()) {
              Text(
                text = searchPlaceholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            BasicTextField(
              value = searchQuery,
              onValueChange = onSearchQueryChange,
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  color = MaterialTheme.colorScheme.onSurface
                ),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              modifier = Modifier.fillMaxWidth().testTag("search_notes_input"),
            )
          }
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchQueryChange("") },
              modifier = Modifier.size(40.dp).testTag("clear_search_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    // Exact required order: All | Notes | Journals | Favourites | Affirmations
    val orderedFilters =
      listOf(
        Triple(NoteFilter.ALL, stringResource(R.string.filter_all), "filter_chip_all"),
        Triple(NoteFilter.NOTES, stringResource(R.string.filter_notes), "filter_chip_notes"),
        Triple(
          NoteFilter.JOURNALS,
          stringResource(R.string.filter_journals),
          "filter_chip_journals",
        ),
        Triple(
          NoteFilter.FAVOURITES,
          stringResource(R.string.filter_favourites),
          "filter_chip_favourites",
        ),
        Triple(
          NoteFilter.AFFIRMATIONS,
          stringResource(R.string.filter_affirmations),
          "filter_chip_affirmations",
        ),
      )
        .filter { (filter, _, _) -> filter in availableFilters }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      orderedFilters.forEach { (filter, label, tag) ->
        val selected = selectedFilter == filter
        FilterChip(
          selected = selected,
          onClick = { onFilterSelected(filter) },
          label = { Text(label) },
          colors = chipColors,
          border =
            FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = selected,
              borderColor = MaterialTheme.colorScheme.outlineVariant,
              selectedBorderColor = MaterialTheme.colorScheme.primary,
            ),
          modifier = Modifier.testTag(tag),
        )
      }
    }
  }
}

@Composable
private fun ContentControlsRow(
  selectedFilter: NoteFilter,
  sortOrder: HomeSortOrder,
  viewMode: JournalLibraryViewMode,
  onSortOrderSelected: (HomeSortOrder) -> Unit,
  onToggleViewMode: () -> Unit,
  onOpenJournalLibrary: () -> Unit,
) {
  var showSortMenu by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clickable { showSortMenu = true }
              .testTag("home_sort_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Sort,
              contentDescription = "Sort order",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (sortOrder == HomeSortOrder.NEWEST_FIRST) "Newest First"
                else "Alphabetical (A–Z)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
              imageVector = Icons.Rounded.ArrowDropDown,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
        }

        DropdownMenu(
          expanded = showSortMenu,
          onDismissRequest = { showSortMenu = false },
          modifier = Modifier.testTag("home_sort_menu"),
        ) {
          DropdownMenuItem(
            text = { Text("Newest First") },
            trailingIcon = {
              if (sortOrder == HomeSortOrder.NEWEST_FIRST) {
                Icon(imageVector = Icons.Rounded.Check, contentDescription = null)
              }
            },
            onClick = {
              showSortMenu = false
              onSortOrderSelected(HomeSortOrder.NEWEST_FIRST)
            },
            modifier = Modifier.testTag("home_sort_option_newest"),
          )
          DropdownMenuItem(
            text = { Text("Alphabetical (A–Z)") },
            trailingIcon = {
              if (sortOrder == HomeSortOrder.ALPHABETICAL) {
                Icon(imageVector = Icons.Rounded.Check, contentDescription = null)
              }
            },
            onClick = {
              showSortMenu = false
              onSortOrderSelected(HomeSortOrder.ALPHABETICAL)
            },
            modifier = Modifier.testTag("home_sort_option_alphabetical"),
          )
        }
      }

      if (selectedFilter == NoteFilter.JOURNALS) {
        TextButton(
          onClick = onOpenJournalLibrary,
          modifier = Modifier.testTag("home_open_journal_library_button"),
        ) {
          Text(
            text = "Journal Shelf",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    val isGrid = viewMode == JournalLibraryViewMode.GRID
    IconButton(
      onClick = onToggleViewMode,
      modifier =
        Modifier.minimumInteractiveComponentSize().testTag("home_view_mode_toggle"),
    ) {
      Icon(
        imageVector =
          if (isGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
        contentDescription = if (isGrid) "Switch to list view" else "Switch to grid view",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ExpandableMenuTile(
  label: String,
  icon: ImageVector,
  targetWidth: Dp,
  testTag: String,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier.minimumInteractiveComponentSize().clickable(onClick = onClick),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      shadowElevation = 3.dp,
      modifier =
        Modifier.width(targetWidth)
          .height(36.dp)
          .clickable(onClick = onClick)
          .testTag(testTag),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun DailyAffirmationSection(
  note: NoteEntity?,
  onClick: () -> Unit,
  onViewAllClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("daily_affirmation_section"),
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Spa,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "DAILY AFFIRMATION",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        TextButton(
          onClick = onViewAllClick,
          modifier = Modifier.testTag("open_affirmations_button"),
        ) {
          Text(
            text = "Affirmations",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          note?.let { it.content.ifBlank { it.title } }?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.widget_default_affirmation),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun NotesEmptyState(
  selectedFilter: NoteFilter,
  isSearching: Boolean,
  onOpenJournalLibrary: () -> Unit,
) {
  val icon =
    if (isSearching) {
      Icons.Rounded.Search
    } else {
      when (selectedFilter) {
        NoteFilter.ALL -> Icons.Outlined.Description
        NoteFilter.NOTES -> Icons.Outlined.Description
        NoteFilter.JOURNALS -> Icons.Outlined.Book
        NoteFilter.FAVOURITES -> Icons.Rounded.StarBorder
        NoteFilter.AFFIRMATIONS -> Icons.Rounded.Spa
      }
    }

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .padding(vertical = 20.dp, horizontal = 16.dp)
        .testTag("home_empty_state"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.size(40.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text =
        if (isSearching) {
          stringResource(R.string.empty_search_title)
        } else {
          when (selectedFilter) {
            NoteFilter.ALL -> stringResource(R.string.empty_all_title)
            NoteFilter.NOTES -> stringResource(R.string.empty_notes_title)
            NoteFilter.JOURNALS -> "No journals yet"
            NoteFilter.FAVOURITES -> "No favourites yet"
            NoteFilter.AFFIRMATIONS -> "No saved affirmations yet"
          }
        },
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text =
        if (isSearching) {
          stringResource(R.string.empty_search_subtitle)
        } else {
          when (selectedFilter) {
            NoteFilter.ALL -> stringResource(R.string.empty_all_subtitle)
            NoteFilter.NOTES -> stringResource(R.string.empty_notes_subtitle)
            NoteFilter.JOURNALS -> "Open Journal Shelf or tap + to start a written or audio journal."
            NoteFilter.FAVOURITES -> "Star notes, journals, or affirmations to collect your favourites here."
            NoteFilter.AFFIRMATIONS -> "Save affirmations from your reflections or tap + to create one."
          }
        },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (!isSearching && selectedFilter == NoteFilter.JOURNALS) {
      Spacer(modifier = Modifier.height(8.dp))
      TextButton(onClick = onOpenJournalLibrary) {
        Text("Open Journal Shelf")
      }
    }
  }
}
