package com.example.data.preferences

import android.graphics.Color

enum class WidgetSourceMode {
  DAILY_AFFIRMATION,
  SPECIFIC_NOTE;

  companion object {
    fun fromStoredName(raw: String?): WidgetSourceMode =
      entries.firstOrNull { it.name == raw } ?: DAILY_AFFIRMATION
  }
}

enum class WidgetLayoutPreset(val label: String, val description: String) {
  DEFAULT("Default", "Classic text-only widget layout"),
  SMALL_SQUARE("Small Square", "Compact square layout"),
  MEDIUM_SQUARE("Medium Square", "Balanced square layout"),
  LARGE_SQUARE("Large Square", "Generous square layout"),
  RECTANGULAR("Rectangular", "Wide horizontal layout for longer text");

  companion object {
    fun fromStoredName(raw: String?): WidgetLayoutPreset =
      entries.firstOrNull { it.name == raw } ?: DEFAULT
  }
}

enum class WidgetAppearanceMode(val label: String, val description: String) {
  NO_BACKGROUND("No Background", "Genuinely background-free over wallpaper"),
  LIGHT("Light", "White rounded card"),
  DARK("Dark", "Dark rounded card"),
  AMOLED("AMOLED", "Pure black rounded card");

  companion object {
    fun fromStoredName(raw: String?): WidgetAppearanceMode =
      entries.firstOrNull { it.name == raw } ?: NO_BACKGROUND
  }
}

enum class WidgetColorPreset(val argb: Int, val label: String) {
  WHITE(Color.WHITE, "White"),
  BLACK(Color.BLACK, "Black"),
  BLUE(0xFF2563EB.toInt(), "Blue"),
  RAINBOW_POP(com.example.ui.components.RAINBOW_POP_SENTINEL_ARGB, "Rainbow Pop"),
  CUSTOM(Color.WHITE, "Custom");

  companion object {
    fun fromStoredName(raw: String?): WidgetColorPreset =
      entries.firstOrNull { it.name == raw } ?: WHITE
  }
}

enum class WidgetFontWeight(val label: String) {
  REGULAR("Regular"),
  MEDIUM("Medium"),
  BOLD("Bold");

  companion object {
    fun fromStoredName(raw: String?): WidgetFontWeight =
      entries.firstOrNull { it.name == raw } ?: REGULAR
  }
}

enum class AppFontWeight(val label: String, val weightValue: Int) {
  LIGHT("Light", 300),
  REGULAR("Regular", 400),
  MEDIUM("Medium", 500),
  SEMI_BOLD("SemiBold", 600),
  BOLD("Bold", 700);

  fun toComposeFontWeight(): androidx.compose.ui.text.font.FontWeight =
    androidx.compose.ui.text.font.FontWeight(weightValue)

  val sliderIndex: Float
    get() = ordinal.toFloat()

  companion object {
    fun fromStoredName(raw: String?): AppFontWeight =
      entries.firstOrNull { it.name == raw } ?: REGULAR

    fun fromSliderIndex(value: Float): AppFontWeight {
      val idx = value.toInt().coerceIn(0, entries.lastIndex)
      return entries[idx]
    }
  }
}

enum class WidgetFontFamily(val appFont: AppFontFamily) {
  SERIF(AppFontFamily.SERIF),
  SANS_SERIF(AppFontFamily.SANS_SERIF),
  DM_SANS(AppFontFamily.DM_SANS),
  SPACE_GROTESK(AppFontFamily.SPACE_GROTESK),
  ROUNDED(AppFontFamily.ROUNDED),
  MONOSPACED(AppFontFamily.MONOSPACED),
  CAVEAT(AppFontFamily.CAVEAT),
  PATRICK_HAND(AppFontFamily.PATRICK_HAND),
  INDIE_FLOWER(AppFontFamily.INDIE_FLOWER),
  FREDOKA(AppFontFamily.FREDOKA),
  CHEWY(AppFontFamily.CHEWY),
  BANGERS(AppFontFamily.BANGERS),
  GLORIA_HALLELUJAH(AppFontFamily.GLORIA_HALLELUJAH),
  ELEGANT_SERIF(AppFontFamily.ELEGANT_SERIF),
  PACIFICO(AppFontFamily.PACIFICO),
  CINZEL_DECORATIVE(AppFontFamily.CINZEL_DECORATIVE),
  SPECIAL_ELITE(AppFontFamily.SPECIAL_ELITE);

  val label: String
    get() = appFont.label

  val description: String
    get() = appFont.description

  val category: FontCategory
    get() = appFont.category

  val sampleText: String
    get() = appFont.sampleText

  fun toAppFontFamily(): AppFontFamily = appFont

  companion object {
    fun fromStoredName(raw: String?): WidgetFontFamily =
      entries.firstOrNull { it.name == raw } ?: SERIF
  }
}

enum class JournalLibraryViewMode(val label: String) {
  LIST("List"),
  GRID("Grid");

  companion object {
    fun fromStoredName(raw: String?): JournalLibraryViewMode =
      entries.firstOrNull { it.name == raw } ?: LIST
  }
}

enum class HomeSortOrder(val label: String, val shortLabel: String) {
  NEWEST_FIRST("Newest First", "Newest First"),
  ALPHABETICAL("Alphabetical (A–Z)", "A–Z");

  companion object {
    fun fromStoredName(raw: String?): HomeSortOrder =
      entries.firstOrNull { it.name == raw } ?: NEWEST_FIRST
  }
}

enum class FontCategory(val label: String) {
  ALL("All"),
  CLEAN("Clean & Modern"),
  HANDWRITTEN("Handwritten"),
  PLAYFUL("Playful & Quirky"),
  DECORATIVE("Decorative"),
}

enum class AppFontFamily(
  val label: String,
  val description: String,
  val category: FontCategory,
  val sampleText: String,
) {
  SERIF(
    label = "Lora (Default)",
    description = "Warm literary serif",
    category = FontCategory.CLEAN,
    sampleText = "Quiet reflections & calm mornings",
  ),
  SANS_SERIF(
    label = "Plus Jakarta Sans",
    description = "Clean, crisp everyday sans",
    category = FontCategory.CLEAN,
    sampleText = "Clear thoughts, steady focus",
  ),
  DM_SANS(
    label = "DM Sans",
    description = "Minimalist geometric clarity",
    category = FontCategory.CLEAN,
    sampleText = "Simple lines, open space",
  ),
  SPACE_GROTESK(
    label = "Space Grotesk",
    description = "Modern architectural geometry",
    category = FontCategory.CLEAN,
    sampleText = "Sharp ideas & bold notes",
  ),
  ROUNDED(
    label = "Nunito",
    description = "Soft, approachable rounded sans",
    category = FontCategory.CLEAN,
    sampleText = "Gentle words to carry today",
  ),
  MONOSPACED(
    label = "JetBrains Mono",
    description = "Focused typewriter monospace",
    category = FontCategory.CLEAN,
    sampleText = "12:45 — step-by-step log",
  ),
  CAVEAT(
    label = "Caveat",
    description = "Flowing natural handwriting",
    category = FontCategory.HANDWRITTEN,
    sampleText = "Jotted down with a favourite pen",
  ),
  PATRICK_HAND(
    label = "Patrick Hand",
    description = "Neat notebook penmanship",
    category = FontCategory.HANDWRITTEN,
    sampleText = "Notes from a quiet afternoon",
  ),
  INDIE_FLOWER(
    label = "Indie Flower",
    description = "Airy, relaxed diary script",
    category = FontCategory.HANDWRITTEN,
    sampleText = "Little sketches along the margin",
  ),
  FREDOKA(
    label = "Fredoka",
    description = "Bouncy, bubbly cheerful letters",
    category = FontCategory.PLAYFUL,
    sampleText = "Bright ideas & good energy!",
  ),
  CHEWY(
    label = "Chewy",
    description = "Plump, goofy cartoon lettering",
    category = FontCategory.PLAYFUL,
    sampleText = "Zero stress, full snacks!",
  ),
  BANGERS(
    label = "Bangers",
    description = "Bold comic-book punch!",
    category = FontCategory.PLAYFUL,
    sampleText = "POW! TODAY IS YOUR DAY!",
  ),
  GLORIA_HALLELUJAH(
    label = "Gloria Hallelujah",
    description = "Quirky comic-strip scribble",
    category = FontCategory.PLAYFUL,
    sampleText = "Messy brain-dump, great ideas!",
  ),
  ELEGANT_SERIF(
    label = "Playfair Display",
    description = "Editorial high-contrast serif",
    category = FontCategory.DECORATIVE,
    sampleText = "Chapter One: A Quiet Beginning",
  ),
  PACIFICO(
    label = "Pacifico",
    description = "Retro expressive brush script",
    category = FontCategory.DECORATIVE,
    sampleText = "Golden hour memories",
  ),
  CINZEL_DECORATIVE(
    label = "Cinzel Decorative",
    description = "Ornate storybook display",
    category = FontCategory.DECORATIVE,
    sampleText = "Chronicles & Keepsakes",
  ),
  SPECIAL_ELITE(
    label = "Special Elite",
    description = "Vintage inked typewriter",
    category = FontCategory.DECORATIVE,
    sampleText = "Field notes — typed at midnight",
  );

  companion object {
    fun fromStoredName(raw: String?): AppFontFamily =
      entries.firstOrNull { it.name == raw } ?: SERIF
  }
}

enum class WidgetTextAlignment(val label: String) {
  LEFT("Left"),
  CENTRE("Centre"),
  RIGHT("Right");

  companion object {
    fun fromStoredName(raw: String?): WidgetTextAlignment =
      entries.firstOrNull { it.name == raw } ?: LEFT
  }
}

data class WidgetDefaultsConfig(
  val colorPreset: WidgetColorPreset = WidgetColorPreset.WHITE,
  val customColorArgb: Int = Color.WHITE,
  val textSizeSp: Float = 17f,
  val fontFamily: WidgetFontFamily = WidgetFontFamily.SERIF,
  val layoutPreset: WidgetLayoutPreset = WidgetLayoutPreset.DEFAULT,
  val appearanceMode: WidgetAppearanceMode = WidgetAppearanceMode.NO_BACKGROUND,
) {
  val effectiveTextColorArgb: Int
    get() =
      when (colorPreset) {
        WidgetColorPreset.WHITE -> WidgetColorPreset.WHITE.argb
        WidgetColorPreset.BLACK -> WidgetColorPreset.BLACK.argb
        WidgetColorPreset.BLUE -> WidgetColorPreset.BLUE.argb
        WidgetColorPreset.RAINBOW_POP -> WidgetColorPreset.RAINBOW_POP.argb
        WidgetColorPreset.CUSTOM -> customColorArgb
      }
}

fun sanitizeWidgetTextSizeSp(sizeSp: Float?): Float {
  if (sizeSp == null || !sizeSp.isFinite()) return 17f
  return sizeSp.coerceIn(12f, 32f)
}

data class WidgetInstanceConfig(
  val sourceMode: WidgetSourceMode = WidgetSourceMode.DAILY_AFFIRMATION,
  val specificNoteId: Long? = null,
  val colorPreset: WidgetColorPreset = WidgetColorPreset.WHITE,
  val customColorArgb: Int = Color.WHITE,
  val textSizeSp: Float = 17f,
  val fontWeight: WidgetFontWeight = WidgetFontWeight.REGULAR,
  val fontFamily: WidgetFontFamily = WidgetFontFamily.SERIF,
  val textAlignment: WidgetTextAlignment = WidgetTextAlignment.LEFT,
  val layoutPreset: WidgetLayoutPreset = WidgetLayoutPreset.DEFAULT,
  val appearanceMode: WidgetAppearanceMode = WidgetAppearanceMode.NO_BACKGROUND,
) {
  val effectiveTextColorArgb: Int
    get() =
      when (colorPreset) {
        WidgetColorPreset.WHITE -> WidgetColorPreset.WHITE.argb
        WidgetColorPreset.BLACK -> WidgetColorPreset.BLACK.argb
        WidgetColorPreset.BLUE -> WidgetColorPreset.BLUE.argb
        WidgetColorPreset.RAINBOW_POP -> WidgetColorPreset.RAINBOW_POP.argb
        WidgetColorPreset.CUSTOM -> customColorArgb
      }
}
