package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.preferences.EditorWritingSurfaceConfig
import com.example.data.preferences.RuledPaperStyle

/**
 * Independent writing-surface settings card (used once for Notes and once for Journals).
 * Both ruled paper and editor binding decorations default to OFF.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingSurfaceSettingsCard(
  title: String,
  tagPrefix: String,
  config: EditorWritingSurfaceConfig,
  onUpdateConfig: (EditorWritingSurfaceConfig) -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = modifier.fillMaxWidth().testTag("${tagPrefix}_writing_surface_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Decorative binding rails", style = MaterialTheme.typography.bodyMedium)
          Text(
            "Top & bottom cutout holes drawn behind text",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = config.bindingEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(bindingEnabled = it)) },
          modifier = Modifier.testTag("${tagPrefix}_binding_toggle"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Ruled paper lines", style = MaterialTheme.typography.bodyMedium)
          Text(
            "Aligned writing guidelines matching your font size",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = config.ruledPaperEnabled,
          onCheckedChange = { onUpdateConfig(config.copy(ruledPaperEnabled = it)) },
          modifier = Modifier.testTag("${tagPrefix}_ruled_paper_toggle"),
        )
      }

      if (config.ruledPaperEnabled) {
        Text("Paper style", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          RuledPaperStyle.entries.forEach { style ->
            FilterChip(
              selected = config.ruledPaperStyle == style,
              onClick = { onUpdateConfig(config.copy(ruledPaperStyle = style)) },
              label = { Text(style.displayLabel) },
              modifier = Modifier.testTag("${tagPrefix}_paper_style_${style.name.lowercase()}"),
            )
          }
        }

        Text("Line colour", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          EditorWritingSurfaceConfig.LINE_COLOR_PRESETS.forEach { (label, argb) ->
            val selected = config.lineColorArgb == argb
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(Color(argb))
                  .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                  )
                  .clickable { onUpdateConfig(config.copy(lineColorArgb = argb)) }
                  .testTag("${tagPrefix}_line_color_${label.lowercase().replace(" ", "_")}"),
            )
          }
        }

        if (config.ruledPaperStyle == RuledPaperStyle.EXERCISE_BOOK) {
          Text("Margin line colour", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorWritingSurfaceConfig.MARGIN_COLOR_PRESETS.forEach { (label, argb) ->
              val selected = config.marginLineColorArgb == argb
              Box(
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                      shape = CircleShape,
                    )
                    .clickable { onUpdateConfig(config.copy(marginLineColorArgb = argb)) }
                    .testTag("${tagPrefix}_margin_color_${label.lowercase().replace(" ", "_")}"),
              )
            }
          }
        }

        Text(
          text = "Extra line spacing: ${config.lineSpacingExtraDp.toInt()} dp",
          style = MaterialTheme.typography.labelMedium,
        )
        Slider(
          value = config.lineSpacingExtraDp,
          onValueChange = { onUpdateConfig(config.copy(lineSpacingExtraDp = it)) },
          valueRange = 0f..14f,
          steps = 6,
          modifier = Modifier.testTag("${tagPrefix}_line_spacing_slider"),
        )
        Spacer(modifier = Modifier.height(2.dp))
      }
    }
  }
}
