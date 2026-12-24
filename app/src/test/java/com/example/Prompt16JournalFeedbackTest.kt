package com.example

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.DefaultPreferencesRepository
import com.example.data.repository.RoomJournalRepository
import com.example.security.KeystoreBackend
import com.example.security.ProtectedContentSecurityManager
import com.example.security.BiometricCipherInitResult
import com.example.ui.journal.AndroidSystemSpellCheckerClient
import com.example.ui.journal.JournalWritingFeedbackEngine
import com.example.ui.journal.SystemSpellCheckOutcome
import com.example.ui.journal.SystemSpellCheckerClient
import com.example.ui.journal.WritingFeedbackSpansSemanticsKey
import com.example.ui.journal.WritingIssueSpan
import com.example.ui.journal.WritingIssueType
import com.example.ui.journal.WritingLocaleProvider
import com.example.ui.screens.JournalNotebookScreen
import com.example.ui.theme.MandMsTheme
import com.example.ui.viewmodel.JournalNotebookViewModel
import java.io.File
import java.util.Locale
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Prompt16JournalFeedbackTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `system spell checker gracefully falls back when text services are unavailable`() = runBlocking {
    val baseContext = ApplicationProvider.getApplicationContext<Context>()
    val context =
      object : ContextWrapper(baseContext) {
        override fun getSystemService(name: String): Any? {
          if (name == Context.TEXT_SERVICES_MANAGER_SERVICE) {
            throw IllegalStateException("Text services are unavailable")
          }
          return super.getSystemService(name)
        }
      }
    val client = AndroidSystemSpellCheckerClient(context)

    val result = client.checkParagraph("teh", Locale.US)

    assertFalse(result.available)
    assertTrue(result.issues.isEmpty())
    client.close()
  }

  @Test
  fun `engine flags misspellings and high-precision grammar without false positives on unfamiliar words`() =
    runBlocking {
      val localeHolder = MutableLocaleProvider(Locale.US)
      val offlineClient = UnavailableSystemSpellCheckerClient()
      val engine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = offlineClient,
          localeProvider = localeHolder,
          computationDispatcher = Dispatchers.Unconfined,
        )

      val text =
        "Today teh serendipity felt like a apple on the the table. " +
          "We should of checked with NASA and https://example.com/writting before i went home."
      val result = engine.analyze(text)
      val spans = result.annotations

      val spellingTokens =
        spans.filter { it.type == WritingIssueType.SPELLING }.map { it.originalText }
      val grammarPhrases =
        spans.filter { it.type == WritingIssueType.GRAMMAR }.map { it.originalText }

      assertTrue("Expected misspelling 'teh'", spellingTokens.contains("teh"))
      assertFalse("Unfamiliar valid word 'serendipity' must NOT be flagged", spellingTokens.contains("serendipity"))
      assertFalse("Acronym 'NASA' must NOT be flagged", spellingTokens.contains("NASA"))
      assertFalse("URL content must NOT be flagged", spans.any { it.originalText == "writting" })

      assertTrue("Expected article mismatch 'a apple'", grammarPhrases.contains("a apple"))
      assertTrue("Expected duplicate 'the the'", grammarPhrases.contains("the the"))
      assertTrue("Expected contextual 'should of'", grammarPhrases.contains("should of"))
      assertTrue("Expected lowercase pronoun 'i'", grammarPhrases.contains("i"))

      // Valid prose edge cases that must NOT be falsely flagged
      val cleanText =
        "She had had enough. You and I are calm. He studied at a university in a European city for an hour and got an MBA. Things were better then."
      val cleanResult = engine.analyze(cleanText)
      assertTrue(
        "Expected zero false positives on valid nuanced prose, got: ${cleanResult.annotations}",
        cleanResult.annotations.isEmpty(),
      )
    }

  @Test
  fun `engine respects active writing language and device spell checker session capabilities`() =
    runBlocking {
      val localeHolder = MutableLocaleProvider(Locale.forLanguageTag("es-ES"))
      val offlineClient = UnavailableSystemSpellCheckerClient()
      val engine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = offlineClient,
          localeProvider = localeHolder,
          computationDispatcher = Dispatchers.Unconfined,
        )

      val spanish = engine.analyze("Hoy nesecito escribir mis pensamientos, gracias.")
      assertEquals(listOf("nesecito"), spanish.annotations.filter { it.type == WritingIssueType.SPELLING }.map { it.originalText })
      assertTrue("English grammar rules should stay inactive for Spanish", spanish.annotations.none { it.type == WritingIssueType.GRAMMAR })

      localeHolder.current = Locale.FRENCH
      val french = engine.analyze("Je veux toujour écrire avec sérénité.")
      assertEquals(listOf("toujour"), french.annotations.filter { it.type == WritingIssueType.SPELLING }.map { it.originalText })

      localeHolder.current = Locale.GERMAN
      val german = engine.analyze("Es ist vieleicht ein guter Tag.")
      assertEquals(listOf("vieleicht"), german.annotations.filter { it.type == WritingIssueType.SPELLING }.map { it.originalText })

      // System SpellCheckerSession supporting grammar + spelling on API 31+
      localeHolder.current = Locale.US
      val systemClient =
        FakeSystemSpellCheckerClient(
          grammarSupported = true,
          fixedIssues =
            listOf(
              WritingIssueSpan(
                start = 0,
                end = 7,
                type = WritingIssueType.SPELLING,
                originalText = "Bonjour",
                suggestions = listOf("Hello"),
              ),
              WritingIssueSpan(
                start = 8,
                end = 15,
                type = WritingIssueType.GRAMMAR,
                originalText = "it are",
                suggestions = listOf("it is"),
              ),
            ),
        )
      val systemEngine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = systemClient,
          localeProvider = localeHolder,
          computationDispatcher = Dispatchers.Unconfined,
          androidSdkInt = Build.VERSION_CODES.S,
        )
      val sysRes = systemEngine.analyze("Bonjour it are.")
      assertTrue(sysRes.capabilities.systemSpellCheckerAvailable)
      assertTrue(sysRes.capabilities.systemGrammarSupported)
      assertFalse(sysRes.capabilities.localTypoFallbackActive)

      // Even if device SpellCheckerSession responds available=true with 0 issues (e.g. missing dictionary on emulator),
      // unambiguous fallback typos and English grammar still trigger reliably
      val emptySystemClient = FakeSystemSpellCheckerClient(grammarSupported = false, fixedIssues = emptyList())
      val hybridEngine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = emptySystemClient,
          localeProvider = localeHolder,
          computationDispatcher = Dispatchers.Unconfined,
        )
      val hybridRes = hybridEngine.analyze("Tomorow teh petrichor felt like a orange glow.")
      assertTrue(hybridRes.annotations.any { it.type == WritingIssueType.SPELLING && it.originalText == "Tomorow" })
      assertTrue(hybridRes.annotations.any { it.type == WritingIssueType.SPELLING && it.originalText == "teh" })
      assertTrue(hybridRes.annotations.any { it.type == WritingIssueType.GRAMMAR && it.originalText == "a orange" })
      assertFalse(hybridRes.annotations.any { it.originalText == "petrichor" })
    }

  @Test
  fun `long journal entry analyzes cleanly without artificial limits`() = runBlocking {
    val engine =
      JournalWritingFeedbackEngine(
        spellCheckerClient = UnavailableSystemSpellCheckerClient(),
        localeProvider = MutableLocaleProvider(Locale.US),
        computationDispatcher = Dispatchers.Unconfined,
      )
    val paragraph = "Calm reflection brings clarity across every steady morning routine.\n"
    val longEntry = paragraph.repeat(120) + "Final line with teh error and a apple."
    val result = engine.analyze(longEntry)
    assertEquals(2, result.annotations.size)
    assertEquals("teh", result.annotations[0].originalText)
    assertEquals("a apple", result.annotations[1].originalText)
  }

  @Test
  fun `journal notebook hides underlines in reading mode shows them during active editing removes on done and never saves markup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(context.cacheDir, "p16_journal_${System.nanoTime()}.db")
    val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).build()
    try {
      val journalRepo = RoomJournalRepository(db.journalDao(), Dispatchers.Unconfined)
      val prefsRepo = DefaultPreferencesRepository(com.example.data.preferences.UserPreferencesDataStore(context))
      val secMgr =
        ProtectedContentSecurityManager(
          securityDao = db.securityDao(),
          journalDao = db.journalDao(),
          keystoreBackend = NoOpKeystoreBackend(),
          ioDispatcher = Dispatchers.Unconfined,
          kdfDispatcher = Dispatchers.Unconfined,
        )

      val journalId = runBlocking {
        val jId = journalRepo.createJournal("Daily Journal").getOrThrow()
        val page = journalRepo.getPagesForJournalOnce(jId).getOrThrow().first()
        journalRepo
          .updatePage(
            page.copy(
              title = "Morning",
              content = "I saw teh sunrise and a orange sky.",
            )
          )
          .getOrThrow()
        jId
      }

      val vm =
        JournalNotebookViewModel(
          journalId = journalId,
          journalRepository = journalRepo,
          preferencesRepository = prefsRepo,
          securityManager = secMgr,
          autoSaveDebounceMs = 50L,
        )

      val engine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = UnavailableSystemSpellCheckerClient(),
          localeProvider = MutableLocaleProvider(Locale.US),
          computationDispatcher = Dispatchers.Unconfined,
        )

      composeRule.setContent {
        val state by vm.uiState.collectAsStateWithLifecycle()
        MandMsTheme {
          JournalNotebookScreen(
            uiState = state,
            securityManager = secMgr,
            onPageTitleChange = vm::onPageTitleChange,
            onPageContentChange = vm::onPageContentChange,
            onPreviousPage = vm::previousPage,
            onNextPage = vm::nextPage,
            onSelectPage = vm::selectPage,
            onCreateNewPage = vm::createNewPage,
            onRenameJournal = vm::renameJournal,
            onUpdateCoverImage = vm::updateCoverImage,
            onFlushSaveAsync = vm::flushSaveAsync,
            onUnlockWithCredential = vm::unlockWithCredential,
            onPrepareBiometricUnlockCipher = vm::prepareBiometricUnlockCipher,
            onUnlockWithBiometricCipher = vm::unlockWithBiometricCipher,
            onPrepareBiometricEnrollCipher = vm::prepareBiometricEnrollmentCipher,
            onProtectJournal = { m, s, c, h -> vm.protectJournal(m, s, c, h) },
            onLockNow = vm::lockJournalNow,
            onEnableBiometricAfterUnlock = vm::enableBiometricAfterUnlock,
            onDisableBiometric = vm::disableBiometric,
            onChangeAuthMethod = vm::changeAuthMethod,
            onRemoveProtection = { vm.removeProtection() },
            onNavigateBack = {},
            onErrorDismissed = vm::clearError,
            externalFeedbackEngine = engine,
          )
        }
      }

      composeRule.waitUntil(timeoutMillis = 5_000) {
        runCatching {
          composeRule.onNodeWithTag("journal_page_content_input").assertIsDisplayed()
          true
        }.getOrDefault(false)
      }

      // 1. Reading mode initially: ZERO underlines
      val initialSpans =
        composeRule
          .onNodeWithTag("journal_page_content_input")
          .fetchSemanticsNode()
          .config[WritingFeedbackSpansSemanticsKey]
      assertTrue("Opening entry in reading mode must show no underlines", initialSpans.isEmpty())

      // 2. Focus editor to begin active editing -> red + blue underlines appear
      composeRule.onNodeWithTag("journal_page_content_input").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        val spans =
          composeRule
            .onNodeWithTag("journal_page_content_input")
            .fetchSemanticsNode()
            .config[WritingFeedbackSpansSemanticsKey]
        spans.any { it.type == WritingIssueType.SPELLING && it.originalText == "teh" } &&
          spans.any { it.type == WritingIssueType.GRAMMAR && it.originalText == "a orange" }
      }

      // 3. Original wording preserved until user explicitly selects a suggestion
      assertEquals(
        "I saw teh sunrise and a orange sky.",
        runBlocking { journalRepo.getPagesForJournalOnce(journalId).getOrThrow().first().content },
      )

      // 4. Interact with underlined word "teh" (place cursor inside [6, 9]) -> suggestion chip appears
      composeRule.onNodeWithTag("journal_page_content_input").performSemanticsAction(SemanticsActions.SetSelection) {
        it(7, 7, false)
      }
      composeRule.waitUntil(timeoutMillis = 3_000) {
        runCatching {
          composeRule.onNodeWithTag("journal_writing_suggestions_bar").assertIsDisplayed()
          true
        }.getOrDefault(false)
      }
      composeRule.onNodeWithTag("journal_suggestion_chip_0").assertIsDisplayed()
      composeRule.onNodeWithText("the").performClick()
      composeRule.waitForIdle()

      // Verify replacement applied ONLY where chosen, and Enter key still works freely
      val endPos = "I saw the sunrise and a orange sky.".length
      composeRule.onNodeWithTag("journal_page_content_input").performSemanticsAction(SemanticsActions.SetSelection) {
        it(endPos, endPos, false)
      }
      composeRule.onNodeWithTag("journal_page_content_input").performTextInput("\nSecond line")
      composeRule.waitForIdle()

      // 5. Finish editing (tap Done) -> underlines vanish immediately
      composeRule.onNodeWithTag("journal_done_editing_button").performClick()
      composeRule.waitUntil(timeoutMillis = 3_000) {
        composeRule
          .onNodeWithTag("journal_page_content_input")
          .fetchSemanticsNode()
          .config[WritingFeedbackSpansSemanticsKey]
          .isEmpty()
      }

      // 6. Returning to editing restores feedback (e.g. blue underline on "a orange")
      composeRule.onNodeWithTag("journal_page_content_input").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        val spans =
          composeRule
            .onNodeWithTag("journal_page_content_input")
            .fetchSemanticsNode()
            .config[WritingFeedbackSpansSemanticsKey]
        spans.any { it.type == WritingIssueType.GRAMMAR && it.originalText == "a orange" }
      }

      // End editing & flush save; verify persisted DB text has newline and zero markup
      composeRule.onNodeWithTag("journal_done_editing_button").performClick()
      runBlocking {
        vm.flushSave()
        val persisted = journalRepo.getPagesForJournalOnce(journalId).getOrThrow().first().content
        assertEquals("I saw the sunrise and a orange sky.\nSecond line", persisted)
      }
    } finally {
      db.close()
      dbFile.delete()
    }
  }

  @Test
  fun `android 10 sdk 29 reports system grammar unsupported while retaining spelling and local english grammar`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val api29Client =
        AndroidSystemSpellCheckerClient(context = context, sdkInt = Build.VERSION_CODES.Q)
      assertFalse(api29Client.isGrammarFlagSupportedOnApi)
      val engine =
        JournalWritingFeedbackEngine(
          spellCheckerClient = api29Client,
          localeProvider = MutableLocaleProvider(Locale.US),
          computationDispatcher = Dispatchers.Unconfined,
          androidSdkInt = Build.VERSION_CODES.Q,
        )
      val res = engine.analyze("Today teh sky had a orange glow.")
      assertFalse(res.capabilities.systemGrammarSupported)
      assertTrue(res.capabilities.localEnglishGrammarAvailable)
      assertTrue(res.annotations.any { it.type == WritingIssueType.SPELLING && it.originalText == "teh" })
      assertTrue(res.annotations.any { it.type == WritingIssueType.GRAMMAR && it.originalText == "a orange" })
      engine.close()
    }

  private class MutableLocaleProvider(var current: Locale) : WritingLocaleProvider {
    override fun activeLocale(): Locale = current
  }

  private class UnavailableSystemSpellCheckerClient : SystemSpellCheckerClient {
    override val isGrammarFlagSupportedOnApi: Boolean = false

    override suspend fun checkParagraph(
      paragraph: String,
      locale: Locale,
      ignoredWords: Set<String>,
    ): SystemSpellCheckOutcome = SystemSpellCheckOutcome(available = false, issues = emptyList())

    override fun close() = Unit
  }

  private class FakeSystemSpellCheckerClient(
    private val grammarSupported: Boolean,
    private val fixedIssues: List<WritingIssueSpan>,
  ) : SystemSpellCheckerClient {
    override val isGrammarFlagSupportedOnApi: Boolean = grammarSupported

    override suspend fun checkParagraph(
      paragraph: String,
      locale: Locale,
      ignoredWords: Set<String>,
    ): SystemSpellCheckOutcome =
      SystemSpellCheckOutcome(
        available = true,
        issues = fixedIssues.filter { it.end <= paragraph.length },
      )

    override fun close() = Unit
  }

  private class NoOpKeystoreBackend : KeystoreBackend {
    override fun generateBiometricBoundKey(alias: String): Boolean = false
    override fun createBiometricEncryptCipher(alias: String): BiometricCipherInitResult =
      BiometricCipherInitResult(null, false)
    override fun createBiometricDecryptCipher(alias: String, iv: ByteArray): BiometricCipherInitResult =
      BiometricCipherInitResult(null, false)
    override fun deleteKey(alias: String) = Unit
  }
}
