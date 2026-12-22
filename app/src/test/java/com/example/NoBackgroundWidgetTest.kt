package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetSourceMode
import com.example.data.repository.DefaultPreferencesRepository
import com.example.widget.AffirmationWidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoBackgroundWidgetTest {

  @get:Rule val composeRule = createEmptyComposeRule()

  @Test
  fun `remote views widget has zero background zero shadow zero borders and wraps multiline text`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val affirmationId =
        container.noteRepository
          .createNote(
            title = "Quiet Morning",
            content = "Breathe deeply and carry stillness into every room you enter today.",
            isDailyAffirmation = true,
          )
          .getOrThrow()
      container.preferencesRepository.setSelectedAffirmationId(affirmationId)

      val note = container.noteRepository.getNoteById(affirmationId).getOrThrow()!!
      val remoteViews =
        AffirmationWidgetUpdater.buildRemoteViews(
          context = context,
          appWidgetId = 101,
          config =
            WidgetInstanceConfig(
              sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
              colorPreset = WidgetColorPreset.WHITE,
            ),
          note = note,
        )

      val host = FrameLayout(context)
      val inflated = remoteViews.apply(context, host) as ViewGroup

      // Only the single TextView exists inside the root container
      assertEquals(1, inflated.childCount)
      val rootBg = inflated.background
      assertTrue(
        "Widget root must be transparent",
        rootBg == null || (rootBg is ColorDrawable && rootBg.color == Color.TRANSPARENT),
      )

      val textView = inflated.findViewById<TextView>(R.id.widget_text)
      val textBg = textView.background
      assertTrue(
        "Widget text must have no background",
        textBg == null || (textBg is ColorDrawable && textBg.color == Color.TRANSPARENT),
      )
      assertEquals(0f, textView.shadowRadius, 0.001f)
      assertNull("Widget text must not clip with ellipsize", textView.ellipsize)
      assertTrue("Widget text must allow multiline wrapping", textView.maxLines > 1)
      assertEquals(
        "Breathe deeply and carry stillness into every room you enter today.",
        textView.text.toString(),
      )
      assertEquals(Color.WHITE, textView.currentTextColor)
    }

  @Test
  fun `multiple widget instances support independent configs and safe deleted-note fallback`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val affId =
        container.noteRepository
          .createNote(
            title = "Anchor",
            content = "Steady and calm.",
            isDailyAffirmation = true,
          )
          .getOrThrow()
      val noteId =
        container.noteRepository
          .createNote(
            title = "Groceries",
            content = "Matcha, figs, sourdough",
            isDailyAffirmation = false,
          )
          .getOrThrow()

      container.preferencesRepository.setSelectedAffirmationId(affId)

      val widget1Config =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
          colorPreset = WidgetColorPreset.WHITE,
        )
      val widget2Config =
        WidgetInstanceConfig(
          sourceMode = WidgetSourceMode.SPECIFIC_NOTE,
          specificNoteId = noteId,
          colorPreset = WidgetColorPreset.BLACK,
        )

      container.preferencesRepository.setWidgetConfig(201, widget1Config)
      container.preferencesRepository.setWidgetConfig(202, widget2Config)

      // Simulate restart via fresh DataStore repository
      val freshPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
      val restored1 = freshPrefs.getWidgetConfig(201)
      val restored2 = freshPrefs.getWidgetConfig(202)
      assertEquals(widget1Config, restored1)
      assertEquals(widget2Config, restored2)

      val resolved1 =
        container.noteRepository
          .getWidgetContent(
            restored1.sourceMode,
            restored1.specificNoteId,
            freshPrefs.selectedAffirmationId.first(),
          )
          .getOrThrow()
      val resolved2 =
        container.noteRepository
          .getWidgetContent(
            restored2.sourceMode,
            restored2.specificNoteId,
            freshPrefs.selectedAffirmationId.first(),
          )
          .getOrThrow()

      assertEquals("Steady and calm.", resolved1?.content)
      assertEquals("Groceries", resolved2?.title)

      // Edit the pinned note -> widget content updates
      container.noteRepository
        .updateNote(resolved2!!.copy(content = "Matcha, figs, sourdough, honey"))
        .getOrThrow()
      val updated2 =
        container.noteRepository
          .getWidgetContent(restored2.sourceMode, restored2.specificNoteId, null)
          .getOrThrow()
      assertEquals("Matcha, figs, sourdough, honey", updated2?.content)

      // Delete pinned note -> handled safely with fallback text and no crash
      container.noteRepository.deleteNote(noteId).getOrThrow()
      val deletedResolved =
        container.noteRepository
          .getWidgetContent(restored2.sourceMode, restored2.specificNoteId, null)
          .getOrThrow()
      assertNull(deletedResolved)

      val fallbackViews =
        AffirmationWidgetUpdater.buildRemoteViews(context, 202, restored2, deletedResolved)
      val host = FrameLayout(context)
      val inflated = fallbackViews.apply(context, host) as ViewGroup
      val textView = inflated.findViewById<TextView>(R.id.widget_text)
      assertEquals("Note removed — tap to open Minalog", textView.text.toString())
      assertEquals(Color.BLACK, textView.currentTextColor)
    }

  @Test
  fun `tapping widget intent opens relevant note directly in editor`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    val targetId = runBlocking {
      container.noteRepository
        .createNote(title = "Widget Direct Note", content = "Opened from home screen.")
        .getOrThrow()
    }

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        putExtra(AffirmationWidgetUpdater.EXTRA_OPEN_NOTE_ID, targetId)
      }

    ActivityScenario.launch<MainActivity>(launchIntent).use {
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("editor_title_input").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule
        .onNodeWithTag("editor_title_input")
        .assertIsDisplayed()
        .assertTextContains("Widget Direct Note")
    }
  }
}
