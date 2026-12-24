package com.example.data.preferences

import android.content.Context
import android.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.BuiltInAffirmation
import com.example.data.local.BuiltInAffirmationsCatalog
import com.example.data.local.InspireMeDrawResult
import com.example.data.local.InspireMeShuffleBag
import com.example.data.local.InspireMeShuffleState
import com.example.data.repository.NoteFilter
import java.io.IOException
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
  name = "mandms_preferences"
)

data class TransparentWallpaperConfig(
  val filePath: String? = null,
  val version: Long = 0L,
)

class UserPreferencesDataStore(private val context: Context) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val APP_FONT_FAMILY = stringPreferencesKey("app_font_family")
    val APP_FONT_WEIGHT = stringPreferencesKey("app_font_weight")
    val APP_ACCENT_PRESET = stringPreferencesKey("app_accent_preset")
    val APP_ACCENT_CUSTOM_COLOR = intPreferencesKey("app_accent_custom_color")
    val RANDOMIZE_THEME_ON_LAUNCH = booleanPreferencesKey("randomize_theme_on_launch")
    val PERSONAL_DICTIONARY = stringSetPreferencesKey("proofreading_personal_dictionary")
    val REMINDERS_ENABLED = booleanPreferencesKey("local_reminders_enabled")
    val SELECTED_AFFIRMATION_ID = longPreferencesKey("selected_affirmation_id")
    val TRANSPARENT_WALLPAPER_PATH = stringPreferencesKey("transparent_wallpaper_path")
    val TRANSPARENT_WALLPAPER_VERSION = longPreferencesKey("transparent_wallpaper_version")
    val LAST_OPENED_JOURNAL_ID = longPreferencesKey("last_opened_journal_id")
    val JOURNAL_LIBRARY_VIEW_MODE = stringPreferencesKey("journal_library_view_mode")
    val HOME_SORT_ORDER = stringPreferencesKey("home_sort_order")
    val NOTEBOOK_RIM_ENABLED = booleanPreferencesKey("notebook_rim_enabled")
    val BINDING_ENABLED = booleanPreferencesKey("binding_enabled")
    val BINDING_MODE = stringPreferencesKey("binding_mode")
    val BINDING_COLOR_ARGB = intPreferencesKey("binding_color_argb")

    // Affirmation display & rotation schedule
    val AFF_ROTATION_MODE = stringPreferencesKey("aff_rotation_mode")
    val AFF_DISPLAY_DURATION_MINUTES = intPreferencesKey("aff_display_duration_minutes")
    val AFF_DAILY_ID = longPreferencesKey("aff_daily_id")
    val AFF_DAILY_HOUR = intPreferencesKey("aff_daily_hour")
    val AFF_DAILY_MINUTE = intPreferencesKey("aff_daily_minute")
    val AFF_SCHEDULED_SLOTS_JSON = stringPreferencesKey("aff_scheduled_slots_json")
    val AFF_WEEKLY_MAP_JSON = stringPreferencesKey("aff_weekly_map_json")
    val AFF_RANDOM_ACTIVE_ID = longPreferencesKey("aff_random_active_id")
    val AFF_RANDOM_LAST_ID = longPreferencesKey("aff_random_last_id")
    val AFF_RANDOM_UNTIL_MS = longPreferencesKey("aff_random_until_ms")
    val AFF_LAST_DAY_KEY = intPreferencesKey("aff_last_day_key")
    val AFF_ACTIVE_ID = longPreferencesKey("aff_active_id")
    val AFF_HEADER_COLLAPSED = booleanPreferencesKey("aff_header_collapsed")
    val AFF_HEADER_COVER_PATH = stringPreferencesKey("aff_header_cover_path")
    val AFF_HEADER_TEXT_COLOR_ARGB = intPreferencesKey("aff_header_text_color_argb")

    // Independent writing-surface decorations (OFF by default for both Notes and Journals)
    val NOTES_RULED_PAPER_ENABLED = booleanPreferencesKey("notes_ruled_paper_enabled")
    val NOTES_RULED_PAPER_STYLE = stringPreferencesKey("notes_ruled_paper_style")
    val NOTES_LINE_COLOR_ARGB = intPreferencesKey("notes_line_color_argb")
    val NOTES_MARGIN_LINE_COLOR_ARGB = intPreferencesKey("notes_margin_line_color_argb")
    val NOTES_LINE_SPACING_EXTRA_DP = floatPreferencesKey("notes_line_spacing_extra_dp")
    val NOTES_EDITOR_BINDING_ENABLED = booleanPreferencesKey("notes_editor_binding_enabled")
    val NOTES_EDITOR_BINDING_COLOR_ARGB = intPreferencesKey("notes_editor_binding_color_argb")

    val JOURNALS_RULED_PAPER_ENABLED = booleanPreferencesKey("journals_ruled_paper_enabled")
    val JOURNALS_RULED_PAPER_STYLE = stringPreferencesKey("journals_ruled_paper_style")
    val JOURNALS_LINE_COLOR_ARGB = intPreferencesKey("journals_line_color_argb")
    val JOURNALS_MARGIN_LINE_COLOR_ARGB = intPreferencesKey("journals_margin_line_color_argb")
    val JOURNALS_LINE_SPACING_EXTRA_DP = floatPreferencesKey("journals_line_spacing_extra_dp")
    val JOURNALS_EDITOR_BINDING_ENABLED = booleanPreferencesKey("journals_editor_binding_enabled")
    val JOURNALS_EDITOR_BINDING_COLOR_ARGB = intPreferencesKey("journals_editor_binding_color_argb")
    val SAVED_CUSTOM_TEXT_COLORS = stringPreferencesKey("saved_custom_text_colors_csv")
    val INSPIRE_ME_SHUFFLE_STATE_JSON = stringPreferencesKey("inspire_me_shuffle_state_json")

    // Subtle leaf typography paragraph-stop preference cooldown
    val LEAF_STOP_ENABLED = booleanPreferencesKey("leaf_stop_enabled")
    val LEAF_STOP_REJECT_COUNT = intPreferencesKey("leaf_stop_reject_count")
    val LEAF_STOP_LAST_REJECT_DAY = intPreferencesKey("leaf_stop_last_reject_day")
    val LEAF_STOP_SUPPRESSED_UNTIL_MS = longPreferencesKey("leaf_stop_suppressed_until_ms")

    fun homeViewMode(filter: NoteFilter) = stringPreferencesKey("home_view_mode_${filter.name}")

    val DEFAULT_WIDGET_COLOR_PRESET = stringPreferencesKey("default_widget_color_preset")
    val DEFAULT_WIDGET_CUSTOM_COLOR = intPreferencesKey("default_widget_custom_color")
    val DEFAULT_WIDGET_TEXT_SIZE = floatPreferencesKey("default_widget_text_size")
    val DEFAULT_WIDGET_FONT_FAMILY = stringPreferencesKey("default_widget_font_family")
    val DEFAULT_WIDGET_LAYOUT_PRESET = stringPreferencesKey("default_widget_layout_preset")
    val DEFAULT_WIDGET_APPEARANCE_MODE = stringPreferencesKey("default_widget_appearance_mode")

    fun widgetSourceMode(appWidgetId: Int) = stringPreferencesKey("widget_source_$appWidgetId")

    fun widgetNoteId(appWidgetId: Int) = longPreferencesKey("widget_note_id_$appWidgetId")

    fun widgetColorPreset(appWidgetId: Int) = stringPreferencesKey("widget_color_preset_$appWidgetId")

    fun widgetCustomColor(appWidgetId: Int) = intPreferencesKey("widget_custom_color_$appWidgetId")

    fun widgetTextSize(appWidgetId: Int) = floatPreferencesKey("widget_text_size_$appWidgetId")

    fun widgetFontWeight(appWidgetId: Int) = stringPreferencesKey("widget_font_weight_$appWidgetId")

    fun widgetFontFamily(appWidgetId: Int) = stringPreferencesKey("widget_font_family_$appWidgetId")

    fun widgetAlignment(appWidgetId: Int) = stringPreferencesKey("widget_alignment_$appWidgetId")

    fun widgetLayoutPreset(appWidgetId: Int) = stringPreferencesKey("widget_layout_preset_$appWidgetId")

    fun widgetAppearanceMode(appWidgetId: Int) =
      stringPreferencesKey("widget_appearance_mode_$appWidgetId")
  }

  private val safeDataFlow: Flow<Preferences> =
    context.dataStore.data.catch { exception ->
      if (exception is IOException) {
        emit(emptyPreferences())
      } else {
        throw exception
      }
    }

  val themeMode: Flow<ThemeMode> =
    safeDataFlow.map { preferences ->
      val raw = preferences[Keys.THEME_MODE]
      ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.LIGHT
    }

  val appAccentPreset: Flow<AppAccentPreset> =
    safeDataFlow.map { preferences ->
      AppAccentPreset.fromStoredName(preferences[Keys.APP_ACCENT_PRESET])
    }

  val appAccentCustomColorArgb: Flow<Int> =
    safeDataFlow.map { preferences ->
      preferences[Keys.APP_ACCENT_CUSTOM_COLOR] ?: AppAccentPreset.FOREST_GREEN.primaryLightArgb
    }

  val randomizeThemeOnLaunch: Flow<Boolean> =
    safeDataFlow.map { preferences ->
      preferences[Keys.RANDOMIZE_THEME_ON_LAUNCH] ?: false
    }

  val personalDictionary: Flow<Set<String>> =
    safeDataFlow.map { preferences ->
      preferences[Keys.PERSONAL_DICTIONARY].orEmpty()
    }

  val remindersEnabled: Flow<Boolean> =
    safeDataFlow.map { preferences ->
      preferences[Keys.REMINDERS_ENABLED] ?: false
    }

  val appFontFamily: Flow<AppFontFamily> =
    safeDataFlow.map { preferences ->
      AppFontFamily.fromStoredName(preferences[Keys.APP_FONT_FAMILY])
    }

  val appFontWeight: Flow<AppFontWeight> =
    safeDataFlow.map { preferences ->
      AppFontWeight.fromStoredName(preferences[Keys.APP_FONT_WEIGHT])
    }

  val leafTypographyPreference: Flow<com.example.ui.components.LeafTypographyPreference> =
    safeDataFlow.map { preferences ->
      com.example.ui.components.LeafTypographyPreference(
        leafFullStopEnabled = preferences[Keys.LEAF_STOP_ENABLED] ?: true,
        rejectCount = preferences[Keys.LEAF_STOP_REJECT_COUNT] ?: 0,
        lastRejectDayKey = preferences[Keys.LEAF_STOP_LAST_REJECT_DAY] ?: 0,
        suppressedUntilEpochMs = preferences[Keys.LEAF_STOP_SUPPRESSED_UNTIL_MS] ?: 0L,
      )
    }

  val transparentWallpaper: Flow<TransparentWallpaperConfig> =
    safeDataFlow.map { preferences ->
      TransparentWallpaperConfig(
        filePath = preferences[Keys.TRANSPARENT_WALLPAPER_PATH]?.takeIf { it.isNotBlank() },
        version = preferences[Keys.TRANSPARENT_WALLPAPER_VERSION] ?: 0L,
      )
    }

  val lastOpenedJournalId: Flow<Long?> =
    safeDataFlow.map { preferences ->
      val id = preferences[Keys.LAST_OPENED_JOURNAL_ID] ?: -1L
      if (id > 0L) id else null
    }

  val journalLibraryViewMode: Flow<JournalLibraryViewMode> =
    safeDataFlow.map { preferences ->
      JournalLibraryViewMode.fromStoredName(preferences[Keys.JOURNAL_LIBRARY_VIEW_MODE])
    }

  val homeSortOrder: Flow<HomeSortOrder> =
    safeDataFlow.map { preferences ->
      HomeSortOrder.fromStoredName(preferences[Keys.HOME_SORT_ORDER])
    }

  val notebookRimEnabled: Flow<Boolean> =
    safeDataFlow.map { preferences ->
      preferences[Keys.BINDING_ENABLED] ?: preferences[Keys.NOTEBOOK_RIM_ENABLED] ?: true
    }

  val notebookBindingConfig: Flow<NotebookBindingConfig> =
    safeDataFlow.map { preferences ->
      NotebookBindingConfig(
        enabled =
          preferences[Keys.BINDING_ENABLED] ?: preferences[Keys.NOTEBOOK_RIM_ENABLED] ?: true,
        mode = BindingMode.fromStoredName(preferences[Keys.BINDING_MODE]),
        colorArgb =
          preferences[Keys.BINDING_COLOR_ARGB] ?: NotebookBindingConfig.DEFAULT_BINDING_COLOR_ARGB,
      )
    }

  val affirmationScheduleConfig: Flow<AffirmationScheduleConfig> =
    safeDataFlow.map { preferences ->
      AffirmationScheduleConfig(
        rotationMode = AffirmationRotationMode.fromStoredName(preferences[Keys.AFF_ROTATION_MODE]),
        displayDurationMinutes =
          preferences[Keys.AFF_DISPLAY_DURATION_MINUTES]
            ?: AffirmationScheduleConfig.DEFAULT_DURATION_MINUTES,
        dailyAffirmationId = preferences[Keys.AFF_DAILY_ID]?.takeIf { it > 0L },
        dailyRotationHour = (preferences[Keys.AFF_DAILY_HOUR] ?: 6).coerceIn(0, 23),
        dailyRotationMinute = (preferences[Keys.AFF_DAILY_MINUTE] ?: 0).coerceIn(0, 59),
        scheduledSlots =
          AffirmationScheduleConfig.decodeSlots(preferences[Keys.AFF_SCHEDULED_SLOTS_JSON]),
        weeklyAssignments =
          AffirmationScheduleConfig.decodeWeeklyAssignments(preferences[Keys.AFF_WEEKLY_MAP_JSON]),
        randomActiveAffirmationId = preferences[Keys.AFF_RANDOM_ACTIVE_ID]?.takeIf { it > 0L },
        randomLastAffirmationId = preferences[Keys.AFF_RANDOM_LAST_ID]?.takeIf { it > 0L },
        randomActiveUntilEpochMs = preferences[Keys.AFF_RANDOM_UNTIL_MS] ?: 0L,
        lastEvaluatedDayKey = preferences[Keys.AFF_LAST_DAY_KEY] ?: 0,
        activeAffirmationId = preferences[Keys.AFF_ACTIVE_ID]?.takeIf { it > 0L },
        headerCollapsed = preferences[Keys.AFF_HEADER_COLLAPSED] ?: false,
        headerCoverPath = preferences[Keys.AFF_HEADER_COVER_PATH]?.takeIf { it.isNotBlank() },
        headerTextColorArgb = preferences[Keys.AFF_HEADER_TEXT_COLOR_ARGB],
      )
    }

  val notesWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig> =
    safeDataFlow.map { preferences ->
      EditorWritingSurfaceConfig(
        ruledPaperEnabled = preferences[Keys.NOTES_RULED_PAPER_ENABLED] ?: false,
        ruledPaperStyle = RuledPaperStyle.fromStoredName(preferences[Keys.NOTES_RULED_PAPER_STYLE]),
        lineColorArgb =
          preferences[Keys.NOTES_LINE_COLOR_ARGB]
            ?: EditorWritingSurfaceConfig.DEFAULT_LINE_COLOR_ARGB,
        marginLineColorArgb =
          preferences[Keys.NOTES_MARGIN_LINE_COLOR_ARGB]
            ?: EditorWritingSurfaceConfig.DEFAULT_MARGIN_COLOR_ARGB,
        lineSpacingExtraDp = preferences[Keys.NOTES_LINE_SPACING_EXTRA_DP] ?: 0f,
        bindingEnabled = preferences[Keys.NOTES_EDITOR_BINDING_ENABLED] ?: false,
        bindingColorArgb =
          preferences[Keys.NOTES_EDITOR_BINDING_COLOR_ARGB]
            ?: NotebookBindingConfig.DEFAULT_BINDING_COLOR_ARGB,
      )
    }

  val journalsWritingSurfaceConfig: Flow<EditorWritingSurfaceConfig> =
    safeDataFlow.map { preferences ->
      EditorWritingSurfaceConfig(
        ruledPaperEnabled = preferences[Keys.JOURNALS_RULED_PAPER_ENABLED] ?: false,
        ruledPaperStyle =
          RuledPaperStyle.fromStoredName(preferences[Keys.JOURNALS_RULED_PAPER_STYLE]),
        lineColorArgb =
          preferences[Keys.JOURNALS_LINE_COLOR_ARGB]
            ?: EditorWritingSurfaceConfig.DEFAULT_LINE_COLOR_ARGB,
        marginLineColorArgb =
          preferences[Keys.JOURNALS_MARGIN_LINE_COLOR_ARGB]
            ?: EditorWritingSurfaceConfig.DEFAULT_MARGIN_COLOR_ARGB,
        lineSpacingExtraDp = preferences[Keys.JOURNALS_LINE_SPACING_EXTRA_DP] ?: 0f,
        bindingEnabled = preferences[Keys.JOURNALS_EDITOR_BINDING_ENABLED] ?: false,
        bindingColorArgb =
          preferences[Keys.JOURNALS_EDITOR_BINDING_COLOR_ARGB]
            ?: NotebookBindingConfig.DEFAULT_BINDING_COLOR_ARGB,
      )
    }

  val savedCustomTextColors: Flow<List<Int>> =
    safeDataFlow.map { preferences ->
      com.example.ui.components.decodeCustomColorsCsv(preferences[Keys.SAVED_CUSTOM_TEXT_COLORS])
    }

  val inspireMeShuffleState: Flow<InspireMeShuffleState> =
    safeDataFlow.map { preferences ->
      InspireMeShuffleState.decodeFromJson(preferences[Keys.INSPIRE_ME_SHUFFLE_STATE_JSON])
    }

  fun observeHomeViewMode(filter: NoteFilter): Flow<JournalLibraryViewMode> =
    safeDataFlow.map { preferences ->
      val stored = preferences[Keys.homeViewMode(filter)]
      if (stored == null) JournalLibraryViewMode.GRID
      else JournalLibraryViewMode.fromStoredName(stored)
    }

  val widgetDefaults: Flow<WidgetDefaultsConfig> =
    safeDataFlow.map { preferences -> extractWidgetDefaults(preferences) }

  val selectedAffirmationId: Flow<Long?> =
    safeDataFlow.map { preferences ->
      val id = preferences[Keys.SELECTED_AFFIRMATION_ID] ?: -1L
      if (id > 0L) id else null
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { preferences -> preferences[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setAppAccentPreset(preset: AppAccentPreset) {
    context.dataStore.edit { preferences -> preferences[Keys.APP_ACCENT_PRESET] = preset.name }
  }

  suspend fun setAppAccentCustomColorArgb(argb: Int) {
    context.dataStore.edit { preferences ->
      preferences[Keys.APP_ACCENT_CUSTOM_COLOR] = argb
      preferences[Keys.APP_ACCENT_PRESET] = AppAccentPreset.CUSTOM.name
    }
  }

  suspend fun setRandomizeThemeOnLaunch(enabled: Boolean) {
    context.dataStore.edit { preferences ->
      preferences[Keys.RANDOMIZE_THEME_ON_LAUNCH] = enabled
    }
  }

  suspend fun addWordToPersonalDictionary(word: String) {
    val clean = word.trim().lowercase(Locale.ROOT)
    if (clean.isEmpty()) return
    context.dataStore.edit { preferences ->
      val current = preferences[Keys.PERSONAL_DICTIONARY].orEmpty()
      preferences[Keys.PERSONAL_DICTIONARY] = current + clean
    }
  }

  suspend fun removeWordFromPersonalDictionary(word: String) {
    val clean = word.trim().lowercase(Locale.ROOT)
    if (clean.isEmpty()) return
    context.dataStore.edit { preferences ->
      val current = preferences[Keys.PERSONAL_DICTIONARY].orEmpty()
      preferences[Keys.PERSONAL_DICTIONARY] = current - clean
    }
  }

  suspend fun setRemindersEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
      preferences[Keys.REMINDERS_ENABLED] = enabled
    }
  }

  suspend fun setAppFontFamily(fontFamily: AppFontFamily) {
    context.dataStore.edit { preferences -> preferences[Keys.APP_FONT_FAMILY] = fontFamily.name }
  }

  suspend fun setAppFontWeight(fontWeight: AppFontWeight) {
    context.dataStore.edit { preferences -> preferences[Keys.APP_FONT_WEIGHT] = fontWeight.name }
  }

  suspend fun setLeafTypographyPreference(pref: com.example.ui.components.LeafTypographyPreference) {
    context.dataStore.edit { preferences ->
      preferences[Keys.LEAF_STOP_ENABLED] = pref.leafFullStopEnabled
      preferences[Keys.LEAF_STOP_REJECT_COUNT] = pref.rejectCount
      preferences[Keys.LEAF_STOP_LAST_REJECT_DAY] = pref.lastRejectDayKey
      preferences[Keys.LEAF_STOP_SUPPRESSED_UNTIL_MS] = pref.suppressedUntilEpochMs
    }
  }

  suspend fun setTransparentWallpaper(filePath: String?, version: Long) {
    context.dataStore.edit { preferences ->
      if (filePath.isNullOrBlank()) {
        preferences.remove(Keys.TRANSPARENT_WALLPAPER_PATH)
      } else {
        preferences[Keys.TRANSPARENT_WALLPAPER_PATH] = filePath
      }
      preferences[Keys.TRANSPARENT_WALLPAPER_VERSION] = version
    }
  }

  suspend fun setLastOpenedJournalId(journalId: Long?) {
    context.dataStore.edit { preferences ->
      if (journalId != null && journalId > 0L) {
        preferences[Keys.LAST_OPENED_JOURNAL_ID] = journalId
      } else {
        preferences.remove(Keys.LAST_OPENED_JOURNAL_ID)
      }
    }
  }

  suspend fun setJournalLibraryViewMode(mode: JournalLibraryViewMode) {
    context.dataStore.edit { preferences ->
      preferences[Keys.JOURNAL_LIBRARY_VIEW_MODE] = mode.name
    }
  }

  suspend fun setHomeSortOrder(order: HomeSortOrder) {
    context.dataStore.edit { preferences ->
      preferences[Keys.HOME_SORT_ORDER] = order.name
    }
  }

  suspend fun setNotebookRimEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
      preferences[Keys.NOTEBOOK_RIM_ENABLED] = enabled
      preferences[Keys.BINDING_ENABLED] = enabled
    }
  }

  suspend fun setBindingMode(mode: BindingMode) {
    context.dataStore.edit { preferences ->
      preferences[Keys.BINDING_MODE] = mode.name
    }
  }

  suspend fun setBindingColorArgb(argb: Int) {
    context.dataStore.edit { preferences ->
      preferences[Keys.BINDING_COLOR_ARGB] = argb
    }
  }

  suspend fun setNotebookBindingConfig(config: NotebookBindingConfig) {
    context.dataStore.edit { preferences ->
      preferences[Keys.NOTEBOOK_RIM_ENABLED] = config.enabled
      preferences[Keys.BINDING_ENABLED] = config.enabled
      preferences[Keys.BINDING_MODE] = config.mode.name
      preferences[Keys.BINDING_COLOR_ARGB] = config.colorArgb
    }
  }

  suspend fun setAffirmationScheduleConfig(config: AffirmationScheduleConfig) {
    context.dataStore.edit { preferences ->
      preferences[Keys.AFF_ROTATION_MODE] = config.rotationMode.name
      preferences[Keys.AFF_DISPLAY_DURATION_MINUTES] = config.displayDurationMinutes.coerceAtLeast(1)
      if (config.dailyAffirmationId != null && config.dailyAffirmationId > 0L) {
        preferences[Keys.AFF_DAILY_ID] = config.dailyAffirmationId
      } else {
        preferences.remove(Keys.AFF_DAILY_ID)
      }
      preferences[Keys.AFF_DAILY_HOUR] = config.dailyRotationHour.coerceIn(0, 23)
      preferences[Keys.AFF_DAILY_MINUTE] = config.dailyRotationMinute.coerceIn(0, 59)
      preferences[Keys.AFF_SCHEDULED_SLOTS_JSON] =
        AffirmationScheduleConfig.encodeSlots(config.scheduledSlots)
      preferences[Keys.AFF_WEEKLY_MAP_JSON] =
        AffirmationScheduleConfig.encodeWeeklyAssignments(config.weeklyAssignments)
      if (config.randomActiveAffirmationId != null && config.randomActiveAffirmationId > 0L) {
        preferences[Keys.AFF_RANDOM_ACTIVE_ID] = config.randomActiveAffirmationId
      } else {
        preferences.remove(Keys.AFF_RANDOM_ACTIVE_ID)
      }
      if (config.randomLastAffirmationId != null && config.randomLastAffirmationId > 0L) {
        preferences[Keys.AFF_RANDOM_LAST_ID] = config.randomLastAffirmationId
      } else {
        preferences.remove(Keys.AFF_RANDOM_LAST_ID)
      }
      preferences[Keys.AFF_RANDOM_UNTIL_MS] = config.randomActiveUntilEpochMs
      preferences[Keys.AFF_LAST_DAY_KEY] = config.lastEvaluatedDayKey
      if (config.activeAffirmationId != null && config.activeAffirmationId > 0L) {
        preferences[Keys.AFF_ACTIVE_ID] = config.activeAffirmationId
        preferences[Keys.SELECTED_AFFIRMATION_ID] = config.activeAffirmationId
      } else {
        preferences.remove(Keys.AFF_ACTIVE_ID)
      }
      preferences[Keys.AFF_HEADER_COLLAPSED] = config.headerCollapsed
      if (!config.headerCoverPath.isNullOrBlank()) {
        preferences[Keys.AFF_HEADER_COVER_PATH] = config.headerCoverPath
      } else {
        preferences.remove(Keys.AFF_HEADER_COVER_PATH)
      }
      if (config.headerTextColorArgb != null) {
        preferences[Keys.AFF_HEADER_TEXT_COLOR_ARGB] = config.headerTextColorArgb
      } else {
        preferences.remove(Keys.AFF_HEADER_TEXT_COLOR_ARGB)
      }
    }
  }

  suspend fun setNotesWritingSurfaceConfig(config: EditorWritingSurfaceConfig) {
    context.dataStore.edit { preferences ->
      preferences[Keys.NOTES_RULED_PAPER_ENABLED] = config.ruledPaperEnabled
      preferences[Keys.NOTES_RULED_PAPER_STYLE] = config.ruledPaperStyle.name
      preferences[Keys.NOTES_LINE_COLOR_ARGB] = config.lineColorArgb
      preferences[Keys.NOTES_MARGIN_LINE_COLOR_ARGB] = config.marginLineColorArgb
      preferences[Keys.NOTES_LINE_SPACING_EXTRA_DP] = config.lineSpacingExtraDp.coerceIn(0f, 16f)
      preferences[Keys.NOTES_EDITOR_BINDING_ENABLED] = config.bindingEnabled
      preferences[Keys.NOTES_EDITOR_BINDING_COLOR_ARGB] = config.bindingColorArgb
    }
  }

  suspend fun setJournalsWritingSurfaceConfig(config: EditorWritingSurfaceConfig) {
    context.dataStore.edit { preferences ->
      preferences[Keys.JOURNALS_RULED_PAPER_ENABLED] = config.ruledPaperEnabled
      preferences[Keys.JOURNALS_RULED_PAPER_STYLE] = config.ruledPaperStyle.name
      preferences[Keys.JOURNALS_LINE_COLOR_ARGB] = config.lineColorArgb
      preferences[Keys.JOURNALS_MARGIN_LINE_COLOR_ARGB] = config.marginLineColorArgb
      preferences[Keys.JOURNALS_LINE_SPACING_EXTRA_DP] = config.lineSpacingExtraDp.coerceIn(0f, 16f)
      preferences[Keys.JOURNALS_EDITOR_BINDING_ENABLED] = config.bindingEnabled
      preferences[Keys.JOURNALS_EDITOR_BINDING_COLOR_ARGB] = config.bindingColorArgb
    }
  }

  suspend fun setHomeViewMode(filter: NoteFilter, mode: JournalLibraryViewMode) {
    context.dataStore.edit { preferences ->
      preferences[Keys.homeViewMode(filter)] = mode.name
    }
  }

  suspend fun addSavedCustomTextColor(argb: Int) {
    val normalized = com.example.ui.components.normalizeSolidTextColorArgb(argb)
    context.dataStore.edit { preferences ->
      val existing =
        com.example.ui.components.decodeCustomColorsCsv(preferences[Keys.SAVED_CUSTOM_TEXT_COLORS])
      val updated = (listOf(normalized) + existing.filterNot { it == normalized }).take(24)
      preferences[Keys.SAVED_CUSTOM_TEXT_COLORS] =
        com.example.ui.components.encodeCustomColorsCsv(updated)
    }
  }

  suspend fun removeSavedCustomTextColor(argb: Int) {
    val normalized = com.example.ui.components.normalizeSolidTextColorArgb(argb)
    context.dataStore.edit { preferences ->
      val existing =
        com.example.ui.components.decodeCustomColorsCsv(preferences[Keys.SAVED_CUSTOM_TEXT_COLORS])
      val updated = existing.filterNot { it == normalized }
      if (updated.isEmpty()) {
        preferences.remove(Keys.SAVED_CUSTOM_TEXT_COLORS)
      } else {
        preferences[Keys.SAVED_CUSTOM_TEXT_COLORS] =
          com.example.ui.components.encodeCustomColorsCsv(updated)
      }
    }
  }

  suspend fun setSavedCustomTextColors(colors: List<Int>) {
    val normalized =
      colors.map { com.example.ui.components.normalizeSolidTextColorArgb(it) }.distinct().take(24)
    context.dataStore.edit { preferences ->
      if (normalized.isEmpty()) {
        preferences.remove(Keys.SAVED_CUSTOM_TEXT_COLORS)
      } else {
        preferences[Keys.SAVED_CUSTOM_TEXT_COLORS] =
          com.example.ui.components.encodeCustomColorsCsv(normalized)
      }
    }
  }

  suspend fun setInspireMeShuffleState(state: InspireMeShuffleState) {
    context.dataStore.edit { preferences ->
      preferences[Keys.INSPIRE_ME_SHUFFLE_STATE_JSON] = state.encodeToJson()
    }
  }

  suspend fun drawNextInspireMeAffirmation(
    catalog: List<BuiltInAffirmation> = BuiltInAffirmationsCatalog.entries,
    random: Random = Random.Default,
  ): InspireMeDrawResult? {
    var result: InspireMeDrawResult? = null
    context.dataStore.edit { preferences ->
      val currentState =
        InspireMeShuffleState.decodeFromJson(preferences[Keys.INSPIRE_ME_SHUFFLE_STATE_JSON])
      val draw = InspireMeShuffleBag.drawNext(catalog = catalog, state = currentState, random = random)
      if (draw != null) {
        preferences[Keys.INSPIRE_ME_SHUFFLE_STATE_JSON] = draw.nextState.encodeToJson()
        result = draw
      }
    }
    return result
  }

  suspend fun setWidgetDefaults(defaults: WidgetDefaultsConfig) {
    context.dataStore.edit { preferences ->
      preferences[Keys.DEFAULT_WIDGET_COLOR_PRESET] = defaults.colorPreset.name
      preferences[Keys.DEFAULT_WIDGET_CUSTOM_COLOR] = defaults.customColorArgb
      preferences[Keys.DEFAULT_WIDGET_TEXT_SIZE] = sanitizeWidgetTextSizeSp(defaults.textSizeSp)
      preferences[Keys.DEFAULT_WIDGET_FONT_FAMILY] = defaults.fontFamily.name
      preferences[Keys.DEFAULT_WIDGET_LAYOUT_PRESET] = defaults.layoutPreset.name
      preferences[Keys.DEFAULT_WIDGET_APPEARANCE_MODE] = defaults.appearanceMode.name
    }
  }

  suspend fun setSelectedAffirmationId(id: Long?) {
    context.dataStore.edit { preferences ->
      if (id != null && id > 0L) {
        preferences[Keys.SELECTED_AFFIRMATION_ID] = id
      } else {
        preferences.remove(Keys.SELECTED_AFFIRMATION_ID)
      }
    }
  }

  suspend fun setWidgetConfig(appWidgetId: Int, config: WidgetInstanceConfig) {
    if (appWidgetId <= 0) return
    context.dataStore.edit { preferences ->
      preferences[Keys.widgetSourceMode(appWidgetId)] = config.sourceMode.name
      if (config.specificNoteId != null && config.specificNoteId > 0L) {
        preferences[Keys.widgetNoteId(appWidgetId)] = config.specificNoteId
      } else {
        preferences.remove(Keys.widgetNoteId(appWidgetId))
      }
      preferences[Keys.widgetColorPreset(appWidgetId)] = config.colorPreset.name
      preferences[Keys.widgetCustomColor(appWidgetId)] = config.customColorArgb
      preferences[Keys.widgetTextSize(appWidgetId)] = sanitizeWidgetTextSizeSp(config.textSizeSp)
      preferences[Keys.widgetFontWeight(appWidgetId)] = config.fontWeight.name
      preferences[Keys.widgetFontFamily(appWidgetId)] = config.fontFamily.name
      preferences[Keys.widgetAlignment(appWidgetId)] = config.textAlignment.name
      preferences[Keys.widgetLayoutPreset(appWidgetId)] = config.layoutPreset.name
      preferences[Keys.widgetAppearanceMode(appWidgetId)] = config.appearanceMode.name
    }
  }

  suspend fun getWidgetConfig(appWidgetId: Int): WidgetInstanceConfig {
    val preferences = safeDataFlow.first()
    val defaults = extractWidgetDefaults(preferences)
    if (appWidgetId <= 0) {
      return WidgetInstanceConfig(
        colorPreset = defaults.colorPreset,
        customColorArgb = defaults.customColorArgb,
        textSizeSp = defaults.textSizeSp,
        fontFamily = defaults.fontFamily,
        layoutPreset = defaults.layoutPreset,
        appearanceMode = defaults.appearanceMode,
      )
    }

    val sourceMode = WidgetSourceMode.fromStoredName(preferences[Keys.widgetSourceMode(appWidgetId)])

    val rawNoteId = preferences[Keys.widgetNoteId(appWidgetId)] ?: -1L
    val specificNoteId = if (rawNoteId > 0L) rawNoteId else null

    val colorPreset =
      preferences[Keys.widgetColorPreset(appWidgetId)]?.let {
        WidgetColorPreset.fromStoredName(it)
      } ?: defaults.colorPreset

    val customColorArgb =
      preferences[Keys.widgetCustomColor(appWidgetId)] ?: defaults.customColorArgb

    val textSizeSp =
      sanitizeWidgetTextSizeSp(
        preferences[Keys.widgetTextSize(appWidgetId)] ?: defaults.textSizeSp
      )

    val fontWeight = WidgetFontWeight.fromStoredName(preferences[Keys.widgetFontWeight(appWidgetId)])

    val fontFamily =
      preferences[Keys.widgetFontFamily(appWidgetId)]?.let {
        WidgetFontFamily.fromStoredName(it)
      } ?: defaults.fontFamily

    val textAlignment =
      WidgetTextAlignment.fromStoredName(preferences[Keys.widgetAlignment(appWidgetId)])

    val layoutPreset =
      preferences[Keys.widgetLayoutPreset(appWidgetId)]?.let {
        WidgetLayoutPreset.fromStoredName(it)
      } ?: defaults.layoutPreset

    val appearanceMode =
      preferences[Keys.widgetAppearanceMode(appWidgetId)]?.let {
        WidgetAppearanceMode.fromStoredName(it)
      } ?: defaults.appearanceMode

    return WidgetInstanceConfig(
      sourceMode = sourceMode,
      specificNoteId = specificNoteId,
      colorPreset = colorPreset,
      customColorArgb = customColorArgb,
      textSizeSp = textSizeSp,
      fontWeight = fontWeight,
      fontFamily = fontFamily,
      textAlignment = textAlignment,
      layoutPreset = layoutPreset,
      appearanceMode = appearanceMode,
    )
  }

  suspend fun clearWidgetPreferences(appWidgetId: Int) {
    if (appWidgetId <= 0) return
    context.dataStore.edit { preferences ->
      preferences.remove(Keys.widgetSourceMode(appWidgetId))
      preferences.remove(Keys.widgetNoteId(appWidgetId))
      preferences.remove(Keys.widgetColorPreset(appWidgetId))
      preferences.remove(Keys.widgetCustomColor(appWidgetId))
      preferences.remove(Keys.widgetTextSize(appWidgetId))
      preferences.remove(Keys.widgetFontWeight(appWidgetId))
      preferences.remove(Keys.widgetFontFamily(appWidgetId))
      preferences.remove(Keys.widgetAlignment(appWidgetId))
      preferences.remove(Keys.widgetLayoutPreset(appWidgetId))
      preferences.remove(Keys.widgetAppearanceMode(appWidgetId))
    }
  }

  private fun extractWidgetDefaults(preferences: Preferences): WidgetDefaultsConfig {
    return WidgetDefaultsConfig(
      colorPreset =
        WidgetColorPreset.fromStoredName(preferences[Keys.DEFAULT_WIDGET_COLOR_PRESET]),
      customColorArgb = preferences[Keys.DEFAULT_WIDGET_CUSTOM_COLOR] ?: Color.WHITE,
      textSizeSp = sanitizeWidgetTextSizeSp(preferences[Keys.DEFAULT_WIDGET_TEXT_SIZE]),
      fontFamily = WidgetFontFamily.fromStoredName(preferences[Keys.DEFAULT_WIDGET_FONT_FAMILY]),
      layoutPreset =
        WidgetLayoutPreset.fromStoredName(preferences[Keys.DEFAULT_WIDGET_LAYOUT_PRESET]),
      appearanceMode =
        WidgetAppearanceMode.fromStoredName(preferences[Keys.DEFAULT_WIDGET_APPEARANCE_MODE]),
    )
  }
}
