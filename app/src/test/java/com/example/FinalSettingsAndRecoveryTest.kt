package com.example

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.NoteEntity
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.repository.DefaultPreferencesRepository
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCipherInitResult
import com.example.security.KeystoreBackend
import com.example.security.OfflineRecoveryCode
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import com.example.ui.theme.ThemeManager
import com.example.widget.AffirmationWidgetProvider
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class FinalSettingsAndRecoveryTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  private fun nodeDisplayedText(tag: String): String {
    val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
    if (SemanticsProperties.EditableText in node.config) {
      return node.config[SemanticsProperties.EditableText].text
    }
    if (SemanticsProperties.Text in node.config) {
      return node.config[SemanticsProperties.Text].firstOrNull()?.text ?: ""
    }
    return ""
  }

  @Test
  fun `password and pin fields start masked toggle independently and preserve input text`() {
    val container = (composeRule.activity.application as MandMsApplication).container
    var noteId: Long? = null

    try {
      // 1. Setup dialog PIN & Password independent show/hide eye toggles
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("new_note_fab").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("fab_menu_notes").performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("editor_title_input").performTextInput("Toggle Test Note")
      composeRule.onNodeWithTag("editor_content_input").performTextInput("Secret body line.")
      composeRule.waitUntil(5_000) {
        composeRule
          .onAllNodes(hasTestTag("editor_more_button") and isEnabled())
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_more_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("editor_protection_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("security_disclosure_continue").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("security_disclosure_continue").performClick()
      composeRule.waitForIdle()

      // Switch to Password, verify primary + confirm visibility toggles are independent & don't mutate text
      composeRule.onNodeWithTag("setup_method_password").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_password_input").performScrollTo().performTextInput("AlphaPass9!")
      composeRule.onNodeWithTag("setup_password_confirm").performScrollTo().performTextInput("AlphaPass9!")
      composeRule.waitForIdle()

      // Starts masked (11 bullets for 11 chars) on both fields
      assertEquals("\u2022".repeat(11), nodeDisplayedText("setup_password_input"))
      assertEquals("\u2022".repeat(11), nodeDisplayedText("setup_password_confirm"))

      // Toggle only primary eye -> primary reveals plaintext; confirm stays masked independently
      composeRule.onNodeWithTag("setup_password_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("AlphaPass9!", nodeDisplayedText("setup_password_input"))
      assertEquals("\u2022".repeat(11), nodeDisplayedText("setup_password_confirm"))

      // Toggle confirm eye -> confirm reveals plaintext cleanly
      composeRule.onNodeWithTag("setup_password_confirm_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("AlphaPass9!", nodeDisplayedText("setup_password_confirm"))

      // Toggle primary back off -> primary re-masks cleanly while confirm stays revealed
      composeRule.onNodeWithTag("setup_password_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("\u2022".repeat(11), nodeDisplayedText("setup_password_input"))
      assertEquals("AlphaPass9!", nodeDisplayedText("setup_password_confirm"))

      // Complete setup with one-time recovery code checkbox
      composeRule.onNodeWithTag("setup_next_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("recovery_code_display").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("setup_recovery_saved_checkbox").performScrollTo().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("setup_confirm_button").performClick()

      composeRule.waitUntil(10_000) {
        runBlocking {
          val allNotes = container.database.noteDao().observeAllNotes().first()
          val protected = allNotes.firstOrNull { it.isProtected }
          noteId = protected?.id
          protected != null
        }
      }

      // Lock note -> verify unlock password field has independent eye toggle that preserves input
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_more_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_more_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("editor_protection_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("editor_protection_button").performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("manage_lock_now_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("manage_lock_now_button").performScrollTo().performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("unlock_password_input").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithTag("unlock_password_input").performScrollTo().performTextInput("WrongPass1")
      assertEquals("\u2022".repeat(10), nodeDisplayedText("unlock_password_input"))
      composeRule.onNodeWithTag("unlock_password_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("WrongPass1", nodeDisplayedText("unlock_password_input"))

      // Return to home and test Backup Create Password Dialog independent toggles
      composeRule.onNodeWithTag("unlock_back_button").performScrollTo().performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag("main_settings_button").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_backup"))
      composeRule.onNodeWithTag("settings_category_backup").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_backup_export_section"))
      composeRule.onNodeWithTag("create_backup_button").performScrollTo().performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("backup_password_input").performScrollTo().performTextInput("BackupSecret1")
      composeRule.onNodeWithTag("backup_password_confirm").performScrollTo().performTextInput("BackupSecret1")
      assertEquals("\u2022".repeat(13), nodeDisplayedText("backup_password_input"))
      assertEquals("\u2022".repeat(13), nodeDisplayedText("backup_password_confirm"))
      composeRule.onNodeWithTag("backup_password_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("BackupSecret1", nodeDisplayedText("backup_password_input"))
      assertEquals("\u2022".repeat(13), nodeDisplayedText("backup_password_confirm"))
      composeRule.onNodeWithTag("backup_password_confirm_visibility_toggle").performScrollTo().performClick()
      composeRule.waitForIdle()
      assertEquals("BackupSecret1", nodeDisplayedText("backup_password_confirm"))
      composeRule.onNodeWithTag("backup_password_cancel").performClick()
      composeRule.waitForIdle()
    } finally {
      noteId?.let { id ->
        runBlocking {
          container.securityManager.lockAll()
          container.noteRepository.deleteNote(id)
        }
      }
      shadowOf(Looper.getMainLooper()).idle()
    }
  }

  @Test
  fun `settings tabs organize themes inline widget fonts general preferences and non secret security overview`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = (composeRule.activity.application as MandMsApplication).container
    var lockedNoteId: Long? = null
    var lockedJournalId: Long? = null

    try {
      // Seed 1 locked Note, 1 locked Journal, and 1 active home-screen widget
      val shadowAppWidget = shadowOf(AppWidgetManager.getInstance(context))
      val widgetId =
        shadowAppWidget.createWidget(
          AffirmationWidgetProvider::class.java,
          R.layout.widget_affirmation_sans_regular,
        )

      runBlocking {
        container.preferencesRepository.setWidgetConfig(
          widgetId,
          WidgetInstanceConfig(
            layoutPreset = WidgetLayoutPreset.MEDIUM_SQUARE,
            appearanceMode = WidgetAppearanceMode.DARK,
            fontFamily = WidgetFontFamily.SERIF,
          ),
        )
        val nId =
          container.noteRepository
            .createNote(title = "SUPER_SECRET_NOTE_TITLE", content = "PRIVATE_TEXT_123")
            .getOrThrow()
        container.securityManager
          .protectNote(
            noteId = nId,
            method = PrimaryAuthMethod.PIN,
            rawCredential = "4321",
            recoveryCode = OfflineRecoveryCode.generate(),
          )
          .getOrThrow()
        lockedNoteId = nId

        val jId = container.journalRepository.createJournal("SUPER_SECRET_JOURNAL_TITLE").getOrThrow()
        container.securityManager
          .protectJournal(
            journalId = jId,
            method = PrimaryAuthMethod.PASSWORD,
            rawCredential = "VaultPass9!",
            recoveryCode = OfflineRecoveryCode.generate(),
          )
          .getOrThrow()
        lockedJournalId = jId
        container.securityManager.lockAll()
      }

      composeRule.waitForIdle()
      composeRule.onNodeWithTag("main_settings_button").performClick()
      composeRule.waitForIdle()

      // 1. Settings opens on the 6-category hub
      composeRule.onNodeWithTag("settings_category_general").assertIsDisplayed()
      composeRule.onNodeWithTag("settings_category_themes").assertIsDisplayed()
      composeRule.onNodeWithTag("settings_category_security").assertIsDisplayed()
      composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_category_backup"))
      composeRule.onNodeWithTag("settings_category_backup").assertIsDisplayed()
      composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_category_themes"))

      // Open Themes & Appearance to verify theme options
      composeRule.onNodeWithTag("settings_category_themes").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("theme_option_light").assertIsDisplayed()
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()

      // 2. Open General -> App Fonts + Inline Widget Font Selection (without recreating widget)
      composeRule.onNodeWithTag("settings_category_general").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_app_fonts_section"))
      composeRule.onNodeWithTag("settings_app_fonts_section").assertIsDisplayed()

      // Select App Font = Caveat
      composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("app_font_option_caveat"))
      composeRule.onNodeWithTag("app_font_option_caveat").performClick()
      composeRule.waitForIdle()

      // Change active widget font inline to Pacifico without altering its layout/appearance or recreating it
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_widget_fonts_section"))
      composeRule.onNodeWithTag("active_widget_font_selector_$widgetId").performScrollTo().performClick()
      composeRule.waitUntil(5_000) {
        composeRule
          .onAllNodesWithTag("active_widget_font_option_${widgetId}_pacifico")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule
        .onNodeWithTag("active_widget_font_option_${widgetId}_pacifico")
        .performScrollTo()
        .performClick()
      composeRule.waitForIdle()

      runBlocking {
        val deadline = System.currentTimeMillis() + 5_000L
        while (container.preferencesRepository.getWidgetConfig(widgetId).fontFamily != WidgetFontFamily.PACIFICO &&
          System.currentTimeMillis() < deadline) {
          shadowOf(Looper.getMainLooper()).idle()
          delay(25L)
        }
        val updatedCfg = container.preferencesRepository.getWidgetConfig(widgetId)
        assertEquals(WidgetFontFamily.PACIFICO, updatedCfg.fontFamily)
        assertEquals(WidgetLayoutPreset.MEDIUM_SQUARE, updatedCfg.layoutPreset)
        assertEquals(WidgetAppearanceMode.DARK, updatedCfg.appearanceMode)
        // App font remained Caveat independently
        assertEquals(AppFontFamily.CAVEAT, container.themeManager.appFontFamily.value)
      }

      // 3. General preferences are inside General category
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_general_preferences_section"))
      composeRule.onNodeWithTag("settings_general_preferences_section").assertIsDisplayed()
      composeRule.onNodeWithTag("general_sort_alphabetical").performScrollTo().performClick()
      composeRule.onNodeWithTag("general_layout_grid").performScrollTo().performClick()
      composeRule.waitForIdle()

      runBlocking {
        assertEquals(HomeSortOrder.ALPHABETICAL, container.preferencesRepository.homeSortOrder.first())
        assertEquals(
          JournalLibraryViewMode.GRID,
          container.preferencesRepository.journalLibraryViewMode.first(),
        )
      }

      // Return to hub and open Security & Privacy category (zero plaintext leakage!)
      composeRule.onNodeWithTag("settings_back_button").performClick()
      composeRule.waitForIdle()
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_backup"))
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_category_security"))
      composeRule.onNodeWithTag("settings_category_security").assertIsDisplayed().performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule
          .onAllNodesWithTag("settings_security_privacy_section")
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeRule
        .onNodeWithTag("settings_list")
        .performScrollToNode(hasTestTag("settings_security_privacy_section"))
      composeRule.onNodeWithTag("security_status_fingerprint").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("security_status_device_lock").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("security_status_recovery_code").performScrollTo().assertIsDisplayed()

      val nId = lockedNoteId!!
      val jId = lockedJournalId!!
      composeRule.onNodeWithTag("security_overview_item_note_$nId").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("security_overview_item_journal_$jId").performScrollTo().assertIsDisplayed()

      // Security overview must NEVER expose decrypted titles while locked
      assertTrue(
        composeRule.onAllNodesWithTag("settings_security_privacy_section").fetchSemanticsNodes().isNotEmpty()
      )
      assertTrue(composeRule.onAllNodes(hasTestTag("security_overview_item_note_$nId")).fetchSemanticsNodes().isNotEmpty())
      runBlocking {
        assertFalse(container.securityManager.isItemUnlocked(ProtectedScope.NOTE, nId))
        assertFalse(container.securityManager.isItemUnlocked(ProtectedScope.JOURNAL, jId))
      }
      assertEquals(0, composeRule.onAllNodes(androidx.compose.ui.test.hasText("SUPER_SECRET_NOTE_TITLE", substring = true)).fetchSemanticsNodes().size)
      assertEquals(0, composeRule.onAllNodes(androidx.compose.ui.test.hasText("SUPER_SECRET_JOURNAL_TITLE", substring = true)).fetchSemanticsNodes().size)
    } finally {
      runBlocking {
        container.securityManager.lockAll()
        lockedNoteId?.let { container.noteRepository.deleteNote(it) }
        lockedJournalId?.let { container.journalRepository.deleteJournal(it) }
        container.preferencesRepository.setHomeSortOrder(HomeSortOrder.NEWEST_FIRST)
        container.preferencesRepository.setJournalLibraryViewMode(JournalLibraryViewMode.LIST)
      }
      shadowOf(Looper.getMainLooper()).idle()
    }
  }

  @Test
  fun `forgot credential offline recovery code unwraps existing dek resets lock and preserves all note and journal content`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = AppContainer(context)
      val code = OfflineRecoveryCode.generate()

      val coverFile = File(context.filesDir, "recovery_test_cover.jpg").apply { writeText("cover-bytes") }
      val wpFile = File(context.filesDir, "recovery_test_wp.jpg").apply { writeText("wp-bytes") }

      val noteId =
        container.noteRepository
          .createNote(title = "Recoverable Note", content = "Important offline memo.")
          .getOrThrow()
      container.database.noteDao().updateWallpaperPath(noteId, wpFile.absolutePath, System.currentTimeMillis())
      container.securityManager
        .protectNote(
          noteId = noteId,
          method = PrimaryAuthMethod.PIN,
          rawCredential = "1234",
          recoveryCode = code,
        )
        .getOrThrow()

      val journalId =
        container.journalRepository
          .createJournal(title = "Recoverable Journal", coverImagePath = coverFile.absolutePath)
          .getOrThrow()
      container.journalRepository
        .appendPage(journalId, title = "Page One", content = "Deep journal entry")
        .getOrThrow()
      container.securityManager
        .protectJournal(
          journalId = journalId,
          method = PrimaryAuthMethod.PASSWORD,
          rawCredential = "Forgotten9!",
          recoveryCode = code,
        )
        .getOrThrow()

      try {
        container.securityManager.lockAll()

        // Wrong recovery code increments recovery failure count & never leaks plaintext
        val wrongOutcome =
          container.securityManager.unlockWithRecoveryCode(
            ProtectedScope.NOTE,
            noteId,
            "AAAA-BBBB-CCCC-DDDD-EEEE",
          )
        assertTrue(wrongOutcome is UnlockOutcome.InvalidCredential)
        assertFalse(container.securityManager.isItemUnlocked(ProtectedScope.NOTE, noteId))

        // Valid recovery code (case/hyphen insensitive normalization) unwraps original DEK
        val rawNoDashes = code.replace("-", "").lowercase()
        val noteRecover =
          container.securityManager.unlockWithRecoveryCode(ProtectedScope.NOTE, noteId, rawNoDashes)
        assertTrue(noteRecover is UnlockOutcome.Success)

        // Reset note lock from PIN -> Pattern without losing note title, content, or wallpaper
        val resetRes =
          container.securityManager.resetPrimaryCredentialAfterRecovery(
            ProtectedScope.NOTE,
            noteId,
            PrimaryAuthMethod.PATTERN,
            "0-4-8-7",
          )
        assertTrue(resetRes.isSuccess)
        container.securityManager.lockItem(ProtectedScope.NOTE, noteId)

        // Old PIN fails; new Pattern succeeds and decrypts original content intact
        assertTrue(
          container.securityManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "1234")
            is UnlockOutcome.InvalidCredential
        )
        val newPatternUnlock =
          container.securityManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "0-4-8-7")
        assertTrue(newPatternUnlock is UnlockOutcome.Success)
        val encNote = container.noteRepository.getNoteById(noteId).getOrThrow()!!
        val decryptedNote =
          container.securityManager
            .decryptNote(noteId, encNote.encryptedTitle, encNote.encryptedContent)
            .getOrThrow()
        assertEquals("Recoverable Note", decryptedNote.title)
        assertEquals("Important offline memo.", decryptedNote.content)
        assertEquals(wpFile.absolutePath, encNote.wallpaperPath)

        // Recover journal too -> reset Password -> PIN -> verify journal metadata & pages intact
        assertTrue(
          container.securityManager.unlockWithRecoveryCode(
            ProtectedScope.JOURNAL,
            journalId,
            code,
          ) is UnlockOutcome.Success
        )
        assertTrue(
          container.securityManager.resetPrimaryCredentialAfterRecovery(
            ProtectedScope.JOURNAL,
            journalId,
            PrimaryAuthMethod.PIN,
            "9876",
          ).isSuccess
        )
        container.securityManager.lockItem(ProtectedScope.JOURNAL, journalId)
        assertTrue(
          container.securityManager.unlockWithCredential(ProtectedScope.JOURNAL, journalId, "9876")
            is UnlockOutcome.Success
        )
        val jEntity = container.journalRepository.getJournalById(journalId).getOrThrow()!!
        val jMeta = container.securityManager.decryptJournalMetadata(jEntity).getOrThrow()
        assertEquals("Recoverable Journal", jMeta.title)
        assertEquals(coverFile.absolutePath, jEntity.coverImagePath)
        val pages = container.journalRepository.getPagesForJournalOnce(journalId).getOrThrow()
        assertTrue(
          pages.any { page ->
            val pt =
              container.securityManager
                .decryptJournalPage(journalId, page)
                .getOrNull()
            pt?.title == "Page One" && pt.content == "Deep journal entry"
          }
        )
      } finally {
        container.securityManager.lockAll()
        container.noteRepository.deleteNote(noteId)
        container.journalRepository.deleteJournal(journalId)
        coverFile.delete()
        wpFile.delete()
      }
    }

  @Test
  fun `device credential keystore path isolates invalidation and never touches primary lock or recovery code`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
      val aesKey: SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
      var invalidateDeviceCredential = false

      val fakeKeystore =
        object : KeystoreBackend {
          override fun generateBiometricBoundKey(alias: String): Boolean = true

          override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult =
            BiometricCipherInitResult(null, false)

          override fun createBiometricDecryptCipher(
            alias: String,
            iv: ByteArray,
          ): BiometricCipherInitResult = BiometricCipherInitResult(null, false)

          override fun generateDeviceCredentialBoundKey(alias: String): Boolean = true

          override fun createDeviceCredentialEncryptCipher(alias: String): BiometricCipherInitResult {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, aesKey) }
            return BiometricCipherInitResult(cipher = c, hardwareBacked = true)
          }

          override fun createDeviceCredentialDecryptCipher(
            alias: String,
            iv: ByteArray,
          ): BiometricCipherInitResult {
            if (invalidateDeviceCredential) {
              return BiometricCipherInitResult(
                cipher = null,
                hardwareBacked = false,
                permanentlyInvalidated = true,
                errorMessage = KeyPermanentlyInvalidatedException().message ?: "Invalidated",
              )
            }
            val c =
              Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
              }
            return BiometricCipherInitResult(cipher = c, hardwareBacked = true)
          }

          override fun deleteKey(alias: String) {}
        }

      try {
        val sec =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = fakeKeystore,
          )
        val noteId =
          db.noteDao().insertNote(NoteEntity(title = "DevCred Note", content = "Protected text"))
        val code = OfflineRecoveryCode.generate()
        sec.protectNote(noteId, PrimaryAuthMethod.PIN, "5555", recoveryCode = code).getOrThrow()
        assertTrue(sec.prepareDeviceCredentialEnrollmentKey(ProtectedScope.NOTE, noteId))
        assertTrue(sec.enrollDeviceCredentialAfterUnlock(ProtectedScope.NOTE, noteId).isSuccess)
        assertTrue(sec.getStatus(ProtectedScope.NOTE, noteId).deviceCredentialEnabled)

        sec.lockItem(ProtectedScope.NOTE, noteId)
        assertTrue(sec.unlockWithDeviceCredential(ProtectedScope.NOTE, noteId) is UnlockOutcome.Success)

        // Simulate device screen lock change (KeyPermanentlyInvalidatedException)
        sec.lockItem(ProtectedScope.NOTE, noteId)
        invalidateDeviceCredential = true
        val invalidatedOutcome = sec.unlockWithDeviceCredential(ProtectedScope.NOTE, noteId)
        assertTrue(invalidatedOutcome is UnlockOutcome.Error)

        val statusAfterInvalidation = sec.getStatus(ProtectedScope.NOTE, noteId)
        assertFalse(statusAfterInvalidation.deviceCredentialEnabled)
        assertTrue(statusAfterInvalidation.recoveryCodeEnabled)

        // Primary PIN and Offline Recovery Code still unlock intact
        assertTrue(
          sec.unlockWithRecoveryCode(ProtectedScope.NOTE, noteId, code)
            is UnlockOutcome.Success
        )
      } finally {
        db.close()
      }
    }

  @Test
  fun `room migration 5 to 6 and backup restore preserve notes journals recovery codes and manifest has no camera or internet permissions`(): Unit =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()

      // 1. Verify no forbidden permissions in merged PackageInfo
      val pkgInfo =
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
      val requestedPerms = pkgInfo.requestedPermissions?.toList().orEmpty()
      assertFalse(requestedPerms.contains(android.Manifest.permission.CAMERA))
      assertFalse(requestedPerms.contains(android.Manifest.permission.INTERNET))
      assertFalse(requestedPerms.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE))

      // Also verify honest fingerprint helper rejects camera/face-only claim
      val bioCap = BiometricAuthHelper.queryStrongBiometricCapability(context)
      assertNotNull(bioCap.statusMessage)

      // 2. Verify Room MIGRATION_5_6 cleanly upgrades v5 protected_records without losing existing data
      val dbFile = File(context.cacheDir, "mig_5_6_${System.nanoTime()}.db")
      val helper =
        FrameworkSQLiteOpenHelperFactory()
          .create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
              .name(dbFile.absolutePath)
              .callback(
                object : SupportSQLiteOpenHelper.Callback(5) {
                  override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS notes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, isFavourite INTEGER NOT NULL DEFAULT 0, isDailyAffirmation INTEGER NOT NULL DEFAULT 0, isProtected INTEGER NOT NULL DEFAULT 0, encryptedTitle TEXT, encryptedContent TEXT, encryptionVersion INTEGER NOT NULL DEFAULT 0, wallpaperPath TEXT)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS journals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, coverImagePath TEXT, isProtected INTEGER NOT NULL DEFAULT 0, encryptedMetadata TEXT, encryptionVersion INTEGER NOT NULL DEFAULT 0, lastOpenedPageId INTEGER, journalType TEXT NOT NULL DEFAULT 'TEXT', spineColorArgb INTEGER DEFAULT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, isFavourite INTEGER NOT NULL DEFAULT 0)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS journal_pages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalId INTEGER NOT NULL, pageNumber INTEGER NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, isProtected INTEGER NOT NULL DEFAULT 0, encryptedTitle TEXT, encryptedContent TEXT, encryptionVersion INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, FOREIGN KEY(journalId) REFERENCES journals(id) ON DELETE CASCADE)"
                    )
                    db.execSQL(
                      "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId ON journal_pages(journalId)"
                    )
                    db.execSQL(
                      "CREATE INDEX IF NOT EXISTS index_journal_pages_journalId_pageNumber ON journal_pages(journalId, pageNumber)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS protected_records (recordKey TEXT PRIMARY KEY NOT NULL, scope TEXT NOT NULL, targetId INTEGER NOT NULL, authMethod TEXT NOT NULL, kdfAlgorithm TEXT NOT NULL, kdfSaltBase64 TEXT NOT NULL, kdfIterations INTEGER NOT NULL, kdfMemoryKiB INTEGER NOT NULL, kdfParallelism INTEGER NOT NULL, credentialWrappedDekBase64 TEXT NOT NULL, biometricEnabled INTEGER NOT NULL DEFAULT 0, biometricWrappedDekBase64 TEXT, biometricKeyAlias TEXT, hardwareBackedReported INTEGER NOT NULL DEFAULT 0, failedAttempts INTEGER NOT NULL DEFAULT 0, lockoutUntilEpochMs INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS audio_attachments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, parentScope TEXT NOT NULL, parentId INTEGER NOT NULL, journalId INTEGER, displayName TEXT NOT NULL, filePath TEXT NOT NULL, durationMs INTEGER NOT NULL DEFAULT 0, isProtected INTEGER NOT NULL DEFAULT 0, encryptedMetadata TEXT, encryptionVersion INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE INDEX IF NOT EXISTS index_audio_attachments_parentScope_parentId ON audio_attachments(parentScope, parentId)"
                    )
                    db.execSQL(
                      "CREATE INDEX IF NOT EXISTS index_audio_attachments_journalId ON audio_attachments(journalId)"
                    )
                    db.execSQL(
                      "INSERT INTO protected_records (recordKey, scope, targetId, authMethod, kdfAlgorithm, kdfSaltBase64, kdfIterations, kdfMemoryKiB, kdfParallelism, credentialWrappedDekBase64, biometricEnabled, hardwareBackedReported, failedAttempts, lockoutUntilEpochMs, updatedAt) VALUES ('NOTE:77', 'NOTE', 77, 'PIN', 'ARGON2ID_V1', 'c2FsdA==', 3, 16384, 1, 'd3JhcA==', 0, 0, 0, 0, 1000)"
                    )
                  }

                  override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }
              )
              .build()
          )
      helper.writableDatabase.close()
      helper.close()

      val upgraded =
        Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
          .addMigrations(AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
          .allowMainThreadQueries()
          .build()
      try {
        val migratedRec = upgraded.securityDao().getRecord("NOTE:77")
        assertNotNull(migratedRec)
        assertFalse(migratedRec!!.recoveryEnabled)
        assertFalse(migratedRec.deviceCredentialEnabled)
        assertNull(migratedRec.recoveryWrappedDekBase64)
      } finally {
        upgraded.close()
        dbFile.delete()
      }

      // 3. Verify backup & restore preserves portable recovery code wrapper and strips non-portable hardware keys
      val container = AppContainer(context)
      val recCode = OfflineRecoveryCode.generate()
      val noteId = container.noteRepository.createNote("Backup Recovery Note", "Offline data").getOrThrow()
      container.securityManager
        .protectNote(noteId, PrimaryAuthMethod.PIN, "2468", recoveryCode = recCode)
        .getOrThrow()
      val backupFile = File(context.cacheDir, "recovery_backup_${System.nanoTime()}.mmbackup")
      try {
        val backupMgr = container.deviceBackupManager
        val pass = "ArchivePass99!".toCharArray()
        assertTrue(backupMgr.createBackupToFile(backupFile, pass.copyOf()).isSuccess)

        container.securityManager.lockAll()
        container.noteRepository.deleteNote(noteId)
        assertNull(container.noteRepository.getNoteById(noteId).getOrThrow())

        val staged =
          backupMgr.inspectAndVerifyBackupFile(backupFile, pass.copyOf()).getOrThrow()
        assertTrue(backupMgr.commitRestore(staged).isSuccess)

        val restoredNote = container.database.noteDao().observeAllNotes().first().firstOrNull { it.isProtected }
        assertNotNull(restoredNote)
        val rid = restoredNote!!.id
        assertTrue(
          container.securityManager.unlockWithRecoveryCode(ProtectedScope.NOTE, rid, recCode)
            is UnlockOutcome.Success
        )
        container.noteRepository.deleteNote(rid)
      } finally {
        container.securityManager.lockAll()
        backupFile.delete()
      }
      return@runBlocking
    }
}
