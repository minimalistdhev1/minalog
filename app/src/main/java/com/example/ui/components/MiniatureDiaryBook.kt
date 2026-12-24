package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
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

/**
 * Proportional binding reference geometry (5 cm book reference):
 * - Cutout anchor inset from left cover edge: 0.5–0.7 cm (~10–14% width) -> 12%
 * - Vertical binding region: starts ~30% of height, ends ~80–90% of height -> 30%..85%
 */
const val BINDING_INSET_FRACTION: Float = 0.12f
const val BINDING_START_Y_FRACTION: Float = 0.30f
const val BINDING_END_Y_FRACTION: Float = 0.85f

/**
 * Computes the exact horizontal safe start clearance (in pixels) required so rendered text,
 * badges, and preview content never touch or clip into the spiral binding wire, cutout hole,
 * bevel rim, or outer left edge at any card size or screen density.
 */
fun computeMiniatureBindingStartInsetPx(
  widthPx: Float,
  showRim: Boolean,
  density: Float = 1f,
): Float {
  if (!showRim || widthPx <= 0f) return (8f * density).coerceAtLeast(0f)
  val insetX = widthPx * BINDING_INSET_FRACTION
  val holeRadius = (widthPx * 0.036f).coerceIn(2.0f, 6.2f)
  // Bevel rim extends to holeRadius * 1.18f + 0.16f * holeRadius (~1.34f); add generous paper clearance.
  val bevelOuterRight = insetX + holeRadius * 1.45f
  val visualClearance = (6f * density).coerceAtLeast(4f)
  return bevelOuterRight + visualClearance
}

/**
 * Shared safe viewport for home-screen miniature diary cards (Notes, Journals, Affirmations).
 * Measures available card bounds dynamically and constrains foreground content strictly inside
 * the usable page area away from spiral rings, punched holes, and outer cover edges.
 */
@Composable
fun MiniatureDiaryContentArea(
  modifier: Modifier = Modifier,
  showRim: Boolean = LocalNotebookRimEnabled.current,
  topPadding: Dp = 10.dp,
  endPadding: Dp = 10.dp,
  bottomPadding: Dp = 10.dp,
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable BoxScope.() -> Unit,
) {
  val density = LocalDensity.current
  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = contentAlignment,
  ) {
    val widthPx = with(density) { maxWidth.toPx() }
    val startPx = computeMiniatureBindingStartInsetPx(widthPx, showRim, density.density)
    val startDp =
      with(density) { startPx.toDp() }
        .coerceAtMost((maxWidth * 0.36f).coerceAtLeast(0.dp))
    val safeEnd = endPadding.coerceAtMost((maxWidth * 0.14f).coerceAtLeast(0.dp))
    val safeTop = topPadding.coerceAtMost((maxHeight * 0.14f).coerceAtLeast(0.dp))
    val safeBottom = bottomPadding.coerceAtMost((maxHeight * 0.14f).coerceAtLeast(0.dp))
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(start = startDp, top = safeTop, end = safeEnd, bottom = safeBottom)
          .clipToBounds(),
      contentAlignment = contentAlignment,
      content = content,
    )
  }
}

data class FrostedGlassColors(
  val containerColor: Color,
  val borderColor: Color,
  val contentColor: Color,
)

/**
 * Translucent frosted-glass styling for subtle home-screen card labels and badges
 * so cover artwork shows through while maintaining crisp readability.
 */
fun frostedGlassBadgeColors(isDarkBackground: Boolean): FrostedGlassColors =
  if (isDarkBackground) {
    FrostedGlassColors(
      containerColor = Color.Black.copy(alpha = 0.26f),
      borderColor = Color.White.copy(alpha = 0.20f),
      contentColor = Color.White.copy(alpha = 0.90f),
    )
  } else {
    FrostedGlassColors(
      containerColor = Color.White.copy(alpha = 0.34f),
      borderColor = Color.White.copy(alpha = 0.46f),
      contentColor = Color(0xFF1A1C19).copy(alpha = 0.86f),
    )
  }

/** Compact frosted-glass pill label used for Note, Journal, Affirmation, and Protected tags. */
@Composable
fun FrostedCardLabel(
  text: String,
  isDarkBackground: Boolean,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  labelModifier: Modifier = Modifier,
) {
  val palette = frostedGlassBadgeColors(isDarkBackground)
  Surface(
    shape = RoundedCornerShape(7.dp),
    color = palette.containerColor,
    border = BorderStroke(0.6.dp, palette.borderColor),
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(10.dp),
          tint = palette.contentColor,
        )
        Spacer(modifier = Modifier.width(3.dp))
      }
      Text(
        text = text,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.35.sp,
            fontWeight = FontWeight.Medium,
          ),
        color = palette.contentColor,
        maxLines = 1,
        softWrap = false,
        modifier = labelModifier,
      )
    }
  }
}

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
 * Runtime-rendered spiral binding integrated directly into the notebook cover silhouette.
 * Loops curve from the left edge of the cover through small rounded cutout holes inset at ~12%
 * of book width, spanning ~30%–85% of book height, with subtle bevel rims, recessed cavities,
 * soft contact shadows, and cylindrical coated/metallic wire shading.
 */
@Composable
fun IntegratedSpiralBinding(
  wireColor: Color,
  modifier: Modifier = Modifier,
  holeColor: Color = Color(0xFF141517),
) {
  val wireLuminance = wireColor.luminance()
  val highlightColor =
    if (wireLuminance > 0.85f) Color.White
    else lerp(wireColor, Color.White, 0.38f)
  val undersideColor =
    if (wireLuminance < 0.12f) lerp(wireColor, Color.Black, 0.50f)
    else lerp(wireColor, Color.Black, 0.32f)
  val shadowColor = Color.Black.copy(alpha = 0.28f)
  val holeRimLight = Color.White.copy(alpha = 0.22f)
  val holeRimDark = Color.Black.copy(alpha = 0.38f)

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@Canvas

    val insetX = w * BINDING_INSET_FRACTION
    val startY = h * BINDING_START_Y_FRACTION
    val endY = h * BINDING_END_Y_FRACTION
    val spanY = (endY - startY).coerceAtLeast(1f)

    // Balanced loop count: 5 for compact list thumbnails, 6 for grid/preview covers.
    val loopCount = if (h < 180f) 5 else 6
    val step = if (loopCount > 1) spanY / (loopCount - 1) else 0f

    // Proportional rounded cutout radius & wire gauge scaled strictly to cover width.
    val holeRadius = (w * 0.036f).coerceIn(2.0f, 6.2f)
    val holeCenterX = insetX
    val strokePx = (holeRadius * 1.15f).coerceIn(2.1f, 6.4f)
    val loopStartX = (w * 0.008f).coerceAtLeast(0.5f)
    val loopEndX = holeCenterX + holeRadius * 0.12f
    val archRise = (holeRadius * 1.55f).coerceAtLeast(3.2f)

    // Subtle edge crease line hinting at cover thickness near the binding fold.
    val foldX = w * 0.045f
    drawLine(
      color = Color.Black.copy(alpha = 0.10f),
      start = Offset(foldX, 0f),
      end = Offset(foldX, h),
      strokeWidth = 1.0f,
    )

    for (i in 0 until loopCount) {
      val centerY = startY + i * step

      // 1. Subtle bevel ring around the punched cutout opening
      drawCircle(
        color = holeRimLight,
        radius = holeRadius * 1.18f,
        center = Offset(holeCenterX + holeRadius * 0.16f, centerY + holeRadius * 0.18f),
      )
      drawCircle(
        color = holeRimDark,
        radius = holeRadius * 1.10f,
        center = Offset(holeCenterX - holeRadius * 0.08f, centerY - holeRadius * 0.08f),
      )

      // 2. Small rounded recessed cutout cavity inside the cover
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0xFF0A0B0C), holeColor, Color(0xFF282B30)),
            center = Offset(holeCenterX + holeRadius * 0.15f, centerY + holeRadius * 0.15f),
            radius = holeRadius * 1.35f,
          ),
        radius = holeRadius,
        center = Offset(holeCenterX, centerY),
      )

      // 3. Soft contact shadow cast onto the cover under the arched loop
      val shadowPath =
        Path().apply {
          moveTo(loopStartX, centerY + strokePx * 0.85f)
          cubicTo(
            loopStartX + (loopEndX - loopStartX) * 0.20f,
            centerY - archRise * 0.82f + strokePx * 0.95f,
            loopStartX + (loopEndX - loopStartX) * 0.78f,
            centerY - archRise * 0.78f + strokePx * 0.95f,
            loopEndX,
            centerY + strokePx * 0.45f,
          )
        }
      drawPath(
        path = shadowPath,
        color = shadowColor,
        style = Stroke(width = strokePx * 1.08f, cap = StrokeCap.Round),
      )

      // 4. Rounded spiral wire path curving from the cover edge directly into the cutout
      val wirePath =
        Path().apply {
          moveTo(loopStartX, centerY + strokePx * 0.28f)
          cubicTo(
            loopStartX + (loopEndX - loopStartX) * 0.18f,
            centerY - archRise,
            loopStartX + (loopEndX - loopStartX) * 0.82f,
            centerY - archRise,
            loopEndX,
            centerY + holeRadius * 0.05f,
          )
        }

      // Underside cylindrical depth
      drawPath(
        path = wirePath,
        color = undersideColor,
        style = Stroke(width = strokePx * 1.14f, cap = StrokeCap.Round),
      )

      // Main coated/metallic wire body
      drawPath(
        path = wirePath,
        color = wireColor,
        style = Stroke(width = strokePx * 0.86f, cap = StrokeCap.Round),
      )

      // Restrained sheen highlight curving along top of wire
      val sheenPath =
        Path().apply {
          moveTo(loopStartX + (loopEndX - loopStartX) * 0.16f, centerY - archRise * 0.48f)
          cubicTo(
            loopStartX + (loopEndX - loopStartX) * 0.36f,
            centerY - archRise * 0.92f,
            loopStartX + (loopEndX - loopStartX) * 0.64f,
            centerY - archRise * 0.92f,
            loopStartX + (loopEndX - loopStartX) * 0.84f,
            centerY - archRise * 0.40f,
          )
        }
      drawPath(
        path = sheenPath,
        color = highlightColor.copy(alpha = 0.72f),
        style = Stroke(width = (strokePx * 0.32f).coerceAtLeast(0.8f), cap = StrokeCap.Round),
      )

      // 5. Subtle recessed shadow tip where the wire plunges into the cutout hole
      drawCircle(
        color = Color.Black.copy(alpha = 0.42f),
        radius = holeRadius * 0.55f,
        center = Offset(holeCenterX + holeRadius * 0.08f, centerY + holeRadius * 0.22f),
      )
    }
  }
}

/**
 * Legacy-compatible alias delegating to [IntegratedSpiralBinding].
 */
@Composable
fun TwinLoopSpiralBinding(
  wireColor: Color,
  @Suppress("UNUSED_PARAMETER") width: Dp = 12.dp,
  modifier: Modifier = Modifier,
  holeColor: Color = Color(0xFF141517),
) {
  IntegratedSpiralBinding(
    wireColor = wireColor,
    modifier = modifier,
    holeColor = holeColor,
  )
}

/**
 * Legacy-compatible alias delegating to [IntegratedSpiralBinding].
 */
@Composable
fun MetallicSpineBinding(
  baseColor: Color,
  @Suppress("UNUSED_PARAMETER") width: Dp = 10.dp,
  modifier: Modifier = Modifier,
) {
  IntegratedSpiralBinding(
    wireColor = baseColor,
    modifier = modifier,
  )
}

/**
 * Consistent v3.0.2 locked notebook cover overlay (Option A — vertical LOCKED typography):
 * - Translucent veil strictly at 0.12 opacity (within 0.10–0.15) preserving recognisable artwork
 * - Prominent vertical bold "L / O / C / K / E / D" typography with no badge/box/border
 * - Adaptive contrast: dark ink on light covers, white ink on dark covers
 * - Optional integrated spiral binding remains visible along the left inset
 */
@Composable
fun LockedNotebookOverlay(
  isLightCover: Boolean,
  modifier: Modifier = Modifier,
  hasCoverImage: Boolean = true,
  fontSize: TextUnit = 15.sp,
  letterSpacing: TextUnit = 0.sp,
  badgeModifier: Modifier = Modifier,
  labelModifier: Modifier = Modifier,
) {
  val rimEnabled = LocalNotebookRimEnabled.current
  val veilColor =
    if (!hasCoverImage) Color.Transparent
    else if (isLightCover) Color.White.copy(alpha = LOCKED_COVER_OVERLAY_ALPHA)
    else Color.Black.copy(alpha = LOCKED_COVER_OVERLAY_ALPHA)

  val textColor =
    if (isLightCover) Color(0xFF141416).copy(alpha = 0.90f)
    else Color.White.copy(alpha = 0.94f)
  val textShadow =
    if (isLightCover) {
      Shadow(color = Color.White.copy(alpha = 0.30f), offset = Offset(0f, 0.5f), blurRadius = 2.5f)
    } else {
      Shadow(color = Color.Black.copy(alpha = 0.34f), offset = Offset(0f, 0.75f), blurRadius = 3.5f)
    }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(veilColor)
        .semantics { contentDescription = "Locked" },
    contentAlignment = Alignment.Center,
  ) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    // Scale proportionally to cover height while accounting for system fontScale so all 6 letters stay unclipped.
    val baseHeightFractionSp = (maxHeight.value * 0.088f).coerceIn(7.5f, 20f)
    val maxFittingSp = ((maxHeight.value * 0.78f) / 6.2f).coerceAtLeast(7.0f)
    val scaledSp =
      (minOf(baseHeightFractionSp, maxFittingSp) / fontScale).coerceIn(7.0f, 20f).let { scaled ->
        if (fontSize.value > 0f && maxHeight.value < 100f) minOf(scaled, fontSize.value.coerceAtLeast(7.0f))
        else scaled
      }
    val computedFontSize = scaledSp.sp
    val density = LocalDensity.current
    val widthPx = with(density) { maxWidth.toPx() }
    val bindingShift =
      if (rimEnabled) {
        with(density) {
          computeMiniatureBindingStartInsetPx(widthPx, true, density.density).toDp()
        }.coerceAtMost((maxWidth * 0.34f).coerceAtLeast(0.dp))
      } else {
        0.dp
      }
    val verticalPadding = (maxHeight * 0.08f).coerceIn(2.dp, 16.dp)

    Box(
      modifier =
        badgeModifier
          .fillMaxHeight()
          .padding(start = bindingShift, top = verticalPadding, bottom = verticalPadding),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = labelModifier.fillMaxHeight().widthIn(min = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        val letters = listOf("L", "O", "C", "K", "E", "D")
        val letterStyle =
          TextStyle(
            color = textColor,
            fontSize = computedFontSize,
            lineHeight = computedFontSize,
            fontWeight = FontWeight.ExtraBold,
            // Single glyph per row: avoid trailing letterSpacing which shifts characters off-center.
            letterSpacing = if (letterSpacing.value < 0f) letterSpacing else 0.sp,
            shadow = textShadow,
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
          )
        for (ch in letters) {
          Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = ch,
              style = letterStyle,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

/**
 * Unified miniature diary book silhouette used across List views (All, Notes, Journals,
 * Favourites, Affirmations). Renders:
 * NaturalCoverArtwork + IntegratedBindingCutouts + SpiralLoops + SubtleDepthAndShadows
 * inside the cover silhouette when [showRim] is enabled; pure natural cover when OFF.
 */
@Composable
fun MiniatureDiaryBookCover(
  spineColor: Color,
  coverBackground: Color,
  modifier: Modifier = Modifier,
  @Suppress("UNUSED_PARAMETER") spineWidth: Dp = 10.dp,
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

  Surface(
    shape = if (showRim) MiniatureBookShape else MiniatureRimlessBookShape,
    color = coverBackground,
    border = if (showRim) BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    shadowElevation = if (showRim) 2.dp else 0.dp,
    tonalElevation = 0.dp,
    modifier = modifier,
  ) {
    Box(
      modifier = Modifier.fillMaxSize().background(coverBackground),
      contentAlignment = Alignment.Center,
    ) {
      coverContent()
      if (showRim) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.horizontalGradient(
                  0f to Color.Black.copy(alpha = 0.08f),
                  0.10f to Color.Transparent,
                  0.96f to Color.Transparent,
                  1f to Color.White.copy(alpha = 0.14f),
                )
              )
        )
        IntegratedSpiralBinding(
          wireColor = effectiveWireColor,
          modifier = spineModifier,
        )
      }
    }
  }
}

/**
 * Unified miniature diary card frame used across Grid views (All, Notes, Journals, Favourites,
 * Affirmations) and Minalog Covers gallery. Renders:
 * NaturalCoverArtwork + IntegratedBindingCutouts + SpiralLoops + SubtleDepthAndShadows
 * inside the cover silhouette when [showRim] is enabled; pure natural cover when OFF.
 */
@Composable
fun MiniatureDiaryGridFrame(
  spineColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
  @Suppress("UNUSED_PARAMETER") spineWidth: Dp = 13.dp,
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

  Surface(
    shape = if (showRim) MiniatureGridBookShape else MiniatureRimlessGridBookShape,
    color = containerColor,
    border = if (showRim) BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    tonalElevation = 0.dp,
    shadowElevation = if (showRim) 3.dp else 0.dp,
    modifier = modifier,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      content()
      if (showRim) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.horizontalGradient(
                  0f to Color.Black.copy(alpha = 0.08f),
                  0.11f to Color.Transparent,
                  0.95f to Color.Transparent,
                  1f to Color.White.copy(alpha = 0.16f),
                )
              )
        )
        IntegratedSpiralBinding(
          wireColor = effectiveWireColor,
          modifier = spineModifier,
        )
      }
    }
  }
}
