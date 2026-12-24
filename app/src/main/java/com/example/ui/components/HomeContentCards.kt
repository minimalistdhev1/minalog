package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.JournalEntity
import com.example.data.local.NoteEntity
import com.example.ui.theme.LocalAppFontWeight
import com.example.ui.util.HomeDateFormatter
import com.example.ui.util.LocalImageStorageHelper
import com.example.ui.viewmodel.HomeContentItem

@Composable
fun HomeAffirmationListCard(
  item: HomeContentItem.AffirmationItem,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val note = item.note
  var showOverflowMenu by remember { mutableStateOf(false) }
  val formattedDate =
    remember(note.updatedAt, note.createdAt) {
      HomeDateFormatter.formatRelativeDate(note.updatedAt, note.createdAt)
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("note_card_${note.id}"),
  ) {
    Row(
      modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      MiniatureDiaryBookCover(
        spineColor = MaterialTheme.colorScheme.primary,
        coverBackground = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(width = 52.dp, height = 70.dp),
        spineWidth = 9.dp,
      ) {
        Icon(
          imageVector = Icons.Rounded.Spa,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(19.dp),
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          FrostedCardLabel(
            text = "Affirmation",
            isDarkBackground = MaterialTheme.colorScheme.primaryContainer.luminance() < 0.45f,
            icon = Icons.Rounded.Spa,
          )

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onToggleFavourite,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("favourite_toggle_${note.id}"),
          ) {
            Icon(
              imageVector = if (note.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
              contentDescription = stringResource(R.string.action_favourite),
              tint =
                if (note.isFavourite) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Box {
            IconButton(
              onClick = { showOverflowMenu = true },
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("note_card_more_${note.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.action_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            DropdownMenu(
              expanded = showOverflowMenu,
              onDismissRequest = { showOverflowMenu = false },
              modifier = Modifier.testTag("note_card_menu_${note.id}"),
            ) {
              DropdownMenuItem(
                text = { Text("Share") },
                onClick = {
                  showOverflowMenu = false
                  onShareClick()
                },
                modifier = Modifier.testTag("note_card_menu_share_${note.id}"),
              )
              DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                  )
                },
                onClick = {
                  showOverflowMenu = false
                  onDeleteClick()
                },
                modifier = Modifier.testTag("note_card_menu_delete_${note.id}"),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
      val bodyText = note.content.ifBlank { note.title }.ifBlank { "Saved Affirmation" }
      Text(
        text = bodyText,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(end = 12.dp),
      )

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = formattedDate,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        modifier = Modifier.testTag("note_card_date_${note.id}"),
      )
      }
    }
  }
}

@Composable
fun HomeJournalListCard(
  item: HomeContentItem.JournalItem,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
  onToggleLock: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val journal = item.journal
  val isLockedPreview = item.isLockedPreview
  var showOverflowMenu by remember { mutableStateOf(false) }

  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAverageArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(journal.id, journal.coverImagePath, isLockedPreview) {
    val path = journal.coverImagePath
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

  val formattedDate =
    remember(journal.updatedAt, journal.createdAt) {
      HomeDateFormatter.formatRelativeDate(journal.updatedAt, journal.createdAt)
    }

  val isAudioJournal =
    !isLockedPreview && journal.journalType == JournalEntity.JOURNAL_TYPE_AUDIO
  val bookShape =
    RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 10.dp, bottomEnd = 10.dp)

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("home_journal_card_${journal.id}"),
  ) {
    Row(
      modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val defaultCoverBg =
        if (isAudioJournal) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh
      val isLightCover =
        if (coverAverageArgb != null) {
          LocalImageStorageHelper.relativeLuminanceOfArgb(coverAverageArgb!!) > 0.50f
        } else {
          defaultCoverBg.luminance() > 0.50f
        }
      MiniatureDiaryBookCover(
        spineColor = Color(item.spineColorArgb),
        coverBackground = defaultCoverBg,
        modifier = Modifier.size(width = 62.dp, height = 82.dp),
        spineWidth = 11.dp,
        spineModifier = Modifier.testTag("home_journal_spine_${journal.id}"),
        coverAverageArgb = coverAverageArgb,
      ) {
            val bmp = coverBitmap
            if (bmp != null) {
              Image(
                bitmap = bmp,
                contentDescription =
                  if (isLockedPreview) "Locked journal cover" else "Journal cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().testTag("home_journal_cover_image_${journal.id}"),
              )
            } else if (!isLockedPreview) {
              Icon(
                imageVector = if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
                contentDescription = null,
                tint =
                  if (isAudioJournal) MaterialTheme.colorScheme.onSecondaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }

            if (isLockedPreview) {
              LockedNotebookOverlay(
                isLightCover = isLightCover,
                hasCoverImage = bmp != null,
                fontSize = 8.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier.testTag("home_journal_protected_overlay_${journal.id}"),
                badgeModifier = Modifier.testTag("home_journal_lock_badge_${journal.id}"),
              )
            }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
            contentDescription = null,
            tint =
              if (isAudioJournal) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = if (isAudioJournal) "AUDIO JOURNAL" else "JOURNAL",
            style = MaterialTheme.typography.labelSmall,
            color =
              if (isAudioJournal) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.primary,
          )
          if (isLockedPreview) {
            FrostedCardLabel(
              text = "PROTECTED",
              isDarkBackground = MaterialTheme.colorScheme.surfaceContainerLow.luminance() < 0.45f,
              labelModifier = Modifier.testTag("home_journal_protected_label_${journal.id}"),
            )
          }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = item.displayTitle,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val recordingPart =
          if (!isLockedPreview && item.audioCount > 0) {
            " • ${item.audioCount} audio"
          } else ""
        Text(
          text =
            "${item.pageCount} page${if (item.pageCount == 1) "" else "s"}$recordingPart • $formattedDate",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("home_journal_date_${journal.id}"),
        )
      }

      IconButton(
        onClick = onToggleFavourite,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("home_journal_favourite_toggle_${journal.id}"),
      ) {
        Icon(
          imageVector = if (journal.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
          contentDescription = stringResource(R.string.action_favourite),
          tint =
            if (journal.isFavourite) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      HomeJournalOverflowMenu(
        journal = journal,
        expanded = showOverflowMenu,
        onExpandedChange = { showOverflowMenu = it },
        onToggleFavourite = onToggleFavourite,
        onRename = onRename,
        onChangeCover = onChangeCover,
        onChangeSpineColor = onChangeSpineColor,
        onRandomizeSpineColor = onRandomizeSpineColor,
        onDelete = onDelete,
        onToggleLock = onToggleLock,
      )
    }
  }
}

@Composable
fun HomeNoteGridCard(
  item: HomeContentItem.NoteItem,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onShareClick: () -> Unit,
  onWallpaperClick: (() -> Unit)?,
  onDeleteClick: () -> Unit,
  onToggleLockClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val note = item.note
  val isLockedPreview = item.isLockedPreview
  var showOverflowMenu by remember { mutableStateOf(false) }

  var wallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var wallpaperAvgArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(note.id, note.wallpaperPath, isLockedPreview) {
    val path = note.wallpaperPath
    val loaded =
      when {
        path.isNullOrBlank() -> null
        isLockedPreview ->
          LocalImageStorageHelper.loadBlurredPreviewBitmap(
            path = path,
            maxDimPx = 220,
            blurRadius = 7,
            context = context,
          )
        else ->
          LocalImageStorageHelper.loadImageBitmap(
            path = path,
            maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
            context = context,
          )
      }
    wallpaperBitmap = loaded
    wallpaperAvgArgb =
      if (!isLockedPreview && loaded != null) LocalImageStorageHelper.sampleAverageColorArgb(loaded)
      else null
  }

  val formattedDate =
    remember(note.updatedAt, note.createdAt) {
      HomeDateFormatter.formatRelativeDate(note.updatedAt, note.createdAt)
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("home_grid_note_card_${note.id}")
  ) {
    MiniatureDiaryGridFrame(
      spineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth().height(142.dp),
      spineWidth = 11.dp,
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        val bmp = wallpaperBitmap
        if (bmp != null) {
          Image(
            bitmap = bmp,
            contentDescription =
              if (isLockedPreview) "Protected note wallpaper preview" else "Note wallpaper",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.fillMaxSize().testTag("home_grid_note_wallpaper_${note.id}"),
          )
        }

        val isDarkNoteSurface =
          if (wallpaperAvgArgb != null) {
            LocalImageStorageHelper.relativeLuminanceOfArgb(wallpaperAvgArgb!!) < 0.45f
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow.luminance() < 0.45f
          }
        val noteBadgeColors = frostedGlassBadgeColors(isDarkNoteSurface)
        val appFontWeight = LocalAppFontWeight.current.toComposeFontWeight()

        if (isLockedPreview) {
          MiniatureDiaryContentArea(
            topPadding = 10.dp,
            endPadding = 10.dp,
            bottomPadding = 10.dp,
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.background(
                  if (bmp != null) MaterialTheme.colorScheme.surface.copy(alpha = 0.28f)
                  else Color.Transparent
                )
                .testTag("home_grid_note_protected_overlay_${note.id}"),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = noteBadgeColors.containerColor,
                border = BorderStroke(0.6.dp, noteBadgeColors.borderColor),
                modifier = Modifier.size(36.dp).testTag("home_grid_note_lock_badge_${note.id}"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Protected note",
                    tint = noteBadgeColors.contentColor,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              FrostedCardLabel(
                text = "PROTECTED",
                isDarkBackground = isDarkNoteSurface,
                labelModifier = Modifier.testTag("home_grid_note_protected_label_${note.id}"),
              )
            }
          }
        } else {
          MiniatureDiaryContentArea(
            topPadding = 10.dp,
            endPadding = 10.dp,
            bottomPadding = 10.dp,
            contentAlignment = Alignment.TopStart,
          ) {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              FrostedCardLabel(
                text = "Note",
                isDarkBackground = isDarkNoteSurface,
                icon = Icons.Outlined.Description,
                modifier = Modifier.padding(end = 30.dp),
              )
              if (note.content.isNotBlank()) {
                val isRainbow = isRainbowPopColor(note.textColorArgb)
                val gridBodyColor =
                  when {
                    isRainbow -> Color.Unspecified
                    note.textColorArgb != null -> Color(note.textColorArgb)
                    wallpaperAvgArgb != null ->
                      if (isDarkNoteSurface) Color(CoverContrastHelper.LIGHT_INK_ARGB)
                      else Color(CoverContrastHelper.DARK_INK_ARGB)
                    else -> MaterialTheme.colorScheme.onSurface
                  }
                val previewStyle =
                  MaterialTheme.typography.bodySmall.copy(fontWeight = appFontWeight)
                if (isRainbow) {
                  Text(
                    text =
                      TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                        text = note.content,
                        isDarkBackground = isDarkNoteSurface,
                      ),
                    style = previewStyle,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().testTag("home_grid_note_preview_${note.id}"),
                  )
                } else {
                  Text(
                    text = note.content,
                    style = previewStyle,
                    color = gridBodyColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().testTag("home_grid_note_preview_${note.id}"),
                  )
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (note.isFavourite) {
            Surface(
              shape = CircleShape,
              color = noteBadgeColors.containerColor,
              border = BorderStroke(0.6.dp, noteBadgeColors.borderColor),
              modifier = Modifier.padding(end = 2.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Favourite note",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(4.dp).size(13.dp),
              )
            }
          }
          Surface(
            shape = CircleShape,
            color = noteBadgeColors.containerColor,
            border = BorderStroke(0.6.dp, noteBadgeColors.borderColor),
          ) {
            Box {
              IconButton(
                onClick = { showOverflowMenu = true },
                modifier = Modifier.size(32.dp).testTag("note_card_more_${note.id}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MoreVert,
                  contentDescription = stringResource(R.string.action_more_options),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
              ) {
                DropdownMenuItem(
                  text = { Text(if (note.isFavourite) "Remove Favourite" else "Add to Favourites") },
                  onClick = {
                    showOverflowMenu = false
                    onToggleFavourite()
                  },
                )
                if (!isLockedPreview && !note.isProtected) {
                  DropdownMenuItem(
                    text = { Text("Share") },
                    onClick = {
                      showOverflowMenu = false
                      onShareClick()
                    },
                  )
                  if (onWallpaperClick != null) {
                    DropdownMenuItem(
                      text = {
                        Text(
                          if (note.wallpaperPath == null) "Add Wallpaper"
                          else "Replace Wallpaper"
                        )
                      },
                      onClick = {
                        showOverflowMenu = false
                        onWallpaperClick()
                      },
                    )
                  }
                }
                if (onToggleLockClick != null && !note.isDailyAffirmation) {
                  DropdownMenuItem(
                    text = { Text(if (note.isProtected) "Unlock / Manage lock" else "Lock note") },
                    onClick = {
                      showOverflowMenu = false
                      onToggleLockClick()
                    },
                    modifier = Modifier.testTag("home_grid_note_menu_lock_${note.id}"),
                  )
                }
                DropdownMenuItem(
                  text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                  onClick = {
                    showOverflowMenu = false
                    onDeleteClick()
                  },
                )
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = item.displayTitle,
      style =
        if (!isLockedPreview && note.title.isBlank()) {
          MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic)
        } else {
          MaterialTheme.typography.titleMedium
        },
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 2.dp),
    )
    Text(
      text = "Note • $formattedDate",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 2.dp).testTag("note_card_date_${note.id}"),
    )
  }
}

@Composable
fun HomeJournalGridCard(
  item: HomeContentItem.JournalItem,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
  onToggleLock: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val journal = item.journal
  val isLockedPreview = item.isLockedPreview
  var showOverflowMenu by remember { mutableStateOf(false) }

  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAverageArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(journal.id, journal.coverImagePath, isLockedPreview) {
    val path = journal.coverImagePath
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

  val formattedDate =
    remember(journal.updatedAt, journal.createdAt) {
      HomeDateFormatter.formatRelativeDate(journal.updatedAt, journal.createdAt)
    }

  val isAudioJournal =
    !isLockedPreview && journal.journalType == JournalEntity.JOURNAL_TYPE_AUDIO

  val defaultBrush =
    if (isAudioJournal) {
      Brush.verticalGradient(
        listOf(
          MaterialTheme.colorScheme.secondaryContainer,
          MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
        )
      )
    } else {
      Brush.verticalGradient(
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        )
      )
    }

  val isLightCover =
    if (coverAverageArgb != null) {
      LocalImageStorageHelper.relativeLuminanceOfArgb(coverAverageArgb!!) > 0.50f
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.50f
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("home_grid_journal_card_${journal.id}")
  ) {
    MiniatureDiaryGridFrame(
      spineColor = Color(item.spineColorArgb),
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth().aspectRatio(0.76f),
      spineWidth = 13.dp,
      spineModifier = Modifier.testTag("home_grid_journal_spine_${journal.id}"),
      coverAverageArgb = coverAverageArgb,
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
          val bmp = coverBitmap
          if (bmp != null) {
            Image(
              bitmap = bmp,
              contentDescription =
                if (isLockedPreview) "Locked journal cover" else "Journal cover",
              contentScale = ContentScale.Crop,
              modifier =
                Modifier.fillMaxSize().testTag("home_grid_journal_cover_image_${journal.id}"),
            )
          } else {
            val journalBadgeColors = frostedGlassBadgeColors(!isLightCover)
            Box(
              modifier = Modifier.fillMaxSize().background(defaultBrush),
            ) {
              if (!isLockedPreview) {
                MiniatureDiaryContentArea(
                  contentAlignment = Alignment.Center,
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Surface(
                      shape = CircleShape,
                      color = journalBadgeColors.containerColor,
                      border = BorderStroke(0.6.dp, journalBadgeColors.borderColor),
                      modifier = Modifier.size(36.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector =
                            if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
                          contentDescription = null,
                          tint = journalBadgeColors.contentColor,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                    FrostedCardLabel(
                      text = if (isAudioJournal) "AUDIO" else "JOURNAL",
                      isDarkBackground = !isLightCover,
                    )
                  }
                }
              }
            }
          }

          if (isLockedPreview) {
            LockedNotebookOverlay(
              isLightCover = isLightCover,
              hasCoverImage = bmp != null,
              fontSize = 11.sp,
              letterSpacing = 1.6.sp,
              modifier = Modifier.testTag("home_grid_journal_protected_overlay_${journal.id}"),
              badgeModifier = Modifier.testTag("home_grid_journal_lock_badge_${journal.id}"),
              labelModifier = Modifier.testTag("home_grid_journal_protected_label_${journal.id}"),
            )
          }

          val topBadgeColors = frostedGlassBadgeColors(!isLightCover)
          if (journal.isFavourite) {
            Surface(
              shape = CircleShape,
              color = topBadgeColors.containerColor,
              border = BorderStroke(0.6.dp, topBadgeColors.borderColor),
              modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Favourite journal",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(4.dp).size(13.dp),
              )
            }
          }

          Box(modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            Surface(
              shape = CircleShape,
              color = topBadgeColors.containerColor,
              border = BorderStroke(0.6.dp, topBadgeColors.borderColor),
            ) {
              HomeJournalOverflowMenu(
                journal = journal,
                expanded = showOverflowMenu,
                onExpandedChange = { showOverflowMenu = it },
                onToggleFavourite = onToggleFavourite,
                onRename = onRename,
                onChangeCover = onChangeCover,
                onChangeSpineColor = onChangeSpineColor,
                onRandomizeSpineColor = onRandomizeSpineColor,
                onDelete = onDelete,
                onToggleLock = onToggleLock,
                compactTrigger = true,
              )
            }
          }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = item.displayTitle,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 2.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (isAudioJournal) Icons.Rounded.Mic else Icons.Outlined.Book,
        contentDescription = null,
        tint =
          if (isAudioJournal) MaterialTheme.colorScheme.secondary
          else MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text =
          "${item.pageCount} page${if (item.pageCount == 1) "" else "s"} • $formattedDate",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).testTag("home_journal_date_${journal.id}"),
      )
    }
  }
}

@Composable
fun HomeAffirmationGridCard(
  item: HomeContentItem.AffirmationItem,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val note = item.note
  var showOverflowMenu by remember { mutableStateOf(false) }
  var coverBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var coverAvgArgb by remember { mutableStateOf<Int?>(null) }
  LaunchedEffect(note.id, note.wallpaperPath) {
    val path = note.wallpaperPath
    val loaded =
      if (path.isNullOrBlank()) null
      else {
        LocalImageStorageHelper.loadImageBitmap(
          path = path,
          maxDimPx = LocalImageStorageHelper.THUMBNAIL_MAX_DIM_PX,
          context = context,
        )
      }
    coverBitmap = loaded
    coverAvgArgb =
      if (loaded != null) LocalImageStorageHelper.sampleAverageColorArgb(loaded) else null
  }
  val isDarkAffSurface =
    if (coverAvgArgb != null) {
      LocalImageStorageHelper.relativeLuminanceOfArgb(coverAvgArgb!!) < 0.45f
    } else {
      MaterialTheme.colorScheme.primaryContainer.luminance() < 0.45f
    }
  val affBadgeColors = frostedGlassBadgeColors(isDarkAffSurface)
  val appFontWeight = LocalAppFontWeight.current.toComposeFontWeight()
  val formattedDate =
    remember(note.updatedAt, note.createdAt) {
      HomeDateFormatter.formatRelativeDate(note.updatedAt, note.createdAt)
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("home_grid_affirmation_card_${note.id}")
  ) {
    MiniatureDiaryGridFrame(
      spineColor = MaterialTheme.colorScheme.primary,
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
      modifier = Modifier.fillMaxWidth().height(142.dp),
      spineWidth = 11.dp,
      coverAverageArgb = coverAvgArgb,
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        coverBitmap?.let { bmp ->
          Image(
            bitmap = bmp,
            contentDescription = "Affirmation cover artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        MiniatureDiaryContentArea(
          topPadding = 10.dp,
          endPadding = 10.dp,
          bottomPadding = 10.dp,
          contentAlignment = Alignment.TopStart,
        ) {
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              FrostedCardLabel(
                text = "Affirmation",
                isDarkBackground = isDarkAffSurface,
                icon = Icons.Rounded.Spa,
                modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp),
              )
              Box {
                Surface(
                  shape = CircleShape,
                  color = affBadgeColors.containerColor,
                  border = BorderStroke(0.6.dp, affBadgeColors.borderColor),
                ) {
                  IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.size(28.dp).testTag("note_card_more_${note.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.MoreVert,
                      contentDescription = stringResource(R.string.action_more_options),
                      tint = affBadgeColors.contentColor,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
                DropdownMenu(
                  expanded = showOverflowMenu,
                  onDismissRequest = { showOverflowMenu = false },
                ) {
                  DropdownMenuItem(
                    text = {
                      Text(if (note.isFavourite) "Remove Favourite" else "Add to Favourites")
                    },
                    onClick = {
                      showOverflowMenu = false
                      onToggleFavourite()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Share") },
                    onClick = {
                      showOverflowMenu = false
                      onShareClick()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                      showOverflowMenu = false
                      onDeleteClick()
                    },
                  )
                }
              }
            }

            val quoteText = note.content.ifBlank { note.title }.ifBlank { "Saved Affirmation" }
            val isRainbow = isRainbowPopColor(note.textColorArgb)
            val quoteColor =
              when {
                isRainbow -> Color.Unspecified
                note.textColorArgb != null -> Color(note.textColorArgb)
                coverAvgArgb != null ->
                  if (isDarkAffSurface) Color(CoverContrastHelper.LIGHT_INK_ARGB)
                  else Color(CoverContrastHelper.DARK_INK_ARGB)
                else -> MaterialTheme.colorScheme.onPrimaryContainer
              }
            val quoteStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = appFontWeight)
            if (isRainbow) {
              Text(
                text =
                  TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                    text = quoteText,
                    isDarkBackground = isDarkAffSurface,
                  ),
                style = quoteStyle,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().testTag("home_grid_affirmation_preview_${note.id}"),
              )
            } else {
              Text(
                text = quoteText,
                style = quoteStyle,
                color = quoteColor,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().testTag("home_grid_affirmation_preview_${note.id}"),
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Affirmation • $formattedDate",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).testTag("note_card_date_${note.id}"),
      )
      if (note.isFavourite) {
        Icon(
          imageVector = Icons.Rounded.Star,
          contentDescription = "Favourite affirmation",
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

@Composable
private fun HomeJournalOverflowMenu(
  journal: JournalEntity,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  onToggleFavourite: () -> Unit,
  onRename: () -> Unit,
  onChangeCover: () -> Unit,
  onChangeSpineColor: () -> Unit,
  onRandomizeSpineColor: () -> Unit,
  onDelete: () -> Unit,
  onToggleLock: (() -> Unit)? = null,
  compactTrigger: Boolean = false,
) {
  Box {
    IconButton(
      onClick = { onExpandedChange(true) },
      modifier =
        (if (compactTrigger) Modifier.size(32.dp) else Modifier.minimumInteractiveComponentSize())
          .testTag("home_journal_more_${journal.id}"),
    ) {
      Icon(
        imageVector = Icons.Rounded.MoreVert,
        contentDescription = stringResource(R.string.action_more_options),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (compactTrigger) Modifier.size(16.dp) else Modifier,
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { onExpandedChange(false) },
      modifier = Modifier.testTag("home_journal_menu_${journal.id}"),
    ) {
      DropdownMenuItem(
        text = { Text(if (journal.isFavourite) "Remove Favourite" else "Add to Favourites") },
        leadingIcon = {
          Icon(
            imageVector = if (journal.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = null,
            tint =
              if (journal.isFavourite) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        onClick = {
          onExpandedChange(false)
          onToggleFavourite()
        },
        modifier = Modifier.testTag("home_journal_menu_favourite_${journal.id}"),
      )
      if (!journal.isProtected) {
        DropdownMenuItem(
          text = { Text("Edit name") },
          leadingIcon = { Icon(imageVector = Icons.Outlined.Edit, contentDescription = null) },
          onClick = {
            onExpandedChange(false)
            onRename()
          },
          modifier = Modifier.testTag("home_journal_menu_rename_${journal.id}"),
        )
        DropdownMenuItem(
          text = {
            Text(if (journal.coverImagePath.isNullOrBlank()) "Add Cover" else "Replace Cover")
          },
          leadingIcon = { Icon(imageVector = Icons.Outlined.Image, contentDescription = null) },
          onClick = {
            onExpandedChange(false)
            onChangeCover()
          },
          modifier = Modifier.testTag("home_journal_menu_cover_${journal.id}"),
        )
      }
      DropdownMenuItem(
        text = { Text("Accent Colour") },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Palette, contentDescription = null) },
        onClick = {
          onExpandedChange(false)
          onChangeSpineColor()
        },
        modifier = Modifier.testTag("home_journal_menu_spine_color_${journal.id}"),
      )
      DropdownMenuItem(
        text = { Text("Randomize") },
        leadingIcon = { Icon(imageVector = Icons.Rounded.Shuffle, contentDescription = null) },
        onClick = {
          onExpandedChange(false)
          onRandomizeSpineColor()
        },
        modifier = Modifier.testTag("home_journal_menu_randomize_${journal.id}"),
      )
      if (onToggleLock != null) {
        DropdownMenuItem(
          text = { Text(if (journal.isProtected) "Unlock / Manage lock" else "Lock journal") },
          leadingIcon = { Icon(imageVector = Icons.Rounded.Lock, contentDescription = null) },
          onClick = {
            onExpandedChange(false)
            onToggleLock()
          },
          modifier = Modifier.testTag("home_journal_menu_lock_${journal.id}"),
        )
      }
      DropdownMenuItem(
        text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        onClick = {
          onExpandedChange(false)
          onDelete()
        },
        modifier = Modifier.testTag("home_journal_menu_delete_${journal.id}"),
      )
    }
  }
}
