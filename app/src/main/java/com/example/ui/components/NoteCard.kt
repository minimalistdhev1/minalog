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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.NoteEntity
import com.example.ui.util.HomeDateFormatter
import com.example.ui.util.LocalImageStorageHelper

@Composable
fun NoteCard(
  note: NoteEntity,
  onClick: () -> Unit,
  onToggleFavourite: () -> Unit,
  onShareClick: () -> Unit = {},
  onDeleteClick: () -> Unit = {},
  isLockedPreview: Boolean = note.isProtected,
  onWallpaperClick: (() -> Unit)? = null,
  onToggleLockClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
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
            maxDimPx = 240,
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

  val hasWallpaper = wallpaperBitmap != null
  val isDarkUnlockedWallpaper =
    !isLockedPreview &&
      wallpaperAvgArgb != null &&
      LocalImageStorageHelper.relativeLuminanceOfArgb(wallpaperAvgArgb!!) < 0.45f
  val primaryTextColor =
    if (!isLockedPreview && hasWallpaper) {
      if (isDarkUnlockedWallpaper) Color(CoverContrastHelper.LIGHT_INK_ARGB)
      else Color(CoverContrastHelper.DARK_INK_ARGB)
    } else {
      MaterialTheme.colorScheme.onSurface
    }
  val secondaryTextColor =
    if (!isLockedPreview && hasWallpaper) {
      primaryTextColor.copy(alpha = 0.84f)
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("note_card_${note.id}"),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      val bmp = wallpaperBitmap
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription =
            if (isLockedPreview) "Protected note wallpaper preview" else "Note wallpaper",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.matchParentSize()
              .clip(MaterialTheme.shapes.medium)
              .testTag("note_list_wallpaper_image_${note.id}"),
        )
        if (isLockedPreview) {
          Box(
            modifier =
              Modifier.matchParentSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.52f))
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 6.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MiniatureDiaryBookCover(
          spineColor =
            if (!isLockedPreview && note.isDailyAffirmation) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
          coverBackground =
            if (!isLockedPreview && note.isDailyAffirmation)
              MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.size(width = 52.dp, height = 70.dp),
          spineWidth = 9.dp,
        ) {
          Icon(
            imageVector =
              when {
                isLockedPreview -> Icons.Rounded.Lock
                note.isDailyAffirmation -> Icons.Rounded.Spa
                else -> Icons.Outlined.Description
              },
            contentDescription = null,
            tint =
              if (!isLockedPreview && note.isDailyAffirmation)
                MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp),
          )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(top = 4.dp, end = 8.dp)) {
            if (isLockedPreview) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                  border =
                    BorderStroke(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    ),
                  modifier = Modifier.size(28.dp).testTag("note_lock_badge_${note.id}"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Rounded.Lock,
                      contentDescription = "Protected note",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
                Text(
                  text = stringResource(R.string.protected_note_label),
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            } else if (note.title.isNotBlank()) {
              Text(
                text = note.title,
                style = MaterialTheme.typography.titleLarge,
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            } else {
              Text(
                text = "Untitled note",
                style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                color = secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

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
                  else secondaryTextColor,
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
                  tint = secondaryTextColor,
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                modifier = Modifier.testTag("note_card_menu_${note.id}"),
              ) {
                if (!isLockedPreview && !note.isProtected) {
                  DropdownMenuItem(
                    text = { Text("Share") },
                    leadingIcon = {
                      Icon(imageVector = Icons.Outlined.Share, contentDescription = null)
                    },
                    onClick = {
                      showOverflowMenu = false
                      onShareClick()
                    },
                    modifier = Modifier.testTag("note_card_menu_share_${note.id}"),
                  )
                  if (onWallpaperClick != null && !note.isDailyAffirmation) {
                    DropdownMenuItem(
                      text = {
                        Text(
                          if (note.wallpaperPath == null) "Add Wallpaper"
                          else "Replace Wallpaper"
                        )
                      },
                      leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Image, contentDescription = null)
                      },
                      onClick = {
                        showOverflowMenu = false
                        onWallpaperClick()
                      },
                      modifier = Modifier.testTag("note_card_menu_wallpaper_${note.id}"),
                    )
                  }
                }
                if (onToggleLockClick != null && !note.isDailyAffirmation) {
                  DropdownMenuItem(
                    text = { Text(if (note.isProtected) "Unlock / Manage lock" else "Lock note") },
                    leadingIcon = {
                      Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                    },
                    onClick = {
                      showOverflowMenu = false
                      onToggleLockClick()
                    },
                    modifier = Modifier.testTag("note_card_menu_lock_${note.id}"),
                  )
                }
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

        if (isLockedPreview) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier.padding(end = 12.dp).testTag("note_list_protected_overlay_${note.id}"),
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
              border =
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            ) {
              Text(
                text = "PROTECTED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                  Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("note_protected_label_${note.id}"),
              )
            }
            Text(
              text = if (hasWallpaper) "Tap to unlock note & wallpaper" else "Tap to unlock",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else if (note.content.isNotBlank()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = note.content,
            style = MaterialTheme.typography.bodyMedium,
            color = secondaryTextColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 12.dp),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = formattedDate,
            style = MaterialTheme.typography.labelSmall,
            color = secondaryTextColor,
            modifier = Modifier.testTag("note_card_date_${note.id}"),
          )

          Surface(
            shape = MaterialTheme.shapes.small,
            color =
              if (!isLockedPreview && note.isDailyAffirmation)
                MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector =
                  if (!isLockedPreview && note.isDailyAffirmation) Icons.Rounded.Spa
                  else Icons.Outlined.Description,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint =
                  if (!isLockedPreview && note.isDailyAffirmation)
                    MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text =
                  if (!isLockedPreview && note.isDailyAffirmation) "Affirmation" else "Note",
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (!isLockedPreview && note.isDailyAffirmation)
                    MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        }
      }
    }
  }
}
