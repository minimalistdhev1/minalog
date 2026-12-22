package com.example

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetSourceMode
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.RoomNoteRepository
import com.example.ui.theme.ThemeManager
import com.example.ui.viewmodel.AffirmationsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyAffirmationsTest {

  @Test
  fun `create edit favourite select switch delete affirmations and persist across restart and theme switch`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)

    val (firstId, secondId, freshPrefs, freshNoteRepo) =
      runBlocking {
        // 1. Write and save multiple affirmations
        val id1 =
          container.noteRepository
            .createNote(
              title = "Morning Breath",
              content = "I move through today calmly.",
              isDailyAffirmation = true,
            )
            .getOrThrow()
        val id2 =
          container.noteRepository
            .createNote(
              title = "Quiet Focus",
              content = "One step at a time.",
              isDailyAffirmation = true,
            )
            .getOrThrow()

        val affirmations = container.noteRepository.observeNotes(NoteFilter.AFFIRMATIONS, "").first()
        assertTrue(affirmations.any { it.id == id1 })
        assertTrue(affirmations.any { it.id == id2 })

        // 2. Edit an existing affirmation
        val originalFirst = container.noteRepository.getNoteById(id1).getOrThrow()!!
        container.noteRepository
          .updateNote(originalFirst.copy(content = "I move through today with quiet clarity."))
          .getOrThrow()
        assertEquals(
          "I move through today with quiet clarity.",
          container.noteRepository.getNoteById(id1).getOrThrow()?.content,
        )

        // 3. Mark affirmation as favourite
        container.noteRepository.toggleFavourite(id1, true).getOrThrow()
        assertTrue(container.noteRepository.getNoteById(id1).getOrThrow()?.isFavourite == true)

        // 4. Select first affirmation as current daily affirmation
        container.preferencesRepository.setSelectedAffirmationId(id1)
        assertEquals(id1, container.preferencesRepository.selectedAffirmationId.first())

        // Widget strictly returns the selected affirmation (never randomizes)
        val widgetNote1 =
          container.noteRepository
            .getWidgetContent(
              mode = WidgetSourceMode.DAILY_AFFIRMATION,
              selectedAffirmationId = container.preferencesRepository.selectedAffirmationId.first(),
            )
            .getOrThrow()
        assertEquals(id1, widgetNote1?.id)

        // 5. Switch theme and verify selected affirmation and content stay intact
        container.themeManager.selectTheme(ThemeMode.BLACK).join()
        container.themeManager.selectTheme(ThemeMode.TRANSPARENT).join()
        assertEquals(id1, container.preferencesRepository.selectedAffirmationId.first())

        // 6. User can change selected affirmation whenever they want
        container.preferencesRepository.setSelectedAffirmationId(id2)
        assertEquals(id2, container.preferencesRepository.selectedAffirmationId.first())

        // 7. Simulate app restart (new repository / preferences / theme manager instances)
        val recreatedPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
        val recreatedNoteRepo = RoomNoteRepository(container.database.noteDao(), Dispatchers.IO)
        val freshThemeManager = ThemeManager(recreatedPrefs, Dispatchers.IO)

        assertEquals(ThemeMode.TRANSPARENT, freshThemeManager.themeMode.value)
        val restoredSelectedId = recreatedPrefs.selectedAffirmationId.first()
        assertEquals(id2, restoredSelectedId)

        val restoredWidgetNote =
          recreatedNoteRepo
            .getWidgetContent(
              mode = WidgetSourceMode.DAILY_AFFIRMATION,
              selectedAffirmationId = restoredSelectedId,
            )
            .getOrThrow()
        assertEquals(id2, restoredWidgetNote?.id)

        Quadruple(id1, id2, recreatedPrefs, recreatedNoteRepo)
      }

    // 8. In-app offline random affirmation generator works without internet
    val viewModel = AffirmationsViewModel(freshNoteRepo, freshPrefs)
    val uiJob = CoroutineScope(Dispatchers.Main).launch { viewModel.uiState.collect {} }
    viewModel.generateRandomAffirmation()
    shadowOf(Looper.getMainLooper()).idle()

    val startWait = System.currentTimeMillis()
    while (
      viewModel.uiState.value.randomSuggestion == null &&
        System.currentTimeMillis() - startWait < 5_000L
    ) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    val generatedText = viewModel.uiState.value.randomSuggestion
    assertNotNull(generatedText)

    viewModel.saveRandomSuggestion(setAsDaily = false)
    shadowOf(Looper.getMainLooper()).idle()

    runBlocking {
      val saveDeadline = System.currentTimeMillis() + 5_000L
      var savedList = freshNoteRepo.observeNotes(NoteFilter.AFFIRMATIONS, "").first()
      while (
        savedList.none { it.content == generatedText } && System.currentTimeMillis() < saveDeadline
      ) {
        shadowOf(Looper.getMainLooper()).idle()
        delay(25)
        savedList = freshNoteRepo.observeNotes(NoteFilter.AFFIRMATIONS, "").first()
      }
      assertTrue(savedList.any { it.content == generatedText })

      // 9. Delete affirmation and confirm removal
      freshNoteRepo.deleteNote(firstId).getOrThrow()
      assertNull(freshNoteRepo.getNoteById(firstId).getOrThrow())
      assertEquals(secondId, freshPrefs.selectedAffirmationId.first())
    }
    uiJob.cancel()
  }

  private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
