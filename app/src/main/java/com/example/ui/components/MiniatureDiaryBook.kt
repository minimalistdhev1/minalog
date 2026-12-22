package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.JournalSpinePalette
import com.example.data.preferences.BindingMode
import com.example.data.preferences.NotebookBindingConfig
import com.example.ui.theme.LocalNotebookBindingConfig
import com.example.ui.theme.LocalNotebookRimEnabled

val MiniatureBookShape: Shape =
  RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp)

val MiniatureGridBookShape: Shape =
  RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 13.dp, bottomEnd = 13.dp)

val MiniatureRimlessBookShape: Shape = RoundedCornerShape(10.dp)

val MiniatureRimlessGridBookShape: Shape = RoundedCornerShape(12.dp)

/** Constant subtle veil opacity (strictly within the v3.0.2 0.10–0.15 range). */
const val LOCKED_COVER_OVERLAY_ALPHA: Float = 0.12f

/** Resolves the wire colour to draw on a spiral binding given global binding preferences and cover colour. */
fun resolveEffectiveBindingColor(
  bindingConfig: NotebookBindingConfig,
  perCoverColor: Color,
  coverAverageArgb: Int? = null,
): Color =
  when (bindingConfig.mode) {
    BindingMode.AUTO ->
      if (coverAverageArgb != null) {
        Color(
          JournalSpinePalette.complementaryBindingColor(
            coverAverageArgb = coverAverageArgb,
          )
        )
      } else {
        perCoverColor
      }
    BindingMode.MANUAL,
    BindingMode.RANDOM -> Color(bindingConfig.colorArgb)
  }

/**
 * Runtime-rendered twin-loop (double-wire / Wire-O) physical spiral binding along the left edge.
 * Renders evenly spaced dark punched rectangular slots and pairs of rounded coated-wire arches
 * with restrained metallic/coated cylindrical shading and subtle contact shadow.
 */
@Composable
fun TwinLoopSpiralBinding(
  wireColor: Color,
  width: Dp = 12.dp,
  modifier: Modifier = Modifier,
  holeColor: Color = Color(0xFF1D1E20),
) {
  val wireLuminance = wireColor.luminance()
  val highlightColor =
    if (wireLuminance > 0.85f) Color.White
    else lerp(wireColor, Color.White, 0.36f)
  val undersideColor =
    if (wireLuminance < 0.12f) lerp(wireColor, Color.Black, 0.45f)
    else lerp(wireColor, Color.Black, 0.28f)
  val shadowColor = Color.Black.copy(alpha = 0.26f)
  val edgeSeamColor = Color.Black.copy(alpha = 0.18f)

  Canvas(modifier = modifier.width(width).fillMaxHeight()) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@Canvas

    // Determine clean proportional count of twin-loop pairs based on rendered height
    val approxPitch = (w * 1.18f).coerceAtLeast(10f)
    val pairCount = (h / approxPitch).toInt().coerceIn(5, 11)
    val topMargin = h * 0.085f
    val usableHeight = (h - topMargin * 2f).coerceAtLeast(1f)
    val step = if (pairCount > 1) usableHeight / (pairCount - 1) else 0f

    val strokePx = (w * 0.145f).coerceIn(1.5f, 3.6f)
    val pairGap = (strokePx * 1.55f).coerceAtLeast(2.4f)
    val holeWidth = (w * 0.24f).coerceAtLeast(2.2f)
    val holeHeight = (strokePx * 1.35f).coerceAtLeast(2.0f)
    val holeLeft = w - holeWidth - (w * 0.04f)
    val loopStartX = w * 0.08f
    val loopEndX = holeLeft + holeWidth * 0.55f

    // Subtle vertical binding seam shadow separating loops from cover face
    drawLine(
      color = edgeSeamColor,
      start = Offset(w - 0.8f, 0f),
      end = Offset(w - 0.8f, h),
      strokeWidth = 1.2f,
    )

    for (i in 0 until pairCount) {
      val centerY = topMargin + i * step
      val offsets = floatArrayOf(-pairGap * 0.5f, pairGap * 0.5f)

      for (dy in offsets) {
        val y = centerY + dy
        // Punched rectangular slot into the binding edge
        drawRoundRect(
          color = holeColor,
          topLeft = Offset(holeLeft, y - holeHeight * 0.5f),
          size = Size(holeWidth, holeHeight),
          cornerRadius = CornerRadius(holeHeight * 0.28f, holeHeight * 0.28f),
        )

        // Slight arched double-wire path curving out over the edge
        val archLift = strokePx * 0.42f
        val wirePath =
          Path().apply {
            moveTo(loopStartX, y + archLift * 0.35f)
            cubicTo(
              loopStartX + (loopEndX - loopStartX) * 0.22f,
              y - archLift,
              loopStartX + (loopEndX - loopStartX) * 0.72f,
              y - archLift,
              loopEndX,
              y,
            )
          }

        // Soft cast shadow under each wire loop
        val shadowPath =
          Path().apply {
            moveTo(loopStartX, y + archLift * 0.35f + strokePx * 0.65f)
            cubicTo(
              loopStartX + (loopEndX - loopStartX) * 0.22f,
              y - archLift + strokePx * 0.65f,
              loopStartX + (loopEndX - loopStartX) * 0.72f,
              y - archLift + strokePx * 0.65f,
              loopEndX,
              y + strokePx * 0.55f,
            )
          }
        drawPath(
          path = shadowPath,
          color = shadowColor,
          style = Stroke(width = strokePx * 1.05f, cap = StrokeCap.Round),
        )

        // Underside rim for cylindrical depth
        drawPath(
          path = wirePath,
          color = undersideColor,
          style = Stroke(width = strokePx * 1.12f, cap = StrokeCap.Round),
        )

        // Main coated wire body
        drawPath(
          path = wirePath,
          color = wireColor,
          style = Stroke(width = strokePx * 0.88f, cap = StrokeCap.Round),
        )

        // Restrained metallic/coated top sheen highlight
        val sheenPath =
          Path().apply {
            moveTo(loopStartX + (loopEndX - loopStartX) * 0.14f, y - archLift * 0.38f)
            cubicTo(
              loopStartX + (loopEndX - loopStartX) * 0.35f,
              y - archLift * 1.08f,
              loopStartX + (loopEndX - loopStartX) * 0.62f,
              y - archLift * 1.08f,
              loopStartX + (loopEndX - loopStartX) * 0.82f,
              y - archLift * 0.35f,
            )
          }
        drawPath(
          path = sheenPath,
          color = highlightColor.copy(alpha = 0.72f),
          style = Stroke(width = (strokePx * 0.34f).coerceAtLeast(0.8f), cap = StrokeCap.Round),
        )
      }
    }
  }
}

/**
 * Legacy-compatible alias delegating to [TwinLoopSpiralBinding] so any existing callers stay valid.
 */
@Composable
fun MetallicSpineBinding(
  baseColor: Color,
  width: Dp = 10.dp,
  modifier: Modifier = Modifier,
) {
  TwinLoopSpiralBinding(
    wireColor = baseColor,
    width = width,
    modifier = modifier,
  )
}

/**
 * Consistent v3.0.2 locked notebook cover overlay:
 * - Translucent veil strictly at 0.12 opacity (within 0.10–0.15) preserving recognisable artwork
 * - Horizontal, bold "LOCKED" label
 * - Adaptive contrast: dark text on light covers, white text on dark covers
 * - Optional spiral binding remains rendered outside/beside this overlay
 */
@Composable
fun LockedNotebookOverlay(
  isLightCover: Boolean,
  modifier: Modifier = Modifier,
  hasCoverImage: Boolean = true,
  fontSize: TextUnit = 11.sp,
  letterSpacing: TextUnit = 1.6.sp,
  badgeModifier: Modifier = Modifier,
  labelModifier: Modifier = Modifier,
) {
  val veilColor =
    if (!hasCoverImage) Color.Transparent
    else if (isLightCover) Color.White.copy(alpha = LOCKED_COVER_OVERLAY_ALPHA)
    else Color.Black.copy(alpha = LOCKED_COVER_OVERLAY_ALPHA)

  val textColor = if (isLightCover) Color(0xFF141416) else Color.White
  val chipBg =
    if (isLightCover) Color.White.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.34f)
  val chipBorder =
    if (isLightCover) Color(0xFF141416).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.24f)

  Box(
    modifier = modifier.fillMaxSize().background(veilColor),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(4.dp),
      color = chipBg,
      border = BorderStroke(0.75.dp, chipBorder),
      modifier = badgeModifier.padding(horizontal = 4.dp),
    ) {
      Text(
        text = "LOCKED",
        color = textColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        letterSpacing = letterSpacing,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        modifier = labelModifier.padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }
  }
}

/**
 * Unified miniature diary book silhouette used across List views (All, Notes, Journals,
 * Favourites, Affirmations). Decouples natural cover artwork from the optional runtime-rendered
 * twin-loop spiral binding controlled by [showRim] / [LocalNotebookBindingConfig].
 */
@Composable
fun MiniatureDiaryBookCover(
  spineColor: Color,
  coverBackground: Color,
  modifier: Modifier = Modifier,
  spineWidth: Dp = 10.dp,
  spineModifier: Modifier = Modifier,
  showRim: Boolean = LocalNotebookRimEnabled.current,
  coverAverageArgb: Int? = null,
  coverContent: @Composable BoxScope.() -> Unit,
) {
  val bindingConfig = LocalNotebookBindingConfig.current
  val effectiveWireColor =
    resolveEffectiveBindingColor(
      bindingConfig = bindingConfig,
      perCoverColor = spineColor,
      coverAverageArgb = coverAverageArgb,
    )

  if (!showRim) {
    Surface(
      shape = MiniatureRimlessBookShape,
      color = coverBackground,
      border = null,
      shadowElevation = 0.dp,
      tonalElevation = 0.dp,
      modifier = modifier,
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(coverBackground),
        contentAlignment = Alignment.Center,
        content = coverContent,
      )
    }
    return
  }

  Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
    TwinLoopSpiralBinding(
      wireColor = effectiveWireColor,
      width = spineWidth,
      modifier = spineModifier,
    )
    Surface(
      shape = MiniatureBookShape,
      color = coverBackground,
      border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
      shadowElevation = 2.dp,
      tonalElevation = 0.dp,
      modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(coverBackground),
        contentAlignment = Alignment.Center,
      ) {
        coverContent()
        Box(
          modifier =
            Modifier.width(2.dp)
              .fillMaxHeight()
              .align(Alignment.CenterEnd)
              .background(
                Brush.horizontalGradient(
                  listOf(Color.Transparent, Color.White.copy(alpha = 0.14f))
                )
              )
        )
      }
    }
  }
}

/**
 * Unified miniature diary card frame used across Grid views (All, Notes, Journals, Favourites,
 * Affirmations) and Minalog Covers gallery. Decouples natural cover artwork from the optional
 * runtime-rendered twin-loop spiral binding controlled by [showRim] / [LocalNotebookBindingConfig].
 */
@Composable
fun MiniatureDiaryGridFrame(
  spineColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
  spineWidth: Dp = 13.dp,
  spineModifier: Modifier = Modifier,
  showRim: Boolean = LocalNotebookRimEnabled.current,
  coverAverageArgb: Int? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val bindingConfig = LocalNotebookBindingConfig.current
  val effectiveWireColor =
    resolveEffectiveBindingColor(
      bindingConfig = bindingConfig,
      perCoverColor = spineColor,
      coverAverageArgb = coverAverageArgb,
    )

  if (!showRim) {
    Surface(
      shape = MiniatureRimlessGridBookShape,
      color = containerColor,
      border = null,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier = modifier,
    ) {
      Box(modifier = Modifier.fillMaxSize(), content = content)
    }
    return
  }

  Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
    TwinLoopSpiralBinding(
      wireColor = effectiveWireColor,
      width = spineWidth,
      modifier = spineModifier,
    )
    Surface(
      shape = MiniatureGridBookShape,
      color = containerColor,
      border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
      tonalElevation = 0.dp,
      shadowElevation = 3.dp,
      modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        content()
        Box(
          modifier =
            Modifier.width(3.dp)
              .fillMaxHeight()
              .align(Alignment.CenterEnd)
              .background(
                Brush.horizontalGradient(
                  listOf(Color.Transparent, Color.White.copy(alpha = 0.16f))
                )
              )
        )
      }
    }
  }
}
