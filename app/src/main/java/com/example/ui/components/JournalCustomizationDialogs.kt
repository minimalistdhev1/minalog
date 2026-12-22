package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.JournalSpinePalette
import com.example.ui.theme.LocalNotebookRimEnabled
import com.example.ui.util.LocalImageStorageHelper

@Composable
fun JournalCoverPickerDialog(
  journalTitle: String,
  coverImagePath: String?,
  spineColorArgb: Int,
  onChooseOrReplaceCover: () -> Unit,
  onSelectCuratedCover: ((String) -> Unit)? = null,
  onOpenSpineCustomizer: (() -> Unit)? = null,
  onRemoveCover: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  var showCuratedGallery by remember { mutableStateOf(false) }
  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(coverImagePath) {
    val path = coverImagePath
    coverBitmap =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
  }

  if (showCuratedGallery && onSelectCuratedCover != null) {
    MiniMsCoverLibraryDialog(
      targetTitle = journalTitle,
      currentCoverPath = coverImagePath,
      spineColorArgb = spineColorArgb,
      isForNoteWallpaper = false,
      onApplyCover = { cover ->
        showCuratedGallery = false
        onSelectCuratedCover(cover.assetUri)
      },
      onDismiss = { showCuratedGallery = false },
    )
    return
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Pick a Cover") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text =
            "Choose from your gallery, browse Minalog Covers, or customise \"$journalTitle\".",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val bmp = coverBitmap
        if (bmp != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            MiniNotebookPreview(
              spineColorArgb = spineColorArgb,
              coverBitmap = bmp,
              previewCoverTag = "journal_cover_dialog_preview",
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Current cover",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  if (LocalImageStorageHelper.isAssetPath(coverImagePath)) {
                    "From Minalog Covers"
                  } else {
                    "From your device gallery"
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onChooseOrReplaceCover,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("journal_cover_choose_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Image,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Choose from Gallery",
              maxLines = 2,
              softWrap = true,
            )
          }

          if (onSelectCuratedCover != null) {
            FilledTonalButton(
              onClick = { showCuratedGallery = true },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("journal_cover_browse_library_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AutoAwesomeMosaic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Minalog Covers")
            }
          }

          if (onOpenSpineCustomizer != null) {
            OutlinedButton(
              onClick = onOpenSpineCustomizer,
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("journal_cover_customise_spine_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Create or Customise")
            }
          }
        }
      }
    },
    confirmButton = {
      if (coverImagePath != null) {
        TextButton(
          onClick = onRemoveCover,
          modifier = Modifier.testTag("journal_cover_remove_button"),
        ) {
          Text("Remove Cover")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("journal_cover_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalSpineColorDialog(
  journalTitle: String,
  currentColorArgb: Int,
  coverImagePath: String?,
  isProtectedLocked: Boolean = false,
  onSelectColor: (Int) -> Unit,
  onRandomizeColor: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAverageArgb by remember { mutableStateOf<Int?>(null) }
  var showCustomPicker by remember { mutableStateOf(false) }
  LaunchedEffect(coverImagePath, isProtectedLocked) {
    val path = coverImagePath
    val loaded =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
    coverBitmap = loaded
    coverAverageArgb = LocalImageStorageHelper.sampleAverageColorArgb(loaded)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Accent & Binding Colour") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          MiniNotebookPreview(
            spineColorArgb = currentColorArgb,
            coverBitmap = coverBitmap,
            coverAverageArgb = coverAverageArgb,
            isProtectedLocked = isProtectedLocked,
            previewSpineTag = "spine_color_dialog_preview_spine",
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = journalTitle,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Spine: ${JournalSpinePalette.labelForColor(currentColorArgb)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("spine_color_dialog_current_label"),
            )
          }
        }

        Text(
          text = "Choose Colour",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 240.dp)
              .verticalScroll(rememberScrollState())
        ) {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            JournalSpinePalette.swatches.forEach { swatch ->
              val isSelected = swatch.argb == currentColorArgb
              val swatchColor = Color(swatch.argb)
              val checkTint = if (swatchColor.luminance() > 0.45f) Color.Black else Color.White

              Box(
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.RadioButton) { onSelectColor(swatch.argb) }
                    .semantics {
                      contentDescription = "${swatch.family.label}: ${swatch.name}"
                    }
                    .testTag("spine_color_swatch_${swatch.id}"),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  modifier =
                    Modifier.size(36.dp)
                      .clip(CircleShape)
                      .background(swatchColor)
                      .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color =
                          if (isSelected) MaterialTheme.colorScheme.onSurface
                          else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                      ),
                  contentAlignment = Alignment.Center,
                ) {
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Rounded.Check,
                      contentDescription = null,
                      tint = checkTint,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }

        OutlinedButton(
          onClick = { showCustomPicker = !showCustomPicker },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("spine_color_custom_toggle"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Palette,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (showCustomPicker) "Hide Custom Picker" else "Custom Colour")
        }

        if (showCustomPicker) {
          CustomHsvColorPicker(
            initialColorArgb = currentColorArgb,
            onColorChanged = onSelectColor,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("spine_color_done_button"),
      ) {
        Text("Done")
      }
    },
    dismissButton = {
      OutlinedButton(
        onClick = onRandomizeColor,
        modifier = Modifier.testTag("spine_color_randomize_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Shuffle,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Randomize")
      }
    },
  )
}

@Composable
private fun MiniNotebookPreview(
  spineColorArgb: Int,
  coverBitmap: ImageBitmap?,
  coverAverageArgb: Int? = null,
  isProtectedLocked: Boolean = false,
  previewSpineTag: String? = null,
  previewCoverTag: String? = null,
) {
  val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val isLightCover =
    if (coverAverageArgb != null) {
      LocalImageStorageHelper.relativeLuminanceOfArgb(coverAverageArgb) > 0.50f
    } else {
      bgColor.luminance() > 0.50f
    }
  MiniatureDiaryBookCover(
    spineColor = Color(spineColorArgb),
    coverBackground = bgColor,
    spineWidth = 12.dp,
    spineModifier = if (previewSpineTag != null) Modifier.testTag(previewSpineTag) else Modifier,
    coverAverageArgb = coverAverageArgb,
    modifier = Modifier.size(width = 72.dp, height = 100.dp),
  ) {
    if (coverBitmap != null) {
      Image(
        bitmap = coverBitmap,
        contentDescription = "Journal cover preview",
        contentScale = ContentScale.Crop,
        modifier =
          Modifier.fillMaxSize()
            .then(
              if (previewCoverTag != null) Modifier.testTag(previewCoverTag) else Modifier
            ),
      )
    } else if (!isProtectedLocked) {
      Icon(
        imageVector = Icons.Outlined.Book,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }
    if (isProtectedLocked) {
      LockedNotebookOverlay(
        isLightCover = isLightCover,
        hasCoverImage = coverBitmap != null,
        fontSize = 9.sp,
        letterSpacing = 1.1.sp,
      )
    }
  }
}

@Composable
fun NoteWallpaperPickerDialog(
  noteTitle: String,
  wallpaperPath: String?,
  onChooseOrReplaceWallpaper: () -> Unit,
  onSelectCuratedWallpaper: ((String) -> Unit)? = null,
  onRemoveWallpaper: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  var showCuratedGallery by remember { mutableStateOf(false) }
  var wallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(wallpaperPath) {
    val path = wallpaperPath
    wallpaperBitmap =
      if (path.isNullOrBlank()) {
        null
      } else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
  }

  if (showCuratedGallery && onSelectCuratedWallpaper != null) {
    MiniMsCoverLibraryDialog(
      targetTitle = noteTitle.trim().ifBlank { "this note" },
      currentCoverPath = wallpaperPath,
      isForNoteWallpaper = true,
      onApplyCover = { cover ->
        showCuratedGallery = false
        onSelectCuratedWallpaper(cover.assetUri)
      },
      onDismiss = { showCuratedGallery = false },
    )
    return
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Note Wallpaper") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val label = noteTitle.trim().ifBlank { "this note" }
        Text(
          text = "Pick a design from Minalog Covers or choose an image from your gallery for \"$label\".",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val bmp = wallpaperBitmap
        if (bmp != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            MiniatureDiaryBookCover(
              spineColor = MaterialTheme.colorScheme.secondary,
              coverBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
              spineWidth = 8.dp,
              showRim = LocalNotebookRimEnabled.current,
              modifier = Modifier.size(width = 62.dp, height = 84.dp),
            ) {
              Image(
                bitmap = bmp,
                contentDescription = "Current note wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().testTag("note_wallpaper_dialog_preview"),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Current wallpaper",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Replace or remove it anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onSelectCuratedWallpaper != null) {
            FilledTonalButton(
              onClick = { showCuratedGallery = true },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("note_wallpaper_browse_library_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AutoAwesomeMosaic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Minalog Covers")
            }
          }

          Button(
            onClick = onChooseOrReplaceWallpaper,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("note_wallpaper_choose_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Image,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (wallpaperPath == null) "Choose from Gallery"
                else "Choose from Gallery (Replace)",
              maxLines = 2,
              softWrap = true,
            )
          }
        }
      }
    },
    confirmButton = {
      if (wallpaperPath != null) {
        TextButton(
          onClick = onRemoveWallpaper,
          modifier = Modifier.testTag("note_wallpaper_remove_button"),
        ) {
          Text("Remove")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("note_wallpaper_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun GalleryCoverConfirmDialog(
  journalTitle: String,
  imageUri: android.net.Uri,
  spineColorArgb: Int,
  onConfirmApply: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current.applicationContext
  var previewBitmap by remember(imageUri) { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(imageUri) {
    previewBitmap =
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
          context.contentResolver.openInputStream(imageUri)?.use { stream ->
            android.graphics.BitmapFactory.decodeStream(stream)?.let { raw ->
              val maxDim = 480
              val scale =
                if (raw.width > maxDim || raw.height > maxDim) {
                  maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                } else 1f
              val scaled =
                if (scale < 1f) {
                  android.graphics.Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true,
                  ).also { if (it !== raw) raw.recycle() }
                } else raw
              scaled
            }
          }
        }.getOrNull()
      }?.asImageBitmap()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Apply Cover") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MiniNotebookPreview(
          spineColorArgb = spineColorArgb,
          coverBitmap = previewBitmap,
          previewCoverTag = "gallery_cover_confirm_preview",
        )
        Text(
          text = "Apply this image as the cover for \"$journalTitle\"?",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmApply,
        modifier = Modifier.testTag("gallery_cover_confirm_apply_button"),
      ) {
        Text("Apply Cover")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("gallery_cover_confirm_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}
