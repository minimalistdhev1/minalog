package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.ui.theme.MandMsTheme
import com.example.ui.theme.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FourThemeSystemTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `all six theme modes are defined`() {
    assertEquals(
      listOf(
        ThemeMode.LIGHT,
        ThemeMode.DARK,
        ThemeMode.BLACK,
        ThemeMode.TRANSPARENT,
        ThemeMode.FOLLOW_SYSTEM,
        ThemeMode.PAPER_WHITE,
      ),
      ThemeMode.entries,
    )
  }

  @Test
  fun `theme manager persists selected theme across restarts without affecting notes`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)

      val noteId =
        container.noteRepository
          .createNote(title = "Theme Safety Note", content = "Must remain untouched.")
          .getOrThrow()

      for (mode in ThemeMode.entries) {
        container.themeManager.selectTheme(mode).join()
        assertEquals(mode, container.themeManager.themeMode.value)

        val freshPrefsRepo = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val restoredManager = ThemeManager(freshPrefsRepo, Dispatchers.IO)
        assertEquals(mode, restoredManager.themeMode.value)
      }

      val preserved = container.noteRepository.getNoteById(noteId).getOrThrow()
      assertEquals("Theme Safety Note", preserved?.title)
      assertEquals("Must remain untouched.", preserved?.content)
      assertTrue(container.noteRepository.observeNotes(NoteFilter.ALL, "").first().isNotEmpty())
    }

  @Test
  fun `all four themes provide expected background surface and contrast tokens`() {
    var activeMode by mutableStateOf(ThemeMode.LIGHT)
    var capturedBg = Color.Unspecified
    var capturedSurface = Color.Unspecified
    var capturedSurfaceLow = Color.Unspecified
    var capturedOnBg = Color.Unspecified

    composeRule.setContent {
      MandMsTheme(themeMode = activeMode) {
        capturedBg = MaterialTheme.colorScheme.background
        capturedSurface = MaterialTheme.colorScheme.surface
        capturedSurfaceLow = MaterialTheme.colorScheme.surfaceContainerLow
        capturedOnBg = MaterialTheme.colorScheme.onBackground
      }
    }

    // 1. LIGHT
    composeRule.waitForIdle()
    assertEquals(Color.White, capturedBg)
    assertEquals(Color.White, capturedSurface)
    assertTrue(capturedOnBg.luminance() < 0.1f)

    // 2. DARK
    composeRule.runOnUiThread { activeMode = ThemeMode.DARK }
    composeRule.waitForIdle()
    assertTrue(capturedBg != Color.Black && capturedBg.luminance() in 0.005f..0.05f)
    assertTrue(capturedOnBg.luminance() > 0.75f)

    // 3. BLACK
    composeRule.runOnUiThread { activeMode = ThemeMode.BLACK }
    composeRule.waitForIdle()
    assertEquals(Color.Black, capturedBg)
    assertEquals(Color.Black, capturedSurface)
    assertEquals(Color.Black, capturedSurfaceLow)
    assertEquals(Color.White, capturedOnBg)

    // 4. TRANSPARENT
    composeRule.runOnUiThread { activeMode = ThemeMode.TRANSPARENT }
    composeRule.waitForIdle()
    assertEquals(Color.Transparent, capturedBg)
    assertEquals(Color.Transparent, capturedSurface)
    assertTrue(capturedSurfaceLow.alpha in 0.1f..0.5f)
    assertEquals(Color.White, capturedOnBg)

    // 5. PAPER_WHITE
    composeRule.runOnUiThread { activeMode = ThemeMode.PAPER_WHITE }
    composeRule.waitForIdle()
    assertTrue(capturedBg.luminance() > 0.85f && capturedBg != Color.White)
    assertTrue(capturedOnBg.luminance() < 0.15f)

    // 6. FOLLOW_SYSTEM (resolves cleanly to light or dark without crashing)
    composeRule.runOnUiThread { activeMode = ThemeMode.FOLLOW_SYSTEM }
    composeRule.waitForIdle()
    assertTrue(capturedBg.alpha == 1f)
  }
}
