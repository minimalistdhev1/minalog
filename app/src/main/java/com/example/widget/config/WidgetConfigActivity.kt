package com.example.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MandMsApplication
import com.example.R
import com.example.data.local.NoteEntity
import com.example.data.preferences.FontCategory
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetFontWeight
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.data.preferences.WidgetSourceMode
import com.example.data.preferences.WidgetTextAlignment
import com.example.data.repository.NoteFilter
import com.example.ui.components.CustomHsvColorPicker
import com.example.ui.theme.AppThemeBackdrop
import com.example.ui.theme.MandMsTheme
import com.example.ui.theme.composeFontFamilyFor
import com.example.widget.AffirmationWidgetUpdater
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setResult(RESULT_CANCELED)

    val appWidgetId =
      intent?.extras?.getInt(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID,
      ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      finish()
      return
    }

    val container = (application as MandMsApplication).container

    setContent {
      val themeMode by container.themeManager.themeMode.collectAsStateWithLifecycle()
      val appFontFamily by container.themeManager.appFontFamily.collectAsStateWithLifecycle()
      val wallpaperConfig by
        container.themeManager.transparentWallpaper.collectAsStateWithLifecycle()
      val notes by
        container.noteRepository
          .observeNotes(NoteFilter.ALL, "")
          .collectAsStateWithLifecycle(initialValue = emptyList())
      val selectedAffirmationId by
        container.preferencesRepository.selectedAffirmationId.collectAsStateWithLifecycle(
          initialValue = null
        )
      val savedCustomTextColors by
        container.preferencesRepository.savedCustomTextColors.collectAsStateWithLifecycle(
          initialValue = emptyList()
        )
      var initialConfig by remember { mutableStateOf<WidgetInstanceConfig?>(null) }
      val scope = rememberCoroutineScope()

      LaunchedEffect(appWidgetId) {
        initialConfig = container.preferencesRepository.getWidgetConfig(appWidgetId)
      }

      MandMsTheme(themeMode = themeMode, appFontFamily = appFontFamily) {
        AppThemeBackdrop(themeMode = themeMode, wallpaperConfig = wallpaperConfig) {
          val loadedConfig = initialConfig
          if (loadedConfig != null) {
            WidgetConfigScreen(
              initialConfig = loadedConfig,
              notes = notes,
              selectedAffirmationId = selectedAffirmationId,
              savedCustomTextColors = savedCustomTextColors,
              onSaveCustomTextColor = { argb ->
                scope.launch { container.preferencesRepository.addSavedCustomTextColor(argb) }
              },
              onRemoveCustomTextColor = { argb ->
                scope.launch { container.preferencesRepository.removeSavedCustomTextColor(argb) }
              },
              onSave = { config ->
                scope.launch {
                  container.preferencesRepository.setWidgetConfig(appWidgetId, config)
                  val manager = AppWidgetManager.getInstance(this@WidgetConfigActivity)
                  AffirmationWidgetUpdater.updateWidget(
                    context = this@WidgetConfigActivity,
                    appWidgetManager = manager,
                    appWidgetId = appWidgetId,
                  )
                  val resultIntent =
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                  setResult(RESULT_OK, resultIntent)
                  finish()
                }
              },
            )
          }
        }
      }
    }
  }
}

private fun composeFontWeightFor(weight: WidgetFontWeight): FontWeight {
  return when (weight) {
    WidgetFontWeight.REGULAR -> FontWeight.Normal
    WidgetFontWeight.MEDIUM -> FontWeight.Medium
    WidgetFontWeight.BOLD -> FontWeight.Bold
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidgetConfigScreen(
  initialConfig: WidgetInstanceConfig,
  notes: List<NoteEntity>,
  selectedAffirmationId: Long?,
  savedCustomTextColors: List<Int>,
  onSaveCustomTextColor: (Int) -> Unit,
  onRemoveCustomTextColor: (Int) -> Unit,
  onSave: (WidgetInstanceConfig) -> Unit,
) {
  var config by remember(initialConfig) { mutableStateOf(initialConfig) }
  var previewOnLightWallpaper by remember { mutableStateOf(false) }
  var selectedFontCategory by remember { mutableStateOf(FontCategory.ALL) }
  var showFullColorDialog by remember { mutableStateOf(false) }

  // Protected notes stay private and are never selectable for home-screen widgets.
  val unlockedNotes = remember(notes) { notes.filter { !it.isProtected } }

  val effectiveNoteId =
    config.specificNoteId?.takeIf { id -> unlockedNotes.any { it.id == id } }
      ?: unlockedNotes.firstOrNull()?.id
  val canSave =
    config.sourceMode == WidgetSourceMode.DAILY_AFFIRMATION || effectiveNoteId != null

  val previewNote =
    remember(config.sourceMode, effectiveNoteId, unlockedNotes, selectedAffirmationId) {
      when (config.sourceMode) {
        WidgetSourceMode.DAILY_AFFIRMATION -> {
          selectedAffirmationId?.let { id ->
            unlockedNotes.firstOrNull { it.id == id && it.isDailyAffirmation }
          } ?: unlockedNotes.firstOrNull { it.isDailyAffirmation }
        }
        WidgetSourceMode.SPECIFIC_NOTE -> {
          effectiveNoteId?.let { id -> unlockedNotes.firstOrNull { it.id == id } }
        }
      }
    }

  val previewText =
    previewNote?.let { note ->
      if (config.sourceMode == WidgetSourceMode.DAILY_AFFIRMATION) {
        note.content.ifBlank { note.title }
      } else if (note.title.isNotBlank() && note.content.isNotBlank()) {
        "${note.title}\n${note.content}"
      } else {
        note.title.ifBlank { note.content }
      }
    }?.takeIf { it.isNotBlank() } ?: stringResource(R.string.widget_default_affirmation)

  if (showFullColorDialog) {
    com.example.ui.components.TextColorCustomizerDialog(
      title = "Widget Text Colour",
      currentTextColorArgb = config.effectiveTextColorArgb,
      coverPath = null,
      previewText = previewText,
      savedCustomColors = savedCustomTextColors,
      onApplyColor = { chosen ->
        showFullColorDialog = false
        config =
          when {
            chosen == null -> config.copy(colorPreset = WidgetColorPreset.WHITE)
            com.example.ui.components.isRainbowPopColor(chosen) ->
              config.copy(colorPreset = WidgetColorPreset.RAINBOW_POP)
            else ->
              config.copy(
                colorPreset = WidgetColorPreset.CUSTOM,
                customColorArgb = chosen,
              )
          }
      },
      onSaveCustomColor = onSaveCustomTextColor,
      onRemoveCustomColor = onRemoveCustomTextColor,
      onDismiss = { showFullColorDialog = false },
    )
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 2.dp,
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .imePadding()
              .padding(horizontal = 24.dp, vertical = 14.dp),
          contentAlignment = Alignment.Center,
        ) {
          Button(
            onClick = {
              onSave(
                config.copy(
                  specificNoteId =
                    if (config.sourceMode == WidgetSourceMode.SPECIFIC_NOTE) effectiveNoteId
                    else null
                )
              )
            },
            enabled = canSave,
            modifier =
              Modifier.fillMaxWidth()
                .widthIn(max = 580.dp)
                .height(52.dp)
                .testTag("widget_config_save_button"),
          ) {
            Text(text = stringResource(R.string.widget_config_save))
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 580.dp).testTag("widget_config_list"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item {
          Column {
            Text(
              text = stringResource(R.string.widget_config_title),
              style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = stringResource(R.string.widget_config_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Live preview simulating a wallpaper backdrop & selected widget layout/appearance
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Widget Preview",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              TextButton(onClick = { previewOnLightWallpaper = !previewOnLightWallpaper }) {
                Text(if (previewOnLightWallpaper) "Dark wallpaper" else "Light wallpaper")
              }
            }

            val backdropBrush =
              if (previewOnLightWallpaper) {
                Brush.linearGradient(listOf(Color(0xFFE9E2D6), Color(0xFFD5E1DA)))
              } else {
                Brush.linearGradient(listOf(Color(0xFF1F2B24), Color(0xFF2E3846)))
              }

            val previewContainerModifier =
              when (config.layoutPreset) {
                WidgetLayoutPreset.DEFAULT -> Modifier.fillMaxWidth()
                WidgetLayoutPreset.SMALL_SQUARE -> Modifier.size(144.dp)
                WidgetLayoutPreset.MEDIUM_SQUARE -> Modifier.size(204.dp)
                WidgetLayoutPreset.LARGE_SQUARE -> Modifier.size(264.dp)
                WidgetLayoutPreset.RECTANGULAR -> Modifier.fillMaxWidth().height(126.dp)
              }

            val cardBackgroundColor: Color? =
              when (config.appearanceMode) {
                WidgetAppearanceMode.NO_BACKGROUND -> null
                WidgetAppearanceMode.LIGHT -> Color.White
                WidgetAppearanceMode.DARK -> Color(0xFF1E2024)
                WidgetAppearanceMode.AMOLED -> Color.Black
              }

            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.large)
                  .background(backdropBrush)
                  .padding(18.dp),
              contentAlignment = Alignment.Center,
            ) {
              val cardModifier =
                if (cardBackgroundColor != null) {
                  previewContainerModifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBackgroundColor)
                    .padding(16.dp)
                } else {
                  previewContainerModifier.padding(6.dp)
                }

              Box(
                modifier = cardModifier.testTag("widget_live_preview"),
                contentAlignment =
                  when (config.textAlignment) {
                    WidgetTextAlignment.LEFT -> Alignment.CenterStart
                    WidgetTextAlignment.CENTRE -> Alignment.Center
                    WidgetTextAlignment.RIGHT -> Alignment.CenterEnd
                  },
              ) {
                val previewIsDarkBg =
                  when (config.appearanceMode) {
                    WidgetAppearanceMode.NO_BACKGROUND -> !previewOnLightWallpaper
                    WidgetAppearanceMode.LIGHT -> false
                    WidgetAppearanceMode.DARK,
                    WidgetAppearanceMode.AMOLED -> true
                  }
                val isPreviewRainbow =
                  com.example.ui.components.isRainbowPopColor(config.effectiveTextColorArgb)
                val previewAlignment =
                  when (config.textAlignment) {
                    WidgetTextAlignment.LEFT -> TextAlign.Start
                    WidgetTextAlignment.CENTRE -> TextAlign.Center
                    WidgetTextAlignment.RIGHT -> TextAlign.End
                  }
                if (isPreviewRainbow) {
                  Text(
                    text =
                      com.example.ui.components.TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                        text = previewText,
                        isDarkBackground = previewIsDarkBg,
                      ),
                    fontSize = config.textSizeSp.sp,
                    lineHeight = (config.textSizeSp * 1.28f).sp,
                    fontFamily = composeFontFamilyFor(config.fontFamily),
                    fontWeight = composeFontWeightFor(config.fontWeight),
                    textAlign = previewAlignment,
                  )
                } else {
                  Text(
                    text = previewText,
                    color = Color(config.effectiveTextColorArgb),
                    fontSize = config.textSizeSp.sp,
                    lineHeight = (config.textSizeSp * 1.28f).sp,
                    fontFamily = composeFontFamilyFor(config.fontFamily),
                    fontWeight = composeFontWeightFor(config.fontWeight),
                    textAlign = previewAlignment,
                  )
                }
              }
            }
          }
        }

        // Layout Preset (5 layouts)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Widget Layout",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              WidgetLayoutPreset.entries.forEach { preset ->
                FilterChip(
                  selected = config.layoutPreset == preset,
                  onClick = { config = config.copy(layoutPreset = preset) },
                  label = { Text(preset.label) },
                  modifier = Modifier.testTag("widget_layout_${preset.name.lowercase()}"),
                )
              }
            }
            Text(
              text = config.layoutPreset.description,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Appearance Mode (No Background, Light, Dark, AMOLED)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Widget Appearance",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              WidgetAppearanceMode.entries.forEach { mode ->
                FilterChip(
                  selected = config.appearanceMode == mode,
                  onClick = {
                    val autoAdjustedColor =
                      when {
                        mode == WidgetAppearanceMode.LIGHT &&
                          config.colorPreset == WidgetColorPreset.WHITE -> WidgetColorPreset.BLACK
                        mode != WidgetAppearanceMode.LIGHT &&
                          config.colorPreset == WidgetColorPreset.BLACK -> WidgetColorPreset.WHITE
                        else -> config.colorPreset
                      }
                    config = config.copy(appearanceMode = mode, colorPreset = autoAdjustedColor)
                  },
                  label = { Text(mode.label) },
                  modifier = Modifier.testTag("widget_appearance_${mode.name.lowercase()}"),
                )
              }
            }
            Text(
              text = config.appearanceMode.description,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // 1. Text Colour (White, Black, Blue, Custom Colour Picker)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Text Colour",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              TextButton(
                onClick = { showFullColorDialog = true },
                modifier = Modifier.testTag("widget_open_palette_dialog_button"),
              ) {
                Text("Palettes & Wheel")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              WidgetColorPreset.entries.forEach { preset ->
                val selected = config.colorPreset == preset
                FilterChip(
                  selected = selected,
                  onClick = { config = config.copy(colorPreset = preset) },
                  leadingIcon = {
                    if (preset == WidgetColorPreset.RAINBOW_POP) {
                      Box(
                        modifier =
                          Modifier.size(14.dp)
                            .clip(CircleShape)
                            .background(
                              Brush.sweepGradient(
                                com.example.ui.components.TextColorPaletteCatalog.rainbowPopSwatchPreviewColors(
                                  false
                                )
                              )
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                      )
                    } else {
                      val dotColor =
                        if (preset == WidgetColorPreset.CUSTOM) Color(config.customColorArgb)
                        else Color(preset.argb)
                      Box(
                        modifier =
                          Modifier.size(14.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                      )
                    }
                  },
                  label = { Text(preset.label) },
                  modifier = Modifier.testTag("widget_color_${preset.name.lowercase()}"),
                )
              }
            }

            if (config.colorPreset == WidgetColorPreset.CUSTOM) {
              CustomHsvColorPicker(
                initialColorArgb = config.customColorArgb,
                onColorChanged = { argb -> config = config.copy(customColorArgb = argb) },
                showWheel = true,
              )
            }
          }
        }

        // 2. Text Size
        item {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Text Size",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "${config.textSizeSp.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("widget_size_readout"),
              )
            }
            Slider(
              value = config.textSizeSp,
              onValueChange = { config = config.copy(textSizeSp = it.roundToInt().toFloat()) },
              valueRange = 12f..32f,
              steps = 19,
              modifier = Modifier.testTag("widget_size_slider"),
            )
          }
        }

        // 3. Font Weight
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Font Weight",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              WidgetFontWeight.entries.forEach { weight ->
                FilterChip(
                  selected = config.fontWeight == weight,
                  onClick = { config = config.copy(fontWeight = weight) },
                  label = { Text(weight.label) },
                  modifier = Modifier.testTag("widget_weight_${weight.name.lowercase()}"),
                )
              }
            }
          }
        }

        // 4. Font Family (all 17 bundled local offline fonts with category filter + preview)
        item(key = "widget_font_header") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Font Family",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = config.fontFamily.label,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = composeFontFamilyFor(config.fontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("widget_font_selected_label"),
              )
            }
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FontCategory.entries.forEach { category ->
                FilterChip(
                  selected = selectedFontCategory == category,
                  onClick = { selectedFontCategory = category },
                  label = { Text(category.label) },
                  modifier =
                    Modifier.testTag("widget_font_category_${category.name.lowercase()}"),
                )
              }
            }
          }
        }

        val displayedWidgetFonts =
          WidgetFontFamily.entries.filter {
            selectedFontCategory == FontCategory.ALL || it.category == selectedFontCategory
          }
        items(items = displayedWidgetFonts, key = { "widget_font_${it.name}" }) { family ->
          val selected = config.fontFamily == family
          val optionFontFamily = composeFontFamilyFor(family)
          Surface(
            shape = MaterialTheme.shapes.medium,
            color =
              if (selected) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceContainerLow,
            border =
              BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color =
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outlineVariant,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .clickable { config = config.copy(fontFamily = family) }
                .testTag("widget_font_${family.name.lowercase()}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = selected,
                  onClick = { config = config.copy(fontFamily = family) },
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = family.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = optionFontFamily,
                  )
                  Text(
                    text = "${family.category.label} • \"${family.sampleText}\"",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = optionFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Aa Bb",
                fontFamily = optionFontFamily,
                fontWeight = composeFontWeightFor(config.fontWeight),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // 5. Text Alignment (Left, Centre, Right)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Text Alignment",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              WidgetTextAlignment.entries.forEach { alignment ->
                val icon =
                  when (alignment) {
                    WidgetTextAlignment.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                    WidgetTextAlignment.CENTRE -> Icons.Rounded.FormatAlignCenter
                    WidgetTextAlignment.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                  }
                FilterChip(
                  selected = config.textAlignment == alignment,
                  onClick = { config = config.copy(textAlignment = alignment) },
                  leadingIcon = {
                    Icon(
                      imageVector = icon,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = { Text(alignment.label) },
                  modifier = Modifier.testTag("widget_align_${alignment.name.lowercase()}"),
                )
              }
            }
          }
        }

        // 6. Content Selection
        item {
          Text(
            text = "Content",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        item {
          WidgetOptionCard(
            title = "Current Daily Affirmation",
            description = stringResource(R.string.widget_source_daily_affirmation_desc),
            selected = config.sourceMode == WidgetSourceMode.DAILY_AFFIRMATION,
            onClick = { config = config.copy(sourceMode = WidgetSourceMode.DAILY_AFFIRMATION) },
            testTag = "widget_option_affirmations",
          )
        }

        item {
          WidgetOptionCard(
            title = "Specific Note",
            description =
              "Pin one unlocked individual note or reflection directly on your home screen.",
            selected = config.sourceMode == WidgetSourceMode.SPECIFIC_NOTE,
            onClick = { config = config.copy(sourceMode = WidgetSourceMode.SPECIFIC_NOTE) },
            testTag = "widget_option_specific_note",
          )
        }

        if (config.sourceMode == WidgetSourceMode.SPECIFIC_NOTE) {
          if (unlockedNotes.isEmpty()) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text =
                      "No unlocked notes available. Protected notes stay hidden from home-screen widgets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  OutlinedButton(
                    onClick = {
                      config = config.copy(sourceMode = WidgetSourceMode.DAILY_AFFIRMATION)
                    },
                    modifier = Modifier.testTag("widget_switch_to_affirmation_button"),
                  ) {
                    Text("Use Daily Affirmation Instead")
                  }
                }
              }
            }
          } else {
            items(items = unlockedNotes, key = { it.id }) { note ->
              val isChosen = effectiveNoteId == note.id
              WidgetOptionCard(
                title = note.title.ifBlank { "Untitled note" },
                description = note.content.ifBlank { "Empty note" },
                selected = isChosen,
                onClick = { config = config.copy(specificNoteId = note.id) },
                testTag = "widget_note_pick_${note.id}",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WidgetOptionCard(
  title: String,
  description: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      RadioButton(selected = selected, onClick = onClick)
      Spacer(modifier = Modifier.width(8.dp))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
