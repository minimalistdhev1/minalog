package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InspirationCategory
import com.example.data.local.NoteEntity
import com.example.ui.util.NoteShareHelper
import com.example.ui.util.ShareResult
import com.example.data.preferences.AffirmationScheduleConfig
import com.example.ui.components.AffirmationSchedulePanel
import com.example.ui.components.CoverContrastHelper
import com.example.ui.components.CoverContrastPromptDialog
import com.example.ui.components.MiniMsCoverLibraryDialog
import com.example.ui.viewmodel.AffirmationsUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AffirmationsScreen(
  uiState: AffirmationsUiState,
  onNoteClick: (Long) -> Unit,
  onCreateAffirmationClick: () -> Unit,
  onSelectDailyAffirmation: (NoteEntity) -> Unit,
  onToggleFavourite: (NoteEntity) -> Unit,
  onDeleteAffirmation: (NoteEntity) -> Unit,
  onUndoDelete: (Long?) -> Unit = {},
  onGenerateRandomAffirmation: () -> Unit,
  onSelectInspirationCategory: (InspirationCategory) -> Unit = {},
  onSaveRandomSuggestion: (setAsDaily: Boolean) -> Unit,
  onDismissRandomSuggestion: () -> Unit,
  onNavigateBack: () -> Unit,
  onStatusMessageDismissed: () -> Unit = {},
  onErrorDismissed: () -> Unit = {},
  onUpdateScheduleConfig: (AffirmationScheduleConfig) -> Unit = {},
  onShuffleScheduleNow: () -> Unit = {},
  onUpdateAffirmationCover: (Long, String?) -> Unit = { _, _ -> },
  onUpdateAffirmationTextColor: (Long, Int?) -> Unit = { _, _ -> },
  savedCustomTextColors: List<Int> = emptyList(),
  onSaveCustomTextColor: (Int) -> Unit = {},
  onRemoveCustomTextColor: (Int) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var pendingDeleteNote by remember { mutableStateOf<NoteEntity?>(null) }
  var coverTargetNote by remember { mutableStateOf<NoteEntity?>(null) }
  var textColorTargetNote by remember { mutableStateOf<NoteEntity?>(null) }
  var pendingContrastAdjustment by remember { mutableStateOf<Pair<Long, Int>?>(null) }

  val activeUndoEvent = uiState.activeUndoEvent
  LaunchedEffect(activeUndoEvent?.token) {
    val event = activeUndoEvent
    if (event != null) {
      snackbarHostState.currentSnackbarData?.dismiss()
      val res =
        snackbarHostState.showSnackbar(
          message = "Note deleted",
          actionLabel = "Undo",
          duration = SnackbarDuration.Indefinite,
        )
      if (res == SnackbarResult.ActionPerformed) {
        onUndoDelete(event.token)
      }
    } else {
      snackbarHostState.currentSnackbarData?.dismiss()
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (msg != null && activeUndoEvent == null) {
      snackbarHostState.showSnackbar(msg)
      onStatusMessageDismissed()
    }
  }

  LaunchedEffect(uiState.errorMessage) {
    val msg = uiState.errorMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onErrorDismissed()
    }
  }

  pendingDeleteNote?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteNote = null },
      title = { Text("Delete affirmation?") },
      text = { Text("This affirmation will be removed. You can undo within 5 seconds.") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteAffirmation(target)
            pendingDeleteNote = null
          },
          modifier = Modifier.testTag("confirm_delete_affirmation_button"),
        ) {
          Text(
            text = stringResource(R.string.action_confirm_delete),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteNote = null }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }

  coverTargetNote?.let { target ->
    MiniMsCoverLibraryDialog(
      targetTitle = target.title.ifBlank { "Affirmation" },
      currentCoverPath = target.wallpaperPath,
      onApplyCover = { cover ->
        coverTargetNote = null
        onUpdateAffirmationCover(target.id, cover.assetUri)
        scope.launch {
          val analysis =
            CoverContrastHelper.analyzeCoverPath(
              context = context,
              coverPath = cover.assetUri,
              currentTextColorArgb = target.textColorArgb ?: CoverContrastHelper.DARK_INK_ARGB,
            )
          if (analysis?.needsAdjustment == true) {
            pendingContrastAdjustment = target.id to analysis.recommendedTextColorArgb
          }
        }
      },
      onDismiss = { coverTargetNote = null },
    )
  }

  pendingContrastAdjustment?.let { (noteId, recommendedArgb) ->
    CoverContrastPromptDialog(
      recommendedColorArgb = recommendedArgb,
      onAccept = {
        pendingContrastAdjustment = null
        textColorTargetNote = uiState.affirmations.firstOrNull { it.id == noteId }
      },
      onDecline = { pendingContrastAdjustment = null },
    )
  }

  textColorTargetNote?.let { target ->
    com.example.ui.components.TextColorCustomizerDialog(
      title = "Adjust Text Colour",
      currentTextColorArgb = target.textColorArgb,
      coverPath = target.wallpaperPath,
      previewText = target.content.ifBlank { target.title },
      savedCustomColors = savedCustomTextColors,
      onApplyColor = { chosen ->
        textColorTargetNote = null
        onUpdateAffirmationTextColor(target.id, chosen)
      },
      onSaveCustomColor = onSaveCustomTextColor,
      onRemoveCustomColor = onRemoveCustomTextColor,
      onDismiss = { textColorTargetNote = null },
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ),
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("affirmations_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
            )
          }
        },
        title = {
          Text(
            text = stringResource(R.string.nav_affirmations),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        actions = {
          TextButton(
            onClick = onGenerateRandomAffirmation,
            modifier = Modifier.testTag("generate_random_affirmation_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Shuffle,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Inspire me")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = onCreateAffirmationClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("new_affirmation_fab"),
      ) {
        Icon(imageVector = Icons.Rounded.Add, contentDescription = "Write affirmation")
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("affirmations_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "affirmations_subtitle") {
          Text(
            text = "Words you choose to keep in view",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        item(key = "affirmation_schedule_panel") {
          AffirmationSchedulePanel(
            config = uiState.scheduleConfig,
            affirmations = uiState.affirmations,
            activeAffirmationId = uiState.selectedAffirmationId,
            activeSubtitle = uiState.scheduleSubtitle,
            onUpdateConfig = onUpdateScheduleConfig,
            onShuffleNow = onShuffleScheduleNow,
          )
        }

        if (uiState.selectedAffirmation != null) {
          item(key = "affirmation_spotlight_cover_action") {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { coverTargetNote = uiState.selectedAffirmation },
                modifier = Modifier.testTag("affirmation_pick_cover_button"),
              ) {
                Text(
                  if (uiState.selectedAffirmation.wallpaperPath.isNullOrBlank())
                    "Add cover to active affirmation"
                  else "Change active affirmation cover"
                )
              }
              OutlinedButton(
                onClick = { textColorTargetNote = uiState.selectedAffirmation },
                modifier = Modifier.testTag("affirmation_adjust_text_color_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Palette,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Adjust text colour")
              }
            }
          }
        }

        val spotlight = uiState.selectedAffirmation
        item(key = "affirmation_spotlight") {
          val spotlightDarkBg = MaterialTheme.colorScheme.primaryContainer.luminance() < 0.45f
          val spotlightQuote =
            spotlight?.let { it.content.ifBlank { it.title } }?.takeIf { it.isNotBlank() }
              ?: stringResource(R.string.widget_default_affirmation)
          val spotlightExplicit = spotlight?.textColorArgb
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("selected_daily_affirmation_spotlight"),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.Spa,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "CURRENT DAILY AFFIRMATION",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
              Spacer(modifier = Modifier.height(14.dp))
              if (com.example.ui.components.isRainbowPopColor(spotlightExplicit)) {
                Text(
                  text =
                    com.example.ui.components.TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
                      text = spotlightQuote,
                      isDarkBackground = spotlightDarkBg,
                    ),
                  style = MaterialTheme.typography.headlineSmall,
                  textAlign = TextAlign.Center,
                )
              } else {
                Text(
                  text = spotlightQuote,
                  style = MaterialTheme.typography.headlineSmall,
                  color =
                    spotlightExplicit?.let { Color(it) }
                      ?: MaterialTheme.colorScheme.onPrimaryContainer,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }

        if (uiState.randomSuggestion != null) {
          item(key = "random_suggestion") {
            val isMotivational =
              uiState.randomSuggestionCategory == InspirationCategory.MOTIVATIONAL_NOTES
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.secondaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("random_affirmation_card"),
            ) {
              Column(modifier = Modifier.padding(18.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = uiState.randomSuggestionCategory.badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.testTag("inspiration_category_badge"),
                  )
                  TextButton(
                    onClick = onGenerateRandomAffirmation,
                    modifier = Modifier.testTag("shuffle_another_inspiration_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Shuffle,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Another")
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilterChip(
                    selected =
                      uiState.selectedInspirationCategory == InspirationCategory.AFFIRMATIONS,
                    onClick = { onSelectInspirationCategory(InspirationCategory.AFFIRMATIONS) },
                    label = { Text(InspirationCategory.AFFIRMATIONS.label) },
                    modifier = Modifier.testTag("inspiration_category_affirmations"),
                  )
                  FilterChip(
                    selected =
                      uiState.selectedInspirationCategory ==
                        InspirationCategory.MOTIVATIONAL_NOTES,
                    onClick = {
                      onSelectInspirationCategory(InspirationCategory.MOTIVATIONAL_NOTES)
                    },
                    label = { Text(InspirationCategory.MOTIVATIONAL_NOTES.label) },
                    modifier = Modifier.testTag("inspiration_category_motivational"),
                  )
                }

                val topicCategoryTitle = uiState.randomSuggestionCategoryTitle
                if (!isMotivational && !topicCategoryTitle.isNullOrBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f),
                  ) {
                    Text(
                      text = topicCategoryTitle,
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier =
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                          .testTag("inspiration_topic_category"),
                    )
                  }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = uiState.randomSuggestion,
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.testTag("random_suggestion_text"),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (isMotivational) {
                    Button(
                      onClick = { onSaveRandomSuggestion(false) },
                      modifier = Modifier.testTag("save_random_button"),
                    ) {
                      Text("Save as Note")
                    }
                    OutlinedButton(
                      onClick = { onSaveRandomSuggestion(true) },
                      modifier = Modifier.testTag("save_random_as_daily_button"),
                    ) {
                      Text("Set Daily")
                    }
                  } else {
                    Button(
                      onClick = { onSaveRandomSuggestion(true) },
                      modifier = Modifier.testTag("save_random_as_daily_button"),
                    ) {
                      Text("Save & Set Daily")
                    }
                    OutlinedButton(
                      onClick = { onSaveRandomSuggestion(false) },
                      modifier = Modifier.testTag("save_random_button"),
                    ) {
                      Text("Save")
                    }
                  }
                  TextButton(onClick = onDismissRandomSuggestion) { Text("Dismiss") }
                }
              }
            }
          }
        }

        if (uiState.affirmations.isEmpty()) {
          item(key = "affirmations_empty") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "No personal affirmations yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "Tap + to write your own affirmation, or use Inspire me for affirmations and motivational notes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        } else {
          items(items = uiState.affirmations, key = { it.id }) { note ->
            val isSelectedDaily = note.id == uiState.selectedAffirmationId
            AffirmationManageCard(
              note = note,
              isSelectedDaily = isSelectedDaily,
              onClick = { onNoteClick(note.id) },
              onSelectDaily = { onSelectDailyAffirmation(note) },
              onToggleFavourite = { onToggleFavourite(note) },
              onShareClick = {
                when (NoteShareHelper.shareNote(context, note.title, note.content)) {
                  ShareResult.Success -> Unit
                  ShareResult.EmptyNote -> {
                    scope.launch {
                      snackbarHostState.showSnackbar("Write an affirmation before sharing.")
                    }
                  }
                  ShareResult.NoShareAppAvailable -> {
                    scope.launch {
                      snackbarHostState.showSnackbar("No compatible sharing app is available.")
                    }
                  }
                }
              },
              onDeleteClick = { pendingDeleteNote = note },
              onAdjustTextColorClick = { textColorTargetNote = note },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AffirmationManageCard(
  note: NoteEntity,
  isSelectedDaily: Boolean,
  onClick: () -> Unit,
  onSelectDaily: () -> Unit,
  onToggleFavourite: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onAdjustTextColorClick: () -> Unit = {},
) {
  val cardContainerColor =
    if (isSelectedDaily) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerLow
  val cardDarkBg = cardContainerColor.luminance() < 0.45f
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = cardContainerColor,
    border =
      BorderStroke(
        width = if (isSelectedDaily) 1.5.dp else 1.dp,
        color =
          if (isSelectedDaily) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier =
      Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("affirmation_card_${note.id}"),
  ) {
    Column(modifier = Modifier.padding(start = 18.dp, top = 16.dp, end = 10.dp, bottom = 10.dp)) {
      if (note.title.isNotBlank()) {
        Text(
          text = note.title,
          style = MaterialTheme.typography.labelLarge,
          color =
            if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
      }

      val quoteText = note.content.ifBlank { note.title }
      val noteTextArgb = note.textColorArgb
      if (com.example.ui.components.isRainbowPopColor(noteTextArgb)) {
        Text(
          text =
            com.example.ui.components.TextColorPaletteCatalog.buildRainbowPopAnnotatedString(
              text = quoteText,
              isDarkBackground = cardDarkBg,
            ),
          style = MaterialTheme.typography.titleLarge,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(end = 8.dp),
        )
      } else {
        Text(
          text = quoteText,
          style = MaterialTheme.typography.titleLarge,
          color =
            noteTextArgb?.let { Color(it) }
              ?: if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurface,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(end = 8.dp),
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = onSelectDaily,
          modifier = Modifier.testTag("set_daily_button_${note.id}"),
        ) {
          Icon(
            imageVector =
              if (isSelectedDaily) Icons.Rounded.CheckCircle
              else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint =
              if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isSelectedDaily) "Current Daily" else "Set as Daily",
            style = MaterialTheme.typography.labelLarge,
            color =
              if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.primary,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onAdjustTextColorClick,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("affirmation_color_${note.id}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Palette,
              contentDescription = "Adjust text colour",
              tint =
                if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onShareClick,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("affirmation_share_${note.id}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Share,
              contentDescription = stringResource(R.string.action_share),
              tint =
                if (isSelectedDaily) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onToggleFavourite,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("affirmation_fav_${note.id}"),
          ) {
            Icon(
              imageVector = if (note.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
              contentDescription = stringResource(R.string.action_favourite),
              tint =
                if (note.isFavourite) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onDeleteClick,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("affirmation_delete_${note.id}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Delete,
              contentDescription = stringResource(R.string.action_delete),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
