package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.covers.CuratedCoverCatalog
import com.example.ui.covers.CuratedCoverCategory
import com.example.ui.covers.CuratedCoverItem
import com.example.ui.theme.LocalNotebookRimEnabled
import com.example.ui.util.LocalImageStorageHelper

/**
 * Curated offline gallery dialog ("Minalog Covers") featuring horizontal colour category chips,
 * adaptive miniature-notebook grid cards, and a larger pre-apply notebook preview.
 */
@Composable
fun MiniMsCoverLibraryDialog(
  targetTitle: String,
  currentCoverPath: String?,
  spineColorArgb: Int? = null,
  isForNoteWallpaper: Boolean = false,
  onApplyCover: (CuratedCoverItem) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedCategory by remember { mutableStateOf<CuratedCoverCategory?>(null) }
  var previewCover by remember { mutableStateOf<CuratedCoverItem?>(null) }

  val filteredCovers =
    remember(selectedCategory) { CuratedCoverCatalog.coversForCategory(selectedCategory) }
  val isRimEnabled = LocalNotebookRimEnabled.current

  Dialog(
    onDismissRequest = {
      if (previewCover != null) previewCover = null else onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    BackHandler(enabled = previewCover != null) { previewCover = null }

    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .widthIn(max = 680.dp)
          .heightIn(min = 420.dp, max = 720.dp)
          .testTag("mini_ms_covers_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        val activePreview = previewCover
        // Top Header
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (activePreview != null) {
            IconButton(
              onClick = { previewCover = null },
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("curated_cover_back_to_gallery_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Minalog Covers",
              )
            }
          } else {
            Spacer(modifier = Modifier.width(12.dp))
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (activePreview != null) "Preview Cover" else "Minalog Covers",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (activePreview != null) {
                  activePreview.title
                } else {
                  val cleanTarget = targetTitle.trim().ifBlank { if (isForNoteWallpaper) "this note" else "your journal" }
                  "${filteredCovers.size} curated designs for \"$cleanTarget\""
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          IconButton(
            onClick = onDismiss,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("mini_ms_covers_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close Minalog Covers",
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (activePreview == null) {
          // Horizontal colour filter chips (empty categories omitted)
          LazyRow(
            modifier =
              Modifier.fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("curated_cover_category_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item(key = "cat_all") {
              val isSelected = selectedCategory == null
              FilterChip(
                selected = isSelected,
                onClick = { selectedCategory = null },
                label = { Text("All (${CuratedCoverCatalog.covers.size})") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
                modifier = Modifier.testTag("cover_category_chip_all"),
              )
            }

            items(items = CuratedCoverCatalog.nonEmptyCategories, key = { it.name }) { category ->
              val isSelected = selectedCategory == category
              val count = CuratedCoverCatalog.countForCategory(category)
              FilterChip(
                selected = isSelected,
                onClick = { selectedCategory = if (isSelected) null else category },
                leadingIcon = { CategorySwatchDot(category = category) },
                label = { Text("${category.label} ($count)") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
                modifier = Modifier.testTag("cover_category_chip_${category.name.lowercase()}"),
              )
            }
          }

          // Adaptive Cover Grid
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("curated_cover_grid"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            items(items = filteredCovers, key = { it.id }) { cover ->
              val isCurrentlyApplied = currentCoverPath == cover.assetUri
              val cardSpineColor =
                Color(spineColorArgb ?: cover.suggestedSpineColorArgb)

              CuratedCoverGridCard(
                cover = cover,
                spineColor = cardSpineColor,
                isCurrentlyApplied = isCurrentlyApplied,
                showRim = isRimEnabled,
                onClick = { previewCover = cover },
              )
            }
          }
        } else {
          // Larger Pre-Apply Preview View
          val previewSpineColor =
            Color(spineColorArgb ?: activePreview.suggestedSpineColorArgb)

          CuratedCoverLargePreviewContent(
            cover = activePreview,
            spineColor = previewSpineColor,
            isCurrentlyApplied = currentCoverPath == activePreview.assetUri,
            showRim = isRimEnabled,
            isForNoteWallpaper = isForNoteWallpaper,
            onBackToGallery = { previewCover = null },
            onApply = { onApplyCover(activePreview) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
private fun CategorySwatchDot(category: CuratedCoverCategory) {
  if (category == CuratedCoverCategory.MULTICOLOUR) {
    Box(
      modifier =
        Modifier.size(12.dp)
          .clip(CircleShape)
          .background(
            Brush.sweepGradient(
              listOf(
                Color(0xFFD14B72),
                Color(0xFFE8A435),
                Color(0xFF4F9D69),
                Color(0xFF3E6F9E),
                Color(0xFFD14B72),
              )
            )
          )
    )
  } else {
    Box(
      modifier =
        Modifier.size(12.dp)
          .clip(CircleShape)
          .background(Color(category.swatchArgb))
    )
  }
}

@Composable
private fun CuratedCoverGridCard(
  cover: CuratedCoverItem,
  spineColor: Color,
  isCurrentlyApplied: Boolean,
  showRim: Boolean,
  onClick: () -> Unit,
) {
  val appContext = LocalContext.current.applicationContext
  var bitmap by remember(cover.assetUri) { mutableStateOf<ImageBitmap?>(null) }

  LaunchedEffect(cover.assetUri) {
    bitmap =
      LocalImageStorageHelper.loadImageBitmap(
        path = cover.assetUri,
        maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
        context = appContext,
      )
  }

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .padding(2.dp)
        .testTag("curated_cover_card_${cover.id}"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    MiniatureDiaryGridFrame(
      spineColor = spineColor,
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      spineWidth = 10.dp,
      showRim = showRim,
      spineModifier = Modifier.testTag("curated_cover_card_spine_${cover.id}"),
      modifier = Modifier.fillMaxWidth().aspectRatio(0.68f),
    ) {
      val bmp = bitmap
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription = "${cover.title}, ${cover.category.label}",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color(cover.category.swatchArgb).copy(alpha = 0.28f))
        )
      }

      if (isCurrentlyApplied) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onPrimary),
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = "Currently selected cover",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = cover.title,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
    )
  }
}

@Composable
private fun CuratedCoverLargePreviewContent(
  cover: CuratedCoverItem,
  spineColor: Color,
  isCurrentlyApplied: Boolean,
  showRim: Boolean,
  isForNoteWallpaper: Boolean,
  onBackToGallery: () -> Unit,
  onApply: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val appContext = LocalContext.current.applicationContext
  var bitmap by remember(cover.assetUri) { mutableStateOf<ImageBitmap?>(null) }

  LaunchedEffect(cover.assetUri) {
    bitmap =
      LocalImageStorageHelper.loadImageBitmap(
        path = cover.assetUri,
        maxDimPx = LocalImageStorageHelper.PREVIEW_MAX_DIM_PX,
        context = appContext,
      )
  }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MiniatureDiaryGridFrame(
        spineColor = spineColor,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        spineWidth = 15.dp,
        showRim = showRim,
        spineModifier = Modifier.testTag("curated_cover_large_preview_spine"),
        modifier =
          Modifier.width(172.dp)
            .aspectRatio(0.68f)
            .testTag("curated_cover_large_preview"),
      ) {
        val bmp = bitmap
        if (bmp != null) {
          Image(
            bitmap = bmp,
            contentDescription = "Larger preview of ${cover.title}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(Color(cover.category.swatchArgb).copy(alpha = 0.28f))
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = cover.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("curated_cover_large_preview_title"),
        )

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CategorySwatchDot(category = cover.category)
            Text(
              text = cover.category.label,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }

        Text(
          text =
            if (showRim) {
              "Previewing with your spiral binding enabled. You can customise or turn it off anytime in Settings."
            } else {
              "Previewing natural cover artwork with binding off. Enable it anytime in Settings."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.widthIn(max = 320.dp),
        )
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Row(
      modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp).padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = onBackToGallery,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
      ) {
        Text("All Covers")
      }
      Button(
        onClick = onApply,
        modifier =
          Modifier.weight(1f)
            .heightIn(min = 48.dp)
            .testTag("curated_cover_apply_button"),
      ) {
        Text(
          text =
            when {
              isCurrentlyApplied -> "Applied"
              isForNoteWallpaper -> "Apply Design"
              else -> "Apply Cover"
            }
        )
      }
    }
  }
}
