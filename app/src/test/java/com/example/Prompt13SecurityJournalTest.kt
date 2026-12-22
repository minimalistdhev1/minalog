package com.example

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.NoteFilter
import com.example.data.repository.RoomJournalRepository
import com.example.data.repository.RoomNoteRepository
import com.example.security.BiometricCipherInitResult
import com.example.security.CryptoEngine
import com.example.security.KeystoreBackend
import com.example.security.PrimaryAuthMethod
import com.example.security.ProtectedContentSecurityManager
import com.example.security.ProtectedScope
import com.example.security.UnlockOutcome
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Prompt13SecurityJournalTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `expandable plus menu stacks affirmations journal and notes with descending widths and dismisses cleanly`() {
    composeRule.waitForIdle()

    // Open expandable + menu
    composeRule.onNodeWithTag("new_note_fab").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("fab_expanded_menu").assertIsDisplayed()
    val affNode = composeRule.onNodeWithTag("fab_menu_affirmations").assertIsDisplayed()
    val journalNode = composeRule.onNodeWithTag("fab_menu_journal").assertIsDisplayed()
    val notesNode = composeRule.onNodeWithTag("fab_menu_notes").assertIsDisplayed()

    val affBounds = affNode.getUnclippedBoundsInRoot()
    val journalBounds = journalNode.getUnclippedBoundsInRoot()
    val notesBounds = notesNode.getUnclippedBoundsInRoot()

    // Vertical stacking: Affirmations above Journal above Notes, strictly decreasing widths
    assertTrue("Affirmations must sit above Journal", affBounds.top < journalBounds.top)
    assertTrue("Journal must sit above Notes", journalBounds.top < notesBounds.top)
    val affWidth = affBounds.right - affBounds.left
    val journalWidth = journalBounds.right - journalBounds.left
    val notesWidth = notesBounds.right - notesBounds.left
    assertTrue("Affirmations widest ($affWidth) > Journal ($journalWidth)", affWidth > journalWidth)
    assertTrue("Journal ($journalWidth) > Notes shortest ($notesWidth)", journalWidth > notesWidth)

    // Tapping outside the tiles on the scrim closes menu cleanly
    composeRule.onNodeWithTag("fab_menu_scrim").performTouchInput {
      click(androidx.compose.ui.geometry.Offset(32f, 32f))
    }
    composeRule.waitForIdle()
    assertTrue(composeRule.onAllNodesWithTag("fab_expanded_menu").fetchSemanticsNodes().isEmpty())

    // Reopen and navigate to Journal Library
    composeRule.onNodeWithTag("new_note_fab").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fab_menu_journal").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Journal Library").assertIsDisplayed()
    composeRule.onNodeWithTag("journal_library_back_button").performClick()
    composeRule.waitForIdle()

    // Reopen and create an affirmation -> Affirmations remain unaffected and cannot be protected
    composeRule.onNodeWithTag("new_note_fab").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("fab_menu_affirmations").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("editor_title_input").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("editor_protect_button").fetchSemanticsNodes().isEmpty())
    composeRule.onNodeWithTag("editor_back_button").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `argon2id and aes gcm tamper checks reject modified ciphertext iv or aad`() {
    val salt = CryptoEngine.generateSalt()
    val kek = CryptoEngine.deriveKekArgon2id("849201", salt)
    val dek = CryptoEngine.generateDek()

    val aadWrap = CryptoEngine.buildAad(ProtectedScope.NOTE, 42L, "dek_cred_wrap")
    val wrapped = CryptoEngine.encryptBytes(kek, dek, aadWrap)
    val unwrapped = CryptoEngine.decryptBytes(kek, wrapped, aadWrap)
    assertTrue(dek.contentEquals(unwrapped))

    // Wrong credential derives a different KEK and fails GCM tag check
    val wrongKek = CryptoEngine.deriveKekArgon2id("849202", salt)
    assertTrue(runCatching { CryptoEngine.decryptBytes(wrongKek, wrapped, aadWrap) }.isFailure)

    // Field encryption with strict AAD binding
    val aadTitle = CryptoEngine.buildAad(ProtectedScope.NOTE, 42L, "title")
    val aadContent = CryptoEngine.buildAad(ProtectedScope.NOTE, 42L, "content")
    val encryptedTitle = CryptoEngine.encryptString(dek, "Secret Heading", aadTitle)
    assertEquals("Secret Heading", CryptoEngine.decryptString(dek, encryptedTitle, aadTitle))

    // Swapping AAD across fields or scopes/IDs fails GCM authentication
    assertTrue(runCatching { CryptoEngine.decryptString(dek, encryptedTitle, aadContent) }.isFailure)
    assertTrue(
      runCatching {
        CryptoEngine.decryptString(
          dek,
          encryptedTitle,
          CryptoEngine.buildAad(ProtectedScope.JOURNAL, 42L, "title"),
        )
      }.isFailure
    )

    // Bit-flip tamper in packed payload fails GCM authentication
    val bytes = android.util.Base64.decode(encryptedTitle, android.util.Base64.NO_WRAP)
    bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
    val tampered = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    assertTrue(runCatching { CryptoEngine.decryptString(dek, tampered, aadTitle) }.isFailure)
  }

  @Test
  fun `protected note supports pin pattern password lockout search exclusion widget exclusion and recovery`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "p13_note_sec_${System.nanoTime()}.db")
      val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
      try {
        var fakeClock = 1_000_000L
        val fakeKeystore = InMemoryKeystoreBackend()
        val manager =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = fakeKeystore,
            clockMs = { fakeClock },
            ioDispatcher = Dispatchers.Unconfined,
            kdfDispatcher = Dispatchers.Unconfined,
          )
        val noteRepo = RoomNoteRepository(db.noteDao(), Dispatchers.Unconfined)

        val noteId =
          noteRepo
            .createNote(
              title = "Confidential Plans",
              content = "Vault combination 44-19-83",
              isDailyAffirmation = false,
            )
            .getOrThrow()

        // Protect with PIN
        manager.protectNote(noteId, PrimaryAuthMethod.PIN, "2580").getOrThrow()

        // Plaintext must be scrubbed from DB and excluded from search and widgets
        val storedRaw = noteRepo.getNoteById(noteId).getOrThrow()!!
        assertTrue(storedRaw.isProtected)
        assertEquals("", storedRaw.title)
        assertEquals("", storedRaw.content)
        assertNotNull(storedRaw.encryptedTitle)
        assertNotNull(storedRaw.encryptedContent)
        assertFalse(storedRaw.encryptedTitle!!.contains("Confidential"))
        assertFalse(storedRaw.encryptedContent!!.contains("Vault"))

        val searchMatches = noteRepo.observeNotes(NoteFilter.ALL, "Vault").first()
        assertTrue("Protected notes must be excluded from search", searchMatches.none { it.id == noteId })

        val widgetNote =
          noteRepo
            .getWidgetContent(
              mode = com.example.data.preferences.WidgetSourceMode.SPECIFIC_NOTE,
              specificNoteId = noteId,
              selectedAffirmationId = null,
            )
            .getOrThrow()
        assertNull("Protected note must never be exposed to widget", widgetNote)

        // Lock and verify windowSecureRequired turns false
        manager.lockAll()
        assertFalse(manager.windowSecureRequired.value)

        // Repeated wrong PINs trigger persistent lockout across recreated manager instance
        repeat(5) { idx ->
          val outcome = manager.unlockWithCredential(ProtectedScope.NOTE, noteId, "0000")
          assertTrue("Attempt ${idx + 1} should fail", outcome is UnlockOutcome.InvalidCredential)
        }
        val recreatedManager =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = fakeKeystore,
            clockMs = { fakeClock },
            ioDispatcher = Dispatchers.Unconfined,
            kdfDispatcher = Dispatchers.Unconfined,
          )
        val lockedOut =
          recreatedManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "2580")
        assertTrue("Lockout must persist across restart", lockedOut is UnlockOutcome.LockedOut)

        // Advance clock past lockout -> valid PIN unlocks and enables FLAG_SECURE
        fakeClock += 60_000L
        val unlocked =
          recreatedManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "2580")
        assertTrue(unlocked is UnlockOutcome.Success)
        assertTrue(recreatedManager.windowSecureRequired.value)
        val decrypted =
          recreatedManager
            .decryptNote(noteId, storedRaw.encryptedTitle, storedRaw.encryptedContent)
            .getOrThrow()
        assertEquals("Confidential Plans", decrypted.title)
        assertEquals("Vault combination 44-19-83", decrypted.content)

        // Enable biometric wrapper, simulate KeyPermanentlyInvalidatedException -> clears ONLY biometric
        val enrollCipher =
          recreatedManager
            .prepareBiometricEnrollmentCipher(ProtectedScope.NOTE, noteId)
            .cipher!!
        recreatedManager
          .enableBiometricAfterUnlock(ProtectedScope.NOTE, noteId, enrollCipher, true)
          .getOrThrow()
        assertTrue(recreatedManager.getStatus(ProtectedScope.NOTE, noteId).biometricEnabled)

        fakeKeystore.simulateEnrollmentChange = true
        val unlockAttempt =
          recreatedManager.prepareBiometricUnlockCipher(ProtectedScope.NOTE, noteId)
        assertTrue(unlockAttempt.permanentlyInvalidated)
        assertFalse(recreatedManager.getStatus(ProtectedScope.NOTE, noteId).biometricEnabled)

        // Primary PIN still works to recover after biometric invalidation
        recreatedManager.lockAll()
        assertTrue(
          recreatedManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "2580")
            is UnlockOutcome.Success
        )

        // Change auth method to Pattern then Password while preserving content
        recreatedManager
          .changeAuthMethod(
            ProtectedScope.NOTE,
            noteId,
            "2580",
            PrimaryAuthMethod.PATTERN,
            "0-1-2-5-8",
          )
          .getOrThrow()
        recreatedManager.lockAll()
        assertTrue(
          recreatedManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "0-1-2-5-8")
            is UnlockOutcome.Success
        )
        recreatedManager
          .changeAuthMethod(
            ProtectedScope.NOTE,
            noteId,
            "0-1-2-5-8",
            PrimaryAuthMethod.PASSWORD,
            "MoonlitGarden9!",
          )
          .getOrThrow()
        recreatedManager.lockAll()
        assertTrue(
          recreatedManager.unlockWithCredential(ProtectedScope.NOTE, noteId, "MoonlitGarden9!")
            is UnlockOutcome.Success
        )

        // Remove protection restores plaintext and clears protection record
        recreatedManager.removeNoteProtection(noteId).getOrThrow()
        val restoredPlain = noteRepo.getNoteById(noteId).getOrThrow()!!
        assertFalse(restoredPlain.isProtected)
        assertEquals("Confidential Plans", restoredPlain.title)
        assertEquals("Vault combination 44-19-83", restoredPlain.content)
        assertNull(restoredPlain.encryptedTitle)
        assertNull(db.securityDao().getRecord(recreatedManager.recordKey(ProtectedScope.NOTE, noteId)))
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  @Test
  fun `journal library and protected journal support custom names covers multipage navigation and encryption`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "p13_journal_${System.nanoTime()}.db")
      val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
      try {
        val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined)
        val fakeKeystore = InMemoryKeystoreBackend()
        val manager =
          ProtectedContentSecurityManager(
            securityDao = db.securityDao(),
            journalDao = db.journalDao(),
            keystoreBackend = fakeKeystore,
            ioDispatcher = Dispatchers.Unconfined,
            kdfDispatcher = Dispatchers.Unconfined,
          )

        val j1 = journalRepo.createJournal("Daily Reflections").getOrThrow()
        val j2 = journalRepo.createJournal("Travel Sketches").getOrThrow()
        val summaries = journalRepo.observeJournalSummaries().first()
        assertEquals(2, summaries.size)

        // Write page 1, append page 2 and page 3 without overwriting earlier pages
        val page1 = journalRepo.getPagesForJournalOnce(j1).getOrThrow().first()
        journalRepo.updatePage(page1.copy(title = "Day 1", content = "Quiet start.")).getOrThrow()
        val page2 = journalRepo.appendPage(j1, title = "Day 2", content = "Walk by the river.").getOrThrow()
        val page3 = journalRepo.appendPage(j1, title = "Day 3", content = "Clear skies.").getOrThrow()
        journalRepo.updateLastOpenedPage(j1, page2.id).getOrThrow()

        val pagesBeforeProtect = journalRepo.getPagesForJournalOnce(j1).getOrThrow()
        assertEquals(3, pagesBeforeProtect.size)
        assertEquals("Quiet start.", pagesBeforeProtect[0].content)
        assertEquals("Walk by the river.", pagesBeforeProtect[1].content)
        assertEquals("Clear skies.", pagesBeforeProtect[2].content)
        assertEquals(page2.id, journalRepo.getJournalById(j1).getOrThrow()?.lastOpenedPageId)

        // Protect journal j1 with Pattern lock + custom cover path
        journalRepo
          .updateJournal(
            journalRepo.getJournalById(j1).getOrThrow()!!.copy(coverImagePath = "/private/cover_1.jpg")
          )
          .getOrThrow()
        manager.protectJournal(j1, PrimaryAuthMethod.PATTERN, "0-4-8-7").getOrThrow()

        // Journal title and ALL 3 pages are encrypted in DB, while coverImagePath is preserved for locked cover preview
        val lockedJournal = journalRepo.getJournalById(j1).getOrThrow()!!
        assertTrue(lockedJournal.isProtected)
        assertEquals("", lockedJournal.title)
        assertEquals("/private/cover_1.jpg", lockedJournal.coverImagePath)
        assertNotNull(lockedJournal.encryptedMetadata)

        val lockedPages = journalRepo.getPagesForJournalOnce(j1).getOrThrow()
        assertEquals(3, lockedPages.size)
        lockedPages.forEach { p ->
          assertTrue(p.isProtected)
          assertEquals("", p.title)
          assertEquals("", p.content)
          assertNotNull(p.encryptedContent)
        }

        // Unlock with Pattern -> recovers title, cover path, and all 3 pages
        manager.lockAll()
        assertTrue(
          manager.unlockWithCredential(ProtectedScope.JOURNAL, j1, "0-4-8-7")
            is UnlockOutcome.Success
        )
        val meta = manager.decryptJournalMetadata(lockedJournal).getOrThrow()
        assertEquals("Daily Reflections", meta.title)
        assertEquals("/private/cover_1.jpg", meta.coverImagePath)

        val decrypted2 = manager.decryptJournalPage(j1, lockedPages[1]).getOrThrow()
        assertEquals("Day 2", decrypted2.title)
        assertEquals("Walk by the river.", decrypted2.content)

        // Unprotected second journal remains unaffected
        assertFalse(journalRepo.getJournalById(j2).getOrThrow()!!.isProtected)
        assertEquals("Travel Sketches", journalRepo.getJournalById(j2).getOrThrow()!!.title)
      } finally {
        db.close()
        dbFile.delete()
      }
    }

  private class InMemoryKeystoreBackend : KeystoreBackend {
    private val keys = mutableMapOf<String, SecretKey>()
    var simulateEnrollmentChange = false

    override fun generateBiometricBoundKey(alias: String): Boolean {
      val kg = KeyGenerator.getInstance("AES").apply { init(256) }
      keys[alias] = kg.generateKey()
      return true
    }

    override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult {
      val key =
        keys[alias]
          ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { keys[alias] = it }
      val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult {
      if (simulateEnrollmentChange) {
        return BiometricCipherInitResult(
          cipher = null,
          hardwareBacked = false,
          permanentlyInvalidated = true,
          errorMessage = KeyPermanentlyInvalidatedException().message,
        )
      }
      val key = keys[alias] ?: return BiometricCipherInitResult(cipher = null, hardwareBacked = false)
      val cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
          init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
      return BiometricCipherInitResult(cipher = cipher, hardwareBacked = true)
    }

    override fun deleteKey(alias: String) {
      keys.remove(alias)
    }
  }
}
