package com.example.ui.journal

import android.os.Build
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared reusable offline proofreading engine for Journal, Notes, Affirmations, and other editors.
 *
 * Uses the bundled British English Hunspell dictionary (`en_GB.aff` + `en_GB.dic`) as the primary
 * offline spelling source, seamlessly supplemented by the Android system SpellCheckerSession (when
 * available) and high-precision fallback rules. Never transmits user text off-device.
 */
class JournalWritingFeedbackEngine(
  private val spellCheckerClient: SystemSpellCheckerClient,
  private val localeProvider: WritingLocaleProvider,
  private val hunspellEngine: HunspellDictionaryEngine? = null,
  private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val androidSdkInt: Int = Build.VERSION.SDK_INT,
) {

  private data class CacheKey(
    val languageTag: String,
    val paragraphText: String,
    val ignoredHash: Int,
    val personalHash: Int,
  )

  private data class CachedParagraphOutcome(
    val systemAvailable: Boolean,
    val hunspellLoaded: Boolean,
    val relativeSpans: List<WritingIssueSpan>,
  )

  private val paragraphCache =
    object : LinkedHashMap<CacheKey, CachedParagraphOutcome>(128, 0.75f, true) {
      override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<CacheKey, CachedParagraphOutcome>?
      ): Boolean = size > 256
    }

  suspend fun analyze(
    text: String,
    ignoredWords: Set<String> = emptySet(),
    personalDictionary: Set<String> = emptySet(),
  ): WritingFeedbackResult {
    val locale = localeProvider.activeLocale()
    val languageTag = locale.toLanguageTag().ifBlank { "en-GB" }
    val isEnglish = locale.language.equals("en", ignoreCase = true)

    val hunspellReady =
      if (isEnglish && hunspellEngine != null) {
        hunspellEngine.ensureLoaded()
      } else {
        false
      }

    if (text.isBlank()) {
      val sysCheck =
        if (!hunspellReady) spellCheckerClient.checkParagraph("", locale, ignoredWords)
        else SystemSpellCheckOutcome(available = false)
      return WritingFeedbackResult(
        annotations = emptyList(),
        capabilities =
          WritingFeedbackCapabilities(
            androidSdkInt = androidSdkInt,
            activeLanguageTag = languageTag,
            systemSpellCheckerAvailable = sysCheck.available,
            systemGrammarSupported =
              sysCheck.available && spellCheckerClient.isGrammarFlagSupportedOnApi,
            localEnglishGrammarAvailable = isEnglish,
            localTypoFallbackActive = !hunspellReady && !sysCheck.available,
            hunspellDictionaryLoaded = hunspellReady,
            hunspellEntryCount = hunspellEngine?.entryCount ?: 0,
            hunspellErrorMessage = hunspellEngine?.lastError,
          ),
      )
    }

    val normalizedIgnored = ignoredWords.map { it.lowercase(Locale.ROOT) }.toSet()
    val normalizedPersonal = personalDictionary.map { it.lowercase(Locale.ROOT) }.toSet()
    val combinedSkip = normalizedIgnored + normalizedPersonal
    val ignoredHash = normalizedIgnored.hashCode()
    val personalHash = normalizedPersonal.hashCode()
    val paragraphs = splitParagraphsWithOffsets(text)
    val allSpans = mutableListOf<WritingIssueSpan>()
    var anySystemAvailable = false
    var anyFallbackUsed = false

    for ((paraStart, paraText) in paragraphs) {
      if (paraText.isBlank()) continue
      val key =
        CacheKey(
          languageTag = languageTag,
          paragraphText = paraText,
          ignoredHash = ignoredHash,
          personalHash = personalHash,
        )
      val cached = synchronized(paragraphCache) { paragraphCache[key] }
      val outcome =
        if (cached != null && cached.hunspellLoaded == hunspellReady) {
          cached
        } else {
          val markerOffset = AutoListFormatter.markerPrefixLength(paraText)
          val bodyForSpellCheck =
            if (markerOffset > 0 && markerOffset <= paraText.length) {
              paraText.substring(markerOffset)
            } else {
              paraText
            }
          val sysOutcome =
            if (!hunspellReady && bodyForSpellCheck.isNotBlank()) {
              val rawOutcome =
                spellCheckerClient.checkParagraph(bodyForSpellCheck, locale, combinedSkip)
              if (markerOffset > 0 && rawOutcome.issues.isNotEmpty()) {
                rawOutcome.copy(
                  issues =
                    rawOutcome.issues.map {
                      it.copy(start = it.start + markerOffset, end = it.end + markerOffset)
                    }
                )
              } else {
                rawOutcome
              }
            } else {
              SystemSpellCheckOutcome(available = false)
            }

          val computed =
            withContext(computationDispatcher) {
              val spellingSpans =
                when {
                  hunspellReady && hunspellEngine != null -> {
                    if (bodyForSpellCheck.isBlank()) {
                      emptyList()
                    } else {
                      hunspellEngine
                        .checkParagraph(
                          paragraph = bodyForSpellCheck,
                          locale = locale,
                          personalDictionary = normalizedPersonal,
                          ignoredWords = normalizedIgnored,
                        )
                        .map {
                          if (markerOffset > 0) {
                            it.copy(start = it.start + markerOffset, end = it.end + markerOffset)
                          } else {
                            it
                          }
                        }
                    }
                  }
                  sysOutcome.available -> {
                    val fallback =
                      if (bodyForSpellCheck.isBlank()) emptyList()
                      else
                        LocalSpellingFallbackDictionary.checkParagraph(
                          paragraph = bodyForSpellCheck,
                          locale = locale,
                          ignoredWords = combinedSkip,
                        ).map {
                          if (markerOffset > 0) {
                            it.copy(start = it.start + markerOffset, end = it.end + markerOffset)
                          } else it
                        }
                    mergeSpans(sysOutcome.issues, fallback)
                  }
                  else -> {
                    if (bodyForSpellCheck.isBlank()) emptyList()
                    else
                      LocalSpellingFallbackDictionary.checkParagraph(
                        paragraph = bodyForSpellCheck,
                        locale = locale,
                        ignoredWords = combinedSkip,
                      ).map {
                        if (markerOffset > 0) {
                          it.copy(start = it.start + markerOffset, end = it.end + markerOffset)
                        } else it
                      }
                  }
                }
              val grammarSpans = LocalGrammarChecker.checkParagraph(paraText, locale)
              val merged = mergeSpans(spellingSpans, grammarSpans)
              CachedParagraphOutcome(
                systemAvailable = sysOutcome.available,
                hunspellLoaded = hunspellReady,
                relativeSpans = merged,
              )
            }
          synchronized(paragraphCache) { paragraphCache[key] = computed }
          computed
        }

      if (outcome.systemAvailable) anySystemAvailable = true
      if (!hunspellReady && !outcome.systemAvailable) anyFallbackUsed = true
      for (rel in outcome.relativeSpans) {
        allSpans.add(rel.copy(start = paraStart + rel.start, end = paraStart + rel.end))
      }
    }

    return WritingFeedbackResult(
      annotations = allSpans.sortedBy { it.start },
      capabilities =
        WritingFeedbackCapabilities(
          androidSdkInt = androidSdkInt,
          activeLanguageTag = languageTag,
          systemSpellCheckerAvailable = anySystemAvailable,
          systemGrammarSupported =
            anySystemAvailable && spellCheckerClient.isGrammarFlagSupportedOnApi,
          localEnglishGrammarAvailable = isEnglish,
          localTypoFallbackActive = anyFallbackUsed,
          hunspellDictionaryLoaded = hunspellReady,
          hunspellEntryCount = hunspellEngine?.entryCount ?: 0,
          hunspellErrorMessage = hunspellEngine?.lastError,
        ),
    )
  }

  fun clearCache() {
    synchronized(paragraphCache) { paragraphCache.clear() }
  }

  fun close() {
    spellCheckerClient.close()
    clearCache()
  }

  private fun splitParagraphsWithOffsets(text: String): List<Pair<Int, String>> {
    val result = mutableListOf<Pair<Int, String>>()
    var lineStart = 0
    for (i in text.indices) {
      if (text[i] == '\n') {
        result.add(lineStart to text.substring(lineStart, i))
        lineStart = i + 1
      }
    }
    if (lineStart <= text.length) {
      result.add(lineStart to text.substring(lineStart))
    }
    return result
  }

  private fun mergeSpans(
    primarySpans: List<WritingIssueSpan>,
    secondarySpans: List<WritingIssueSpan>,
  ): List<WritingIssueSpan> {
    val ordered =
      (primarySpans + secondarySpans).sortedWith(
        compareBy<WritingIssueSpan> { it.start }
          .thenBy {
            when (it.type) {
              WritingIssueType.SPELLING -> 0
              WritingIssueType.GRAMMAR -> 1
              WritingIssueType.STYLE -> 2
            }
          }
          .thenByDescending { it.end - it.start }
      )
    val accepted = mutableListOf<WritingIssueSpan>()
    for (candidate in ordered) {
      val conflicts =
        accepted.any { existing ->
          candidate.start < existing.end && candidate.end > existing.start
        }
      if (!conflicts) {
        accepted.add(candidate)
      }
    }
    return accepted
  }
}
