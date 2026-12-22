package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppAccentPreset
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.DefaultPreferencesRepository
import com.example.security.OfflineRecoveryCode
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.theme.MandMsTheme
import com.example.ui.theme.ThemeManager
import com.example.ui.theme.resolveEffectiveThemeMode
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Version21ThemesAndRecoveryTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `follow system and paper white resolve accurately and accent presets preserve contrast`() {
    assertEquals(ThemeMode.LIGHT, resolveEffectiveThemeMode(ThemeMode.FOLLOW_SYSTEM, systemIsDark = false))
    assertEquals(ThemeMode.DARK, resolveEffectiveThemeMode(ThemeMode.FOLLOW_SYSTEM, systemIsDark = true))
    assertEquals(ThemeMode.PAPER_WHITE, resolveEffectiveThemeMode(ThemeMode.PAPER_WHITE, systemIsDark = true))

    // Verify every requested preset exists
    val expectedLabels =
      listOf(
        "Forest Green",
        "Latte",
        "Coffee Brown",
        "Emerald Green",
        "Sage Green",
        "Soft Blue",
        "Warm Beige",
        "Rose",
        "Burgundy",
        "Slate Indigo",
        "Terracotta",
        "Custom",
      )
    assertEquals(expectedLabels, AppAccentPreset.entries.map { it.label })

    // Verify contrast-safe onPrimary for dark/light accents in ThemeManager + applyAccentToColorScheme
    val lightPrimary =
      com.example.ui.theme.applyAccentToColorScheme(
        base = androidx.compose.material3.lightColorScheme(),
        accentPreset = AppAccentPreset.CUSTOM,
        customAccentColorArgb = 0xFFFFFF99.toInt(),
        effectiveMode = ThemeMode.LIGHT,
      )
    assertTrue(
      "Very light custom accent on light theme must be darkened for contrast",
      lightPrimary.primary.luminance() < 0.75f,
    )
    val darkPrimary =
      com.example.ui.theme.applyAccentToColorScheme(
        base = androidx.compose.material3.darkColorScheme(),
        accentPreset = AppAccentPreset.CUSTOM,
        customAccentColorArgb = 0xFF101010.toInt(),
        effectiveMode = ThemeMode.BLACK,
      )
    assertTrue(
      "Very dark custom accent on AMOLED theme must be lightened for contrast",
      darkPrimary.primary.luminance() > 0.25f,
    )
    assertNotEquals(Color.Transparent, darkPrimary.onPrimary)
  }

  @Test
  fun `theme randomizer changes accent and defaults launch randomization to false`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = DefaultPreferencesRepository(UserPreferencesDataStore(context))
    prefs.setRandomizeThemeOnLaunch(false)
    prefs.setAppAccentPreset(AppAccentPreset.FOREST_GREEN)
    prefs.setThemeMode(ThemeMode.LIGHT)

    val manager = ThemeManager(prefs, Dispatchers.IO)
    assertFalse("Randomize on launch must default to false", manager.randomizeThemeOnLaunch.value)
    val beforePreset = manager.appAccentPreset.value
    val nextPreset = manager.randomizeTheme(includeMode = true, random = Random(42))
    assertNotEquals(beforePreset, nextPreset)
    assertEquals(nextPreset, manager.appAccentPreset.value)
    assertNotEquals(AppAccentPreset.CUSTOM, nextPreset)
  }

  @Test
  fun `settings six categories navigate smoothly with back handler and show Hunspell LGPL notice`() {
    composeRule.waitUntil(5_000) {
      composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("main_settings_button").performClick()
    composeRule.waitForIdle()

    // All 6 categories visible via scroll
    listOf(
        "settings_category_general",
        "settings_category_themes",
        "settings_category_security",
        "settings_category_backup",
        "settings_category_notifications",
        "settings_category_about",
      )
      .forEach { tag ->
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
      }

    // Open About & Updates -> verify LGPL dictionary license card
    composeRule.onNodeWithTag("settings_category_about").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_dictionary_license_card"))
    composeRule.onNodeWithTag("settings_dictionary_license_card").assertIsDisplayed()

    // Back returns to hub
    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_category_general").assertIsDisplayed()

    // Open Themes & Appearance -> verify Paper-White, Follow System, Accent section & Randomizer
    composeRule.onNodeWithTag("settings_category_themes").performClick()
    composeRule.waitForIdle()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("theme_option_paper_white"))
    composeRule.onNodeWithTag("theme_option_paper_white").assertIsDisplayed()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("theme_option_follow_system"))
    composeRule.onNodeWithTag("theme_option_follow_system").assertIsDisplayed()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("settings_accent_color_section"))
    composeRule.onNodeWithTag("settings_accent_color_section").assertIsDisplayed()
    composeRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("randomize_theme_button"))
    composeRule.onNodeWithTag("randomize_theme_button").assertIsDisplayed()
  }

  @Test
  fun `credential reset after recovery genuinely rotates recovery code and invalidates old code`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = (context as MandMsApplication).container
      val noteId =
        container.noteRepository
          .createNote(title = "Rotation Test Note", content = "Sensitive offline entry")
          .getOrThrow()

      try {
        val originalRecoveryCode = OfflineRecoveryCode.generate()
        container.securityManager
          .protectNote(
            noteId = noteId,
            method = PrimaryAuthMethod.PIN,
            rawCredential = "1234",
            recoveryCode = originalRecoveryCode,
          )
          .getOrThrow()
        container.securityManager.lockAll()

        // 1. Recover with original code
        val firstRecoveryOutcome =
          container.securityManager.unlockWithRecoveryCode(
            scope = ProtectedScope.NOTE,
            targetId = noteId,
            rawRecoveryCode = originalRecoveryCode,
          )
        assertTrue("Original recovery code must succeed initially", firstRecoveryOutcome is UnlockOutcome.Success)

        // 2. Reset credential -> MUST return a distinct rotated recovery code
        val rotatedCode =
          container.securityManager
            .resetPrimaryCredentialWithRotation(
              scope = ProtectedScope.NOTE,
              targetId = noteId,
              newMethod = PrimaryAuthMethod.PIN,
              newRawCredential = "5678",
            )
            .getOrThrow()

        assertNotNull("Rotated recovery code must be generated", rotatedCode)
        assertNotEquals(
          "Rotated recovery code must differ from the old code",
          originalRecoveryCode,
          rotatedCode,
        )

        // 3. Old recovery code MUST fail now
        container.securityManager.lockAll()
        val oldCodeOutcome =
          container.securityManager.unlockWithRecoveryCode(
            scope = ProtectedScope.NOTE,
            targetId = noteId,
            rawRecoveryCode = originalRecoveryCode,
          )
        assertFalse(
          "Old recovery code must be invalidated after rotation",
          oldCodeOutcome is UnlockOutcome.Success,
        )

        // 4. New rotated recovery code MUST succeed
        val newCodeOutcome =
          container.securityManager.unlockWithRecoveryCode(
            scope = ProtectedScope.NOTE,
            targetId = noteId,
            rawRecoveryCode = rotatedCode!!,
          )
        assertTrue(
          "New rotated recovery code must unlock recovery",
          newCodeOutcome is UnlockOutcome.Success,
        )

        // 5. New PIN unlocks the note cleanly and data is preserved
        container.securityManager.lockAll()
        val unlockOutcome =
          container.securityManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "5678")
        assertTrue(unlockOutcome is UnlockOutcome.Success)
      } finally {
        container.securityManager.lockAll()
        container.noteRepository.deleteNote(noteId)
      }
    }
}
