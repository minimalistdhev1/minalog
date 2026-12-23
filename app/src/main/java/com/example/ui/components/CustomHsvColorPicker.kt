package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.util.LocalImageStorageHelper
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Interactive circular Hue & Saturation wheel dial paired with a Brightness slider and HEX input.
 */
@Composable
fun InteractiveColorWheelDial(
  hue: Float,
  saturation: Float,
  brightness: Float,
  onHueSaturationChanged: (hue: Float, saturation: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hueWheelColors = remember {
    listOf(
      Color(0xFFFF0000), // 0° Red
      Color(0xFFFFFF00), // 60° Yellow
      Color(0xFF00FF00), // 120° Green
      Color(0xFF00FFFF), // 180° Cyan
      Color(0xFF0000FF), // 240° Blue
      Color(0xFFFF00FF), // 300° Magenta
      Color(0xFFFF0000), // 360° Red
    )
  }

  fun updateFromPoint(offset: Offset, size: IntSize) {
    if (size.width <= 0 || size.height <= 0) return
    val cx = size.width / 2f
    val cy = size.height / 2f
    val radius = (minOf(size.width, size.height) / 2f).coerceAtLeast(1f)
    val dx = offset.x - cx
    val dy = offset.y - cy
    val dist = hypot(dx, dy).coerceAtMost(radius)
    val sat = (dist / radius).coerceIn(0f, 1f)
    var angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)).toFloat()
    if (angleDeg < 0f) angleDeg += 360f
    onHueSaturationChanged(angleDeg.coerceIn(0f, 360f), sat)
  }

  Canvas(
    modifier =
      modifier
        .size(196.dp)
        .pointerInput(Unit) {
          detectTapGestures { offset -> updateFromPoint(offset, size) }
        }
        .pointerInput(Unit) {
          detectDragGestures { change, _ ->
            change.consume()
            updateFromPoint(change.position, size)
          }
        }
        .testTag("custom_color_wheel")
  ) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = (size.minDimension / 2f) - 4.dp.toPx()
    if (radius <= 0f) return@Canvas

    drawCircle(
      brush = Brush.sweepGradient(colors = hueWheelColors, center = center),
      radius = radius,
      center = center,
    )
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
          center = center,
          radius = radius,
        ),
      radius = radius,
      center = center,
    )
    if (brightness < 0.99f) {
      drawCircle(
        color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.85f)),
        radius = radius,
        center = center,
      )
    }

    drawCircle(
      color = Color.Gray.copy(alpha = 0.45f),
      radius = radius,
      center = center,
      style = Stroke(width = 1.5.dp.toPx()),
    )

    val rad = Math.toRadians(hue.toDouble())
    val thumbDist = saturation.coerceIn(0f, 1f) * radius
    val thumbCenter =
      Offset(
        x = center.x + (cos(rad) * thumbDist).toFloat(),
        y = center.y + (sin(rad) * thumbDist).toFloat(),
      )
    val selectedColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    drawCircle(
      color = selectedColor,
      radius = 10.dp.toPx(),
      center = thumbCenter,
    )
    drawCircle(
      color = Color.White,
      radius = 10.dp.toPx(),
      center = thumbCenter,
      style = Stroke(width = 2.5.dp.toPx()),
    )
    drawCircle(
      color = Color.Black.copy(alpha = 0.45f),
      radius = 11.5.dp.toPx(),
      center = thumbCenter,
      style = Stroke(width = 1.dp.toPx()),
    )
  }
}

@Composable
fun CustomHsvColorPicker(
  initialColorArgb: Int,
  onColorChanged: (Int) -> Unit,
  modifier: Modifier = Modifier,
  showWheel: Boolean = false,
) {
  val safeInitial = remember(initialColorArgb) { normalizeSolidTextColorArgb(initialColorArgb) }
  val initialHsv = remember(safeInitial) { TextColorPaletteCatalog.toHsv(safeInitial) }
  var hue by remember(safeInitial) { mutableFloatStateOf(initialHsv[0]) }
  var saturation by remember(safeInitial) { mutableFloatStateOf(initialHsv[1]) }
  var brightness by remember(safeInitial) { mutableFloatStateOf(initialHsv[2]) }
  val currentColorInt =
    normalizeSolidTextColorArgb(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
  val hexLabel = formatHexColor(currentColorInt)
  var hexInput by remember(safeInitial) { mutableStateOf(hexLabel) }
  var hexError by remember { mutableStateOf(false) }

  fun emitHsv(newH: Float, newS: Float, newV: Float) {
    hue = newH.coerceIn(0f, 360f)
    saturation = newS.coerceIn(0f, 1f)
    brightness = newV.coerceIn(0f, 1f)
    val updated =
      normalizeSolidTextColorArgb(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    hexInput = formatHexColor(updated)
    hexError = false
    onColorChanged(updated)
  }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth().testTag("widget_custom_color_picker"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Custom Colour", style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier =
              Modifier.size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(currentColorInt))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(hexLabel, style = MaterialTheme.typography.labelMedium)
        }
      }

      if (showWheel) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          InteractiveColorWheelDial(
            hue = hue,
            saturation = saturation,
            brightness = brightness,
            onHueSaturationChanged = { h, s -> emitHsv(h, s, brightness) },
          )
        }
      }

      Text("Hue", style = MaterialTheme.typography.labelSmall)
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
              Brush.horizontalGradient(
                listOf(
                  Color.Red,
                  Color.Yellow,
                  Color.Green,
                  Color.Cyan,
                  Color.Blue,
                  Color.Magenta,
                  Color.Red,
                )
              )
            )
      )
      Slider(
        value = hue,
        onValueChange = { emitHsv(it, saturation, brightness) },
        valueRange = 0f..360f,
        modifier = Modifier.testTag("custom_color_hue_slider"),
      )

      Text("Saturation", style = MaterialTheme.typography.labelSmall)
      Slider(
        value = saturation,
        onValueChange = { emitHsv(hue, it, brightness) },
        valueRange = 0f..1f,
        modifier = Modifier.testTag("custom_color_saturation_slider"),
      )

      Text("Brightness", style = MaterialTheme.typography.labelSmall)
      Slider(
        value = brightness,
        onValueChange = { emitHsv(hue, saturation, it) },
        valueRange = 0f..1f,
        modifier = Modifier.testTag("custom_color_brightness_slider"),
      )

      OutlinedTextField(
        value = hexInput,
        onValueChange = { raw ->
          hexInput = raw.take(9)
          val parsed = parseHexColorArgb(raw)
          if (parsed != null) {
            val hsv = TextColorPaletteCatalog.toHsv(parsed)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
            hexError = false
            onColorChanged(parsed)
          } else {
            hexError = raw.trim().isNotEmpty()
          }
        },
        label = { Text("HEX Colour") },
        placeholder = { Text("#2B4034") },
        singleLine = true,
        isError = hexError,
        supportingText =
          if (hexError) {
            { Text("Enter a valid 6-digit hex code such as #2B4034") }
          } else null,
        modifier = Modifier.fillMaxWidth().testTag("custom_color_hex_input"),
      )
    }
  }
}

/**
 * Full-featured custom colour wheel & HEX modal with live preview against the active cover,
 * Confirm and Cancel actions.
 */
@Composable
fun CustomColorWheelDialog(
  initialColorArgb: Int,
  coverPath: String?,
  previewText: String,
  onConfirm: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val safeInitial = remember(initialColorArgb) {
    if (isRainbowPopColor(initialColorArgb)) CoverContrastHelper.DARK_INK_ARGB
    else normalizeSolidTextColorArgb(initialColorArgb)
  }
  val initialHsv = remember(safeInitial) { TextColorPaletteCatalog.toHsv(safeInitial) }
  var hue by remember(safeInitial) { mutableFloatStateOf(initialHsv[0]) }
  var saturation by remember(safeInitial) { mutableFloatStateOf(initialHsv[1]) }
  var brightness by remember(safeInitial) { mutableFloatStateOf(initialHsv[2]) }
  var selectedColorInt by remember(safeInitial) { mutableStateOf(safeInitial) }
  var hexInput by remember(safeInitial) { mutableStateOf(formatHexColor(safeInitial)) }
  var hexError by remember { mutableStateOf(false) }

  var coverBitmap by remember(coverPath) { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(coverPath) {
    coverBitmap =
      if (!coverPath.isNullOrBlank()) {
        LocalImageStorageHelper.loadImageBitmap(
          path = coverPath,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context.applicationContext,
        )
      } else {
        null
      }
  }

  fun updateHsv(newH: Float, newS: Float, newV: Float) {
    hue = newH.coerceIn(0f, 360f)
    saturation = newS.coerceIn(0f, 1f)
    brightness = newV.coerceIn(0f, 1f)
    val argb =
      normalizeSolidTextColorArgb(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    selectedColorInt = argb
    hexInput = formatHexColor(argb)
    hexError = false
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Custom Colour") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Live preview against current cover or theme surface
        Surface(
          shape = MaterialTheme.shapes.medium,
          color =
            if (coverBitmap != null) Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().height(84.dp).testTag("custom_color_live_preview"),
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            coverBitmap?.let { bmp ->
              Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
              )
            }
            Text(
              text = previewText.ifBlank { "I am becoming the person I want to be." },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = Color(selectedColorInt),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }

        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          InteractiveColorWheelDial(
            hue = hue,
            saturation = saturation,
            brightness = brightness,
            onHueSaturationChanged = { h, s -> updateHsv(h, s, brightness) },
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Brightness", style = MaterialTheme.typography.labelSmall)
            Text(formatHexColor(selectedColorInt), style = MaterialTheme.typography.labelMedium)
          }
          Slider(
            value = brightness,
            onValueChange = { updateHsv(hue, saturation, it) },
            valueRange = 0f..1f,
            modifier = Modifier.testTag("custom_color_wheel_brightness_slider"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(selectedColorInt))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
          )
          OutlinedTextField(
            value = hexInput,
            onValueChange = { raw ->
              hexInput = raw.take(9)
              val parsed = parseHexColorArgb(raw)
              if (parsed != null) {
                val hsv = TextColorPaletteCatalog.toHsv(parsed)
                hue = hsv[0]
                saturation = hsv[1]
                brightness = hsv[2]
                selectedColorInt = parsed
                hexError = false
              } else {
                hexError = raw.trim().isNotEmpty()
              }
            },
            label = { Text("HEX Code") },
            placeholder = { Text("#RRGGBB") },
            singleLine = true,
            isError = hexError,
            modifier = Modifier.weight(1f).testTag("custom_color_hex_input"),
          )
        }
        if (hexError) {
          Text(
            text = "Enter a valid 6-digit HEX value (e.g. #2B4034).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedColorInt) },
        modifier = Modifier.testTag("custom_color_confirm_button"),
      ) {
        Text("Confirm")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("custom_color_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}
