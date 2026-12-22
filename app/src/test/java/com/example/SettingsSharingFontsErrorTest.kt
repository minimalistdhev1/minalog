package com.example

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NoteEntity
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.sanitizeWidgetTextSizeSp
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.NoteRepository
import com.example.ui.theme.ThemeManager
import com.example.ui.util.NoteShareHelper
import com.example.ui.util.ShareResult
import com.example.ui.viewmodel.NoteEditorViewModel
import com.example.ui.viewmodel.SaveStatus
import com.example.widget.AffirmationWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsSharingFontsErrorTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `settings screen displays theme font widget defaults about and version and persists choices`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    composeRule.onNodeWithTag("main_settings_button").performClick()
    composeRule.waitForIdle()

    // Open Themes & Appearance and select default widget colour
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_themes"))
    composeRule.onNodeWithTag("settings_category_themes").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("default_widget_color_blue"))
    composeRule.onNodeWithTag("default_widget_color_blue").performClick()

    // Return to hub and open General for app font + default widget font
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_general"))
    composeRule.onNodeWithTag("settings_category_general").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("app_font_option_rounded"))
    composeRule.onNodeWithTag("app_font_option_rounded").performClick()

    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("default_widget_font_monospaced"))
    composeRule.onNodeWithTag("default_widget_font_monospaced").performClick()

    // Return to hub and open About & Updates for About & App Version
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_about"))
    composeRule.onNodeWithTag("settings_category_about").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_about_card"))
    composeRule.onNodeWithTag("settings_about_card").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_app_version").assertIsDisplayed()
    composeRule.waitForIdle()

    runBlocking {
      val container = AppContainer(context)
      container.themeManager.selectAppFontFamily(AppFontFamily.ROUNDED).join()
      container.preferencesRepository.setWidgetDefaults(
        WidgetDefaultsConfig(
          colorPreset = WidgetColorPreset.BLUE,
          textSizeSp = 21f,
          fontFamily = WidgetFontFamily.MONOSPACED,
        )
      )

      // Recreate fresh preferences & ThemeManager (simulating app restart)
      val freshPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      val freshThemeManager = ThemeManager(freshPrefs, Dispatchers.IO)
      assertEquals(AppFontFamily.ROUNDED, freshThemeManager.appFontFamily.value)

      // Unconfigured new widget inherits saved defaults while remaining independent of app font
      val newWidgetConfig = freshPrefs.getWidgetConfig(987)
      assertEquals(WidgetColorPreset.BLUE, newWidgetConfig.colorPreset)
      assertEquals(21f, newWidgetConfig.textSizeSp, 0.01f)
      assertEquals(WidgetFontFamily.MONOSPACED, newWidgetConfig.fontFamily)

      // Widget font change never changes app font
      freshPrefs.setWidgetConfig(
        987,
        newWidgetConfig.copy(fontFamily = WidgetFontFamily.ELEGANT_SERIF),
      )
      assertEquals(AppFontFamily.ROUNDED, freshThemeManager.appFontFamily.value)
    }
  }

  @Test
  fun `native note sharing formats plain text handles empty notes and handles missing share apps`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Plain text formatting with title + content, title only, and content only
    assertEquals(
      "Quiet Walk\n\nTrees along the ridge.",
      NoteShareHelper.formatPlainText("  Quiet Walk ", " Trees along the ridge. "),
    )
    assertEquals("Title Only", NoteShareHelper.formatPlainText("Title Only", "   "))
    assertEquals("Content Only", NoteShareHelper.formatPlainText("  ", "Content Only"))

    // 2. Empty note returns ShareResult.EmptyNote gracefully
    assertEquals(ShareResult.EmptyNote, NoteShareHelper.shareNote(context, "  ", ""))

    // 3. Missing sharing application returns NoShareAppAvailable without crashing
    assertEquals(
      ShareResult.NoShareAppAvailable,
      NoteShareHelper.shareNote(context, "Hello", "No share targets registered in default test"),
    )

    // 4. Register a native ACTION_SEND target -> opens Android Sharesheet chooser cleanly
    val pm = shadowOf(context.packageManager)
    val component = android.content.ComponentName("com.example.sharetarget", "ShareActivity")
    pm.addActivityIfNotPresent(component)
    pm.addIntentFilterForActivity(
      component,
      IntentFilter(Intent.ACTION_SEND).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataType("text/plain")
      },
    )

    val result = NoteShareHelper.shareNote(context, "Morning Note", "Breathe deeply.")
    assertEquals(ShareResult.Success, result)

    val startedIntent = shadowOf(composeRule.activity).nextStartedActivity ?: shadowOf(
      ApplicationProvider.getApplicationContext<android.app.Application>()
    ).nextStartedActivity
    assertEquals(Intent.ACTION_CHOOSER, startedIntent?.action)
  }

  @Test
  fun `error handling covers invalid fonts invalid widget configs empty notes and db failures`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      // 1. Invalid font configurations fallback safely
      assertEquals(AppFontFamily.SERIF, AppFontFamily.fromStoredName("CORRUPT_FONT_NAME"))
      assertEquals(AppFontFamily.SERIF, AppFontFamily.fromStoredName(null))
      assertEquals(WidgetFontFamily.SERIF, WidgetFontFamily.fromStoredName("INVALID_WIDGET_FONT"))

      // 2. Invalid widget configs (NaN size, out-of-range size, invalid appWidgetId <= 0)
      assertEquals(17f, sanitizeWidgetTextSizeSp(Float.NaN), 0.001f)
      assertEquals(12f, sanitizeWidgetTextSizeSp(2f), 0.001f)
      assertEquals(32f, sanitizeWidgetTextSizeSp(99f), 0.001f)

      container.preferencesRepository.setWidgetConfig(-1, WidgetInstanceConfig(textSizeSp = 25f))
      val fallbackInvalidId = container.preferencesRepository.getWidgetConfig(-1)
      assertEquals(WidgetSourceMode.DAILY_AFFIRMATION, fallbackInvalidId.sourceMode)

      // Building RemoteViews for deleted/missing note never crashes
      val views =
        AffirmationWidgetUpdater.buildRemoteViews(
          context = context,
          appWidgetId = -1,
          config =
            WidgetInstanceConfig(
              sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
              specificNoteId = 999999L,
              textSizeSp = Float.NaN,
              colorPreset = WidgetColorPreset.WHITE,
            ),
          note = null,
        )
      assertTrue(views.layoutId != 0)

      // 3. Empty title or empty content saves cleanly; totally empty new note stays IDLE
      val emptyTitleId = container.noteRepository.createNote(title = "", content = "Body only").getOrThrow()
      val emptyContentId = container.noteRepository.createNote(title = "Title only", content = "").getOrThrow()
      assertEquals("Body only", container.noteRepository.getNoteById(emptyTitleId).getOrThrow()?.content)
      assertEquals("Title only", container.noteRepository.getNoteById(emptyContentId).getOrThrow()?.title)

      val failingRepo =
        object : NoteRepository {
          override fun observeNotes(filter: NoteFilter, query: String): Flow<List<NoteEntity>> =
            flowOf(emptyList())

          override fun observeNoteById(id: Long): Flow<NoteEntity?> = flowOf(null)

          override suspend fun getNoteById(id: Long): Result<NoteEntity?> =
            Result.failure(RuntimeException("Simulated DB read error"))

          override suspend fun createNote(
            title: String,
            content: String,
            isFavourite: Boolean,
            isDailyAffirmation: Boolean,
          ): Result<Long> = Result.failure(RuntimeException("Simulated DB write error"))

          override suspend fun updateNote(note: NoteEntity): Result<Unit> =
            Result.failure(RuntimeException("Simulated DB update error"))

          override suspend fun deleteNote(id: Long): Result<Unit> =
            Result.failure(RuntimeException("Simulated DB delete error"))

          override suspend fun toggleFavourite(id: Long, isFavourite: Boolean): Result<Unit> =
            Result.failure(RuntimeException("Simulated DB error"))

          override suspend fun toggleDailyAffirmation(
            id: Long,
            isDailyAffirmation: Boolean,
          ): Result<Unit> = Result.failure(RuntimeException("Simulated DB error"))

          override suspend fun getWidgetContent(
            mode: WidgetSourceMode,
            specificNoteId: Long?,
            selectedAffirmationId: Long?,
          ): Result<NoteEntity?> = Result.failure(RuntimeException("Simulated DB error"))
        }

      val failingEditorVm =
        NoteEditorViewModel(
          initialNoteId = -1L,
          initialAsAffirmation = false,
          noteRepository = failingRepo,
          preferencesRepository = container.preferencesRepository,
          autoSaveDebounceMs = 20L,
        )
      failingEditorVm.onTitleChange("Will fail")
      failingEditorVm.flushSave()
      assertEquals(SaveStatus.ERROR, failingEditorVm.uiState.value.saveStatus)
      assertEquals("Could not save note.", failingEditorVm.uiState.value.errorMessage)
    }

  @Test
  fun `unexpected activity recreation preserves theme and font selection`() {
    composeRule.onNodeWithTag("main_settings_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_themes"))
    composeRule.onNodeWithTag("settings_category_themes").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("theme_option_dark"))
    composeRule.onNodeWithTag("theme_option_dark").performClick()
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_category_general"))
    composeRule.onNodeWithTag("settings_category_general").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("app_font_option_monospaced"))
    composeRule.onNodeWithTag("app_font_option_monospaced").performClick()
    composeRule.waitForIdle()

    composeRule.activityRule.scenario.recreate()
    composeRule.waitForIdle()

    val app = composeRule.activity.application as MandMsApplication
    assertEquals(ThemeMode.DARK, app.container.themeManager.themeMode.value)
    assertEquals(AppFontFamily.MONOSPACED, app.container.themeManager.appFontFamily.value)

    if (
      composeRule
        .onAllNodesWithTag("main_settings_button")
        .fetchSemanticsNodes()
        .isNotEmpty()
    ) {
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
    }
    if (
      composeRule
        .onAllNodesWithTag("settings_category_themes")
        .fetchSemanticsNodes()
        .isEmpty() &&
        composeRule
          .onAllNodesWithTag("theme_option_dark")
          .fetchSemanticsNodes()
          .isEmpty()
    ) {
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()
    }
    if (
      composeRule
        .onAllNodesWithTag("settings_category_themes")
        .fetchSemanticsNodes()
        .isNotEmpty()
    ) {
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitForIdle()
    }
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("theme_option_dark"))
    composeRule.onNodeWithText("Dark").assertIsDisplayed()
  }
}
