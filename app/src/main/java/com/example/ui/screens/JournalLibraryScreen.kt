package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.RecorderSnapshot
import com.example.data.local.JournalEntity
import com.example.data.preferences.JournalLibraryViewMode
import com.example.ui.components.AudioRecordingDialog
import com.example.ui.components.JournalCoverPickerDialog
import com.example.ui.components.JournalSpineColorDialog
import com.example.ui.components.LockedNotebookOverlay
import com.example.ui.components.MiniatureDiaryBookCover
import com.example.ui.components.MiniatureDiaryGridFrame
import com.example.ui.components.rememberAudioPermissionController
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.JournalLibraryItem
import com.example.ui.viewmodel.JournalLibraryUiState
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalLibraryScreen(
  uiState: JournalLibraryUiState,
  onOpenJournal: (Long) -> Unit,
  onCreateJournal: (String) -> Unit,
  onRenameJournal: (Long, String) -> Unit,
  onDeleteJournal: (JournalLibraryItem) -> Unit,
  onToggleFavourite: (JournalLibraryItem) -> Unit = {},
  onToggleViewMode: () -> Unit = {},
  onImportCoverUri: (Long, Uri) -> Unit = { _, _ -> },
  onApplyCuratedCover: (Long, String) -> Unit = { _, _ -> },
  onRemoveCover: (Long) -> Unit = {},
  onSetSpineColor: (Long, Int) -> Unit = { _, _ -> },
  onRandomizeSpineColor: (Long) -> Unit = {},
  onUndoDelete: (Long?) -> Unit = {},
  onNavigateBack: () -> Unit,
  onErrorDismissed: () -> Unit = {},
  recorderSnapshot: RecorderSnapshot = RecorderSnapshot(),
  onStartAudioJournalRecording: () -> Unit = {},
  onPauseAudioJournalRecording: () -> Unit = {},
  onResumeAudioJournalRecording: () -> Unit = {},
  onStopAndSaveAudioJournal: (String) -> Unit = {},
  onCancelAudioJournalRecording: () -> Unit = {},
  onHostStop: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current

  var fabMenuExpanded by remember { mutableStateOf(false) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var newJournalName by remember { mutableStateOf("") }
  var showCreateAudioNameDialog by remember { mutableStateOf(false) }
  var audioJournalName by remember { mutableStateOf("") }
  var pendingAudioJournalTitle by remember { mutableStateOf<String?>(null) }
  var activeAudioJournalTitle by remember { mutableStateOf<String?>(null) }
  var renamingItem by remember { mutableStateOf<JournalLibraryItem?>(null) }
  var renameText by remember { mutableStateOf("") }
  var deletingItem by remember { mutableStateOf<JournalLibraryItem?>(null) }
  var coverDialogJournalId by remember { mutableStateOf<Long?>(null) }
  var spineColorDialogJournalId by remember { mutableStateOf<Long?>(null) }
  var pendingCoverPickerJournalId by remember { mutableStateOf<Long?>(null) }
  var pendingGalleryCoverPreview by remember { mutableStateOf<Pair<Long, Uri>?>(null) }

  val handlePickedCoverUri: (Uri?) -> Unit = { uri ->
    val targetJournalId = pendingCoverPickerJournalId
    pendingCoverPickerJournalId = null
    if (uri != null && targetJournalId != null) {
      pendingGalleryCoverPreview = targetJournalId to uri
    }
  }

  val coverPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = handlePickedCoverUri,
    )

  val fallbackCoverPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = handlePickedCoverUri,
    )

  val launchCoverPickerFor: (Long) -> Unit = { journalId ->
    pendingCoverPickerJournalId = journalId
    try {
      coverPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackCoverPickerLauncher.launch(arrayOf("image/*")) }
        .onFailure { pendingCoverPickerJournalId = null }
    }
  }

  BackHandler {
    if (fabMenuExpanded) {
      fabMenuExpanded = false
    } else {
      onNavigateBack()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) {
        onHostStop()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val audioPermissionController =
    rememberAudioPermissionController(
      onGranted = {
        val pendingTitle = pendingAudioJournalTitle ?: return@rememberAudioPermissionController
        pendingAudioJournalTitle = null
        activeAudioJournalTitle = pendingTitle
        onStartAudioJournalRecording()
      },
      onDenied = { permanentlyDenied ->
        pendingAudioJournalTitle = null
        if (!permanentlyDenied) {
          scope.launch {
            snackbarHostState.showSnackbar("Microphone permission is needed for audio journals.")
          }
        }
      },
    )

  val fabRotation by
    animateFloatAsState(
      targetValue = if (fabMenuExpanded) 45f else 0f,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "journal_fab_rotation",
    )

  val activeUndoEvent = uiState.activeUndoEvent
  LaunchedEffect(activeUndoEvent?.token) {
    val event = activeUndoEvent
    if (event != null) {
      snackbarHostState.currentSnackbarData?.dismiss()
      val res =
        snackbarHostState.showSnackbar(
          message = "Journal deleted",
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

  LaunchedEffect(uiState.errorMessage) {
    val msg = uiState.errorMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onErrorDismissed()
    }
  }

  if (showCreateDialog) {
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      title = { Text("Create Text Journal") },
      text = {
        OutlinedTextField(
          value = newJournalName,
          onValueChange = { newJournalName = it },
          label = { Text("Journal name") },
          placeholder = { Text("e.g. My School Journal") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("create_journal_name_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val title = newJournalName.trim().ifBlank { "My Journal" }
            showCreateDialog = false
            newJournalName = ""
            onCreateJournal(title)
          },
          modifier = Modifier.testTag("create_journal_confirm_button"),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showCreateAudioNameDialog) {
    AlertDialog(
      onDismissRequest = { showCreateAudioNameDialog = false },
      title = { Text("New Audio Journal") },
      text = {
        OutlinedTextField(
          value = audioJournalName,
          onValueChange = { audioJournalName = it },
          label = { Text("Audio journal name") },
          placeholder = { Text("e.g. Evening Voice Notes") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("create_audio_journal_name_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val title = audioJournalName.trim().ifBlank { "Audio Journal" }
            showCreateAudioNameDialog = false
            audioJournalName = ""
            pendingAudioJournalTitle = title
            audioPermissionController.requestAudioPermission()
          },
          modifier = Modifier.testTag("create_audio_journal_continue_button"),
        ) {
          Text("Record")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showCreateAudioNameDialog = false
            audioJournalName = ""
          }
        ) {
          Text("Cancel")
        }
      },
    )
  }

  activeAudioJournalTitle?.let { title ->
    AudioRecordingDialog(
      title = title,
      snapshot = recorderSnapshot,
      onStart = onStartAudioJournalRecording,
      onPause = onPauseAudioJournalRecording,
      onResume = onResumeAudioJournalRecording,
      onStopAndSave = {
        onStopAndSaveAudioJournal(title)
        activeAudioJournalTitle = null
      },
      onConfirmCancel = {
        onCancelAudioJournalRecording()
        activeAudioJournalTitle = null
      },
    )
  }

  renamingItem?.let { item ->
    AlertDialog(
      onDismissRequest = { renamingItem = null },
      title = { Text("Rename Journal") },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          label = { Text("Journal name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_journal_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameJournal(item.id, renameText)
            renamingItem = null
          },
          modifier = Modifier.testTag("rename_journal_confirm_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingItem = null }) { Text("Cancel") }
      },
    )
  }

  deletingItem?.let { item ->
    AlertDialog(
      onDismissRequest = { deletingItem = null },
      title = { Text("Delete journal?") },
      text = {
        Text(
          "\"${item.displayTitle}\" and all ${item.pageCount} page(s) inside it will be deleted. You can undo within 5 seconds."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteJournal(item)
            deletingItem = null
          },
          modifier = Modifier.testTag("confirm_delete_journal_button"),
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingItem = null }) { Text("Cancel") }
      },
    )
  }

  coverDialogJournalId?.let { targetId ->
    uiState.journals.firstOrNull { it.id == targetId }?.let { liveItem ->
      JournalCoverPickerDialog(
        journalTitle = liveItem.displayTitle,
        coverImagePath = liveItem.coverImagePath,
        spineColorArgb = liveItem.spineColorArgb,
        onChooseOrReplaceCover = {
          coverDialogJournalId = null
          launchCoverPickerFor(liveItem.id)
        },
        onSelectCuratedCover = { assetUri ->
          coverDialogJournalId = null
          onApplyCuratedCover(liveItem.id, assetUri)
        },
        onOpenSpineCustomizer = {
          coverDialogJournalId = null
          spineColorDialogJournalId = liveItem.id
        },
        onRemoveCover = {
          coverDialogJournalId = null
          onRemoveCover(liveItem.id)
        },
        onDismiss = { coverDialogJournalId = null },
      )
    }
  }

  pendingGalleryCoverPreview?.let { (targetId, pickedUri) ->
    val liveItem = uiState.journals.firstOrNull { it.id == targetId }
    if (liveItem != null) {
      com.example.ui.components.GalleryCoverConfirmDialog(
        journalTitle = liveItem.displayTitle,
        imageUri = pickedUri,
        spineColorArgb = liveItem.spineColorArgb,
        onConfirmApply = {
          pendingGalleryCoverPreview = null
          onImportCoverUri(targetId, pickedUri)
        },
        onDismiss = { pendingGalleryCoverPreview = null },
      )
    } else {
      pendingGalleryCoverPreview = null
    }
  }

  spineColorDialogJournalId?.let { targetId ->
    uiState.journals.firstOrNull { it.id == targetId }?.let { liveItem ->
      JournalSpineColorDialog(
        journalTitle = liveItem.displayTitle,
        currentColorArgb = liveItem.spineColorArgb,
        coverImagePath = liveItem.coverImagePath,
        isProtectedLocked = liveItem.isLockedPreview,
        onSelectColor = { argb -> onSetSpineColor(liveItem.id, argb) },
        onRandomizeColor = { onRandomizeSpineColor(liveItem.id) },
        onDismiss = { spineColorDialogJournalId = null },
      )
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ),
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("journal_library_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Text(
            text = stringResource(R.string.journal_library_title),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        actions = {
          val isGrid = uiState.viewMode == JournalLibraryViewMode.GRID
          IconButton(
            onClick = onToggleViewMode,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("journal_library_view_toggle"),
          ) {
            Icon(
              imageVector =
                if (isGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
              contentDescription =
                if (isGrid) "Switch to list view" else "Switch to grid view",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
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
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(1f, 1f),
              ),
          exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }) + scaleOut(),
        ) {
          Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("journal_fab_menu"),
          ) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
              tonalElevation = 4.dp,
              shadowElevation = 4.dp,
              modifier =
                Modifier.width(152.dp)
                  .minimumInteractiveComponentSize()
                  .clickable {
                    fabMenuExpanded = false
                    audioJournalName = ""
                    showCreateAudioNameDialog = true
                  }
                  .testTag("journal_fab_record_option"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Mic,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = stringResource(R.string.journal_type_record),
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              tonalElevation = 2.dp,
              shadowElevation = 2.dp,
              modifier =
                Modifier.width(120.dp)
                  .minimumInteractiveComponentSize()
                  .clickable {
                    fabMenuExpanded = false
                    newJournalName = ""
                    showCreateDialog = true
                  }
                  .testTag("journal_fab_text_option"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Edit,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(17.dp),
                )
                Text(
                  text = stringResource(R.string.journal_type_text),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }

        FloatingActionButton(
          onClick = { fabMenuExpanded = !fabMenuExpanded },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("new_journal_fab"),
        ) {
          Icon(
            imageVector = if (fabMenuExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
            contentDescription = "Create new journal",
            modifier = Modifier.rotate(if (fabMenuExpanded) 0f else fabRotation),
          )
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val lastItem =
        uiState.lastOpenedJournalId?.let { id -> uiState.journals.firstOrNull { it.id == id } }

      if (uiState.viewMode == JournalLibraryViewMode.GRID) {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 124.dp),
          modifier = Modifier.fillMaxSize().widthIn(max = 760.dp).testTag("journal_library_grid"),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          if (lastItem != null) {
            item(key = "resume_journal", span = { GridItemSpan(maxLineSpan) }) {
              ResumeLastJournalCard(
                lastItem = lastItem,
                onClick = { onOpenJournal(lastItem.id) },
              )
            }
          }

          if (uiState.journals.isEmpty()) {
            item(key = "journal_empty", span = { GridItemSpan(maxLineSpan) }) {
              JournalEmptyShelf()
            }
          } else {
            gridItems(items = uiState.journals, key = { it.id }) { item ->
              JournalGridBookCard(
                item = item,
                onOpen = { onOpenJournal(item.id) },
                onToggleFavourite = { onToggleFavourite(item) },
                onRename = {
                  renameText = item.displayTitle
                  renamingItem = item
                },
                onChangeCover = { coverDialogJournalId = item.id },
                onChangeSpineColor = { spineColorDialogJournalId = item.id },
                onRandomizeSpineColor = { onRandomizeSpineColor(item.id) },
                onDelete = { deletingItem = item },
              )
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("journal_library_list"),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          if (lastItem != null) {
            item(key = "resume_journal") {
              ResumeLastJournalCard(
                lastItem = lastItem,
                onClick = { onOpenJournal(lastItem.id) },
              )
            }
          }

          if (uiState.journals.isEmpty()) {
            item(key = "journal_empty") {
              JournalEmptyShelf()
            }
          } else {
            items(items = uiState.journals, key = { it.id }) { item ->
              JournalLibraryCard(
                item = item,
                onOpen = { onOpenJournal(item.id) },
                onToggleFavourite = { onToggleFavourite(item) },
                onRename = {
                  renameText = item.displayTitle
                  renamingItem = item
                },
                onChangeCover = { coverDialogJournalId = item.id },
                onChangeSpineColor = { spineColorDialogJournalId = item.id },
                onRandomizeSpineColor = { onRandomizeSpineColor(item.id) },
                onDelete = { deletingItem = item },
              )
            }
          }
        }
      }

      if (fabMenuExpanded) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.24f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {
                fabMenuExpanded = false
              }
              .testTag("journal_fab_scrim")
        )
      }
    }
  }
}

@Composable
private fun ResumeLastJournalCard(
  lastItem: JournalLibraryItem,
  onClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("resume_last_journal_card"),
  ) {
    Row(
      modifier = Modifier.padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = "CONTINUE WRITING",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = lastItem.displayTitle,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = "Resume",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
private fun JournalEmptyShelf() {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = Icons.Outlined.Book,
      contentDescription = null,
      modifier = Modifier.size(48.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = "Your shelf is open",
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Tap + to record an audio journal or start a written journal.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun JournalLibraryCard(
  item: JournalLibraryItem,
  onOpen: () -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  val isLockedPreview = item.isLockedPreview
  var showOverflowMenu by remember { mutableStateOf(false) }
  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAverageArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(item.id, item.coverImagePath, isLockedPreview) {
    val path = item.coverImagePath
    val loaded =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
    coverBitmap = loaded
    coverAverageArgb = LocalImageStorageHelper.sampleAverageColorArgb(loaded)
  }

  val formattedDate =
    remember(item.updatedAt) {
      DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.updatedAt))
    }

  val isAudioJournal =
    !isLockedPreview && item.journalType == JournalEntity.JOURNAL_TYPE_AUDIO

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).testTag("journal_card_${item.id}"),
  ) {
    Row(
      modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 6.dp, bottom = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val defaultCoverBg =
        if (isAudioJournal) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh
      val isLightCover =
        if (coverAverageArgb != null) {
          LocalImageStorageHelper.relativeLuminanceOfArgb(coverAverageArgb!!) > 0.50f
        } else {
          defaultCoverBg.luminance() > 0.50f
        }
      MiniatureDiaryBookCover(
        spineColor = Color(item.spineColorArgb),
        coverBackground = defaultCoverBg,
        spineWidth = 10.dp,
        coverAverageArgb = coverAverageArgb,
        modifier = Modifier.size(width = 58.dp, height = 78.dp),
      ) {
        val bmp = coverBitmap
        if (bmp != null) {
          Image(
            bitmap = bmp,
            contentDescription =
              if (isLockedPreview) "Locked journal cover" else "Journal cover",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().testTag("journal_list_cover_image_${item.id}"),
          )
        } else if (!isLockedPreview) {
          Icon(
            imageVector =
              if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
            contentDescription = null,
            tint =
              if (isAudioJournal) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (isLockedPreview) {
          LockedNotebookOverlay(
            isLightCover = isLightCover,
            hasCoverImage = bmp != null,
            fontSize = 8.sp,
            letterSpacing = 0.8.sp,
            modifier = Modifier.testTag("journal_list_protected_overlay_${item.id}"),
            badgeModifier = Modifier.testTag("journal_lock_badge_${item.id}"),
          )
        }
      }

      Spacer(modifier = Modifier.width(16.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (isAudioJournal) "AUDIO JOURNAL" else "MY JOURNAL",
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isAudioJournal) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary,
          modifier =
            if (isAudioJournal) Modifier.testTag("audio_journal_badge_${item.id}") else Modifier,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = item.displayTitle,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val recordingPart =
          if (!isLockedPreview && item.audioCount > 0) {
            " • ${item.audioCount} recording${if (item.audioCount == 1) "" else "s"}"
          } else ""
        Text(
          text =
            "${item.pageCount} page${if (item.pageCount == 1) "" else "s"}$recordingPart • $formattedDate",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(
        onClick = onToggleFavourite,
        modifier =
          Modifier.minimumInteractiveComponentSize().testTag("journal_favourite_toggle_${item.id}"),
      ) {
        Icon(
          imageVector = if (item.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
          contentDescription = stringResource(R.string.action_favourite),
          tint =
            if (item.isFavourite) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      JournalOverflowMenuButton(
        item = item,
        expanded = showOverflowMenu,
        onExpandedChange = { showOverflowMenu = it },
        onToggleFavourite = onToggleFavourite,
        onRename = onRename,
        onChangeCover = onChangeCover,
        onChangeSpineColor = onChangeSpineColor,
        onRandomizeSpineColor = onRandomizeSpineColor,
        onDelete = onDelete,
      )
    }
  }
}

@Composable
private fun JournalGridBookCard(
  item: JournalLibraryItem,
  onOpen: () -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  val isLockedPreview = item.isLockedPreview
  var showOverflowMenu by remember { mutableStateOf(false) }
  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAverageArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(item.id, item.coverImagePath, isLockedPreview) {
    val path = item.coverImagePath
    val loaded =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
    coverBitmap = loaded
    coverAverageArgb = LocalImageStorageHelper.sampleAverageColorArgb(loaded)
  }

  val isAudioJournal =
    !isLockedPreview && item.journalType == JournalEntity.JOURNAL_TYPE_AUDIO
  val defaultBrush =
    if (isAudioJournal) {
      Brush.verticalGradient(
        listOf(
          MaterialTheme.colorScheme.secondaryContainer,
          MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
        )
      )
    } else {
      Brush.verticalGradient(
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        )
      )
    }
  val isLightCover =
    if (coverAverageArgb != null) {
      LocalImageStorageHelper.relativeLuminanceOfArgb(coverAverageArgb!!) > 0.50f
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.50f
    }
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onOpen)
        .testTag("journal_grid_card_${item.id}")
  ) {
    MiniatureDiaryGridFrame(
      spineColor = Color(item.spineColorArgb),
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      spineWidth = 14.dp,
      spineModifier = Modifier.testTag("journal_grid_spine_${item.id}"),
      coverAverageArgb = coverAverageArgb,
      modifier = Modifier.fillMaxWidth().aspectRatio(0.72f),
    ) {
      val bmp = coverBitmap
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription =
            if (isLockedPreview) "Locked journal cover" else "Journal cover",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().testTag("journal_grid_cover_image_${item.id}"),
        )
      } else {
        Box(
          modifier = Modifier.fillMaxSize().background(defaultBrush),
          contentAlignment = Alignment.Center,
        ) {
          if (!isLockedPreview) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 10.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector =
                      if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
                    contentDescription = null,
                    tint =
                      if (isAudioJournal) MaterialTheme.colorScheme.secondary
                      else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
              Text(
                text = if (isAudioJournal) "AUDIO" else "JOURNAL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      if (isLockedPreview) {
        LockedNotebookOverlay(
          isLightCover = isLightCover,
          hasCoverImage = bmp != null,
          fontSize = 11.sp,
          letterSpacing = 1.6.sp,
          modifier = Modifier.testTag("journal_grid_protected_overlay_${item.id}"),
          badgeModifier = Modifier.testTag("journal_lock_badge_${item.id}"),
        )
      }

      if (item.isFavourite) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
          modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = "Favourite journal",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(4.dp).size(14.dp),
          )
        }
      }

      Box(modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
          modifier = Modifier.padding(4.dp),
        ) {
          JournalOverflowMenuButton(
            item = item,
            expanded = showOverflowMenu,
            onExpandedChange = { showOverflowMenu = it },
            onToggleFavourite = onToggleFavourite,
            onRename = onRename,
            onChangeCover = onChangeCover,
            onChangeSpineColor = onChangeSpineColor,
            onRandomizeSpineColor = onRandomizeSpineColor,
            onDelete = onDelete,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = item.displayTitle,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 2.dp),
    )

    val recordingPart =
      if (!isLockedPreview && item.audioCount > 0) {
        " • ${item.audioCount} audio"
      } else ""
    Text(
      text = "${item.pageCount} page${if (item.pageCount == 1) "" else "s"}$recordingPart",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 2.dp),
    )
  }
}

@Composable
private fun JournalOverflowMenuButton(
  item: JournalLibraryItem,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
) {
  Box {
    IconButton(
      onClick = { onExpandedChange(true) },
      modifier = Modifier.minimumInteractiveComponentSize().testTag("journal_more_${item.id}"),
    ) {
      Icon(
        imageVector = Icons.Rounded.MoreVert,
        contentDescription = stringResource(R.string.action_more_options),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { onExpandedChange(false) },
      modifier = Modifier.testTag("journal_more_menu_${item.id}"),
    ) {
      DropdownMenuItem(
        text = { Text(if (item.isFavourite) "Remove Favourite" else "Add to Favourites") },
        leadingIcon = {
          Icon(
            imageVector = if (item.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = null,
            tint =
              if (item.isFavourite) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        onClick = {
          onExpandedChange(false)
          onToggleFavourite()
        },
        modifier = Modifier.testTag("journal_menu_favourite_${item.id}"),
      )
      if (!item.isProtected) {
        DropdownMenuItem(
          text = { Text("Edit name", maxLines = 2, softWrap = true) },
          leadingIcon = { Icon(imageVector = Icons.Outlined.Edit, contentDescription = null) },
          onClick = {
            onExpandedChange(false)
            onRename()
          },
          modifier = Modifier.testTag("journal_menu_rename_${item.id}"),
        )
        DropdownMenuItem(
          text = {
            Text(
              if (item.coverImagePath.isNullOrBlank()) "Add Cover" else "Replace Cover",
              maxLines = 2,
              softWrap = true,
            )
          },
          leadingIcon = { Icon(imageVector = Icons.Outlined.Image, contentDescription = null) },
          onClick = {
            onExpandedChange(false)
            onChangeCover()
          },
          modifier = Modifier.testTag("journal_menu_cover_${item.id}"),
        )
      }
      DropdownMenuItem(
        text = { Text("Accent Colour", maxLines = 2, softWrap = true) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Palette, contentDescription = null) },
        onClick = {
          onExpandedChange(false)
          onChangeSpineColor()
        },
        modifier = Modifier.testTag("journal_menu_spine_color_${item.id}"),
      )
      DropdownMenuItem(
        text = { Text("Randomize", maxLines = 2, softWrap = true) },
        leadingIcon = { Icon(imageVector = Icons.Rounded.Shuffle, contentDescription = null) },
        onClick = {
          onExpandedChange(false)
          onRandomizeSpineColor()
        },
        modifier = Modifier.testTag("journal_menu_randomize_${item.id}"),
      )
      DropdownMenuItem(
        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        onClick = {
          onExpandedChange(false)
          onDelete()
        },
        modifier = Modifier.testTag("journal_menu_delete_${item.id}"),
      )
    }
  }
}
