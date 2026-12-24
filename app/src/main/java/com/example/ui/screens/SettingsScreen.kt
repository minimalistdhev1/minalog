package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.backup.ExportFormat
import com.example.backup.ExportableItem
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.FontCategory
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCipherInitResult
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedItemOverview
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.backup.BackupAndExportSection
import com.example.ui.backup.BackupCreatePasswordDialog
import com.example.ui.backup.BackupCreateReportDialog
import com.example.ui.backup.ExportReportDialog
import com.example.ui.backup.ExportToDeviceDialog
import com.example.ui.backup.OperationProgressDialog
import com.example.ui.backup.RestorePasswordDialog
import com.example.ui.backup.RestorePreviewDialog
import com.example.ui.backup.RestoreReportDialog
import com.example.ui.backup.SettingsSecurityUnlockDialog
import com.example.ui.security.SecurityRecoveryDialog
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.BackupExportUiState
import com.example.widget.AffirmationWidgetProvider
import javax.crypto.Cipher
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  themeMode: ThemeMode,
  appFontFamily: AppFontFamily,
  appFontWeight: AppFontWeight = AppFontWeight.REGULAR,
  appAccentPreset: AppAccentPreset = AppAccentPreset.FOREST_GREEN,
  appAccentCustomColorArgb: Int = AppAccentPreset.FOREST_GREEN.primaryLightArgb,
  randomizeThemeOnLaunch: Boolean = false,
  notebookRimEnabled: Boolean = true,
  notebookBindingConfig: com.example.data.preferences.NotebookBindingConfig =
    com.example.data.preferences.NotebookBindingConfig(enabled = notebookRimEnabled),
  personalDictionary: Set<String> = emptySet(),
  remindersEnabled: Boolean = false,
  hunspellEntryCount: Int = 0,
  hunspellLoaded: Boolean = false,
  transparentWallpaper: TransparentWallpaperConfig = TransparentWallpaperConfig(),
  wallpaperError: String? = null,
  widgetDefaults: WidgetDefaultsConfig,
  homeSortOrder: HomeSortOrder = HomeSortOrder.NEWEST_FIRST,
  journalLibraryViewMode: JournalLibraryViewMode = JournalLibraryViewMode.LIST,
  notesWritingSurfaceConfig: com.example.data.preferences.EditorWritingSurfaceConfig =
    com.example.data.preferences.EditorWritingSurfaceConfig(),
  journalsWritingSurfaceConfig: com.example.data.preferences.EditorWritingSurfaceConfig =
    com.example.data.preferences.EditorWritingSurfaceConfig(),
  trashItemCount: Int = 0,
  protectedOverviews: List<ProtectedItemOverview> = emptyList(),
  onThemeModeSelected: (ThemeMode) -> Unit,
  onAppFontFamilySelected: (AppFontFamily) -> Unit,
  onAppFontWeightSelected: (AppFontWeight) -> Unit = {},
  onAppAccentPresetSelected: (AppAccentPreset) -> Unit = {},
  onCustomAccentColorChanged: (Int) -> Unit = {},
  onRandomizeTheme: () -> Unit = {},
  onRandomizeThemeOnLaunchChanged: (Boolean) -> Unit = {},
  onNotebookRimEnabledChanged: (Boolean) -> Unit = {},
  onBindingModeSelected: (com.example.data.preferences.BindingMode) -> Unit = {},
  onBindingColorSelected: (Int) -> Unit = {},
  onRegenerateRandomBinding: () -> Unit = {},
  onRemoveWordFromDictionary: (String) -> Unit = {},
  onRemindersEnabledChanged: (Boolean) -> Unit = {},
  onHomeSortOrderSelected: (HomeSortOrder) -> Unit = {},
  onJournalLibraryViewModeSelected: (JournalLibraryViewMode) -> Unit = {},
  onWallpaperSelected: (Uri) -> Unit = {},
  onRemoveWallpaper: () -> Unit = {},
  onClearWallpaperError: () -> Unit = {},
  onDefaultWidgetColorPresetSelected: (WidgetColorPreset) -> Unit,
  onDefaultWidgetCustomColorChanged: (Int) -> Unit,
  onDefaultWidgetTextSizeChanged: (Float) -> Unit,
  onDefaultWidgetFontFamilySelected: (WidgetFontFamily) -> Unit,
  onDefaultWidgetLayoutPresetSelected: (WidgetLayoutPreset) -> Unit = {},
  onDefaultWidgetAppearanceModeSelected: (WidgetAppearanceMode) -> Unit = {},
  onLoadWidgetConfig: suspend (Int) -> WidgetInstanceConfig? = { null },
  onUpdateActiveWidgetFont: (Int, WidgetFontFamily, (WidgetInstanceConfig) -> Unit) -> Unit =
    { _, _, _ -> },
  backupExportState: BackupExportUiState = BackupExportUiState(),
  suggestedBackupFileName: () -> String = { "Minalog_Backup.mmbackup" },
  onOpenCreateBackupDialog: () -> Unit = {},
  onDismissCreateBackupDialog: () -> Unit = {},
  onStoreBackupPassword: (CharArray) -> Unit = {},
  onBackupDestinationCancelled: () -> Unit = {},
  onCreateBackupAtUri: (Uri) -> Unit = {},
  onDismissBackupCreateReport: () -> Unit = {},
  onRestoreFilePicked: (Uri) -> Unit = {},
  onDismissRestorePasswordDialog: () -> Unit = {},
  onVerifyRestorePassword: (CharArray) -> Unit = {},
  onCancelRestorePreview: () -> Unit = {},
  onConfirmCommitRestore: () -> Unit = {},
  onDismissRestoreReport: () -> Unit = {},
  onCancelBackupExportOperation: () -> Unit = {},
  onOpenExportDialog: () -> Unit = {},
  onDismissExportDialog: () -> Unit = {},
  onSetExportFormat: (ExportFormat) -> Unit = {},
  onSetIncludeCoverImages: (Boolean) -> Unit = {},
  onSetIncludeAudioRecordings: (Boolean) -> Unit = {},
  onSelectAllUnlockedForExport: () -> Unit = {},
  onClearExportSelection: () -> Unit = {},
  onExportItemClicked: (ExportableItem) -> Unit = {},
  shouldUseFolderPickerForExport: () -> Boolean = { true },
  suggestedSingleExportFileName: () -> String = { "Minalog_Export.pdf" },
  onExportSingleFileToUri: (Uri) -> Unit = {},
  onExportFolderUri: (Uri) -> Unit = {},
  onDismissExportReport: () -> Unit = {},
  onDismissPendingUnlock: () -> Unit = {},
  onSubmitUnlockCredential: (String) -> Unit = {},
  onPrepareBiometricUnlockCipherForPending: suspend () -> BiometricCipherInitResult = {
    BiometricCipherInitResult(cipher = null, hardwareBacked = false, errorMessage = "Unavailable")
  },
  onUnlockPendingWithBiometricCipher: (Cipher) -> Unit = {},
  onOpenForgotRecoveryForPendingUnlock: () -> Unit = {},
  onUnlockProtectedOverview: (ProtectedItemOverview) -> Unit = {},
  onRecoverProtectedOverview: (ProtectedItemOverview) -> Unit = {},
  onDismissPendingRecovery: () -> Unit = {},
  onVerifyRecoveryCodeForPending: suspend (String) -> UnlockOutcome = {
    UnlockOutcome.Error("Unavailable")
  },
  onPrepareBiometricUnlockCipherForRecovery: suspend () -> BiometricCipherInitResult = {
    BiometricCipherInitResult(cipher = null, hardwareBacked = false, errorMessage = "Unavailable")
  },
  onVerifyBiometricForPending: suspend (Cipher) -> UnlockOutcome = {
    UnlockOutcome.Error("Unavailable")
  },
  onVerifyDeviceCredentialForPending: suspend () -> UnlockOutcome = {
    UnlockOutcome.Error("Unavailable")
  },
  onResetPrimaryCredentialForPending: suspend (PrimaryAuthMethod, String) -> Result<String?> =
    { _, _ -> Result.failure(IllegalStateException("Unavailable")) },
  onRefreshProtectedOverviews: () -> Unit = {},
  onRequestPostRestoreUnlock: (ProtectedScope, Long, String) -> Unit = { _, _, _ -> },
  isItemCurrentlyUnlocked: (ProtectedScope, Long) -> Boolean = { _, _ -> false },
  onPrepareBiometricEnrollCipher: suspend (ProtectedScope, Long) -> BiometricCipherInitResult =
    { _, _ ->
      BiometricCipherInitResult(cipher = null, hardwareBacked = false, errorMessage = "Unavailable")
    },
  onEnableBiometricForRestoredItem: (ProtectedScope, Long, Cipher, Boolean) -> Unit =
    { _, _, _, _ -> },
  onClearBackupExportMessages: () -> Unit = {},
  onUpdateNotesWritingSurface: (com.example.data.preferences.EditorWritingSurfaceConfig) -> Unit = {},
  onUpdateJournalsWritingSurface: (com.example.data.preferences.EditorWritingSurfaceConfig) -> Unit = {},
  onOpenTrash: () -> Unit = {},
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = context as? FragmentActivity
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var selectedCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
  val navigateBackAction: () -> Unit = {
    if (selectedCategory != null) {
      selectedCategory = null
    } else {
      onNavigateBack()
    }
  }
  BackHandler(onBack = navigateBackAction)
  val listState = rememberLazyListState()
  LaunchedEffect(selectedCategory) {
    listState.scrollToItem(0)
  }
  var selectedFontCategory by remember { mutableStateOf(FontCategory.ALL) }
  var selectedWidgetFontCategory by remember { mutableStateOf(FontCategory.ALL) }
  var expandedWidgetFontPickerId by remember { mutableStateOf<Int?>(null) }

  val biometricCapability =
    remember(context) { BiometricAuthHelper.queryStrongBiometricCapability(context) }
  val deviceCredentialCapability =
    remember(context) { BiometricAuthHelper.queryDeviceCredentialCapability(context) }

  val wallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) onWallpaperSelected(uri)
    }

  val fallbackWallpaperPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) onWallpaperSelected(uri)
    }

  val createBackupDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
      if (uri != null) onCreateBackupAtUri(uri) else onBackupDestinationCancelled()
    }

  val restoreBackupDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) onRestoreFilePicked(uri)
    }

  val exportPdfDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
      if (uri != null) onExportSingleFileToUri(uri)
    }

  val exportTxtDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
      if (uri != null) onExportSingleFileToUri(uri)
    }

  val exportMdDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
      if (uri != null) onExportSingleFileToUri(uri)
    }

  val exportFolderLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
      if (uri != null) onExportFolderUri(uri)
    }

  val launchWallpaperPicker: () -> Unit = {
    try {
      wallpaperPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: ActivityNotFoundException) {
      runCatching { fallbackWallpaperPickerLauncher.launch(arrayOf("image/*")) }
    }
  }

  var wallpaperPreview by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(transparentWallpaper.filePath, transparentWallpaper.version) {
    val path = transparentWallpaper.filePath
    wallpaperPreview =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.PREVIEW_MAX_DIM_PX,
          context = context,
        )
      }
  }

  LaunchedEffect(wallpaperError) {
    if (wallpaperError != null) {
      snackbarHostState.showSnackbar(wallpaperError)
      onClearWallpaperError()
    }
  }

  LaunchedEffect(backupExportState.errorMessage, backupExportState.statusMessage) {
    val msg = backupExportState.errorMessage ?: backupExportState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onClearBackupExportMessages()
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  var widgetRefreshTick by remember { mutableIntStateOf(0) }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        widgetRefreshTick++
        onRefreshProtectedOverviews()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val activeWidgetIds = remember(context, widgetRefreshTick) {
    runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, AffirmationWidgetProvider::class.java)).toList()
    }.getOrDefault(emptyList())
  }
  var activeWidgetConfigs by remember { mutableStateOf<Map<Int, WidgetInstanceConfig>>(emptyMap()) }
  LaunchedEffect(activeWidgetIds, widgetRefreshTick, widgetDefaults) {
    val loaded = mutableMapOf<Int, WidgetInstanceConfig>()
    for (id in activeWidgetIds) {
      onLoadWidgetConfig(id)?.let { loaded[id] = it }
    }
    activeWidgetConfigs = loaded
  }

  val appVersionLabel = remember(context) {
    runCatching {
      val pm = context.packageManager
      val pkgInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
        }
      val versionName = pkgInfo.versionName ?: BuildConfig.VERSION_NAME
      val versionCode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
        else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
      "$versionName ($versionCode)"
    }.getOrElse { BuildConfig.VERSION_NAME }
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
            scrolledContainerColor = Color.Transparent,
          ),
        navigationIcon = {
          IconButton(
            onClick = navigateBackAction,
            modifier = Modifier.testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Text(
            text = selectedCategory?.title ?: stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.titleLarge,
          )
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("settings_list"),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 88.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          when (selectedCategory) {
            null -> {
              settingsCategoryHubContent(
                onSelectCategory = { selectedCategory = it },
                onOpenTrash = onOpenTrash,
                trashCount = trashItemCount,
              )
            }

            SettingsCategory.GENERAL -> {
              generalPreferencesSection(
                homeSortOrder = homeSortOrder,
                journalLibraryViewMode = journalLibraryViewMode,
                onHomeSortOrderSelected = onHomeSortOrderSelected,
                onJournalLibraryViewModeSelected = onJournalLibraryViewModeSelected,
              )
              item(key = "notes_writing_surface_settings") {
                com.example.ui.components.WritingSurfaceSettingsCard(
                  title = "Notes writing surface",
                  tagPrefix = "notes",
                  config = notesWritingSurfaceConfig,
                  onUpdateConfig = onUpdateNotesWritingSurface,
                )
              }
              item(key = "journals_writing_surface_settings") {
                com.example.ui.components.WritingSurfaceSettingsCard(
                  title = "Journals writing surface",
                  tagPrefix = "journals",
                  config = journalsWritingSurfaceConfig,
                  onUpdateConfig = onUpdateJournalsWritingSurface,
                )
              }
              fontsTabContent(
                context = context,
                appFontFamily = appFontFamily,
                appFontWeight = appFontWeight,
                selectedAppFontCategory = selectedFontCategory,
                onSelectAppFontCategory = { selectedFontCategory = it },
                onAppFontFamilySelected = onAppFontFamilySelected,
                onAppFontWeightSelected = onAppFontWeightSelected,
                widgetDefaults = widgetDefaults,
                selectedWidgetFontCategory = selectedWidgetFontCategory,
                onSelectWidgetFontCategory = { selectedWidgetFontCategory = it },
                onDefaultWidgetFontFamilySelected = onDefaultWidgetFontFamilySelected,
                activeWidgetIds = activeWidgetIds,
                activeWidgetConfigs = activeWidgetConfigs,
                expandedWidgetFontPickerId = expandedWidgetFontPickerId,
                onToggleExpandWidgetFontPicker = { widgetId ->
                  expandedWidgetFontPickerId =
                    if (expandedWidgetFontPickerId == widgetId) null else widgetId
                },
                onActiveWidgetFontSelected = { widgetId, fontFamily ->
                  onUpdateActiveWidgetFont(widgetId, fontFamily) { updatedCfg ->
                    activeWidgetConfigs = activeWidgetConfigs + (widgetId to updatedCfg)
                  }
                },
              )
              personalDictionarySection(
                personalDictionary = personalDictionary,
                onRemoveWord = onRemoveWordFromDictionary,
              )
            }

            SettingsCategory.THEMES -> {
              themesTabContent(
                context = context,
                themeMode = themeMode,
                transparentWallpaper = transparentWallpaper,
                wallpaperPreview = wallpaperPreview,
                widgetDefaults = widgetDefaults,
                activeWidgetIds = activeWidgetIds,
                activeWidgetConfigs = activeWidgetConfigs,
                onThemeModeSelected = onThemeModeSelected,
                onLaunchWallpaperPicker = launchWallpaperPicker,
                onRemoveWallpaper = onRemoveWallpaper,
                onDefaultWidgetLayoutPresetSelected = onDefaultWidgetLayoutPresetSelected,
                onDefaultWidgetAppearanceModeSelected = onDefaultWidgetAppearanceModeSelected,
                onDefaultWidgetColorPresetSelected = onDefaultWidgetColorPresetSelected,
                onDefaultWidgetCustomColorChanged = onDefaultWidgetCustomColorChanged,
                onDefaultWidgetTextSizeChanged = onDefaultWidgetTextSizeChanged,
              )
              notebookRimSection(
                notebookRimEnabled = notebookRimEnabled,
                bindingConfig = notebookBindingConfig,
                onNotebookRimEnabledChanged = onNotebookRimEnabledChanged,
                onBindingModeSelected = onBindingModeSelected,
                onBindingColorSelected = onBindingColorSelected,
                onRegenerateRandomBinding = onRegenerateRandomBinding,
              )
              accentAndRandomizerSection(
                appAccentPreset = appAccentPreset,
                appAccentCustomColorArgb = appAccentCustomColorArgb,
                randomizeThemeOnLaunch = randomizeThemeOnLaunch,
                onAppAccentPresetSelected = onAppAccentPresetSelected,
                onCustomAccentColorChanged = onCustomAccentColorChanged,
                onRandomizeTheme = onRandomizeTheme,
                onRandomizeThemeOnLaunchChanged = onRandomizeThemeOnLaunchChanged,
              )
            }

            SettingsCategory.SECURITY -> {
              securityPrivacyCategoryContent(
                biometricCapability = biometricCapability,
                deviceCredentialCapability = deviceCredentialCapability,
                protectedOverviews = protectedOverviews,
                onUnlockProtectedOverview = onUnlockProtectedOverview,
                onRecoverProtectedOverview = onRecoverProtectedOverview,
              )
            }

            SettingsCategory.BACKUP -> {
              item(key = "backup_export_section") {
                BackupAndExportSection(
                  onCreateBackupClick = onOpenCreateBackupDialog,
                  onRestoreBackupClick = {
                    try {
                      restoreBackupDocumentLauncher.launch(arrayOf("*/*"))
                    } catch (_: ActivityNotFoundException) {
                      scope.launch {
                        snackbarHostState.showSnackbar(
                          "No system file picker available on this device."
                        )
                      }
                    }
                  },
                  onExportToDeviceClick = onOpenExportDialog,
                )
              }
            }

            SettingsCategory.NOTIFICATIONS -> {
              notificationsCategoryContent(
                remindersEnabled = remindersEnabled,
                onRemindersEnabledChanged = onRemindersEnabledChanged,
              )
            }

            SettingsCategory.ABOUT -> {
              aboutAndUpdatesCategoryContent(
                appVersionLabel = appVersionLabel,
                hunspellEntryCount = hunspellEntryCount,
                hunspellLoaded = hunspellLoaded,
              )
            }
          }
        }
      }
    }
  }

  if (backupExportState.showCreatePasswordDialog) {
    BackupCreatePasswordDialog(
      onConfirmPassword = { chars ->
        onStoreBackupPassword(chars)
        try {
          createBackupDocumentLauncher.launch(suggestedBackupFileName())
        } catch (_: ActivityNotFoundException) {
          onBackupDestinationCancelled()
          scope.launch {
            snackbarHostState.showSnackbar("No system file picker available on this device.")
          }
        }
      },
      onDismiss = onDismissCreateBackupDialog,
    )
  }

  if (backupExportState.pendingRestoreUri != null) {
    RestorePasswordDialog(
      onVerifyPassword = onVerifyRestorePassword,
      onDismiss = onDismissRestorePasswordDialog,
    )
  }

  backupExportState.restorePreview?.let { preview ->
    RestorePreviewDialog(
      preview = preview,
      onConfirmRestore = onConfirmCommitRestore,
      onCancel = onCancelRestorePreview,
    )
  }

  backupExportState.operationProgress?.let { prog ->
    OperationProgressDialog(
      progress = prog,
      onCancel = onCancelBackupExportOperation,
    )
  }

  backupExportState.backupCreateReport?.let { report ->
    BackupCreateReportDialog(
      report = report,
      onDismiss = onDismissBackupCreateReport,
    )
  }

  backupExportState.restoreReport?.let { report ->
    RestoreReportDialog(
      report = report,
      biometricCapability = biometricCapability,
      isItemUnlocked = isItemCurrentlyUnlocked,
      onUnlockRestoredItem = onRequestPostRestoreUnlock,
      onEnableBiometricForRestoredItem = { targetScope, targetId ->
        if (activity != null) {
          scope.launch {
            val initRes = onPrepareBiometricEnrollCipher(targetScope, targetId)
            val cipher = initRes.cipher
            if (cipher != null) {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Enable Fingerprint Unlock",
                subtitle = "Confirm your fingerprint to protect restored item",
                negativeButtonText = "Cancel",
                cipher = cipher,
                onAuthenticated = { authedCipher ->
                  onEnableBiometricForRestoredItem(
                    targetScope,
                    targetId,
                    authedCipher,
                    initRes.hardwareBacked,
                  )
                },
                onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
            } else {
              snackbarHostState.showSnackbar(
                initRes.errorMessage ?: "Fingerprint enrollment unavailable."
              )
            }
          }
        }
      },
      onDismiss = onDismissRestoreReport,
    )
  }

  if (backupExportState.showExportDialog) {
    ExportToDeviceDialog(
      isLoadingCatalog = backupExportState.isLoadingExportCatalog,
      catalog = backupExportState.exportCatalog,
      selectedKeys = backupExportState.selectedExportKeys,
      selectedFormat = backupExportState.exportFormat,
      includeCoverImages = backupExportState.includeCoverImages,
      includeAudioRecordings = backupExportState.includeAudioRecordings,
      onSelectFormat = onSetExportFormat,
      onToggleCoverImages = onSetIncludeCoverImages,
      onToggleAudioRecordings = onSetIncludeAudioRecordings,
      onSelectAllUnlocked = onSelectAllUnlockedForExport,
      onClearSelection = onClearExportSelection,
      onItemClick = onExportItemClicked,
      onConfirmExport = {
        try {
          if (shouldUseFolderPickerForExport()) {
            exportFolderLauncher.launch(null)
          } else {
            val suggested = suggestedSingleExportFileName()
            when (backupExportState.exportFormat) {
              ExportFormat.PDF -> exportPdfDocumentLauncher.launch(suggested)
              ExportFormat.TXT -> exportTxtDocumentLauncher.launch(suggested)
              ExportFormat.MARKDOWN -> exportMdDocumentLauncher.launch(suggested)
            }
          }
        } catch (_: ActivityNotFoundException) {
          scope.launch {
            snackbarHostState.showSnackbar("No system folder or file picker available.")
          }
        }
      },
      onDismiss = onDismissExportDialog,
    )
  }

  backupExportState.exportReport?.let { report ->
    ExportReportDialog(
      report = report,
      onDismiss = onDismissExportReport,
    )
  }

  val pendingUnlockTarget = backupExportState.pendingUnlockTarget
  val pendingUnlockStatus = backupExportState.pendingUnlockStatus
  if (pendingUnlockTarget != null && pendingUnlockStatus != null) {
    SettingsSecurityUnlockDialog(
      scope = pendingUnlockTarget.first,
      status = pendingUnlockStatus,
      biometricAvailableOnDevice = biometricCapability.canAuthenticateStrong,
      isBusy = backupExportState.isUnlockBusy,
      errorMessage = backupExportState.unlockErrorMessage,
      onSubmitCredential = onSubmitUnlockCredential,
      onRequestBiometricUnlock = {
        if (activity != null) {
          scope.launch {
            val initRes = onPrepareBiometricUnlockCipherForPending()
            val cipher = initRes.cipher
            if (cipher != null) {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Unlock ${backupExportState.pendingUnlockTitle}",
                subtitle = "Verify your fingerprint to continue",
                negativeButtonText =
                  "Use ${pendingUnlockStatus.authMethod?.label ?: "credential"}",
                cipher = cipher,
                onAuthenticated = onUnlockPendingWithBiometricCipher,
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
      onForgotCredential = onOpenForgotRecoveryForPendingUnlock,
      onDismiss = onDismissPendingUnlock,
    )
  }

  val pendingRecoveryTarget = backupExportState.pendingRecoveryTarget
  val pendingRecoveryStatus = backupExportState.pendingRecoveryStatus
  if (pendingRecoveryTarget != null && pendingRecoveryStatus != null) {
    val scopeLabel =
      if (pendingRecoveryTarget.first == ProtectedScope.JOURNAL) "Journal" else "Note"
    SecurityRecoveryDialog(
      scopeLabel = scopeLabel,
      status = pendingRecoveryStatus,
      biometricCapability = biometricCapability,
      deviceCredentialCapability = deviceCredentialCapability,
      isBusy = backupExportState.isUnlockBusy,
      errorMessage = backupExportState.unlockErrorMessage,
      onVerifyRecoveryCode = onVerifyRecoveryCodeForPending,
      onVerifyBiometricRecovery = { onVerified, onFailure ->
        if (activity == null) {
          onFailure("Fingerprint prompt unavailable here.")
        } else {
          scope.launch {
            val initRes = onPrepareBiometricUnlockCipherForRecovery()
            val cipher = initRes.cipher
            if (cipher == null) {
              onFailure(initRes.errorMessage ?: "Fingerprint recovery unavailable.")
            } else {
              BiometricAuthHelper.authenticateWithCryptoObject(
                activity = activity,
                title = "Recover Protected $scopeLabel",
                subtitle = "Verify your fingerprint to reset your lock credential",
                negativeButtonText = "Cancel",
                cipher = cipher,
                onAuthenticated = { unlockedCipher ->
                  scope.launch {
                    when (val outcome = onVerifyBiometricForPending(unlockedCipher)) {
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
            title = "Recover Protected $scopeLabel",
            subtitle = "Verify your Android PIN, Pattern, or Password",
            onAuthenticated = {
              scope.launch {
                when (val outcome = onVerifyDeviceCredentialForPending()) {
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
      onResetPrimaryCredential = onResetPrimaryCredentialForPending,
      onDismiss = onDismissPendingRecovery,
    )
  }
}
