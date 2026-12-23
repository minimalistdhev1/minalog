package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.JournalSpinePalette
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.BindingMode
import com.example.data.preferences.NotebookBindingConfig
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.ui.components.BINDING_END_Y_FRACTION
import com.example.ui.components.BINDING_INSET_FRACTION
import com.example.ui.components.BINDING_START_Y_FRACTION
import com.example.ui.components.JournalCoverPickerDialog
import com.example.ui.components.LOCKED_COVER_OVERLAY_ALPHA
import com.example.ui.components.LockedNotebookOverlay
import com.example.ui.components.resolveEffectiveBindingColor
import com.example.ui.util.HomeDateFormatter
import java.util.Locale
import java.util.TimeZone
import com.example.ui.theme.MandMsTheme
import com.example.ui.theme.ThemeManager
import com.example.ui.theme.applyAccentToColorScheme
import com.example.ui.util.LocalImageStorageHelper
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Version302RefinementsTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `version metadata matches 3_0_2`() {
    assertEquals("3.0.2", BuildConfig.VERSION_NAME)
    assertEquals(2, BuildConfig.VERSION_CODE)
  }

  @Test
  fun `coffee brown emerald green and genuine blue render distinctly across light dark and amoled with no surface tint`() {
    val modes = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.BLACK)

    for (mode in modes) {
      val base = if (mode == ThemeMode.LIGHT) lightColorScheme() else darkColorScheme()

      val coffee =
        applyAccentToColorScheme(
          base = base,
          accentPreset = AppAccentPreset.COFFEE_BROWN,
          customAccentColorArgb = 0xFF2B4034.toInt(),
          effectiveMode = mode,
        )
      val forest =
        applyAccentToColorScheme(
          base = base,
          accentPreset = AppAccentPreset.FOREST_GREEN,
          customAccentColorArgb = 0xFF2B4034.toInt(),
          effectiveMode = mode,
        )
      val emerald =
        applyAccentToColorScheme(
          base = base,
          accentPreset = AppAccentPreset.EMERALD_GREEN,
          customAccentColorArgb = 0xFF2B4034.toInt(),
          effectiveMode = mode,
        )
      val blue =
        applyAccentToColorScheme(
          base = base,
          accentPreset = AppAccentPreset.SOFT_BLUE,
          customAccentColorArgb = 0xFF2B4034.toInt(),
          effectiveMode = mode,
        )

      // No unintended Material 3 green surfaceTint bleed
      assertEquals(Color.Transparent, coffee.surfaceTint)
      assertEquals(Color.Transparent, blue.surfaceTint)
      assertEquals(Color.Transparent, emerald.surfaceTint)

      // Coffee Brown stays distinct from Forest Green and has warm brown dominance (R > B)
      assertNotEquals(forest.primary, coffee.primary)
      assertTrue(
        "Coffee Brown must have R > B on $mode (was ${coffee.primary})",
        coffee.primary.red > coffee.primary.blue,
      )
      assertTrue(
        "Coffee Brown must have R >= G on $mode (was ${coffee.primary})",
        coffee.primary.red >= coffee.primary.green,
      )

      // Distinct premium Emerald Green vs original Forest Green
      assertNotEquals(forest.primary, emerald.primary)

      // Genuine blue rendering: blue channel strictly dominates green and red across all themes
      assertTrue(
        "Soft Blue must have B > G on $mode (was ${blue.primary})",
        blue.primary.blue > blue.primary.green,
      )
      assertTrue(
        "Soft Blue must have B > R on $mode (was ${blue.primary})",
        blue.primary.blue > blue.primary.red,
      )
      assertTrue(
        "Soft Blue container must stay distinctly blue-leaning on $mode",
        blue.primaryContainer.blue > blue.primaryContainer.green ||
          blue.primaryContainer.blue >= blue.primaryContainer.red,
      )
    }
  }

  @Test
  fun `binding palette contains required classic colours and random avoids repeating`() {
    val swatchNames = JournalSpinePalette.classicBindingSwatches.map { it.name }.toSet()
    val required =
      listOf(
        "White",
        "Black",
        "Silver",
        "Grey",
        "Royal Plum", // Purple
        "Cobalt Blue", // Blue
        "Forest Pine", // Green
        "Terracotta", // Orange
        "Burgundy",
        "Coffee Brown",
      )
    for (name in required) {
      assertTrue("Missing classic binding colour: $name (found $swatchNames)", name in swatchNames)
    }

    val start = JournalSpinePalette.classicBindingSwatches.first { it.name == "White" }.argb
    val next = JournalSpinePalette.pickCompatibleRandomColor(excludingColorArgb = start, random = Random(7))
    assertNotEquals("Random binding colour must differ from excluded colour", start, next)

    // Auto complementary picks sensible contrast wires for light/dark/cool/warm covers
    val onDarkNeutral = JournalSpinePalette.complementaryBindingColor(coverAverageArgb = 0xFF1F2226.toInt())
    val onLightNeutral = JournalSpinePalette.complementaryBindingColor(coverAverageArgb = 0xFFEAE8E3.toInt())
    assertTrue(
      "Dark neutral cover should receive lighter wire",
      LocalImageStorageHelper.relativeLuminanceOfArgb(onDarkNeutral) >
        LocalImageStorageHelper.relativeLuminanceOfArgb(onLightNeutral),
    )

    // Binding resolver respects AUTO / MANUAL / RANDOM
    val manualColor = 0xFF5C3A24.toInt()
    assertEquals(
      Color(manualColor),
      resolveEffectiveBindingColor(
        bindingConfig = NotebookBindingConfig(enabled = true, mode = BindingMode.MANUAL, colorArgb = manualColor),
        perCoverColor = Color.Blue,
        coverAverageArgb = 0xFFFFFFFF.toInt(),
      ),
    )
    assertEquals(
      Color(manualColor),
      resolveEffectiveBindingColor(
        bindingConfig = NotebookBindingConfig(enabled = true, mode = BindingMode.RANDOM, colorArgb = manualColor),
        perCoverColor = Color.Blue,
        coverAverageArgb = 0xFFFFFFFF.toInt(),
      ),
    )
  }

  @Test
  fun `binding mode and manual colour persist in datastore and are never overwritten by accent randomization`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dataStore = UserPreferencesDataStore(context)
      val prefs = DefaultPreferencesRepository(dataStore)
      val manager = ThemeManager(prefs, Dispatchers.IO)

      val coffeeWire = 0xFF5C3A24.toInt()
      manager.setNotebookRimEnabled(true).join()
      manager.setManualBindingColor(coffeeWire).join()

      // Wait/verify DataStore round-trip
      val persisted = prefs.notebookBindingConfig.first()
      assertEquals(true, persisted.enabled)
      assertEquals(BindingMode.MANUAL, persisted.mode)
      assertEquals(coffeeWire, persisted.colorArgb)
      assertEquals(true, prefs.notebookRimEnabled.first())

      // Changing accent or randomizing theme MUST NOT overwrite manual binding colour or mode
      manager.selectAppAccentPreset(AppAccentPreset.SOFT_BLUE).join()
      manager.randomizeTheme(includeMode = true, random = Random(99))
      val afterRandomize = prefs.notebookBindingConfig.first()
      assertEquals(BindingMode.MANUAL, afterRandomize.mode)
      assertEquals(coffeeWire, afterRandomize.colorArgb)
      assertTrue(afterRandomize.enabled)

      // Toggling binding off preserves mode & colour and syncs notebookRimEnabled
      manager.setNotebookRimEnabled(false).join()
      val afterOff = prefs.notebookBindingConfig.first()
      assertEquals(false, afterOff.enabled)
      assertEquals(false, prefs.notebookRimEnabled.first())
      assertEquals(BindingMode.MANUAL, afterOff.mode)
      assertEquals(coffeeWire, afterOff.colorArgb)

      // Clean up to defaults
      prefs.setNotebookBindingConfig(NotebookBindingConfig())
      prefs.setAppAccentPreset(AppAccentPreset.FOREST_GREEN)
      prefs.setThemeMode(ThemeMode.LIGHT)
    }

  @Test
  fun `locked notebook overlay opacity stays in 0_10 to 0_15 range and luminance drives contrast`() {
    assertTrue(
      "Overlay opacity $LOCKED_COVER_OVERLAY_ALPHA must be in 0.10..0.15",
      LOCKED_COVER_OVERLAY_ALPHA in 0.10f..0.15f,
    )
    assertTrue(LocalImageStorageHelper.relativeLuminanceOfArgb(0xFFF5F3EE.toInt()) > 0.55f)
    assertTrue(LocalImageStorageHelper.relativeLuminanceOfArgb(0xFF1F2A24.toInt()) < 0.2f)
  }

  @Test
  fun `pick a cover dialog displays title and three actions in exact order`() {
    composeRule.setContent {
      MandMsTheme(themeMode = ThemeMode.LIGHT) {
        JournalCoverPickerDialog(
          journalTitle = "Daily Reflections",
          coverImagePath = null,
          spineColorArgb = 0xFF5C3A24.toInt(),
          onChooseOrReplaceCover = {},
          onSelectCuratedCover = {},
          onOpenSpineCustomizer = {},
          onRemoveCover = {},
          onDismiss = {},
        )
      }
    }

    composeRule.onNodeWithText("Pick a Cover").assertIsDisplayed()
    val gallery = composeRule.onNodeWithTag("journal_cover_choose_button").assertIsDisplayed()
    val curated = composeRule.onNodeWithTag("journal_cover_browse_library_button").assertIsDisplayed()
    val customise = composeRule.onNodeWithTag("journal_cover_customise_spine_button").assertIsDisplayed()

    composeRule.onNodeWithText("Choose from Gallery").assertIsDisplayed()
    composeRule.onNodeWithText("Minalog Covers").assertIsDisplayed()
    composeRule.onNodeWithText("Create or Customise").assertIsDisplayed()

    val galleryBounds = gallery.getUnclippedBoundsInRoot()
    val curatedBounds = curated.getUnclippedBoundsInRoot()
    val customiseBounds = customise.getUnclippedBoundsInRoot()

    assertTrue(
      "Choose from Gallery must appear above Minalog Covers",
      galleryBounds.bottom <= curatedBounds.top + (curatedBounds.top - galleryBounds.top),
    )
    assertTrue(
      "Choose from Gallery must appear strictly above Minalog Covers",
      galleryBounds.top < curatedBounds.top,
    )
    assertTrue(
      "Minalog Covers must appear strictly above Create or Customise",
      curatedBounds.top < customiseBounds.top,
    )
  }

  @Test
  fun `integrated spiral binding follows reference proportions`() {
    assertTrue(
      "Binding inset $BINDING_INSET_FRACTION must be within 10%..14%",
      BINDING_INSET_FRACTION in 0.10f..0.14f,
    )
    assertTrue(
      "Binding start $BINDING_START_Y_FRACTION must be ~30%",
      BINDING_START_Y_FRACTION in 0.25f..0.35f,
    )
    assertTrue(
      "Binding end $BINDING_END_Y_FRACTION must be within 80%..90%",
      BINDING_END_Y_FRACTION in 0.80f..0.90f,
    )
    assertTrue(BINDING_START_Y_FRACTION < BINDING_END_Y_FRACTION)
  }

  @Test
  fun `locked notebook overlay stacks vertical LOCKED letters without box badge`() {
    composeRule.setContent {
      MandMsTheme(themeMode = ThemeMode.LIGHT) {
        Box(modifier = Modifier.size(width = 140.dp, height = 200.dp)) {
          LockedNotebookOverlay(isLightCover = false, hasCoverImage = true)
        }
      }
    }
    val tops =
      listOf("L", "O", "C", "K", "E", "D").map { ch ->
        composeRule.onNodeWithText(ch).assertIsDisplayed().getUnclippedBoundsInRoot().top
      }
    assertTrue(
      "Vertical LOCKED letters must stack strictly top-to-bottom: $tops",
      tops.zipWithNext().all { (a, b) -> a < b },
    )
  }

  @Test
  fun `home date formatter works on API 21 compatible TimeZone overload`() {
    val tz = TimeZone.getTimeZone("UTC")
    val now = 1766419200000L // 2025-12-22T16:00:00Z
    val oneDayMs = 86_400_000L
    assertEquals("Today", HomeDateFormatter.formatRelativeDate(now, now, now, tz, Locale.UK))
    assertEquals(
      "Yesterday",
      HomeDateFormatter.formatRelativeDate(now - oneDayMs, now - oneDayMs, now, tz, Locale.UK),
    )
    val sameYearOlder = now - (30L * oneDayMs)
    assertEquals(
      "22 November",
      HomeDateFormatter.formatRelativeDate(sameYearOlder, sameYearOlder, now, tz, Locale.UK),
    )
    val prevYear = now - (400L * oneDayMs)
    assertEquals(
      "17 Nov 2024",
      HomeDateFormatter.formatRelativeDate(prevYear, prevYear, now, tz, Locale.UK),
    )
  }
}
