package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.journal.AutoListFormatter
import com.example.ui.journal.ListVisualTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoListAndCursorStabilityTest {

  private fun insertChar(old: TextFieldValue, ch: Char): TextFieldValue {
    val pos = old.selection.start
    val updated = old.text.substring(0, pos) + ch + old.text.substring(old.selection.end)
    val rawNew = TextFieldValue(text = updated, selection = TextRange(pos + 1))
    return AutoListFormatter.processEdit(old, rawNew)
  }

  private fun backspace(old: TextFieldValue): TextFieldValue {
    val pos = old.selection.start
    if (pos <= 0) return old
    val updated = old.text.removeRange(pos - 1, pos)
    val rawNew = TextFieldValue(text = updated, selection = TextRange(pos - 1))
    return AutoListFormatter.processEdit(old, rawNew)
  }

  @Test
  fun `scenario 1 to 3 - numbered list starts continues and increments cleanly`() {
    var v = TextFieldValue("1. First item", TextRange(13))
    v = insertChar(v, '\n')
    assertEquals("1. First item\n2. ", v.text)
    assertEquals(TextRange(v.text.length), v.selection)

    v = v.copy(text = v.text + "Second item", selection = TextRange(v.text.length + 11))
    v = insertChar(v, '\n')
    assertEquals("1. First item\n2. Second item\n3. ", v.text)
    assertEquals(TextRange(v.text.length), v.selection)
  }

  @Test
  fun `scenario 4 and 5 - numbered list exits cleanly on empty Enter and empty Backspace`() {
    val afterEnter = insertChar(TextFieldValue("1. First\n2. ", TextRange(12)), '\n')
    assertEquals("1. First\n", afterEnter.text)
    assertEquals(TextRange(9), afterEnter.selection)

    val afterBackspace = backspace(TextFieldValue("1. First\n2. ", TextRange(12)))
    assertEquals("1. First\n", afterBackspace.text)
    assertEquals(TextRange(9), afterBackspace.selection)
  }

  @Test
  fun `scenario 6 - inserting in middle of numbered list renumbers subsequent items`() {
    val old = TextFieldValue("1. First\n2. Second\n3. Third", TextRange(8))
    val next = insertChar(old, '\n')
    assertEquals("1. First\n2. \n3. Second\n4. Third", next.text)
    assertEquals(TextRange(12), next.selection)
  }

  @Test
  fun `scenario 7 to 10 - dash bullet converts to bullet symbol continues exits and ignores inline dash`() {
    // Leading "- " converts to "• "
    val startBullet = insertChar(TextFieldValue("-", TextRange(1)), ' ')
    assertEquals("• ", startBullet.text)
    assertEquals(TextRange(2), startBullet.selection)

    // Enter continues "• "
    val continued = insertChar(TextFieldValue("• Buy milk", TextRange(10)), '\n')
    assertEquals("• Buy milk\n• ", continued.text)
    assertEquals(TextRange(continued.text.length), continued.selection)

    // Empty Enter exits
    val exitedEnter = insertChar(TextFieldValue("• Buy milk\n• ", TextRange(13)), '\n')
    assertEquals("• Buy milk\n", exitedEnter.text)

    // Empty Backspace exits
    val exitedBs = backspace(TextFieldValue("• Buy milk\n• ", TextRange(13)))
    assertEquals("• Buy milk\n", exitedBs.text)

    // Inline dash must NOT convert
    val inlineDash = insertChar(TextFieldValue("well-", TextRange(5)), ' ')
    assertEquals("well- ", inlineDash.text)
    assertFalse(inlineDash.text.contains('•'))
  }

  @Test
  fun `scenario 11 to 13 - asterisk list continues exits and ignores inline math asterisk`() {
    val continued = insertChar(TextFieldValue("* Star item", TextRange(11)), '\n')
    assertEquals("* Star item\n* ", continued.text)
    assertEquals(TextRange(continued.text.length), continued.selection)

    val exitedEnter = insertChar(TextFieldValue("* Star item\n* ", TextRange(14)), '\n')
    assertEquals("* Star item\n", exitedEnter.text)

    val mathText = insertChar(TextFieldValue("2 *", TextRange(3)), ' ')
    assertEquals("2 * ", mathText.text)
  }

  @Test
  fun `scenario 14 - ListVisualTransformation keeps plain text untouched and maps offsets bidirectionally`() {
    val raw = "Intro\n1. Alpha\n• Beta\n* Gamma\nOutro"
    val transformation = ListVisualTransformation(markerColor = Color(0xFF2B4034), indentSpaces = 2)
    val transformed = transformation.filter(AnnotatedString(raw))

    // Visual string has 2-space indent on the 3 list lines
    assertTrue(transformed.text.text.contains("  1. Alpha"))
    assertTrue(transformed.text.text.contains("  • Beta"))
    assertTrue(transformed.text.text.contains("  * Gamma"))
    // Non-list lines are untouched
    assertTrue(transformed.text.text.startsWith("Intro\n"))
    assertTrue(transformed.text.text.endsWith("\nOutro"))

    // Every original offset round-trips safely inside bounds
    val mapping = transformed.offsetMapping
    for (orig in 0..raw.length) {
      val trans = mapping.originalToTransformed(orig)
      assertTrue("Transformed offset out of bounds: $trans", trans in 0..transformed.text.length)
      val back = mapping.transformedToOriginal(trans)
      assertEquals("Round-trip mismatch for orig=$orig -> trans=$trans -> back=$back", orig, back)
    }
    for (trans in 0..transformed.text.length) {
      val orig = mapping.transformedToOriginal(trans)
      assertTrue("Original offset out of bounds: $orig", orig in 0..raw.length)
    }
  }

  @Test
  fun `scenario 15 - standalone lowercase i auto-capitalizes on space punctuation and Enter`() {
    val afterSpace = insertChar(TextFieldValue("today i", TextRange(7)), ' ')
    assertEquals("today I ", afterSpace.text)

    val afterComma = insertChar(TextFieldValue("if i", TextRange(4)), ',')
    assertEquals("if I,", afterComma.text)

    val afterEnter = insertChar(TextFieldValue("yes i", TextRange(5)), '\n')
    assertEquals("yes I\n", afterEnter.text)

    // Words containing 'i' are never altered
    val wordCheck = insertChar(TextFieldValue("mini", TextRange(4)), ' ')
    assertEquals("mini ", wordCheck.text)
  }

  @Test
  fun `scenario 16 - active IME composition skips auto-mutation to prevent cursor jumps`() {
    val old = TextFieldValue("today i", TextRange(7))
    val composing =
      TextFieldValue(
        text = "today i ",
        selection = TextRange(8),
        composition = TextRange(6, 7),
      )
    val result = AutoListFormatter.processEdit(old, composing)
    assertEquals(composing.text, result.text)
    assertEquals(composing.composition, result.composition)
  }

  @Test
  fun `scenario 17 - sequential rapid edits preserve strictly monotonic cursor position`() {
    var v = TextFieldValue("", TextRange(0))
    val typed = "1. Morning thoughts\nCalm breath and gratitude.\n"
    for (ch in typed) {
      val prevCursor = v.selection.start
      v = insertChar(v, ch)
      assertTrue("Cursor jumped backwards from $prevCursor to ${v.selection.start}", v.selection.start >= prevCursor)
    }
    assertEquals("1. Morning thoughts\n2. Calm breath and gratitude.\n3. ", v.text)
  }
}
