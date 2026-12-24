package com.example.ui.journal

import android.content.Context
import android.os.Build
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class SystemSpellCheckOutcome(
  val available: Boolean,
  val issues: List<WritingIssueSpan> = emptyList(),
)

interface SystemSpellCheckerClient {
  val isGrammarFlagSupportedOnApi: Boolean

  suspend fun checkParagraph(
    paragraph: String,
    locale: Locale,
    ignoredWords: Set<String> = emptySet(),
  ): SystemSpellCheckOutcome

  fun close()
}

class AndroidSystemSpellCheckerClient(
  context: Context,
  private val sessionQueryTimeoutMs: Long = 1_200L,
  private val sdkInt: Int = Build.VERSION.SDK_INT,
) : SystemSpellCheckerClient {

  private val appContext = context.applicationContext
  private val sessionMutex = Mutex()
  private var activeSession: SpellCheckerSession? = null
  private var activeLocaleTag: String? = null
  private var pendingDeferred: CompletableDeferred<Array<SentenceSuggestionsInfo>?>? = null

  override val isGrammarFlagSupportedOnApi: Boolean
    get() = sdkInt >= Build.VERSION_CODES.S

  private val sessionListener =
    object : SpellCheckerSession.SpellCheckerSessionListener {
      override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        // Sentence-level API is used via getSentenceSuggestions.
      }

      override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
        val typed =
          if (results == null) null
          else Array(results.size) { index -> results[index] }
        pendingDeferred?.complete(typed)
      }
    }

  override suspend fun checkParagraph(
    paragraph: String,
    locale: Locale,
    ignoredWords: Set<String>,
  ): SystemSpellCheckOutcome {
    if (paragraph.isBlank()) {
      val ready = sessionMutex.withLock { ensureSession(locale) != null }
      return SystemSpellCheckOutcome(available = ready, issues = emptyList())
    }

    return withContext(Dispatchers.IO) {
      sessionMutex.withLock {
        val session = ensureSession(locale) ?: return@withLock SystemSpellCheckOutcome(false)
        val chunks = chunkParagraph(paragraph, maxChunkLength = 240)
        val issues = mutableListOf<WritingIssueSpan>()
        var anyResponseReceived = false

        for ((chunkOffset, chunkText) in chunks) {
          val deferred = CompletableDeferred<Array<SentenceSuggestionsInfo>?>()
          pendingDeferred = deferred
          val response =
            try {
              val dispatched =
                runCatching {
                    session.getSentenceSuggestions(arrayOf(TextInfo(chunkText)), 5)
                    true
                  }
                  .getOrDefault(false)
              if (!dispatched) {
                null
              } else {
                withTimeoutOrNull(sessionQueryTimeoutMs) { deferred.await() }
              }
            } finally {
              if (pendingDeferred === deferred) {
                pendingDeferred = null
              }
            }
          if (response != null) {
            anyResponseReceived = true
            issues += parseSentenceSuggestions(paragraph, chunkOffset, response, ignoredWords)
          }
        }

        SystemSpellCheckOutcome(
          available = anyResponseReceived,
          issues = issues,
        )
      }
    }
  }

  private fun ensureSession(locale: Locale): SpellCheckerSession? {
    val tsm =
      runCatching {
          appContext.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        }
        .getOrNull()
    if (tsm == null) {
      closeSessionLocked()
      return null
    }
    val enabled = runCatching { tsm.isSpellCheckerEnabled }.getOrDefault(false)
    if (!enabled) {
      closeSessionLocked()
      return null
    }

    val requestedTag = locale.toLanguageTag()
    val existing = activeSession
    if (existing != null &&
      activeLocaleTag == requestedTag &&
      !runCatching { existing.isSessionDisconnected }.getOrDefault(true)
    ) {
      return existing
    }

    closeSessionLocked()

    val created =
      runCatching {
          if (sdkInt >= Build.VERSION_CODES.S && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val supportedAttrs =
              SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO or
                SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR
            val params =
              SpellCheckerSession.SpellCheckerSessionParams.Builder()
                .setLocale(locale)
                .setShouldReferToSpellCheckerLanguageSettings(true)
                .setSupportedAttributes(supportedAttrs)
                .build()
            tsm.newSpellCheckerSession(params, { runnable -> runnable.run() }, sessionListener)
              ?: @Suppress("DEPRECATION")
              tsm.newSpellCheckerSession(null, null, sessionListener, true)
          } else {
            @Suppress("DEPRECATION")
            tsm.newSpellCheckerSession(null, locale, sessionListener, true)
              ?: @Suppress("DEPRECATION")
              tsm.newSpellCheckerSession(null, null, sessionListener, true)
          }
        }
        .getOrNull()

    activeSession = created
    activeLocaleTag = if (created != null) requestedTag else null
    return created
  }

  private fun parseSentenceSuggestions(
    fullParagraph: String,
    chunkOffset: Int,
    response: Array<SentenceSuggestionsInfo>,
    ignoredWords: Set<String>,
  ): List<WritingIssueSpan> {
    val parsed = mutableListOf<WritingIssueSpan>()
    for (sentenceInfo in response) {
      for (i in 0 until sentenceInfo.suggestionsCount) {
        val info = sentenceInfo.getSuggestionsInfoAt(i) ?: continue
        val rawOffset = sentenceInfo.getOffsetAt(i)
        val rawLength = sentenceInfo.getLengthAt(i)
        if (rawLength <= 0 || rawOffset < 0) continue

        val start = chunkOffset + rawOffset
        val end = start + rawLength
        if (start < 0 || end > fullParagraph.length || start >= end) continue

        val token = fullParagraph.substring(start, end)
        if (shouldSkipToken(fullParagraph, start, end, token, ignoredWords)) continue

        val attrs = info.suggestionsAttributes
        val inDictionary = (attrs and SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY) != 0
        val isGrammar =
          sdkInt >= Build.VERSION_CODES.S &&
            (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR) != 0
        val isTypo = (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0

        if (!isGrammar && (inDictionary || !isTypo)) continue

        val suggestions =
          buildList {
              val count = info.suggestionsCount.coerceAtMost(5)
              for (idx in 0 until count) {
                val cand = info.getSuggestionAt(idx)?.trim()
                if (!cand.isNullOrEmpty() && cand != token) {
                  add(cand)
                }
              }
            }
            .distinct()

        parsed.add(
          WritingIssueSpan(
            start = start,
            end = end,
            type = if (isGrammar) WritingIssueType.GRAMMAR else WritingIssueType.SPELLING,
            originalText = token,
            suggestions = suggestions,
            reason = if (isGrammar) "Grammar or contextual suggestion" else "Possible spelling mistake",
          )
        )
      }
    }
    return parsed
  }

  private fun shouldSkipToken(
    paragraph: String,
    start: Int,
    end: Int,
    token: String,
    ignoredWords: Set<String>,
  ): Boolean {
    if (token.isBlank()) return true
    if (ignoredWords.contains(token.lowercase(Locale.ROOT))) return true
    if (token.none { it.isLetter() }) return true
    if (token.length == 1 && !token[0].isLetter()) return true
    // Preserve short ALL-CAPS acronyms (e.g. API, NASA, UI)
    if (token.length in 2..6 && token.all { !it.isLetter() || it.isUpperCase() }) return true
    val lower = token.lowercase(Locale.ROOT)
    if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
      return true
    }
    val before = if (start > 0) paragraph[start - 1] else ' '
    val after = if (end < paragraph.length) paragraph[end] else ' '
    if (before == '@' || after == '@') return true
    return false
  }

  private fun chunkParagraph(paragraph: String, maxChunkLength: Int): List<Pair<Int, String>> {
    if (paragraph.length <= maxChunkLength) return listOf(0 to paragraph)
    val chunks = mutableListOf<Pair<Int, String>>()
    var cursor = 0
    while (cursor < paragraph.length) {
      val tentativeEnd = (cursor + maxChunkLength).coerceAtMost(paragraph.length)
      var splitEnd = tentativeEnd
      if (tentativeEnd < paragraph.length) {
        val lastSpace = paragraph.lastIndexOf(' ', tentativeEnd)
        if (lastSpace > cursor + 20) {
          splitEnd = lastSpace + 1
        }
      }
      chunks.add(cursor to paragraph.substring(cursor, splitEnd))
      cursor = splitEnd
    }
    return chunks
  }

  private fun closeSessionLocked() {
    pendingDeferred?.cancel()
    pendingDeferred = null
    runCatching { activeSession?.close() }
    activeSession = null
    activeLocaleTag = null
  }

  override fun close() {
    runCatching { activeSession?.close() }
    activeSession = null
    activeLocaleTag = null
  }
}
