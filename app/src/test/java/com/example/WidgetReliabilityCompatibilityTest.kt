package com.example

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NoteEntity
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.WidgetTextAlignment
import com.example.data.repository.DefaultPreferencesRepository
import com.example.ui.viewmodel.NoteEditorViewModel
import com.example.ui.viewmodel.NotesViewModel
import com.example.widget.AffirmationWidgetProvider
import com.example.widget.AffirmationWidgetUpdater
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAppWidgetManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetReliabilityCompatibilityTest {

  private fun assertNoBackgroundAndNoPadding(remoteViews: android.widget.RemoteViews, context: Context): TextView {
    val host = FrameLayout(context)
    val root = remoteViews.apply(context, host) as ViewGroup
    val rootBg = root.background
    assertTrue(
      "Root must stay transparent",
      rootBg == null || (rootBg is ColorDrawable && rootBg.color == Color.TRANSPARENT),
    )
    assertEquals(0, root.paddingLeft)
    assertEquals(0, root.paddingTop)
    assertEquals(0, root.paddingRight)
    assertEquals(0, root.paddingBottom)

    val tv = root.findViewById<TextView>(R.id.widget_text)
    val tvBg = tv.background
    assertTrue(
      "TextView must stay transparent",
      tvBg == null || (tvBg is ColorDrawable && tvBg.color == Color.TRANSPARENT),
    )
    assertEquals(0, tv.paddingLeft)
    assertEquals(0, tv.paddingTop)
    assertEquals(0, tv.paddingRight)
    assertEquals(0, tv.paddingBottom)
    assertEquals(0f, tv.shadowRadius, 0.001f)
    return tv
  }

  @Test
  fun `editing and deleting displayed note refreshes widget and preserves preferences`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val noteId =
        container.noteRepository
          .createNote(title = "Evening Note", content = "First draft")
          .getOrThrow()

      val savedConfig =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
          specificNoteId = noteId,
          colorPreset = WidgetColorPreset.BLUE,
          textSizeSp = 21f,
          fontWeight = WidgetFontWeight.MEDIUM,
          fontFamily = WidgetFontFamily.ELEGANT_SERIF,
          textAlignment = WidgetTextAlignment.CENTRE,
        )
      container.preferencesRepository.setWidgetConfig(810, savedConfig)

      val refreshCount = AtomicInteger(0)
      AffirmationWidgetUpdater.lastUpdateThread = null
      val editorVm =
        NoteEditorViewModel(
          initialNoteId = noteId,
          initialAsAffirmation = false,
          noteRepository = container.noteRepository,
          preferencesRepository = container.preferencesRepository,
          onWidgetDataChanged = {
            AffirmationWidgetUpdater.updateAllWidgets(context)
            refreshCount.incrementAndGet()
          },
          autoSaveDebounceMs = 50L,
        )

      // Pump Robolectric main looper until NoteEditorViewModel finishes loading initialNoteId
      val loadDeadline = System.currentTimeMillis() + 5_000L
      while (!editorVm.uiState.value.isLoaded && System.currentTimeMillis() < loadDeadline) {
        shadowOf(Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(25L)
      }
      assertTrue("Editor must load before editing", editorVm.uiState.value.isLoaded)
      editorVm.onContentChange("Updated evening reflection")
      shadowOf(Looper.getMainLooper()).idle()
      editorVm.flushSave()

      assertTrue("Editing note must trigger widget refresh", refreshCount.get() >= 1)
      val updateThread = AffirmationWidgetUpdater.lastUpdateThread
      assertTrue(
        "Widget update must execute off the main thread",
        updateThread != null && updateThread !== Looper.getMainLooper().thread,
      )

      val afterEditNote =
        container.noteRepository
          .getWidgetContent(WidgetSourceMode.SPECIFIC_NOTE, noteId, null)
          .getOrThrow()
      val afterEditViews = AffirmationWidgetUpdater.buildRemoteViews(context, 810, savedConfig, afterEditNote)
      val editedTv = assertNoBackgroundAndNoPadding(afterEditViews, context)
      assertTrue(editedTv.text.toString().contains("Updated evening reflection"))
      assertEquals(WidgetColorPreset.BLUE.argb, editedTv.currentTextColor)

      // Delete via NotesViewModel and ensure widget refreshes with safe fallback
      val notesVm =
        NotesViewModel(
          noteRepository = container.noteRepository,
          preferencesRepository = container.preferencesRepository,
          onWidgetDataChanged = {
            AffirmationWidgetUpdater.updateAllWidgets(context)
            refreshCount.incrementAndGet()
          },
          pendingDeletionManager = com.example.data.repository.PendingDeletionManager(undoDurationMs = 50L),
        )
      val beforeDeleteCount = refreshCount.get()
      notesVm.deleteNote(noteId)
      val deleteDeadline = System.currentTimeMillis() + 5_000L
      while (refreshCount.get() <= beforeDeleteCount && System.currentTimeMillis() < deleteDeadline) {
        shadowOf(Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(25L)
      }
      assertTrue("Deleting note must trigger widget refresh", refreshCount.get() > beforeDeleteCount)

      val afterDeleteNote =
        container.noteRepository
          .getWidgetContent(WidgetSourceMode.SPECIFIC_NOTE, noteId, null)
          .getOrThrow()
      val fallbackViews = AffirmationWidgetUpdater.buildRemoteViews(context, 810, savedConfig, afterDeleteNote)
      val fallbackTv = assertNoBackgroundAndNoPadding(fallbackViews, context)
      assertEquals("Note removed — tap to open Minalog", fallbackTv.text.toString())

      // Font and color preferences remain intact after note deletion
      assertEquals(savedConfig, container.preferencesRepository.getWidgetConfig(810))
    }

  @Test
  fun `widget survives reboot and restored id remapping without overwriting other widgets`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val affId =
        container.noteRepository
          .createNote(title = "Morning", content = "Breathe in calm.", isDailyAffirmation = true)
          .getOrThrow()
      val noteId =
        container.noteRepository
          .createNote(title = "Reading", content = "Meditations by Marcus Aurelius")
          .getOrThrow()
      container.preferencesRepository.setSelectedAffirmationId(affId)

      val widget1 =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
          colorPreset = WidgetColorPreset.WHITE,
          textSizeSp = 18f,
          fontFamily = WidgetFontFamily.SERIF,
        )
      val widget2 =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
          specificNoteId = noteId,
          colorPreset = WidgetColorPreset.CUSTOM,
          customColorArgb = 0xFF38BDF8.toInt(),
          textSizeSp = 24f,
          fontWeight = WidgetFontWeight.BOLD,
          fontFamily = WidgetFontFamily.MONOSPACED,
          textAlignment = WidgetTextAlignment.RIGHT,
        )

      container.preferencesRepository.setWidgetConfig(901, widget1)
      container.preferencesRepository.setWidgetConfig(902, widget2)

      // Simulate reboot / fresh process preferences + provider broadcast
      val rebootPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      assertEquals(widget1, rebootPrefs.getWidgetConfig(901))
      assertEquals(widget2, rebootPrefs.getWidgetConfig(902))

      val appWidgetManager = AppWidgetManager.getInstance(context)
      val shadowManager: ShadowAppWidgetManager = shadowOf(appWidgetManager)
      val providerComponent = ComponentName(context, AffirmationWidgetProvider::class.java)
      shadowManager.createWidget(AffirmationWidgetProvider::class.java, R.layout.widget_affirmation)

      val provider = AffirmationWidgetProvider()
      provider.onReceive(
        context,
        Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
          component = providerComponent
          putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(901, 902))
        },
      )
      provider.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

      // Simulate launcher/backup restore remapping widget 902 -> 992
      provider.onRestored(context, intArrayOf(902), intArrayOf(992))
      kotlinx.coroutines.delay(350L)

      assertEquals(widget1, rebootPrefs.getWidgetConfig(901))
      assertEquals(widget2, rebootPrefs.getWidgetConfig(992))
    }

  @Test
  fun `resizing widget for standard and compact launchers prevents text overflow without breaking layout`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val longNote =
      NoteEntity(
        id = 44L,
        title = "Quiet Evening Reflection",
        content =
          "Slow down. Let unfinished thoughts wait until tomorrow morning. Everything essential fits in this quiet breath.",
      )
    val config =
      WidgetInstanceConfig(
        sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
        specificNoteId = 44L,
        colorPreset = WidgetColorPreset.WHITE,
        textSizeSp = 28f,
        fontWeight = WidgetFontWeight.REGULAR,
        fontFamily = WidgetFontFamily.SERIF,
      )

    // Compact slot (e.g. small 2x1 or Niagara Launcher compact widget row: 140dp x 52dp)
    val compactOptions =
      Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 52)
      }
    val compactViews =
      AffirmationWidgetUpdater.buildRemoteViews(context, 601, config, longNote, compactOptions)
    val compactTv = assertNoBackgroundAndNoPadding(compactViews, context)
    assertTrue(
      "Oversized text in compact widget must downscale to prevent overflow",
      compactTv.textSize < 28f * context.resources.displayMetrics.scaledDensity,
    )
    assertFalse("Compact widget must not silently keep huge font", compactTv.text.isEmpty())

    // Spacious widget (e.g. 4x3 standard launcher grid: 340dp x 240dp) restores full 28sp
    val largeOptions =
      Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 240)
      }
    val largeViews =
      AffirmationWidgetUpdater.buildRemoteViews(context, 601, config, longNote, largeOptions)
    val largeTv = assertNoBackgroundAndNoPadding(largeViews, context)
    assertTrue(largeTv.textSize > compactTv.textSize)
    assertTrue(largeTv.text.toString().contains("Quiet Evening Reflection"))

    // Also test onAppWidgetOptionsChanged callback directly
    val provider = AffirmationWidgetProvider()
    provider.onAppWidgetOptionsChanged(
      context,
      AppWidgetManager.getInstance(context),
      601,
      compactOptions,
    )
  }

  @Test
  @Config(sdk = [36], qualifiers = "mdpi")
  fun `widget renders cleanly at mdpi density without background or shadows`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val note = NoteEntity(id = 1L, title = "", content = "Grounded at mdpi.", isDailyAffirmation = true)
    val views =
      AffirmationWidgetUpdater.buildRemoteViews(
        context,
        701,
        WidgetInstanceConfig(
          colorPreset = WidgetColorPreset.BLACK,
          textSizeSp = 18f,
          fontWeight = WidgetFontWeight.BOLD,
          fontFamily = WidgetFontFamily.SANS_SERIF,
          textAlignment = WidgetTextAlignment.LEFT,
        ),
        note,
      )
    val tv = assertNoBackgroundAndNoPadding(views, context)
    assertEquals(Color.BLACK, tv.currentTextColor)
    assertEquals("Grounded at mdpi.", tv.text.toString())
  }

  @Test
  @Config(sdk = [36], qualifiers = "xxxhdpi")
  fun `widget renders cleanly at xxxhdpi density without launcher scrim or shadows`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val note = NoteEntity(id = 2L, title = "", content = "Clear at xxxhdpi.", isDailyAffirmation = true)
    val views =
      AffirmationWidgetUpdater.buildRemoteViews(
        context,
        702,
        WidgetInstanceConfig(
          colorPreset = WidgetColorPreset.CUSTOM,
          customColorArgb = 0xFFFDE68A.toInt(),
          textSizeSp = 22f,
          fontWeight = WidgetFontWeight.MEDIUM,
          fontFamily = WidgetFontFamily.ROUNDED,
          textAlignment = WidgetTextAlignment.CENTRE,
        ),
        note,
      )
    val tv = assertNoBackgroundAndNoPadding(views, context)
    assertEquals(0xFFFDE68A.toInt(), tv.currentTextColor)
    assertEquals("Clear at xxxhdpi.", tv.text.toString())
  }
}
