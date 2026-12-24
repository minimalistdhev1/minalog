package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.AppFontFamily
import com.example.data.preferences.AppFontWeight
import com.example.data.preferences.FontCategory
import com.example.data.preferences.HomeSortOrder
import com.example.data.preferences.JournalLibraryViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TransparentWallpaperConfig
import com.example.data.preferences.WidgetAppearanceMode
import com.example.data.preferences.WidgetColorPreset
import com.example.data.preferences.WidgetDefaultsConfig
import com.example.data.preferences.WidgetFontFamily
import com.example.data.preferences.WidgetInstanceConfig
import com.example.data.preferences.WidgetLayoutPreset
import com.example.security.BiometricCapability
import com.example.security.DeviceCredentialCapability
import com.example.security.ProtectedItemOverview
import com.example.security.ProtectedScope
import com.example.ui.backup.BackupAndExportSection
import com.example.ui.components.CustomHsvColorPicker
import com.example.ui.theme.composeFontFamilyFor
import com.example.widget.config.WidgetConfigActivity
import kotlin.math.roundToInt

enum class SettingsSectionTab(val label: String, val testTag: String) {
  THEMES("Themes", "settings_tab_themes"),
  FONTS("Fonts", "settings_tab_fonts"),
  GENERAL("General", "settings_tab_general"),
}

@Composable
fun OptionSelectionRow(
  label: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  previewFontFamily: FontFamily? = null,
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
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = previewFontFamily ?: MaterialTheme.typography.titleMedium.fontFamily,
            color =
              if (selected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = previewFontFamily ?: MaterialTheme.typography.bodyMedium.fontFamily,
            color =
              if (selected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (previewFontFamily != null) {
        Text(
          text = "Aa",
          fontFamily = previewFontFamily,
          fontSize = 18.sp,
          color =
            if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 8.dp),
        )
      }
    }
  }
}

fun LazyListScope.themesTabContent(
  context: Context,
  themeMode: ThemeMode,
  transparentWallpaper: TransparentWallpaperConfig,
  wallpaperPreview: ImageBitmap?,
  widgetDefaults: WidgetDefaultsConfig,
  activeWidgetIds: List<Int>,
  activeWidgetConfigs: Map<Int, WidgetInstanceConfig>,
  onThemeModeSelected: (ThemeMode) -> Unit,
  onLaunchWallpaperPicker: () -> Unit,
  onRemoveWallpaper: () -> Unit,
  onDefaultWidgetLayoutPresetSelected: (WidgetLayoutPreset) -> Unit,
  onDefaultWidgetAppearanceModeSelected: (WidgetAppearanceMode) -> Unit,
  onDefaultWidgetColorPresetSelected: (WidgetColorPreset) -> Unit,
  onDefaultWidgetCustomColorChanged: (Int) -> Unit,
  onDefaultWidgetTextSizeChanged: (Float) -> Unit,
) {
  item(key = "themes_app_section") {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stringResource(R.string.settings_theme_section),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      OptionSelectionRow(
        label = stringResource(R.string.theme_light),
        subtitle = "Clean bright surface with dark text",
        selected = themeMode == ThemeMode.LIGHT,
        onClick = { onThemeModeSelected(ThemeMode.LIGHT) },
        testTag = "theme_option_light",
      )
      OptionSelectionRow(
        label = "Paper-White",
        subtitle = "Warm natural paper tone for relaxed reading and writing",
        selected = themeMode == ThemeMode.PAPER_WHITE,
        onClick = { onThemeModeSelected(ThemeMode.PAPER_WHITE) },
        testTag = "theme_option_paper_white",
      )
      OptionSelectionRow(
        label = stringResource(R.string.theme_dark),
        subtitle = "Comfortable dark grey nighttime look",
        selected = themeMode == ThemeMode.DARK,
        onClick = { onThemeModeSelected(ThemeMode.DARK) },
        testTag = "theme_option_dark",
      )
      OptionSelectionRow(
        label = stringResource(R.string.theme_black),
        subtitle = "Pure #000000 AMOLED black with white text",
        selected = themeMode == ThemeMode.BLACK,
        onClick = { onThemeModeSelected(ThemeMode.BLACK) },
        testTag = "theme_option_black",
      )
      OptionSelectionRow(
        label = "Follow System",
        subtitle = "Matches your device's light or dark appearance automatically",
        selected = themeMode == ThemeMode.FOLLOW_SYSTEM,
        onClick = { onThemeModeSelected(ThemeMode.FOLLOW_SYSTEM) },
        testTag = "theme_option_follow_system",
      )
      OptionSelectionRow(
        label = stringResource(R.string.theme_transparent),
        subtitle = "No-background theme with your own offline wallpaper and frosted cards",
        selected = themeMode == ThemeMode.TRANSPARENT,
        onClick = { onThemeModeSelected(ThemeMode.TRANSPARENT) },
        testTag = "theme_option_transparent",
      )

      if (themeMode == ThemeMode.TRANSPARENT) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("transparent_wallpaper_panel"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "App Background Wallpaper",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            if (wallpaperPreview != null && !transparentWallpaper.filePath.isNullOrBlank()) {
              Image(
                bitmap = wallpaperPreview,
                contentDescription = "Selected transparent theme wallpaper",
                contentScale = ContentScale.Crop,
                modifier =
                  Modifier.fillMaxWidth()
                    .height(120.dp)
                    .clip(MaterialTheme.shapes.small)
                    .border(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant,
                      MaterialTheme.shapes.small,
                    )
                    .testTag("settings_wallpaper_preview"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = onLaunchWallpaperPicker,
                  modifier = Modifier.weight(1f).testTag("replace_wallpaper_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(stringResource(R.string.replace_wallpaper))
                }
                TextButton(
                  onClick = onRemoveWallpaper,
                  modifier = Modifier.testTag("remove_wallpaper_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(stringResource(R.string.remove_wallpaper))
                }
              }
            } else {
              Text(
                text = stringResource(R.string.settings_transparent_wallpaper_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = onLaunchWallpaperPicker,
                modifier = Modifier.fillMaxWidth().testTag("add_wallpaper_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.AddPhotoAlternate,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.add_your_own_wallpaper))
              }
            }
          }
        }
      }
    }
  }

  item(key = "themes_widget_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_widget_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Widgets,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Widget Appearance & Colours",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Text(
          text =
            "Customise widget backgrounds, layout presets, and text colours. To pick widget fonts, open General in Settings.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (activeWidgetIds.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Active Home-Screen Widgets",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              activeWidgetIds.forEachIndexed { idx, widgetId ->
                val widgetCfg = activeWidgetConfigs[widgetId]
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  OutlinedButton(
                    onClick = {
                      val intent =
                        Intent(context, WidgetConfigActivity::class.java).apply {
                          putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        }
                      context.startActivity(intent)
                    },
                    modifier = Modifier.testTag("configure_widget_button_$widgetId"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Tune,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Customize Widget ${idx + 1}")
                  }
                  if (widgetCfg != null) {
                    Text(
                      text = "${widgetCfg.appearanceMode.label} • ${widgetCfg.layoutPreset.label}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Default Widget Layout Preset",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            WidgetLayoutPreset.entries.forEach { preset ->
              FilterChip(
                selected = widgetDefaults.layoutPreset == preset,
                onClick = { onDefaultWidgetLayoutPresetSelected(preset) },
                label = { Text(preset.label) },
                modifier = Modifier.testTag("default_widget_layout_${preset.name.lowercase()}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Default Widget Appearance",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            WidgetAppearanceMode.entries.forEach { mode ->
              FilterChip(
                selected = widgetDefaults.appearanceMode == mode,
                onClick = { onDefaultWidgetAppearanceModeSelected(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("default_widget_appearance_${mode.name.lowercase()}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Default Text Colour",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            WidgetColorPreset.entries.forEach { preset ->
              FilterChip(
                selected = widgetDefaults.colorPreset == preset,
                onClick = { onDefaultWidgetColorPresetSelected(preset) },
                leadingIcon = {
                  if (preset == WidgetColorPreset.RAINBOW_POP) {
                    Box(
                      modifier =
                        Modifier.size(14.dp)
                          .clip(CircleShape)
                          .background(
                            androidx.compose.ui.graphics.Brush.sweepGradient(
                              com.example.ui.components.TextColorPaletteCatalog.rainbowPopSwatchPreviewColors(
                                false
                              )
                            )
                          )
                          .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                  } else {
                    val dotColor =
                      if (preset == WidgetColorPreset.CUSTOM) {
                        Color(widgetDefaults.customColorArgb)
                      } else {
                        Color(preset.argb)
                      }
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
                modifier = Modifier.testTag("default_widget_color_${preset.name.lowercase()}"),
              )
            }
          }
          if (widgetDefaults.colorPreset == WidgetColorPreset.CUSTOM) {
            CustomHsvColorPicker(
              initialColorArgb = widgetDefaults.customColorArgb,
              onColorChanged = onDefaultWidgetCustomColorChanged,
              showWheel = true,
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Default Text Size",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${widgetDefaults.textSizeSp.roundToInt()} sp",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("default_widget_size_readout"),
            )
          }
          Slider(
            value = widgetDefaults.textSizeSp,
            onValueChange = { onDefaultWidgetTextSizeChanged(it.roundToInt().toFloat()) },
            valueRange = 12f..32f,
            steps = 19,
            modifier = Modifier.testTag("default_widget_size_slider"),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.fontsTabContent(
  context: Context,
  appFontFamily: AppFontFamily,
  appFontWeight: AppFontWeight = AppFontWeight.REGULAR,
  selectedAppFontCategory: FontCategory,
  onSelectAppFontCategory: (FontCategory) -> Unit,
  onAppFontFamilySelected: (AppFontFamily) -> Unit,
  onAppFontWeightSelected: (AppFontWeight) -> Unit = {},
  widgetDefaults: WidgetDefaultsConfig,
  selectedWidgetFontCategory: FontCategory,
  onSelectWidgetFontCategory: (FontCategory) -> Unit,
  onDefaultWidgetFontFamilySelected: (WidgetFontFamily) -> Unit,
  activeWidgetIds: List<Int>,
  activeWidgetConfigs: Map<Int, WidgetInstanceConfig>,
  expandedWidgetFontPickerId: Int?,
  onToggleExpandWidgetFontPicker: (Int) -> Unit,
  onActiveWidgetFontSelected: (Int, WidgetFontFamily) -> Unit,
) {
  // Section A: App Fonts
  item(key = "app_fonts_header") {
    val activePreviewFamily = composeFontFamilyFor(appFontFamily)
    val activePreviewWeight = appFontWeight.toComposeFontWeight()
    Column(
      modifier = Modifier.fillMaxWidth().testTag("settings_app_fonts_section"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "App Fonts",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = "Applies to Notes, Journals, and Affirmations — independent from home-screen widgets.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("font_live_preview_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "APP FONT PREVIEW",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = "${appFontFamily.category.label} • ${appFontWeight.label}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
          Text(
            text = appFontFamily.label,
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontFamily = activePreviewFamily,
                fontWeight = activePreviewWeight,
              ),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.testTag("font_live_preview_title"),
          )
          Text(
            text = "${appFontFamily.sampleText} — Aa Bb Cc 123!",
            style =
              MaterialTheme.typography.bodyLarge.copy(
                fontFamily = activePreviewFamily,
                fontWeight = activePreviewWeight,
              ),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }
    }
  }

  item(key = "app_font_weight_card") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("font_weight_card"),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Font Weight",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = appFontWeight.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("font_weight_readout"),
          )
        }
        Slider(
          value = appFontWeight.sliderIndex,
          onValueChange = { onAppFontWeightSelected(AppFontWeight.fromSliderIndex(it)) },
          valueRange = 0f..(AppFontWeight.entries.lastIndex.toFloat()),
          steps = AppFontWeight.entries.size - 2,
          modifier = Modifier.testTag("font_weight_slider"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          AppFontWeight.entries.forEach { weight ->
            Text(
              text = weight.label,
              style = MaterialTheme.typography.labelSmall,
              color =
                if (weight == appFontWeight) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Text(
          text =
            "Applied natively without outlines or shadows. Bundled offline fonts ship as single-weight static files, so subtle weight variation depends on platform font support.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
    }
  }

  item(key = "app_font_category_chips") {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FontCategory.entries.forEach { category ->
        FilterChip(
          selected = selectedAppFontCategory == category,
          onClick = { onSelectAppFontCategory(category) },
          label = { Text(category.label) },
          modifier = Modifier.testTag("font_category_chip_${category.name.lowercase()}"),
        )
      }
    }
  }

  val displayedAppFonts =
    AppFontFamily.entries.filter {
      selectedAppFontCategory == FontCategory.ALL || it.category == selectedAppFontCategory
    }
  items(items = displayedAppFonts, key = { "font_row_${it.name}" }) { family ->
    OptionSelectionRow(
      label = family.label,
      subtitle = "${family.category.label} • \"${family.sampleText}\"",
      selected = appFontFamily == family,
      onClick = { onAppFontFamilySelected(family) },
      previewFontFamily = composeFontFamilyFor(family),
      testTag = "app_font_option_${family.name.lowercase()}",
    )
  }

  item(key = "fonts_divider") { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }

  // Section B: Widget Fonts (Active Home-Screen Widgets + Default Widget Font)
  item(key = "widget_fonts_section_header") {
    Column(
      modifier = Modifier.fillMaxWidth().testTag("settings_widget_fonts_section"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.FontDownload,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Widget Fonts",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Text(
        text =
          "Independent typography for your offline Minalog home-screen widgets. Update active widgets directly without removing or recreating them.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (activeWidgetIds.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Active Home-Screen Widgets (${activeWidgetIds.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          activeWidgetIds.forEachIndexed { idx, widgetId ->
            val widgetCfg = activeWidgetConfigs[widgetId] ?: WidgetInstanceConfig()
            val isExpanded = expandedWidgetFontPickerId == widgetId
            val currentFont = widgetCfg.fontFamily
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("active_widget_card_$widgetId"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Widget ${idx + 1}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "${widgetCfg.layoutPreset.label} • ${widgetCfg.appearanceMode.label}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  TextButton(
                    onClick = {
                      val intent =
                        Intent(context, WidgetConfigActivity::class.java).apply {
                          putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        }
                      context.startActivity(intent)
                    },
                    modifier = Modifier.testTag("configure_widget_button_$widgetId"),
                  ) {
                    Text("Full Customizer")
                  }
                }

                // Live widget typography preview
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  modifier =
                    Modifier.fillMaxWidth().testTag("active_widget_font_preview_$widgetId"),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Current: ${currentFont.label} (${currentFont.category.label})",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.testTag("active_widget_font_label_$widgetId"),
                    )
                    Text(
                      text = "\"${currentFont.sampleText}\"",
                      style =
                        MaterialTheme.typography.bodyLarge.copy(
                          fontFamily = composeFontFamilyFor(currentFont)
                        ),
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                OutlinedButton(
                  onClick = { onToggleExpandWidgetFontPicker(widgetId) },
                  modifier =
                    Modifier.fillMaxWidth().testTag("active_widget_font_selector_$widgetId"),
                ) {
                  Text(
                    text =
                      if (isExpanded) "Hide Widget Font Options"
                      else "Change Widget ${idx + 1} Font (${currentFont.label})",
                    modifier = Modifier.weight(1f),
                  )
                  Icon(
                    imageVector =
                      if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                  )
                }

                if (isExpanded) {
                  FlowRow(
                    modifier =
                      Modifier.fillMaxWidth().testTag("active_widget_font_picker_$widgetId"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    WidgetFontFamily.entries.forEach { family ->
                      val isSelected = currentFont == family
                      FilterChip(
                        selected = isSelected,
                        onClick = { onActiveWidgetFontSelected(widgetId, family) },
                        leadingIcon =
                          if (isSelected) {
                            {
                              Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                              )
                            }
                          } else {
                            null
                          },
                        label = {
                          Text(
                            text = family.label,
                            fontFamily = composeFontFamilyFor(family),
                          )
                        },
                        modifier =
                          Modifier.testTag(
                            "active_widget_font_option_${widgetId}_${family.name.lowercase()}"
                          ),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Default Widget Font Family Header + Live Preview + Category Filter
  item(key = "default_widget_font_header") {
    val activeWidgetFontPreview = composeFontFamilyFor(widgetDefaults.fontFamily)
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Default Widget Font Family",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Used for newly added widgets and any widget still using default typography.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("default_widget_font_preview_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "WIDGET FONT PREVIEW",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = widgetDefaults.fontFamily.category.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
            Text(
              text = widgetDefaults.fontFamily.label,
              style =
                MaterialTheme.typography.titleMedium.copy(fontFamily = activeWidgetFontPreview),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.testTag("default_widget_font_preview_title"),
            )
            Text(
              text = "${widgetDefaults.fontFamily.sampleText} — Aa Bb Cc 123!",
              style =
                MaterialTheme.typography.bodyMedium.copy(fontFamily = activeWidgetFontPreview),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FontCategory.entries.forEach { category ->
            FilterChip(
              selected = selectedWidgetFontCategory == category,
              onClick = { onSelectWidgetFontCategory(category) },
              label = { Text(category.label) },
              modifier =
                Modifier.testTag("default_widget_font_category_${category.name.lowercase()}"),
            )
          }
        }
      }
    }
  }

  val displayedWidgetFonts =
    WidgetFontFamily.entries.filter {
      selectedWidgetFontCategory == FontCategory.ALL || it.category == selectedWidgetFontCategory
    }
  items(items = displayedWidgetFonts, key = { "default_widget_font_${it.name}" }) { family ->
    OptionSelectionRow(
      label = family.label,
      subtitle = "${family.category.label} • \"${family.sampleText}\"",
      selected = widgetDefaults.fontFamily == family,
      onClick = { onDefaultWidgetFontFamilySelected(family) },
      previewFontFamily = composeFontFamilyFor(family),
      testTag = "default_widget_font_${family.name.lowercase()}",
    )
  }
}

fun LazyListScope.securityPrivacyCategoryContent(
  biometricCapability: BiometricCapability,
  deviceCredentialCapability: DeviceCredentialCapability,
  protectedOverviews: List<ProtectedItemOverview>,
  onUnlockProtectedOverview: (ProtectedItemOverview) -> Unit,
  onRecoverProtectedOverview: (ProtectedItemOverview) -> Unit,
) {
  item(key = "security_privacy_section") {
    val notesCount = protectedOverviews.count { it.scope == ProtectedScope.NOTE }
    val journalsCount = protectedOverviews.count { it.scope == ProtectedScope.JOURNAL }
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_security_privacy_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Security & Privacy",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Text(
          text =
            "All protected items are encrypted offline on your device using Argon2id and AES-256-GCM. Titles and contents stay hidden while locked. Only Fingerprint unlock is supported (no face unlock or camera access).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_fingerprint"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Fingerprint: ${biometricCapability.statusMessage}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_device_lock"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PhonelinkLock,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Device Screen Lock: ${deviceCredentialCapability.statusMessage}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_recovery_code"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  "Offline Recovery Code: Stored only as a hashed key wrapper and automatically rotated (old code invalidated) after each recovery reset.",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }

        Text(
          text =
            if (protectedOverviews.isEmpty()) {
              "No locked Notes or Journals yet. Use the lock button inside a Note or Journal to protect it."
            } else {
              "Protected items: $notesCount Note(s) • $journalsCount Journal(s)"
            },
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )

        protectedOverviews.forEach { overview ->
          val scopePrefix = overview.scope.name.lowercase()
          val label =
            if (overview.scope == ProtectedScope.JOURNAL) "Protected Journal #${overview.targetId}"
            else "Protected Note #${overview.targetId}"
          val recoveryMethods =
            buildList {
                if (overview.recoveryCodeEnabled) add("Recovery Code")
                if (overview.biometricEnabled) add("Fingerprint")
                if (overview.deviceCredentialEnabled) add("Device Lock")
              }
              .ifEmpty { listOf("No recovery configured") }
              .joinToString(", ")

          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier =
              Modifier.fillMaxWidth()
                .testTag("security_overview_item_${scopePrefix}_${overview.targetId}"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector =
                      if (overview.isUnlockedInSession) Icons.Rounded.LockOpen
                      else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      text = label,
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                      text =
                        "${overview.authMethod.label} • ${if (overview.isUnlockedInSession) "Unlocked" else "Locked"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
              Text(
                text = "Recovery: $recoveryMethods",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (!overview.isUnlockedInSession) {
                  OutlinedButton(
                    onClick = { onUnlockProtectedOverview(overview) },
                    modifier =
                      Modifier.weight(1f)
                        .testTag("security_overview_unlock_${scopePrefix}_${overview.targetId}"),
                  ) {
                    Text("Unlock")
                  }
                }
                TextButton(
                  onClick = { onRecoverProtectedOverview(overview) },
                  modifier =
                    Modifier.weight(1f)
                      .testTag("security_overview_recover_${scopePrefix}_${overview.targetId}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.LockReset,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Recover Lock")
                }
              }
            }
          }
        }
      }
    }
  }
}

fun LazyListScope.generalPreferencesSection(
  homeSortOrder: HomeSortOrder,
  journalLibraryViewMode: JournalLibraryViewMode,
  onHomeSortOrderSelected: (HomeSortOrder) -> Unit,
  onJournalLibraryViewModeSelected: (JournalLibraryViewMode) -> Unit,
) {
  item(key = "general_preferences_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_general_preferences_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.ViewAgenda,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "General Preferences",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Home Screen Default Sort Order",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = homeSortOrder == HomeSortOrder.NEWEST_FIRST,
              onClick = { onHomeSortOrderSelected(HomeSortOrder.NEWEST_FIRST) },
              label = { Text(HomeSortOrder.NEWEST_FIRST.label) },
              modifier = Modifier.testTag("general_sort_newest"),
            )
            FilterChip(
              selected = homeSortOrder == HomeSortOrder.ALPHABETICAL,
              onClick = { onHomeSortOrderSelected(HomeSortOrder.ALPHABETICAL) },
              label = { Text("Alphabetical (A–Z)") },
              modifier = Modifier.testTag("general_sort_alphabetical"),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Journal Library Default Layout",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = journalLibraryViewMode == JournalLibraryViewMode.LIST,
              onClick = { onJournalLibraryViewModeSelected(JournalLibraryViewMode.LIST) },
              label = { Text("List View") },
              modifier = Modifier.testTag("general_layout_list"),
            )
            FilterChip(
              selected = journalLibraryViewMode == JournalLibraryViewMode.GRID,
              onClick = { onJournalLibraryViewModeSelected(JournalLibraryViewMode.GRID) },
              label = { Text("Grid View") },
              modifier = Modifier.testTag("general_layout_grid"),
            )
          }
        }
      }
    }
  }
}

fun LazyListScope.generalTabContent(
  homeSortOrder: HomeSortOrder,
  journalLibraryViewMode: JournalLibraryViewMode,
  onHomeSortOrderSelected: (HomeSortOrder) -> Unit,
  onJournalLibraryViewModeSelected: (JournalLibraryViewMode) -> Unit,
  biometricCapability: BiometricCapability,
  deviceCredentialCapability: DeviceCredentialCapability,
  protectedOverviews: List<ProtectedItemOverview>,
  onUnlockProtectedOverview: (ProtectedItemOverview) -> Unit,
  onRecoverProtectedOverview: (ProtectedItemOverview) -> Unit,
  onOpenCreateBackupDialog: () -> Unit,
  onRestoreBackupClick: () -> Unit,
  onOpenExportDialog: () -> Unit,
  appVersionLabel: String,
) {
  // 1. General Preferences
  item(key = "general_preferences_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_general_preferences_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.ViewAgenda,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "General Preferences",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Home Screen Default Sort Order",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = homeSortOrder == HomeSortOrder.NEWEST_FIRST,
              onClick = { onHomeSortOrderSelected(HomeSortOrder.NEWEST_FIRST) },
              label = { Text(HomeSortOrder.NEWEST_FIRST.label) },
              modifier = Modifier.testTag("general_sort_newest"),
            )
            FilterChip(
              selected = homeSortOrder == HomeSortOrder.ALPHABETICAL,
              onClick = { onHomeSortOrderSelected(HomeSortOrder.ALPHABETICAL) },
              label = { Text("Alphabetical (A–Z)") },
              modifier = Modifier.testTag("general_sort_alphabetical"),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Journal Library Default Layout",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = journalLibraryViewMode == JournalLibraryViewMode.LIST,
              onClick = { onJournalLibraryViewModeSelected(JournalLibraryViewMode.LIST) },
              label = { Text("List View") },
              modifier = Modifier.testTag("general_layout_list"),
            )
            FilterChip(
              selected = journalLibraryViewMode == JournalLibraryViewMode.GRID,
              onClick = { onJournalLibraryViewModeSelected(JournalLibraryViewMode.GRID) },
              label = { Text("Grid View") },
              modifier = Modifier.testTag("general_layout_grid"),
            )
          }
        }
      }
    }
  }

  // 2. Security & Privacy (Honest hardware & non-secret overview)
  item(key = "security_privacy_section") {
    val notesCount = protectedOverviews.count { it.scope == ProtectedScope.NOTE }
    val journalsCount = protectedOverviews.count { it.scope == ProtectedScope.JOURNAL }
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_security_privacy_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Security & Privacy",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Text(
          text =
            "All protected items are encrypted offline on your device using Argon2id and AES-256-GCM. Titles and contents stay hidden while locked.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_fingerprint"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Fingerprint: ${biometricCapability.statusMessage}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_device_lock"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PhonelinkLock,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Device Screen Lock: ${deviceCredentialCapability.statusMessage}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("security_status_recovery_code"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Offline Recovery Code: Stored only as a hashed key wrapper per protected item.",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }

        Text(
          text =
            if (protectedOverviews.isEmpty()) {
              "No locked Notes or Journals yet. Use the lock button inside a Note or Journal to protect it."
            } else {
              "Protected items: $notesCount Note(s) • $journalsCount Journal(s)"
            },
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )

        protectedOverviews.forEach { overview ->
          val scopePrefix = overview.scope.name.lowercase()
          val label =
            if (overview.scope == ProtectedScope.JOURNAL) "Protected Journal #${overview.targetId}"
            else "Protected Note #${overview.targetId}"
          val recoveryMethods =
            buildList {
                if (overview.recoveryCodeEnabled) add("Recovery Code")
                if (overview.biometricEnabled) add("Fingerprint")
                if (overview.deviceCredentialEnabled) add("Device Lock")
              }
              .ifEmpty { listOf("No recovery configured") }
              .joinToString(", ")

          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier =
              Modifier.fillMaxWidth()
                .testTag("security_overview_item_${scopePrefix}_${overview.targetId}"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector =
                      if (overview.isUnlockedInSession) Icons.Rounded.LockOpen
                      else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      text = label,
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                      text =
                        "${overview.authMethod.label} • ${if (overview.isUnlockedInSession) "Unlocked" else "Locked"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
              Text(
                text = "Recovery: $recoveryMethods",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (!overview.isUnlockedInSession) {
                  OutlinedButton(
                    onClick = { onUnlockProtectedOverview(overview) },
                    modifier =
                      Modifier.weight(1f)
                        .testTag("security_overview_unlock_${scopePrefix}_${overview.targetId}"),
                  ) {
                    Text("Unlock")
                  }
                }
                TextButton(
                  onClick = { onRecoverProtectedOverview(overview) },
                  modifier =
                    Modifier.weight(1f)
                      .testTag("security_overview_recover_${scopePrefix}_${overview.targetId}"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.LockReset,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Recover Lock")
                }
              }
            }
          }
        }
      }
    }
  }

  // 3. Offline Backup & Export
  item(key = "backup_export_section") {
    BackupAndExportSection(
      onCreateBackupClick = onOpenCreateBackupDialog,
      onRestoreBackupClick = onRestoreBackupClick,
      onExportToDeviceClick = onOpenExportDialog,
    )
  }

  // 4. About Minalog
  item(key = "about_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.primaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_about_card"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.settings_about_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Text(
          text = stringResource(R.string.settings_privacy_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Info,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.settings_version_label),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Text(
            text = appVersionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("settings_app_version"),
          )
        }
      }
    }
  }
}
