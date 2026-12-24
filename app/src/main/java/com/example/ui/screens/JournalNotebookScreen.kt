package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.PlaybackSnapshot
import com.example.audio.RecorderSnapshot
import com.example.data.repository.AudioAttachmentDisplayModel
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCipherInitResult
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.components.AudioAttachmentsSection
import com.example.ui.components.AudioRecordingDialog
import com.example.ui.components.JournalCoverPickerDialog
import com.example.ui.components.JournalSpineColorDialog
import com.example.ui.components.rememberAudioPermissionController
import com.example.ui.journal.AndroidSystemSpellCheckerClient
import com.example.ui.journal.AndroidWritingLocaleProvider
import com.example.ui.journal.AutoCapitalizeHelper
import com.example.ui.journal.AutoListFormatter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.components.CoverRegionLuminance
import com.example.ui.components.CoverSystemBarsEffect
import com.example.ui.components.NotebookWritingSurfaceContainer
import com.example.ui.journal.JournalFeedbackTextField
import com.example.ui.journal.JournalWritingFeedbackEngine
import com.example.ui.journal.JournalWritingSuggestionsBar
import com.example.ui.journal.WritingIssueSpan
import com.example.ui.security.ChangeAuthMethodDialog
import com.example.ui.security.ProtectionManageDialog
import com.example.ui.security.ProtectionSetupDialog
import com.example.ui.security.SecurityDisclosureDialog
import com.example.ui.security.SecurityRecoveryDialog
import com.example.ui.security.SecurityUnlockGate
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.JournalAudioRecordTarget
import com.example.ui.viewmodel.JournalNotebookUiState
import com.example.ui.viewmodel.SaveStatus
import java.text.DateFormat
import java.util.Date
import javax.crypto.Cipher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JournalNotebookScreen(
  uiState: JournalNotebookUiState,
  securityManager: ProtectedContentSecurityManager,
  onPageTitleChange: (String) -> Unit,
  onPageContentChange: (String) -> Unit,
  onPreviousPage: () -> Unit,
  onNextPage: () -> Unit,
  onSelectPage: (Int) -> Unit,
  onCreateNewPage: () -> Unit,
  onRenameJournal: (String) -> Unit,
  onUpdateCoverImage: (String?) -> Unit,
  onFlushSaveAsync: () -> Unit,
  onUnlockWithCredential: (String) -> Unit,
  onPrepareBiometricUnlockCipher: suspend () -> BiometricCipherInitResult,
  onUnlockWithBiometricCipher: (Cipher) -> Unit,
  onPrepareBiometricEnrollCipher: suspend () -> BiometricCipherInitResult,
  onProtectJournal: (PrimaryAuthMethod, String, Cipher?, Boolean) -> Unit,
  onLockNow: () -> Unit,
  onEnableBiometricAfterUnlock: (Cipher, Boolean) -> Unit,
  onDisableBiometric: () -> Unit,
  onChangeAuthMethod: (String, PrimaryAuthMethod, String, (Result<Unit>) -> Unit) -> Unit,
  onRemoveProtection: () -> Unit,
  onNavigateBack: () -> Unit,
  onErrorDismissed: () -> Unit,
  modifier: Modifier = Modifier,
  onProtectJournalWithRecovery:
    (PrimaryAuthMethod, String, Cipher?, Boolean, String?, (Result<Unit>) -> Unit) -> Unit =
    { method, secret, cipher, hw, _, onDone ->
      onProtectJournal(method, secret, cipher, hw)
      onDone(Result.success(Unit))
    },
  onPrepareDeviceCredentialKey: suspend () -> Boolean = { false },
  onEnrollDeviceCredentialAfterUnlock: ((Result<Unit>) -> Unit) -> Unit = {},
  onDisableDeviceCredential: () -> Unit = {},
  onRegenerateRecoveryCode: (String, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
  onVerifyRecoveryCode: suspend (String) -> UnlockOutcome = { UnlockOutcome.Error("Unavailable") },
  onVerifyDeviceCredentialForRecovery: suspend () -> UnlockOutcome = {
    UnlockOutcome.Error("Unavailable")
  },
  onVerifyBiometricForRecovery: suspend (Cipher) -> UnlockOutcome = {
    UnlockOutcome.Error("Unavailable")
  },
  onResetPrimaryCredentialAfterRecovery: suspend (PrimaryAuthMethod, String) -> Result<String?> = { _, _ ->
    Result.failure(IllegalStateException("Unavailable"))
  },
  recorderSnapshot: RecorderSnapshot = RecorderSnapshot(),
  playbackSnapshot: PlaybackSnapshot = PlaybackSnapshot(),
  onStartAudioRecording: () -> Unit = {},
  onPauseAudioRecording: () -> Unit = {},
  onResumeAudioRecording: () -> Unit = {},
  onStopAndSaveAudioRecording: (JournalAudioRecordTarget, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
  onCancelAudioRecording: () -> Unit = {},
  onTogglePlayPauseAudio: (AudioAttachmentDisplayModel) -> Unit = {},
  onSeekAudio: (Long, Long) -> Unit = { _, _ -> },
  onDeleteAudioAttachment: (AudioAttachmentDisplayModel) -> Unit = {},
  onHostStop: () -> Unit = {},
  externalFeedbackEngine: JournalWritingFeedbackEngine? = null,
  personalDictionary: Set<String> = emptySet(),
  onAddWordToDictionary: (String) -> Unit = {},
  onImportCoverUri: ((Uri) -> Unit)? = null,
  onSetSpineColor: (Int) -> Unit = {},
  onRandomizeSpineColor: () -> Unit = {},
  onToggleFavourite: () -> Unit = {},
  writingSurfaceConfig: EditorWritingSurfaceConfig = EditorWritingSurfaceConfig(),
  textColorArgb: Int? = null,
  onUpdateTextColor: (Int?) -> Unit = {},
  savedCustomTextColors: List<Int> = emptyList(),
  onSaveCustomTextColor: (Int) -> Unit = {},
  onRemoveCustomTextColor: (Int) -> Unit = {},
  leafTypographyPreference: com.example.ui.components.LeafTypographyPreference =
    com.example.ui.components.LeafTypographyPreference(),
  onUpdateLeafTypographyPreference: (com.example.ui.components.LeafTypographyPreference) -> Unit = {},
) {
  val context = LocalContext.current
  val activity = context as? FragmentActivity
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  var sessionLeafStopRejected by remember { mutableStateOf(false) }
  var restoredLeafStopOffsets by remember { mutableStateOf(setOf<Int>()) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) {
        onHostStop()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val ownedFeedbackEngine =
    remember(context, externalFeedbackEngine) {
      if (externalFeedbackEngine != null) null
      else
        JournalWritingFeedbackEngine(
          spellCheckerClient = AndroidSystemSpellCheckerClient(context),
          localeProvider = AndroidWritingLocaleProvider(context),
        )
    }
  val feedbackEngine = externalFeedbackEngine ?: ownedFeedbackEngine!!

  DisposableEffect(ownedFeedbackEngine) {
    onDispose { ownedFeedbackEngine?.close() }
  }

  var showPageIndexSheet by remember { mutableStateOf(false) }
  var showRenameDialog by remember { mutableStateOf(false) }
  var renameInput by remember { mutableStateOf("") }
  var showCoverOptionsDialog by remember { mutableStateOf(false) }
  var showSpineColorDialog by remember { mutableStateOf(false) }
  var showTextColorDialog by remember { mutableStateOf(false) }
  var showDisclosureDialog by remember { mutableStateOf(false) }
  var showSetupDialog by remember { mutableStateOf(false) }
  var showManageDialog by remember { mutableStateOf(false) }
  var showChangeAuthDialog by remember { mutableStateOf(false) }
  var showRecoveryDialog by remember { mutableStateOf(false) }
  var showRemoveConfirmDialog by remember { mutableStateOf(false) }
  var showAudioMenu by remember { mutableStateOf(false) }
  var showMoreOptionsMenu by remember { mutableStateOf(false) }
  var activeRecordTarget by remember { mutableStateOf<JournalAudioRecordTarget?>(null) }
  var pendingRecordTarget by remember { mutableStateOf<JournalAudioRecordTarget?>(null) }

  val audioPermissionController =
    rememberAudioPermissionController(
      onGranted = {
        val target = pendingRecordTarget
        pendingRecordTarget = null
        if (target != null) {
          activeRecordTarget = target
          onStartAudioRecording()
        }
      },
      onDenied = { permanentlyDenied ->
        pendingRecordTarget = null
        if (!permanentlyDenied) {
          scope.launch {
            snackbarHostState.showSnackbar("Microphone permission is needed to record audio.")
          }
        }
      },
    )

  val currentPage = uiState.currentPage
  val currentPageId = currentPage?.id ?: -1L

  var isTitleFocused by remember { mutableStateOf(false) }
  var isContentFocused by remember { mutableStateOf(false) }
  val isEditingActive =
    (isTitleFocused || isContentFocused) &&
      uiState.isLoaded &&
      (!uiState.isProtected || uiState.isUnlocked) &&
      currentPage != null

  var titleFieldValue by
    remember(currentPageId, uiState.isUnlocked) {
      mutableStateOf(TextFieldValue(text = currentPage?.title ?: ""))
    }
  var contentFieldValue by
    remember(currentPageId, uiState.isUnlocked) {
      mutableStateOf(TextFieldValue(text = currentPage?.content ?: ""))
    }

  // Only sync from external repository state when the field is NOT focused.
  // This prevents asynchronous ViewModel echoes from clobbering cursor position or IME composition
  // during rapid typing (fixes intermittent backwards cursor jump).
  LaunchedEffect(currentPageId, uiState.isUnlocked, currentPage?.title, isTitleFocused) {
    if (!isTitleFocused) {
      val pageTitle = currentPage?.title ?: ""
      if (pageTitle != titleFieldValue.text) {
        val clampedStart = titleFieldValue.selection.start.coerceIn(0, pageTitle.length)
        val clampedEnd = titleFieldValue.selection.end.coerceIn(0, pageTitle.length)
        titleFieldValue =
          TextFieldValue(text = pageTitle, selection = TextRange(clampedStart, clampedEnd))
      }
    }
  }

  LaunchedEffect(currentPageId, uiState.isUnlocked, currentPage?.content, isContentFocused) {
    if (!isContentFocused) {
      val pageContent = currentPage?.content ?: ""
      if (pageContent != contentFieldValue.text) {
        val clampedStart = contentFieldValue.selection.start.coerceIn(0, pageContent.length)
        val clampedEnd = contentFieldValue.selection.end.coerceIn(0, pageContent.length)
        contentFieldValue =
          TextFieldValue(text = pageContent, selection = TextRange(clampedStart, clampedEnd))
      }
    }
  }

  var titleFeedbackSpans by remember(currentPageId) { mutableStateOf<List<WritingIssueSpan>>(emptyList()) }
  var contentFeedbackSpans by remember(currentPageId) { mutableStateOf<List<WritingIssueSpan>>(emptyList()) }
  var ignoredWords by remember { mutableStateOf<Set<String>>(emptySet()) }
  var dismissedIssueKey by remember { mutableStateOf<String?>(null) }

  // Clear focus cleanly if soft keyboard is dismissed while editing
  val isImeVisible = WindowInsets.isImeVisible
  var wasImeVisibleDuringEdit by remember { mutableStateOf(false) }
  LaunchedEffect(isEditingActive, isImeVisible) {
    if (!isEditingActive) {
      wasImeVisibleDuringEdit = false
    } else if (isImeVisible) {
      wasImeVisibleDuringEdit = true
    } else if (wasImeVisibleDuringEdit && !isImeVisible) {
      wasImeVisibleDuringEdit = false
      focusManager.clearFocus(force = true)
    }
  }

  // Live feedback runs ONLY while actively editing; cleared immediately in reading mode
  LaunchedEffect(
    isEditingActive,
    isTitleFocused,
    titleFieldValue.text,
    ignoredWords,
    personalDictionary,
  ) {
    if (!isEditingActive || !isTitleFocused) {
      if (!isEditingActive) titleFeedbackSpans = emptyList()
      return@LaunchedEffect
    }
    if (titleFeedbackSpans.isNotEmpty() || titleFieldValue.text.isNotEmpty()) {
      delay(180L)
    }
    titleFeedbackSpans =
      feedbackEngine.analyze(titleFieldValue.text, ignoredWords, personalDictionary).annotations
  }

  LaunchedEffect(
    isEditingActive,
    isContentFocused,
    contentFieldValue.text,
    ignoredWords,
    personalDictionary,
  ) {
    if (!isEditingActive || !isContentFocused) {
      if (!isEditingActive) contentFeedbackSpans = emptyList()
      return@LaunchedEffect
    }
    if (contentFeedbackSpans.isNotEmpty() || contentFieldValue.text.isNotEmpty()) {
      delay(180L)
    }
    contentFeedbackSpans =
      feedbackEngine.analyze(contentFieldValue.text, ignoredWords, personalDictionary).annotations
  }

  LaunchedEffect(isEditingActive) {
    if (!isEditingActive) {
      titleFeedbackSpans = emptyList()
      contentFeedbackSpans = emptyList()
      dismissedIssueKey = null
    }
  }

  val finishEditing = {
    keyboardController?.hide()
    focusManager.clearFocus(force = true)
    isTitleFocused = false
    isContentFocused = false
    titleFeedbackSpans = emptyList()
    contentFeedbackSpans = emptyList()
    dismissedIssueKey = null
    onFlushSaveAsync()
  }

  val activeIssuePair: Pair<Boolean, WritingIssueSpan>? =
    remember(
      isEditingActive,
      isTitleFocused,
      isContentFocused,
      titleFieldValue.selection,
      contentFieldValue.selection,
      titleFeedbackSpans,
      contentFeedbackSpans,
      dismissedIssueKey,
    ) {
      if (!isEditingActive) return@remember null
      if (isTitleFocused && titleFieldValue.selection.collapsed) {
        val cursor = titleFieldValue.selection.start
        val currentText = titleFieldValue.text
        val match =
          titleFeedbackSpans.firstOrNull {
            cursor in it.start..it.end &&
              it.end <= currentText.length &&
              currentText.substring(it.start, it.end) == it.originalText
          }
        if (match != null) {
          val key = "title:${match.start}:${match.end}:${match.originalText}"
          if (key != dismissedIssueKey) return@remember (true to match)
        }
      } else if (isContentFocused && contentFieldValue.selection.collapsed) {
        val cursor = contentFieldValue.selection.start
        val currentText = contentFieldValue.text
        val match =
          contentFeedbackSpans.firstOrNull {
            cursor in it.start..it.end &&
              it.end <= currentText.length &&
              currentText.substring(it.start, it.end) == it.originalText
          }
        if (match != null) {
          val key = "content:${match.start}:${match.end}:${match.originalText}"
          if (key != dismissedIssueKey) return@remember (false to match)
        }
      }
      null
    }

  val biometricCapability =
    remember(context) { BiometricAuthHelper.queryStrongBiometricCapability(context) }
  val deviceCredentialCapability =
    remember(context) { BiometricAuthHelper.queryDeviceCredentialCapability(context) }

  var pendingGalleryCoverUri by remember { mutableStateOf<Uri?>(null) }
  val applyConfirmedCoverUri: (Uri) -> Unit = { uri ->
    if (onImportCoverUri != null) {
      onImportCoverUri(uri)
    } else {
      scope.launch {
        LocalImageStorageHelper.saveJournalCoverFromUri(
            context.applicationContext,
            uiState.journalId,
            uri,
          )
          .onSuccess { path -> onUpdateCoverImage(path) }
          .onFailure {
            snackbarHostState.showSnackbar("Unable to update cover picture.")
          }
      }
    }
  }
  val handlePickedCoverUri: (Uri?) -> Unit = { uri ->
    if (uri != null) {
      pendingGalleryCoverUri = uri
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

  val launchCoverPicker: () -> Unit = {
    try {
      coverPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackCoverPickerLauncher.launch(arrayOf("image/*")) }
    }
  }

  val isSensitiveActive =
    uiState.isProtected || showSetupDialog || showManageDialog || showChangeAuthDialog
  DisposableEffect(isSensitiveActive) {
    if (isSensitiveActive) {
      securityManager.pushSensitiveAuthScreen()
    }
    onDispose {
      if (isSensitiveActive) {
        securityManager.popSensitiveAuthScreen()
      }
    }
  }

  DisposableEffect(Unit) { onDispose { onFlushSaveAsync() } }

  BackHandler {
    if (isEditingActive) {
      finishEditing()
    } else {
      onFlushSaveAsync()
      onNavigateBack()
    }
  }

  LaunchedEffect(uiState.errorMessage) {
    val msg = uiState.errorMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onErrorDismissed()
    }
  }

  LaunchedEffect(uiState.biometricInvalidatedNotice) {
    val notice = uiState.biometricInvalidatedNotice
    if (!notice.isNullOrBlank()) {
      snackbarHostState.showSnackbar(notice)
    }
  }

  if (showPageIndexSheet) {
    ModalBottomSheet(onDismissRequest = { showPageIndexSheet = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Pages in ${uiState.journalName}",
            style = MaterialTheme.typography.titleLarge,
          )
          TextButton(
            onClick = {
              showPageIndexSheet = false
              onCreateNewPage()
            }
          ) {
            Text("+ New Page")
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          itemsIndexed(uiState.pages, key = { _, page -> page.id }) { index, page ->
            val selected = index == uiState.currentPageIndex
            Surface(
              shape = MaterialTheme.shapes.medium,
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
              border =
                BorderStroke(
                  width = if (selected) 1.5.dp else 1.dp,
                  color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    onSelectPage(index)
                    showPageIndexSheet = false
                  }
                  .testTag("journal_page_selector_item_${page.pageNumber}"),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Text(
                  text =
                    "Page ${page.pageNumber}${if (page.title.isNotBlank()) " — ${page.title}" else ""}",
                  style = MaterialTheme.typography.titleSmall,
                )
                if (page.content.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = page.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showRenameDialog) {
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text("Rename Journal") },
      text = {
        OutlinedTextField(
          value = renameInput,
          onValueChange = { renameInput = it },
          label = { Text("Journal name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameJournal(renameInput)
            showRenameDialog = false
          }
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
      },
    )
  }

  var pendingJournalContrastColor by remember { mutableStateOf<Int?>(null) }
  val defaultJournalTextArgb = MaterialTheme.colorScheme.onSurface.toArgb()

  if (showCoverOptionsDialog) {
    JournalCoverPickerDialog(
      journalTitle = uiState.journalName,
      coverImagePath = uiState.coverImagePath,
      spineColorArgb = uiState.spineColorArgb,
      onChooseOrReplaceCover = {
        showCoverOptionsDialog = false
        launchCoverPicker()
      },
      onSelectCuratedCover = { assetUri ->
        showCoverOptionsDialog = false
        onUpdateCoverImage(assetUri)
        scope.launch {
          val analysis =
            CoverContrastHelper.analyzeCoverPath(
              context = context,
              coverPath = assetUri,
              currentTextColorArgb = textColorArgb ?: defaultJournalTextArgb,
            )
          if (analysis?.needsAdjustment == true) {
            pendingJournalContrastColor = analysis.recommendedTextColorArgb
          }
        }
      },
      onOpenSpineCustomizer = {
        showCoverOptionsDialog = false
        showSpineColorDialog = true
      },
      onRemoveCover = {
        showCoverOptionsDialog = false
        onUpdateCoverImage(null)
      },
      onDismiss = { showCoverOptionsDialog = false },
    )
  }

  if (showTextColorDialog) {
    com.example.ui.components.TextColorCustomizerDialog(
      title = "Adjust Text Colour",
      currentTextColorArgb = textColorArgb,
      coverPath = uiState.coverImagePath,
      previewText =
        contentFieldValue.text.ifBlank { titleFieldValue.text.ifBlank { uiState.journalName } },
      savedCustomColors = savedCustomTextColors,
      onApplyColor = { chosen ->
        onUpdateTextColor(chosen)
        showTextColorDialog = false
      },
      onSaveCustomColor = onSaveCustomTextColor,
      onRemoveCustomColor = onRemoveCustomTextColor,
      onDismiss = { showTextColorDialog = false },
    )
  }

  pendingJournalContrastColor?.let { suggestedColor ->
    CoverContrastPromptDialog(
      recommendedColorArgb = suggestedColor,
      onAccept = {
        pendingJournalContrastColor = null
        showTextColorDialog = true
      },
      onDecline = { pendingJournalContrastColor = null },
    )
  }

  pendingGalleryCoverUri?.let { pickedUri ->
    com.example.ui.components.GalleryCoverConfirmDialog(
      journalTitle = uiState.journalName,
      imageUri = pickedUri,
      spineColorArgb = uiState.spineColorArgb,
      onConfirmApply = {
        pendingGalleryCoverUri = null
        applyConfirmedCoverUri(pickedUri)
      },
      onDismiss = { pendingGalleryCoverUri = null },
    )
  }

  if (showSpineColorDialog) {
    JournalSpineColorDialog(
      journalTitle = uiState.journalName,
      currentColorArgb = uiState.spineColorArgb,
      coverImagePath = uiState.coverImagePath,
      onSelectColor = onSetSpineColor,
      onRandomizeColor = onRandomizeSpineColor,
      onDismiss = { showSpineColorDialog = false },
    )
  }

  if (showDisclosureDialog) {
    SecurityDisclosureDialog(
      scopeLabel = "Journal",
      onContinue = {
        showDisclosureDialog = false
        showSetupDialog = true
      },
      onDismiss = { showDisclosureDialog = false },
    )
  }

  if (showSetupDialog) {
    ProtectionSetupDialog(
      title = "Protect This Journal",
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      isBusy = uiState.isAuthBusy,
      errorMessage = uiState.authErrorMessage,
      onConfirm = { method, rawSecret, enableBiometric, enableDeviceCredential, recoveryCode ->
        val finalizeProtect: (Cipher?, Boolean) -> Unit = { unlockedBioCipher, bioHwBacked ->
          onProtectJournalWithRecovery(
            method,
            rawSecret,
            unlockedBioCipher,
            bioHwBacked,
            recoveryCode,
          ) { result ->
            showSetupDialog = false
            if (result.isSuccess && enableDeviceCredential && activity != null) {
              scope.launch {
                val keyReady = onPrepareDeviceCredentialKey()
                if (keyReady) {
                  BiometricAuthHelper.authenticateDeviceCredential(
                    activity = activity,
                    title = "Enable Device Screen Lock Recovery",
                    subtitle = "Confirm your Android PIN, Pattern, or Password",
                    onAuthenticated = { onEnrollDeviceCredentialAfterUnlock {} },
                    onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                  )
                }
              }
            }
          }
        }
        if (!enableBiometric || activity == null) {
          finalizeProtect(null, false)
        } else {
          scope.launch {
            val initRes = onPrepareBiometricEnrollCipher()
            val cipher = initRes.cipher
            if (cipher == null) {
              finalizeProtect(null, false)
              snackbarHostState.showSnackbar(
                initRes.errorMessage ?: "Fingerprint unavailable; protected with ${method.label}."
              )
            } else {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Confirm fingerprint for this journal",
                negativeButtonText = "Skip fingerprint",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  finalizeProtect(unlockedCipher, initRes.hardwareBacked)
                },
                onError = { msg ->
                  finalizeProtect(null, false)
                  scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                onCancelled = { finalizeProtect(null, false) },
              )
            }
          }
        }
      },
      onDismiss = { showSetupDialog = false },
    )
  }

  if (showManageDialog) {
    ProtectionManageDialog(
      scopeLabel = "Journal",
      status = uiState.securityStatus,
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      onLockNow = {
        showManageDialog = false
        onLockNow()
      },
      onToggleBiometric = { enable ->
        if (!enable) {
          onDisableBiometric()
        } else if (activity != null) {
          scope.launch {
            val initRes = onPrepareBiometricEnrollCipher()
            val cipher = initRes.cipher
            if (cipher != null) {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Authenticate fingerprint to protect journal key",
                negativeButtonText = "Cancel",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  onEnableBiometricAfterUnlock(unlockedCipher, initRes.hardwareBacked)
                },
                onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            } else {
              snackbarHostState.showSnackbar(
                initRes.errorMessage ?: "Unable to initialize fingerprint key."
              )
            }
          }
        }
      },
      onToggleDeviceCredential = { enable ->
        if (!enable) {
          onDisableDeviceCredential()
        } else if (activity != null) {
          scope.launch {
            val ready = onPrepareDeviceCredentialKey()
            if (ready) {
              BiometricAuthHelper.authenticateDeviceCredential(
                activity = activity,
                title = "Enable Device Lock Recovery",
                subtitle = "Verify your Android PIN, Pattern, or Password",
                onAuthenticated = {
                  onEnrollDeviceCredentialAfterUnlock { res ->
                    if (res.isFailure) {
                      scope.launch {
                        snackbarHostState.showSnackbar(
                          res.exceptionOrNull()?.message ?: "Unable to enable device lock recovery."
                        )
                      }
                    }
                  }
                },
                onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            }
          }
        }
      },
      onRegenerateRecoveryCode = { newCode ->
        onRegenerateRecoveryCode(newCode) { res ->
          scope.launch {
            snackbarHostState.showSnackbar(
              if (res.isSuccess) "Offline recovery code updated."
              else res.exceptionOrNull()?.message ?: "Could not save recovery code."
            )
          }
        }
      },
      onChangeAuthMethod = {
        showManageDialog = false
        showChangeAuthDialog = true
      },
      onRemoveProtection = {
        showManageDialog = false
        showRemoveConfirmDialog = true
      },
      onDismiss = { showManageDialog = false },
    )
  }

  if (showChangeAuthDialog && uiState.securityStatus.authMethod != null) {
    ChangeAuthMethodDialog(
      currentMethod = uiState.securityStatus.authMethod,
      isBusy = uiState.isAuthBusy,
      errorMessage = uiState.authErrorMessage,
      onConfirm = { current, newMethod, newSecret ->
        onChangeAuthMethod(current, newMethod, newSecret) { result ->
          if (result.isSuccess) {
            showChangeAuthDialog = false
            scope.launch { snackbarHostState.showSnackbar("Lock method updated.") }
          }
        }
      },
      onDismiss = { showChangeAuthDialog = false },
    )
  }

  if (showRecoveryDialog) {
    SecurityRecoveryDialog(
      scopeLabel = "Journal",
      status = uiState.securityStatus,
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      isBusy = uiState.isAuthBusy,
      errorMessage = uiState.authErrorMessage,
      onVerifyRecoveryCode = onVerifyRecoveryCode,
      onVerifyBiometricRecovery = { onVerified, onFailure ->
        if (activity == null) {
          onFailure("Fingerprint prompt unavailable here.")
        } else {
          scope.launch {
            val initRes = onPrepareBiometricUnlockCipher()
            val cipher = initRes.cipher
            if (cipher == null) {
              onFailure(initRes.errorMessage ?: "Fingerprint recovery unavailable.")
            } else {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Recover Protected Journal",
                subtitle = "Verify your fingerprint to reset your lock credential",
                negativeButtonText = "Cancel",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  scope.launch {
                    when (val outcome = onVerifyBiometricForRecovery(unlockedCipher)) {
                      is UnlockOutcome.Success -> onVerified()
                      is UnlockOutcome.Error -> onFailure(outcome.message)
                      else -> onFailure("Fingerprint recovery failed.")
                    }
                  }
                },
                onError = onFailure,
              )
            }
          }
        }
      },
      onVerifyDeviceCredentialRecovery = { onVerified, onFailure ->
        if (activity == null) {
          onFailure("Device lock screen prompt unavailable here.")
        } else {
          BiometricAuthHelper.authenticateDeviceCredential(
            activity = activity,
            title = "Recover Protected Journal",
            subtitle = "Verify your Android PIN, Pattern, or Password",
            onAuthenticated = {
              scope.launch {
                when (val outcome = onVerifyDeviceCredentialForRecovery()) {
                  is UnlockOutcome.Success -> onVerified()
                  is UnlockOutcome.Error -> onFailure(outcome.message)
                  else -> onFailure("Device screen lock recovery failed.")
                }
              }
            },
            onError = onFailure,
          )
        }
      },
      onResetPrimaryCredential = { method, secret ->
        val res = onResetPrimaryCredentialAfterRecovery(method, secret)
        if (res.isSuccess) {
          val rotated = res.getOrNull()
          scope.launch {
            snackbarHostState.showSnackbar(
              if (!rotated.isNullOrBlank()) "Lock updated. Save your new recovery code."
              else "Lock method updated and journal unlocked."
            )
          }
        }
        res
      },
      onDismiss = { showRecoveryDialog = false },
    )
  }

  if (showRemoveConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showRemoveConfirmDialog = false },
      title = { Text("Remove journal protection?") },
      text = {
        Text(
          "This journal and all its pages will be decrypted and stored as normal unprotected local data."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showRemoveConfirmDialog = false
            onRemoveProtection()
          },
          modifier = Modifier.testTag("confirm_remove_journal_protection"),
        ) {
          Text("Remove Protection", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRemoveConfirmDialog = false }) { Text("Cancel") }
      },
    )
  }

  activeRecordTarget?.let { target ->
    AudioRecordingDialog(
      title =
        if (target == JournalAudioRecordTarget.NEW_PAGE) stringResource(R.string.audio_menu_new_page)
        else stringResource(R.string.audio_menu_this_page),
      snapshot = recorderSnapshot,
      onStart = onStartAudioRecording,
      onPause = onPauseAudioRecording,
      onResume = onResumeAudioRecording,
      onStopAndSave = {
        onStopAndSaveAudioRecording(target) { res ->
          if (res.isSuccess) {
            activeRecordTarget = null
          }
        }
      },
      onConfirmCancel = {
        onCancelAudioRecording()
        activeRecordTarget = null
      },
    )
  }

  var journalCoverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(uiState.coverImagePath, uiState.isProtected, uiState.isUnlocked) {
    val path = uiState.coverImagePath
    journalCoverBitmap =
      if (path.isNullOrBlank() || (uiState.isProtected && !uiState.isUnlocked)) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.PREVIEW_MAX_DIM_PX,
          context = context.applicationContext,
        )
      }
  }

  var journalCoverRegions by remember(uiState.coverImagePath, uiState.isProtected, uiState.isUnlocked) {
    mutableStateOf<CoverRegionLuminance?>(null)
  }
  LaunchedEffect(uiState.coverImagePath, uiState.isProtected, uiState.isUnlocked) {
    val path = uiState.coverImagePath
    journalCoverRegions =
      if (path.isNullOrBlank() || (uiState.isProtected && !uiState.isUnlocked)) {
        null
      } else {
        CoverContrastHelper.analyzeCoverRegions(
          context = context.applicationContext,
          coverPath = path,
        )
      }
  }

  val hasActiveJournalCover = journalCoverBitmap != null
  val defaultThemeDark = MaterialTheme.colorScheme.surfaceContainerLow.luminance() < 0.45f
  val isJournalCoverDark = journalCoverRegions?.overallDark ?: defaultThemeDark
  val isTopJournalCoverDark = journalCoverRegions?.topDark ?: defaultThemeDark
  val isBottomJournalCoverDark = journalCoverRegions?.bottomDark ?: defaultThemeDark

  CoverSystemBarsEffect(
    coverActive = hasActiveJournalCover,
    topDark = isTopJournalCoverDark,
    bottomDark = isBottomJournalCoverDark,
  )

  val topBarForegroundColor =
    if (hasActiveJournalCover) {
      if (isTopJournalCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB)
      else Color(CoverContrastHelper.DARK_INK_ARGB)
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }
  val topBarTitleColor =
    if (hasActiveJournalCover) topBarForegroundColor else MaterialTheme.colorScheme.onSurface
  val topBarHeaderLabelColor =
    if (hasActiveJournalCover) topBarForegroundColor.copy(alpha = 0.85f)
    else MaterialTheme.colorScheme.primary
  val topBarStarActiveColor =
    if (hasActiveJournalCover) {
      if (isTopJournalCoverDark) Color(0xFFFFD54F) else Color(0xFF9A5B00)
    } else {
      MaterialTheme.colorScheme.secondary
    }
  val bottomBarForegroundColor =
    if (hasActiveJournalCover) {
      if (isBottomJournalCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB)
      else Color(CoverContrastHelper.DARK_INK_ARGB)
    } else {
      MaterialTheme.colorScheme.onSurface
    }

  Box(modifier = modifier.fillMaxSize()) {
    val fullScreenJournalCover = journalCoverBitmap
    if (fullScreenJournalCover != null) {
      // Extend cover artwork seamlessly behind status bar, TopAppBar, book page, bottom bar, and nav bar.
      Image(
        bitmap = fullScreenJournalCover,
        contentDescription = "Journal cover background",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize().testTag("journal_cover_background"),
      )
    }

    Scaffold(
      modifier = Modifier.fillMaxSize().imePadding(),
      containerColor = Color.Transparent,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          modifier = Modifier.testTag("journal_top_app_bar"),
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = Color.Transparent,
              scrolledContainerColor =
                if (hasActiveJournalCover) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerLow,
              navigationIconContentColor = topBarForegroundColor,
              titleContentColor = topBarTitleColor,
              actionIconContentColor = topBarForegroundColor,
            ),
          navigationIcon = {
            IconButton(
              onClick = {
                onFlushSaveAsync()
                onNavigateBack()
              },
              modifier = Modifier.testTag("journal_notebook_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = topBarForegroundColor,
              )
            }
          },
          title = {
            if (!uiState.isProtected || uiState.isUnlocked) {
              Column {
                Text(
                  text = stringResource(R.string.my_journal_header),
                  style = MaterialTheme.typography.labelSmall,
                  color = topBarHeaderLabelColor,
                )
                Text(
                  text = uiState.journalName,
                  style = MaterialTheme.typography.titleMedium,
                  color = topBarTitleColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            } else {
              Text(
                text = stringResource(R.string.protected_journal_label),
                style = MaterialTheme.typography.titleMedium,
                color = topBarTitleColor,
              )
            }
          },
          actions = {
            if (!uiState.isProtected || uiState.isUnlocked) {
              if (isEditingActive) {
                IconButton(
                  onClick = finishEditing,
                  modifier = Modifier.testTag("journal_done_editing_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Finish editing",
                    tint =
                      if (hasActiveJournalCover) topBarForegroundColor
                      else MaterialTheme.colorScheme.primary,
                  )
                }
              }
              // 3. New audio recording button
              Box {
                IconButton(
                  onClick = {
                    finishEditing()
                    showAudioMenu = true
                  },
                  modifier = Modifier.testTag("journal_audio_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.action_record_audio),
                    tint = topBarForegroundColor,
                  )
                }
                DropdownMenu(
                  expanded = showAudioMenu,
                  onDismissRequest = { showAudioMenu = false },
                  modifier = Modifier.testTag("journal_audio_menu"),
                ) {
                  DropdownMenuItem(
                    text = { Text(stringResource(R.string.audio_menu_this_page)) },
                    leadingIcon = { Icon(imageVector = Icons.Rounded.Mic, contentDescription = null) },
                    onClick = {
                      showAudioMenu = false
                      pendingRecordTarget = JournalAudioRecordTarget.CURRENT_PAGE
                      audioPermissionController.requestAudioPermission()
                    },
                    modifier = Modifier.testTag("journal_audio_this_page_option"),
                  )
                  DropdownMenuItem(
                    text = { Text(stringResource(R.string.audio_menu_new_page)) },
                    leadingIcon = { Icon(imageVector = Icons.Rounded.Add, contentDescription = null) },
                    onClick = {
                      showAudioMenu = false
                      pendingRecordTarget = JournalAudioRecordTarget.NEW_PAGE
                      audioPermissionController.requestAudioPermission()
                    },
                    modifier = Modifier.testTag("journal_audio_new_page_option"),
                  )
                }
              }
              // 2. Existing privacy lock button
              IconButton(
                onClick = {
                  if (!uiState.isLoaded) return@IconButton
                  finishEditing()
                  if (uiState.isProtected) showManageDialog = true else showDisclosureDialog = true
                },
                enabled = uiState.isLoaded,
                modifier = Modifier.testTag("journal_protection_button"),
              ) {
                Icon(
                  imageVector =
                    if (uiState.isProtected) Icons.Rounded.Lock else Icons.Outlined.Lock,
                  contentDescription =
                    if (uiState.isProtected) "Manage journal lock" else "Protect journal",
                  tint =
                    when {
                      hasActiveJournalCover -> topBarForegroundColor
                      uiState.isProtected -> MaterialTheme.colorScheme.primary
                      else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
              }
              IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier.testTag("journal_favourite_button"),
              ) {
                Icon(
                  imageVector =
                    if (uiState.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                  contentDescription = stringResource(R.string.action_favourite),
                  tint =
                    if (uiState.isFavourite) topBarStarActiveColor
                    else topBarForegroundColor,
                )
              }
              // 1. Three-dot options menu (Edit, Wallpaper, Page Management)
              Box {
                IconButton(
                  onClick = {
                    finishEditing()
                    showMoreOptionsMenu = true
                  },
                  modifier = Modifier.testTag("journal_more_options_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = topBarForegroundColor,
                  )
                }
                DropdownMenu(
                  expanded = showMoreOptionsMenu,
                  onDismissRequest = { showMoreOptionsMenu = false },
                  modifier = Modifier.testTag("journal_more_options_menu"),
                ) {
                DropdownMenuItem(
                  text = { Text("Edit") },
                  leadingIcon = { Icon(imageVector = Icons.Outlined.Edit, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    renameInput = uiState.journalName
                    showRenameDialog = true
                  },
                  modifier = Modifier.testTag("journal_rename_button"),
                )
                DropdownMenuItem(
                  text = {
                    Text(
                      if (uiState.coverImagePath.isNullOrBlank()) "Add Cover" else "Replace Cover",
                      maxLines = 2,
                      softWrap = true,
                    )
                  },
                  leadingIcon = { Icon(imageVector = Icons.Outlined.Image, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    showCoverOptionsDialog = true
                  },
                  modifier = Modifier.testTag("journal_cover_button"),
                )
                DropdownMenuItem(
                  text = { Text("Adjust text colour", maxLines = 2, softWrap = true) },
                  leadingIcon = { Icon(imageVector = Icons.Outlined.Palette, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    showTextColorDialog = true
                  },
                  modifier = Modifier.testTag("journal_text_color_button"),
                )
                DropdownMenuItem(
                  text = { Text("Accent Colour", maxLines = 2, softWrap = true) },
                  leadingIcon = { Icon(imageVector = Icons.Outlined.Palette, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    showSpineColorDialog = true
                  },
                  modifier = Modifier.testTag("journal_spine_color_button"),
                )
                DropdownMenuItem(
                  text = { Text("Randomize", maxLines = 2, softWrap = true) },
                  leadingIcon = { Icon(imageVector = Icons.Rounded.Shuffle, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    onRandomizeSpineColor()
                  },
                  modifier = Modifier.testTag("journal_randomize_color_button"),
                )
                DropdownMenuItem(
                  text = { Text("Page Management") },
                  leadingIcon = { Icon(imageVector = Icons.Rounded.MenuBook, contentDescription = null) },
                  onClick = {
                    showMoreOptionsMenu = false
                    showPageIndexSheet = true
                  },
                  modifier = Modifier.testTag("journal_pages_button"),
                )
              }
            }
          }
        },
      )
    },
    bottomBar = {
      if (uiState.isLoaded && (!uiState.isProtected || uiState.isUnlocked)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
          if (activeIssuePair != null) {
            val (isTitleIssue, issue) = activeIssuePair
            JournalWritingSuggestionsBar(
              issue = issue,
              onSelectSuggestion = { replacement ->
                if (isTitleIssue) {
                  val current = titleFieldValue.text
                  if (issue.start >= 0 &&
                    issue.end <= current.length &&
                    current.substring(issue.start, issue.end) == issue.originalText
                  ) {
                    val updated = current.replaceRange(issue.start, issue.end, replacement)
                    val cursorPos = issue.start + replacement.length
                    titleFieldValue = TextFieldValue(text = updated, selection = TextRange(cursorPos))
                    dismissedIssueKey = null
                    onPageTitleChange(updated)
                  }
                } else {
                  val current = contentFieldValue.text
                  if (issue.start >= 0 &&
                    issue.end <= current.length &&
                    current.substring(issue.start, issue.end) == issue.originalText
                  ) {
                    val updated = current.replaceRange(issue.start, issue.end, replacement)
                    val cursorPos = issue.start + replacement.length
                    contentFieldValue = TextFieldValue(text = updated, selection = TextRange(cursorPos))
                    dismissedIssueKey = null
                    onPageContentChange(updated)
                  }
                }
              },
              onIgnoreWord = { word ->
                ignoredWords = ignoredWords + word.lowercase(java.util.Locale.ROOT)
                dismissedIssueKey = null
              },
              onAddToDictionary = { word ->
                onAddWordToDictionary(word)
                dismissedIssueKey = null
              },
              onDismiss = {
                val prefix = if (isTitleIssue) "title" else "content"
                dismissedIssueKey = "$prefix:${issue.start}:${issue.end}:${issue.originalText}"
              },
            )
          }
          Surface(
            color =
              if (hasActiveJournalCover) Color.Transparent
              else MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = if (hasActiveJournalCover) 0.dp else 2.dp,
            contentColor = bottomBarForegroundColor,
            modifier = Modifier.fillMaxWidth().testTag("journal_bottom_bar"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    finishEditing()
                    onPreviousPage()
                  },
                  enabled = uiState.currentPageIndex > 0,
                  modifier = Modifier.testTag("journal_prev_page_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Previous page",
                    tint =
                      if (uiState.currentPageIndex > 0) bottomBarForegroundColor
                      else bottomBarForegroundColor.copy(alpha = 0.38f),
                  )
                }
                Text(
                  text =
                    if (uiState.pages.isEmpty()) "0 / 0"
                    else "Page ${uiState.currentPageIndex + 1} of ${uiState.pages.size}",
                  style = MaterialTheme.typography.labelLarge,
                  color = bottomBarForegroundColor,
                  modifier =
                    Modifier.clickable {
                        finishEditing()
                        showPageIndexSheet = true
                      }
                      .padding(horizontal = 8.dp)
                      .testTag("journal_page_indicator"),
                )
                IconButton(
                  onClick = {
                    finishEditing()
                    onNextPage()
                  },
                  enabled = uiState.currentPageIndex < uiState.pages.lastIndex,
                  modifier = Modifier.testTag("journal_next_page_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Next page",
                    tint =
                      if (uiState.currentPageIndex < uiState.pages.lastIndex) bottomBarForegroundColor
                      else bottomBarForegroundColor.copy(alpha = 0.38f),
                  )
                }
              }

              OutlinedButton(
                onClick = {
                  finishEditing()
                  onCreateNewPage()
                },
                colors =
                  if (hasActiveJournalCover) {
                    ButtonDefaults.outlinedButtonColors(
                      containerColor =
                        if (isBottomJournalCoverDark) Color.Black.copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.60f),
                      contentColor = bottomBarForegroundColor,
                    )
                  } else {
                    ButtonDefaults.outlinedButtonColors()
                  },
                border =
                  if (hasActiveJournalCover) {
                    BorderStroke(1.dp, bottomBarForegroundColor.copy(alpha = 0.50f))
                  } else {
                    null
                  },
                modifier = Modifier.testTag("journal_new_page_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Page")
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    if (!uiState.isLoaded) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
      return@Scaffold
    }

    if (uiState.isProtected && !uiState.isUnlocked) {
      SecurityUnlockGate(
        scope = ProtectedScope.JOURNAL,
        status = uiState.securityStatus,
        biometricAvailableOnDevice = biometricCapability.canAuthenticateStrong,
        isBusy = uiState.isAuthBusy,
        errorMessage = uiState.authErrorMessage,
        onSubmitCredential = onUnlockWithCredential,
        onRequestBiometricUnlock = {
          if (activity != null) {
            scope.launch {
              val initRes = onPrepareBiometricUnlockCipher()
              val cipher = initRes.cipher
              if (cipher != null) {
                BiometricAuthHelper.authenticateWithCryptoObject(
                  activity = activity,
                  title = "Unlock Protected Journal",
                  subtitle = "Verify your fingerprint to open journal",
                  negativeButtonText = "Use ${uiState.securityStatus.authMethod?.label ?: "credential"}",
                  cipher = cipher,
                  onAuthenticated = onUnlockWithBiometricCipher,
                  onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                )
              } else {
                snackbarHostState.showSnackbar(
                  initRes.errorMessage ?: "Fingerprint unavailable; use your primary credential."
                )
              }
            }
          }
        },
        onNavigateBack = onNavigateBack,
        onForgotCredential = { showRecoveryDialog = true },
        modifier = Modifier.padding(innerPadding),
      )
      return@Scaffold
    }

    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp, vertical = 8.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isDarkJournalSurface = isJournalCoverDark
      val isRainbowJournalText = com.example.ui.components.isRainbowPopColor(textColorArgb)
      val effectiveJournalTextColor =
        when {
          isRainbowJournalText ->
            Color(com.example.ui.components.TextColorPaletteCatalog.fallbackInkForRainbow(isDarkJournalSurface))
          textColorArgb != null -> Color(textColorArgb)
          hasActiveJournalCover ->
            if (isJournalCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB)
            else Color(CoverContrastHelper.DARK_INK_ARGB)
          else -> MaterialTheme.colorScheme.onSurface
        }
      val journalTitleVisualTransformation =
        remember(isRainbowJournalText, isDarkJournalSurface) {
          if (isRainbowJournalText) {
            com.example.ui.components.TextColorPaletteCatalog.rainbowPopVisualTransformation(
              isDarkBackground = isDarkJournalSurface
            )
          } else {
            androidx.compose.ui.text.input.VisualTransformation.None
          }
        }

      // Soft-copy rectangular book surface with saved spine accent colour; transparent over active cover
      Surface(
        shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp),
        color = if (hasActiveJournalCover) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow,
        border =
          BorderStroke(
            1.dp,
            if (hasActiveJournalCover) topBarForegroundColor.copy(alpha = 0.24f)
            else MaterialTheme.colorScheme.outlineVariant,
          ),
        tonalElevation = if (hasActiveJournalCover) 0.dp else 2.dp,
        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("journal_book_surface"),
      ) {
        Row(modifier = Modifier.fillMaxSize()) {
          // Book spine accent
          Box(
            modifier =
              Modifier.width(8.dp)
                .fillMaxHeight()
                .background(Color(uiState.spineColorArgb))
                .testTag("journal_notebook_spine")
          )

          NotebookWritingSurfaceContainer(
            config = writingSurfaceConfig,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          ) {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(
                    horizontal = if (writingSurfaceConfig.bindingEnabled) 8.dp else 20.dp,
                    vertical = if (writingSurfaceConfig.bindingEnabled) 8.dp else 16.dp,
                  )
            ) {
            if (currentPage != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "PAGE ${currentPage.pageNumber}",
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (hasActiveJournalCover) effectiveJournalTextColor.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.primary,
                )
                val saveLabel =
                  when (uiState.saveStatus) {
                    SaveStatus.SAVING -> stringResource(R.string.status_saving)
                    SaveStatus.SAVED -> stringResource(R.string.status_saved)
                    SaveStatus.ERROR -> "Save failed"
                    SaveStatus.IDLE -> ""
                  }
                if (saveLabel.isNotEmpty()) {
                  Text(
                    text = saveLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (hasActiveJournalCover) effectiveJournalTextColor.copy(alpha = 0.78f)
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("journal_save_status"),
                  )
                }
              }

              Spacer(modifier = Modifier.height(8.dp))

              JournalFeedbackTextField(
                value = titleFieldValue,
                onValueChange = { next ->
                  val processed =
                    if (next.composition == null && next.text != titleFieldValue.text) {
                      AutoCapitalizeHelper.applyStandaloneIOnDelimiter(next) ?: next
                    } else {
                      next
                    }
                  val textChanged = processed.text != titleFieldValue.text
                  titleFieldValue = processed
                  if (textChanged) {
                    dismissedIssueKey = null
                    onPageTitleChange(processed.text)
                  }
                },
                feedbackSpans = titleFeedbackSpans,
                isFeedbackVisible = isEditingActive && isTitleFocused,
                onFocusChanged = { focused -> isTitleFocused = focused },
                visualTransformation = journalTitleVisualTransformation,
                textStyle =
                  MaterialTheme.typography.headlineSmall.copy(
                    color = effectiveJournalTextColor
                  ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().testTag("journal_page_title_input"),
                placeholder = {
                  Text(
                    text = "Page heading (optional)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = effectiveJournalTextColor.copy(alpha = 0.55f),
                  )
                },
              )

              Spacer(modifier = Modifier.height(10.dp))
              HorizontalDivider(color = effectiveJournalTextColor.copy(alpha = 0.22f))
              Spacer(modifier = Modifier.height(12.dp))

              val listMarkerColor = MaterialTheme.colorScheme.primary
              val listVisualTransformation =
                remember(listMarkerColor, isRainbowJournalText, isDarkJournalSurface) {
                  val baseList = AutoListFormatter.visualTransformation(markerColor = listMarkerColor)
                  if (isRainbowJournalText) {
                    com.example.ui.components.TextColorPaletteCatalog.rainbowPopVisualTransformation(
                      base = baseList,
                      isDarkBackground = isDarkJournalSurface,
                    )
                  } else {
                    baseList
                  }
                }
              val baseJournalStyle = MaterialTheme.typography.bodyLarge
              val resolvedJournalLineHeight =
                if (writingSurfaceConfig.ruledPaperEnabled && writingSurfaceConfig.lineSpacingExtraDp > 0f) {
                  (baseJournalStyle.fontSize.value + 10f + writingSurfaceConfig.lineSpacingExtraDp).sp
                } else {
                  baseJournalStyle.lineHeight
                }
              JournalFeedbackTextField(
                value = contentFieldValue,
                onValueChange = { next ->
                  val processed = AutoListFormatter.processEdit(contentFieldValue, next)
                  val textChanged = processed.text != contentFieldValue.text
                  contentFieldValue = processed
                  if (textChanged) {
                    dismissedIssueKey = null
                    onPageContentChange(processed.text)
                  }
                },
                feedbackSpans = contentFeedbackSpans,
                isFeedbackVisible = isEditingActive && isContentFocused,
                onFocusChanged = { focused -> isContentFocused = focused },
                visualTransformation = listVisualTransformation,
                writingSurfaceConfig = writingSurfaceConfig,
                enableLowercaseILeaf = true,
                enableParagraphLeafStop =
                  !sessionLeafStopRejected && leafTypographyPreference.isParagraphLeafAllowed(),
                suppressedLeafStopOffsets = restoredLeafStopOffsets,
                onLeafFullStopRestored = { offset ->
                  restoredLeafStopOffsets = restoredLeafStopOffsets + offset
                  sessionLeafStopRejected = true
                  onUpdateLeafTypographyPreference(leafTypographyPreference.onReject())
                },
                textStyle =
                  baseJournalStyle.copy(
                    color = effectiveJournalTextColor,
                    lineHeight = resolvedJournalLineHeight,
                  ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 180.dp)
                    .padding(bottom = 20.dp)
                    .testTag("journal_page_content_input"),
                placeholder = {
                  Text(
                    text = "Write on this page…",
                    style = baseJournalStyle,
                    color = effectiveJournalTextColor.copy(alpha = 0.55f),
                  )
                },
              )

              if (uiState.currentPageAudio.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                AudioAttachmentsSection(
                  attachments = uiState.currentPageAudio,
                  playbackSnapshot = playbackSnapshot,
                  onPlayOrTogglePause = onTogglePlayPauseAudio,
                  onSeekTo = onSeekAudio,
                  onDeleteAttachment = onDeleteAudioAttachment,
                )
                Spacer(modifier = Modifier.height(14.dp))
              }

              Spacer(modifier = Modifier.height(12.dp))
              val createdText =
                remember(currentPage.createdAt) {
                  DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(currentPage.createdAt))
                }
              val editedText =
                remember(currentPage.updatedAt) {
                  DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(currentPage.updatedAt))
                }
              Text(
                text = "Created $createdText • Edited $editedText",
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (hasActiveJournalCover) effectiveJournalTextColor.copy(alpha = 0.78f)
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          }
        }
      }
    }
  }
  }
}
