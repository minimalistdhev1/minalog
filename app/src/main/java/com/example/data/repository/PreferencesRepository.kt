package com.example.data.repository

import com.example.data.local.BuiltInAffirmation
import com.example.data.local.BuiltInAffirmationsCatalog
import com.example.data.local.InspireMeDrawResult
import com.example.data.local.InspireMeShuffleBag
import com.example.data.local.InspireMeShuffleState
import com.example.data.preferences.AffirmationScheduleConfig
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.BindingMode
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.NotebookBindingConfig
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetInstanceConfig
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface PreferencesRepository {
  val themeMode: Flow<ThemeMode>
  val appAccentPreset: Flow<AppAccentPreset>
    get() = flowOf(AppAccentPreset.FOREST_GREEN)
  val appAccentCustomColorArgb: Flow<Int>
    get() = flowOf(AppAccentPreset.FOREST_GREEN.primaryLightArgb)
  val randomizeThemeOnLaunch: Flow<Boolean>
    get() = flowOf(false)
  val personalDictionary: Flow<Set<String>>
    get() = flowOf(emptySet())
  val remindersEnabled: Flow<Boolean>
    get() = flowOf(false)
  val appFontFamily: Flow<AppFontFamily>
  val appFontWeight: Flow<AppFontWeight>
    get() = flowOf(AppFontWeight.REGULAR)
  val leafTypographyPreference: Flow<com.example.ui.components.LeafTypographyPreference>
    get() = flowOf(com.example.ui.components.LeafTypographyPreference())
  val transparentWallpaper: Flow<TransparentWallpaperConfig>
  val lastOpenedJournalId: Flow<Long?>
  val journalLibraryViewMode: Flow<JournalLibraryViewMode>
  val homeSortOrder: Flow<HomeSortOrder>
    get() = flowOf(HomeSortOrder.NEWEST_FIRST)
  val notebookRimEnabled: Flow<Boolean>
    get() = flowOf(true)
  val notebookBindingConfig: Flow<NotebookBindingConfig>
    get() = flowOf(NotebookBindingConfig())
  val affirmationScheduleConfig: Flow<AffirmationScheduleConfig>
    get() = flowOf(AffirmationScheduleConfig())
  val notesWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig>
    get() = flowOf(EditorWritingSurfaceConfig())
  val journalsWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig>
    get() = flowOf(EditorWritingSurfaceConfig())
  val savedCustomTextColors: Flow<List<Int>>
    get() = flowOf(emptyList())
  val inspireMeShuffleState: Flow<InspireMeShuffleState>
    get() = flowOf(InspireMeShuffleState())
  val widgetDefaults: Flow<WidgetDefaultsConfig>
  val selectedAffirmationId: Flow<Long?>

  fun observeHomeViewMode(filter: NoteFilter): Flow<JournalLibraryViewMode> =
    flowOf(JournalLibraryViewMode.GRID)

  suspend fun setThemeMode(mode: ThemeMode)

  suspend fun setAppAccentPreset(preset: AppAccentPreset) {}

  suspend fun setAppAccentCustomColorArgb(argb: Int) {}

  suspend fun setRandomizeThemeOnLaunch(enabled: Boolean) {}

  suspend fun addWordToPersonalDictionary(word: String) {}

  suspend fun removeWordFromPersonalDictionary(word: String) {}

  suspend fun setRemindersEnabled(enabled: Boolean) {}

  suspend fun setAppFontFamily(fontFamily: AppFontFamily)

  suspend fun setAppFontWeight(fontWeight: AppFontWeight) {}

  suspend fun setLeafTypographyPreference(pref: com.example.ui.components.LeafTypographyPreference) {}

  suspend fun setTransparentWallpaper(filePath: String?, version: Long)

  suspend fun setLastOpenedJournalId(journalId: Long?)

  suspend fun setJournalLibraryViewMode(mode: JournalLibraryViewMode)

  suspend fun setHomeSortOrder(order: HomeSortOrder) {}

  suspend fun setNotebookRimEnabled(enabled: Boolean) {}

  suspend fun setBindingMode(mode: BindingMode) {}

  suspend fun setBindingColorArgb(argb: Int) {}

  suspend fun setNotebookBindingConfig(config: NotebookBindingConfig) {}

  suspend fun setAffirmationScheduleConfig(config: AffirmationScheduleConfig) {}

  suspend fun setNotesWritingSurfaceConfig(config: EditorWritingSurfaceConfig) {}

  suspend fun setJournalsWritingSurfaceConfig(config: EditorWritingSurfaceConfig) {}

  suspend fun setHomeViewMode(filter: NoteFilter, mode: JournalLibraryViewMode) {}

  suspend fun addSavedCustomTextColor(argb: Int) {}

  suspend fun removeSavedCustomTextColor(argb: Int) {}

  suspend fun setSavedCustomTextColors(colors: List<Int>) {}

  suspend fun setInspireMeShuffleState(state: InspireMeShuffleState) {}

  suspend fun drawNextInspireMeAffirmation(
    catalog: List<BuiltInAffirmation> = BuiltInAffirmationsCatalog.entries,
    random: Random = Random.Default,
  ): InspireMeDrawResult? =
    InspireMeShuffleBag.drawNext(
      catalog = catalog,
      state = InspireMeShuffleState(),
      random = random,
    )

  suspend fun setWidgetDefaults(defaults: WidgetDefaultsConfig)

  suspend fun setSelectedAffirmationId(id: Long?)

  suspend fun setWidgetConfig(appWidgetId: Int, config: WidgetInstanceConfig)

  suspend fun getWidgetConfig(appWidgetId: Int): WidgetInstanceConfig

  suspend fun clearWidgetPreferences(appWidgetId: Int)
}

class DefaultPreferencesRepository(private val dataStore: UserPreferencesDataStore) :
  PreferencesRepository {
  override val themeMode: Flow<ThemeMode> = dataStore.themeMode
  override val appAccentPreset: Flow<AppAccentPreset> = dataStore.appAccentPreset
  override val appAccentCustomColorArgb: Flow<Int> = dataStore.appAccentCustomColorArgb
  override val randomizeThemeOnLaunch: Flow<Boolean> = dataStore.randomizeThemeOnLaunch
  override val personalDictionary: Flow<Set<String>> = dataStore.personalDictionary
  override val remindersEnabled: Flow<Boolean> = dataStore.remindersEnabled
  override val appFontFamily: Flow<AppFontFamily> = dataStore.appFontFamily
  override val appFontWeight: Flow<AppFontWeight> = dataStore.appFontWeight
  override val leafTypographyPreference: Flow<com.example.ui.components.LeafTypographyPreference> =
    dataStore.leafTypographyPreference
  override val transparentWallpaper: Flow<TransparentWallpaperConfig> =
    dataStore.transparentWallpaper
  override val lastOpenedJournalId: Flow<Long?> = dataStore.lastOpenedJournalId
  override val journalLibraryViewMode: Flow<JournalLibraryViewMode> = dataStore.journalLibraryViewMode
  override val homeSortOrder: Flow<HomeSortOrder> = dataStore.homeSortOrder
  override val notebookRimEnabled: Flow<Boolean> = dataStore.notebookRimEnabled
  override val notebookBindingConfig: Flow<NotebookBindingConfig> = dataStore.notebookBindingConfig
  override val affirmationScheduleConfig: Flow<AffirmationScheduleConfig> =
    dataStore.affirmationScheduleConfig
  override val notesWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig> =
    dataStore.notesWritingSurfaceConfig
  override val journalsWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig> =
    dataStore.journalsWritingSurfaceConfig
  override val savedCustomTextColors: Flow<List<Int>> = dataStore.savedCustomTextColors
  override val inspireMeShuffleState: Flow<InspireMeShuffleState> = dataStore.inspireMeShuffleState
  override val widgetDefaults: Flow<WidgetDefaultsConfig> = dataStore.widgetDefaults
  override val selectedAffirmationId: Flow<Long?> = dataStore.selectedAffirmationId

  override fun observeHomeViewMode(filter: NoteFilter): Flow<JournalLibraryViewMode> =
    dataStore.observeHomeViewMode(filter)

  override suspend fun setThemeMode(mode: ThemeMode) = dataStore.setThemeMode(mode)

  override suspend fun setAppAccentPreset(preset: AppAccentPreset) =
    dataStore.setAppAccentPreset(preset)

  override suspend fun setAppAccentCustomColorArgb(argb: Int) =
    dataStore.setAppAccentCustomColorArgb(argb)

  override suspend fun setRandomizeThemeOnLaunch(enabled: Boolean) =
    dataStore.setRandomizeThemeOnLaunch(enabled)

  override suspend fun addWordToPersonalDictionary(word: String) =
    dataStore.addWordToPersonalDictionary(word)

  override suspend fun removeWordFromPersonalDictionary(word: String) =
    dataStore.removeWordFromPersonalDictionary(word)

  override suspend fun setRemindersEnabled(enabled: Boolean) =
    dataStore.setRemindersEnabled(enabled)

  override suspend fun setAppFontFamily(fontFamily: AppFontFamily) =
    dataStore.setAppFontFamily(fontFamily)

  override suspend fun setAppFontWeight(fontWeight: AppFontWeight) =
    dataStore.setAppFontWeight(fontWeight)

  override suspend fun setLeafTypographyPreference(
    pref: com.example.ui.components.LeafTypographyPreference
  ) = dataStore.setLeafTypographyPreference(pref)

  override suspend fun setTransparentWallpaper(filePath: String?, version: Long) =
    dataStore.setTransparentWallpaper(filePath, version)

  override suspend fun setLastOpenedJournalId(journalId: Long?) =
    dataStore.setLastOpenedJournalId(journalId)

  override suspend fun setJournalLibraryViewMode(mode: JournalLibraryViewMode) =
    dataStore.setJournalLibraryViewMode(mode)

  override suspend fun setHomeSortOrder(order: HomeSortOrder) = dataStore.setHomeSortOrder(order)

  override suspend fun setNotebookRimEnabled(enabled: Boolean) =
    dataStore.setNotebookRimEnabled(enabled)

  override suspend fun setBindingMode(mode: BindingMode) = dataStore.setBindingMode(mode)

  override suspend fun setBindingColorArgb(argb: Int) = dataStore.setBindingColorArgb(argb)

  override suspend fun setNotebookBindingConfig(config: NotebookBindingConfig) =
    dataStore.setNotebookBindingConfig(config)

  override suspend fun setAffirmationScheduleConfig(config: AffirmationScheduleConfig) =
    dataStore.setAffirmationScheduleConfig(config)

  override suspend fun setNotesWritingSurfaceConfig(config: EditorWritingSurfaceConfig) =
    dataStore.setNotesWritingSurfaceConfig(config)

  override suspend fun setJournalsWritingSurfaceConfig(config: EditorWritingSurfaceConfig) =
    dataStore.setJournalsWritingSurfaceConfig(config)

  override suspend fun setHomeViewMode(filter: NoteFilter, mode: JournalLibraryViewMode) =
    dataStore.setHomeViewMode(filter, mode)

  override suspend fun addSavedCustomTextColor(argb: Int) =
    dataStore.addSavedCustomTextColor(argb)

  override suspend fun removeSavedCustomTextColor(argb: Int) =
    dataStore.removeSavedCustomTextColor(argb)

  override suspend fun setSavedCustomTextColors(colors: List<Int>) =
    dataStore.setSavedCustomTextColors(colors)

  override suspend fun setInspireMeShuffleState(state: InspireMeShuffleState) =
    dataStore.setInspireMeShuffleState(state)

  override suspend fun drawNextInspireMeAffirmation(
    catalog: List<BuiltInAffirmation>,
    random: Random,
  ): InspireMeDrawResult? = dataStore.drawNextInspireMeAffirmation(catalog = catalog, random = random)

  override suspend fun setWidgetDefaults(defaults: WidgetDefaultsConfig) =
    dataStore.setWidgetDefaults(defaults)

  override suspend fun setSelectedAffirmationId(id: Long?) =
    dataStore.setSelectedAffirmationId(id)

  override suspend fun setWidgetConfig(appWidgetId: Int, config: WidgetInstanceConfig) =
    dataStore.setWidgetConfig(appWidgetId, config)

  override suspend fun getWidgetConfig(appWidgetId: Int): WidgetInstanceConfig =
    dataStore.getWidgetConfig(appWidgetId)

  override suspend fun clearWidgetPreferences(appWidgetId: Int) =
    dataStore.clearWidgetPreferences(appWidgetId)
}
