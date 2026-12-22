package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NoteEntity
import com.example.data.preferences.FontCategory
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.WidgetTextAlignment
import com.example.data.repository.DefaultPreferencesRepository
import com.example.ui.theme.composeFontFamilyFor
import com.example.widget.AffirmationWidgetProvider
import com.example.widget.AffirmationWidgetUpdater
import com.example.widget.config.WidgetConfigActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetFontCustomizationTest {

  @get:Rule val composeRule = createEmptyComposeRule()

  @Test
  fun `all 17 offline widget fonts cover every style category and preserve existing appearances`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val note =
      NoteEntity(
        id = 71L,
        title = "Spark",
        content = "Create joyfully with steady patience.",
        isDailyAffirmation = true,
      )
    val host = FrameLayout(context)

    assertEquals(17, WidgetFontFamily.entries.size)
    assertTrue(WidgetFontFamily.entries.any { it.category == FontCategory.CLEAN })
    assertTrue(WidgetFontFamily.entries.any { it.category == FontCategory.HANDWRITTEN })
    assertTrue(WidgetFontFamily.entries.any { it.category == FontCategory.PLAYFUL })
    assertTrue(WidgetFontFamily.entries.any { it.category == FontCategory.DECORATIVE })

    val seenLayouts = mutableSetOf<Int>()
    for (family in WidgetFontFamily.entries) {
      assertNotNull("Local @font resource must load for $family", ResourcesCompat.getFont(context, AffirmationWidgetUpdater.fontResFor(family)))
      assertNotNull("Compose FontFamily must resolve for $family", composeFontFamilyFor(family))

      for (weight in WidgetFontWeight.entries) {
        seenLayouts += AffirmationWidgetUpdater.layoutResFor(family, weight)
      }

      for (appearance in WidgetAppearanceMode.entries) {
        val cfg =
          WidgetInstanceConfig(
            sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
            appearanceMode = appearance,
            colorPreset =
              if (appearance == WidgetAppearanceMode.LIGHT) WidgetColorPreset.BLACK
              else WidgetColorPreset.WHITE,
            fontFamily = family,
            fontWeight = WidgetFontWeight.REGULAR,
            textAlignment = WidgetTextAlignment.CENTRE,
            layoutPreset = WidgetLayoutPreset.DEFAULT,
          )
        val rv = AffirmationWidgetUpdater.buildRemoteViews(context, 950, cfg, note)
        val root = rv.apply(context, host) as ViewGroup
        val tv = root.findViewById<TextView>(R.id.widget_text)
        assertNotNull(tv.typeface)
        assertEquals(Gravity.CENTER, tv.gravity)
        assertEquals(cfg.effectiveTextColorArgb, tv.currentTextColor)
        assertTrue(tv.text.toString().contains("Create joyfully"))

        if (appearance == WidgetAppearanceMode.NO_BACKGROUND) {
          val bg = root.background
          assertTrue(bg == null || (bg is ColorDrawable && bg.color == Color.TRANSPARENT))
          assertEquals(0, root.paddingLeft)
          assertEquals(0, tv.paddingLeft)
        } else {
          assertNotNull(root.background)
          assertTrue(root.paddingLeft > 0)
        }
      }
    }

    assertEquals(51, seenLayouts.size)
  }

  @Test
  fun `expressive handwritten playful and decorative fonts fit compact and rectangular bounds cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val note =
      NoteEntity(
        id = 72L,
        title = "Big Energy",
        content =
          "Slow down and breathe gently. Let unfinished worries wait until tomorrow morning so everything essential fits cleanly in this quiet breath today.",
      )
    val expressiveFonts =
      listOf(
        WidgetFontFamily.CAVEAT,
        WidgetFontFamily.PATRICK_HAND,
        WidgetFontFamily.INDIE_FLOWER,
        WidgetFontFamily.FREDOKA,
        WidgetFontFamily.CHEWY,
        WidgetFontFamily.BANGERS,
        WidgetFontFamily.GLORIA_HALLELUJAH,
        WidgetFontFamily.PACIFICO,
        WidgetFontFamily.CINZEL_DECORATIVE,
        WidgetFontFamily.SPECIAL_ELITE,
      )
    val compactOptions =
      Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 52)
      }
    val host = FrameLayout(context)

    for (family in expressiveFonts) {
      val compactCfg =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
          specificNoteId = 72L,
          textSizeSp = 28f,
          fontFamily = family,
          layoutPreset = WidgetLayoutPreset.DEFAULT,
          appearanceMode = WidgetAppearanceMode.NO_BACKGROUND,
        )
      val text = AffirmationWidgetUpdater.resolveDisplayText(context, compactCfg, note)
      val fitted = AffirmationWidgetUpdater.fitTextToWidgetBounds(context, text, compactCfg, compactOptions)
      assertTrue("Fitted font for $family must respect 12sp floor", fitted.textSizeSp >= 12f)
      assertTrue(
        "Fitted font for $family must scale down for compact slot (was ${fitted.textSizeSp}, maxLines=${fitted.maxLines})",
        fitted.textSizeSp < 28f,
      )

      val rv = AffirmationWidgetUpdater.buildRemoteViews(context, 951, compactCfg, note, compactOptions)
      val tv = (rv.apply(context, host) as ViewGroup).findViewById<TextView>(R.id.widget_text)
      assertFalse(tv.text.isEmpty())
      assertEquals(0f, tv.shadowRadius, 0.001f)
    }
  }

  @Test
  fun `widget config activity filters categories previews expressive font and updates existing widget in place`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    val widgetId = 1404

    runBlocking {
      container.preferencesRepository.setWidgetConfig(
        widgetId,
        WidgetInstanceConfig(
          layoutPreset = WidgetLayoutPreset.MEDIUM_SQUARE,
          appearanceMode = WidgetAppearanceMode.DARK,
          colorPreset = WidgetColorPreset.WHITE,
          fontFamily = WidgetFontFamily.SERIF,
          textAlignment = WidgetTextAlignment.CENTRE,
        ),
      )
    }

    val intent =
      Intent(context, WidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
      }

    ActivityScenario.launchActivityForResult<WidgetConfigActivity>(intent).use { scenario ->
      composeRule.waitUntil(timeoutMillis = 5_000) {
        runCatching {
          composeRule.onNodeWithTag("widget_live_preview").assertIsDisplayed()
          true
        }.getOrDefault(false)
      }

      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_font_category_playful"))
      composeRule.onNodeWithTag("widget_font_category_playful").assertIsDisplayed().performClick()
      composeRule.waitForIdle()

      // Non-playful font filtered out; playful Bangers visible with preview text
      assertTrue(
        composeRule.onAllNodesWithTag("widget_font_caveat").fetchSemanticsNodes().isEmpty()
      )
      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_font_bangers"))
      composeRule.onNodeWithTag("widget_font_bangers").assertIsDisplayed().performClick()
      composeRule.waitForIdle()

      assertTrue(composeRule.onAllNodesWithText("Bangers").fetchSemanticsNodes().isNotEmpty())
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
        val updated = AppContainer(context).preferencesRepository.getWidgetConfig(widgetId)
        assertEquals(WidgetFontFamily.BANGERS, updated.fontFamily)
        // Other widget design attributes remain intact after in-place font update
        assertEquals(WidgetLayoutPreset.MEDIUM_SQUARE, updated.layoutPreset)
        assertEquals(WidgetAppearanceMode.DARK, updated.appearanceMode)
        assertEquals(WidgetTextAlignment.CENTRE, updated.textAlignment)
      }
    }
  }

  @Test
  fun `multiple widgets keep independent expressive fonts across updates package replace and restarts`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val cfg1 =
        WidgetInstanceConfig(
          appearanceMode = WidgetAppearanceMode.LIGHT,
          colorPreset = WidgetColorPreset.BLACK,
          fontFamily = WidgetFontFamily.CAVEAT,
        )
      val cfg2 =
        WidgetInstanceConfig(
          appearanceMode = WidgetAppearanceMode.AMOLED,
          colorPreset = WidgetColorPreset.WHITE,
          fontFamily = WidgetFontFamily.PACIFICO,
        )
      val cfg3 =
        WidgetInstanceConfig(
          appearanceMode = WidgetAppearanceMode.NO_BACKGROUND,
          colorPreset = WidgetColorPreset.WHITE,
          fontFamily = WidgetFontFamily.CHEWY,
        )

      container.preferencesRepository.setWidgetConfig(1501, cfg1)
      container.preferencesRepository.setWidgetConfig(1502, cfg2)
      container.preferencesRepository.setWidgetConfig(1503, cfg3)

      val provider = AffirmationWidgetProvider()
      provider.onReceive(
        context,
        Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
          component = ComponentName(context, AffirmationWidgetProvider::class.java)
          putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(1501, 1502, 1503))
        },
      )
      provider.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
      delay(250L)

      val restored = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      assertEquals(WidgetFontFamily.CAVEAT, restored.getWidgetConfig(1501).fontFamily)
      assertEquals(WidgetFontFamily.PACIFICO, restored.getWidgetConfig(1502).fontFamily)
      assertEquals(WidgetFontFamily.CHEWY, restored.getWidgetConfig(1503).fontFamily)
    }

  @Test
  fun `settings screen filters and previews widget default fonts and persists selection`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_general"))
      composeRule.onNodeWithTag("settings_category_general").performClick()
      composeRule.waitForIdle()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("default_widget_font_preview_card"))
      composeRule.onNodeWithTag("default_widget_font_preview_card").assertIsDisplayed()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("default_widget_font_category_decorative"))
      composeRule.onNodeWithTag("default_widget_font_category_decorative").performClick()
      composeRule.waitForIdle()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("default_widget_font_pacifico"))
      composeRule.onNodeWithTag("default_widget_font_pacifico").assertIsDisplayed().performClick()
      composeRule.waitForIdle()

      runBlocking {
        val freshPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val deadline = System.currentTimeMillis() + 5_000L
        while (freshPrefs.widgetDefaults.first().fontFamily != WidgetFontFamily.PACIFICO &&
          System.currentTimeMillis() < deadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(25L)
        }
        assertEquals(WidgetFontFamily.PACIFICO, freshPrefs.widgetDefaults.first().fontFamily)
      }
    }
  }
}
