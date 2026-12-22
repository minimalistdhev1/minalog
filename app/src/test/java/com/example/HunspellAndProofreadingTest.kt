package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.journal.HunspellDictionaryEngine
import com.example.ui.journal.JournalWritingFeedbackEngine
import com.example.ui.journal.SystemSpellCheckOutcome
import com.example.ui.journal.SystemSpellCheckerClient
import com.example.ui.journal.WritingIssueType
import com.example.ui.journal.WritingLocaleProvider
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HunspellAndProofreadingTest {

  private class UnavailableSystemSpellChecker : SystemSpellCheckerClient {
    override val isGrammarFlagSupportedOnApi: Boolean = false

    override suspend fun checkParagraph(
      paragraph: String,
      locale: Locale,
      ignoredWords: Set<String>,
    ): SystemSpellCheckOutcome = SystemSpellCheckOutcome(available = false)

    override fun close() {}
  }

  private fun createEnGbEngine(): Pair<HunspellDictionaryEngine, JournalWritingFeedbackEngine> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val hunspell = HunspellDictionaryEngine(context, ioDispatcher = Dispatchers.Unconfined)
    val engine =
      JournalWritingFeedbackEngine(
        spellCheckerClient = UnavailableSystemSpellChecker(),
        localeProvider = object : WritingLocaleProvider {
          override fun activeLocale(): Locale = Locale.UK
        },
        hunspellEngine = hunspell,
        computationDispatcher = Dispatchers.Unconfined,
      )
    return hunspell to engine
  }

  @Test
  fun `bundled en_GB Hunspell assets load cleanly with full entry count and British spellings`() =
    runBlocking {
      val (hunspell, engine) = createEnGbEngine()
      assertTrue("en_GB assets must load", hunspell.ensureLoaded())
      assertTrue("Expected full en_GB dictionary (>80k entries), got ${hunspell.entryCount}", hunspell.entryCount > 80_000)

      val result = engine.analyze("My favourite colour is serene and well-organised.")
      assertTrue(result.capabilities.hunspellDictionaryLoaded)
      assertEquals(hunspell.entryCount, result.capabilities.hunspellEntryCount)
      assertFalse(
        "British spellings and hyphenated compound must be valid: ${result.annotations}",
        result.annotations.any { it.type == WritingIssueType.SPELLING },
      )
    }

  @Test
  fun `affixes cross product ordinals contractions and hyphenated compounds validate offline`() =
    runBlocking {
      val (hunspell, _) = createEnGbEngine()
      assertTrue(hunspell.ensureLoaded())

      val validWords =
        listOf(
          "colour",
          "colours",
          "organising",
          "unhappiness",
          "recreate",
          "don't",
          "can't",
          "she's",
          "it's",
          "mother's",
          "1st",
          "2nd",
          "3rd",
          "4th",
          "21st",
          "well-being",
          "self-care",
        )
      validWords.forEach { word ->
        assertTrue("Expected '$word' to be accepted by en_GB Hunspell", hunspell.isWordCorrect(word))
      }
    }

  @Test
  fun `misspellings produce suggestions and respect ignore and personal dictionary`() =
    runBlocking {
      val (_, engine) = createEnGbEngine()

      val typoResult = engine.analyze("I wrote a beautful journal entry about teh sunrise.")
      val spellingIssues = typoResult.annotations.filter { it.type == WritingIssueType.SPELLING }
      assertTrue("Should detect beautful", spellingIssues.any { it.originalText.equals("beautful", ignoreCase = true) })
      assertTrue("Should detect teh", spellingIssues.any { it.originalText.equals("teh", ignoreCase = true) })
      assertTrue(
        "beautful should suggest beautiful",
        spellingIssues.first { it.originalText.equals("beautful", ignoreCase = true) }
          .suggestions.any { it.equals("beautiful", ignoreCase = true) },
      )
      assertTrue(
        "teh should suggest the",
        spellingIssues.first { it.originalText.equals("teh", ignoreCase = true) }
          .suggestions.any { it.equals("the", ignoreCase = true) },
      )

      // Ignore word
      val ignoredResult =
        engine.analyze(
          text = "My friend Kairo visited today.",
          ignoredWords = setOf("kairo"),
        )
      assertFalse(
        ignoredResult.annotations.any { it.originalText.equals("Kairo", ignoreCase = true) }
      )

      // Personal dictionary
      val personalResult =
        engine.analyze(
          text = "My friend Kairo visited MiniMsHQ today.",
          personalDictionary = setOf("kairo", "minimshq"),
        )
      assertFalse(
        personalResult.annotations.any { it.type == WritingIssueType.SPELLING }
      )
    }

  @Test
  fun `corrupt or missing dictionary assets gracefully fall back without crashing`() = runBlocking {
    val brokenHunspell =
      HunspellDictionaryEngine(
        affStreamProvider = { ByteArrayInputStream("NOT A VALID AFFIX".toByteArray()) },
        dicStreamProvider = { null },
        ioDispatcher = Dispatchers.Unconfined,
      )
    val engine =
      JournalWritingFeedbackEngine(
        spellCheckerClient = UnavailableSystemSpellChecker(),
        localeProvider = object : WritingLocaleProvider {
          override fun activeLocale(): Locale = Locale.UK
        },
        hunspellEngine = brokenHunspell,
        computationDispatcher = Dispatchers.Unconfined,
      )

    val result = engine.analyze("This has teh typo.")
    assertFalse(result.capabilities.hunspellDictionaryLoaded)
    assertTrue(result.capabilities.localTypoFallbackActive)
    assertTrue(
      "Fallback should still flag 'teh'",
      result.annotations.any {
        it.type == WritingIssueType.SPELLING && it.originalText.equals("teh", ignoreCase = true)
      },
    )
  }

  @Test
  fun `offline grammar and style checker catches required Version 2_1 patterns and skips list markers`() =
    runBlocking {
      val (_, engine) = createEnGbEngine()

      val samples =
        listOf(
          "She go to school yesterday." to WritingIssueType.GRAMMAR,
          "I has a book." to WritingIssueType.GRAMMAR,
          "This are my notes." to WritingIssueType.GRAMMAR,
          "I ate a apple today." to WritingIssueType.GRAMMAR,
          "This is the the best day." to WritingIssueType.GRAMMAR,
        )

      for ((sentence, expectedType) in samples) {
        val result = engine.analyze(sentence)
        assertTrue(
          "Expected $expectedType issue in '$sentence', got: ${result.annotations}",
          result.annotations.any { it.type == expectedType },
        )
      }

      // Style hint (Amber)
      val styleResult = engine.analyze("This was a very very good reflection.")
      assertTrue(
        "Expected style or repeated word hint in '${styleResult.annotations}'",
        styleResult.annotations.any {
          it.type == WritingIssueType.STYLE || it.type == WritingIssueType.GRAMMAR
        },
      )

      // List markers must never be flagged
      val listResult = engine.analyze("1. Calm morning.\n• Warm tea.\n* Quiet reading.")
      assertTrue(
        "List markers must not produce spelling/grammar errors: ${listResult.annotations}",
        listResult.annotations.isEmpty(),
      )
    }
}
