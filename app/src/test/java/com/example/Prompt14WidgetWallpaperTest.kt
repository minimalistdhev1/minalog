package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.NoteEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.preferences.WidgetSourceMode
import com.example.data.repository.DefaultPreferencesRepository
import com.example.ui.viewmodel.SettingsViewModel
import com.example.widget.AffirmationWidgetUpdater
import com.example.widget.config.WidgetConfigActivity
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Prompt14WidgetWallpaperTest {

  @get:Rule val composeRule = createEmptyComposeRule()

  @Test
  fun `all five widget layout presets and four appearance modes render accurately and preserve no background default`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val note =
      NoteEntity(
        id = 11L,
        title = "Clarity",
        content = "Move at the pace of quiet awareness.",
        isDailyAffirmation = true,
      )
    val host = FrameLayout(context)

    // Verify 5 presets x 4 appearances = 20 combinations render cleanly
    for (preset in WidgetLayoutPreset.entries) {
      for (appearance in WidgetAppearanceMode.entries) {
        val cfg =
          WidgetInstanceConfig(
            layoutPreset = preset,
            appearanceMode = appearance,
            colorPreset =
              if (appearance == WidgetAppearanceMode.LIGHT) WidgetColorPreset.BLACK
              else WidgetColorPreset.WHITE,
          )
        val rv = AffirmationWidgetUpdater.buildRemoteViews(context, 401, cfg, note)
        val root = rv.apply(context, host) as ViewGroup
        val tv = root.findViewById<TextView>(R.id.widget_text)
        assertEquals(1, root.childCount)
        assertTrue(tv.text.isNotEmpty())

        when (appearance) {
          WidgetAppearanceMode.NO_BACKGROUND -> {
            val bg = root.background
            assertTrue(
              "No Background must have transparent/null background for $preset",
              bg == null || (bg is ColorDrawable && bg.color == Color.TRANSPARENT),
            )
            if (preset == WidgetLayoutPreset.DEFAULT) {
              assertEquals(0, root.paddingLeft)
              assertEquals(0, root.paddingTop)
              assertEquals(0, root.paddingRight)
              assertEquals(0, root.paddingBottom)
            }
          }
          WidgetAppearanceMode.LIGHT -> {
            assertNotNull(root.background)
            assertFalse(root.background is ColorDrawable && (root.background as ColorDrawable).color == Color.TRANSPARENT)
            assertTrue(root.paddingLeft > 0)
          }
          WidgetAppearanceMode.DARK -> {
            assertNotNull(root.background)
            assertFalse(root.background is ColorDrawable && (root.background as ColorDrawable).color == Color.TRANSPARENT)
            assertTrue(root.paddingLeft > 0)
          }
          WidgetAppearanceMode.AMOLED -> {
            assertNotNull(root.background)
            assertFalse(root.background is ColorDrawable && (root.background as ColorDrawable).color == Color.TRANSPARENT)
            assertTrue(root.paddingLeft > 0)
          }
        }
      }
    }

    // Verify distinct geometry proportions across the 5 layout presets
    val defaultGeo = AffirmationWidgetUpdater.computePresetGeometry(WidgetInstanceConfig(layoutPreset = WidgetLayoutPreset.DEFAULT), null)
    val smallSqGeo = AffirmationWidgetUpdater.computePresetGeometry(WidgetInstanceConfig(layoutPreset = WidgetLayoutPreset.SMALL_SQUARE), null)
    val medSqGeo = AffirmationWidgetUpdater.computePresetGeometry(WidgetInstanceConfig(layoutPreset = WidgetLayoutPreset.MEDIUM_SQUARE), null)
    val largeSqGeo = AffirmationWidgetUpdater.computePresetGeometry(WidgetInstanceConfig(layoutPreset = WidgetLayoutPreset.LARGE_SQUARE), null)
    val rectGeo = AffirmationWidgetUpdater.computePresetGeometry(WidgetInstanceConfig(layoutPreset = WidgetLayoutPreset.RECTANGULAR), null)

    assertEquals(smallSqGeo.targetWidthDp, smallSqGeo.targetHeightDp)
    assertEquals(medSqGeo.targetWidthDp, medSqGeo.targetHeightDp)
    assertEquals(largeSqGeo.targetWidthDp, largeSqGeo.targetHeightDp)
    assertTrue(smallSqGeo.targetWidthDp < medSqGeo.targetWidthDp)
    assertTrue(medSqGeo.targetWidthDp < largeSqGeo.targetWidthDp)
    assertTrue(rectGeo.targetWidthDp > rectGeo.targetHeightDp)
    assertEquals(0, defaultGeo.paddingHorizontalDp)
  }

  @Test
  fun `widget sizing stays readable at 12sp floor and never leaks protected notes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val longNote =
      NoteEntity(
        id = 12L,
        title = "Long Thought",
        content =
          "One slow deliberate step at a time builds deep lasting focus without overwhelming your day or rushing past small quiet victories.",
      )
    val tinyBounds =
      Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 90)
      }
    val fitted =
      AffirmationWidgetUpdater.fitTextToWidgetBounds(
        context = context,
        text = "${longNote.title}\n${longNote.content}",
        config = WidgetInstanceConfig(textSizeSp = 28f, layoutPreset = WidgetLayoutPreset.SMALL_SQUARE),
        widgetOptions = tinyBounds,
      )
    assertTrue("Minimum readable font floor is 12sp", fitted.textSizeSp >= 12f)

    // Defense-in-depth: even if a protected NoteEntity is passed to resolveDisplayText, plaintext is suppressed
    val protectedNote =
      NoteEntity(
        id = 99L,
        title = "",
        content = "",
        isProtected = true,
        encryptedTitle = "secret",
        encryptedContent = "secret",
      )
    val display =
      AffirmationWidgetUpdater.resolveDisplayText(
        context = context,
        config = WidgetInstanceConfig(sourceMode = WidgetSourceMode.SPECIFIC_NOTE, specificNoteId = 99L),
        note = protectedNote,
      )
    assertEquals("Protected note — open Minalog", display)
  }

  @Test
  fun `multiple widget instances persist layout presets and appearance modes independently`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val cfg1 =
        WidgetInstanceConfig(
          layoutPreset = WidgetLayoutPreset.SMALL_SQUARE,
          appearanceMode = WidgetAppearanceMode.AMOLED,
          colorPreset = WidgetColorPreset.WHITE,
          fontFamily = WidgetFontFamily.MONOSPACED,
        )
      val cfg2 =
        WidgetInstanceConfig(
          layoutPreset = WidgetLayoutPreset.RECTANGULAR,
          appearanceMode = WidgetAppearanceMode.LIGHT,
          colorPreset = WidgetColorPreset.BLACK,
          fontFamily = WidgetFontFamily.ELEGANT_SERIF,
          fontWeight = WidgetFontWeight.BOLD,
        )

      container.preferencesRepository.setWidgetConfig(1201, cfg1)
      container.preferencesRepository.setWidgetConfig(1202, cfg2)

      val restoredPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      assertEquals(cfg1, restoredPrefs.getWidgetConfig(1201))
      assertEquals(cfg2, restoredPrefs.getWidgetConfig(1202))
    }

  @Test
  fun `widget config activity enables place widget button saves layout and appearance and returns result ok`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val intent =
      Intent(context, WidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 888)
      }

    ActivityScenario.launchActivityForResult<WidgetConfigActivity>(intent).use { scenario ->
      composeRule.waitUntil(timeoutMillis = 5_000) {
        runCatching {
          composeRule.onNodeWithTag("widget_config_save_button").assertIsDisplayed()
          true
        }.getOrDefault(false)
      }

      composeRule.onNodeWithTag("widget_config_save_button").assertIsEnabled()

      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_layout_medium_square"))
      composeRule.onNodeWithTag("widget_layout_medium_square").performClick()

      composeRule
        .onNodeWithTag("widget_config_list")
        .performScrollToNode(hasTestTag("widget_appearance_dark"))
      composeRule.onNodeWithTag("widget_appearance_dark").performClick()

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
        val saved = AppContainer(context).preferencesRepository.getWidgetConfig(888)
        assertEquals(WidgetLayoutPreset.MEDIUM_SQUARE, saved.layoutPreset)
        assertEquals(WidgetAppearanceMode.DARK, saved.appearanceMode)
      }
    }
  }

  @Test
  fun `transparent theme supports add replace remove local wallpaper while preserving light dark and black themes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container

    // Create a local test PNG/JPEG file and save it via SettingsViewModel using a file:// Uri
    val tempSource1 = File(context.cacheDir, "wallpaper_src_1.png")
    val bmp1 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
    FileOutputStream(tempSource1).use { bmp1.compress(Bitmap.CompressFormat.PNG, 100, it) }

    val tempSource2 = File(context.cacheDir, "wallpaper_src_2.png")
    val bmp2 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
    FileOutputStream(tempSource2).use { bmp2.compress(Bitmap.CompressFormat.PNG, 100, it) }

    val vm = SettingsViewModel(container.themeManager, container.preferencesRepository)
    vm.setThemeMode(ThemeMode.TRANSPARENT)
    vm.saveWallpaperFromUri(context, Uri.fromFile(tempSource1))

    runBlocking {
      val deadline = System.currentTimeMillis() + 5_000L
      while (container.themeManager.transparentWallpaper.value.filePath == null &&
        System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(25L)
      }
    }
    val addedConfig = container.themeManager.transparentWallpaper.value
    assertNotNull(addedConfig.filePath)
    assertTrue(File(addedConfig.filePath!!).exists())

    // Launch MainActivity and verify Settings shows Replace + Remove buttons when wallpaper is set
    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("transparent_theme_wallpaper_image").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("transparent_theme_wallpaper_image").assertIsDisplayed()

      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_themes"))
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("transparent_wallpaper_panel"))
      composeRule.onNodeWithTag("replace_wallpaper_button").assertIsDisplayed()
      composeRule.onNodeWithTag("remove_wallpaper_button").assertIsDisplayed()

      // Replace wallpaper updates version cleanly
      val oldVersion = container.themeManager.transparentWallpaper.value.version
      vm.saveWallpaperFromUri(context, Uri.fromFile(tempSource2))
      runBlocking {
        val replaceDeadline = System.currentTimeMillis() + 5_000L
        while (container.themeManager.transparentWallpaper.value.version == oldVersion &&
          System.currentTimeMillis() < replaceDeadline) {
          shadowOf(Looper.getMainLooper()).idle()
          kotlinx.coroutines.delay(25L)
        }
      }
      assertNotEquals(oldVersion, container.themeManager.transparentWallpaper.value.version)

      // Remove wallpaper deletes file & reveals "Add your own wallpaper"
      composeRule.onNodeWithTag("remove_wallpaper_button").performClick()
      composeRule.waitUntil(timeoutMillis = 3_000) {
        composeRule.onAllNodesWithTag("add_wallpaper_button").fetchSemanticsNodes().isNotEmpty()
      }
      assertNull(container.themeManager.transparentWallpaper.value.filePath)

      // Light, Dark, and Black themes remain completely intact
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("theme_option_light"))
      composeRule.onNodeWithTag("theme_option_light").performClick()
      composeRule.onNodeWithTag("theme_option_dark").performClick()
      composeRule.onNodeWithTag("theme_option_black").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        container.themeManager.themeMode.value == ThemeMode.BLACK
      }
      assertEquals(ThemeMode.BLACK, container.themeManager.themeMode.value)
    }

    tempSource1.delete()
    tempSource2.delete()
  }

  @Test
  fun `clicking add your own wallpaper in settings launches PickVisualMedia without 16 bit requestCode crash`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context.applicationContext as MandMsApplication).container
    runBlocking { container.themeManager.updateTransparentWallpaper(null).join() }

    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_themes"))
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitForIdle()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("theme_option_transparent"))
      composeRule.onNodeWithTag("theme_option_transparent").performClick()
      composeRule.waitForIdle()

      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("add_wallpaper_button"))
      composeRule.onNodeWithTag("add_wallpaper_button").performClick()
      composeRule.waitForIdle()

      scenario.onActivity { activity ->
        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(
          "PickVisualMedia activity result launcher must start cleanly from FragmentActivity",
          started,
        )
      }
    }
  }

  @Test
  fun `room migration 1 to 2 preserves existing v1 notes and affirmations without data loss`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "v1_upgrade_test_${System.nanoTime()}.db")

      // 1. Create authentic Version 1 SQLite database using Android SQLiteDatabase directly
      val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
      v1Db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS notes (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          title TEXT NOT NULL,
          content TEXT NOT NULL,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL,
          isFavourite INTEGER NOT NULL,
          isDailyAffirmation INTEGER NOT NULL
        )
        """
          .trimIndent()
      )
      v1Db.execSQL(
        "INSERT INTO notes (id, title, content, createdAt, updatedAt, isFavourite, isDailyAffirmation) " +
          "VALUES (1, 'Legacy Note', 'Must survive migration.', 1000, 2000, 1, 0)"
      )
      v1Db.execSQL(
        "INSERT INTO notes (id, title, content, createdAt, updatedAt, isFavourite, isDailyAffirmation) " +
          "VALUES (2, 'Legacy Affirmation', 'I carry peace with me.', 1500, 2500, 1, 1)"
      )
      v1Db.version = 1
      v1Db.close()

      // 2. Open with Room latest + MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4
      val migratedDb =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
          .addMigrations(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
          )
          .allowMainThreadQueries()
          .build()
      try {
        val note1 = migratedDb.noteDao().getNoteById(1L)
        val note2 = migratedDb.noteDao().getNoteById(2L)
        assertNotNull(note1)
        assertEquals("Legacy Note", note1?.title)
        assertEquals("Must survive migration.", note1?.content)
        assertFalse(note1!!.isProtected)

        assertNotNull(note2)
        assertEquals("Legacy Affirmation", note2?.title)
        assertTrue(note2!!.isDailyAffirmation)
        assertFalse(note2.isProtected)

        // New v2 tables are operational immediately after migration
        val newJournalId =
          migratedDb
            .journalDao()
            .insertJournal(
              com.example.data.local.JournalEntity(
                title = "Post-Migration Journal",
                createdAt = 3000L,
                updatedAt = 3000L,
              )
            )
        assertTrue(newJournalId > 0L)
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }
}
