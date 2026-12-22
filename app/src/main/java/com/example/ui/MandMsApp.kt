package com.example.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.audio.AndroidMediaPlayerController
import com.example.audio.AndroidMediaRecorderController
import com.example.ui.screens.AffirmationsScreen
import com.example.ui.screens.JournalLibraryScreen
import com.example.ui.screens.JournalNotebookScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemeBackdrop
import com.example.ui.viewmodel.AffirmationsViewModel
import com.example.ui.viewmodel.JournalLibraryViewModel
import com.example.ui.viewmodel.JournalNotebookViewModel
import com.example.ui.viewmodel.NoteEditorViewModel
import com.example.ui.viewmodel.NotesViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.widget.AffirmationWidgetUpdater

object MandMsRoutes {
  const val NOTES = "notes"
  const val AFFIRMATIONS = "affirmations"
  const val JOURNAL_LIBRARY = "journal_library"
  const val JOURNAL_NOTEBOOK_PATTERN = "journal/{journalId}"
  const val SETTINGS = "settings"
  const val EDITOR_PATTERN = "editor/{noteId}?affirmation={affirmation}"

  fun editor(noteId: Long = -1L, asAffirmation: Boolean = false): String =
    "editor/$noteId?affirmation=$asAffirmation"

  fun journalNotebook(journalId: Long): String = "journal/$journalId"
}

@Composable
fun MandMsApp(
  container: AppContainer,
  widgetLaunchTarget: com.example.WidgetLaunchTarget = com.example.WidgetLaunchTarget(),
  onWidgetTargetConsumed: () -> Unit = {},
) {
  val context = LocalContext.current.applicationContext
  val navController = rememberNavController()

  LaunchedEffect(widgetLaunchTarget.token) {
    if (widgetLaunchTarget.noteId > 0L) {
      navController.navigate(MandMsRoutes.editor(widgetLaunchTarget.noteId)) {
        launchSingleTop = true
      }
      onWidgetTargetConsumed()
    } else if (widgetLaunchTarget.openAffirmations) {
      navController.navigate(MandMsRoutes.AFFIRMATIONS) { launchSingleTop = true }
      onWidgetTargetConsumed()
    }
  }

  val onWidgetDataChanged: suspend () -> Unit = {
    AffirmationWidgetUpdater.updateAllWidgets(context)
  }

  val notesViewModel: NotesViewModel =
    viewModel(
      factory =
        NotesViewModel.provideFactory(
          noteRepository = container.noteRepository,
          preferencesRepository = container.preferencesRepository,
          onWidgetDataChanged = onWidgetDataChanged,
          pendingDeletionManager = container.pendingDeletionManager,
          journalRepository = container.journalRepository,
          securityManager = container.securityManager,
        )
    )
  val affirmationsViewModel: AffirmationsViewModel =
    viewModel(
      factory =
        AffirmationsViewModel.provideFactory(
          container.noteRepository,
          container.preferencesRepository,
          onWidgetDataChanged,
          container.pendingDeletionManager,
        )
    )
  val settingsViewModel: SettingsViewModel =
    viewModel(
      factory =
        SettingsViewModel.provideFactory(
          themeManager = container.themeManager,
          preferencesRepository = container.preferencesRepository,
          backupManager = container.deviceBackupManager,
          exportManager = container.deviceExportManager,
          securityManager = container.securityManager,
          onWidgetDataChanged = onWidgetDataChanged,
        )
    )
  val journalLibraryViewModel: JournalLibraryViewModel =
    viewModel(
      factory =
        JournalLibraryViewModel.provideFactory(
          journalRepository = container.journalRepository,
          preferencesRepository = container.preferencesRepository,
          audioAttachmentRepository = container.audioAttachmentRepository,
          recorderControllerFactory = { AndroidMediaRecorderController(context) },
          pendingDeletionManager = container.pendingDeletionManager,
          securityManager = container.securityManager,
        )
    )

  val notesUiState by notesViewModel.uiState.collectAsStateWithLifecycle()
  val notesErrorMessage by notesViewModel.errorMessage.collectAsStateWithLifecycle()
  val affirmationsUiState by affirmationsViewModel.uiState.collectAsStateWithLifecycle()
  val journalLibraryUiState by journalLibraryViewModel.uiState.collectAsStateWithLifecycle()
  val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
  val appFontFamily by settingsViewModel.appFontFamily.collectAsStateWithLifecycle()
  val appAccentPreset by settingsViewModel.appAccentPreset.collectAsStateWithLifecycle()
  val appAccentCustomColorArgb by
    settingsViewModel.appAccentCustomColorArgb.collectAsStateWithLifecycle()
  val randomizeThemeOnLaunch by
    settingsViewModel.randomizeThemeOnLaunch.collectAsStateWithLifecycle()
  val notebookRimEnabled by settingsViewModel.notebookRimEnabled.collectAsStateWithLifecycle()
  val notebookBindingConfig by settingsViewModel.notebookBindingConfig.collectAsStateWithLifecycle()
  val personalDictionary by settingsViewModel.personalDictionary.collectAsStateWithLifecycle()
  val remindersEnabled by settingsViewModel.remindersEnabled.collectAsStateWithLifecycle()
  val transparentWallpaper by settingsViewModel.transparentWallpaper.collectAsStateWithLifecycle()
  val wallpaperError by settingsViewModel.wallpaperError.collectAsStateWithLifecycle()
  val widgetDefaults by settingsViewModel.widgetDefaults.collectAsStateWithLifecycle()
  val homeSortOrder by settingsViewModel.homeSortOrder.collectAsStateWithLifecycle()
  val journalLibraryViewMode by settingsViewModel.journalLibraryViewMode.collectAsStateWithLifecycle()
  val protectedOverviews by settingsViewModel.protectedOverviews.collectAsStateWithLifecycle()
  val backupExportState by settingsViewModel.backupExportState.collectAsStateWithLifecycle()

  AppThemeBackdrop(themeMode = themeMode, wallpaperConfig = transparentWallpaper) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
      NavHost(
        navController = navController,
        startDestination = MandMsRoutes.NOTES,
        modifier = Modifier.fillMaxSize(),
      ) {
        composable(MandMsRoutes.NOTES) {
          NotesListScreen(
            uiState = notesUiState,
            onSearchQueryChange = notesViewModel::onSearchQueryChange,
            onFilterSelected = notesViewModel::onFilterSelected,
            onNoteClick = { noteId -> navController.navigate(MandMsRoutes.editor(noteId)) },
            onCreateNoteClick = { navController.navigate(MandMsRoutes.editor()) },
            onCreateAffirmationClick = {
              navController.navigate(MandMsRoutes.editor(asAffirmation = true))
            },
            onOpenJournalLibrary = { navController.navigate(MandMsRoutes.JOURNAL_LIBRARY) },
            onOpenAffirmations = { navController.navigate(MandMsRoutes.AFFIRMATIONS) },
            onOpenSettings = { navController.navigate(MandMsRoutes.SETTINGS) },
            onToggleFavourite = notesViewModel::toggleFavourite,
            onDeleteNote = notesViewModel::deleteNote,
            onUndoDelete = notesViewModel::undoPendingDelete,
            onSortOrderSelected = notesViewModel::setSortOrder,
            onToggleViewMode = notesViewModel::toggleCurrentFilterViewMode,
            onJournalClick = { journalId ->
              navController.navigate(MandMsRoutes.journalNotebook(journalId))
            },
            onToggleJournalFavourite = notesViewModel::toggleJournalFavourite,
            onRenameJournal = notesViewModel::renameUnprotectedJournal,
            onImportJournalCoverUri = { journalId, uri ->
              notesViewModel.importJournalCoverImage(context, journalId, uri)
            },
            onApplyCuratedJournalCover = notesViewModel::applyCuratedJournalCover,
            onRemoveJournalCover = notesViewModel::removeJournalCoverImage,
            onSetJournalSpineColor = notesViewModel::setJournalSpineColor,
            onRandomizeJournalSpineColor = notesViewModel::randomizeJournalSpineColor,
            onDeleteJournal = notesViewModel::deleteJournal,
            onImportNoteWallpaperUri = { noteId, uri ->
              notesViewModel.importNoteWallpaper(context, noteId, uri)
            },
            onApplyCuratedNoteWallpaper = notesViewModel::applyCuratedNoteWallpaper,
            onRemoveNoteWallpaper = notesViewModel::removeNoteWallpaper,
            errorMessage = notesErrorMessage,
            onErrorDismissed = notesViewModel::clearError,
          )
        }

        composable(MandMsRoutes.AFFIRMATIONS) {
          AffirmationsScreen(
            uiState = affirmationsUiState,
            onNoteClick = { noteId -> navController.navigate(MandMsRoutes.editor(noteId)) },
            onCreateAffirmationClick = {
              navController.navigate(MandMsRoutes.editor(asAffirmation = true))
            },
            onSelectDailyAffirmation = affirmationsViewModel::selectDailyAffirmation,
            onToggleFavourite = affirmationsViewModel::toggleFavourite,
            onDeleteAffirmation = affirmationsViewModel::deleteAffirmation,
            onUndoDelete = affirmationsViewModel::undoPendingDelete,
            onGenerateRandomAffirmation = affirmationsViewModel::generateRandomAffirmation,
            onSelectInspirationCategory = affirmationsViewModel::selectInspirationCategory,
            onSaveRandomSuggestion = affirmationsViewModel::saveRandomSuggestion,
            onDismissRandomSuggestion = affirmationsViewModel::dismissRandomSuggestion,
            onNavigateBack = { navController.popBackStack() },
            onStatusMessageDismissed = affirmationsViewModel::clearStatusMessage,
            onErrorDismissed = affirmationsViewModel::clearError,
          )
        }

        composable(MandMsRoutes.JOURNAL_LIBRARY) {
          val libraryRecorderSnapshot by
            journalLibraryViewModel.recorderSnapshot.collectAsStateWithLifecycle()
          JournalLibraryScreen(
            uiState = journalLibraryUiState,
            onOpenJournal = { journalId ->
              navController.navigate(MandMsRoutes.journalNotebook(journalId))
            },
            onCreateJournal = { customName ->
              journalLibraryViewModel.createJournal(customName) { newJournalId ->
                navController.navigate(MandMsRoutes.journalNotebook(newJournalId))
              }
            },
            onRenameJournal = journalLibraryViewModel::renameUnprotectedJournal,
            onDeleteJournal = journalLibraryViewModel::deleteJournal,
            onToggleFavourite = journalLibraryViewModel::toggleFavourite,
            onImportCoverUri = { journalId, uri ->
              journalLibraryViewModel.importCoverImage(context, journalId, uri)
            },
            onApplyCuratedCover = journalLibraryViewModel::applyCuratedCoverImage,
            onRemoveCover = journalLibraryViewModel::removeCoverImage,
            onSetSpineColor = journalLibraryViewModel::setSpineColor,
            onRandomizeSpineColor = journalLibraryViewModel::randomizeSpineColor,
            onToggleViewMode = journalLibraryViewModel::toggleViewMode,
            onUndoDelete = journalLibraryViewModel::undoPendingDelete,
            onNavigateBack = { navController.popBackStack() },
            onErrorDismissed = journalLibraryViewModel::clearError,
            recorderSnapshot = libraryRecorderSnapshot,
            onStartAudioJournalRecording = journalLibraryViewModel::startAudioJournalRecording,
            onPauseAudioJournalRecording = journalLibraryViewModel::pauseAudioJournalRecording,
            onResumeAudioJournalRecording = journalLibraryViewModel::resumeAudioJournalRecording,
            onStopAndSaveAudioJournal = { title ->
              journalLibraryViewModel.stopAndSaveAudioJournal(title) { newJournalId ->
                navController.navigate(MandMsRoutes.journalNotebook(newJournalId))
              }
            },
            onCancelAudioJournalRecording = journalLibraryViewModel::cancelAudioJournalRecording,
            onHostStop = journalLibraryViewModel::onHostStop,
          )
        }

        composable(
          route = MandMsRoutes.JOURNAL_NOTEBOOK_PATTERN,
          arguments =
            listOf(
              navArgument("journalId") {
                type = NavType.LongType
              }
            ),
        ) { backStackEntry ->
          val journalId = backStackEntry.arguments?.getLong("journalId") ?: -1L
          val journalViewModel: JournalNotebookViewModel =
            viewModel(
              key = "journal_$journalId",
              factory =
                JournalNotebookViewModel.provideFactory(
                  journalId = journalId,
                  journalRepository = container.journalRepository,
                  preferencesRepository = container.preferencesRepository,
                  securityManager = container.securityManager,
                  audioAttachmentRepository = container.audioAttachmentRepository,
                  recorderControllerFactory = { AndroidMediaRecorderController(context) },
                  playerControllerFactory = { AndroidMediaPlayerController(context) },
                ),
            )
          val journalState by journalViewModel.uiState.collectAsStateWithLifecycle()
          val journalRecorderSnapshot by
            journalViewModel.recorderSnapshot.collectAsStateWithLifecycle()
          val journalPlaybackSnapshot by
            journalViewModel.playbackSnapshot.collectAsStateWithLifecycle()

          JournalNotebookScreen(
            uiState = journalState,
            securityManager = container.securityManager,
            onPageTitleChange = journalViewModel::onPageTitleChange,
            onPageContentChange = journalViewModel::onPageContentChange,
            onPreviousPage = journalViewModel::previousPage,
            onNextPage = journalViewModel::nextPage,
            onSelectPage = journalViewModel::selectPage,
            onCreateNewPage = journalViewModel::createNewPage,
            onRenameJournal = journalViewModel::renameJournal,
            onUpdateCoverImage = journalViewModel::updateCoverImage,
            onFlushSaveAsync = journalViewModel::flushSaveAsync,
            onUnlockWithCredential = journalViewModel::unlockWithCredential,
            onPrepareBiometricUnlockCipher = journalViewModel::prepareBiometricUnlockCipher,
            onUnlockWithBiometricCipher = journalViewModel::unlockWithBiometricCipher,
            onPrepareBiometricEnrollCipher = journalViewModel::prepareBiometricEnrollmentCipher,
            onProtectJournal = journalViewModel::protectJournal,
            onProtectJournalWithRecovery = journalViewModel::protectJournalWithRecovery,
            onLockNow = journalViewModel::lockJournalNow,
            onEnableBiometricAfterUnlock = journalViewModel::enableBiometricAfterUnlock,
            onDisableBiometric = journalViewModel::disableBiometric,
            onPrepareDeviceCredentialKey = journalViewModel::prepareDeviceCredentialEnrollmentKey,
            onEnrollDeviceCredentialAfterUnlock = journalViewModel::enrollDeviceCredentialAfterUnlock,
            onDisableDeviceCredential = journalViewModel::disableDeviceCredential,
            onRegenerateRecoveryCode = journalViewModel::enableOrRegenerateRecoveryCodeAfterUnlock,
            onVerifyRecoveryCode = journalViewModel::verifyRecoveryCode,
            onVerifyDeviceCredentialForRecovery = journalViewModel::verifyDeviceCredentialForRecovery,
            onVerifyBiometricForRecovery = journalViewModel::verifyBiometricForRecovery,
            onResetPrimaryCredentialAfterRecovery = journalViewModel::resetPrimaryCredentialAfterRecovery,
            onChangeAuthMethod = journalViewModel::changeAuthMethod,
            onRemoveProtection = journalViewModel::removeProtection,
            onNavigateBack = { navController.popBackStack() },
            onErrorDismissed = journalViewModel::clearError,
            recorderSnapshot = journalRecorderSnapshot,
            playbackSnapshot = journalPlaybackSnapshot,
            onStartAudioRecording = journalViewModel::startAudioRecording,
            onPauseAudioRecording = journalViewModel::pauseAudioRecording,
            onResumeAudioRecording = journalViewModel::resumeAudioRecording,
            onStopAndSaveAudioRecording = journalViewModel::stopAndSaveAudioRecording,
            onCancelAudioRecording = journalViewModel::cancelAudioRecording,
            onTogglePlayPauseAudio = journalViewModel::togglePlayPauseAudio,
            onSeekAudio = journalViewModel::seekAudio,
            onDeleteAudioAttachment = journalViewModel::deleteAudioAttachment,
            onHostStop = journalViewModel::onHostStop,
            externalFeedbackEngine = container.writingFeedbackEngine,
            personalDictionary = personalDictionary,
            onAddWordToDictionary = settingsViewModel::addWordToPersonalDictionary,
            onImportCoverUri = { uri -> journalViewModel.importCoverImage(context, uri) },
            onSetSpineColor = journalViewModel::setSpineColor,
            onRandomizeSpineColor = journalViewModel::randomizeSpineColor,
            onToggleFavourite = journalViewModel::toggleFavourite,
          )
        }

        composable(MandMsRoutes.SETTINGS) {
          SettingsScreen(
            themeMode = themeMode,
            appFontFamily = appFontFamily,
            appAccentPreset = appAccentPreset,
            appAccentCustomColorArgb = appAccentCustomColorArgb,
            randomizeThemeOnLaunch = randomizeThemeOnLaunch,
            notebookRimEnabled = notebookRimEnabled,
            notebookBindingConfig = notebookBindingConfig,
            personalDictionary = personalDictionary,
            remindersEnabled = remindersEnabled,
            hunspellEntryCount = container.hunspellDictionaryEngine.entryCount,
            hunspellLoaded = container.hunspellDictionaryEngine.isLoaded,
            transparentWallpaper = transparentWallpaper,
            wallpaperError = wallpaperError,
            widgetDefaults = widgetDefaults,
            homeSortOrder = homeSortOrder,
            journalLibraryViewMode = journalLibraryViewMode,
            protectedOverviews = protectedOverviews,
            onThemeModeSelected = settingsViewModel::setThemeMode,
            onAppFontFamilySelected = settingsViewModel::setAppFontFamily,
            onAppAccentPresetSelected = settingsViewModel::setAppAccentPreset,
            onCustomAccentColorChanged = settingsViewModel::setCustomAccentColor,
            onRandomizeTheme = settingsViewModel::randomizeTheme,
            onRandomizeThemeOnLaunchChanged = settingsViewModel::setRandomizeThemeOnLaunch,
            onNotebookRimEnabledChanged = settingsViewModel::setNotebookRimEnabled,
            onBindingModeSelected = settingsViewModel::setBindingMode,
            onBindingColorSelected = settingsViewModel::setBindingColorArgb,
            onRegenerateRandomBinding = settingsViewModel::regenerateRandomBindingColor,
            onRemoveWordFromDictionary = settingsViewModel::removeWordFromPersonalDictionary,
            onRemindersEnabledChanged = settingsViewModel::setRemindersEnabled,
            onHomeSortOrderSelected = settingsViewModel::setHomeSortOrder,
            onJournalLibraryViewModeSelected = settingsViewModel::setJournalLibraryViewMode,
            onWallpaperSelected = { uri -> settingsViewModel.saveWallpaperFromUri(context, uri) },
            onRemoveWallpaper = { settingsViewModel.removeWallpaper(context) },
            onClearWallpaperError = settingsViewModel::clearWallpaperError,
            onDefaultWidgetColorPresetSelected = settingsViewModel::setDefaultWidgetColorPreset,
            onDefaultWidgetCustomColorChanged = settingsViewModel::setDefaultWidgetCustomColor,
            onDefaultWidgetTextSizeChanged = settingsViewModel::setDefaultWidgetTextSize,
            onDefaultWidgetFontFamilySelected = settingsViewModel::setDefaultWidgetFontFamily,
            onDefaultWidgetLayoutPresetSelected = settingsViewModel::setDefaultWidgetLayoutPreset,
            onDefaultWidgetAppearanceModeSelected =
              settingsViewModel::setDefaultWidgetAppearanceMode,
            onLoadWidgetConfig = container.preferencesRepository::getWidgetConfig,
            onUpdateActiveWidgetFont = settingsViewModel::updateActiveWidgetFontFamily,
            backupExportState = backupExportState,
            suggestedBackupFileName = settingsViewModel::suggestedBackupFileName,
            onOpenCreateBackupDialog = settingsViewModel::openCreateBackupDialog,
            onDismissCreateBackupDialog = settingsViewModel::dismissCreateBackupDialog,
            onStoreBackupPassword = settingsViewModel::storeBackupPasswordAndAwaitDestination,
            onBackupDestinationCancelled = settingsViewModel::onBackupDestinationCancelled,
            onCreateBackupAtUri = settingsViewModel::createBackupAtUri,
            onDismissBackupCreateReport = settingsViewModel::dismissBackupCreateReport,
            onRestoreFilePicked = settingsViewModel::onRestoreFilePicked,
            onDismissRestorePasswordDialog = settingsViewModel::dismissRestorePasswordDialog,
            onVerifyRestorePassword = settingsViewModel::verifyRestoreBackupPassword,
            onCancelRestorePreview = settingsViewModel::cancelRestorePreview,
            onConfirmCommitRestore = settingsViewModel::confirmAndCommitRestore,
            onDismissRestoreReport = settingsViewModel::dismissRestoreReport,
            onCancelBackupExportOperation = settingsViewModel::cancelActiveOperation,
            onOpenExportDialog = settingsViewModel::openExportDialog,
            onDismissExportDialog = settingsViewModel::dismissExportDialog,
            onSetExportFormat = settingsViewModel::setExportFormat,
            onSetIncludeCoverImages = settingsViewModel::setIncludeCoverImages,
            onSetIncludeAudioRecordings = settingsViewModel::setIncludeAudioRecordings,
            onSelectAllUnlockedForExport = settingsViewModel::selectAllUnlockedForExport,
            onClearExportSelection = settingsViewModel::clearExportSelection,
            onExportItemClicked = settingsViewModel::onExportItemClicked,
            shouldUseFolderPickerForExport = settingsViewModel::shouldUseFolderPickerForExport,
            suggestedSingleExportFileName = settingsViewModel::suggestedSingleExportFileName,
            onExportSingleFileToUri = settingsViewModel::exportSingleFileToUri,
            onExportFolderUri = { uri ->
              settingsViewModel.exportSelectedToFolderUri(context, uri)
            },
            onDismissExportReport = settingsViewModel::dismissExportReport,
            onDismissPendingUnlock = settingsViewModel::dismissPendingUnlock,
            onSubmitUnlockCredential = settingsViewModel::submitUnlockCredential,
            onPrepareBiometricUnlockCipherForPending =
              settingsViewModel::prepareBiometricUnlockCipherForPending,
            onUnlockPendingWithBiometricCipher =
              settingsViewModel::unlockPendingWithBiometricCipher,
            onOpenForgotRecoveryForPendingUnlock =
              settingsViewModel::openForgotRecoveryForPendingUnlock,
            onUnlockProtectedOverview = settingsViewModel::requestSecurityOverviewUnlock,
            onRecoverProtectedOverview = settingsViewModel::openRecoveryForProtectedItem,
            onDismissPendingRecovery = settingsViewModel::dismissPendingRecovery,
            onVerifyRecoveryCodeForPending = settingsViewModel::verifyRecoveryCodeForPending,
            onPrepareBiometricUnlockCipherForRecovery =
              settingsViewModel::prepareBiometricUnlockCipherForRecovery,
            onVerifyBiometricForPending = settingsViewModel::verifyBiometricForPending,
            onVerifyDeviceCredentialForPending =
              settingsViewModel::verifyDeviceCredentialForPending,
            onResetPrimaryCredentialForPending =
              settingsViewModel::resetPrimaryCredentialForPending,
            onRefreshProtectedOverviews = settingsViewModel::refreshProtectedOverviews,
            onRequestPostRestoreUnlock = settingsViewModel::requestPostRestoreUnlock,
            isItemCurrentlyUnlocked = settingsViewModel::isItemCurrentlyUnlocked,
            onPrepareBiometricEnrollCipher = settingsViewModel::prepareBiometricEnrollCipher,
            onEnableBiometricForRestoredItem = settingsViewModel::enableBiometricForRestoredItem,
            onClearBackupExportMessages = settingsViewModel::clearBackupExportMessages,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(
          route = MandMsRoutes.EDITOR_PATTERN,
          arguments =
            listOf(
              navArgument("noteId") {
                type = NavType.LongType
                defaultValue = -1L
              },
              navArgument("affirmation") {
                type = NavType.BoolType
                defaultValue = false
              },
            ),
        ) { backStackEntry ->
          val noteId = backStackEntry.arguments?.getLong("noteId") ?: -1L
          val asAffirmation = backStackEntry.arguments?.getBoolean("affirmation") ?: false
          val editorViewModel: NoteEditorViewModel =
            viewModel(
              key = "editor_${noteId}_$asAffirmation",
              factory =
                NoteEditorViewModel.provideFactory(
                  noteId = noteId,
                  initialAsAffirmation = asAffirmation,
                  noteRepository = container.noteRepository,
                  preferencesRepository = container.preferencesRepository,
                  securityManager = container.securityManager,
                  onWidgetDataChanged = onWidgetDataChanged,
                  audioAttachmentRepository = container.audioAttachmentRepository,
                  recorderControllerFactory = { AndroidMediaRecorderController(context) },
                  playerControllerFactory = { AndroidMediaPlayerController(context) },
                  pendingDeletionManager = container.pendingDeletionManager,
                ),
            )
          val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()
          val editorRecorderSnapshot by
            editorViewModel.recorderSnapshot.collectAsStateWithLifecycle()
          val editorPlaybackSnapshot by
            editorViewModel.playbackSnapshot.collectAsStateWithLifecycle()

          NoteEditorScreen(
            uiState = editorState,
            securityManager = container.securityManager,
            onTitleChange = editorViewModel::onTitleChange,
            onContentChange = editorViewModel::onContentChange,
            onToggleFavourite = editorViewModel::toggleFavourite,
            onToggleDailyAffirmation = editorViewModel::toggleDailyAffirmation,
            onSetAsCurrentDailyAffirmation = editorViewModel::setAsCurrentDailyAffirmation,
            onDeleteNote = editorViewModel::deleteNote,
            onFlushSaveAsync = editorViewModel::flushSaveAsync,
            onNavigateBack = { navController.popBackStack() },
            onErrorDismissed = editorViewModel::clearError,
            onUnlockWithCredential = editorViewModel::unlockWithCredential,
            onPrepareBiometricUnlockCipher = editorViewModel::prepareBiometricUnlockCipher,
            onUnlockWithBiometricCipher = editorViewModel::unlockWithBiometricCipher,
            onEnsureNoteIdForProtection = editorViewModel::ensureNoteIdForProtection,
            onPrepareBiometricEnrollCipher = editorViewModel::prepareBiometricEnrollmentCipher,
            onProtectNote = editorViewModel::protectCurrentNote,
            onProtectNoteWithRecovery = editorViewModel::protectNoteWithRecovery,
            onLockNow = editorViewModel::lockNoteNow,
            onEnableBiometricAfterUnlock = editorViewModel::enableBiometricAfterUnlock,
            onDisableBiometric = editorViewModel::disableBiometric,
            onPrepareDeviceCredentialKey = editorViewModel::prepareDeviceCredentialEnrollmentKey,
            onEnrollDeviceCredentialAfterUnlock = editorViewModel::enrollDeviceCredentialAfterUnlock,
            onDisableDeviceCredential = editorViewModel::disableDeviceCredential,
            onRegenerateRecoveryCode = editorViewModel::enableOrRegenerateRecoveryCodeAfterUnlock,
            onVerifyRecoveryCode = editorViewModel::verifyRecoveryCode,
            onVerifyDeviceCredentialForRecovery = editorViewModel::verifyDeviceCredentialForRecovery,
            onVerifyBiometricForRecovery = editorViewModel::verifyBiometricForRecovery,
            onResetPrimaryCredentialAfterRecovery = editorViewModel::resetPrimaryCredentialAfterRecovery,
            onChangeAuthMethod = editorViewModel::changeAuthMethod,
            onRemoveProtection = editorViewModel::removeProtection,
            recorderSnapshot = editorRecorderSnapshot,
            playbackSnapshot = editorPlaybackSnapshot,
            onStartAudioRecording = editorViewModel::startAudioRecording,
            onPauseAudioRecording = editorViewModel::pauseAudioRecording,
            onResumeAudioRecording = editorViewModel::resumeAudioRecording,
            onStopAndSaveAudioRecording = editorViewModel::stopAndSaveAudioRecording,
            onCancelAudioRecording = editorViewModel::cancelAudioRecording,
            onTogglePlayPauseAudio = editorViewModel::togglePlayPauseAudio,
            onSeekAudio = editorViewModel::seekAudio,
            onDeleteAudioAttachment = editorViewModel::deleteAudioAttachment,
            onHostStop = editorViewModel::onHostStop,
            onImportWallpaperUri = { uri -> editorViewModel.importWallpaperImage(context, uri) },
            onApplyCuratedWallpaper = editorViewModel::applyCuratedWallpaper,
            onRemoveWallpaper = editorViewModel::removeWallpaperImage,
            externalFeedbackEngine = container.writingFeedbackEngine,
            personalDictionary = personalDictionary,
            onAddWordToDictionary = settingsViewModel::addWordToPersonalDictionary,
          )
        }
      }
    }
  }
}
