package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupJsonCodec
import com.example.backup.BackupPayloadData
import com.example.backup.BackupPreferencesPayload
import com.example.data.local.JournalEntity
import com.example.data.local.NoteEntity
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetInstanceConfig
import com.example.ui.components.CollapsibleAffirmationHeader
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CustomColorWheelDialog
import com.example.ui.components.RAINBOW_POP_SENTINEL_ARGB
import com.example.ui.components.TextColorCustomizerDialog
import com.example.ui.components.TextColorPaletteCatalog
import com.example.ui.components.formatHexColor
import com.example.ui.components.isRainbowPopColor
import com.example.ui.components.normalizeSolidTextColorArgb
import com.example.ui.components.parseHexColorArgb
import com.example.ui.journal.AutoListFormatter
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.NoteEditorUiState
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
class AdvancedTextColorCustomizationTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun curatedPalettes_haveUniqueNamesAndSwatches() {
    val palettes = TextColorPaletteCatalog.curatedPalettes
    assertTrue("Expected multiple named palettes", palettes.size >= 4)
    val names = palettes.map { it.name }
    assertEquals(names.size, names.distinct().size)
    palettes.forEach { palette ->
      assertTrue(palette.name.isNotBlank())
      assertTrue(palette.swatches.size >= 4)
      palette.swatches.forEach { swatch ->
        assertFalse(isRainbowPopColor(swatch.argb))
      }
    }
  }

  @Test
  fun hexParsingAndNormalization_avoidRainbowSentinelCollision() {
    val parsed = parseHexColorArgb("#2563C9")
    assertEquals(0xFF2563C9.toInt(), parsed)
    assertEquals("#2563C9", formatHexColor(parsed!!))
    assertNull(parseHexColorArgb("ZZZZZZ"))

    // 0xFF524250 has alpha 0xFF (opaque), distinct from Rainbow Pop sentinel (0x00524250)
    assertTrue(isRainbowPopColor(RAINBOW_POP_SENTINEL_ARGB))
    val solidSameRgb = normalizeSolidTextColorArgb(0x00524250)
    assertFalse(isRainbowPopColor(solidSameRgb))
    assertEquals(0xFF524250.toInt(), solidSameRgb)
  }

  @Test
  fun rainbowPop_isDeterministicSmoothContrastAdaptiveAndPreservesOffsets() {
    val text = "• Hello world"
    val darkPass1 = TextColorPaletteCatalog.buildRainbowPopAnnotatedString(text, isDarkBackground = true)
    val darkPass2 = TextColorPaletteCatalog.buildRainbowPopAnnotatedString(text, isDarkBackground = true)
    assertEquals(darkPass1.spanStyles.size, darkPass2.spanStyles.size)
    assertEquals(darkPass1.spanStyles, darkPass2.spanStyles)

    val lightPass = TextColorPaletteCatalog.buildRainbowPopAnnotatedString(text, isDarkBackground = false)
    assertNotEquals(
      darkPass1.spanStyles.first().item.color,
      lightPass.spanStyles.first().item.color,
    )

    // Smooth neighboring progression rather than identical flat color
    val c0 = TextColorPaletteCatalog.rainbowPopColorForCharIndex(0, isDarkBackground = false)
    val c1 = TextColorPaletteCatalog.rainbowPopColorForCharIndex(1, isDarkBackground = false)
    val c5 = TextColorPaletteCatalog.rainbowPopColorForCharIndex(5, isDarkBackground = false)
    assertNotEquals(c0, c1)
    assertNotEquals(c1, c5)

    // Widget Spannable preserves non-whitespace span coloring
    val span = TextColorPaletteCatalog.buildRainbowPopSpannable("Minalog", isDarkBackground = true)
    val spans = span.getSpans(0, span.length, ForegroundColorSpan::class.java)
    assertEquals(7, spans.size)

    // VisualTransformation composes safely over AutoListFormatter offsets
    val vt =
      TextColorPaletteCatalog.rainbowPopVisualTransformation(
        base = AutoListFormatter.visualTransformation(markerColor = androidx.compose.ui.graphics.Color.Black),
        isDarkBackground = false,
      )
    val transformed = vt.filter(AnnotatedString("- First item"))
    assertTrue(transformed.text.text.contains("First item"))
    assertEquals(0, transformed.offsetMapping.originalToTransformed(0))
  }

  @Test
  fun coverContrastHelper_neverRequestsAutoOverwriteForRainbowPop() {
    val darkBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.rgb(12, 16, 20))
    }
    val lightBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.rgb(248, 245, 240))
    }

    val onDark = CoverContrastHelper.analyzeBitmap(darkBmp, RAINBOW_POP_SENTINEL_ARGB)
    val onLight = CoverContrastHelper.analyzeBitmap(lightBmp, RAINBOW_POP_SENTINEL_ARGB)
    assertFalse(onDark.needsAdjustment)
    assertFalse(onLight.needsAdjustment)
  }

  @Test
  fun textColorCustomizerDialog_supportsRainbowPopAndSavedCustomColors() {
    var appliedColor: Int? = null
    val saved = mutableListOf(0xFF2563C9.toInt())

    composeTestRule.setContent {
      MandMsTheme {
        TextColorCustomizerDialog(
          title = "Adjust text colour",
          currentTextColorArgb = null,
          coverPath = null,
          previewText = "Calm evening notes",
          savedCustomColors = saved,
          onApplyColor = { appliedColor = it },
          onSaveCustomColor = { if (!saved.contains(it)) saved.add(0, it) },
          onDismiss = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    // Select Rainbow Pop and apply
    composeTestRule.onNodeWithTag("rainbow_pop_option").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("text_color_apply_button").performClick()
    assertEquals(RAINBOW_POP_SENTINEL_ARGB, appliedColor)
  }

  @Test
  fun customColorWheelDialog_supportsHexEntryConfirmAndCancel() {
    var confirmedColor: Int? = null
    var dismissed = false

    composeTestRule.setContent {
      MandMsTheme {
        CustomColorWheelDialog(
          initialColorArgb = 0xFF000000.toInt(),
          coverPath = null,
          previewText = "Sample preview",
          onConfirm = { confirmedColor = it },
          onDismiss = { dismissed = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("custom_color_wheel").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_color_hex_input").performScrollTo().performTextReplacement("#0E6B4E")
    composeTestRule.onNodeWithTag("custom_color_confirm_button").performClick()
    assertEquals(0xFF0E6B4E.toInt(), confirmedColor)

    composeTestRule.onNodeWithTag("custom_color_cancel_button").performClick()
    assertTrue(dismissed)
  }

  @Test
  fun noteEditorAndAffirmationHeader_exposeAdjustTextColourEvenWithoutCover() {
    composeTestRule.setContent {
      MandMsTheme {
        NoteEditorScreen(
          uiState =
            NoteEditorUiState(
              noteId = 5L,
              title = "Calm evening",
              content = "Smooth thoughts",
              isLoaded = true,
              textColorArgb = RAINBOW_POP_SENTINEL_ARGB,
            ),
          onTitleChange = {},
          onContentChange = {},
          onToggleFavourite = {},
          onToggleDailyAffirmation = {},
          onSetAsCurrentDailyAffirmation = {},
          onDeleteNote = {},
          onFlushSaveAsync = {},
          onNavigateBack = {},
          onErrorDismissed = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("editor_more_button").performClick()
    composeTestRule.onNodeWithText("Adjust text colour").assertIsDisplayed()
  }

  @Test
  fun collapsibleAffirmationHeader_opensAdjustTextColourFromMenu() {
    var adjustClicked = false
    composeTestRule.setContent {
      MandMsTheme {
        CollapsibleAffirmationHeader(
          affirmation =
            NoteEntity(
              id = 9L,
              content = "I trust my own steady rhythm.",
              isDailyAffirmation = true,
              textColorArgb = RAINBOW_POP_SENTINEL_ARGB,
            ),
          subtitle = "Daily affirmation",
          collapsed = false,
          headerCoverPath = null,
          headerTextColorArgb = null,
          onToggleCollapse = {},
          onToggleFavourite = {},
          onShuffle = {},
          onOpenAffirmation = {},
          onOpenAffirmationsScreen = {},
          onPickCover = {},
          onRemoveCover = {},
          onAdjustTextColor = { adjustClicked = true },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("affirmation_header_more_button").performClick()
    composeTestRule.onNodeWithTag("affirmation_header_text_color_menu_item").performClick()
    assertTrue(adjustClicked)
  }

  @Test
  fun dataStoreAndBackupJsonCodec_persistCustomColorsAndRainbowPopAcrossRestart() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = UserPreferencesDataStore(context)

    store.setSavedCustomTextColors(emptyList())
    store.addSavedCustomTextColor(0xFF0E6B4E.toInt())
    store.addSavedCustomTextColor(0xFF2563C9.toInt())
    assertEquals(listOf(0xFF2563C9.toInt(), 0xFF0E6B4E.toInt()), store.savedCustomTextColors.first())

    store.removeSavedCustomTextColor(0xFF0E6B4E.toInt())
    assertEquals(listOf(0xFF2563C9.toInt()), store.savedCustomTextColors.first())

    val payload =
      BackupPayloadData(
        notes =
          listOf(
            NoteEntity(
              id = 1L,
              title = "Rainbow Note",
              content = "Expressive words",
              textColorArgb = RAINBOW_POP_SENTINEL_ARGB,
              wallpaperPath = "asset://covers/c1_cover_01.jpg",
            )
          ),
        journals =
          listOf(
            JournalEntity(
              id = 2L,
              title = "Gold Journal",
              coverImagePath = "asset://covers/c1_cover_02.jpg",
              textColorArgb = 0xFFD6AE60.toInt(),
              createdAt = 10L,
              updatedAt = 20L,
            )
          ),
        pages = emptyList(),
        audioAttachments = emptyList(),
        protectedRecords = emptyList(),
        preferences =
          BackupPreferencesPayload(
            themeMode = "LIGHT",
            appFontFamily = "SERIF",
            transparentWallpaperFileName = null,
            transparentWallpaperVersion = 0L,
            selectedAffirmationId = null,
            lastOpenedJournalId = null,
            journalLibraryViewMode = "LIST",
            widgetDefaultsColorPreset = WidgetColorPreset.RAINBOW_POP.name,
            widgetDefaultsCustomColorArgb = -1,
            widgetDefaultsTextSizeSp = 17f,
            widgetDefaultsFontFamily = "SERIF",
            widgetDefaultsLayoutPreset = "DEFAULT",
            widgetDefaultsAppearanceMode = "NO_BACKGROUND",
            savedCustomTextColorsHex = listOf("#2563C9", "#0E6B4E"),
            affirmationHeaderTextColorArgb = RAINBOW_POP_SENTINEL_ARGB,
            affirmationHeaderCoverAssetUri = "asset://covers/c1_cover_03.jpg",
          ),
        coverFileMapByJournalId = emptyMap(),
        audioFileMapByAttachmentId = emptyMap(),
        wallpaperArchivePath = null,
      )

    val json = BackupJsonCodec.encodePayload(payload, emptyMap())
    val decoded = BackupJsonCodec.decodePayload(json).payload

    assertEquals(RAINBOW_POP_SENTINEL_ARGB, decoded.notes.single().textColorArgb)
    assertEquals("asset://covers/c1_cover_01.jpg", decoded.notes.single().wallpaperPath)
    assertEquals(0xFFD6AE60.toInt(), decoded.journals.single().textColorArgb)
    assertEquals("asset://covers/c1_cover_02.jpg", decoded.journals.single().coverImagePath)
    assertEquals(listOf("#2563C9", "#0E6B4E"), decoded.preferences.savedCustomTextColorsHex)
    assertEquals(RAINBOW_POP_SENTINEL_ARGB, decoded.preferences.affirmationHeaderTextColorArgb)
    assertEquals("asset://covers/c1_cover_03.jpg", decoded.preferences.affirmationHeaderCoverAssetUri)
    assertEquals(WidgetColorPreset.RAINBOW_POP.name, decoded.preferences.widgetDefaultsColorPreset)

    val widgetDefault = WidgetDefaultsConfig(colorPreset = WidgetColorPreset.RAINBOW_POP)
    val widgetInstance = WidgetInstanceConfig(colorPreset = WidgetColorPreset.RAINBOW_POP)
    assertEquals(RAINBOW_POP_SENTINEL_ARGB, widgetDefault.effectiveTextColorArgb)
    assertEquals(RAINBOW_POP_SENTINEL_ARGB, widgetInstance.effectiveTextColorArgb)
  }
}
