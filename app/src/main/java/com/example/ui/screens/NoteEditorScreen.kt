package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.example.ui.components.NoteWallpaperPickerDialog
import com.example.ui.components.rememberAudioPermissionController
import com.example.ui.journal.AndroidSystemSpellCheckerClient
import com.example.ui.journal.AndroidWritingLocaleProvider
import com.example.ui.journal.AutoCapitalizeHelper
import com.example.ui.journal.AutoListFormatter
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
import com.example.ui.util.NoteShareHelper
import com.example.ui.util.ShareResult
import com.example.ui.viewmodel.NoteEditorUiState
import com.example.ui.viewmodel.SaveStatus
import java.text.DateFormat
import java.util.Date
import javax.crypto.Cipher
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.components.CoverRegionLuminance
import com.example.ui.components.CoverSystemBarsEffect
import com.example.ui.components.NotebookWritingSurfaceContainer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
  uiState: NoteEditorUiState,
  securityManager: ProtectedContentSecurityManager? = null,
  onTitleChange: (String) -> Unit,
  onContentChange: (String) -> Unit,
  onToggleFavourite: () -> Unit,
  onToggleDailyAffirmation: () -> Unit,
  onSetAsCurrentDailyAffirmation: () -> Unit,
  onDeleteNote: () -> Unit,
  onFlushSaveAsync: () -> Unit,
  onNavigateBack: () -> Unit,
  onErrorDismissed: () -> Unit,
  onUnlockWithCredential: (String) -> Unit = {},
  onPrepareBiometricUnlockCipher: suspend () -> BiometricCipherInitResult? = { null },
  onUnlockWithBiometricCipher: (Cipher) -> Unit = {},
  onEnsureNoteIdForProtection: suspend () -> Result<Long> = { Result.failure(IllegalStateException()) },
  onPrepareBiometricEnrollCipher: suspend (Long) -> BiometricCipherInitResult? = { null },
  onProtectNote: (PrimaryAuthMethod, String, Cipher?, Boolean) -> Unit = { _, _, _, _ -> },
  onProtectNoteWithRecovery:
    (PrimaryAuthMethod, String, Cipher?, Boolean, String?, (Result<Unit>) -> Unit) -> Unit =
    { method, secret, cipher, hw, _, onDone ->
      onProtectNote(method, secret, cipher, hw)
      onDone(Result.success(Unit))
    },
  onLockNow: () -> Unit = {},
  onEnableBiometricAfterUnlock: (Cipher, Boolean) -> Unit = { _, _ -> },
  onDisableBiometric: () -> Unit = {},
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
  onChangeAuthMethod: (String, PrimaryAuthMethod, String, (Result<Unit>) -> Unit) -> Unit =
    { _, _, _, _ -> },
  onRemoveProtection: () -> Unit = {},
  recorderSnapshot: RecorderSnapshot = RecorderSnapshot(),
  playbackSnapshot: PlaybackSnapshot = PlaybackSnapshot(),
  onStartAudioRecording: () -> Unit = {},
  onPauseAudioRecording: () -> Unit = {},
  onResumeAudioRecording: () -> Unit = {},
  onStopAndSaveAudioRecording: ((Result<Unit>) -> Unit) -> Unit = {},
  onCancelAudioRecording: () -> Unit = {},
  onTogglePlayPauseAudio: (AudioAttachmentDisplayModel) -> Unit = {},
  onSeekAudio: (Long, Long) -> Unit = { _, _ -> },
  onDeleteAudioAttachment: (AudioAttachmentDisplayModel) -> Unit = {},
  onHostStop: () -> Unit = {},
  onImportWallpaperUri: (Uri) -> Unit = {},
  onApplyCuratedWallpaper: (String) -> Unit = {},
  onRemoveWallpaper: () -> Unit = {},
  externalFeedbackEngine: JournalWritingFeedbackEngine? = null,
  personalDictionary: Set<String> = emptySet(),
  onAddWordToDictionary: (String) -> Unit = {},
  writingSurfaceConfig: EditorWritingSurfaceConfig = EditorWritingSurfaceConfig(),
  onUpdateTextColor: (Int?) -> Unit = {},
  savedCustomTextColors: List<Int> = emptyList(),
  onSaveCustomTextColor: (Int) -> Unit = {},
  onRemoveCustomTextColor: (Int) -> Unit = {},
  leafTypographyPreference: com.example.ui.components.LeafTypographyPreference =
    com.example.ui.components.LeafTypographyPreference(),
  onUpdateLeafTypographyPreference: (com.example.ui.components.LeafTypographyPreference) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = context as? FragmentActivity
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  var showDeleteDialog by remember { mutableStateOf(false) }
  var showDisclosureDialog by remember { mutableStateOf(false) }
  var showSetupDialog by remember { mutableStateOf(false) }
  var showManageDialog by remember { mutableStateOf(false) }
  var showChangeAuthDialog by remember { mutableStateOf(false) }
  var showRecoveryDialog by remember { mutableStateOf(false) }
  var showRemoveConfirmDialog by remember { mutableStateOf(false) }
  var showAudioRecorderDialog by remember { mutableStateOf(false) }
  var showEditorMoreMenu by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var showTextColorDialog by remember { mutableStateOf(false) }
  var pendingContrastColorArgb by remember { mutableStateOf<Int?>(null) }
  var sessionLeafStopRejected by remember { mutableStateOf(false) }
  var restoredLeafStopOffsets by remember { mutableStateOf(setOf<Int>()) }
  val snackbarHostState = remember { SnackbarHostState() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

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

  val editorIdentity = uiState.noteId ?: -1L
  var isTitleFocused by remember { mutableStateOf(false) }
  var isContentFocused by remember { mutableStateOf(false) }
  val isEditingActive =
    (isTitleFocused || isContentFocused) &&
      uiState.isLoaded &&
      (!uiState.isProtected || uiState.isUnlocked)

  val contentFocusRequester = remember { FocusRequester() }
  var didAutoFocusNewNote by remember(editorIdentity) { mutableStateOf(false) }

  var titleFieldValue by
    remember(editorIdentity, uiState.isUnlocked, uiState.isLoaded) {
      mutableStateOf(TextFieldValue(text = uiState.title))
    }
  var contentFieldValue by
    remember(editorIdentity, uiState.isUnlocked, uiState.isLoaded) {
      mutableStateOf(TextFieldValue(text = uiState.content))
    }

  LaunchedEffect(editorIdentity, uiState.isLoaded, uiState.isProtected, uiState.isUnlocked) {
    if (!didAutoFocusNewNote &&
      uiState.isLoaded &&
      uiState.noteId == null &&
      uiState.title.isEmpty() &&
      uiState.content.isEmpty() &&
      (!uiState.isProtected || uiState.isUnlocked)
    ) {
      didAutoFocusNewNote = true
      runCatching {
        contentFocusRequester.requestFocus()
        keyboardController?.show()
      }
    }
  }

  // Only sync from ViewModel when unfocused to prevent async echoes from jumping the cursor back.
  LaunchedEffect(editorIdentity, uiState.isUnlocked, uiState.isLoaded, uiState.title, isTitleFocused) {
    if (!isTitleFocused && uiState.title != titleFieldValue.text) {
      val clampedStart = titleFieldValue.selection.start.coerceIn(0, uiState.title.length)
      val clampedEnd = titleFieldValue.selection.end.coerceIn(0, uiState.title.length)
      titleFieldValue = TextFieldValue(text = uiState.title, selection = TextRange(clampedStart, clampedEnd))
    }
  }

  LaunchedEffect(editorIdentity, uiState.isUnlocked, uiState.isLoaded, uiState.content, isContentFocused) {
    if (!isContentFocused && uiState.content != contentFieldValue.text) {
      val clampedStart = contentFieldValue.selection.start.coerceIn(0, uiState.content.length)
      val clampedEnd = contentFieldValue.selection.end.coerceIn(0, uiState.content.length)
      contentFieldValue = TextFieldValue(text = uiState.content, selection = TextRange(clampedStart, clampedEnd))
    }
  }

  var titleFeedbackSpans by remember(editorIdentity) { mutableStateOf<List<WritingIssueSpan>>(emptyList()) }
  var contentFeedbackSpans by remember(editorIdentity) { mutableStateOf<List<WritingIssueSpan>>(emptyList()) }
  var ignoredWords by remember { mutableStateOf<Set<String>>(emptySet()) }
  var dismissedIssueKey by remember { mutableStateOf<String?>(null) }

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

  LaunchedEffect(isEditingActive, isTitleFocused, titleFieldValue.text, ignoredWords, personalDictionary) {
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

  LaunchedEffect(isEditingActive, isContentFocused, contentFieldValue.text, ignoredWords, personalDictionary) {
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

  val handlePickedWallpaperUri: (Uri?) -> Unit = { uri ->
    if (uri != null) {
      onImportWallpaperUri(uri)
    }
  }

  val wallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = handlePickedWallpaperUri,
    )

  val fallbackWallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = handlePickedWallpaperUri,
    )

  val launchWallpaperPicker: () -> Unit = {
    try {
      wallpaperPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackWallpaperPickerLauncher.launch(arrayOf("image/*")) }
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
        showAudioRecorderDialog = true
        onStartAudioRecording()
      },
      onDenied = { permanentlyDenied ->
        if (!permanentlyDenied) {
          scope.launch {
            snackbarHostState.showSnackbar("Microphone permission is needed to record audio.")
          }
        }
      },
    )

  val biometricCapability =
    remember(context) { BiometricAuthHelper.queryStrongBiometricCapability(context) }
  val deviceCredentialCapability =
    remember(context) { BiometricAuthHelper.queryDeviceCredentialCapability(context) }

  val isSensitiveUiActive =
    uiState.isProtected ||
      showSetupDialog ||
      showManageDialog ||
      showChangeAuthDialog ||
      showRecoveryDialog
  DisposableEffect(isSensitiveUiActive) {
    if (isSensitiveUiActive) {
      securityManager?.pushSensitiveAuthScreen()
    }
    onDispose {
      if (isSensitiveUiActive) {
        securityManager?.popSensitiveAuthScreen()
      }
    }
  }

  LaunchedEffect(uiState.isDeleted) {
    if (uiState.isDeleted) {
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

  DisposableEffect(Unit) { onDispose { onFlushSaveAsync() } }

  BackHandler {
    if (isEditingActive) {
      finishEditing()
    } else {
      onFlushSaveAsync()
      onNavigateBack()
    }
  }

  if (showDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteDialog = false },
      title = { Text(stringResource(R.string.delete_dialog_title)) },
      text = { Text(stringResource(R.string.delete_dialog_message)) },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteDialog = false
            onDeleteNote()
          },
          modifier = Modifier.testTag("confirm_delete_button"),
        ) {
          Text(
            text = stringResource(R.string.action_confirm_delete),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteDialog = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  if (showDisclosureDialog) {
    SecurityDisclosureDialog(
      scopeLabel = "Note",
      onContinue = {
        showDisclosureDialog = false
        showSetupDialog = true
      },
      onDismiss = { showDisclosureDialog = false },
    )
  }

  if (showSetupDialog) {
    ProtectionSetupDialog(
      title = "Protect This Note",
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      isBusy = uiState.isAuthBusy,
      errorMessage = uiState.authErrorMessage,
      onConfirm = { method, rawSecret, enableBiometric, enableDeviceCredential, recoveryCode ->
        val finalizeProtect: (Cipher?, Boolean) -> Unit = { unlockedBioCipher, bioHwBacked ->
          onProtectNoteWithRecovery(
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
                    onError = { err -> scope.launch { snackbarHostState.showSnackbar(err) } },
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
            val idRes = onEnsureNoteIdForProtection()
            val noteId = idRes.getOrNull() ?: return@launch
            val bioInit = onPrepareBiometricEnrollCipher(noteId)
            val cipher = bioInit?.cipher
            if (cipher == null) {
              finalizeProtect(null, false)
              snackbarHostState.showSnackbar(
                bioInit?.errorMessage ?: "Fingerprint unavailable; protected with ${method.label}."
              )
            } else {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Confirm your fingerprint for this note",
                negativeButtonText = "Skip fingerprint",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  finalizeProtect(unlockedCipher, bioInit.hardwareBacked)
                },
                onError = { err ->
                  finalizeProtect(null, false)
                  scope.launch { snackbarHostState.showSnackbar(err) }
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
      scopeLabel = "Note",
      status = uiState.securityStatus,
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      onLockNow = {
        showManageDialog = false
        onLockNow()
      },
      onToggleBiometric = { enable ->
        val noteId = uiState.noteId ?: return@ProtectionManageDialog
        if (!enable) {
          onDisableBiometric()
        } else if (activity != null) {
          scope.launch {
            val initRes = onPrepareBiometricEnrollCipher(noteId)
            val cipher = initRes?.cipher
            if (cipher != null) {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Authenticate fingerprint to wrap your note key",
                negativeButtonText = "Cancel",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  onEnableBiometricAfterUnlock(unlockedCipher, initRes.hardwareBacked)
                },
                onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            } else {
              snackbarHostState.showSnackbar(
                initRes?.errorMessage ?: "Unable to initialize fingerprint key."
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
      scopeLabel = "Note",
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
            val cipher = initRes?.cipher
            if (cipher == null) {
              onFailure(initRes?.errorMessage ?: "Fingerprint recovery unavailable.")
            } else {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Recover Protected Note",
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
            title = "Recover Protected Note",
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
              else "Lock method updated and note unlocked."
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
      title = { Text("Remove note protection?") },
      text = {
        Text("This note will be decrypted and stored as a normal unprotected note on your device.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            showRemoveConfirmDialog = false
            onRemoveProtection()
          },
          modifier = Modifier.testTag("confirm_remove_note_protection"),
        ) {
          Text("Remove Protection", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRemoveConfirmDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showAudioRecorderDialog) {
    AudioRecordingDialog(
      title = "Record Audio Note",
      snapshot = recorderSnapshot,
      onStart = onStartAudioRecording,
      onPause = onPauseAudioRecording,
      onResume = onResumeAudioRecording,
      onStopAndSave = {
        onStopAndSaveAudioRecording { res ->
          if (res.isSuccess) {
            showAudioRecorderDialog = false
          }
        }
      },
      onConfirmCancel = {
        onCancelAudioRecording()
        showAudioRecorderDialog = false
      },
    )
  }

  val defaultEditorTextArgb = MaterialTheme.colorScheme.onBackground.toArgb()
  if (showWallpaperDialog) {
    NoteWallpaperPickerDialog(
      noteTitle = uiState.title,
      wallpaperPath = uiState.wallpaperPath,
      onChooseOrReplaceWallpaper = {
        showWallpaperDialog = false
        launchWallpaperPicker()
      },
      onSelectCuratedWallpaper = { assetUri ->
        showWallpaperDialog = false
        onApplyCuratedWallpaper(assetUri)
        scope.launch {
          val analysis =
            CoverContrastHelper.analyzeCoverPath(
              context = context,
              coverPath = assetUri,
              currentTextColorArgb = uiState.textColorArgb ?: defaultEditorTextArgb,
            )
          if (analysis?.needsAdjustment == true) {
            pendingContrastColorArgb = analysis.recommendedTextColorArgb
          }
        }
      },
      onRemoveWallpaper = {
        showWallpaperDialog = false
        onRemoveWallpaper()
      },
      onDismiss = { showWallpaperDialog = false },
    )
  }

  if (showTextColorDialog) {
    com.example.ui.components.TextColorCustomizerDialog(
      title = "Adjust Text Colour",
      currentTextColorArgb = uiState.textColorArgb,
      coverPath = uiState.wallpaperPath,
      previewText = contentFieldValue.text.ifBlank { titleFieldValue.text },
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

  pendingContrastColorArgb?.let { suggestedColor ->
    CoverContrastPromptDialog(
      recommendedColorArgb = suggestedColor,
      onAccept = {
        pendingContrastColorArgb = null
        showTextColorDialog = true
      },
      onDecline = { pendingContrastColorArgb = null },
    )
  }

  val canShare =
    (!uiState.isProtected || uiState.isUnlocked) &&
      (uiState.title.isNotBlank() || uiState.content.isNotBlank())

  var editorWallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(uiState.wallpaperPath, uiState.isProtected, uiState.isUnlocked) {
    val path = uiState.wallpaperPath
    editorWallpaperBitmap =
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

  var coverRegions by remember(uiState.wallpaperPath, uiState.isProtected, uiState.isUnlocked) {
    mutableStateOf<CoverRegionLuminance?>(null)
  }
  LaunchedEffect(uiState.wallpaperPath, uiState.isProtected, uiState.isUnlocked) {
    val path = uiState.wallpaperPath
    coverRegions =
      if (path.isNullOrBlank() || (uiState.isProtected && !uiState.isUnlocked)) {
        null
      } else {
        CoverContrastHelper.analyzeCoverRegions(
          context = context.applicationContext,
          coverPath = path,
        )
      }
  }

  val hasActiveCover = editorWallpaperBitmap != null
  val defaultThemeDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
  val isCoverDark = coverRegions?.overallDark ?: defaultThemeDark
  val isTopCoverDark = coverRegions?.topDark ?: defaultThemeDark
  val isBottomCoverDark = coverRegions?.bottomDark ?: defaultThemeDark

  CoverSystemBarsEffect(
    coverActive = hasActiveCover,
    topDark = isTopCoverDark,
    bottomDark = isBottomCoverDark,
  )

  val topBarForegroundColor =
    if (hasActiveCover) {
      if (isTopCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB)
      else Color(CoverContrastHelper.DARK_INK_ARGB)
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }
  val topBarStarActiveColor =
    if (hasActiveCover) {
      if (isTopCoverDark) Color(0xFFFFD54F) else Color(0xFF9A5B00)
    } else {
      MaterialTheme.colorScheme.secondary
    }
  val bottomMetaColor =
    if (hasActiveCover) {
      if (isBottomCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB).copy(alpha = 0.80f)
      else Color(CoverContrastHelper.DARK_INK_ARGB).copy(alpha = 0.80f)
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }

  Box(modifier = modifier.fillMaxSize()) {
    val fullScreenWallpaper = editorWallpaperBitmap
    if (fullScreenWallpaper != null) {
      // Extend cover artwork edge-to-edge behind status bar, TopAppBar, writing area, and bottom bars
      // with zero distortion and zero unwanted opaque/whitish strips.
      Image(
        bitmap = fullScreenWallpaper,
        contentDescription = "Note wallpaper",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize().testTag("editor_wallpaper_background"),
      )
    }

    Scaffold(
      modifier = Modifier.fillMaxSize().imePadding(),
      containerColor = Color.Transparent,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          modifier = Modifier.testTag("editor_top_app_bar"),
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = Color.Transparent,
              scrolledContainerColor =
                if (hasActiveCover) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerLow,
              navigationIconContentColor = topBarForegroundColor,
              titleContentColor = topBarForegroundColor,
              actionIconContentColor = topBarForegroundColor,
            ),
          navigationIcon = {
            IconButton(
              onClick = {
                onFlushSaveAsync()
                onNavigateBack()
              },
              modifier = Modifier.testTag("editor_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = topBarForegroundColor,
              )
            }
          },
          title = {
            val statusLabel =
              when {
                uiState.isProtected && !uiState.isUnlocked -> "Locked"
                uiState.saveStatus == SaveStatus.SAVING -> stringResource(R.string.status_saving)
                uiState.saveStatus == SaveStatus.SAVED -> stringResource(R.string.status_saved)
                uiState.saveStatus == SaveStatus.ERROR -> "Save failed"
                else -> ""
              }
            if (statusLabel.isNotEmpty()) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color =
                  if (hasActiveCover) {
                    if (isTopCoverDark) Color.Black.copy(alpha = 0.28f)
                    else Color.White.copy(alpha = 0.72f)
                  } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                  },
                modifier = Modifier.testTag("editor_save_status"),
              ) {
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = topBarForegroundColor,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          },
          actions = {
            if (isEditingActive && (!uiState.isProtected || uiState.isUnlocked)) {
              IconButton(
                onClick = finishEditing,
                modifier = Modifier.testTag("editor_done_editing_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = "Finish editing",
                  tint =
                    if (hasActiveCover) topBarForegroundColor else MaterialTheme.colorScheme.primary,
                )
              }
            }
            if (!uiState.isProtected || uiState.isUnlocked) {
              // Visible Share action directly in the top toolbar
              IconButton(
                onClick = {
                  when (NoteShareHelper.shareNote(context, uiState.title, uiState.content)) {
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
                },
                modifier = Modifier.testTag("editor_share_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Share,
                  contentDescription = "Share note",
                  tint = topBarForegroundColor,
                )
              }
              if (!uiState.isDailyAffirmation) {
                IconButton(
                  onClick = { audioPermissionController.requestAudioPermission() },
                  modifier = Modifier.testTag("editor_audio_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.action_record_audio),
                    tint = topBarForegroundColor,
                  )
                }
              }
              IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier.testTag("editor_favourite_button"),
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
              Box {
                IconButton(
                  onClick = { showEditorMoreMenu = true },
                  modifier = Modifier.testTag("editor_more_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    tint = topBarForegroundColor,
                  )
                }
                DropdownMenu(
                  expanded = showEditorMoreMenu,
                  onDismissRequest = { showEditorMoreMenu = false },
                  modifier = Modifier.testTag("editor_more_menu"),
                ) {
                DropdownMenuItem(
                  text = { Text("Share") },
                  enabled = canShare || uiState.title.isBlank(),
                  leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Share, contentDescription = null)
                  },
                  onClick = {
                    showEditorMoreMenu = false
                    when (NoteShareHelper.shareNote(context, uiState.title, uiState.content)) {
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
                  },
                  modifier = Modifier.testTag("editor_share_menu_item"),
                )
                if (!uiState.isProtected) {
                  DropdownMenuItem(
                    text = {
                      Text(
                        if (uiState.isDailyAffirmation) "Remove from Affirmations"
                        else "Mark as Daily Affirmation"
                      )
                    },
                    leadingIcon = {
                      Icon(imageVector = Icons.Rounded.Spa, contentDescription = null)
                    },
                    onClick = {
                      showEditorMoreMenu = false
                      onToggleDailyAffirmation()
                    },
                    modifier = Modifier.testTag("editor_affirmation_button"),
                  )
                }
                if (!uiState.isDailyAffirmation) {
                  DropdownMenuItem(
                    text = {
                      Text(if (uiState.isProtected) "Manage note lock" else "Lock note")
                    },
                    leadingIcon = {
                      Icon(
                        imageVector =
                          if (uiState.isProtected) Icons.Rounded.Lock else Icons.Outlined.Lock,
                        contentDescription = null,
                      )
                    },
                    onClick = {
                      showEditorMoreMenu = false
                      if (!uiState.isLoaded) return@DropdownMenuItem
                      if (uiState.isProtected) showManageDialog = true else showDisclosureDialog = true
                    },
                    modifier = Modifier.testTag("editor_protection_button"),
                  )
                }
                DropdownMenuItem(
                  text = {
                    Text(
                      if (uiState.wallpaperPath == null) "Add Cover / Wallpaper"
                      else "Replace Cover / Wallpaper"
                    )
                  },
                  leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Image, contentDescription = null)
                  },
                  onClick = {
                    showEditorMoreMenu = false
                    showWallpaperDialog = true
                  },
                  modifier = Modifier.testTag("editor_wallpaper_menu_item"),
                )
                DropdownMenuItem(
                  text = { Text("Adjust text colour") },
                  leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Palette, contentDescription = null)
                  },
                  onClick = {
                    showEditorMoreMenu = false
                    showTextColorDialog = true
                  },
                  modifier = Modifier.testTag("editor_toggle_text_color_menu_item"),
                )
                DropdownMenuItem(
                  text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Outlined.Delete,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.error,
                    )
                  },
                  onClick = {
                    showEditorMoreMenu = false
                    showDeleteDialog = true
                  },
                  modifier = Modifier.testTag("editor_delete_menu_item"),
                )
              }
            }
          }
        },
      )
    },
    bottomBar = {
      if (activeIssuePair != null && uiState.isLoaded && (!uiState.isProtected || uiState.isUnlocked)) {
        val (isTitleIssue, issue) = activeIssuePair
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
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
                  onTitleChange(updated)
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
                  onContentChange(updated)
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
        scope = ProtectedScope.NOTE,
        status = uiState.securityStatus,
        biometricAvailableOnDevice = biometricCapability.canAuthenticateStrong,
        isBusy = uiState.isAuthBusy,
        errorMessage = uiState.authErrorMessage,
        onSubmitCredential = onUnlockWithCredential,
        onRequestBiometricUnlock = {
          if (activity != null) {
            scope.launch {
              val initRes = onPrepareBiometricUnlockCipher()
              val cipher = initRes?.cipher
              if (cipher != null) {
                BiometricAuthHelper.authenticateWithCryptoObject(
                  activity = activity,
                  title = "Unlock Protected Note",
                  subtitle = "Verify your fingerprint to decrypt",
                  negativeButtonText = "Use ${uiState.securityStatus.authMethod?.label ?: "credential"}",
                  cipher = cipher,
                  onAuthenticated = onUnlockWithBiometricCipher,
                  onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                )
              } else {
                snackbarHostState.showSnackbar(
                  initRes?.errorMessage ?: "Fingerprint unavailable; use your primary credential."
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

    val isDarkSurfaceForRainbow = isCoverDark
    val isRainbowPopActive = com.example.ui.components.isRainbowPopColor(uiState.textColorArgb)
    val effectiveWritingTextColor =
      when {
        isRainbowPopActive ->
          Color(com.example.ui.components.TextColorPaletteCatalog.fallbackInkForRainbow(isDarkSurfaceForRainbow))
        uiState.textColorArgb != null -> Color(uiState.textColorArgb)
        hasActiveCover ->
          if (isCoverDark) Color(CoverContrastHelper.LIGHT_INK_ARGB)
          else Color(CoverContrastHelper.DARK_INK_ARGB)
        else -> MaterialTheme.colorScheme.onBackground
      }
    val titleVisualTransformation =
      remember(isRainbowPopActive, isDarkSurfaceForRainbow) {
        if (isRainbowPopActive) {
          com.example.ui.components.TextColorPaletteCatalog.rainbowPopVisualTransformation(
            isDarkBackground = isDarkSurfaceForRainbow
          )
        } else {
          androidx.compose.ui.text.input.VisualTransformation.None
        }
      }
    val activeSurfaceConfig =
      if (uiState.isDailyAffirmation) EditorWritingSurfaceConfig() else writingSurfaceConfig

    NotebookWritingSurfaceContainer(
      config = activeSurfaceConfig,
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 680.dp)
            .align(Alignment.TopCenter)
            .verticalScroll(rememberScrollState())
            .padding(
              horizontal = if (activeSurfaceConfig.bindingEnabled) 8.dp else 24.dp,
              vertical = if (activeSurfaceConfig.bindingEnabled) 8.dp else 12.dp,
            )
      ) {
        if (uiState.isDailyAffirmation) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Text(
                text = "AFFIRMATION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
            TextButton(
              onClick = onSetAsCurrentDailyAffirmation,
              enabled = !uiState.isSelectedDailyAffirmation,
              modifier = Modifier.testTag("editor_set_daily_button"),
            ) {
              Text(
                text =
                  if (uiState.isSelectedDailyAffirmation) "Current Daily Affirmation"
                  else "Set as Daily",
                style = MaterialTheme.typography.labelMedium,
              )
            }
          }
        }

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
              onTitleChange(processed.text)
            }
          },
          feedbackSpans = titleFeedbackSpans,
          isFeedbackVisible = isEditingActive && isTitleFocused,
          onFocusChanged = { focused -> isTitleFocused = focused },
          visualTransformation = titleVisualTransformation,
          textStyle =
            MaterialTheme.typography.headlineMedium.copy(
              color = effectiveWritingTextColor
            ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          modifier = Modifier.fillMaxWidth().testTag("editor_title_input"),
          placeholder = {
            Text(
              text = stringResource(R.string.editor_title_hint),
              style = MaterialTheme.typography.headlineMedium,
              color = effectiveWritingTextColor.copy(alpha = 0.55f),
            )
          },
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = effectiveWritingTextColor.copy(alpha = 0.22f))
        Spacer(modifier = Modifier.height(16.dp))

        val listMarkerColor = MaterialTheme.colorScheme.primary
        val listVisualTransformation =
          remember(listMarkerColor, isRainbowPopActive, isDarkSurfaceForRainbow) {
            val baseList = AutoListFormatter.visualTransformation(markerColor = listMarkerColor)
            if (isRainbowPopActive) {
              com.example.ui.components.TextColorPaletteCatalog.rainbowPopVisualTransformation(
                base = baseList,
                isDarkBackground = isDarkSurfaceForRainbow,
              )
            } else {
              baseList
            }
          }
        val baseBodyStyle = MaterialTheme.typography.bodyLarge
        val resolvedLineHeight =
          if (activeSurfaceConfig.ruledPaperEnabled && activeSurfaceConfig.lineSpacingExtraDp > 0f) {
            (baseBodyStyle.fontSize.value + 10f + activeSurfaceConfig.lineSpacingExtraDp).sp
          } else {
            baseBodyStyle.lineHeight
          }
        JournalFeedbackTextField(
          value = contentFieldValue,
          onValueChange = { next ->
            val processed = AutoListFormatter.processEdit(contentFieldValue, next)
            val textChanged = processed.text != contentFieldValue.text
            contentFieldValue = processed
            if (textChanged) {
              dismissedIssueKey = null
              onContentChange(processed.text)
            }
          },
          feedbackSpans = contentFeedbackSpans,
          isFeedbackVisible = isEditingActive && isContentFocused,
          onFocusChanged = { focused -> isContentFocused = focused },
          visualTransformation = listVisualTransformation,
          writingSurfaceConfig = activeSurfaceConfig,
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
            baseBodyStyle.copy(
              color = effectiveWritingTextColor,
              lineHeight = resolvedLineHeight,
            ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .padding(bottom = 32.dp)
              .focusRequester(contentFocusRequester)
              .testTag("editor_content_input"),
          placeholder = {
            Text(
              text = stringResource(R.string.editor_content_hint),
              style = baseBodyStyle,
              color = effectiveWritingTextColor.copy(alpha = 0.55f),
            )
          },
        )

        if (uiState.audioAttachments.isNotEmpty()) {
          Spacer(modifier = Modifier.height(12.dp))
          AudioAttachmentsSection(
            attachments = uiState.audioAttachments,
            playbackSnapshot = playbackSnapshot,
            onPlayOrTogglePause = onTogglePlayPauseAudio,
            onSeekTo = onSeekAudio,
            onDeleteAttachment = onDeleteAudioAttachment,
          )
        }

        val modifiedText =
          remember(uiState.updatedAt) {
            uiState.updatedAt?.let {
              DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
            }
          }

        if (modifiedText != null) {
          Spacer(modifier = Modifier.height(16.dp))
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            Text(
              text = "Last edited $modifiedText",
              style = MaterialTheme.typography.labelSmall,
              color = bottomMetaColor,
            )
          }
        }
      }
    }
  }
  }
}
