package com.example.ui.theme

import com.example.data.local.JournalSpinePalette
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.BindingMode
import com.example.data.preferences.NotebookBindingConfig
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.data.repository.PreferencesRepository
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class ThemeManager(
  private val preferencesRepository: PreferencesRepository,
  ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

  private val _themeMode = MutableStateFlow(loadInitialTheme(ioDispatcher))
  val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

  private val _appFontFamily = MutableStateFlow(loadInitialFont(ioDispatcher))
  val appFontFamily: StateFlow<AppFontFamily> = _appFontFamily.asStateFlow()

  private val _appFontWeight = MutableStateFlow(loadInitialFontWeight(ioDispatcher))
  val appFontWeight: StateFlow<AppFontWeight> = _appFontWeight.asStateFlow()

  private val _transparentWallpaper = MutableStateFlow(loadInitialWallpaper(ioDispatcher))
  val transparentWallpaper: StateFlow<TransparentWallpaperConfig> =
    _transparentWallpaper.asStateFlow()

  private val _appAccentPreset = MutableStateFlow(loadInitialAccentPreset(ioDispatcher))
  val appAccentPreset: StateFlow<AppAccentPreset> = _appAccentPreset.asStateFlow()

  private val _appAccentCustomColorArgb = MutableStateFlow(loadInitialCustomAccent(ioDispatcher))
  val appAccentCustomColorArgb: StateFlow<Int> = _appAccentCustomColorArgb.asStateFlow()

  private val _randomizeThemeOnLaunch = MutableStateFlow(loadInitialRandomizeOnLaunch(ioDispatcher))
  val randomizeThemeOnLaunch: StateFlow<Boolean> = _randomizeThemeOnLaunch.asStateFlow()

  private val _notebookBindingConfig =
    MutableStateFlow(loadInitialNotebookBindingConfig(ioDispatcher))
  val notebookBindingConfig: StateFlow<NotebookBindingConfig> =
    _notebookBindingConfig.asStateFlow()

  private val _notebookRimEnabled = MutableStateFlow(_notebookBindingConfig.value.enabled)
  val notebookRimEnabled: StateFlow<Boolean> = _notebookRimEnabled.asStateFlow()

  init {
    if (_randomizeThemeOnLaunch.value) {
      randomizeTheme(includeMode = false)
    }
  }

  private fun loadInitialTheme(ioDispatcher: CoroutineDispatcher): ThemeMode {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.themeMode.first() }
      }
      .getOrDefault(ThemeMode.LIGHT)
  }

  private fun loadInitialFont(ioDispatcher: CoroutineDispatcher): AppFontFamily {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.appFontFamily.first() }
      }
      .getOrDefault(AppFontFamily.SERIF)
  }

  private fun loadInitialFontWeight(ioDispatcher: CoroutineDispatcher): AppFontWeight {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.appFontWeight.first() }
      }
      .getOrDefault(AppFontWeight.REGULAR)
  }

  private fun loadInitialWallpaper(ioDispatcher: CoroutineDispatcher): TransparentWallpaperConfig {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.transparentWallpaper.first() }
      }
      .getOrDefault(TransparentWallpaperConfig())
  }

  private fun loadInitialAccentPreset(ioDispatcher: CoroutineDispatcher): AppAccentPreset {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.appAccentPreset.first() }
      }
      .getOrDefault(AppAccentPreset.FOREST_GREEN)
  }

  private fun loadInitialCustomAccent(ioDispatcher: CoroutineDispatcher): Int {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.appAccentCustomColorArgb.first() }
      }
      .getOrDefault(AppAccentPreset.FOREST_GREEN.primaryLightArgb)
  }

  private fun loadInitialRandomizeOnLaunch(ioDispatcher: CoroutineDispatcher): Boolean {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.randomizeThemeOnLaunch.first() }
      }
      .getOrDefault(false)
  }

  private fun loadInitialNotebookBindingConfig(
    ioDispatcher: CoroutineDispatcher
  ): NotebookBindingConfig {
    return runCatching {
        runBlocking(ioDispatcher) { preferencesRepository.notebookBindingConfig.first() }
      }
      .getOrDefault(NotebookBindingConfig())
  }

  fun selectTheme(mode: ThemeMode): Job {
    if (_themeMode.value != mode) {
      _themeMode.value = mode
    }
    return scope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun selectAppFontFamily(fontFamily: AppFontFamily): Job {
    if (_appFontFamily.value != fontFamily) {
      _appFontFamily.value = fontFamily
    }
    return scope.launch { preferencesRepository.setAppFontFamily(fontFamily) }
  }

  fun selectAppFontWeight(fontWeight: AppFontWeight): Job {
    if (_appFontWeight.value != fontWeight) {
      _appFontWeight.value = fontWeight
    }
    return scope.launch { preferencesRepository.setAppFontWeight(fontWeight) }
  }

  fun selectAppAccentPreset(preset: AppAccentPreset): Job {
    if (_appAccentPreset.value != preset) {
      _appAccentPreset.value = preset
    }
    return scope.launch { preferencesRepository.setAppAccentPreset(preset) }
  }

  fun setCustomAccentColor(argb: Int): Job {
    _appAccentCustomColorArgb.value = argb
    _appAccentPreset.value = AppAccentPreset.CUSTOM
    return scope.launch {
      preferencesRepository.setAppAccentCustomColorArgb(argb)
      preferencesRepository.setAppAccentPreset(AppAccentPreset.CUSTOM)
    }
  }

  fun setRandomizeThemeOnLaunch(enabled: Boolean): Job {
    _randomizeThemeOnLaunch.value = enabled
    return scope.launch { preferencesRepository.setRandomizeThemeOnLaunch(enabled) }
  }

  fun setNotebookRimEnabled(enabled: Boolean): Job {
    _notebookRimEnabled.value = enabled
    _notebookBindingConfig.value = _notebookBindingConfig.value.copy(enabled = enabled)
    return scope.launch { preferencesRepository.setNotebookRimEnabled(enabled) }
  }

  fun setBindingMode(mode: BindingMode): Job {
    _notebookBindingConfig.value = _notebookBindingConfig.value.copy(mode = mode)
    return scope.launch { preferencesRepository.setBindingMode(mode) }
  }

  fun setBindingColorArgb(argb: Int): Job {
    _notebookBindingConfig.value = _notebookBindingConfig.value.copy(colorArgb = argb)
    return scope.launch { preferencesRepository.setBindingColorArgb(argb) }
  }

  fun setManualBindingColor(argb: Int): Job {
    val updated = _notebookBindingConfig.value.copy(mode = BindingMode.MANUAL, colorArgb = argb)
    _notebookBindingConfig.value = updated
    return scope.launch { preferencesRepository.setNotebookBindingConfig(updated) }
  }

  fun regenerateRandomBindingColor(random: Random = Random.Default): Int {
    val nextColor =
      JournalSpinePalette.pickCompatibleRandomColor(
        excludingColorArgb = _notebookBindingConfig.value.colorArgb,
        random = random,
      )
    val updated =
      _notebookBindingConfig.value.copy(mode = BindingMode.RANDOM, colorArgb = nextColor)
    _notebookBindingConfig.value = updated
    scope.launch { preferencesRepository.setNotebookBindingConfig(updated) }
    return nextColor
  }

  fun randomizeTheme(includeMode: Boolean = true, random: Random = Random.Default): AppAccentPreset {
    val currentPreset = _appAccentPreset.value
    val candidates = AppAccentPreset.randomizablePresets.filter { it != currentPreset }
    val nextPreset =
      if (candidates.isNotEmpty()) candidates[random.nextInt(candidates.size)]
      else AppAccentPreset.FOREST_GREEN
    selectAppAccentPreset(nextPreset)

    if (includeMode && _themeMode.value != ThemeMode.TRANSPARENT) {
      val modePool = listOf(ThemeMode.LIGHT, ThemeMode.PAPER_WHITE, ThemeMode.DARK, ThemeMode.BLACK)
      val nextMode = modePool.filter { it != _themeMode.value }.let { pool ->
        if (pool.isNotEmpty()) pool[random.nextInt(pool.size)] else ThemeMode.LIGHT
      }
      selectTheme(nextMode)
    }
    return nextPreset
  }

  fun updateTransparentWallpaper(filePath: String?, version: Long = System.currentTimeMillis()): Job {
    val config = TransparentWallpaperConfig(filePath = filePath, version = version)
    _transparentWallpaper.value = config
    return scope.launch { preferencesRepository.setTransparentWallpaper(filePath, version) }
  }
}

