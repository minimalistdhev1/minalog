package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NoteEntity
import com.example.ui.theme.LocalAppFontWeight
import com.example.ui.util.LocalImageStorageHelper

/**
 * Collapsible Daily Affirmation header card (Layout A) shown at the top of Home.
 * Supports curated/local cover artwork without unwanted whitish overlays, contrast-safe text,
 * favourite, shuffle, collapse/expand, and overflow actions.
 */
@Composable
fun CollapsibleAffirmationHeader(
  affirmation: NoteEntity?,
  subtitle: String,
  collapsed: Boolean,
  headerCoverPath: String?,
  headerTextColorArgb: Int?,
  onToggleCollapse: () -> Unit,
  onToggleFavourite: (NoteEntity) -> Unit,
  onShuffle: () -> Unit,
  onOpenAffirmation: (NoteEntity) -> Unit,
  onOpenAffirmationsScreen: () -> Unit,
  onPickCover: () -> Unit,
  onRemoveCover: () -> Unit,
  onAdjustTextColor: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val effectiveCover = affirmation?.wallpaperPath?.takeIf { it.isNotBlank() } ?: headerCoverPath
  var menuExpanded by remember { mutableStateOf(false) }

  var isHeaderCoverDark by remember(effectiveCover) { mutableStateOf<Boolean?>(null) }
  LaunchedEffect(effectiveCover) {
    isHeaderCoverDark =
      if (effectiveCover.isNullOrBlank()) null
      else {
        CoverContrastHelper.analyzeCoverPath(
          context = context.applicationContext,
          coverPath = effectiveCover,
          currentTextColorArgb = CoverContrastHelper.DARK_INK_ARGB,
        )?.isDarkBackground
      }
  }
  val cardBg =
    if (effectiveCover != null) Color.Transparent
    else MaterialTheme.colorScheme.primaryContainer
  val isDarkHeaderSurface =
    isHeaderCoverDark ?: (MaterialTheme.colorScheme.primaryContainer.luminance() < 0.45f)

  val explicitColor = affirmation?.textColorArgb ?: headerTextColorArgb
  val isRainbowPop = isRainbowPopColor(explicitColor)
  val defaultFg =
    if (effectiveCover != null) {
      if (isDarkHeaderSurface) Color(CoverContrastHelper.LIGHT_INK_ARGB)
      else Color(CoverContrastHelper.DARK_INK_ARGB)
    } else {
      MaterialTheme.colorScheme.onPrimaryContainer
    }
  val fgColor =
    remember(effectiveCover, explicitColor, defaultFg) {
      when {
        isRainbowPop -> defaultFg
        explicitColor != null -> Color(explicitColor)
        effectiveCover != null ->
          CoverContrastHelper.recommendedColorFor(context, effectiveCover, defaultFg)
        else -> defaultFg
      }
    }
  val subFgColor = fgColor.copy(alpha = 0.80f)
  val displayText =
    affirmation?.content?.ifBlank { affirmation.title }
      ?: "Tap to add your first daily affirmation."

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .testTag("collapsible_affirmation_header"),
    shape = RoundedCornerShape(18.dp),
    color = cardBg,
    border =
      if (effectiveCover == null) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
      } else null,
    tonalElevation = if (effectiveCover == null) 2.dp else 0.dp,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      if (!effectiveCover.isNullOrBlank()) {
        var coverBitmap by remember(effectiveCover) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(effectiveCover) {
          coverBitmap =
            LocalImageStorageHelper.loadImageBitmap(
              path = effectiveCover,
              maxDimPx = LocalImageStorageHelper.PREVIEW_MAX_DIM_PX,
              context = context,
            )
        }
        coverBitmap?.let { bmp ->
          Image(
            bitmap = bmp,
            contentDescription = "Affirmation card cover artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
        }
      }

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clickable {
              if (affirmation != null) onOpenAffirmation(affirmation) else onOpenAffirmationsScreen()
            }
            .padding(
              start = 14.dp,
              end = 6.dp,
              top = if (collapsed) 2.dp else 4.dp,
              bottom = if (collapsed) 2.dp else 4.dp,
            ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "YOUR DAILY AFFIRMATION",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = subFgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onToggleCollapse,
            modifier = Modifier.testTag("affirmation_header_collapse_button"),
          ) {
            Icon(
              imageVector =
                if (collapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
              contentDescription = if (collapsed) "Expand daily affirmation" else "Collapse daily affirmation",
              tint = fgColor,
            )
          }
        }

        AnimatedVisibility(
          visible = !collapsed,
          enter = expandVertically(),
          exit = shrinkVertically(),
        ) {
          val quoteWeight = LocalAppFontWeight.current.toComposeFontWeight()
          val quoteStyle =
            MaterialTheme.typography.titleLarge.copy(
              fontWeight = quoteWeight,
              lineHeight = MaterialTheme.typography.titleLarge.lineHeight * 0.92f,
            )
          Column(modifier = Modifier.fillMaxWidth()) {
            if (isRainbowPop) {
              Text(
                text =
                  TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                    text = displayText,
                    isDarkBackground = isDarkHeaderSurface,
                  ),
                style = quoteStyle,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp).testTag("affirmation_header_quote"),
              )
            } else {
              Text(
                text = displayText,
                style = quoteStyle,
                color = fgColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp).testTag("affirmation_header_quote"),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subFgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                  Modifier.weight(1f)
                    .padding(end = 4.dp)
                    .testTag("affirmation_header_subtitle"),
              )

              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { if (affirmation != null) onToggleFavourite(affirmation) },
                  enabled = affirmation != null,
                  modifier = Modifier.testTag("affirmation_header_favourite_button"),
                ) {
                  Icon(
                    imageVector =
                      if (affirmation?.isFavourite == true) Icons.Filled.Favorite
                      else Icons.Outlined.FavoriteBorder,
                    contentDescription =
                      if (affirmation?.isFavourite == true) "Remove affirmation from favourites"
                      else "Add affirmation to favourites",
                    tint = fgColor,
                    modifier = Modifier.size(20.dp),
                  )
                }

                IconButton(
                  onClick = onShuffle,
                  modifier = Modifier.testTag("affirmation_header_shuffle_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Shuffle affirmation",
                    tint = fgColor,
                    modifier = Modifier.size(20.dp),
                  )
                }

                Box {
                  IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("affirmation_header_more_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.MoreHoriz,
                      contentDescription = "Affirmation options",
                      tint = fgColor,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                DropdownMenu(
                  expanded = menuExpanded,
                  onDismissRequest = { menuExpanded = false },
                ) {
                  DropdownMenuItem(
                    text = { Text("Manage schedule & rotation") },
                    onClick = {
                      menuExpanded = false
                      onOpenAffirmationsScreen()
                    },
                    modifier = Modifier.testTag("open_affirmations_menu_item"),
                  )
                  if (affirmation != null) {
                    DropdownMenuItem(
                      text = { Text("Edit affirmation") },
                      onClick = {
                        menuExpanded = false
                        onOpenAffirmation(affirmation)
                      },
                    )
                  }
                  DropdownMenuItem(
                    text = { Text("Adjust text colour") },
                    onClick = {
                      menuExpanded = false
                      onAdjustTextColor()
                    },
                    modifier = Modifier.testTag("affirmation_header_text_color_menu_item"),
                  )
                  DropdownMenuItem(
                    text = { Text("Choose cover background") },
                    onClick = {
                      menuExpanded = false
                      onPickCover()
                    },
                    modifier = Modifier.testTag("affirmation_header_pick_cover_menu_item"),
                  )
                  if (!effectiveCover.isNullOrBlank()) {
                    DropdownMenuItem(
                      text = { Text("Remove cover background") },
                      onClick = {
                        menuExpanded = false
                        onRemoveCover()
                      },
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
}
