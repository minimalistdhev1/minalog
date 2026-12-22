package com.example.ui.journal

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color

enum class ListLineKind {
  NONE,
  NUMBERED,
  BULLET,
  ASTERISK,
}

data class ParsedListLine(
  val kind: ListLineKind,
  val markerText: String, // e.g., "1. ", "• ", "* "
  val number: Int? = null,
  val contentStartOffset: Int, // length of markerText inside this line
  val content: String,
)

/**
 * Deterministic, pure-Kotlin formatter and state engine for automatic numbered, bullet, and
 * asterisk lists plus safe standalone-"i" auto-capitalization.
 *
 * Stored text stays clean, portable plain text (compatible with Room, copy/paste, and TXT/MD/PDF
 * export). Visual indentation and bold/accented markers are applied strictly in the presentation
 * layer via [ListVisualTransformation].
 */
object AutoListFormatter {

  private val numberedLineRegex = Regex("^(\\d+)\\. (.*)$")
  private val bulletLineRegex = Regex("^• (.*)$")
  private val dashTriggerRegex = Regex("^- (.*)$")
  private val asteriskLineRegex = Regex("^\\* (.*)$")

  fun parseLine(line: String): ParsedListLine {
    numberedLineRegex.matchEntire(line)?.let { m ->
      val num = m.groupValues[1].toIntOrNull()
      if (num != null && num > 0) {
        val marker = "$num. "
        return ParsedListLine(
          kind = ListLineKind.NUMBERED,
          markerText = marker,
          number = num,
          contentStartOffset = marker.length,
          content = m.groupValues[2],
        )
      }
    }
    bulletLineRegex.matchEntire(line)?.let { m ->
      return ParsedListLine(
        kind = ListLineKind.BULLET,
        markerText = "• ",
        contentStartOffset = 2,
        content = m.groupValues[1],
      )
    }
    asteriskLineRegex.matchEntire(line)?.let { m ->
      return ParsedListLine(
        kind = ListLineKind.ASTERISK,
        markerText = "* ",
        contentStartOffset = 2,
        content = m.groupValues[1],
      )
    }
    return ParsedListLine(
      kind = ListLineKind.NONE,
      markerText = "",
      contentStartOffset = 0,
      content = line,
    )
  }

  /**
   * Returns the character offset inside [line] where proofreading should begin so leading list
   * markers ("1. ", "• ", "* ", "- ") are never flagged as spelling or grammar errors.
   */
  fun markerPrefixLength(line: String): Int {
    val parsed = parseLine(line)
    if (parsed.kind != ListLineKind.NONE) return parsed.contentStartOffset
    if (line.startsWith("- ")) return 2
    return 0
  }

  /**
   * Processes a single edit transition from [oldValue] to [newValue].
   *
   * Handles:
   * - Bullet trigger: typing `- ` at start of paragraph converts to `• ` (never touching inline `-`)
   * - Enter on active list line: continues numbering (`2. `, `3. `, ...) or bullet (`• `) or `* `
   * - Enter on empty list marker: exits list mode and removes marker cleanly
   * - Backspace on empty list marker: removes marker cleanly and returns cursor to margin
   * - Re-numbers subsequent contiguous numbered items when inserting between existing items
   * - Safe standalone lowercase `"i"` -> `"I"` auto-capitalization (only when NOT composing IME)
   */
  fun processEdit(oldValue: TextFieldValue, newValue: TextFieldValue): TextFieldValue {
    // Never mutate text while IME composition is active (avoids cursor jumps & broken keyboards).
    if (newValue.composition != null) return newValue
    if (oldValue.text == newValue.text) return newValue

    val oldText = oldValue.text
    val newText = newValue.text
    val delta = newText.length - oldText.length
    val cursor = newValue.selection.start

    // Case 1: Enter / Newline inserted
    if (delta == 1 && newValue.selection.collapsed && cursor > 0 && newText[cursor - 1] == '\n') {
      val handled = handleEnterInserted(oldText, newText, cursor)
      if (handled != null) return handled
      val capHandled = AutoCapitalizeHelper.applyStandaloneIOnDelimiter(newValue)
      if (capHandled != null) return capHandled
    }

    // Case 2: Single space inserted — check `- ` bullet trigger & standalone `i` auto-cap
    if (delta == 1 && newValue.selection.collapsed && cursor > 0 && newText[cursor - 1] == ' ') {
      val bulletHandled = handleDashBulletTrigger(newText, cursor)
      if (bulletHandled != null) return bulletHandled

      val capHandled = AutoCapitalizeHelper.applyStandaloneIOnDelimiter(newValue)
      if (capHandled != null) return capHandled
    }

    // Case 3: Punctuation inserted after standalone `i` (e.g. "i," "i." "i!" "i?")
    if (delta == 1 && newValue.selection.collapsed && cursor > 0 && newText[cursor - 1] in AUTO_CAP_DELIMITERS) {
      val capHandled = AutoCapitalizeHelper.applyStandaloneIOnDelimiter(newValue)
      if (capHandled != null) return capHandled
    }

    // Case 4: Backspace deleting trailing space of an empty list marker (e.g., "1. " -> "1.", "• " -> "•", "* " -> "*")
    if (delta == -1 && newValue.selection.collapsed) {
      val exitHandled = handleBackspaceOnListMarker(oldText, newText, cursor)
      if (exitHandled != null) return exitHandled
    }

    return newValue
  }

  private fun handleEnterInserted(oldText: String, newText: String, newCursor: Int): TextFieldValue? {
    val newlinePos = newCursor - 1
    val prevLineStart = oldText.lastIndexOf('\n', (newlinePos - 1).coerceAtLeast(0)).let { idx ->
      if (newlinePos == 0) 0 else if (idx < 0) 0 else idx + 1
    }
    val oldPrevLineEnd = oldText.indexOf('\n', newlinePos).let { if (it < 0) oldText.length else it }
    val prevLineTextBeforeEnter =
      if (newlinePos <= oldText.length) oldText.substring(prevLineStart, newlinePos) else return null
    val parsed = parseLine(prevLineTextBeforeEnter)
    if (parsed.kind == ListLineKind.NONE) return null

    // Only auto-continue or exit when cursor is right after the marker (empty item) or inside/end of item
    val cursorColInOldLine = newlinePos - prevLineStart
    if (cursorColInOldLine < parsed.contentStartOffset) {
      // Enter pressed strictly before the marker text; leave normal newline.
      return null
    }

    // If the entire list item had no content, exit list mode by removing the marker + newline
    if (parsed.content.isBlank() && newlinePos == oldPrevLineEnd) {
      val updated = newText.removeRange(prevLineStart, newCursor)
      return TextFieldValue(
        text = updated,
        selection = TextRange(prevLineStart),
      )
    }

    // Otherwise continue list mode on the newly created line
    val nextMarker =
      when (parsed.kind) {
        ListLineKind.NUMBERED -> "${(parsed.number ?: 1) + 1}. "
        ListLineKind.BULLET -> "• "
        ListLineKind.ASTERISK -> "* "
        ListLineKind.NONE -> return null
      }
    var updated = newText.substring(0, newCursor) + nextMarker + newText.substring(newCursor)
    val insertedCursor = newCursor + nextMarker.length

    // If numbered list and we inserted in the middle of a contiguous numbered block, renumber following items
    if (parsed.kind == ListLineKind.NUMBERED) {
      updated = renumberFollowingItems(updated, newCursor, (parsed.number ?: 1) + 1)
    }

    return TextFieldValue(
      text = updated,
      selection = TextRange(insertedCursor.coerceIn(0, updated.length)),
    )
  }

  private fun renumberFollowingItems(text: String, currentLineStart: Int, currentNumber: Int): String {
    val lines = text.split('\n').toMutableList()
    // Find line index containing currentLineStart
    var offset = 0
    var currentIdx = -1
    for (i in lines.indices) {
      val lineEnd = offset + lines[i].length
      if (currentLineStart in offset..lineEnd) {
        currentIdx = i
        break
      }
      offset = lineEnd + 1
    }
    if (currentIdx < 0) return text

    var expectedNum = currentNumber + 1
    var changed = false
    for (i in (currentIdx + 1) until lines.size) {
      val parsed = parseLine(lines[i])
      if (parsed.kind != ListLineKind.NUMBERED) break
      if (parsed.number != expectedNum) {
        lines[i] = "$expectedNum. ${parsed.content}"
        changed = true
      }
      expectedNum++
    }
    return if (changed) lines.joinToString("\n") else text
  }

  private fun handleDashBulletTrigger(newText: String, cursor: Int): TextFieldValue? {
    val lineStart = newText.lastIndexOf('\n', (cursor - 2).coerceAtLeast(0)).let { idx ->
      if (cursor <= 1) 0 else if (idx < 0) 0 else idx + 1
    }
    // Only trigger when "- " is at the VERY start of the paragraph
    if (cursor - lineStart != 2) return null
    val lineSlice = newText.substring(lineStart, cursor)
    if (lineSlice != "- ") return null
    // Verify it wasn't preceded by non-newline characters (inline '-' check already guaranteed by cursor - lineStart == 2)
    val updated = newText.substring(0, lineStart) + "• " + newText.substring(cursor)
    return TextFieldValue(
      text = updated,
      selection = TextRange(lineStart + 2),
    )
  }

  private fun handleBackspaceOnListMarker(
    oldText: String,
    newText: String,
    newCursor: Int,
  ): TextFieldValue? {
    val lineStart = oldText.lastIndexOf('\n', (newCursor).coerceAtLeast(0)).let { idx ->
      if (newCursor == 0) 0 else if (idx < 0) 0 else idx + 1
    }
    val oldLineEnd = oldText.indexOf('\n', lineStart).let { if (it < 0) oldText.length else it }
    val oldLine = oldText.substring(lineStart, oldLineEnd)
    val parsed = parseLine(oldLine)
    if (parsed.kind == ListLineKind.NONE) return null

    // Trigger clean marker exit ONLY if the user backspaced inside the marker of an empty list line
    val wasAtEndOfMarker = (newCursor + 1) == lineStart + parsed.contentStartOffset
    if (wasAtEndOfMarker && parsed.content.isEmpty()) {
      val newLineEnd = newText.indexOf('\n', lineStart).let { if (it < 0) newText.length else it }
      val updated = newText.removeRange(lineStart, newLineEnd)
      return TextFieldValue(
        text = updated,
        selection = TextRange(lineStart.coerceIn(0, updated.length)),
      )
    }
    return null
  }

  /**
   * Builds a [VisualTransformation] that adds a visual left indent and bold accented styling to
   * list markers without changing the underlying saved plain text or corrupting cursor offsets.
   */
  fun visualTransformation(
    markerColor: Color,
    indentSpaces: Int = 2,
  ): VisualTransformation = ListVisualTransformation(markerColor = markerColor, indentSpaces = indentSpaces)

  private val AUTO_CAP_DELIMITERS = setOf(' ', '.', ',', '!', '?', ';', ':', ')')
}

object AutoCapitalizeHelper {
  private val DELIMITERS = setOf(' ', '\n', '.', ',', '!', '?', ';', ':', ')')

  fun applyStandaloneIOnDelimiter(value: TextFieldValue): TextFieldValue? {
    if (value.composition != null || !value.selection.collapsed) return null
    val cursor = value.selection.start
    if (cursor < 2) return null
    val text = value.text
    val delim = text[cursor - 1]
    if (delim !in DELIMITERS) return null
    val iPos = cursor - 2
    if (text[iPos] != 'i') return null
    val beforeOk = iPos == 0 || text[iPos - 1].isWhitespace() || text[iPos - 1] in setOf('(', '"', '“', '\'')
    if (!beforeOk) return null
    val updated = text.substring(0, iPos) + 'I' + text.substring(iPos + 1)
    return TextFieldValue(
      text = updated,
      selection = value.selection,
      composition = null,
    )
  }
}

/**
 * Presentation-only [VisualTransformation] for list items.
 *
 * Inserts non-saved visual indent spaces before recognized list markers (`1. `, `• `, `* `) and
 * styles the marker with semi-bold weight and accent color while maintaining an exact bidirectional
 * [OffsetMapping] so cursor placement, selection handles, and taps stay perfectly aligned.
 */
class ListVisualTransformation(
  private val markerColor: Color,
  private val indentSpaces: Int = 2,
) : VisualTransformation {

  override fun filter(text: AnnotatedString): TransformedText {
    val raw = text.text
    if (raw.isEmpty() || indentSpaces <= 0) {
      return TransformedText(text, OffsetMapping.Identity)
    }

    val indentStr = " ".repeat(indentSpaces)
    val builder = AnnotatedString.Builder()
    val lineStarts = mutableListOf<Int>()
    val lineOffsetsAfterIndent = mutableListOf<Int>() // transformed delta per line

    var pos = 0
    var cumulativeIndent = 0
    while (pos <= raw.length) {
      val nlIdx = raw.indexOf('\n', pos).let { if (it < 0) raw.length else it }
      val line = raw.substring(pos, nlIdx)
      val parsed = AutoListFormatter.parseLine(line)

      if (parsed.kind != ListLineKind.NONE) {
        lineStarts.add(pos)
        cumulativeIndent += indentSpaces
        lineOffsetsAfterIndent.add(cumulativeIndent)

        builder.append(indentStr)
        val markerStart = builder.length
        builder.append(parsed.markerText)
        builder.addStyle(
          SpanStyle(color = markerColor, fontWeight = FontWeight.Bold),
          markerStart,
          builder.length,
        )
        builder.append(parsed.content)
      } else {
        builder.append(line)
      }

      if (nlIdx < raw.length) {
        builder.append('\n')
        pos = nlIdx + 1
      } else {
        break
      }
    }

    if (lineStarts.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }

    val originalLen = raw.length
    val transformedLen = builder.length

    val mapping =
      object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
          val clamped = offset.coerceIn(0, originalLen)
          var extra = 0
          for (start in lineStarts) {
            if (clamped >= start) extra += indentSpaces else break
          }
          return (clamped + extra).coerceIn(0, transformedLen)
        }

        override fun transformedToOriginal(offset: Int): Int {
          val clamped = offset.coerceIn(0, transformedLen)
          var origOffset = clamped
          for (i in lineStarts.indices) {
            val origStart = lineStarts[i]
            val transStart = origStart + i * indentSpaces
            if (clamped < transStart) break
            if (clamped < transStart + indentSpaces) {
              return origStart.coerceIn(0, originalLen)
            }
            origOffset -= indentSpaces
          }
          return origOffset.coerceIn(0, originalLen)
        }
      }

    return TransformedText(builder.toAnnotatedString(), mapping)
  }
}
