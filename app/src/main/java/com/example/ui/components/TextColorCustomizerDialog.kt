package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.util.LocalImageStorageHelper

/**
 * Full-featured Text Colour customisation dialog supporting:
 * - Default (Auto) theme/cover contrast ink
 * - Curated named palettes (Minalog Signature, Coffee & Parchment, Cover Harmonies, Complementary Accents)
 * - Optional playful decorative "Rainbow Pop" smooth gradient style
 * - Saved custom colours & "Add Custom Colour" wheel/HEX picker with live cover preview
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextColorCustomizerDialog(
  title: String = "Adjust Text Colour",
  currentTextColorArgb: Int?,
  coverPath: String?,
  previewText: String,
  savedCustomColors: List<Int>,
  onApplyColor: (Int?) -> Unit,
  onSaveCustomColor: (Int) -> Unit,
  onRemoveCustomColor: (Int) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var draftColorArgb by remember(currentTextColorArgb) { mutableStateOf(currentTextColorArgb) }
  var showCustomWheelDialog by remember { mutableStateOf(false) }

  var coverBitmap by remember(coverPath) { mutableStateOf<ImageBitmap?>(null) }
  var isDarkCover by remember(coverPath) { mutableStateOf<Boolean?>(null) }
  LaunchedEffect(coverPath) {
    if (!coverPath.isNullOrBlank()) {
      coverBitmap =
        LocalImageStorageHelper.loadImageBitmap(
          path = coverPath,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context.applicationContext,
        )
      isDarkCover =
        CoverContrastHelper.analyzeCoverPath(
          context = context.applicationContext,
          coverPath = coverPath,
          currentTextColorArgb = CoverContrastHelper.DARK_INK_ARGB,
        )?.isDarkBackground
    } else {
      coverBitmap = null
      isDarkCover = null
    }
  }

  val fallbackDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.45f
  val previewDarkBackground = isDarkCover ?: fallbackDarkTheme
  val fallbackSolidInk = MaterialTheme.colorScheme.onSurface
  val sampleText = previewText.ifBlank { "I am becoming the person I want to be." }

  if (showCustomWheelDialog) {
    val wheelStartColor =
      draftColorArgb?.takeUnless { isRainbowPopColor(it) }
        ?: if (previewDarkBackground) CoverContrastHelper.LIGHT_INK_ARGB
        else CoverContrastHelper.DARK_INK_ARGB
    CustomColorWheelDialog(
      initialColorArgb = wheelStartColor,
      coverPath = coverPath,
      previewText = sampleText,
      onConfirm = { pickedArgb ->
        val normalized = normalizeSolidTextColorArgb(pickedArgb)
        onSaveCustomColor(normalized)
        draftColorArgb = normalized
        showCustomWheelDialog = false
      },
      onDismiss = { showCustomWheelDialog = false },
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Palette,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(title)
      }
    },
    text = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("text_color_customizer_dialog"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Live preview over actual cover / surface
        Surface(
          shape = MaterialTheme.shapes.medium,
          color =
            if (coverBitmap != null) Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().height(88.dp).testTag("text_color_preview_card"),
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
            val selectedDraft = draftColorArgb
            if (isRainbowPopColor(selectedDraft)) {
              Text(
                text =
                  TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                    text = sampleText,
                    isDarkBackground = previewDarkBackground,
                  ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            } else {
              val previewColor =
                if (selectedDraft != null) Color(selectedDraft)
                else if (coverBitmap != null) {
                  if (previewDarkBackground) Color(CoverContrastHelper.LIGHT_INK_ARGB)
                  else Color(CoverContrastHelper.DARK_INK_ARGB)
                } else fallbackSolidInk
              Text(
                text = sampleText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = previewColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        }

        // Quick Mode Row: Auto/Default & Add Custom Colour
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { draftColorArgb = null },
            border =
              if (draftColorArgb == null) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
              else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).testTag("text_color_default_auto_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.RestartAlt,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Default", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Button(
            onClick = { showCustomWheelDialog = true },
            modifier = Modifier.weight(1.25f).testTag("add_custom_color_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Custom Colour", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        // Optional Playful Style: Rainbow Pop (explicit, never active by default)
        val rainbowSelected = isRainbowPopColor(draftColorArgb)
        Surface(
          shape = MaterialTheme.shapes.medium,
          color =
            if (rainbowSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
          border =
            BorderStroke(
              width = if (rainbowSelected) 1.5.dp else 1.dp,
              color =
                if (rainbowSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .clickable { draftColorArgb = RAINBOW_POP_SENTINEL_ARGB }
              .testTag("rainbow_pop_option"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.sweepGradient(
                      TextColorPaletteCatalog.rainbowPopSwatchPreviewColors(isDarkBackground = false)
                    )
                  )
                  .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              if (rainbowSelected) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = "Rainbow Pop selected",
                  tint = Color.White,
                  modifier = Modifier.size(16.dp),
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                    text = "Rainbow Pop",
                    isDarkBackground = fallbackDarkTheme,
                  ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Playful smooth multi-colour lettering with adaptive contrast",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // Saved Custom Colours (persisted & reusable)
        if (savedCustomColors.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Saved Custom Colours",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
              modifier = Modifier.fillMaxWidth().testTag("saved_custom_colors_row"),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              savedCustomColors.forEach { argb ->
                val isSelected = draftColorArgb == argb
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                  border =
                    BorderStroke(
                      width = if (isSelected) 1.5.dp else 1.dp,
                      color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                      Modifier.clickable { draftColorArgb = argb }
                        .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("saved_custom_color_${formatHexColor(argb)}"),
                  ) {
                    Box(
                      modifier =
                        Modifier.size(18.dp)
                          .clip(CircleShape)
                          .background(Color(argb))
                          .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = formatHexColor(argb),
                      style = MaterialTheme.typography.labelSmall,
                    )
                    IconButton(
                      onClick = { onRemoveCustomColor(argb) },
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove saved colour ${formatHexColor(argb)}",
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Preselected Curated Named Palettes
        TextColorPaletteCatalog.curatedPalettes.forEach { palette ->
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column {
              Text(
                text = palette.name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("palette_title_${palette.id}"),
              )
              Text(
                text = palette.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              palette.swatches.forEach { swatch ->
                val selected = draftColorArgb == swatch.argb
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .clip(MaterialTheme.shapes.small)
                      .clickable { draftColorArgb = swatch.argb }
                      .padding(4.dp)
                      .testTag("palette_swatch_${palette.id}_${formatHexColor(swatch.argb)}"),
                ) {
                  Box(
                    modifier =
                      Modifier.size(34.dp)
                        .clip(CircleShape)
                        .background(Color(swatch.argb))
                        .border(
                          width = if (selected) 2.5.dp else 1.dp,
                          color =
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                          shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (selected) {
                      Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "${swatch.name} selected",
                        tint =
                          if (TextColorPaletteCatalog.isColorLight(swatch.argb)) Color(0xFF141614)
                          else Color.White,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                  Text(
                    text = swatch.name,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApplyColor(draftColorArgb) },
        modifier = Modifier.testTag("text_color_apply_button"),
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("text_color_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}
