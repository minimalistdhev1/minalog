package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.data.preferences.RuledPaperStyle
import kotlin.math.ceil

/**
 * Exact geometric clearances matching [drawEditorBindingRailsAndHoles] so user writing, cursor,
 * wrapped paragraphs, and scrolled lines remain strictly separated from binding rings, holes,
 * and outer page edges at all font sizes.
 */
object BindingSafeInsets {
  /** Outer bottom edge of top rings + collar (~22.dp + 8.2.dp = 30.2.dp). */
  val TOP_BINDING_EXTENT: Dp = 31.dp

  /** Distance from container bottom edge to top of bottom rings + collar (~22.dp + 8.2.dp = 30.2.dp). */
  val BOTTOM_BINDING_EXTENT: Dp = 31.dp

  /** Outer right edge of left vertical binding rail (10.dp + 6.dp). */
  val LEFT_RAIL_EXTENT: Dp = 16.dp

  /** Outer left edge distance of wide-screen right balance ring from page edge (13.dp + 4.2.dp). */
  val RIGHT_RING_EXTENT: Dp = 18.dp

  /** Safe non-scrolling writing viewport insets when ring binding is enabled. */
  val VIEWPORT_START: Dp = 30.dp
  val VIEWPORT_END: Dp = 24.dp
  val VIEWPORT_TOP: Dp = 44.dp
  val VIEWPORT_BOTTOM: Dp = 44.dp

  fun viewportPaddingValues(): PaddingValues =
    PaddingValues(
      start = VIEWPORT_START,
      end = VIEWPORT_END,
      top = VIEWPORT_TOP,
      bottom = VIEWPORT_BOTTOM,
    )
}

/**
 * Decorative binding rails & cutout holes layer for Notes and Journals editors.
 * Includes the bottom rail/holes AND two symmetrical top decorative cutout holes with rails
 * passing through naturally.
 *
 * CRITICAL LAYERING: This layer is drawn strictly BEHIND the text content so text is never
 * obscured, clipped, or passing behind rails.
 */
@Composable
fun EditorBindingDecorationLayer(
  enabled: Boolean,
  bindingColorArgb: Int,
  modifier: Modifier = Modifier,
) {
  if (!enabled) return
  val baseColor = Color(bindingColorArgb)
  Canvas(
    modifier = modifier.fillMaxSize().testTag("editor_binding_decoration_layer"),
  ) {
    drawEditorBindingRailsAndHoles(baseColor)
  }
}

private fun DrawScope.drawEditorBindingRailsAndHoles(baseColor: Color) {
  val railWidth = 6.dp.toPx()
  val railOffsetFromEdge = 10.dp.toPx()
  val holeRadius = 7.dp.toPx()
  val holeOffsetFromEdge = 13.dp.toPx()
  val highlight = Color.White.copy(alpha = 0.28f)
  val shadow = Color.Black.copy(alpha = 0.26f)

  val leftRailX = railOffsetFromEdge
  val rightRailX = size.width - railOffsetFromEdge - railWidth

  // Vertical metallic rails along left edge (subtle secondary accent) and symmetrical top/bottom rings
  val railBrush =
    Brush.horizontalGradient(
      colors = listOf(shadow, baseColor, highlight, baseColor, shadow),
      startX = leftRailX,
      endX = leftRailX + railWidth,
    )
  drawRoundRect(
    brush = railBrush,
    topLeft = Offset(leftRailX, 20.dp.toPx()),
    size = Size(railWidth, (size.height - 40.dp.toPx()).coerceAtLeast(0f)),
    cornerRadius = CornerRadius(railWidth / 2f, railWidth / 2f),
    alpha = 0.42f,
  )

  // Two symmetrical decorative cutout holes at the TOP with rails passing through
  val topHoleY = 22.dp.toPx()
  val bottomHoleY = (size.height - 22.dp.toPx()).coerceAtLeast(topHoleY + 48.dp.toPx())
  val topHoleXs = listOf(size.width * 0.24f, size.width * 0.76f)
  val bottomHoleXs = listOf(size.width * 0.24f, size.width * 0.76f)

  // Horizontal subtle binding rail connecting the two top holes
  val barHeight = 4.dp.toPx()
  val topBarBrush =
    Brush.verticalGradient(
      colors = listOf(highlight, baseColor.copy(alpha = 0.55f), shadow),
      startY = topHoleY - barHeight / 2f,
      endY = topHoleY + barHeight / 2f,
    )
  drawRoundRect(
    brush = topBarBrush,
    topLeft = Offset(topHoleXs.first() - 10.dp.toPx(), topHoleY - barHeight / 2f),
    size = Size((topHoleXs.last() - topHoleXs.first()) + 20.dp.toPx(), barHeight),
    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
    alpha = 0.55f,
  )

  // Horizontal subtle binding rail connecting the two bottom holes
  val bottomBarBrush =
    Brush.verticalGradient(
      colors = listOf(highlight, baseColor.copy(alpha = 0.55f), shadow),
      startY = bottomHoleY - barHeight / 2f,
      endY = bottomHoleY + barHeight / 2f,
    )
  drawRoundRect(
    brush = bottomBarBrush,
    topLeft = Offset(bottomHoleXs.first() - 10.dp.toPx(), bottomHoleY - barHeight / 2f),
    size = Size((bottomHoleXs.last() - bottomHoleXs.first()) + 20.dp.toPx(), barHeight),
    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
    alpha = 0.55f,
  )

  // Draw the two top cutout holes with metallic collar ring & vertical rail notch
  topHoleXs.forEach { cx ->
    drawBindingCutoutHole(
      center = Offset(cx, topHoleY),
      radius = holeRadius,
      baseColor = baseColor,
      isTop = true,
      railEnd = 0f,
    )
  }

  // Draw the two bottom cutout holes with metallic collar ring & vertical rail notch
  bottomHoleXs.forEach { cx ->
    drawBindingCutoutHole(
      center = Offset(cx, bottomHoleY),
      radius = holeRadius,
      baseColor = baseColor,
      isTop = false,
      railEnd = size.height,
    )
  }

  // Subtle right-edge balance ring indicator only when canvas is wide (tablets/landscape)
  if (size.width > 560.dp.toPx() && rightRailX > leftRailX + 100.dp.toPx()) {
    drawCircle(
      color = baseColor.copy(alpha = 0.25f),
      radius = holeRadius * 0.6f,
      center = Offset(size.width - holeOffsetFromEdge, topHoleY),
    )
  }
}

private fun DrawScope.drawBindingCutoutHole(
  center: Offset,
  radius: Float,
  baseColor: Color,
  isTop: Boolean,
  railEnd: Float,
) {
  val wireWidth = 3.2.dp.toPx()
  // Cutout punch hole
  drawCircle(
    color = Color.Black.copy(alpha = 0.28f),
    radius = radius,
    center = center,
  )
  drawCircle(
    color = Color.White.copy(alpha = 0.14f),
    radius = radius * 0.82f,
    center = Offset(center.x, center.y + (if (isTop) 1.dp.toPx() else -1.dp.toPx())),
  )
  // Metallic collar ring around the hole
  drawCircle(
    color = baseColor.copy(alpha = 0.72f),
    radius = radius + 1.2.dp.toPx(),
    center = center,
    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()),
  )
  // Wire loop passing naturally through the hole to the outer edge
  val startY = if (isTop) railEnd else center.y
  val endY = if (isTop) center.y else railEnd
  drawRoundRect(
    brush =
      Brush.horizontalGradient(
        colors =
          listOf(
            Color.Black.copy(alpha = 0.28f),
            baseColor.copy(alpha = 0.88f),
            Color.White.copy(alpha = 0.35f),
            baseColor.copy(alpha = 0.82f),
          ),
        startX = center.x - wireWidth / 2f,
        endX = center.x + wireWidth / 2f,
      ),
    topLeft = Offset(center.x - wireWidth / 2f, startY),
    size = Size(wireWidth, (endY - startY).coerceAtLeast(1f)),
    cornerRadius = CornerRadius(wireWidth / 2f, wireWidth / 2f),
  )
}

/**
 * Draws actual baseline-aligned ruled-paper guidelines behind a text editor using the live
 * TextLayoutResult (handling Enter, line wrapping, font size changes, and scrolling).
 */
fun DrawScope.drawAlignedRuledPaperGuidelines(
  config: EditorWritingSurfaceConfig,
  textLayoutResult: TextLayoutResult?,
  defaultLineHeightPx: Float,
  marginLineStartPx: Float,
) {
  if (!config.ruledPaperEnabled) return

  val lineColor = Color(config.lineColorArgb)
  val strokeWidth =
    when (config.ruledPaperStyle) {
      RuledPaperStyle.EXERCISE_BOOK -> 1.1.dp.toPx()
      RuledPaperStyle.JOTTER -> 1.0.dp.toPx()
      RuledPaperStyle.DIARY -> 0.75.dp.toPx()
    }
  val effectiveAlpha =
    when (config.ruledPaperStyle) {
      RuledPaperStyle.DIARY -> (lineColor.alpha * 0.78f).coerceIn(0.14f, 0.85f)
      else -> lineColor.alpha.coerceIn(0.18f, 0.92f)
    }
  val resolvedLineColor = lineColor.copy(alpha = effectiveAlpha)

  // Horizontal padding for Diary subtle elegant feel
  val lineStartX = if (config.ruledPaperStyle == RuledPaperStyle.DIARY) 8.dp.toPx() else 0f
  val lineEndX =
    if (config.ruledPaperStyle == RuledPaperStyle.DIARY) {
      (size.width - 8.dp.toPx()).coerceAtLeast(lineStartX)
    } else {
      size.width
    }

  val baselineOffset = 3.dp.toPx()
  var lastLineBottom = 0f

  if (textLayoutResult != null && textLayoutResult.lineCount > 0) {
    for (line in 0 until textLayoutResult.lineCount) {
      val baselineY = textLayoutResult.getLineBaseline(line) + baselineOffset
      if (baselineY in 0f..size.height) {
        drawLine(
          color = resolvedLineColor,
          start = Offset(lineStartX, baselineY),
          end = Offset(lineEndX, baselineY),
          strokeWidth = strokeWidth,
        )
      }
      lastLineBottom = textLayoutResult.getLineBottom(line)
    }
  }

  val stepPx =
    if (textLayoutResult != null && textLayoutResult.lineCount >= 2) {
      (textLayoutResult.getLineBaseline(1) - textLayoutResult.getLineBaseline(0))
        .coerceAtLeast(defaultLineHeightPx * 0.85f)
    } else {
      defaultLineHeightPx.coerceAtLeast(24.dp.toPx())
    }

  // Continue ruling cleanly down the remainder of the writing area
  val firstContinuationY =
    if (textLayoutResult != null && textLayoutResult.lineCount > 0) {
      textLayoutResult.getLineBaseline(textLayoutResult.lineCount - 1) + baselineOffset + stepPx
    } else {
      stepPx.coerceAtLeast(26.dp.toPx())
    }

  if (stepPx > 4f) {
    val maxLines = ceil(((size.height - firstContinuationY).coerceAtLeast(0f)) / stepPx).toInt() + 1
    var y = firstContinuationY
    var drawn = 0
    while (y <= size.height && drawn < maxLines && drawn < 400) {
      drawLine(
        color = resolvedLineColor,
        start = Offset(lineStartX, y),
        end = Offset(lineEndX, y),
        strokeWidth = strokeWidth,
      )
      y += stepPx
      drawn++
    }
  }

  // Single vertical margin line ONLY for EXERCISE_BOOK style (positioned inside left gutter
  // so it never interferes with text input).
  if (config.ruledPaperStyle == RuledPaperStyle.EXERCISE_BOOK && marginLineStartPx > 2.dp.toPx()) {
    drawLine(
      color = Color(config.marginLineColorArgb),
      start = Offset(marginLineStartPx, 0f),
      end = Offset(marginLineStartPx, maxOf(size.height, lastLineBottom)),
      strokeWidth = 1.25.dp.toPx(),
    )
  }
}

/**
 * Convenience container that guarantees:
 * 1) Optional [backgroundContent] renders behind the rings.
 * 2) Decorative binding rails/holes render strictly BEHIND foreground editor content.
 * 3) When [config.bindingEnabled] is true, [content] lives inside a clipped viewport box inset by
 *    [BindingSafeInsets.viewportPaddingValues] so scrolled or wrapped text at any font size can
 *    never intersect the metal rings, circular holes, or outer page edge.
 */
@Composable
fun NotebookWritingSurfaceContainer(
  config: EditorWritingSurfaceConfig,
  modifier: Modifier = Modifier,
  backgroundContent: @Composable BoxScope.() -> Unit = {},
  content: @Composable BoxScope.() -> Unit,
) {
  Box(modifier = modifier) {
    backgroundContent()
    EditorBindingDecorationLayer(
      enabled = config.bindingEnabled,
      bindingColorArgb = config.bindingColorArgb,
      modifier = Modifier.matchParentSize(),
    )
    Box(
      modifier =
        Modifier.fillMaxSize()
          .let { base ->
            if (config.bindingEnabled) {
              base.padding(BindingSafeInsets.viewportPaddingValues()).clipToBounds()
            } else {
              base
            }
          }
          .testTag("writing_safe_viewport"),
      content = content,
    )
  }
}

fun exerciseBookTextStartPadding(config: EditorWritingSurfaceConfig): Dp {
  return if (config.ruledPaperEnabled && config.ruledPaperStyle == RuledPaperStyle.EXERCISE_BOOK) {
    34.dp
  } else {
    0.dp
  }
}
