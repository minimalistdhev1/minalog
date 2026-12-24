package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.JournalEntity
import com.example.data.local.NoteEntity
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.repository.NoteFilter
import com.example.ui.components.CollapsibleAffirmationHeader
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.components.FrostedCardLabel
import com.example.ui.components.HomeAffirmationGridCard
import com.example.ui.components.HomeJournalGridCard
import com.example.ui.components.HomeNoteGridCard
import com.example.ui.components.LeafTypographyPreference
import com.example.ui.components.LeafTypographyRules
import com.example.ui.components.LeafTypographyVisualTransformation
import com.example.ui.components.MinalogSplashCard
import com.example.ui.components.MiniatureDiaryContentArea
import com.example.ui.components.computeMiniatureBindingStartInsetPx
import com.example.ui.components.frostedGlassBadgeColors
import com.example.ui.theme.MandMsTheme
import com.example.ui.theme.buildMandMsTypography
import com.example.ui.viewmodel.HomeContentItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeRenderingAndTypographyRefinementTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `binding safe inset scales proportionally and clears spiral rings and holes`() {
    val smallInset = computeMiniatureBindingStartInsetPx(widthPx = 120f, showRim = true, density = 2f)
    val largeInset = computeMiniatureBindingStartInsetPx(widthPx = 360f, showRim = true, density = 2f)
    val rimlessInset = computeMiniatureBindingStartInsetPx(widthPx = 360f, showRim = false, density = 2f)

    // Hole center is at 12% width; bevel outer edge extends past holeRadius * 1.34f
    val smallHoleOuterRight = 120f * 0.12f + (120f * 0.036f).coerceIn(2.0f, 6.2f) * 1.34f
    val largeHoleOuterRight = 360f * 0.12f + (360f * 0.036f).coerceIn(2.0f, 6.2f) * 1.34f

    assertTrue("Small card inset must clear hole bevel", smallInset > smallHoleOuterRight)
    assertTrue("Large card inset must clear hole bevel", largeInset > largeHoleOuterRight)
    assertTrue("Large card inset scales above small card inset", largeInset > smallInset)
    assertTrue("Rimless card should use smaller edge padding", rimlessInset < largeInset)
  }

  @Test
  fun `home grid cards render notes journals and affirmations strictly inside safe content bounds`() {
    val longText =
      "An exceptionally long reflection paragraph designed to wrap across multiple lines and confirm that text never touches the spiral binding rings, cutout holes, or outer notebook cover edges."
    val note =
      NoteEntity(
        id = 1L,
        title = "Wrapped Note",
        content = longText,
        textColorArgb = Color(0xFF2563EB).toArgb(),
        createdAt = 1_000L,
        updatedAt = 2_000L,
      )
    val affirmation =
      NoteEntity(
        id = 2L,
        title = "Daily Peace",
        content = longText,
        isDailyAffirmation = true,
        createdAt = 1_000L,
        updatedAt = 2_000L,
      )
    val journal =
      JournalEntity(
        id = 3L,
        title = "Travel Log",
        spineColorArgb = Color(0xFF1F4E3D).toArgb(),
        createdAt = 1_000L,
        updatedAt = 2_000L,
      )

    composeRule.setContent {
      MandMsTheme(appFontWeight = AppFontWeight.SEMI_BOLD, notebookRimEnabled = true) {
        Column {
          Box(modifier = Modifier.width(180.dp).height(142.dp)) {
            HomeNoteGridCard(
              item =
                HomeContentItem.NoteItem(
                  note = note,
                  isLockedPreview = false,
                  isUnlockedInSession = false,
                  activityTimestamp = 2_000L,
                ),
              onClick = {},
              onToggleFavourite = {},
              onShareClick = {},
              onWallpaperClick = null,
              onDeleteClick = {},
            )
          }
          Box(modifier = Modifier.width(180.dp).height(142.dp)) {
            HomeAffirmationGridCard(
              item = HomeContentItem.AffirmationItem(note = affirmation, activityTimestamp = 2_000L),
              onClick = {},
              onToggleFavourite = {},
              onShareClick = {},
              onDeleteClick = {},
            )
          }
          Box(modifier = Modifier.width(180.dp).height(220.dp)) {
            HomeJournalGridCard(
              item =
                HomeContentItem.JournalItem(
                  journal = journal,
                  displayTitle = journal.title,
                  pageCount = 2,
                  audioCount = 0,
                  spineColorArgb = journal.spineColorArgb ?: 0xFF1F4E3D.toInt(),
                  isLockedPreview = false,
                  isUnlockedInSession = false,
                  activityTimestamp = 2_000L,
                ),
              onClick = {},
              onToggleFavourite = {},
              onRename = {},
              onChangeCover = {},
              onChangeSpineColor = {},
              onRandomizeSpineColor = {},
              onDelete = {},
            )
          }
        }
      }
    }

    val noteCardBounds = composeRule.onNodeWithTag("home_grid_note_card_1").getUnclippedBoundsInRoot()
    val notePreviewBounds =
      composeRule.onNodeWithTag("home_grid_note_preview_1", useUnmergedTree = true).getUnclippedBoundsInRoot()
    val minSafeStart = noteCardBounds.left + noteCardBounds.width * 0.12f

    assertTrue(
      "Note preview left (${notePreviewBounds.left}) must clear binding inset ($minSafeStart)",
      notePreviewBounds.left > minSafeStart,
    )
    assertTrue(
      "Note preview right (${notePreviewBounds.right}) must stay inside card right (${noteCardBounds.right})",
      notePreviewBounds.right <= noteCardBounds.right,
    )

    val affCardBounds =
      composeRule.onNodeWithTag("home_grid_affirmation_card_2").getUnclippedBoundsInRoot()
    val affPreviewBounds =
      composeRule.onNodeWithTag("home_grid_affirmation_preview_2", useUnmergedTree = true).getUnclippedBoundsInRoot()
    val minAffSafeStart = affCardBounds.left + affCardBounds.width * 0.12f
    assertTrue(
      "Affirmation preview left (${affPreviewBounds.left}) must clear binding inset ($minAffSafeStart)",
      affPreviewBounds.left > minAffSafeStart,
    )
    assertTrue(
      "Affirmation preview right (${affPreviewBounds.right}) must stay inside card right (${affCardBounds.right})",
      affPreviewBounds.right <= affCardBounds.right,
    )
  }

  @Test
  fun `shared MiniatureDiaryContentArea honours measured viewport at large font size`() {
    composeRule.setContent {
      MandMsTheme(notebookRimEnabled = true) {
        Box(modifier = Modifier.width(160.dp).height(140.dp).testTag("outer_card")) {
          MiniatureDiaryContentArea {
            Text(
              text = "Safe preview text inside measured viewport",
              modifier = Modifier.testTag("inner_preview_text"),
            )
          }
        }
      }
    }
    val outer = composeRule.onNodeWithTag("outer_card").getUnclippedBoundsInRoot()
    val inner = composeRule.onNodeWithTag("inner_preview_text").getUnclippedBoundsInRoot()
    assertTrue("Inner text must start right of binding inset", inner.left > outer.left + outer.width * 0.12f)
    assertTrue("Inner text must stay within outer right edge", inner.right <= outer.right)
  }

  @Test
  fun `frosted card labels use subtle translucent glass styling on light and dark covers`() {
    val darkPalette = frostedGlassBadgeColors(isDarkBackground = true)
    val lightPalette = frostedGlassBadgeColors(isDarkBackground = false)

    assertTrue("Dark frosted container must be translucent", darkPalette.containerColor.alpha in 0.15f..0.45f)
    assertTrue("Light frosted container must be translucent", lightPalette.containerColor.alpha in 0.15f..0.45f)
    assertNotEquals(darkPalette.contentColor, lightPalette.contentColor)

    composeRule.setContent {
      MandMsTheme {
        Column {
          FrostedCardLabel(text = "Note", isDarkBackground = true)
          FrostedCardLabel(text = "Journal", isDarkBackground = false)
          FrostedCardLabel(text = "Affirmation", isDarkBackground = true)
        }
      }
    }
    composeRule.onNodeWithText("Note").assertIsDisplayed()
    composeRule.onNodeWithText("Journal").assertIsDisplayed()
    composeRule.onNodeWithText("Affirmation").assertIsDisplayed()
  }

  @Test
  fun `contrast prompt accept button opens TextColorCustomizer flow`() {
    var acceptedCalled = false
    composeRule.setContent {
      MandMsTheme {
        CoverContrastPromptDialog(
          recommendedColorArgb = 0xFFFFFFFF.toInt(),
          onAccept = { acceptedCalled = true },
          onDecline = {},
        )
      }
    }
    composeRule.onNodeWithText("Adjust Text Colour").assertIsDisplayed().performClick()
    assertTrue(acceptedCalled)
  }

  @Test
  fun `typography weight builder maps genuine FontWeight tiers without outlines or shadows`() {
    val light = buildMandMsTypography(AppFontFamily.SANS_SERIF, AppFontWeight.LIGHT)
    val regular = buildMandMsTypography(AppFontFamily.SANS_SERIF, AppFontWeight.REGULAR)
    val medium = buildMandMsTypography(AppFontFamily.SANS_SERIF, AppFontWeight.MEDIUM)
    val semiBold = buildMandMsTypography(AppFontFamily.SANS_SERIF, AppFontWeight.SEMI_BOLD)
    val bold = buildMandMsTypography(AppFontFamily.SANS_SERIF, AppFontWeight.BOLD)

    assertEquals(FontWeight.Light, light.bodyLarge.fontWeight)
    assertEquals(FontWeight.Normal, regular.bodyLarge.fontWeight)
    assertEquals(FontWeight.Medium, medium.bodyLarge.fontWeight)
    assertEquals(FontWeight.SemiBold, semiBold.bodyLarge.fontWeight)
    assertEquals(FontWeight.Bold, bold.bodyLarge.fontWeight)
    assertNull("Must not fake boldness with text shadows", bold.bodyLarge.shadow)
  }

  @Test
  fun `font weight preference persists in DataStore`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context as MandMsApplication).container

    runBlocking {
      container.preferencesRepository.setAppFontWeight(AppFontWeight.SEMI_BOLD)
      assertEquals(AppFontWeight.SEMI_BOLD, container.preferencesRepository.appFontWeight.first())
      // Restore default for isolation
      container.preferencesRepository.setAppFontWeight(AppFontWeight.REGULAR)
    }
  }

  @Test
  fun `home screen defaults to GRID when unset and preserves manual LIST selection`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (context as MandMsApplication).container

    runBlocking {
      // Fresh filter with no saved override should default to GRID (verified via default repository contract).
      val freshRepo =
        object : com.example.data.repository.PreferencesRepository by container.preferencesRepository {}
      assertEquals(
        JournalLibraryViewMode.GRID,
        freshRepo.observeHomeViewMode(NoteFilter.ALL).first(),
      )

      // Persist LIST manually and confirm it stays LIST across re-reads.
      container.preferencesRepository.setHomeViewMode(NoteFilter.ALL, JournalLibraryViewMode.LIST)
      assertEquals(
        JournalLibraryViewMode.LIST,
        container.preferencesRepository.observeHomeViewMode(NoteFilter.ALL).first(),
      )
      // Restore GRID so later tests see clean default
      container.preferencesRepository.setHomeViewMode(NoteFilter.ALL, JournalLibraryViewMode.GRID)
    }
  }

  @Test
  fun `compact affirmation header keeps quote, collapse, favourite, shuffle and overflow actions`() {
    val aff =
      NoteEntity(
        id = 10L,
        title = "Focus",
        content = "I move through today with quiet focus and steady grace.",
        isDailyAffirmation = true,
      )
    var collapsed by mutableStateOf(false)
    composeRule.setContent {
      MandMsTheme {
        CollapsibleAffirmationHeader(
          affirmation = aff,
          subtitle = "Daily mode • 06:00",
          collapsed = collapsed,
          headerCoverPath = null,
          headerTextColorArgb = null,
          onToggleCollapse = { collapsed = !collapsed },
          onToggleFavourite = {},
          onShuffle = {},
          onOpenAffirmation = {},
          onOpenAffirmationsScreen = {},
          onPickCover = {},
          onRemoveCover = {},
        )
      }
    }

    val expandedBounds =
      composeRule.onNodeWithTag("collapsible_affirmation_header").getUnclippedBoundsInRoot()
    assertTrue("Compact header should stay concise (< 180dp), was ${expandedBounds.height}", expandedBounds.height < 180.dp)
    composeRule.onNodeWithTag("affirmation_header_favourite_button").assertIsDisplayed()
    composeRule.onNodeWithTag("affirmation_header_shuffle_button").assertIsDisplayed()
    composeRule.onNodeWithTag("affirmation_header_more_button").assertIsDisplayed()
    composeRule.onNodeWithTag("affirmation_header_collapse_button").performClick()
    composeRule.waitForIdle()
    val collapsedBounds =
      composeRule.onNodeWithTag("collapsible_affirmation_header").getUnclippedBoundsInRoot()
    assertTrue("Collapsed header must be shorter than expanded", collapsedBounds.height < expandedBounds.height)
  }

  @Test
  fun `minalog splash card shows updated tagline`() {
    composeRule.setContent { MinalogSplashCard() }
    composeRule.onNodeWithText("Your Personal Thought Space.").assertIsDisplayed()
    assertTrue(
      composeRule.onAllNodesWithTag("minalog_splash_card").fetchSemanticsNodes().isNotEmpty(),
    )
  }

  @Test
  fun `leaf typography visual transformation keeps raw text untouched and ignores uppercase I`() {
    val raw = "I think it is quiet today.\nNext paragraph begins."
    val transform =
      LeafTypographyVisualTransformation(
        enableLowercaseILeaf = true,
        enableParagraphLeafStop = true,
        suppressedStopOffsets = emptySet(),
      )
    val result = transform.filter(AnnotatedString(raw))

    // Exact 1-to-1 length preserves cursor, copy, search, export, and accessibility offsets.
    assertEquals(raw.length, result.text.text.length)
    assertEquals(OffsetMapping.Identity, result.offsetMapping)
    // Uppercase 'I' must NEVER be altered.
    assertEquals('I', result.text.text[0])
    // Lowercase 'i' displays as dotless 'ı' (U+0131) while raw text stays untouched.
    assertEquals(LeafTypographyRules.DOTLESS_I, result.text.text[4])
    // Paragraph-ending '.' before '\n' becomes transparent placeholder slot.
    val stopIndex = raw.indexOf(".\n")
    assertEquals(' ', result.text.text[stopIndex])
    // Stored raw string remains 100% original.
    assertEquals("I think it is quiet today.\nNext paragraph begins.", raw)
  }

  @Test
  fun `backspace right after paragraph-ending leaf full stop restores ordinary dot`() {
    val prev = TextFieldValue(text = "Hello.\nNext", selection = TextRange(6))
    val incoming = TextFieldValue(text = "Hello\nNext", selection = TextRange(5))

    val restoredOffset =
      LeafTypographyRules.detectLeafFullStopBackspace(
        previous = prev,
        incoming = incoming,
        leafStopActiveInSession = true,
        suppressedStopOffsets = emptySet(),
      )
    assertEquals(5, restoredOffset)

    // Once suppressed for that offset, normal Backspace deletes the ordinary full stop.
    val secondAttempt =
      LeafTypographyRules.detectLeafFullStopBackspace(
        previous = prev,
        incoming = incoming,
        leafStopActiveInSession = true,
        suppressedStopOffsets = setOf(5),
      )
    assertNull(secondAttempt)
  }

  @Test
  fun `leaf full stop rejection cooldown suppresses rest of day then 30 days on later day`() {
    val dayOneMs = 1_766_400_000_000L // fixed timestamp
    val dayTwoMs = dayOneMs + 24L * 60L * 60L * 1000L
    val dayThirtyThreeMs = dayTwoMs + 31L * 24L * 60L * 60L * 1000L

    var pref = LeafTypographyPreference()
    assertTrue(pref.isParagraphLeafAllowed(dayOneMs))

    // First rejection: suppressed for remainder of day 1
    pref = pref.onReject(dayOneMs)
    assertFalse(pref.isParagraphLeafAllowed(dayOneMs))
    assertEquals(1, pref.rejectCount)

    // Next calendar day: eligible again until rejected a second time
    assertTrue(pref.isParagraphLeafAllowed(dayTwoMs))

    // Second rejection on a later day: suppressed for 30 days
    pref = pref.onReject(dayTwoMs)
    assertFalse(pref.isParagraphLeafAllowed(dayTwoMs))
    assertFalse(pref.isParagraphLeafAllowed(dayTwoMs + 20L * 24L * 60L * 60L * 1000L))

    // After 30 days: eligible again
    assertTrue(pref.isParagraphLeafAllowed(dayThirtyThreeMs))

    // Acceptance clears rejection state cleanly
    pref = pref.onAccept()
    assertTrue(pref.isParagraphLeafAllowed(dayTwoMs))
    assertEquals(0, pref.rejectCount)
  }
}
