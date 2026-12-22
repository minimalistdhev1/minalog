package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NoteEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.WidgetTextAlignment
import com.example.data.repository.DefaultPreferencesRepository
import com.example.widget.AffirmationWidgetUpdater
import com.example.widget.config.WidgetConfigActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import android.os.Looper
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetCustomizationTest {

  @get:Rule val composeRule = createEmptyComposeRule()

  @Test
  fun `every font family weight size alignment and color preset renders without background`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sampleNote =
      NoteEntity(
        id = 10L,
        title = "Stillness",
        content = "Stay grounded and gentle.",
        isDailyAffirmation = true,
      )

    val host = FrameLayout(context)
    val seenLayouts = mutableSetOf<Int>()

    // Test every FontFamily x FontWeight combination
    for (family in WidgetFontFamily.entries) {
      for (weight in WidgetFontWeight.entries) {
        val layoutRes = AffirmationWidgetUpdater.layoutResFor(family, weight)
        seenLayouts.add(layoutRes)

        val config =
          WidgetInstanceConfig(
            sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
            colorPreset = WidgetColorPreset.BLUE,
            textSizeSp = 22f,
            fontWeight = weight,
            fontFamily = family,
            textAlignment = WidgetTextAlignment.CENTRE,
          )

        val remoteViews =
          AffirmationWidgetUpdater.buildRemoteViews(
            context = context,
            appWidgetId = 500,
            config = config,
            note = sampleNote,
          )
        val root = remoteViews.apply(context, host) as ViewGroup
        val rootBg = root.background
        assertTrue(
          "Layout $family/$weight must have transparent root",
          rootBg == null || (rootBg is ColorDrawable && rootBg.color == Color.TRANSPARENT),
        )

        val tv = root.findViewById<TextView>(R.id.widget_text)
        assertNotNull(tv.typeface)
        assertEquals(WidgetColorPreset.BLUE.argb, tv.currentTextColor)
        assertEquals(Gravity.CENTER, tv.gravity)
        if (weight == WidgetFontWeight.BOLD) {
          assertTrue(
            "Bold weight layout must differ from Regular and Medium for $family",
            layoutRes != AffirmationWidgetUpdater.layoutResFor(family, WidgetFontWeight.REGULAR) &&
              layoutRes != AffirmationWidgetUpdater.layoutResFor(family, WidgetFontWeight.MEDIUM),
          )
        }
      }
    }

    // All family x weight combinations map to distinct layouts (17 x 3 = 51)
    assertEquals(WidgetFontFamily.entries.size * WidgetFontWeight.entries.size, seenLayouts.size)

    // Test all color presets including custom color, all alignments, and different sizes
    val customHex = 0xFFE85D04.toInt()
    val colorCases =
      listOf(
        WidgetColorPreset.WHITE to Color.WHITE,
        WidgetColorPreset.BLACK to Color.BLACK,
        WidgetColorPreset.BLUE to WidgetColorPreset.BLUE.argb,
        WidgetColorPreset.CUSTOM to customHex,
      )

    for ((preset, expectedColor) in colorCases) {
      val cfg =
        WidgetInstanceConfig(
          colorPreset = preset,
          customColorArgb = customHex,
          textSizeSp = 14f,
          textAlignment = WidgetTextAlignment.RIGHT,
        )
      val rv = AffirmationWidgetUpdater.buildRemoteViews(context, 501, cfg, sampleNote)
      val tv = (rv.apply(context, host) as ViewGroup).findViewById<TextView>(R.id.widget_text)
      assertEquals(expectedColor, tv.currentTextColor)
      assertEquals(Gravity.END or Gravity.CENTER_VERTICAL, tv.gravity)
    }

    // Verify size scaling from 12sp to 30sp
    val smallTv =
      (AffirmationWidgetUpdater.buildRemoteViews(
            context,
            502,
            WidgetInstanceConfig(textSizeSp = 12f),
            sampleNote,
          )
          .apply(context, host) as ViewGroup)
        .findViewById<TextView>(R.id.widget_text)
    val largeTv =
      (AffirmationWidgetUpdater.buildRemoteViews(
            context,
            503,
            WidgetInstanceConfig(textSizeSp = 30f),
            sampleNote,
          )
          .apply(context, host) as ViewGroup)
        .findViewById<TextView>(R.id.widget_text)
    assertTrue(largeTv.textSize > smallTv.textSize)
  }

  @Test
  fun `widget customization persists independently of app theme and leaves notes unmodified`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val noteId =
        container.noteRepository
          .createNote(
            title = "Original Title",
            content = "Original Content Unchanged",
            isDailyAffirmation = true,
          )
          .getOrThrow()

      val cfg1 =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
          colorPreset = WidgetColorPreset.CUSTOM,
          customColorArgb = 0xFF10B981.toInt(),
          textSizeSp = 24f,
          fontWeight = WidgetFontWeight.MEDIUM,
          fontFamily = WidgetFontFamily.ELEGANT_SERIF,
          textAlignment = WidgetTextAlignment.CENTRE,
        )
      val cfg2 =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
          specificNoteId = noteId,
          colorPreset = WidgetColorPreset.BLACK,
          textSizeSp = 15f,
          fontWeight = WidgetFontWeight.BOLD,
          fontFamily = WidgetFontFamily.MONOSPACED,
          textAlignment = WidgetTextAlignment.RIGHT,
        )

      container.preferencesRepository.setWidgetConfig(301, cfg1)
      container.preferencesRepository.setWidgetConfig(302, cfg2)

      // Switch app theme multiple times
      container.themeManager.selectTheme(ThemeMode.BLACK).join()
      container.themeManager.selectTheme(ThemeMode.LIGHT).join()

      // Recreate repository (simulating device restart)
      val freshPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      assertEquals(cfg1, freshPrefs.getWidgetConfig(301))
      assertEquals(cfg2, freshPrefs.getWidgetConfig(302))

      // Original note content is completely untouched
      val noteAfter = container.noteRepository.getNoteById(noteId).getOrThrow()!!
      assertEquals("Original Title", noteAfter.title)
      assertEquals("Original Content Unchanged", noteAfter.content)
    }

  @Test
  fun `widget config activity customizes options and persists on save`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val intent =
      Intent(context, WidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 777)
      }

    ActivityScenario.launchActivityForResult<WidgetConfigActivity>(intent).use { scenario ->
      composeRule.waitUntil(timeoutMillis = 5000) {
        runCatching {
          composeRule.onNodeWithTag("widget_live_preview").assertIsDisplayed()
          true
        }.getOrDefault(false)
      }

      // Select Custom color preset -> picker appears
      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_color_custom"))
      composeRule.onNodeWithTag("widget_color_custom").performClick()
      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_custom_color_picker"))
      composeRule.onNodeWithTag("widget_custom_color_picker").assertIsDisplayed()
      composeRule.onNodeWithTag("custom_color_hue_slider").assertIsDisplayed()

      // Select Medium weight, Rounded font family, and Centre alignment
      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_weight_medium"))
      composeRule.onNodeWithTag("widget_weight_medium").performClick()

      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_font_rounded"))
      composeRule.onNodeWithTag("widget_font_rounded").performClick()

      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_align_centre"))
      composeRule.onNodeWithTag("widget_align_centre").performClick()

      // Save configuration
      composeRule.onNodeWithTag("widget_config_save_button").performClick()

      composeRule.waitUntil(timeoutMillis = 10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        var finishing = false
        if (scenario.state != Lifecycle.State.DESTROYED) {
          scenario.onActivity { finishing = it.isFinishing }
        } else {
          finishing = true
        }
        finishing
      }
      assertEquals(Activity.RESULT_OK, scenario.result.resultCode)

      runBlocking {
        val saved = AppContainer(context).preferencesRepository.getWidgetConfig(777)
        assertEquals(WidgetColorPreset.CUSTOM, saved.colorPreset)
        assertEquals(WidgetFontWeight.MEDIUM, saved.fontWeight)
        assertEquals(WidgetFontFamily.ROUNDED, saved.fontFamily)
        assertEquals(WidgetTextAlignment.CENTRE, saved.textAlignment)
      }
    }
  }
}
