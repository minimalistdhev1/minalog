package com.example.data.local

import kotlin.math.abs
import kotlin.random.Random

enum class SpineColorFamily(val label: String) {
  PURPLE("Purple"),
  BLUE("Blue"),
  GREEN("Green"),
  TEAL("Teal"),
  ORANGE("Orange"),
  RED("Red"),
  PINK("Pink"),
  YELLOW("Yellow"),
  NEUTRAL("Neutral"),
}

data class JournalSpineSwatch(
  val id: String,
  val name: String,
  val family: SpineColorFamily,
  val argb: Int,
)

object JournalSpinePalette {

  val swatches: List<JournalSpineSwatch> =
    listOf(
      // Purple
      JournalSpineSwatch("purple_plum", "Royal Plum", SpineColorFamily.PURPLE, 0xFF7C3AED.toInt()),
      JournalSpineSwatch("purple_iris", "Deep Iris", SpineColorFamily.PURPLE, 0xFF5B21B6.toInt()),
      // Blue
      JournalSpineSwatch("blue_cobalt", "Cobalt Blue", SpineColorFamily.BLUE, 0xFF2563EB.toInt()),
      JournalSpineSwatch("blue_navy", "Ink Navy", SpineColorFamily.BLUE, 0xFF1D4ED8.toInt()),
      // Green
      JournalSpineSwatch("green_emerald", "Emerald", SpineColorFamily.GREEN, 0xFF16A34A.toInt()),
      JournalSpineSwatch("green_forest", "Forest Pine", SpineColorFamily.GREEN, 0xFF15803D.toInt()),
      // Teal
      JournalSpineSwatch("teal_ocean", "Ocean Teal", SpineColorFamily.TEAL, 0xFF0D9488.toInt()),
      JournalSpineSwatch("teal_lagoon", "Deep Lagoon", SpineColorFamily.TEAL, 0xFF0E7490.toInt()),
      // Orange
      JournalSpineSwatch("orange_tangerine", "Terracotta", SpineColorFamily.ORANGE, 0xFFEA580C.toInt()),
      JournalSpineSwatch("orange_amber", "Burnt Amber", SpineColorFamily.ORANGE, 0xFFD97706.toInt()),
      // Red
      JournalSpineSwatch("red_crimson", "Crimson", SpineColorFamily.RED, 0xFFDC2626.toInt()),
      JournalSpineSwatch("red_burgundy", "Burgundy", SpineColorFamily.RED, 0xFF9F1239.toInt()),
      // Pink
      JournalSpineSwatch("pink_berry", "Rose Berry", SpineColorFamily.PINK, 0xFFDB2777.toInt()),
      JournalSpineSwatch("pink_blush", "Coral Rose", SpineColorFamily.PINK, 0xFFE11D48.toInt()),
      // Yellow
      JournalSpineSwatch("yellow_gold", "Marigold", SpineColorFamily.YELLOW, 0xFFCA8A04.toInt()),
      JournalSpineSwatch("yellow_ochre", "Warm Ochre", SpineColorFamily.YELLOW, 0xFFEAB308.toInt()),
      // Neutral & classic binding colours
      JournalSpineSwatch("neutral_white", "White", SpineColorFamily.NEUTRAL, 0xFFF4F4F5.toInt()),
      JournalSpineSwatch("neutral_silver", "Silver", SpineColorFamily.NEUTRAL, 0xFFC0C5CE.toInt()),
      JournalSpineSwatch("neutral_grey", "Grey", SpineColorFamily.NEUTRAL, 0xFF6E737B.toInt()),
      JournalSpineSwatch("neutral_black", "Black", SpineColorFamily.NEUTRAL, 0xFF1F2226.toInt()),
      JournalSpineSwatch("neutral_coffee", "Coffee Brown", SpineColorFamily.NEUTRAL, 0xFF5C3A24.toInt()),
      JournalSpineSwatch("neutral_espresso", "Espresso", SpineColorFamily.NEUTRAL, 0xFF4A3228.toInt()),
      JournalSpineSwatch("neutral_taupe", "Sandstone", SpineColorFamily.NEUTRAL, 0xFF8D7B68.toInt()),
      JournalSpineSwatch("neutral_slate", "Slate Charcoal", SpineColorFamily.NEUTRAL, 0xFF475569.toInt()),
    )

  /** Vibrant chromatic palette used for initial assignment & default randomization so books never default to gray. */
  val chromaticSwatches: List<JournalSpineSwatch> =
    swatches.filter { it.family != SpineColorFamily.NEUTRAL }

  /** Recommended neutral/classic coated wire colours suitable for spiral bindings. */
  val classicBindingSwatches: List<JournalSpineSwatch> =
    swatches.filter {
      it.id in
        setOf(
          "neutral_white",
          "neutral_silver",
          "neutral_grey",
          "neutral_black",
          "neutral_coffee",
          "red_burgundy",
          "purple_plum",
          "blue_cobalt",
          "green_forest",
          "orange_tangerine",
        )
    }

  val DEFAULT_FALLBACK_COLOR: Int = swatches.first { it.id == "teal_ocean" }.argb

  fun defaultColorForJournalSeed(seed: Long): Int {
    val pool = chromaticSwatches
    if (pool.isEmpty()) return DEFAULT_FALLBACK_COLOR
    val idx = abs(seed).toInt() % pool.size
    return pool[idx].argb
  }

  fun pickRandomColor(
    excludingColorArgb: Int? = null,
    random: Random = Random.Default,
    includeNeutrals: Boolean = true,
  ): Int {
    val basePool = if (includeNeutrals) swatches else chromaticSwatches
    val filtered =
      if (excludingColorArgb != null && basePool.size > 1) {
        basePool.filter { it.argb != excludingColorArgb }
      } else {
        basePool
      }
    val chosen = filtered[random.nextInt(filtered.size)]
    return chosen.argb
  }

  /**
   * Computes a visually balanced spiral binding colour for a cover using either a curated cover's
   * known suggestion, the cover's average colour luminance/chroma, or a harmonious fallback.
   */
  fun complementaryBindingColor(
    suggestedColorArgb: Int? = null,
    coverAverageArgb: Int? = null,
    fallbackSeed: Long = 0L,
  ): Int {
    if (suggestedColorArgb != null && (suggestedColorArgb ushr 24) != 0) {
      return suggestedColorArgb
    }
    if (coverAverageArgb != null && (coverAverageArgb ushr 24) != 0) {
      val r = ((coverAverageArgb shr 16) and 0xFF) / 255f
      val g = ((coverAverageArgb shr 8) and 0xFF) / 255f
      val b = (coverAverageArgb and 0xFF) / 255f
      val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
      val maxC = maxOf(r, g, b)
      val minC = minOf(r, g, b)
      val sat = if (maxC == 0f) 0f else (maxC - minC) / maxC
      return when {
        sat < 0.14f && lum < 0.42f -> 0xFFC0C5CE.toInt() // Silver wire on dark neutral cover
        sat < 0.14f -> 0xFF2F3338.toInt() // Deep charcoal on light neutral cover
        lum < 0.35f -> 0xFFD9DCDF.toInt() // Coated silver-white on very dark covers
        r > g && r > b && lum < 0.65f -> 0xFF5C3A24.toInt() // Coffee Brown for warm covers
        b > r && b > g -> 0xFF1F2226.toInt() // Crisp Black on cool blue covers
        g > r && g > b -> 0xFF5C3A24.toInt() // Coffee Brown accent on botanical greens
        else -> 0xFF475569.toInt()
      }
    }
    return defaultColorForJournalSeed(fallbackSeed)
  }

  /**
   * Picks a visually compatible binding colour from the binding palette (avoiding the current
   * colour so tapping Regenerate always gives a noticeable change).
   */
  fun pickCompatibleRandomColor(
    excludingColorArgb: Int? = null,
    random: Random = Random.Default,
  ): Int {
    val pool = classicBindingSwatches.ifEmpty { swatches }
    val filtered =
      if (excludingColorArgb != null && pool.size > 1) {
        pool.filter { it.argb != excludingColorArgb }
      } else {
        pool
      }
    return filtered[random.nextInt(filtered.size)].argb
  }

  fun resolveDisplayColor(savedArgb: Int?, journalId: Long): Int {
    if (savedArgb != null && (savedArgb ushr 24) != 0) {
      return savedArgb
    }
    return defaultColorForJournalSeed(journalId)
  }

  fun labelForColor(argb: Int?): String {
    if (argb == null) return "Auto"
    return swatches.firstOrNull { it.argb == argb }?.name ?: "Custom"
  }
}
