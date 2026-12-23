package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.core.graphics.ColorUtils
import kotlin.math.floor

/**
 * Reserved sentinel ARGB representing the optional decorative "Rainbow Pop" text style.
 * Note: alpha byte is 0x00 so it never collides with any solid color (which is normalized to 0xFF).
 */
const val RAINBOW_POP_SENTINEL_ARGB: Int = 0x00524250

fun isRainbowPopColor(argb: Int?): Boolean = argb == RAINBOW_POP_SENTINEL_ARGB

fun normalizeSolidTextColorArgb(argb: Int): Int {
  val opaque = argb or (0xFF shl 24)
  return if (opaque == RAINBOW_POP_SENTINEL_ARGB) 0xFF524250.toInt() else opaque
}

fun formatHexColor(argb: Int): String = String.format("#%06X", 0xFFFFFF and argb)

fun parseHexColorArgb(raw: String): Int? {
  val cleaned = raw.trim().removePrefix("#").uppercase()
  val hex =
    when (cleaned.length) {
      6 -> cleaned
      8 -> cleaned.substring(2)
      else -> return null
    }
  val rgb = hex.toLongOrNull(16) ?: return null
  return (0xFF000000L or rgb).toInt()
}

data class CuratedTextColorSwatch(
  val name: String,
  val argb: Int,
)

data class CuratedTextColorPalette(
  val id: String,
  val name: String,
  val subtitle: String,
  val swatches: List<CuratedTextColorSwatch>,
)

object TextColorPaletteCatalog {

  val curatedPalettes: List<CuratedTextColorPalette> =
    listOf(
      CuratedTextColorPalette(
        id = "minalog_signature",
        name = "Minalog Signature",
        subtitle = "Botanical greens, gold leaf, and calm inks",
        swatches =
          listOf(
            CuratedTextColorSwatch("Forest Ink", 0xFF1E3528.toInt()),
            CuratedTextColorSwatch("Minalog Gold", 0xFFD6AE60.toInt()),
            CuratedTextColorSwatch("Sage Mist", 0xFFA6C9B4.toInt()),
            CuratedTextColorSwatch("Warm Ivory", 0xFFF7F5F0.toInt()),
            CuratedTextColorSwatch("Deep Moss", 0xFF2B4034.toInt()),
            CuratedTextColorSwatch("Obsidian Ink", 0xFF1A1C19.toInt()),
          ),
      ),
      CuratedTextColorPalette(
        id = "coffee_parchment",
        name = "Coffee & Parchment",
        subtitle = "Espresso browns and creamy paper tones",
        swatches =
          listOf(
            CuratedTextColorSwatch("Coffee Brown", 0xFF5C3A24.toInt()),
            CuratedTextColorSwatch("Roasted Umber", 0xFF7B5B45.toInt()),
            CuratedTextColorSwatch("Latte Foam", 0xFFD9BEA8.toInt()),
            CuratedTextColorSwatch("Oat Cream", 0xFFF3ECE0.toInt()),
            CuratedTextColorSwatch("Spiced Bronze", 0xFFA05136.toInt()),
            CuratedTextColorSwatch("Cocoa Black", 0xFF2A1D15.toInt()),
          ),
      ),
      CuratedTextColorPalette(
        id = "cover_harmonies",
        name = "Cover Harmonies",
        subtitle = "Inspired by the 48 botanical & linen covers",
        swatches =
          listOf(
            CuratedTextColorSwatch("Emerald Leaf", 0xFF0E6B4E.toInt()),
            CuratedTextColorSwatch("Seafoam Mint", 0xFF6ED6AE.toInt()),
            CuratedTextColorSwatch("Twilight Navy", 0xFF233657.toInt()),
            CuratedTextColorSwatch("Sky Linen", 0xFFB8D1F3.toInt()),
            CuratedTextColorSwatch("Terracotta", 0xFF9C462E.toInt()),
            CuratedTextColorSwatch("Dusty Rose", 0xFFEDB1BF.toInt()),
          ),
      ),
      CuratedTextColorPalette(
        id = "complementary_accents",
        name = "Complementary Accents",
        subtitle = "Distinct tones crafted for crisp contrast",
        swatches =
          listOf(
            CuratedTextColorSwatch("Cerulean Blue", 0xFF2563C9.toInt()),
            CuratedTextColorSwatch("Periwinkle", 0xFF8AB8FA.toInt()),
            CuratedTextColorSwatch("Burgundy", 0xFF732638.toInt()),
            CuratedTextColorSwatch("Blush Rose", 0xFFF2BAC6.toInt()),
            CuratedTextColorSwatch("Slate Indigo", 0xFF3D4E91.toInt()),
            CuratedTextColorSwatch("Moonlit Silver", 0xFFE3E8EE.toInt()),
          ),
      ),
    )

  // Luminous pastel-jewel stops for dark covers / dark themes (high contrast & natural flow)
  private val RAINBOW_POP_LIGHT_INKS =
    intArrayOf(
      0xFF8AB4F8.toInt(), // Sky Blue
      0xFFF28B82.toInt(), // Coral Red
      0xFFFDD663.toInt(), // Warm Gold
      0xFF81C995.toInt(), // Mint Green
      0xFFC58AF9.toInt(), // Soft Violet
      0xFF78D9EC.toInt(), // Clear Aqua
    )

  // Saturated rich inks for light covers / light themes (high contrast & crisp legibility)
  private val RAINBOW_POP_DARK_INKS =
    intArrayOf(
      0xFF1A73E8.toInt(), // Cobalt Blue
      0xFFD93025.toInt(), // Crimson Red
      0xFFB86E00.toInt(), // Rich Ochre
      0xFF188038.toInt(), // Botanical Green
      0xFF8430CE.toInt(), // Royal Violet
      0xFF007B83.toInt(), // Deep Teal
    )

  /**
   * Computes a deterministic, smoothly interpolated ARGB color for character [visibleCharIndex]
   * so neighboring letters transition naturally across complementary hues without harsh blocks or
   * per-recomposition flicker.
   */
  fun rainbowPopColorForCharIndex(
    visibleCharIndex: Int,
    isDarkBackground: Boolean,
  ): Int {
    val palette = if (isDarkBackground) RAINBOW_POP_LIGHT_INKS else RAINBOW_POP_DARK_INKS
    // Advance gently (0.18 stops per visible character -> smooth gradient spanning ~5-6 letters per color)
    val rawPos = visibleCharIndex.coerceAtLeast(0) * 0.18f
    val stopCount = palette.size
    val idxA = floor(rawPos).toInt() % stopCount
    val idxB = (idxA + 1) % stopCount
    val fraction = rawPos - floor(rawPos)
    return ColorUtils.blendARGB(palette[idxA], palette[idxB], fraction)
  }

  fun rainbowPopSwatchPreviewColors(isDarkBackground: Boolean = false): List<Color> {
    val src = if (isDarkBackground) RAINBOW_POP_LIGHT_INKS else RAINBOW_POP_DARK_INKS
    return src.map { Color(it) }
  }

  fun buildRainbowPopAnnotatedString(
    text: String,
    isDarkBackground: Boolean,
  ): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
      append(text)
      var visibleIndex = 0
      for (i in text.indices) {
        if (!text[i].isWhitespace()) {
          val argb = rainbowPopColorForCharIndex(visibleIndex, isDarkBackground)
          addStyle(SpanStyle(color = Color(argb)), start = i, end = i + 1)
          visibleIndex++
        }
      }
    }
  }

  fun buildRainbowPopSpannable(
    text: String,
    isDarkBackground: Boolean,
  ): SpannableString {
    val spannable = SpannableString(text)
    var visibleIndex = 0
    for (i in text.indices) {
      if (!text[i].isWhitespace()) {
        val argb = rainbowPopColorForCharIndex(visibleIndex, isDarkBackground)
        spannable.setSpan(
          ForegroundColorSpan(argb),
          i,
          i + 1,
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        visibleIndex++
      }
    }
    return spannable
  }

  fun rainbowPopVisualTransformation(
    base: VisualTransformation = VisualTransformation.None,
    isDarkBackground: Boolean,
  ): VisualTransformation = RainbowPopVisualTransformation(base, isDarkBackground)

  fun fallbackInkForRainbow(isDarkBackground: Boolean): Int =
    if (isDarkBackground) CoverContrastHelper.LIGHT_INK_ARGB
    else CoverContrastHelper.DARK_INK_ARGB

  fun isColorLight(argb: Int): Boolean {
    val lum = ColorUtils.calculateLuminance(normalizeSolidTextColorArgb(argb))
    return lum > 0.5
  }

  fun toHsv(argb: Int): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(normalizeSolidTextColorArgb(argb), hsv)
    return hsv
  }
}

private class RainbowPopVisualTransformation(
  private val base: VisualTransformation,
  private val isDarkBackground: Boolean,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    val baseResult = base.filter(text)
    val transformed = baseResult.text
    val raw = transformed.text
    if (raw.isEmpty()) return baseResult

    val colored = buildAnnotatedString {
      append(raw)
      // Preserve existing structural span attributes (like bold markers from AutoListFormatter)
      transformed.spanStyles.forEach { range ->
        addStyle(range.item, range.start, range.end)
      }
      var visibleIndex = 0
      for (i in raw.indices) {
        if (!raw[i].isWhitespace()) {
          val argb =
            TextColorPaletteCatalog.rainbowPopColorForCharIndex(
              visibleCharIndex = visibleIndex,
              isDarkBackground = isDarkBackground,
            )
          addStyle(SpanStyle(color = Color(argb)), start = i, end = i + 1)
          visibleIndex++
        }
      }
    }
    return TransformedText(colored, baseResult.offsetMapping)
  }
}

fun encodeCustomColorsCsv(colors: List<Int>): String =
  colors.distinct().joinToString(",") { formatHexColor(it) }

fun decodeCustomColorsCsv(raw: String?): List<Int> {
  if (raw.isNullOrBlank()) return emptyList()
  return raw
    .split(',')
    .mapNotNull { parseHexColorArgb(it) }
    .distinct()
}
