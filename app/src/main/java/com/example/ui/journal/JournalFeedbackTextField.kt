package com.example.ui.journal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.ui.components.LeafTypographyRules
import com.example.ui.components.LeafTypographyVisualTransformation
import com.example.ui.components.drawAlignedRuledPaperGuidelines
import com.example.ui.components.drawLeafTypographyDecorations
import com.example.ui.components.exerciseBookTextStartPadding

val WritingFeedbackSpansSemanticsKey =
  SemanticsPropertyKey<List<WritingIssueSpan>>("WritingFeedbackSpans")
var SemanticsPropertyReceiver.writingFeedbackSpans by WritingFeedbackSpansSemanticsKey

private val DefaultEditorKeyboardOptions =
  KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

private class SyncedTextFieldValueRef(
  var latestValue: TextFieldValue,
  var lastComposedValue: TextFieldValue,
)

@Composable
fun JournalFeedbackTextField(
  value: TextFieldValue,
  onValueChange: (TextFieldValue) -> Unit,
  feedbackSpans: List<WritingIssueSpan>,
  isFeedbackVisible: Boolean,
  onFocusChanged: (Boolean) -> Unit,
  textStyle: TextStyle,
  cursorBrush: Brush,
  modifier: Modifier = Modifier,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  writingSurfaceConfig: EditorWritingSurfaceConfig? = null,
  enableLowercaseILeaf: Boolean = true,
  enableParagraphLeafStop: Boolean = false,
  suppressedLeafStopOffsets: Set<Int> = emptySet(),
  onLeafFullStopRestored: (Int) -> Unit = {},
  placeholder: @Composable () -> Unit = {},
) {
  var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
  val visibleSpans = if (isFeedbackVisible) feedbackSpans else emptyList()
  val currentVisibleState = rememberUpdatedState(isFeedbackVisible)
  val currentSpansState = rememberUpdatedState(visibleSpans)
  val currentRawTextState = rememberUpdatedState(value.text)
  val currentOnValueChange by rememberUpdatedState(onValueChange)
  val currentOnLeafFullStopRestored by rememberUpdatedState(onLeafFullStopRestored)
  val currentEnableParagraphLeafStop by rememberUpdatedState(enableParagraphLeafStop)
  val currentSuppressedStopOffsets by rememberUpdatedState(suppressedLeafStopOffsets)

  // Keep synchronous latest value across rapid multi-event IME bursts before recomposition so
  // backspace/leaf-stop checks never revert to a stale composed frame snapshot.
  val valueRef = remember { SyncedTextFieldValueRef(latestValue = value, lastComposedValue = value) }
  SideEffect {
    if (value != valueRef.lastComposedValue) {
      valueRef.lastComposedValue = value
      valueRef.latestValue = value
    }
  }

  val effectiveVisualTransformation =
    remember(
      visualTransformation,
      enableLowercaseILeaf,
      enableParagraphLeafStop,
      suppressedLeafStopOffsets,
    ) {
      if (enableLowercaseILeaf || enableParagraphLeafStop) {
        LeafTypographyVisualTransformation(
          enableLowercaseILeaf = enableLowercaseILeaf,
          enableParagraphLeafStop = enableParagraphLeafStop,
          suppressedStopOffsets = suppressedLeafStopOffsets,
          base = visualTransformation,
        )
      } else {
        visualTransformation
      }
    }
  val transformed = remember(value.text, effectiveVisualTransformation) {
    effectiveVisualTransformation.filter(AnnotatedString(value.text))
  }
  val currentOffsetMappingState = rememberUpdatedState(transformed.offsetMapping)
  val needsRawSemanticOverride =
    (enableLowercaseILeaf || enableParagraphLeafStop) &&
      (value.text.contains('i') || (enableParagraphLeafStop && value.text.contains(".\n")))
  val semanticRawText = remember(value.text) { AnnotatedString(value.text) }

  val resolvedInkColor =
    if (textStyle.color != Color.Unspecified) textStyle.color else LocalContentColor.current
  val currentInkColorState = rememberUpdatedState(resolvedInkColor)

  val textInkLuminance = resolvedInkColor.luminance()
  val isDarkBackground = textInkLuminance > 0.5f
  val spellingColor = if (isDarkBackground) Color(0xFFFF6B6B) else Color(0xFFD32F2F)
  val grammarColor = if (isDarkBackground) Color(0xFF64B5F6) else Color(0xFF1976D2)
  val styleColor = if (isDarkBackground) Color(0xFFFFCA28) else Color(0xFFB7791F)

  BasicTextField(
    value = value,
    onValueChange = { incoming ->
      val previous = valueRef.latestValue
      val restoredOffset =
        LeafTypographyRules.detectLeafFullStopBackspace(
          previous = previous,
          incoming = incoming,
          leafStopActiveInSession = currentEnableParagraphLeafStop,
          suppressedStopOffsets = currentSuppressedStopOffsets,
        )
      if (restoredOffset != null) {
        // First Backspace restores the ordinary '.' character instead of deleting it.
        currentOnLeafFullStopRestored(restoredOffset)
        currentOnValueChange(previous)
      } else {
        valueRef.latestValue = incoming
        currentOnValueChange(incoming)
      }
    },
    textStyle = textStyle,
    cursorBrush = cursorBrush,
    visualTransformation = effectiveVisualTransformation,
    keyboardOptions = DefaultEditorKeyboardOptions,
    onTextLayout = { textLayoutResult = it },
    modifier =
      modifier
        .onFocusChanged { focusState -> onFocusChanged(focusState.isFocused) }
        .semantics {
          if (needsRawSemanticOverride) {
            editableText = semanticRawText
          }
          writingFeedbackSpans = visibleSpans
        },
    decorationBox = { innerTextField ->
      val startGutter =
        if (writingSurfaceConfig != null) exerciseBookTextStartPadding(writingSurfaceConfig)
        else 0.dp
      Box(
        modifier =
          Modifier.drawBehind {
              if (writingSurfaceConfig != null && writingSurfaceConfig.ruledPaperEnabled) {
                val baseLineHeightPx =
                  if (textStyle.lineHeight.isSp) textStyle.lineHeight.toPx()
                  else 26.dp.toPx()
                val marginLineX = (startGutter - 8.dp).coerceAtLeast(0.dp).toPx()
                drawAlignedRuledPaperGuidelines(
                  config = writingSurfaceConfig,
                  textLayoutResult = textLayoutResult,
                  defaultLineHeightPx = baseLineHeightPx,
                  marginLineStartPx = marginLineX,
                )
              }
            }
            .drawWithContent {
              drawContent()
              val layout = textLayoutResult ?: return@drawWithContent
              val rawText = currentRawTextState.value
              val laidOutTextLength = layout.layoutInput.text.length
              if (rawText.isEmpty() || laidOutTextLength == 0) return@drawWithContent
              val offsetMapping = currentOffsetMappingState.value

              if (enableLowercaseILeaf || enableParagraphLeafStop) {
                drawLeafTypographyDecorations(
                  layout = layout,
                  rawText = rawText,
                  inkColor = currentInkColorState.value,
                  enableLowercaseILeaf = enableLowercaseILeaf,
                  enableParagraphLeafStop = enableParagraphLeafStop,
                  suppressedStopOffsets = suppressedLeafStopOffsets,
                  offsetMapping = offsetMapping,
                  textOriginOffset = androidx.compose.ui.geometry.Offset(startGutter.toPx(), 0f),
                )
              }

              val activeSpans = currentSpansState.value
              if (!currentVisibleState.value || activeSpans.isEmpty()) return@drawWithContent

              val waveAmplitude = 1.35.dp.toPx()
              val waveHalfCycle = 2.6.dp.toPx()
              val strokeWidth = 1.75.dp.toPx()
              val baselineOffset = 1.5.dp.toPx()

              for (span in activeSpans) {
                val rawStart = span.start.coerceIn(0, rawText.length)
                val rawEnd = span.end.coerceIn(rawStart, rawText.length)
                if (rawStart >= rawEnd) continue
                if (rawText.substring(rawStart, rawEnd) != span.originalText) continue

                val safeStart = offsetMapping.originalToTransformed(rawStart).coerceIn(0, laidOutTextLength)
                val safeEnd = offsetMapping.originalToTransformed(rawEnd).coerceIn(safeStart, laidOutTextLength)
                if (safeStart >= safeEnd) continue

                val startLine = layout.getLineForOffset(safeStart)
                val endLine = layout.getLineForOffset((safeEnd - 1).coerceAtLeast(safeStart))
                val strokeColor =
                  when (span.type) {
                    WritingIssueType.SPELLING -> spellingColor
                    WritingIssueType.GRAMMAR -> grammarColor
                    WritingIssueType.STYLE -> styleColor
                  }

                for (line in startLine..endLine) {
                  val left =
                    if (line == startLine) {
                      layout.getHorizontalPosition(safeStart, usePrimaryDirection = true)
                    } else {
                      layout.getLineLeft(line)
                    }
                  val right =
                    if (line == endLine) {
                      layout.getHorizontalPosition(safeEnd, usePrimaryDirection = true)
                    } else {
                      layout.getLineRight(line)
                    }
                  if (right - left < 2f) continue

                  val y = (layout.getLineBottom(line) - baselineOffset).coerceAtLeast(waveAmplitude + 1f)
                  val path =
                    buildSquigglePath(
                      startX = left,
                      endX = right,
                      baseY = y,
                      amplitude = waveAmplitude,
                      halfWave = waveHalfCycle,
                    )
                  drawPath(
                    path = path,
                    color = strokeColor,
                    style =
                      Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                      ),
                  )
                }
              }
            }
      ) {
        Box(modifier = Modifier.padding(start = startGutter)) {
          // Keep innerTextField in a fixed leading slot so clearing the placeholder on the first
          // character typed never shifts or recreates the editable field subtree.
          innerTextField()
          if (value.text.isEmpty()) {
            placeholder()
          }
        }
      }
    },
  )
}

private fun buildSquigglePath(
  startX: Float,
  endX: Float,
  baseY: Float,
  amplitude: Float,
  halfWave: Float,
): Path {
  val path = Path()
  path.moveTo(startX, baseY)
  var x = startX
  var up = true
  while (x < endX) {
    val nextX = (x + halfWave).coerceAtMost(endX)
    val midX = (x + nextX) * 0.5f
    val controlY = if (up) baseY - amplitude else baseY + amplitude
    path.quadraticTo(midX, controlY, nextX, baseY)
    x = nextX
    up = !up
  }
  return path
}
