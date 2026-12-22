package com.example.ui.journal

enum class WritingIssueType {
  SPELLING,
  GRAMMAR,
  STYLE,
}

data class WritingIssueSpan(
  val start: Int,
  val end: Int,
  val type: WritingIssueType,
  val originalText: String,
  val suggestions: List<String> = emptyList(),
  val reason: String? = null,
)

data class WritingFeedbackCapabilities(
  val androidSdkInt: Int,
  val activeLanguageTag: String,
  val systemSpellCheckerAvailable: Boolean,
  val systemGrammarSupported: Boolean,
  val localEnglishGrammarAvailable: Boolean,
  val localTypoFallbackActive: Boolean,
  val hunspellDictionaryLoaded: Boolean = false,
  val hunspellEntryCount: Int = 0,
  val hunspellErrorMessage: String? = null,
)

data class WritingFeedbackResult(
  val annotations: List<WritingIssueSpan> = emptyList(),
  val capabilities: WritingFeedbackCapabilities,
)
