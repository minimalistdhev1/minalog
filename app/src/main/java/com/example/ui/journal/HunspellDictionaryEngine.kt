package com.example.ui.journal

import android.content.Context
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Pure-Kotlin offline Hunspell/MySpell dictionary engine for the bundled en_GB affix and
 * dictionary assets.
 *
 * Parses standard directives used by en_GB.aff: SET, TRY, ICONV, NOSUGGEST, ONLYINCOMPOUND,
 * COMPOUNDRULE (numeric ordinals), WORDCHARS, REP, PFX, and SFX (including cross-product rules).
 *
 * Stems are stored directly from the asset stream with interned flag strings to stay lightweight
 * on budget/Android Go devices while keeping zero dictionary data in Room/SQLite/SharedPreferences.
 */
class HunspellDictionaryEngine(
  private val affStreamProvider: () -> InputStream?,
  private val dicStreamProvider: () -> InputStream?,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  constructor(
    context: Context,
    affAssetName: String = DEFAULT_AFF_ASSET,
    dicAssetName: String = DEFAULT_DIC_ASSET,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  ) : this(
    affStreamProvider = { context.applicationContext.assets.open(affAssetName) },
    dicStreamProvider = { context.applicationContext.assets.open(dicAssetName) },
    ioDispatcher = ioDispatcher,
  )

  private data class AffixRule(
    val flag: Char,
    val crossProduct: Boolean,
    val strip: String,
    val affix: String,
    val conditionPattern: Regex?,
    val rawCondition: String,
  ) {
    fun matchesStemCondition(stem: String): Boolean {
      if (rawCondition == ".") return true
      val pattern = conditionPattern ?: return false
      return pattern.containsMatchIn(stem)
    }
  }

  private data class DictionaryData(
    // Exact lowercase words -> interned flag string (empty string means present without flags).
    val lowerStems: HashMap<String, String>,
    // Proper nouns / case-sensitive capitalized words (exact case -> interned flag string).
    val properStems: HashMap<String, String>,
    val prefixesByFlag: Map<Char, List<AffixRule>>,
    val suffixesByFlag: Map<Char, List<AffixRule>>,
    // Reverse lookup index keyed by affix string for O(1) morphological stripping.
    val prefixesByAffix: Map<String, List<AffixRule>>,
    val suffixesByAffix: Map<String, List<AffixRule>>,
    val maxPrefixLen: Int,
    val maxSuffixLen: Int,
    val repRules: List<Pair<String, String>>,
    val iconvRules: List<Pair<String, String>>,
    val tryChars: String,
    val noSuggestFlag: Char?,
    val onlyInCompoundFlag: Char?,
    val entryCount: Int,
  )

  private val loadMutex = Mutex()
  @Volatile private var loadedData: DictionaryData? = null
  @Volatile private var loadAttempted = false
  @Volatile var lastError: String? = null
    private set

  val isLoaded: Boolean
    get() = loadedData != null

  val entryCount: Int
    get() = loadedData?.entryCount ?: 0

  suspend fun ensureLoaded(): Boolean {
    if (loadedData != null) return true
    if (loadAttempted) return false
    return loadMutex.withLock {
      if (loadedData != null) return@withLock true
      if (loadAttempted) return@withLock false
      loadAttempted = true
      withContext(ioDispatcher) {
        runCatching { parseDictionary() }
          .onSuccess { parsed ->
            loadedData = parsed
            lastError = null
          }
          .onFailure { err ->
            loadedData = null
            lastError = err.message ?: "Unable to load en_GB dictionary assets."
          }
          .isSuccess
      }
    }
  }

  fun isWordCorrect(
    rawWord: String,
    personalDictionary: Set<String> = emptySet(),
    ignoredWords: Set<String> = emptySet(),
  ): Boolean {
    val data = loadedData ?: return true
    val normalized = normalizeInput(rawWord, data)
    if (normalized.isEmpty()) return true
    val lower = normalized.lowercase(Locale.ROOT)
    if (lower in personalDictionary || lower in ignoredWords) return true
    if (shouldSkipToken(normalized)) return true
    if (matchesOrdinalCompoundRule(lower)) return true
    if (isValidInData(normalized, lower, data, allowNoSuggest = true)) return true
    // Handle common English possessives & contractions cleanly
    if (checkPossessiveOrContraction(normalized, lower, data)) return true
    // Handle hyphenated compounds where every part is valid (e.g., offline-first, well-being)
    if (normalized.contains('-')) {
      val parts = normalized.split('-').filter { it.isNotEmpty() }
      if (parts.size >= 2 && parts.all { part ->
          val partLower = part.lowercase(Locale.ROOT)
          partLower in personalDictionary ||
            matchesOrdinalCompoundRule(partLower) ||
            shouldSkipToken(part) ||
            isValidInData(part, partLower, data, allowNoSuggest = true)
        }
      ) {
        return true
      }
    }
    return false
  }

  fun suggest(
    rawWord: String,
    maxSuggestions: Int = 5,
    personalDictionary: Set<String> = emptySet(),
  ): List<String> {
    val data = loadedData ?: return emptyList()
    val normalized = normalizeInput(rawWord, data)
    if (normalized.isEmpty()) return emptyList()
    val lower = normalized.lowercase(Locale.ROOT)

    val seen = LinkedHashSet<String>()
    fun addCandidate(cand: String) {
      if (cand.isBlank() || cand.equals(normalized, ignoreCase = true)) return
      val formatted = matchCase(normalized, cand)
      if (formatted != normalized) {
        seen.add(formatted)
      }
    }

    // 1. Personal dictionary close matches
    for (personal in personalDictionary) {
      if (personal.length in (lower.length - 1)..(lower.length + 1) &&
        damerauLevenshtein(lower, personal) <= 1
      ) {
        addCandidate(personal)
      }
    }

    // 2. Hunspell REP rules (e.g., f->ph, ie->ei, tion->sion)
    for ((from, to) in data.repRules) {
      var idx = lower.indexOf(from)
      while (idx >= 0) {
        val candidate = lower.substring(0, idx) + to + lower.substring(idx + from.length)
        if (isValidSuggestionCandidate(candidate, data)) {
          addCandidate(candidate)
        }
        idx = lower.indexOf(from, idx + 1)
      }
      if (seen.size >= maxSuggestions * 2) break
    }

    // 3. Edit distance 1 candidates (deletions, transpositions, replacements, insertions)
    val edits1 = generateEdits1(lower, data.tryChars)
    for (cand in edits1) {
      if (isValidSuggestionCandidate(cand, data)) {
        addCandidate(cand)
        if (seen.size >= maxSuggestions * 3) break
      }
    }

    // 4. Common British/phonetic edits & edit-distance-2 fallback for short/medium words
    if (seen.size < maxSuggestions && lower.length in 3..12) {
      // Check capitalized proper noun form too (e.g. "london" -> "London")
      val titled = lower.replaceFirstChar { it.titlecase(Locale.ROOT) }
      if (data.properStems.containsKey(titled)) {
        seen.add(titled)
      }
      // Check common double-letter / vowel-swap edit-2 on top subset
      val extraCands = generateTargetedEdits2(lower)
      for (cand in extraCands) {
        if (isValidSuggestionCandidate(cand, data)) {
          addCandidate(cand)
          if (seen.size >= maxSuggestions * 3) break
        }
      }
    }

    return seen
      .sortedWith(
        compareBy<String> { damerauLevenshtein(lower, it.lowercase(Locale.ROOT)) }
          .thenBy { if (it.firstOrNull()?.lowercaseChar() == lower.firstOrNull()) 0 else 1 }
          .thenBy { kotlin.math.abs(it.length - lower.length) }
      )
      .take(maxSuggestions)
  }

  fun checkParagraph(
    paragraph: String,
    locale: Locale,
    personalDictionary: Set<String> = emptySet(),
    ignoredWords: Set<String> = emptySet(),
  ): List<WritingIssueSpan> {
    if (paragraph.isBlank()) return emptyList()
    if (!locale.language.equals("en", ignoreCase = true)) return emptyList()
    if (loadedData == null) return emptyList()

    val normalizedPersonal = personalDictionary.map { it.lowercase(Locale.ROOT) }.toSet()
    val normalizedIgnored = ignoredWords.map { it.lowercase(Locale.ROOT) }.toSet()
    val maskedParagraph = maskListMarkersAndUrls(paragraph)
    val results = mutableListOf<WritingIssueSpan>()

    for (match in WORD_REGEX.findAll(maskedParagraph)) {
      val token = match.value.trim('\'', '’', '-')
      if (token.isEmpty()) continue
      val leadingTrim = match.value.indexOf(token)
      val start = match.range.first + leadingTrim
      val end = start + token.length
      if (token.length <= 1) continue
      if (shouldSkipToken(token)) continue
      if (isWordCorrect(token, normalizedPersonal, normalizedIgnored)) continue

      // Check high-precision typo table first so classic transpositions get top-ranked fix
      val fallbackSugs = LocalSpellingFallbackDictionary.suggestionsFor(token, locale)
      val engineSugs = suggest(token, maxSuggestions = 5, personalDictionary = normalizedPersonal)
      val combined = (fallbackSugs + engineSugs).distinct().take(5)

      results.add(
        WritingIssueSpan(
          start = start,
          end = end,
          type = WritingIssueType.SPELLING,
          originalText = paragraph.substring(start, end),
          suggestions = combined,
          reason = "Possible spelling mistake",
        )
      )
    }
    return results
  }

  private fun parseDictionary(): DictionaryData {
    val affStream =
      affStreamProvider() ?: throw IllegalStateException("Missing asset: $DEFAULT_AFF_ASSET")
    val dicStream =
      dicStreamProvider() ?: throw IllegalStateException("Missing asset: $DEFAULT_DIC_ASSET")

    val iconvRules = mutableListOf<Pair<String, String>>()
    val repRules = mutableListOf<Pair<String, String>>()
    var tryChars = DEFAULT_TRY_CHARS
    var noSuggestFlag: Char? = null
    var onlyInCompoundFlag: Char? = null

    val pfxHeaders = mutableMapOf<Char, Boolean>()
    val sfxHeaders = mutableMapOf<Char, Boolean>()
    val prefixesByFlag = mutableMapOf<Char, MutableList<AffixRule>>()
    val suffixesByFlag = mutableMapOf<Char, MutableList<AffixRule>>()

    BufferedReader(InputStreamReader(affStream, StandardCharsets.UTF_8)).use { reader ->
      reader.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEach
        val parts = line.split(WHITESPACE_REGEX)
        if (parts.isEmpty()) return@forEach

        when (parts[0]) {
          "TRY" -> if (parts.size >= 2) tryChars = parts[1]
          "NOSUGGEST" -> if (parts.size >= 2 && parts[1].isNotEmpty()) noSuggestFlag = parts[1][0]
          "ONLYINCOMPOUND" ->
            if (parts.size >= 2 && parts[1].isNotEmpty()) onlyInCompoundFlag = parts[1][0]
          "ICONV" -> if (parts.size >= 3 && parts[1].toIntOrNull() == null) {
            iconvRules.add(parts[1] to parts[2])
          }
          "REP" -> if (parts.size >= 3 && parts[1].toIntOrNull() == null) {
            val from = if (parts[1] == "_") " " else parts[1]
            val to = if (parts[2] == "_") " " else parts[2]
            repRules.add(from to to)
          }
          "PFX" -> {
            if (parts.size >= 4 && (parts[2] == "Y" || parts[2] == "N")) {
              val flag = parts[1][0]
              pfxHeaders[flag] = (parts[2] == "Y")
            } else if (parts.size >= 5) {
              val flag = parts[1][0]
              val strip = if (parts[2] == "0") "" else parts[2]
              val affixRaw = parts[3].substringBefore('/')
              val affix = if (affixRaw == "0") "" else affixRaw
              val rawCond = parts[4]
              val pattern = compileCondition(rawCond, isPrefix = true)
              val rule =
                AffixRule(
                  flag = flag,
                  crossProduct = pfxHeaders[flag] == true,
                  strip = strip,
                  affix = affix,
                  conditionPattern = pattern,
                  rawCondition = rawCond,
                )
              prefixesByFlag.getOrPut(flag) { mutableListOf() }.add(rule)
            }
          }
          "SFX" -> {
            if (parts.size >= 4 && (parts[2] == "Y" || parts[2] == "N")) {
              val flag = parts[1][0]
              sfxHeaders[flag] = (parts[2] == "Y")
            } else if (parts.size >= 5) {
              val flag = parts[1][0]
              val strip = if (parts[2] == "0") "" else parts[2]
              val affixRaw = parts[3].substringBefore('/')
              val affix = if (affixRaw == "0") "" else affixRaw
              val rawCond = parts[4]
              val pattern = compileCondition(rawCond, isPrefix = false)
              val rule =
                AffixRule(
                  flag = flag,
                  crossProduct = sfxHeaders[flag] == true,
                  strip = strip,
                  affix = affix,
                  conditionPattern = pattern,
                  rawCondition = rawCond,
                )
              suffixesByFlag.getOrPut(flag) { mutableListOf() }.add(rule)
            }
          }
        }
      }
    }

    val prefixesByAffix = mutableMapOf<String, MutableList<AffixRule>>()
    var maxPrefixLen = 0
    for (rules in prefixesByFlag.values) {
      for (rule in rules) {
        if (rule.affix.length > maxPrefixLen) maxPrefixLen = rule.affix.length
        prefixesByAffix.getOrPut(rule.affix) { mutableListOf() }.add(rule)
      }
    }

    val suffixesByAffix = mutableMapOf<String, MutableList<AffixRule>>()
    var maxSuffixLen = 0
    for (rules in suffixesByFlag.values) {
      for (rule in rules) {
        if (rule.affix.length > maxSuffixLen) maxSuffixLen = rule.affix.length
        suffixesByAffix.getOrPut(rule.affix) { mutableListOf() }.add(rule)
      }
    }

    val flagPool = HashMap<String, String>(2048)
    val lowerStems = HashMap<String, String>(90_000)
    val properStems = HashMap<String, String>(24_000)
    var entryCount = 0

    BufferedReader(InputStreamReader(dicStream, StandardCharsets.UTF_8)).use { reader ->
      var isFirstLine = true
      reader.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@forEach
        if (isFirstLine) {
          isFirstLine = false
          if (line.all { it.isDigit() }) return@forEach
        }
        val slashIdx = line.indexOf('/')
        val word = if (slashIdx >= 0) line.substring(0, slashIdx) else line
        if (word.isEmpty()) return@forEach
        val rawFlags = if (slashIdx >= 0) line.substring(slashIdx + 1) else ""
        val internedFlags = flagPool.getOrPut(rawFlags) { rawFlags }
        entryCount++

        val hasUppercase = word.any { it.isUpperCase() }
        if (hasUppercase) {
          val existing = properStems[word]
          properStems[word] =
            if (existing == null || existing == internedFlags) internedFlags
            else mergeFlags(existing, internedFlags, flagPool)
        } else {
          val existing = lowerStems[word]
          lowerStems[word] =
            if (existing == null || existing == internedFlags) internedFlags
            else mergeFlags(existing, internedFlags, flagPool)
        }
      }
    }

    if (entryCount == 0) {
      throw IllegalStateException("Dictionary file en_GB.dic contains no entries.")
    }

    return DictionaryData(
      lowerStems = lowerStems,
      properStems = properStems,
      prefixesByFlag = prefixesByFlag,
      suffixesByFlag = suffixesByFlag,
      prefixesByAffix = prefixesByAffix,
      suffixesByAffix = suffixesByAffix,
      maxPrefixLen = maxPrefixLen,
      maxSuffixLen = maxSuffixLen,
      repRules = repRules,
      iconvRules = iconvRules,
      tryChars = tryChars,
      noSuggestFlag = noSuggestFlag,
      onlyInCompoundFlag = onlyInCompoundFlag,
      entryCount = entryCount,
    )
  }

  private fun mergeFlags(a: String, b: String, pool: HashMap<String, String>): String {
    val sb = StringBuilder(a)
    for (ch in b) {
      if (sb.indexOf(ch) < 0) sb.append(ch)
    }
    val merged = sb.toString()
    return pool.getOrPut(merged) { merged }
  }

  private fun compileCondition(rawCond: String, isPrefix: Boolean): Regex? {
    if (rawCond == ".") return null
    val pattern = if (isPrefix) "^$rawCond" else "$rawCond$"
    return runCatching { Regex(pattern) }.getOrNull()
  }

  private fun normalizeInput(word: String, data: DictionaryData): String {
    var out = word.trim()
    for ((from, to) in data.iconvRules) {
      if (out.contains(from)) out = out.replace(from, to)
    }
    return out
  }

  private fun isValidInData(
    exactWord: String,
    lowerWord: String,
    data: DictionaryData,
    allowNoSuggest: Boolean,
  ): Boolean {
    // 1. Direct stem lookup
    if (hasValidDirectStem(exactWord, lowerWord, data, allowNoSuggest)) return true

    // 2. Suffix stripping (e.g., running -> run, books -> book, happily -> happy)
    val maxSfx = data.maxSuffixLen.coerceAtMost(lowerWord.length)
    for (len in 1..maxSfx) {
      val ending = lowerWord.substring(lowerWord.length - len)
      val rules = data.suffixesByAffix[ending] ?: continue
      val base = lowerWord.substring(0, lowerWord.length - len)
      val exactBase = exactWord.substring(0, exactWord.length - len)
      for (rule in rules) {
        val candidateLower = base + rule.strip
        val candidateExact = exactBase + rule.strip
        if (candidateLower.isEmpty()) continue
        if (!rule.matchesStemCondition(candidateLower)) continue
        val stemFlags = lookupStemFlags(candidateExact, candidateLower, data, allowNoSuggest) ?: continue
        if (stemFlags.indexOf(rule.flag) >= 0) return true
      }
    }

    // 3. Prefix stripping (e.g., unhappy -> happy, redo -> do)
    val maxPfx = data.maxPrefixLen.coerceAtMost(lowerWord.length)
    for (len in 1..maxPfx) {
      val start = lowerWord.substring(0, len)
      val rules = data.prefixesByAffix[start] ?: continue
      val rest = lowerWord.substring(len)
      val exactRest = exactWord.substring(len)
      for (rule in rules) {
        val candidateLower = rule.strip + rest
        val candidateExact = rule.strip + exactRest
        if (candidateLower.isEmpty()) continue
        if (!rule.matchesStemCondition(candidateLower)) continue
        val stemFlags = lookupStemFlags(candidateExact, candidateLower, data, allowNoSuggest) ?: continue
        if (stemFlags.indexOf(rule.flag) >= 0) return true
      }
    }

    // 4. Cross-product (Prefix + Stem + Suffix, e.g., unhappily -> un + happy + ly, replayed)
    for (pLen in 1..maxPfx) {
      val pStr = lowerWord.substring(0, pLen)
      val pRules = data.prefixesByAffix[pStr] ?: continue
      val withoutPfx = lowerWord.substring(pLen)
      val exactWithoutPfx = exactWord.substring(pLen)
      val crossPRules = pRules.filter { it.crossProduct }
      if (crossPRules.isEmpty()) continue

      val sLimit = data.maxSuffixLen.coerceAtMost(withoutPfx.length - 1)
      for (sLen in 1..sLimit) {
        val sStr = withoutPfx.substring(withoutPfx.length - sLen)
        val sRules = data.suffixesByAffix[sStr] ?: continue
        val crossSRules = sRules.filter { it.crossProduct }
        if (crossSRules.isEmpty()) continue

        val middleLower = withoutPfx.substring(0, withoutPfx.length - sLen)
        val middleExact = exactWithoutPfx.substring(0, exactWithoutPfx.length - sLen)
        for (pRule in crossPRules) {
          for (sRule in crossSRules) {
            val stemLower = pRule.strip + middleLower + sRule.strip
            val stemExact = pRule.strip + middleExact + sRule.strip
            if (stemLower.isEmpty()) continue
            if (!pRule.matchesStemCondition(stemLower) || !sRule.matchesStemCondition(stemLower)) {
              continue
            }
            val flags = lookupStemFlags(stemExact, stemLower, data, allowNoSuggest) ?: continue
            if (flags.indexOf(pRule.flag) >= 0 && flags.indexOf(sRule.flag) >= 0) {
              return true
            }
          }
        }
      }
    }

    return false
  }

  private fun hasValidDirectStem(
    exactWord: String,
    lowerWord: String,
    data: DictionaryData,
    allowNoSuggest: Boolean,
  ): Boolean = lookupStemFlags(exactWord, lowerWord, data, allowNoSuggest) != null

  private fun lookupStemFlags(
    exactWord: String,
    lowerWord: String,
    data: DictionaryData,
    allowNoSuggest: Boolean,
  ): String? {
    val noSug = data.noSuggestFlag
    val onlyComp = data.onlyInCompoundFlag

    val lowerFlags = data.lowerStems[lowerWord]
    if (lowerFlags != null) {
      val allowed =
        (allowNoSuggest || noSug == null || lowerFlags.indexOf(noSug) < 0) &&
          (onlyComp == null || lowerFlags.indexOf(onlyComp) < 0)
      if (allowed) return lowerFlags
    }

    // Proper noun check (must keep capitalization or be ALL-CAPS)
    if (exactWord.firstOrNull()?.isUpperCase() == true) {
      val properFlags = data.properStems[exactWord]
      if (properFlags != null) {
        val allowed =
          (allowNoSuggest || noSug == null || properFlags.indexOf(noSug) < 0) &&
            (onlyComp == null || properFlags.indexOf(onlyComp) < 0)
        if (allowed) return properFlags
      }
      val titled = lowerWord.replaceFirstChar { it.titlecase(Locale.ROOT) }
      if (titled != exactWord) {
        val titledFlags = data.properStems[titled]
        if (titledFlags != null && exactWord.all { !it.isLetter() || it.isUpperCase() }) {
          val allowed =
            (allowNoSuggest || noSug == null || titledFlags.indexOf(noSug) < 0) &&
              (onlyComp == null || titledFlags.indexOf(onlyComp) < 0)
          if (allowed) return titledFlags
        }
      }
    }

    return null
  }

  private fun isValidSuggestionCandidate(candidateLower: String, data: DictionaryData): Boolean {
    if (candidateLower.length < 2) return false
    return isValidInData(candidateLower, candidateLower, data, allowNoSuggest = false)
  }

  private fun checkPossessiveOrContraction(
    exactWord: String,
    lowerWord: String,
    data: DictionaryData,
  ): Boolean {
    if (lowerWord.endsWith("'s") && lowerWord.length > 2) {
      val baseExact = exactWord.substring(0, exactWord.length - 2)
      val baseLower = lowerWord.substring(0, lowerWord.length - 2)
      if (isValidInData(baseExact, baseLower, data, allowNoSuggest = true)) return true
    }
    if (lowerWord.endsWith("s'") && lowerWord.length > 2) {
      val baseExact = exactWord.substring(0, exactWord.length - 1)
      val baseLower = lowerWord.substring(0, lowerWord.length - 1)
      if (isValidInData(baseExact, baseLower, data, allowNoSuggest = true)) return true
    }
    return lowerWord in COMMON_CONTRACTIONS
  }

  private fun matchesOrdinalCompoundRule(lower: String): Boolean = ORDINAL_REGEX.matches(lower)

  private fun shouldSkipToken(token: String): Boolean {
    if (token.none { it.isLetter() }) return true
    if (token.any { it.isDigit() } && !ORDINAL_REGEX.matches(token.lowercase(Locale.ROOT))) {
      return true
    }
    // Preserve short ALL-CAPS acronyms (API, UK, NASA, PDF, UI)
    if (token.length in 2..6 && token.all { !it.isLetter() || it.isUpperCase() }) return true
    // Preserve camelCase technical tokens (e.g. DataStore, ViewModel)
    if (token.length >= 4 && token.drop(1).any { it.isUpperCase() } && token.any { it.isLowerCase() }) {
      return true
    }
    return false
  }

  private fun maskListMarkersAndUrls(text: String): String {
    val chars = text.toCharArray()
    for (m in URL_OR_EMAIL_REGEX.findAll(text)) {
      for (i in m.range) chars[i] = ' '
    }
    return String(chars)
  }

  private fun generateEdits1(word: String, tryChars: String): Set<String> {
    val out = LinkedHashSet<String>(word.length * 40)
    val len = word.length
    val alphabet = tryChars.filter { it.isLowerCase() || it == '-' || it == '\'' }.take(28)

    // Deletions
    for (i in 0 until len) {
      out.add(word.substring(0, i) + word.substring(i + 1))
    }
    // Adjacent transpositions
    for (i in 0 until len - 1) {
      if (word[i] != word[i + 1]) {
        out.add(
          word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2)
        )
      }
    }
    // Replacements
    for (i in 0 until len) {
      val orig = word[i]
      for (ch in alphabet) {
        if (ch != orig) {
          out.add(word.substring(0, i) + ch + word.substring(i + 1))
        }
      }
    }
    // Insertions
    for (i in 0..len) {
      for (ch in alphabet) {
        out.add(word.substring(0, i) + ch + word.substring(i))
      }
    }
    return out
  }

  private fun generateTargetedEdits2(word: String): List<String> {
    val out = mutableListOf<String>()
    val vowels = charArrayOf('a', 'e', 'i', 'o', 'u')
    val commonPairs =
      listOf(
        "ie" to "ei",
        "ei" to "ie",
        "er" to "ar",
        "ar" to "er",
        "or" to "er",
        "ance" to "ence",
        "ence" to "ance",
        "ible" to "able",
        "able" to "ible",
        "tion" to "sion",
        "sion" to "tion",
        "ss" to "s",
        "ll" to "l",
        "tt" to "t",
        "mm" to "m",
        "nn" to "n",
        "cc" to "c",
        "pp" to "p",
        "rr" to "r",
      )
    for ((from, to) in commonPairs) {
      val idx = word.indexOf(from)
      if (idx >= 0) {
        out.add(word.substring(0, idx) + to + word.substring(idx + from.length))
      }
    }
    // Try doubling single interior consonants or removing vowel mistakes
    for (i in 1 until word.length - 1) {
      val ch = word[i]
      if (ch in vowels) {
        for (v in vowels) {
          if (v != ch) {
            out.add(word.substring(0, i) + v + word.substring(i + 1))
          }
        }
      } else if (word[i - 1] != ch && word[i + 1] != ch) {
        out.add(word.substring(0, i) + ch + ch + word.substring(i + 1))
      }
    }
    return out
  }

  private fun damerauLevenshtein(a: String, b: String): Int {
    val m = a.length
    val n = b.length
    if (m == 0) return n
    if (n == 0) return m
    val dp = Array(m + 1) { IntArray(n + 1) }
    for (i in 0..m) dp[i][0] = i
    for (j in 0..n) dp[0][j] = j
    for (i in 1..m) {
      for (j in 1..n) {
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        var best =
          minOf(
            dp[i - 1][j] + 1,
            dp[i][j - 1] + 1,
            dp[i - 1][j - 1] + cost,
          )
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
          best = minOf(best, dp[i - 2][j - 2] + 1)
        }
        dp[i][j] = best
      }
    }
    return dp[m][n]
  }

  private fun matchCase(original: String, suggestion: String): String {
    if (suggestion.startsWith("I'")) return suggestion
    if (original.isNotEmpty() && original.all { !it.isLetter() || it.isUpperCase() }) {
      return suggestion.uppercase(Locale.ROOT)
    }
    if (original.firstOrNull()?.isUpperCase() == true && suggestion.firstOrNull()?.isLowerCase() == true) {
      return suggestion.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
    return suggestion
  }

  companion object {
    const val DEFAULT_AFF_ASSET = "en_GB.aff"
    const val DEFAULT_DIC_ASSET = "en_GB.dic"
    private const val DEFAULT_TRY_CHARS = "esianrtolcdugmphbyvkw-'zqjx"
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val WORD_REGEX = Regex("[\\p{L}'’-]+")
    private val URL_OR_EMAIL_REGEX = Regex("https?://\\S+|www\\.\\S+|\\S+@\\S+\\.\\S+")
    private val ORDINAL_REGEX = Regex("^\\d+(st|nd|rd|th)$")
    private val COMMON_CONTRACTIONS =
      setOf(
        "i'm", "i've", "i'll", "i'd",
        "you're", "you've", "you'll", "you'd",
        "he's", "he'll", "he'd", "she's", "she'll", "she'd",
        "it's", "it'll", "it'd",
        "we're", "we've", "we'll", "we'd",
        "they're", "they've", "they'll", "they'd",
        "don't", "doesn't", "didn't", "isn't", "aren't", "wasn't", "weren't",
        "haven't", "hasn't", "hadn't", "won't", "wouldn't", "couldn't", "shouldn't",
        "can't", "cannot", "mustn't", "mightn't", "shan't", "needn't",
        "that's", "what's", "where's", "who's", "there's", "here's", "let's",
        "o'clock", "ma'am", "y'all",
      )
  }
}
