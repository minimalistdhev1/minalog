package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.AppAccentPreset
import com.example.ui.components.CustomHsvColorPicker
import com.example.ui.components.MiniatureDiaryGridFrame
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.util.LocalImageStorageHelper

enum class SettingsCategory(
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val testTag: String,
) {
  GENERAL(
    title = "General",
    subtitle = "Layout defaults, fonts & personal dictionary",
    icon = Icons.Rounded.Tune,
    testTag = "settings_category_general",
  ),
  THEMES(
    title = "Themes & Appearance",
    subtitle = "Light, Paper-White, Dark, AMOLED, notebook rim & wallpaper",
    icon = Icons.Rounded.Palette,
    testTag = "settings_category_themes",
  ),
  SECURITY(
    title = "Security & Privacy",
    subtitle = "Offline encryption, fingerprint & recovery rotation",
    icon = Icons.Rounded.Security,
    testTag = "settings_category_security",
  ),
  BACKUP(
    title = "Backup & Data",
    subtitle = "Offline backup, restore & document export",
    icon = Icons.Rounded.Backup,
    testTag = "settings_category_backup",
  ),
  NOTIFICATIONS(
    title = "Notifications",
    subtitle = "Local offline writing reminder preferences",
    icon = Icons.Rounded.NotificationsNone,
    testTag = "settings_category_notifications",
  ),
  ABOUT(
    title = "About & Updates",
    subtitle = "App version, offline guarantee & dictionary license",
    icon = Icons.Rounded.Info,
    testTag = "settings_category_about",
  ),
}

fun LazyListScope.settingsCategoryHubContent(
  onSelectCategory: (SettingsCategory) -> Unit,
  onOpenTrash: (() -> Unit)? = null,
  trashCount: Int = 0,
) {
  item(key = "settings_hub_intro") {
    Text(
      text = "Choose a category below to customise Minalog — everything stays completely offline on your device.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  SettingsCategory.entries.forEach { category ->
    item(key = "hub_${category.name}") {
      SettingsCategoryRowCard(
        category = category,
        onClick = { onSelectCategory(category) },
      )
    }
  }

  if (onOpenTrash != null) {
    item(key = "hub_TRASH") {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier =
          Modifier.fillMaxWidth().clickable(onClick = onOpenTrash).testTag("settings_trash_row"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Trash",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Trash",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (trashCount > 0) "$trashCount item${if (trashCount == 1) "" else "s"} · Auto-deleted after 30 days"
                else "Deleted items kept for 30 days",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsCategoryRowCard(
  category: SettingsCategory,
  onClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(category.testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = category.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = category.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = category.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = "Open ${category.title}",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.notebookRimSection(
  notebookRimEnabled: Boolean,
  bindingConfig: com.example.data.preferences.NotebookBindingConfig =
    com.example.data.preferences.NotebookBindingConfig(enabled = notebookRimEnabled),
  onNotebookRimEnabledChanged: (Boolean) -> Unit,
  onBindingModeSelected: (com.example.data.preferences.BindingMode) -> Unit = {},
  onBindingColorSelected: (Int) -> Unit = {},
  onRegenerateRandomBinding: () -> Unit = {},
) {
  item(key = "notebook_rim_section") {
    val context = LocalContext.current.applicationContext
    val sampleCover = CuratedCoverCatalog.covers.getOrNull(2) ?: CuratedCoverCatalog.covers.first()
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showCustomColorPicker by remember { mutableStateOf(false) }
    LaunchedEffect(sampleCover.assetUri) {
      previewBitmap =
        LocalImageStorageHelper.loadImageBitmap(
          path = sampleCover.assetUri,
          maxDimPx = 300,
          context = context,
        )
    }

    val previewWireColor =
      when (bindingConfig.mode) {
        com.example.data.preferences.BindingMode.AUTO ->
          Color(
            com.example.data.local.JournalSpinePalette.complementaryBindingColor(
              suggestedColorArgb = sampleCover.suggestedSpineColorArgb,
            )
          )
        com.example.data.preferences.BindingMode.MANUAL,
        com.example.data.preferences.BindingMode.RANDOM -> Color(bindingConfig.colorArgb)
      }

    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_notebook_rim_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MiniatureDiaryGridFrame(
            spineColor = previewWireColor,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            spineWidth = 12.dp,
            showRim = notebookRimEnabled,
            spineModifier = Modifier.testTag("settings_notebook_rim_preview_spine"),
            modifier =
              Modifier.size(width = 68.dp, height = 92.dp)
                .testTag("settings_notebook_rim_preview"),
          ) {
            val bmp = previewBitmap
            if (bmp != null) {
              Image(
                bitmap = bmp,
                contentDescription = "Notebook cover preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Book,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Notebook Rim",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text(
              text = "Add a subtle physical edge to your notebook covers.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Switch(
            checked = notebookRimEnabled,
            onCheckedChange = onNotebookRimEnabledChanged,
            modifier =
              Modifier.semantics {
                contentDescription = "Notebook Rim"
              }.testTag("notebook_rim_toggle"),
          )
        }

        if (notebookRimEnabled) {
          Text(
            text = "Binding Colour Mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            com.example.data.preferences.BindingMode.entries.forEach { mode ->
              val isSelected = bindingConfig.mode == mode
              FilterChip(
                selected = isSelected,
                onClick = { onBindingModeSelected(mode) },
                label = { Text(mode.label) },
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("binding_mode_${mode.name.lowercase()}"),
              )
            }
          }

          if (bindingConfig.mode == com.example.data.preferences.BindingMode.RANDOM) {
            OutlinedButton(
              onClick = onRegenerateRandomBinding,
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("binding_random_regenerate_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Regenerate Binding Colour")
            }
          }

          if (bindingConfig.mode == com.example.data.preferences.BindingMode.MANUAL) {
            val swatches = com.example.data.local.JournalSpinePalette.classicBindingSwatches
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              swatches.forEach { swatch ->
                val isSelected = bindingConfig.colorArgb == swatch.argb
                FilterChip(
                  selected = isSelected,
                  onClick = {
                    showCustomColorPicker = false
                    onBindingColorSelected(swatch.argb)
                  },
                  leadingIcon = {
                    Box(
                      modifier =
                        Modifier.size(14.dp)
                          .clip(CircleShape)
                          .background(Color(swatch.argb))
                          .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                  },
                  label = { Text(swatch.name) },
                  modifier = Modifier.testTag("binding_color_swatch_${swatch.id}"),
                )
              }
              FilterChip(
                selected = showCustomColorPicker,
                onClick = { showCustomColorPicker = !showCustomColorPicker },
                leadingIcon = {
                  Box(
                    modifier =
                      Modifier.size(14.dp)
                        .clip(CircleShape)
                        .background(Color(bindingConfig.colorArgb))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                  )
                },
                label = { Text("Custom") },
                modifier = Modifier.testTag("binding_color_custom_chip"),
              )
            }

            if (showCustomColorPicker) {
              CustomHsvColorPicker(
                initialColorArgb = bindingConfig.colorArgb,
                onColorChanged = onBindingColorSelected,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.accentAndRandomizerSection(
  appAccentPreset: AppAccentPreset,
  appAccentCustomColorArgb: Int,
  randomizeThemeOnLaunch: Boolean,
  onAppAccentPresetSelected: (AppAccentPreset) -> Unit,
  onCustomAccentColorChanged: (Int) -> Unit,
  onRandomizeTheme: () -> Unit,
  onRandomizeThemeOnLaunchChanged: (Boolean) -> Unit,
) {
  item(key = "global_accent_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_accent_color_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Palette,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Global App Accent Colour",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text =
            "Applied softly across buttons, highlights, active chips, and links without changing your individual journal cover or spine colours.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppAccentPreset.entries.forEach { preset ->
            val swatchArgb =
              if (preset == AppAccentPreset.CUSTOM) appAccentCustomColorArgb
              else preset.primaryLightArgb
            FilterChip(
              selected = appAccentPreset == preset,
              onClick = { onAppAccentPresetSelected(preset) },
              leadingIcon = {
                Box(
                  modifier =
                    Modifier.size(14.dp)
                      .clip(CircleShape)
                      .background(Color(swatchArgb))
                      .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
              },
              label = { Text(preset.label) },
              modifier = Modifier.testTag("accent_preset_${preset.name.lowercase()}"),
            )
          }
        }

        if (appAccentPreset == AppAccentPreset.CUSTOM) {
          CustomHsvColorPicker(
            initialColorArgb = appAccentCustomColorArgb,
            onColorChanged = onCustomAccentColorChanged,
          )
        }
      }
    }
  }

  item(key = "theme_randomizer_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_theme_randomizer_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Theme Randomisation",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Button(
          onClick = onRandomizeTheme,
          modifier = Modifier.fillMaxWidth().testTag("randomize_theme_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Randomise Theme (Surprise Me)")
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              text = "Randomise Theme on App Launch",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = "Picks a fresh accent colour each time you open Minalog.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = randomizeThemeOnLaunch,
            onCheckedChange = onRandomizeThemeOnLaunchChanged,
            modifier = Modifier.testTag("randomize_theme_on_launch_switch"),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.personalDictionarySection(
  personalDictionary: Set<String>,
  onRemoveWord: (String) -> Unit,
) {
  item(key = "personal_dictionary_section") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_personal_dictionary_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Spellcheck,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Personal Dictionary",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text =
            "Words you save via \"Add to dictionary\" while proofreading stay on this device and are never flagged as spelling errors.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (personalDictionary.isEmpty()) {
          Text(
            text = "No custom words saved yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            personalDictionary.sorted().forEach { word ->
              InputChip(
                selected = false,
                onClick = { onRemoveWord(word) },
                label = { Text(word) },
                trailingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove $word",
                    modifier = Modifier.size(16.dp),
                  )
                },
                modifier = Modifier.testTag("personal_dict_word_$word"),
              )
            }
          }
        }
      }
    }
  }
}

fun LazyListScope.notificationsCategoryContent(
  remindersEnabled: Boolean,
  onRemindersEnabledChanged: (Boolean) -> Unit,
) {
  item(key = "notifications_offline_card") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_notifications_section"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.NotificationsNone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Local Writing Reminders",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text =
            "Minalog is strictly offline-first and never sends cloud push notifications or contacts external servers. Toggle your local reminder preference below.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              text = "Save daily reflection reminder preference",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = if (remindersEnabled) "Preference saved: On" else "Preference saved: Off",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = remindersEnabled,
            onCheckedChange = onRemindersEnabledChanged,
            modifier = Modifier.testTag("settings_reminders_switch"),
          )
        }
      }
    }
  }
}

fun LazyListScope.aboutAndUpdatesCategoryContent(
  appVersionLabel: String,
  hunspellEntryCount: Int,
  hunspellLoaded: Boolean,
) {
  item(key = "about_section_card") {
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

  item(key = "hunspell_license_card") {
    Surface(
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("settings_dictionary_license_card"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Book,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Offline Dictionary & Open Source Notice",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text =
            "British English Hunspell Dictionary (en_GB V 2.66) — bundled locally for offline proofreading.",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text =
            if (hunspellLoaded) "Status: Loaded ($hunspellEntryCount dictionary entries)"
            else "Status: Ready (lazy-loaded on first edit)",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "Released under the GNU Lesser General Public License (LGPL). Original dictionary authors and contributors credited in app/src/main/assets/en_GB_LICENSE.txt and en_GB.aff header.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
