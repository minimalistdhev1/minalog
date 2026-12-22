package com.example.ui.journal

import java.util.Locale

/**
 * Deterministic, rule-based offline English grammar, punctuation, and style checker.
 *
 * Strictly skips list markers (`1. `, `• `, `* `, `- `), URLs, and emails. Returns empty for
 * languages without a verified local rule set.
 */
object LocalGrammarChecker {

  private val duplicatedErrorWords =
    setOf(
      "the", "a", "an", "is", "are", "was", "were", "to", "of", "in", "on", "at", "for",
      "with", "from", "and", "or", "but", "this", "these", "those", "their", "your",
      "its", "it's", "i", "we", "they", "he", "she", "you", "my", "our", "his", "her",
      "be", "been", "had", "has", "have", "can", "will", "not",
    )

  private val silentHPrefixes = listOf("hour", "honest", "honor", "honour", "heir")
  private val consonantSoundUOrOExceptions =
    listOf(
      "uni", "use", "usu", "ute", "ukulele", "uran", "usurp", "utop", "eu", "one", "once",
    )

  private val pastTimeMarkers =
    Regex("\\b(yesterday|last\\s+(night|week|month|year|monday|tuesday|wednesday|thursday|friday|saturday|sunday)|\\d+\\s+(days?|weeks?|months?|years?)\\s+ago)\\b", RegexOption.IGNORE_CASE)

  private val thirdPersonSingularVerbs =
    mapOf(
      "go" to ("goes" to "went"),
      "do" to ("does" to "did"),
      "have" to ("has" to "had"),
      "walk" to ("walks" to "walked"),
      "run" to ("runs" to "ran"),
      "make" to ("makes" to "made"),
      "take" to ("takes" to "took"),
      "come" to ("comes" to "came"),
      "like" to ("likes" to "liked"),
      "want" to ("wants" to "wanted"),
      "need" to ("needs" to "needed"),
      "work" to ("works" to "worked"),
      "play" to ("plays" to "played"),
      "eat" to ("eats" to "ate"),
      "see" to ("sees" to "saw"),
      "buy" to ("buys" to "bought"),
      "write" to ("writes" to "wrote"),
      "read" to ("reads" to "read"),
      "know" to ("knows" to "knew"),
      "think" to ("thinks" to "thought"),
      "feel" to ("feels" to "felt"),
      "live" to ("lives" to "lived"),
      "seem" to ("seems" to "seemed"),
      "help" to ("helps" to "helped"),
      "give" to ("gives" to "gave"),
      "keep" to ("keeps" to "kept"),
      "start" to ("starts" to "started"),
      "stop" to ("stops" to "stopped"),
      "try" to ("tries" to "tried"),
      "use" to ("uses" to "used"),
      "say" to ("says" to "said"),
      "tell" to ("tells" to "told"),
      "get" to ("gets" to "got"),
      "look" to ("looks" to "looked"),
      "sleep" to ("sleeps" to "slept"),
      "bring" to ("brings" to "brought"),
      "send" to ("sends" to "sent"),
      "meet" to ("meets" to "met"),
      "study" to ("studies" to "studied"),
    )

  private val basePastTenseVerbs =
    mapOf(
      "go" to "went",
      "eat" to "ate",
      "see" to "saw",
      "buy" to "bought",
      "come" to "came",
      "write" to "wrote",
      "take" to "took",
      "make" to "made",
      "give" to "gave",
      "bring" to "brought",
      "meet" to "met",
      "sleep" to "slept",
      "send" to "sent",
      "tell" to "told",
    )

  private val stylePhraseRules: List<Triple<Regex, String, String>> =
    listOf(
      Triple(Regex("\\bvery\\s+unique\\b", RegexOption.IGNORE_CASE), "unique", "'Unique' already means one of a kind"),
      Triple(Regex("\\bin\\s+order\\s+to\\b", RegexOption.IGNORE_CASE), "to", "Concise alternative"),
      Triple(Regex("\\bdue\\s+to\\s+the\\s+fact\\s+that\\b", RegexOption.IGNORE_CASE), "because", "Concise alternative"),
      Triple(Regex("\\bat\\s+this\\s+point\\s+in\\s+time\\b", RegexOption.IGNORE_CASE), "now", "Concise alternative"),
      Triple(Regex("\\beach\\s+and\\s+every\\b", RegexOption.IGNORE_CASE), "each", "Redundant phrase"),
      Triple(Regex("\\bbasic\\s+fundamentals\\b", RegexOption.IGNORE_CASE), "fundamentals", "Redundant phrase"),
      Triple(Regex("\\bvery\\s+very\\b", RegexOption.IGNORE_CASE), "very", "Repeated intensifier"),
      Triple(Regex("\\breally\\s+really\\b", RegexOption.IGNORE_CASE), "really", "Repeated intensifier"),
      Triple(Regex("\\bend\\s+result\\b", RegexOption.IGNORE_CASE), "result", "Redundant modifier"),
      Triple(Regex("\\bpast\\s+history\\b", RegexOption.IGNORE_CASE), "history", "Redundant modifier"),
      Triple(Regex("\\bfree\\s+gift\\b", RegexOption.IGNORE_CASE), "gift", "Redundant modifier"),
    )

  private val repeatedWordRegex = Regex("\\b([A-Za-z']+)\\s+([A-Za-z']+)\\b")
  private val articleWordRegex = Regex("\\b([Aa][Nn]?)([ \\t]+)([A-Za-z][A-Za-z'-]*)\\b")
  private val urlOrEmailRegex = Regex("https?://\\S+|www\\.\\S+|\\S+@\\S+\\.\\S+")
  private val missingSpaceAfterPunctRegex = Regex("(?<=\\p{L})([,;])(?=\\p{L})")
  private val doubleSpaceRegex = Regex("(?<=\\S) {2,}(?=\\S)")
  private val lowercaseAfterSentenceEndRegex = Regex("([.!?])([ \\t]+)([a-z])(?=[a-zA-Z])")
  private val lowercasePronounIRegex = Regex("(?<![A-Za-z0-9'.-])\\bi(?:'(m|ve|ll|d))?\\b(?![@./])")

  private val thirdPersonVerbRegex =
    Regex(
      "(?:^|[.!?;:\\n]\\s+)\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(${thirdPersonSingularVerbs.keys.joinToString("|")})\\b"
    )

  private val pluralPastTenseRegex =
    Regex(
      "(?:^|[.!?;:\\n]\\s+)\\b(I|[Ww]e|[Tt]hey|[Yy]ou)([ \\t]+)(${basePastTenseVerbs.keys.joinToString("|")})\\b"
    )

  private val clauseStartSubjectVerbRules: List<Pair<Regex, (MatchResult) -> WritingIssueSpan?>> =
    listOf(
      Regex("(?:^|[.!?;:\\n]\\s+)\\b(I)([ \\t]+)(is|are)\\b") to { m ->
        span(m, 1, 3, "I am", "Subject-verb agreement: use 'am' with 'I'")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b(I)([ \\t]+)(has)\\b") to { m ->
        span(m, 1, 3, "I have", "Subject-verb agreement: use 'have' with 'I'")
      },
      Regex("\\b(I)([ \\t]+)(has)\\b") to { m ->
        span(m, 1, 3, "I have", "Subject-verb agreement: use 'have' with 'I'")
      },
      Regex("\\b(I|[Ww]e|[Tt]hey|[Yy]ou)([ \\t]+)(doesn't)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj don't", "Subject-verb agreement: use 'don't' with '$subj'")
      },
      Regex("\\b([Tt]his|[Tt]hat)([ \\t]+)(are|were)\\b") to { m ->
        val subj = m.groupValues[1]
        val fix = if (m.groupValues[3].equals("are", true)) "is" else "was"
        span(m, 1, 3, "$subj $fix", "Subject-verb agreement: '$subj' is singular")
      },
      Regex("\\b([Tt]hese|[Tt]hose)([ \\t]+)(is|was)\\b") to { m ->
        val subj = m.groupValues[1]
        val fix = if (m.groupValues[3].equals("is", true)) "are" else "were"
        span(m, 1, 3, "$subj $fix", "Subject-verb agreement: '$subj' is plural")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Tt]hey|[Ww]e|[Yy]ou)([ \\t]+)(is)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj are", "Subject-verb agreement")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Tt]hey|[Ww]e|[Yy]ou)([ \\t]+)(was)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj were", "Subject-verb agreement")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Tt]hey|[Ww]e|[Yy]ou)([ \\t]+)(has)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj have", "Subject-verb agreement")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(are)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj is", "Subject-verb agreement")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(were)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj was", "Subject-verb agreement")
      },
      Regex("\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(don't)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj doesn't", "Subject-verb agreement")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Tt]here)([ \\t]+)(is)([ \\t]+)(many|several|two|three|four|five|multiple)\\b") to
        { m ->
          val start = m.groups[1]!!.range.first
          val end = m.groups[5]!!.range.last + 1
          val thereWord = m.groupValues[1]
          val quantifier = m.groupValues[5]
          WritingIssueSpan(
            start = start,
            end = end,
            type = WritingIssueType.GRAMMAR,
            originalText = "$thereWord ${m.groupValues[3]} $quantifier",
            suggestions = listOf("$thereWord are $quantifier"),
            reason = "Plural verb agreement",
          )
        },
      // Missing auxiliary verb rules (e.g., "I going", "She going", "I been")
      Regex("(?:^|[.!?;:\\n]\\s+)\\b(I)([ \\t]+)(going)\\b") to { m ->
        span(m, 1, 3, "I am going", "Missing helper verb 'am'")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(going)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj is going", "Missing helper verb 'is'")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Ww]e|[Tt]hey|[Yy]ou)([ \\t]+)(going)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj are going", "Missing helper verb 'are'")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b(I|[Ww]e|[Tt]hey|[Yy]ou)([ \\t]+)(been)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj have been", "Missing helper verb 'have'")
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Hh]e|[Ss]he|[Ii]t)([ \\t]+)(been)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj has been", "Missing helper verb 'has'")
      },
    )

  private val contextualRules: List<Pair<Regex, (MatchResult) -> WritingIssueSpan?>> =
    listOf(
      Regex("\\b([Ss]hould|[Cc]ould|[Ww]ould|[Mm]ust|[Mm]ight)([ \\t]+)(of)\\b(?![ \\t]+course\\b)") to
        { m ->
          val modal = m.groupValues[1]
          WritingIssueSpan(
            start = m.groups[1]!!.range.first,
            end = m.groups[3]!!.range.last + 1,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$modal have"),
            reason = "Use 'have' instead of 'of' after modal verbs",
          )
        },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Tt]heir)([ \\t]+)(is|are|was|were)\\b") to { m ->
        val theirWord = m.groupValues[1]
        val verb = m.groupValues[3]
        val thereWord = if (theirWord.first().isUpperCase()) "There" else "there"
        span(m, 1, 3, "$thereWord $verb", "Contextual confusion: 'there' vs 'their'")
      },
      Regex(
        "\\b([Bb]etter|[Mm]ore|[Ll]ess|[Rr]ather|[Oo]ther|[Gg]reater|[Bb]igger|[Ss]maller|[Hh]igher|[Ll]ower|[Ff]aster|[Ss]lower|[Ee]asier|[Hh]arder)([ \\t]+)(then)(?=[ \\t]+[A-Za-z])\\b"
      ) to { m ->
        val comp = m.groupValues[1]
        WritingIssueSpan(
          start = m.groups[1]!!.range.first,
          end = m.groups[3]!!.range.last + 1,
          type = WritingIssueType.GRAMMAR,
          originalText = m.value,
          suggestions = listOf("$comp than"),
          reason = "Use 'than' in comparisons",
        )
      },
      Regex("\\b([Ii]ts)([ \\t]+)(going[ \\t]+to|been|not|very|really)\\b") to { m ->
        val itsWord = m.groupValues[1]
        val rest = m.groupValues[3]
        val replacement = if (itsWord.first().isUpperCase()) "It's $rest" else "it's $rest"
        WritingIssueSpan(
          start = m.groups[1]!!.range.first,
          end = m.groups[3]!!.range.last + 1,
          type = WritingIssueType.GRAMMAR,
          originalText = m.value,
          suggestions = listOf(replacement),
          reason = "Contraction 'it's' (it is / it has) expected",
        )
      },
      Regex("\\b(is|was|are|were|way|far)([ \\t]+)(to)([ \\t]+)(much|many)\\b", RegexOption.IGNORE_CASE) to
        { m ->
          val prefix = m.groupValues[1]
          val qty = m.groupValues[5]
          WritingIssueSpan(
            start = m.groups[1]!!.range.first,
            end = m.groups[5]!!.range.last + 1,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$prefix too $qty"),
            reason = "Use 'too' for excess quantity",
          )
        },
      Regex("\\b(will|don't|didn't|won't|can't|couldn't|wouldn't|shouldn't|to)([ \\t]+)(loose)\\b(?![ \\t]+(ends?|change|leaf|leaves|fabric|fitting|knit|stones?))", RegexOption.IGNORE_CASE) to
        { m ->
          val prefix = m.groupValues[1]
          val looseWord = m.groupValues[3]
          val loseWord = if (looseWord.first().isUpperCase()) "Lose" else "lose"
          WritingIssueSpan(
            start = m.groups[1]!!.range.first,
            end = m.groups[3]!!.range.last + 1,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$prefix $loseWord"),
            reason = "Use verb 'lose' instead of 'loose'",
          )
        },
      Regex("\\b(loose)([ \\t]+)(weight|control|sleep|hope|track|sight|focus|patience|it)\\b", RegexOption.IGNORE_CASE) to
        { m ->
          val looseWord = m.groupValues[1]
          val noun = m.groupValues[3]
          val loseWord = if (looseWord.first().isUpperCase()) "Lose" else "lose"
          WritingIssueSpan(
            start = m.groups[1]!!.range.first,
            end = m.groups[3]!!.range.last + 1,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$loseWord $noun"),
            reason = "Use verb 'lose' instead of 'loose'",
          )
        },
      Regex("\\b([Tt]he|[Aa]n)([ \\t]+)(affect)([ \\t]+)(of|on)\\b") to { m ->
        val art = m.groupValues[1]
        val prep = m.groupValues[5]
        WritingIssueSpan(
          start = m.groups[1]!!.range.first,
          end = m.groups[5]!!.range.last + 1,
          type = WritingIssueType.GRAMMAR,
          originalText = m.value,
          suggestions = listOf("$art effect $prep"),
          reason = "Use noun 'effect' instead of verb 'affect'",
        )
      },
      Regex("(?:^|[.!?;:\\n]\\s+)\\b([Yy]our)([ \\t]+)(welcome)(?=[.!?,;:\\n]|$)") to { m ->
        val yourWord = m.groupValues[1]
        val replacement = if (yourWord.first().isUpperCase()) "You're welcome" else "you're welcome"
        span(m, 1, 3, replacement, "Use contraction 'you're welcome'")
      },
      Regex("\\b([Dd]idn't|[Dd]id\\s+not|[Dd]on't|[Dd]oesn't)([ \\t]+)(went)\\b") to { m ->
        span(m, 1, 3, "${m.groupValues[1]} go", "Use base verb 'go' after '${m.groupValues[1]}'")
      },
      Regex("\\b([Ww]e|[Tt]hey|[Yy]ou|I)([ \\t]+)(has)\\b") to { m ->
        val subj = m.groupValues[1]
        span(m, 1, 3, "$subj have", "Subject-verb agreement: use 'have' with '$subj'")
      },
    )

  private fun span(
    m: MatchResult,
    firstGroup: Int,
    lastGroup: Int,
    suggestion: String,
    reason: String,
  ): WritingIssueSpan {
    val start = m.groups[firstGroup]!!.range.first
    val end = m.groups[lastGroup]!!.range.last + 1
    val orig =
      buildString {
        for (i in firstGroup..lastGroup) append(m.groupValues[i])
      }
    return WritingIssueSpan(
      start = start,
      end = end,
      type = WritingIssueType.GRAMMAR,
      originalText = orig,
      suggestions = listOf(suggestion),
      reason = reason,
    )
  }

  fun checkParagraph(paragraph: String, locale: Locale): List<WritingIssueSpan> {
    if (paragraph.isBlank()) return emptyList()
    if (!locale.language.equals("en", ignoreCase = true)) return emptyList()

    val markerOffset = AutoListFormatter.markerPrefixLength(paragraph)
    val effectiveText =
      if (markerOffset > 0 && markerOffset <= paragraph.length) {
        paragraph.substring(markerOffset)
      } else {
        paragraph
      }
    if (effectiveText.isBlank()) return emptyList()

    val excludedRanges = urlOrEmailRegex.findAll(effectiveText).map { it.range }.toList()
    fun overlapsExcluded(start: Int, end: Int): Boolean =
      excludedRanges.any { start <= it.last && end > it.first }

    val results = mutableListOf<WritingIssueSpan>()
    val hasPastTimeMarker = pastTimeMarkers.containsMatchIn(effectiveText)

    // 1. Duplicated consecutive words
    for (m in repeatedWordRegex.findAll(effectiveText)) {
      val first = m.groupValues[1]
      val second = m.groupValues[2]
      if (!first.equals(second, ignoreCase = true)) continue
      val lower = first.lowercase(Locale.ROOT)
      if (!duplicatedErrorWords.contains(lower)) continue
      val start = m.range.first
      val end = m.range.last + 1
      if (overlapsExcluded(start, end)) continue
      results.add(
        WritingIssueSpan(
          start = start + markerOffset,
          end = end + markerOffset,
          type = WritingIssueType.GRAMMAR,
          originalText = m.value,
          suggestions = listOf(first),
          reason = "Repeated word",
        )
      )
    }

    // 2. Indefinite article 'a' vs 'an'
    for (m in articleWordRegex.findAll(effectiveText)) {
      val article = m.groupValues[1]
      val nextWord = m.groupValues[3]
      val start = m.range.first
      val end = m.range.last + 1
      if (overlapsExcluded(start, end)) continue
      if (nextWord.length >= 2 && nextWord.all { !it.isLetter() || it.isUpperCase() }) continue

      val nextLower = nextWord.lowercase(Locale.ROOT)
      val startsWithVowelSound =
        when {
          silentHPrefixes.any { nextLower.startsWith(it) } -> true
          consonantSoundUOrOExceptions.any { nextLower.startsWith(it) } -> false
          nextLower.firstOrNull() in setOf('a', 'e', 'i', 'o', 'u') -> true
          else -> false
        }

      val isAn = article.equals("an", ignoreCase = true)
      if (!isAn && startsWithVowelSound) {
        val fixedArticle = if (article.first().isUpperCase()) "An" else "an"
        results.add(
          WritingIssueSpan(
            start = start + markerOffset,
            end = end + markerOffset,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$fixedArticle $nextWord"),
            reason = "Use 'an' before a vowel sound",
          )
        )
      } else if (isAn && !startsWithVowelSound) {
        val fixedArticle = if (article.first().isUpperCase()) "A" else "a"
        results.add(
          WritingIssueSpan(
            start = start + markerOffset,
            end = end + markerOffset,
            type = WritingIssueType.GRAMMAR,
            originalText = m.value,
            suggestions = listOf("$fixedArticle $nextWord"),
            reason = "Use 'a' before a consonant sound",
          )
        )
      }
    }

    // 3. Third-person singular verb agreement & past-time marker tense mismatch (e.g. "She go to school yesterday.")
    for (m in thirdPersonVerbRegex.findAll(effectiveText)) {
      val subj = m.groupValues[1]
      val space = m.groupValues[2]
      val verb = m.groupValues[3]
      val forms = thirdPersonSingularVerbs[verb.lowercase(Locale.ROOT)] ?: continue
      val start = m.groups[1]!!.range.first
      val end = m.groups[3]!!.range.last + 1
      if (overlapsExcluded(start, end)) continue
      val suggestions =
        if (hasPastTimeMarker) listOf("$subj ${forms.second}", "$subj ${forms.first}")
        else listOf("$subj ${forms.first}")
      val reason =
        if (hasPastTimeMarker) "Verb tense or agreement mismatch with past time reference"
        else "Subject-verb agreement: add third-person form after '$subj'"
      results.add(
        WritingIssueSpan(
          start = start + markerOffset,
          end = end + markerOffset,
          type = WritingIssueType.GRAMMAR,
          originalText = "$subj$space$verb",
          suggestions = suggestions.distinct(),
          reason = reason,
        )
      )
    }

    // 4. Past-time marker with base irregular verb ("I go yesterday", "We eat last night")
    if (hasPastTimeMarker) {
      for (m in pluralPastTenseRegex.findAll(effectiveText)) {
        val subj = m.groupValues[1]
        val space = m.groupValues[2]
        val verb = m.groupValues[3]
        val pastForm = basePastTenseVerbs[verb.lowercase(Locale.ROOT)] ?: continue
        val start = m.groups[1]!!.range.first
        val end = m.groups[3]!!.range.last + 1
        if (overlapsExcluded(start, end)) continue
        results.add(
          WritingIssueSpan(
            start = start + markerOffset,
            end = end + markerOffset,
            type = WritingIssueType.GRAMMAR,
            originalText = "$subj$space$verb",
            suggestions = listOf("$subj $pastForm"),
            reason = "Past tense verb expected with past time reference",
          )
        )
      }
    }

    // 5. General subject-verb agreement & missing auxiliary verbs
    for ((regex, builder) in clauseStartSubjectVerbRules) {
      for (m in regex.findAll(effectiveText)) {
        val s = builder(m) ?: continue
        if (!overlapsExcluded(s.start, s.end)) {
          results.add(s.copy(start = s.start + markerOffset, end = s.end + markerOffset))
        }
      }
    }

    // 6. Contextual confusions
    for ((regex, builder) in contextualRules) {
      for (m in regex.findAll(effectiveText)) {
        val s = builder(m) ?: continue
        if (!overlapsExcluded(s.start, s.end)) {
          results.add(s.copy(start = s.start + markerOffset, end = s.end + markerOffset))
        }
      }
    }

    // 7. Lowercase pronoun 'i' / 'i'm' / 'i've' / 'i'll' / 'i'd'
    for (m in lowercasePronounIRegex.findAll(effectiveText)) {
      val start = m.range.first
      val end = m.range.last + 1
      if (overlapsExcluded(start, end)) continue
      val suffix = m.groupValues[1]
      val replacement = if (suffix.isEmpty()) "I" else "I'$suffix"
      results.add(
        WritingIssueSpan(
          start = start + markerOffset,
          end = end + markerOffset,
          type = WritingIssueType.GRAMMAR,
          originalText = m.value,
          suggestions = listOf(replacement),
          reason = "Capitalize pronoun 'I'",
        )
      )
    }

    // 8. Basic punctuation checks
    for (m in doubleSpaceRegex.findAll(effectiveText)) {
      if (overlapsExcluded(m.range.first, m.range.last + 1)) continue
      results.add(
        WritingIssueSpan(
          start = m.range.first + markerOffset,
          end = m.range.last + 1 + markerOffset,
          type = WritingIssueType.STYLE,
          originalText = m.value,
          suggestions = listOf(" "),
          reason = "Extra spaces between words",
        )
      )
    }

    for (m in missingSpaceAfterPunctRegex.findAll(effectiveText)) {
      val p = m.groupValues[1]
      if (overlapsExcluded(m.range.first, m.range.last + 1)) continue
      results.add(
        WritingIssueSpan(
          start = m.range.first + markerOffset,
          end = m.range.last + 1 + markerOffset,
          type = WritingIssueType.GRAMMAR,
          originalText = p,
          suggestions = listOf("$p "),
          reason = "Add a space after '$p'",
        )
      )
    }

    for (m in lowercaseAfterSentenceEndRegex.findAll(effectiveText)) {
      val start = m.groups[3]!!.range.first
      val end = m.groups[3]!!.range.last + 1
      if (overlapsExcluded(start, end)) continue
      val lowerChar = m.groupValues[3]
      results.add(
        WritingIssueSpan(
          start = start + markerOffset,
          end = end + markerOffset,
          type = WritingIssueType.GRAMMAR,
          originalText = lowerChar,
          suggestions = listOf(lowerChar.uppercase(Locale.ROOT)),
          reason = "Capitalize start of sentence",
        )
      )
    }

    // 9. Optional style hints (Amber underline)
    for ((regex, replacement, reason) in stylePhraseRules) {
      for (m in regex.findAll(effectiveText)) {
        val start = m.range.first
        val end = m.range.last + 1
        if (overlapsExcluded(start, end)) continue
        val orig = m.value
        val casedReplacement =
          if (orig.firstOrNull()?.isUpperCase() == true) {
            replacement.replaceFirstChar { it.titlecase(Locale.ROOT) }
          } else {
            replacement
          }
        results.add(
          WritingIssueSpan(
            start = start + markerOffset,
            end = end + markerOffset,
            type = WritingIssueType.STYLE,
            originalText = orig,
            suggestions = listOf(casedReplacement),
            reason = reason,
          )
        )
      }
    }

    return results
  }
}
