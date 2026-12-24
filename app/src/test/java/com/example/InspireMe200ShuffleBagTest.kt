package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AffirmationThemeCategory
import com.example.data.local.BuiltInAffirmation
import com.example.data.local.BuiltInAffirmationsCatalog
import com.example.data.local.InspireMeShuffleBag
import com.example.data.local.InspireMeShuffleState
import com.example.data.local.InspirationCategory
import com.example.data.local.OfflineAffirmationPrompts
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.NoteFilter
import com.example.data.repository.PreferencesRepository
import com.example.ui.screens.AffirmationsScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.AffirmationsViewModel
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class InspireMe200ShuffleBagTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `catalog has 200 distinct affirmations across 20 named categories with stable IDs`() {
    val entries = BuiltInAffirmationsCatalog.activeEntries
    assertEquals(200, entries.size)
    assertEquals(200, OfflineAffirmationPrompts.affirmations.size)
    assertEquals(20, AffirmationThemeCategory.entries.size)

    assertEquals(200, entries.map { it.id }.distinct().size)
    assertEquals(200, entries.map { it.text.trim() }.distinct().size)
    assertTrue(entries.all { it.id.startsWith("inspire_") && it.text.isNotBlank() && it.enabled })

    for (category in AffirmationThemeCategory.entries) {
      val inCategory = BuiltInAffirmationsCatalog.entriesForCategory(category)
      assertEquals("Expected 10 entries in ${category.title}", 10, inCategory.size)
    }

    assertEquals("I am enough, even on the days I doubt it.", entries.first().text)
    assertEquals(AffirmationThemeCategory.SELF_WORTH, entries.first().category)
    assertEquals(AffirmationThemeCategory.QUIET_STRENGTH, entries.last().category)
  }

  @Test
  fun `shuffle bag exhausts all 200 entries once per cycle and never repeats consecutively across boundaries`() {
    val catalog = BuiltInAffirmationsCatalog.entries
    val random = Random(seed = 20261223)
    var state = InspireMeShuffleState()
    val allDraws = mutableListOf<BuiltInAffirmation>()
    var previousId: String? = null

    repeat(605) { index ->
      val draw = InspireMeShuffleBag.drawNext(catalog = catalog, state = state, random = random)
      assertNotNull(draw)
      draw!!
      if (index % 200 == 0) {
        assertTrue("Draw $index should begin a new cycle", draw.startedNewCycle)
      } else {
        assertFalse("Draw $index should remain in current cycle", draw.startedNewCycle)
      }
      assertNotEquals("Consecutive duplicate at index $index", previousId, draw.affirmation.id)
      previousId = draw.affirmation.id
      state = draw.nextState
      allDraws.add(draw.affirmation)
    }

    val cycle1 = allDraws.subList(0, 200).map { it.id }
    val cycle2 = allDraws.subList(200, 400).map { it.id }
    val cycle3 = allDraws.subList(400, 600).map { it.id }

    assertEquals(200, cycle1.distinct().size)
    assertEquals(200, cycle2.distinct().size)
    assertEquals(200, cycle3.distinct().size)
    assertNotEquals(cycle1.last(), cycle2.first())
    assertNotEquals(cycle2.last(), cycle3.first())
  }

  @Test
  fun `boundary non-repeat holds even on 2-item catalog across 40 draws`() {
    val twoItems = BuiltInAffirmationsCatalog.entries.take(2)
    val random = Random(seed = 42)
    var state = InspireMeShuffleState()
    var lastId: String? = null
    val seenIds = mutableListOf<String>()

    repeat(40) { idx ->
      val draw = InspireMeShuffleBag.drawNext(catalog = twoItems, state = state, random = random)!!
      assertNotEquals("Duplicate at step $idx", lastId, draw.affirmation.id)
      lastId = draw.affirmation.id
      state = draw.nextState
      seenIds.add(draw.affirmation.id)
    }
    assertEquals(2, seenIds.distinct().size)
  }

  @Test
  fun `reconciles safely when affirmations are removed disabled or added mid-cycle and survives JSON roundtrip`() {
    val baseCatalog = BuiltInAffirmationsCatalog.entries.take(6)
    val random = Random(seed = 99)
    var state = InspireMeShuffleState()

    // Draw 2 items from 6-item catalog -> 4 remaining
    repeat(2) {
      state = InspireMeShuffleBag.drawNext(baseCatalog, state, random)!!.nextState
    }
    assertEquals(2, state.shownInCycleIds.size)
    assertEquals(4, state.remainingIds.size)

    // Roundtrip state through JSON
    val restored = InspireMeShuffleState.decodeFromJson(state.encodeToJson())
    assertEquals(state, restored)
    assertEquals(InspireMeShuffleState(), InspireMeShuffleState.decodeFromJson("{broken-json"))

    // Disable one remaining item, remove one remaining item, and add one brand-new item
    val disabledId = state.remainingIds[0]
    val removedId = state.remainingIds[1]
    val newEntry =
      BuiltInAffirmation(
        id = "inspire_999",
        category = AffirmationThemeCategory.QUIET_STRENGTH,
        text = "Added in a future update.",
        enabled = true,
      )
    val updatedCatalog =
      baseCatalog.mapNotNull { item ->
        when (item.id) {
          removedId -> null
          disabledId -> item.copy(enabled = false)
          else -> item
        }
      } + newEntry

    val drawnIds = mutableListOf<String>()
    var curState = restored
    // Remaining active in current cycle should be: (4 - 2 disabled/removed + 1 new) = 3 draws
    repeat(3) {
      val draw = InspireMeShuffleBag.drawNext(updatedCatalog, curState, random)!!
      assertFalse(draw.startedNewCycle)
      drawnIds.add(draw.affirmation.id)
      curState = draw.nextState
    }

    assertTrue("Newly added entry should join current cycle", "inspire_999" in drawnIds)
    assertFalse(disabledId in drawnIds)
    assertFalse(removedId in drawnIds)
    assertEquals(0, curState.remainingIds.size)

    // Next draw completes cycle cleanly and starts fresh without consecutive repeat
    val nextCycleDraw = InspireMeShuffleBag.drawNext(updatedCatalog, curState, random)!!
    assertTrue(nextCycleDraw.startedNewCycle)
    assertNotEquals(curState.lastDisplayedId, nextCycleDraw.affirmation.id)
  }

  @Test
  fun `persists shuffle bag in DataStore across ViewModel restarts and leaves user affirmations untouched`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    runBlocking {
      container.preferencesRepository.setInspireMeShuffleState(InspireMeShuffleState())
      container.noteRepository
        .createNote(
          title = "Personal Anchor",
          content = "My own custom user affirmation stays safe.",
          isDailyAffirmation = true,
        )
        .getOrThrow()
    }

    val seenSession1 = mutableListOf<String>()
    val vm1 = AffirmationsViewModel(container.noteRepository, container.preferencesRepository)
    val job1 = CoroutineScope(Dispatchers.Main).launch { vm1.uiState.collect {} }

    // Wait for init load or trigger draws cleanly
    repeat(35) { step ->
      val prevCount = step
      vm1.generateRandomForCategory(InspirationCategory.AFFIRMATIONS)
      waitForSuggestionChange(vm1) { id -> id != null && seenSession1.size == prevCount && (seenSession1.lastOrNull() != id) }
      val id = vm1.uiState.value.randomSuggestionId!!
      if (seenSession1.isNotEmpty()) assertNotEquals(seenSession1.last(), id)
      seenSession1.add(id)
    }
    waitUntilPersistedCount(container.preferencesRepository, expectedShownCount = 35)
    job1.cancel()

    assertEquals(35, seenSession1.distinct().size)

    // Simulate app restart with fresh repository & ViewModel instances
    val freshPrefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
    val vm2 = AffirmationsViewModel(container.noteRepository, freshPrefs)
    val job2 = CoroutineScope(Dispatchers.Main).launch { vm2.uiState.collect {} }

    val seenSession2 = mutableListOf<String>()
    var previousAcrossRestart = seenSession1.last()
    repeat(165) {
      vm2.generateRandomForCategory(InspirationCategory.AFFIRMATIONS)
      waitForSuggestionChange(vm2) { id -> id != null && id != previousAcrossRestart && id !in seenSession2 }
      val id = vm2.uiState.value.randomSuggestionId!!
      assertNotEquals(previousAcrossRestart, id)
      previousAcrossRestart = id
      seenSession2.add(id)
    }

    // Combined across restart == all 200 distinct built-in affirmations without restarting early
    val combined = seenSession1 + seenSession2
    assertEquals(200, combined.size)
    assertEquals(200, combined.distinct().size)

    // 201st draw starts cycle 2 and does not repeat 200th draw
    vm2.generateRandomForCategory(InspirationCategory.AFFIRMATIONS)
    waitForSuggestionChange(vm2) { id -> id != null && id != previousAcrossRestart }
    assertNotEquals(previousAcrossRestart, vm2.uiState.value.randomSuggestionId)
    job2.cancel()

    // User-created Room affirmation remained completely untouched
    val userAffirmations = runBlocking {
      container.noteRepository.observeNotes(NoteFilter.AFFIRMATIONS, "").first()
    }
    assertEquals(1, userAffirmations.size)
    assertEquals("My own custom user affirmation stays safe.", userAffirmations.first().content)
  }

  @Test
  fun `affirmations screen Inspire Me shows affirmation with category and advances without immediate repeat`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    runBlocking { container.preferencesRepository.setInspireMeShuffleState(InspireMeShuffleState()) }
    val vm = AffirmationsViewModel(container.noteRepository, container.preferencesRepository)
    shadowOf(Looper.getMainLooper()).idle()

    composeRule.setContent {
      MandMsTheme {
        val state = vm.uiState.value
        // Collect via simple reactive bridge using AffirmationsScreen helper
        InspireMeTestHost(vm = vm)
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("generate_random_affirmation_button").performClick()
    composeRule.waitUntil(5_000) {
      shadowOf(Looper.getMainLooper()).idle()
      vm.uiState.value.randomSuggestion != null
    }
    composeRule.waitForIdle()

    val firstText = vm.uiState.value.randomSuggestion!!
    val firstCategory = vm.uiState.value.randomSuggestionCategoryTitle!!
    composeRule
      .onNodeWithTag("affirmations_list")
      .performScrollToNode(hasTestTag("random_affirmation_card"))
    composeRule.onNodeWithTag("random_affirmation_card").assertIsDisplayed()
    composeRule.onNodeWithTag("inspiration_topic_category").assertIsDisplayed()
    composeRule.onNodeWithTag("random_suggestion_text").assertIsDisplayed()

    composeRule.onNodeWithTag("shuffle_another_inspiration_button").performClick()
    composeRule.waitUntil(5_000) {
      shadowOf(Looper.getMainLooper()).idle()
      vm.uiState.value.randomSuggestion != null && vm.uiState.value.randomSuggestion != firstText
    }
    composeRule.waitForIdle()

    val secondText = vm.uiState.value.randomSuggestion!!
    assertNotEquals(firstText, secondText)
    assertTrue(firstCategory.isNotBlank())
    composeRule.onNodeWithTag("random_suggestion_text").assertTextEquals(secondText)
  }

  private fun waitForSuggestionChange(
    vm: AffirmationsViewModel,
    predicate: (String?) -> Boolean,
  ) {
    val deadline = System.currentTimeMillis() + 5_000L
    while (!predicate(vm.uiState.value.randomSuggestionId) && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertTrue("Timed out waiting for next affirmation", predicate(vm.uiState.value.randomSuggestionId))
  }

  private fun waitUntilPersistedCount(
    prefs: PreferencesRepository,
    expectedShownCount: Int,
  ) {
    val deadline = System.currentTimeMillis() + 5_000L
    runBlocking {
      while (System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        val persisted = prefs.inspireMeShuffleState.first()
        if (persisted.shownInCycleIds.size == expectedShownCount) return@runBlocking
        delay(20)
      }
      assertEquals(expectedShownCount, prefs.inspireMeShuffleState.first().shownInCycleIds.size)
    }
  }
}

@androidx.compose.runtime.Composable
private fun InspireMeTestHost(vm: AffirmationsViewModel) {
  val uiState = vm.uiState.collectAsStateWithLifecycle()
  AffirmationsScreen(
    uiState = uiState.value,
    onNoteClick = {},
    onCreateAffirmationClick = {},
    onSelectDailyAffirmation = {},
    onToggleFavourite = {},
    onDeleteAffirmation = {},
    onGenerateRandomAffirmation = vm::generateRandomAffirmation,
    onSelectInspirationCategory = vm::selectInspirationCategory,
    onSaveRandomSuggestion = vm::saveRandomSuggestion,
    onDismissRandomSuggestion = vm::dismissRandomSuggestion,
    onNavigateBack = {},
  )
}
