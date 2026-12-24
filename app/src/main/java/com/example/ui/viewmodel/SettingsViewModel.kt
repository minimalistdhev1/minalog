package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.backup.BackupCreateReport
import com.example.backup.BackupPreviewSummary
import com.example.backup.DeviceBackupManager
import com.example.backup.DeviceExportManager
import com.example.backup.ExportFormat
import com.example.backup.ExportReport
import com.example.backup.ExportRequest
import com.example.backup.ExportableItem
import com.example.backup.OperationProgress
import com.example.backup.RestoreReport
import com.example.backup.SafTreeExportWriter
import com.example.backup.StagedRestoreSession
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.BindingMode
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.NotebookBindingConfig
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.preferences.sanitizeWidgetTextSizeSp
import com.example.data.repository.PreferencesRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.ItemSecurityStatus
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedItemOverview
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.theme.ThemeManager
import com.example.ui.util.LocalImageStorageHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BackupExportUiState(
  val showCreatePasswordDialog: Boolean = false,
  val pendingRestoreUri: Uri? = null,
  val restorePreview: BackupPreviewSummary? = null,
  val operationProgress: OperationProgress? = null,
  val backupCreateReport: BackupCreateReport? = null,
  val restoreReport: RestoreReport? = null,
  val exportReport: ExportReport? = null,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val showExportDialog: Boolean = false,
  val isLoadingExportCatalog: Boolean = false,
  val exportCatalog: List<ExportableItem> = emptyList(),
  val selectedExportKeys: Set<String> = emptySet(),
  val exportFormat: ExportFormat = ExportFormat.PDF,
  val includeCoverImages: Boolean = true,
  val includeAudioRecordings: Boolean = true,
  val pendingUnlockTarget: Pair<ProtectedScope, Long>? = null,
  val pendingUnlockTitle: String = "",
  val pendingUnlockStatus: ItemSecurityStatus? = null,
  val isUnlockBusy: Boolean = false,
  val unlockErrorMessage: String? = null,
  val awaitingPostRestoreBiometricEnroll: Pair<ProtectedScope, Long>? = null,
  val pendingRecoveryTarget: Pair<ProtectedScope, Long>? = null,
  val pendingRecoveryTitle: String = "",
  val pendingRecoveryStatus: ItemSecurityStatus? = null,
)

class SettingsViewModel(
  private val themeManager: ThemeManager,
  private val preferencesRepository: PreferencesRepository,
  private val backupManager: DeviceBackupManager? = null,
  private val exportManager: DeviceExportManager? = null,
  private val securityManager: ProtectedContentSecurityManager? = null,
  private val onWidgetDataChanged: suspend () -> Unit = {},
) : ViewModel() {

  val themeMode: StateFlow<ThemeMode> = themeManager.themeMode
  val appFontFamily: StateFlow<AppFontFamily> = themeManager.appFontFamily
  val appFontWeight: StateFlow<com.example.data.preferences.AppFontWeight> =
    themeManager.appFontWeight
  val appAccentPreset: StateFlow<AppAccentPreset> = themeManager.appAccentPreset
  val appAccentCustomColorArgb: StateFlow<Int> = themeManager.appAccentCustomColorArgb
  val randomizeThemeOnLaunch: StateFlow<Boolean> = themeManager.randomizeThemeOnLaunch
  val notebookRimEnabled: StateFlow<Boolean> = themeManager.notebookRimEnabled
  val notebookBindingConfig: StateFlow<NotebookBindingConfig> = themeManager.notebookBindingConfig
  val transparentWallpaper: StateFlow<TransparentWallpaperConfig> =
    themeManager.transparentWallpaper

  val personalDictionary: StateFlow<Set<String>> =
    preferencesRepository.personalDictionary.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptySet(),
    )

  val remindersEnabled: StateFlow<Boolean> =
    preferencesRepository.remindersEnabled.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = false,
    )

  private val _wallpaperError = MutableStateFlow<String?>(null)
  val wallpaperError: StateFlow<String?> = _wallpaperError.asStateFlow()

  private val _backupExportState = MutableStateFlow(BackupExportUiState())
  val backupExportState: StateFlow<BackupExportUiState> = _backupExportState.asStateFlow()

  private val _protectedOverviews = MutableStateFlow<List<ProtectedItemOverview>>(emptyList())
  val protectedOverviews: StateFlow<List<ProtectedItemOverview>> = _protectedOverviews.asStateFlow()

  val homeSortOrder: StateFlow<HomeSortOrder> =
    preferencesRepository.homeSortOrder.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeSortOrder.NEWEST_FIRST,
    )

  val journalLibraryViewMode: StateFlow<JournalLibraryViewMode> =
    preferencesRepository.journalLibraryViewMode.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = JournalLibraryViewMode.LIST,
    )

  val widgetDefaults: StateFlow<WidgetDefaultsConfig> =
    preferencesRepository.widgetDefaults.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = WidgetDefaultsConfig(),
    )

  private var pendingBackupPasswordChars: CharArray? = null
  private var activeRestoreSession: StagedRestoreSession? = null
  private var activeOperationJob: Job? = null
  private val activeCancelFlag = AtomicBoolean(false)

  init {
    refreshProtectedOverviews()
  }

  fun refreshProtectedOverviews() {
    val sec = securityManager ?: return
    viewModelScope.launch {
      _protectedOverviews.value =
        runCatching { sec.getAllProtectedOverviews() }.getOrDefault(emptyList())
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    themeManager.selectTheme(mode)
  }

  fun setAppFontFamily(fontFamily: AppFontFamily) {
    themeManager.selectAppFontFamily(fontFamily)
  }

  fun setAppFontWeight(fontWeight: com.example.data.preferences.AppFontWeight) {
    themeManager.selectAppFontWeight(fontWeight)
  }

  fun setAppAccentPreset(preset: AppAccentPreset) {
    themeManager.selectAppAccentPreset(preset)
  }

  fun setCustomAccentColor(argb: Int) {
    themeManager.setCustomAccentColor(argb)
  }

  fun setRandomizeThemeOnLaunch(enabled: Boolean) {
    themeManager.setRandomizeThemeOnLaunch(enabled)
  }

  fun setNotebookRimEnabled(enabled: Boolean) {
    themeManager.setNotebookRimEnabled(enabled)
  }

  fun setBindingMode(mode: BindingMode) {
    themeManager.setBindingMode(mode)
  }

  fun setBindingColorArgb(argb: Int) {
    themeManager.setManualBindingColor(argb)
  }

  fun regenerateRandomBindingColor() {
    themeManager.regenerateRandomBindingColor()
  }

  fun randomizeTheme() {
    val nextPreset = themeManager.randomizeTheme(includeMode = true)
    _backupExportState.value =
      _backupExportState.value.copy(
        statusMessage = "Theme updated to ${nextPreset.label}.",
      )
  }

  fun addWordToPersonalDictionary(word: String) {
    viewModelScope.launch { preferencesRepository.addWordToPersonalDictionary(word) }
  }

  fun removeWordFromPersonalDictionary(word: String) {
    viewModelScope.launch { preferencesRepository.removeWordFromPersonalDictionary(word) }
  }

  fun setRemindersEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setRemindersEnabled(enabled) }
  }

  fun setHomeSortOrder(order: HomeSortOrder) {
    viewModelScope.launch { preferencesRepository.setHomeSortOrder(order) }
  }

  fun setJournalLibraryViewMode(mode: JournalLibraryViewMode) {
    viewModelScope.launch { preferencesRepository.setJournalLibraryViewMode(mode) }
  }

  fun saveWallpaperFromUri(context: Context, uri: Uri) {
    val appContext = context.applicationContext
    val previousPath = transparentWallpaper.value.filePath
    viewModelScope.launch {
      LocalImageStorageHelper.saveWallpaperFromUri(appContext, uri)
        .onSuccess { newPath ->
          try {
            themeManager.updateTransparentWallpaper(newPath, System.currentTimeMillis()).join()
            _wallpaperError.value = null
            if (!previousPath.isNullOrBlank() && previousPath != newPath) {
              LocalImageStorageHelper.deleteWallpaperFile(appContext, previousPath)
            }
          } catch (_: Throwable) {
            LocalImageStorageHelper.deleteWallpaperFile(appContext, newPath)
            _wallpaperError.value = "Unable to load selected image."
          }
        }
        .onFailure {
          _wallpaperError.value = "Unable to load selected image."
        }
    }
  }

  fun removeWallpaper(context: Context) {
    val appContext = context.applicationContext
    viewModelScope.launch {
      val currentPath = transparentWallpaper.value.filePath
      themeManager.updateTransparentWallpaper(null, System.currentTimeMillis()).join()
      LocalImageStorageHelper.removeWallpaper(appContext, currentPath)
      _wallpaperError.value = null
    }
  }

  fun clearWallpaperError() {
    _wallpaperError.value = null
  }

  fun setDefaultWidgetColorPreset(preset: WidgetColorPreset) {
    val updated = widgetDefaults.value.copy(colorPreset = preset)
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun setDefaultWidgetCustomColor(argb: Int) {
    val updated = widgetDefaults.value.copy(customColorArgb = argb)
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun setDefaultWidgetTextSize(sizeSp: Float) {
    val updated = widgetDefaults.value.copy(textSizeSp = sanitizeWidgetTextSizeSp(sizeSp))
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun setDefaultWidgetFontFamily(fontFamily: WidgetFontFamily) {
    val updated = widgetDefaults.value.copy(fontFamily = fontFamily)
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun setDefaultWidgetLayoutPreset(layoutPreset: WidgetLayoutPreset) {
    val updated = widgetDefaults.value.copy(layoutPreset = layoutPreset)
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun setDefaultWidgetAppearanceMode(appearanceMode: WidgetAppearanceMode) {
    val updated = widgetDefaults.value.copy(appearanceMode = appearanceMode)
    viewModelScope.launch {
      preferencesRepository.setWidgetDefaults(updated)
      runCatching { onWidgetDataChanged() }
    }
  }

  fun updateActiveWidgetFontFamily(
    appWidgetId: Int,
    fontFamily: WidgetFontFamily,
    onUpdated: (WidgetInstanceConfig) -> Unit = {},
  ) {
    if (appWidgetId <= 0) return
    viewModelScope.launch {
      val existing = preferencesRepository.getWidgetConfig(appWidgetId)
      val updated = existing.copy(fontFamily = fontFamily)
      preferencesRepository.setWidgetConfig(appWidgetId, updated)
      runCatching { onWidgetDataChanged() }
      onUpdated(updated)
      _backupExportState.value =
        _backupExportState.value.copy(
          statusMessage = "Widget font updated to ${fontFamily.label}."
        )
    }
  }

  // --- Backup & Restore ---

  fun openCreateBackupDialog() {
    clearPendingBackupPassword()
    _backupExportState.value =
      _backupExportState.value.copy(
        showCreatePasswordDialog = true,
        errorMessage = null,
      )
  }

  fun dismissCreateBackupDialog() {
    clearPendingBackupPassword()
    _backupExportState.value = _backupExportState.value.copy(showCreatePasswordDialog = false)
  }

  fun storeBackupPasswordAndAwaitDestination(passwordChars: CharArray) {
    clearPendingBackupPassword()
    pendingBackupPasswordChars = passwordChars.copyOf()
    _backupExportState.value = _backupExportState.value.copy(showCreatePasswordDialog = false)
  }

  fun onBackupDestinationCancelled() {
    clearPendingBackupPassword()
  }

  fun suggestedBackupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return "Minalog_Backup_$stamp.mmbackup"
  }

  fun createBackupAtUri(destUri: Uri) {
    val manager = backupManager ?: return
    val password = pendingBackupPasswordChars?.copyOf()
    clearPendingBackupPassword()
    if (password == null) {
      _backupExportState.value =
        _backupExportState.value.copy(errorMessage = "Backup password session expired. Please try again.")
      return
    }
    activeCancelFlag.set(false)
    activeOperationJob?.cancel()
    activeOperationJob =
      viewModelScope.launch {
        try {
          _backupExportState.value =
            _backupExportState.value.copy(
              operationProgress = OperationProgress("Starting backup…", 0, 5),
              errorMessage = null,
            )
          val result =
            manager.createBackupToUri(
              destUri = destUri,
              passwordChars = password,
              isCancelled = { activeCancelFlag.get() },
              onProgress = { prog ->
                _backupExportState.value = _backupExportState.value.copy(operationProgress = prog)
              },
            )
          result
            .onSuccess { report ->
              _backupExportState.value =
                _backupExportState.value.copy(
                  operationProgress = null,
                  backupCreateReport = report,
                )
            }
            .onFailure { err ->
              val msg =
                if (err is CancellationException) "Backup cancelled."
                else err.message ?: "Unable to create backup."
              _backupExportState.value =
                _backupExportState.value.copy(
                  operationProgress = null,
                  errorMessage = msg,
                )
            }
        } finally {
          password.fill('\u0000')
        }
      }
  }

  fun onRestoreFilePicked(sourceUri: Uri) {
    clearRestoreSession()
    _backupExportState.value =
      _backupExportState.value.copy(
        pendingRestoreUri = sourceUri,
        errorMessage = null,
      )
  }

  fun dismissRestorePasswordDialog() {
    _backupExportState.value = _backupExportState.value.copy(pendingRestoreUri = null)
  }

  fun verifyRestoreBackupPassword(passwordChars: CharArray) {
    val manager = backupManager ?: return
    val sourceUri = _backupExportState.value.pendingRestoreUri ?: return
    val secretCopy = passwordChars.copyOf()
    activeCancelFlag.set(false)
    activeOperationJob?.cancel()
    activeOperationJob =
      viewModelScope.launch {
        try {
          _backupExportState.value =
            _backupExportState.value.copy(
              pendingRestoreUri = null,
              operationProgress = OperationProgress("Verifying backup archive…", 0, 4),
              errorMessage = null,
            )
          val result =
            manager.inspectAndVerifyBackup(
              sourceUri = sourceUri,
              passwordChars = secretCopy,
              isCancelled = { activeCancelFlag.get() },
              onProgress = { prog ->
                _backupExportState.value = _backupExportState.value.copy(operationProgress = prog)
              },
            )
          result
            .onSuccess { session ->
              activeRestoreSession?.cleanup()
              activeRestoreSession = session
              _backupExportState.value =
                _backupExportState.value.copy(
                  operationProgress = null,
                  restorePreview = session.preview,
                )
            }
            .onFailure { err ->
              val msg =
                if (err is CancellationException) "Restore cancelled."
                else err.message ?: "Unable to verify backup file."
              _backupExportState.value =
                _backupExportState.value.copy(
                  operationProgress = null,
                  errorMessage = msg,
                )
            }
        } finally {
          secretCopy.fill('\u0000')
        }
      }
  }

  fun cancelRestorePreview() {
    clearRestoreSession()
    _backupExportState.value = _backupExportState.value.copy(restorePreview = null)
  }

  fun confirmAndCommitRestore() {
    val manager = backupManager ?: return
    val session = activeRestoreSession ?: return
    activeRestoreSession = null
    activeOperationJob?.cancel()
    activeOperationJob =
      viewModelScope.launch {
        _backupExportState.value =
          _backupExportState.value.copy(
            restorePreview = null,
            operationProgress = OperationProgress("Restoring backup…", 0, 4),
            errorMessage = null,
          )
        manager
          .commitRestore(session) { prog ->
            _backupExportState.value = _backupExportState.value.copy(operationProgress = prog)
          }
          .onSuccess { report ->
            runCatching { onWidgetDataChanged() }
            refreshProtectedOverviews()
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                restoreReport = report,
              )
          }
          .onFailure { err ->
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                errorMessage = err.message ?: "Unable to complete backup restore.",
              )
          }
      }
  }

  fun cancelActiveOperation() {
    activeCancelFlag.set(true)
    activeOperationJob?.cancel()
    _backupExportState.value = _backupExportState.value.copy(operationProgress = null)
  }

  fun dismissBackupCreateReport() {
    _backupExportState.value = _backupExportState.value.copy(backupCreateReport = null)
  }

  fun dismissRestoreReport() {
    _backupExportState.value =
      _backupExportState.value.copy(
        restoreReport = null,
        awaitingPostRestoreBiometricEnroll = null,
      )
  }

  // --- Export ---

  fun openExportDialog() {
    val manager = exportManager ?: return
    _backupExportState.value =
      _backupExportState.value.copy(
        showExportDialog = true,
        isLoadingExportCatalog = true,
        errorMessage = null,
      )
    viewModelScope.launch {
      val catalog = runCatching { manager.loadExportableCatalog() }.getOrDefault(emptyList())
      _backupExportState.value =
        _backupExportState.value.copy(
          isLoadingExportCatalog = false,
          exportCatalog = catalog,
        )
    }
  }

  fun dismissExportDialog() {
    _backupExportState.value =
      _backupExportState.value.copy(
        showExportDialog = false,
        pendingUnlockTarget = null,
        pendingUnlockStatus = null,
        unlockErrorMessage = null,
      )
  }

  fun setExportFormat(format: ExportFormat) {
    _backupExportState.value = _backupExportState.value.copy(exportFormat = format)
  }

  fun setIncludeCoverImages(include: Boolean) {
    _backupExportState.value = _backupExportState.value.copy(includeCoverImages = include)
  }

  fun setIncludeAudioRecordings(include: Boolean) {
    _backupExportState.value = _backupExportState.value.copy(includeAudioRecordings = include)
  }

  fun selectAllUnlockedForExport() {
    val unlockedKeys =
      _backupExportState.value.exportCatalog
        .filter { !it.isProtected || it.isUnlocked }
        .map { it.selectionKey }
        .toSet()
    _backupExportState.value = _backupExportState.value.copy(selectedExportKeys = unlockedKeys)
  }

  fun clearExportSelection() {
    _backupExportState.value = _backupExportState.value.copy(selectedExportKeys = emptySet())
  }

  fun onExportItemClicked(item: ExportableItem) {
    if (item.isProtected && !item.isUnlocked) {
      requestUnlockForItem(
        scope = if (item.kind == com.example.backup.ExportItemKind.JOURNAL) ProtectedScope.JOURNAL else ProtectedScope.NOTE,
        targetId = item.id,
        title = item.displayTitle,
      )
      return
    }
    val current = _backupExportState.value.selectedExportKeys.toMutableSet()
    if (!current.add(item.selectionKey)) {
      current.remove(item.selectionKey)
    }
    _backupExportState.value = _backupExportState.value.copy(selectedExportKeys = current)
  }

  fun requestPostRestoreUnlock(scope: ProtectedScope, targetId: Long, label: String) {
    requestUnlockForItem(scope, targetId, label, markBiometricEnrollAfter = false)
  }

  private fun requestUnlockForItem(
    scope: ProtectedScope,
    targetId: Long,
    title: String,
    markBiometricEnrollAfter: Boolean = false,
  ) {
    val sec = securityManager ?: return
    viewModelScope.launch {
      val status = sec.getStatus(scope, targetId)
      _backupExportState.value =
        _backupExportState.value.copy(
          pendingUnlockTarget = scope to targetId,
          pendingUnlockTitle = title,
          pendingUnlockStatus = status,
          unlockErrorMessage = null,
          isUnlockBusy = false,
          awaitingPostRestoreBiometricEnroll =
            if (markBiometricEnrollAfter) scope to targetId else null,
        )
    }
  }

  fun dismissPendingUnlock() {
    _backupExportState.value =
      _backupExportState.value.copy(
        pendingUnlockTarget = null,
        pendingUnlockStatus = null,
        unlockErrorMessage = null,
        isUnlockBusy = false,
      )
  }

  fun submitUnlockCredential(rawCredential: String) {
    val sec = securityManager ?: return
    val (scope, targetId) = _backupExportState.value.pendingUnlockTarget ?: return
    viewModelScope.launch {
      _backupExportState.value =
        _backupExportState.value.copy(isUnlockBusy = true, unlockErrorMessage = null)
      when (val outcome = sec.unlockWithCredential(scope, targetId, rawCredential)) {
        is UnlockOutcome.Success -> onUnlockSucceeded(scope, targetId)
        is UnlockOutcome.InvalidCredential -> {
          val status = sec.getStatus(scope, targetId)
          val msg =
            if (outcome.lockoutRemainingMs > 0L) {
              "Too many attempts. Locked for ${(outcome.lockoutRemainingMs / 1000L).coerceAtLeast(1)}s."
            } else {
              "Incorrect credential. Try again."
            }
          _backupExportState.value =
            _backupExportState.value.copy(
              isUnlockBusy = false,
              pendingUnlockStatus = status,
              unlockErrorMessage = msg,
            )
        }
        is UnlockOutcome.LockedOut -> {
          val status = sec.getStatus(scope, targetId)
          _backupExportState.value =
            _backupExportState.value.copy(
              isUnlockBusy = false,
              pendingUnlockStatus = status,
              unlockErrorMessage =
                "Too many attempts. Locked for ${(outcome.remainingMs / 1000L).coerceAtLeast(1)}s.",
            )
        }
        is UnlockOutcome.BiometricUnavailable ->
          _backupExportState.value =
            _backupExportState.value.copy(isUnlockBusy = false, unlockErrorMessage = outcome.message)
        is UnlockOutcome.Error ->
          _backupExportState.value =
            _backupExportState.value.copy(isUnlockBusy = false, unlockErrorMessage = outcome.message)
        UnlockOutcome.BiometricKeyInvalidated ->
          _backupExportState.value =
            _backupExportState.value.copy(
              isUnlockBusy = false,
              unlockErrorMessage = "Fingerprint key changed. Use your primary credential.",
            )
      }
    }
  }

  suspend fun prepareBiometricUnlockCipherForPending(): BiometricCipherInitResult {
    val sec =
      securityManager
        ?: return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Unavailable",
        )
    val (scope, targetId) =
      _backupExportState.value.pendingUnlockTarget
        ?: return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "No item selected",
        )
    return sec.prepareBiometricUnlockCipher(scope, targetId)
  }

  fun unlockPendingWithBiometricCipher(cipher: Cipher) {
    val sec = securityManager ?: return
    val (scope, targetId) = _backupExportState.value.pendingUnlockTarget ?: return
    viewModelScope.launch {
      _backupExportState.value = _backupExportState.value.copy(isUnlockBusy = true)
      when (val outcome = sec.unlockWithBiometricCipher(scope, targetId, cipher)) {
        is UnlockOutcome.Success -> onUnlockSucceeded(scope, targetId)
        is UnlockOutcome.Error ->
          _backupExportState.value =
            _backupExportState.value.copy(isUnlockBusy = false, unlockErrorMessage = outcome.message)
        is UnlockOutcome.BiometricUnavailable ->
          _backupExportState.value =
            _backupExportState.value.copy(isUnlockBusy = false, unlockErrorMessage = outcome.message)
        else ->
          _backupExportState.value =
            _backupExportState.value.copy(
              isUnlockBusy = false,
              unlockErrorMessage = "Use your primary credential.",
            )
      }
    }
  }

  suspend fun prepareBiometricEnrollCipher(
    scope: ProtectedScope,
    targetId: Long,
  ): BiometricCipherInitResult {
    val sec =
      securityManager
        ?: return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Unavailable",
        )
    return sec.prepareBiometricEnrollmentCipher(scope, targetId)
  }

  fun enableBiometricForRestoredItem(
    scope: ProtectedScope,
    targetId: Long,
    cipher: Cipher,
    hardwareBacked: Boolean,
  ) {
    val sec = securityManager ?: return
    viewModelScope.launch {
      sec.enableBiometricAfterUnlock(scope, targetId, cipher, hardwareBacked)
        .onSuccess {
          _backupExportState.value =
            _backupExportState.value.copy(
              statusMessage = "Fingerprint unlock re-enabled for restored item.",
            )
        }
        .onFailure { err ->
          _backupExportState.value =
            _backupExportState.value.copy(
              errorMessage = err.message ?: "Unable to enable fingerprint unlock.",
            )
        }
    }
  }

  fun requestSecurityOverviewUnlock(overview: ProtectedItemOverview) {
    val label =
      if (overview.scope == ProtectedScope.JOURNAL) "Protected Journal #${overview.targetId}"
      else "Protected Note #${overview.targetId}"
    requestUnlockForItem(overview.scope, overview.targetId, label)
  }

  fun openRecoveryForProtectedItem(overview: ProtectedItemOverview) {
    val sec = securityManager ?: return
    val label =
      if (overview.scope == ProtectedScope.JOURNAL) "Protected Journal #${overview.targetId}"
      else "Protected Note #${overview.targetId}"
    viewModelScope.launch {
      val status = sec.getStatus(overview.scope, overview.targetId)
      _backupExportState.value =
        _backupExportState.value.copy(
          pendingUnlockTarget = null,
          pendingUnlockStatus = null,
          pendingRecoveryTarget = overview.scope to overview.targetId,
          pendingRecoveryTitle = label,
          pendingRecoveryStatus = status,
          unlockErrorMessage = null,
          isUnlockBusy = false,
        )
    }
  }

  fun openForgotRecoveryForPendingUnlock() {
    val sec = securityManager ?: return
    val target = _backupExportState.value.pendingUnlockTarget ?: return
    val title = _backupExportState.value.pendingUnlockTitle
    viewModelScope.launch {
      val status = sec.getStatus(target.first, target.second)
      _backupExportState.value =
        _backupExportState.value.copy(
          pendingUnlockTarget = null,
          pendingUnlockStatus = null,
          pendingRecoveryTarget = target,
          pendingRecoveryTitle = title,
          pendingRecoveryStatus = status,
          unlockErrorMessage = null,
          isUnlockBusy = false,
        )
    }
  }

  fun dismissPendingRecovery() {
    _backupExportState.value =
      _backupExportState.value.copy(
        pendingRecoveryTarget = null,
        pendingRecoveryStatus = null,
        pendingRecoveryTitle = "",
        unlockErrorMessage = null,
        isUnlockBusy = false,
      )
  }

  suspend fun prepareBiometricUnlockCipherForRecovery(): BiometricCipherInitResult {
    val sec =
      securityManager
        ?: return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "Unavailable",
        )
    val (scope, targetId) =
      _backupExportState.value.pendingRecoveryTarget
        ?: return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          errorMessage = "No protected item selected",
        )
    return sec.prepareBiometricUnlockCipher(scope, targetId)
  }

  suspend fun verifyRecoveryCodeForPending(rawCode: String): UnlockOutcome {
    val sec = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val (scope, targetId) =
      _backupExportState.value.pendingRecoveryTarget
        ?: return UnlockOutcome.Error("No protected item selected.")
    val outcome = sec.unlockWithRecoveryCode(scope, targetId, rawCode)
    val status = sec.getStatus(scope, targetId)
    _backupExportState.value = _backupExportState.value.copy(pendingRecoveryStatus = status)
    if (outcome is UnlockOutcome.Success) {
      refreshProtectedOverviews()
    }
    return outcome
  }

  suspend fun verifyDeviceCredentialForPending(): UnlockOutcome {
    val sec = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val (scope, targetId) =
      _backupExportState.value.pendingRecoveryTarget
        ?: return UnlockOutcome.Error("No protected item selected.")
    val outcome = sec.unlockWithDeviceCredential(scope, targetId)
    val status = sec.getStatus(scope, targetId)
    _backupExportState.value = _backupExportState.value.copy(pendingRecoveryStatus = status)
    if (outcome is UnlockOutcome.Success) {
      refreshProtectedOverviews()
    }
    return outcome
  }

  suspend fun verifyBiometricForPending(cipher: Cipher): UnlockOutcome {
    val sec = securityManager ?: return UnlockOutcome.Error("Security manager unavailable.")
    val (scope, targetId) =
      _backupExportState.value.pendingRecoveryTarget
        ?: return UnlockOutcome.Error("No protected item selected.")
    val outcome = sec.unlockWithBiometricCipher(scope, targetId, cipher)
    val status = sec.getStatus(scope, targetId)
    _backupExportState.value = _backupExportState.value.copy(pendingRecoveryStatus = status)
    if (outcome is UnlockOutcome.Success) {
      refreshProtectedOverviews()
    }
    return outcome
  }

  suspend fun resetPrimaryCredentialForPending(
    newMethod: PrimaryAuthMethod,
    newRawCredential: String,
  ): Result<String?> {
    val sec = securityManager ?: return Result.failure(IllegalStateException("Unavailable."))
    val (scope, targetId) =
      _backupExportState.value.pendingRecoveryTarget
        ?: return Result.failure(IllegalStateException("No protected item selected."))
    val result = sec.resetPrimaryCredentialWithRotation(scope, targetId, newMethod, newRawCredential)
    if (result.isSuccess) {
      refreshProtectedOverviews()
      val rotatedCode = result.getOrNull()
      val refreshedCatalog =
        if (_backupExportState.value.showExportDialog) exportManager?.loadExportableCatalog().orEmpty()
        else _backupExportState.value.exportCatalog
      _backupExportState.value =
        if (!rotatedCode.isNullOrBlank()) {
          // Keep pendingRecoveryTarget open until the user acknowledges their rotated recovery code.
          _backupExportState.value.copy(
            exportCatalog = refreshedCatalog,
            pendingRecoveryStatus = sec.getStatus(scope, targetId),
            statusMessage = "Lock credential updated. Save your new recovery code.",
          )
        } else {
          _backupExportState.value.copy(
            exportCatalog = refreshedCatalog,
            pendingRecoveryTarget = null,
            pendingRecoveryStatus = null,
            pendingRecoveryTitle = "",
            statusMessage = "Lock credential updated and item unlocked.",
          )
        }
    } else {
      val status = sec.getStatus(scope, targetId)
      _backupExportState.value =
        _backupExportState.value.copy(
          pendingRecoveryStatus = status,
          unlockErrorMessage = result.exceptionOrNull()?.message,
        )
    }
    return result
  }

  fun isItemCurrentlyUnlocked(scope: ProtectedScope, targetId: Long): Boolean =
    securityManager?.isItemUnlocked(scope, targetId) == true

  private suspend fun onUnlockSucceeded(scope: ProtectedScope, targetId: Long) {
    refreshProtectedOverviews()
    val state = _backupExportState.value
    if (state.showExportDialog) {
      val refreshed = exportManager?.loadExportableCatalog().orEmpty()
      val unlockedKey =
        refreshed.firstOrNull {
          val itemScope =
            if (it.kind == com.example.backup.ExportItemKind.JOURNAL) ProtectedScope.JOURNAL
            else ProtectedScope.NOTE
          itemScope == scope && it.id == targetId
        }?.selectionKey
      val nextSelected =
        if (unlockedKey != null) state.selectedExportKeys + unlockedKey else state.selectedExportKeys
      _backupExportState.value =
        state.copy(
          exportCatalog = refreshed,
          selectedExportKeys = nextSelected,
          pendingUnlockTarget = null,
          pendingUnlockStatus = null,
          isUnlockBusy = false,
          unlockErrorMessage = null,
        )
    } else {
      _backupExportState.value =
        state.copy(
          pendingUnlockTarget = null,
          pendingUnlockStatus = null,
          isUnlockBusy = false,
          unlockErrorMessage = null,
          statusMessage = "Item unlocked in this session.",
        )
    }
  }

  fun selectedExportItems(): List<ExportableItem> {
    val keys = _backupExportState.value.selectedExportKeys
    return _backupExportState.value.exportCatalog.filter { it.selectionKey in keys }
  }

  fun shouldUseFolderPickerForExport(): Boolean {
    val selected = selectedExportItems()
    if (selected.size != 1) return true
    val only = selected.first()
    val state = _backupExportState.value
    val hasExtraCover = state.includeCoverImages && only.hasCoverImage
    val hasExtraAudio = state.includeAudioRecordings && only.audioCount > 0
    return hasExtraCover || hasExtraAudio
  }

  fun suggestedSingleExportFileName(): String {
    val only = selectedExportItems().firstOrNull()
    val ext = _backupExportState.value.exportFormat.extension
    val manager = exportManager
    return if (only != null && manager != null) {
      manager.suggestSingleFileName(only.displayTitle, ext)
    } else {
      "Minalog_Export.$ext"
    }
  }

  fun exportSingleFileToUri(destUri: Uri) {
    val manager = exportManager ?: return
    val item = selectedExportItems().firstOrNull() ?: return
    val format = _backupExportState.value.exportFormat
    activeCancelFlag.set(false)
    activeOperationJob?.cancel()
    activeOperationJob =
      viewModelScope.launch {
        _backupExportState.value =
          _backupExportState.value.copy(
            showExportDialog = false,
            operationProgress = OperationProgress("Preparing export…", 0, 3),
            errorMessage = null,
          )
        manager
          .exportSingleDocumentToUri(
            item = item,
            format = format,
            destUri = destUri,
            isCancelled = { activeCancelFlag.get() },
            onProgress = { prog ->
              _backupExportState.value = _backupExportState.value.copy(operationProgress = prog)
            },
          )
          .onSuccess { report ->
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                exportReport = report,
              )
          }
          .onFailure { err ->
            val msg =
              if (err is CancellationException) "Export cancelled."
              else err.message ?: "Unable to export selected item."
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                errorMessage = msg,
              )
          }
      }
  }

  fun exportSelectedToFolderUri(context: Context, treeUri: Uri) {
    val manager = exportManager ?: return
    val state = _backupExportState.value
    val selected = selectedExportItems()
    if (selected.isEmpty()) return
    val appCtx = context.applicationContext
    activeCancelFlag.set(false)
    activeOperationJob?.cancel()
    activeOperationJob =
      viewModelScope.launch {
        _backupExportState.value =
          _backupExportState.value.copy(
            showExportDialog = false,
            operationProgress = OperationProgress("Exporting items…", 0, selected.size),
            errorMessage = null,
          )
        val writer = SafTreeExportWriter(appCtx, treeUri)
        val req =
          ExportRequest(
            selectedItems = selected,
            documentFormat = state.exportFormat,
            includeCoverImages = state.includeCoverImages,
            includeAudioRecordings = state.includeAudioRecordings,
          )
        manager
          .exportToDestination(
            request = req,
            destinationWriter = writer,
            isCancelled = { activeCancelFlag.get() },
            onProgress = { prog ->
              _backupExportState.value = _backupExportState.value.copy(operationProgress = prog)
            },
          )
          .onSuccess { report ->
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                exportReport = report,
              )
          }
          .onFailure { err ->
            val msg =
              if (err is CancellationException) "Export cancelled."
              else err.message ?: "Unable to export selected items."
            _backupExportState.value =
              _backupExportState.value.copy(
                operationProgress = null,
                errorMessage = msg,
              )
          }
      }
  }

  fun dismissExportReport() {
    _backupExportState.value = _backupExportState.value.copy(exportReport = null)
  }

  fun clearBackupExportMessages() {
    _backupExportState.value =
      _backupExportState.value.copy(errorMessage = null, statusMessage = null)
  }

  private fun clearPendingBackupPassword() {
    pendingBackupPasswordChars?.fill('\u0000')
    pendingBackupPasswordChars = null
  }

  private fun clearRestoreSession() {
    activeRestoreSession?.cleanup()
    activeRestoreSession = null
  }

  override fun onCleared() {
    clearPendingBackupPassword()
    clearRestoreSession()
    super.onCleared()
  }

  companion object {
    fun provideFactory(
      themeManager: ThemeManager,
      preferencesRepository: PreferencesRepository,
      backupManager: DeviceBackupManager? = null,
      exportManager: DeviceExportManager? = null,
      securityManager: ProtectedContentSecurityManager? = null,
      onWidgetDataChanged: suspend () -> Unit = {},
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        SettingsViewModel(
          themeManager = themeManager,
          preferencesRepository = preferencesRepository,
          backupManager = backupManager,
          exportManager = exportManager,
          securityManager = securityManager,
          onWidgetDataChanged = onWidgetDataChanged,
        )
      }
    }
  }
}
