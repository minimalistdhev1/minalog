package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/**
 * Persisted lightweight preference state for the optional decorative paragraph-ending leaf full stop.
 *
 * Behaviour:
 * - First rejection: suppress suggestion for the remainder of that calendar day.
 * - Second rejection on a later day: suppress across writing sessions & new books for 30 days.
 * - After 30 days: eligible again automatically.
 * - Acceptance preserves preference without pop-ups or repeated confirmation dialogs.
 */
data class LeafTypographyPreference(
  val leafFullStopEnabled: Boolean = true,
  val rejectCount: Int = 0,
  val lastRejectDayKey: Int = 0,
  val suppressedUntilEpochMs: Long = 0L,
) {
  fun isParagraphLeafAllowed(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
    if (!leafFullStopEnabled) return false
    if (suppressedUntilEpochMs > nowEpochMs) return false
    val todayKey = currentDayKey(nowEpochMs)
    if (rejectCount >= 1 && lastRejectDayKey == todayKey) return false
    return true
  }

  fun onReject(nowEpochMs: Long = System.currentTimeMillis()): LeafTypographyPreference {
    val todayKey = currentDayKey(nowEpochMs)
    return when {
      // Already suppressed for today: do not escalate on same day.
      rejectCount >= 1 && lastRejectDayKey == todayKey -> this
      // Rejection on a later day escalates to a 30-day cooldown.
      rejectCount >= 1 && lastRejectDayKey != todayKey && lastRejectDayKey > 0 ->
        copy(
          rejectCount = rejectCount + 1,
          lastRejectDayKey = todayKey,
          suppressedUntilEpochMs = nowEpochMs + THIRTY_DAYS_MS,
        )
      // Previous 30-day cooldown expired: start fresh with a 1-day suppression.
      suppressedUntilEpochMs in 1L..nowEpochMs ->
        copy(
          rejectCount = 1,
          lastRejectDayKey = todayKey,
          suppressedUntilEpochMs = 0L,
        )
      // First rejection: suppress for the remainder of today.
      else ->
        copy(
          rejectCount = 1,
          lastRejectDayKey = todayKey,
          suppressedUntilEpochMs = 0L,
        )
    }
  }

  fun onAccept(): LeafTypographyPreference =
    copy(
      leafFullStopEnabled = true,
      rejectCount = 0,
      lastRejectDayKey = 0,
      suppressedUntilEpochMs = 0L,
    )

  companion object {
    const val THIRTY_DAYS_MS: Long = 30L * 24L * 60L * 60L * 1000L

    fun currentDayKey(epochMs: Long = System.currentTimeMillis()): Int {
      val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
      return cal.get(Calendar.YEAR) * 10_000 +
        (cal.get(Calendar.MONTH) + 1) * 100 +
        cal.get(Calendar.DAY_OF_MONTH)
    }
  }
}

/**
 * Pure non-destructive helper identifying indices of lowercase `'i'` characters
 * (never uppercase `'I'`) and paragraph-ending `'.'` characters (immediately followed by `'\n'`).
 * Stored text is NEVER mutated — all transformations are strictly rendering-level.
 */
object LeafTypographyRules {
  const val DOTLESS_I: Char = '\u0131'
  private const val LEAF_STOP_PLACEHOLDER: Char = ' '

  fun isLowercaseI(ch: Char): Boolean = ch == 'i'

  fun isParagraphEndingFullStop(text: String, index: Int): Boolean {
    if (index < 0 || index >= text.lastIndex) return false
    if (text[index] != '.' || text[index + 1] != '\n') return false
    // Skip ellipses ("..") so standard trailing dots are not distorted.
    if (index > 0 && text[index - 1] == '.') return false
    return true
  }

  fun findLowercaseIIndices(text: String): List<Int> {
    if (!text.contains('i')) return emptyList()
    val indices = ArrayList<Int>()
    for (idx in text.indices) {
      if (text[idx] == 'i') indices.add(idx)
    }
    return indices
  }

  fun findParagraphEndingFullStopIndices(
    text: String,
    activeLeafStopEnabled: Boolean,
    suppressedOffsets: Set<Int> = emptySet(),
  ): List<Int> {
    if (!activeLeafStopEnabled || !text.contains(".\n")) return emptyList()
    val indices = ArrayList<Int>()
    for (idx in 0 until text.lastIndex) {
      if (isParagraphEndingFullStop(text, idx) && idx !in suppressedOffsets) {
        indices.add(idx)
      }
    }
    return indices
  }

  /**
   * Produces a 1-to-1 display-only string preserving exact UTF-16 length (so OffsetMapping.Identity
   * keeps cursor, selection, IME, copy, search, export, and TalkBack semantics completely intact):
   * - lowercase `'i'` -> dotless `'ı'` (U+0131, verified present in all 17 bundled fonts)
   * - active paragraph-ending `'.'` before `'\n'` -> space placeholder overlaid with an outlined leaf
   */
  fun buildDisplayText(
    source: String,
    enableLowercaseILeaf: Boolean = true,
    enableParagraphLeafStop: Boolean = false,
    suppressedStopOffsets: Set<Int> = emptySet(),
  ): String {
    if (source.isEmpty()) return source
    val needsI = enableLowercaseILeaf && source.contains('i')
    val needsStop = enableParagraphLeafStop && source.contains(".\n")
    if (!needsI && !needsStop) return source

    val chars = source.toCharArray()
    if (needsI) {
      for (i in chars.indices) {
        if (chars[i] == 'i') {
          chars[i] = DOTLESS_I
        }
      }
    }
    if (needsStop) {
      for (i in 0 until source.lastIndex) {
        if (isParagraphEndingFullStop(source, i) && i !in suppressedStopOffsets) {
          chars[i] = LEAF_STOP_PLACEHOLDER
        }
      }
    }
    return String(chars)
  }

  /**
   * Checks whether a backspace edit occurred right after an active decorative paragraph-ending
   * full stop (`".\n"`). When true, returns the restored offset so the caller keeps the original
   * full stop character intact, marks that offset as restored, suppresses reintroducing the
   * leaf stop during the current session, and notifies the rejection cooldown preference.
   */
  fun detectLeafFullStopBackspace(
    previous: TextFieldValue,
    incoming: TextFieldValue,
    leafStopActiveInSession: Boolean,
    suppressedStopOffsets: Set<Int>,
  ): Int? {
    if (!leafStopActiveInSession) return null
    val prevText = previous.text
    val nextText = incoming.text
    // Single-character deletion right after a paragraph-ending full stop.
    if (prevText.length - nextText.length != 1) return null
    if (!previous.selection.collapsed) return null
    val deletedIndex = previous.selection.start - 1
    if (deletedIndex < 0 || deletedIndex >= prevText.length) return null
    if (deletedIndex !in suppressedStopOffsets && isParagraphEndingFullStop(prevText, deletedIndex)) {
      val expectedWithoutChar = prevText.removeRange(deletedIndex, deletedIndex + 1)
      if (nextText == expectedWithoutChar) {
        return deletedIndex
      }
    }
    return null
  }
}

/**
 * 1-to-1 rendering-only [VisualTransformation] that replaces lowercase `'i'` with dotless `'ı'`
 * and active paragraph-ending `'.'` with a blank slot overlaid by vector leaf drawings.
 * Stored text, clipboard copy, search, share, export, and screen readers always see the raw text.
 */
class LeafTypographyVisualTransformation(
  private val enableLowercaseILeaf: Boolean = true,
  private val enableParagraphLeafStop: Boolean = false,
  private val suppressedStopOffsets: Set<Int> = emptySet(),
  private val base: VisualTransformation = VisualTransformation.None,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    val baseResult = base.filter(text)
    val baseText = baseResult.text
    val raw = baseText.text
    // Compute suppressed offsets mapped into the base-transformed coordinate space.
    val mappedSuppressed =
      if (suppressedStopOffsets.isEmpty() || baseResult.offsetMapping === OffsetMapping.Identity) {
        suppressedStopOffsets
      } else {
        suppressedStopOffsets
          .map { baseResult.offsetMapping.originalToTransformed(it.coerceIn(0, text.length)) }
          .toSet()
      }
    val display =
      LeafTypographyRules.buildDisplayText(
        source = raw,
        enableLowercaseILeaf = enableLowercaseILeaf,
        enableParagraphLeafStop = enableParagraphLeafStop,
        suppressedStopOffsets = mappedSuppressed,
      )
    return if (display === raw) {
      baseResult
    } else {
      TransformedText(
        AnnotatedString(
          text = display,
          spanStyles = baseText.spanStyles,
          paragraphStyles = baseText.paragraphStyles,
        ),
        baseResult.offsetMapping,
      )
    }
  }
}

/**
 * Draws delicate, subtle vector leaf marks aligned strictly to the laid-out glyph bounding boxes:
 * - Lowercase `'i'`: a tiny solid leaf replacing the ordinary dot above dotless `'ı'`
 * - Paragraph-ending `'.'`: a fine outlined/mesh-style leaf with transparent interior
 */
fun DrawScope.drawLeafTypographyDecorations(
  layout: TextLayoutResult?,
  rawText: String,
  inkColor: Color,
  enableLowercaseILeaf: Boolean = true,
  enableParagraphLeafStop: Boolean = false,
  suppressedStopOffsets: Set<Int> = emptySet(),
  offsetMapping: OffsetMapping = OffsetMapping.Identity,
  textOriginOffset: Offset = Offset.Zero,
) {
  if (layout == null || rawText.isEmpty()) return
  val laidOutLen = layout.layoutInput.text.length
  if (laidOutLen == 0) return

  if (enableLowercaseILeaf && rawText.contains('i')) {
    for (idx in rawText.indices) {
      if (rawText[idx] != 'i') continue
      val tIdx = offsetMapping.originalToTransformed(idx).coerceIn(0, laidOutLen - 1)
      val box = runCatching { layout.getBoundingBox(tIdx) }.getOrNull() ?: continue
      if (box.height <= 2f || box.width <= 0.5f) continue
      val leafH = (box.height * 0.145f).coerceIn(2.6f, 5.8f)
      val leafW = (leafH * 0.88f).coerceIn(2.4f, 5.2f)
      val cx = textOriginOffset.x + box.center.x + leafW * 0.08f
      val cy = textOriginOffset.y + box.top + box.height * 0.255f
      val path =
        Path().apply {
          // Tiny angled botanical leaf replacing the tittle dot above dotless 'ı'
          moveTo(cx - leafW * 0.45f, cy + leafH * 0.42f)
          quadraticTo(cx - leafW * 0.52f, cy - leafH * 0.28f, cx + leafW * 0.48f, cy - leafH * 0.48f)
          quadraticTo(cx + leafW * 0.50f, cy + leafH * 0.24f, cx - leafW * 0.45f, cy + leafH * 0.42f)
          close()
        }
      drawPath(path = path, color = inkColor, style = Fill)
    }
  }

  if (enableParagraphLeafStop && rawText.contains(".\n")) {
    for (idx in 0 until rawText.lastIndex) {
      if (idx in suppressedStopOffsets || !LeafTypographyRules.isParagraphEndingFullStop(rawText, idx)) {
        continue
      }
      val tIdx = offsetMapping.originalToTransformed(idx).coerceIn(0, laidOutLen - 1)
      val box = runCatching { layout.getBoundingBox(tIdx) }.getOrNull() ?: continue
      if (box.height <= 2f) continue
      val line = runCatching { layout.getLineForOffset(tIdx) }.getOrNull() ?: continue
      val baseline = layout.getLineBaseline(line)
      val glyphH = (box.height * 0.34f).coerceIn(5.5f, 11.5f)
      val glyphW = (glyphH * 1.05f).coerceIn(5.5f, 12.0f)
      val cx = textOriginOffset.x + max(box.left + glyphW * 0.5f, box.center.x)
      val cy = textOriginOffset.y + baseline - glyphH * 0.44f
      val strokeW = (glyphH * 0.12f).coerceIn(0.8f, 1.4f)

      val outline =
        Path().apply {
          moveTo(cx - glyphW * 0.48f, cy + glyphH * 0.38f)
          quadraticTo(cx - glyphW * 0.52f, cy - glyphH * 0.34f, cx + glyphW * 0.48f, cy - glyphH * 0.42f)
          quadraticTo(cx + glyphW * 0.50f, cy + glyphH * 0.32f, cx - glyphW * 0.48f, cy + glyphH * 0.38f)
          close()
        }
      val midrib =
        Path().apply {
          moveTo(cx - glyphW * 0.42f, cy + glyphH * 0.32f)
          quadraticTo(cx, cy + glyphH * 0.02f, cx + glyphW * 0.38f, cy - glyphH * 0.32f)
        }
      // Subtle outlined/mesh-style leaf with transparent interior — never a solid sticker.
      drawPath(
        path = outline,
        color = inkColor.copy(alpha = 0.80f),
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
      drawPath(
        path = midrib,
        color = inkColor.copy(alpha = 0.52f),
        style = Stroke(width = (strokeW * 0.72f).coerceAtLeast(0.6f), cap = StrokeCap.Round),
      )
    }
  }
}
