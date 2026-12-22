package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun CustomHsvColorPicker(
  initialColorArgb: Int,
  onColorChanged: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val initialHsv = remember {
    FloatArray(3).also { AndroidColor.colorToHSV(initialColorArgb, it) }
  }
  var hue by remember { mutableFloatStateOf(initialHsv[0]) }
  var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
  var brightness by remember { mutableFloatStateOf(initialHsv[2]) }

  val currentColorInt = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
  val hexLabel = String.format("#%06X", 0xFFFFFF and currentColorInt)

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
        onValueChange = {
          hue = it
          onColorChanged(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
        },
        valueRange = 0f..360f,
        modifier = Modifier.testTag("custom_color_hue_slider"),
      )

      Text("Saturation", style = MaterialTheme.typography.labelSmall)
      Slider(
        value = saturation,
        onValueChange = {
          saturation = it
          onColorChanged(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
        },
        valueRange = 0f..1f,
        modifier = Modifier.testTag("custom_color_saturation_slider"),
      )

      Text("Brightness", style = MaterialTheme.typography.labelSmall)
      Slider(
        value = brightness,
        onValueChange = {
          brightness = it
          onColorChanged(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
        },
        valueRange = 0f..1f,
        modifier = Modifier.testTag("custom_color_brightness_slider"),
      )
    }
  }
}
