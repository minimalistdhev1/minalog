package com.example.data.preferences

enum class RuledPaperStyle(val displayLabel: String, val description: String) {
  EXERCISE_BOOK(
    "Exercise Book",
    "Horizontal lines with a vertical margin line",
  ),
  JOTTER(
    "Jotter",
    "Clean horizontal lines across the page",
  ),
  DIARY(
    "Diary",
    "Subtle, elegant horizontal writing guidelines",
  );

  companion object {
    fun fromStoredName(raw: String?): RuledPaperStyle {
      return entries.firstOrNull { it.name == raw } ?: JOTTER
    }
  }
}

/**
 * Independent writing-surface settings for Notes or Journals.
 * Both ruledPaperEnabled and bindingEnabled default to false for Notes and Journals.
 */
data class EditorWritingSurfaceConfig(
  val ruledPaperEnabled: Boolean = false,
  val ruledPaperStyle: RuledPaperStyle = RuledPaperStyle.JOTTER,
  val lineColorArgb: Int = DEFAULT_LINE_COLOR_ARGB,
  val marginLineColorArgb: Int = DEFAULT_MARGIN_COLOR_ARGB,
  val lineSpacingExtraDp: Float = 0f,
  val bindingEnabled: Boolean = false,
  val bindingColorArgb: Int = NotebookBindingConfig.DEFAULT_BINDING_COLOR_ARGB,
) {
  companion object {
    // Muted blue-grey line color and classic muted rose-red exercise-book margin line
    const val DEFAULT_LINE_COLOR_ARGB: Int = 0x5564748B.toInt()
    const val DEFAULT_MARGIN_COLOR_ARGB: Int = 0x88C85A5A.toInt()

    val LINE_COLOR_PRESETS: List<Pair<String, Int>> =
      listOf(
        "Slate" to 0x5564748B.toInt(),
        "Blue Ink" to 0x664A77A8.toInt(),
        "Warm Sepia" to 0x668D6E63.toInt(),
        "Forest" to 0x553B6B56.toInt(),
        "Graphite" to 0x66505050.toInt(),
      )

    val MARGIN_COLOR_PRESETS: List<Pair<String, Int>> =
      listOf(
        "Rose Red" to 0x88C85A5A.toInt(),
        "Terracotta" to 0x88B86B43.toInt(),
        "Muted Blue" to 0x884A77A8.toInt(),
        "Sage" to 0x885C8374.toInt(),
        "Gold" to 0x88C09B4E.toInt(),
      )
  }
}
