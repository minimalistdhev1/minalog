package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.audio.AudioStorageHelper
import com.example.audio.PlaybackSnapshot
import com.example.audio.PlaybackState
import com.example.audio.RecorderSnapshot
import com.example.audio.RecordingState
import com.example.data.repository.AudioAttachmentDisplayModel

class AudioPermissionRequestController(
  val requestAudioPermission: () -> Unit,
)

@Composable
fun rememberAudioPermissionController(
  onGranted: () -> Unit,
  onDenied: (permanentlyDenied: Boolean) -> Unit = {},
): AudioPermissionRequestController {
  val context = LocalContext.current
  val activity = context as? Activity
  val currentOnGranted by rememberUpdatedState(onGranted)
  val currentOnDenied by rememberUpdatedState(onDenied)
  var showRationaleDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }

  val launcher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      if (granted) {
        currentOnGranted()
      } else {
        val shouldShowRationale =
          activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(
              activity,
              Manifest.permission.RECORD_AUDIO,
            )
        if (!shouldShowRationale && activity != null) {
          showSettingsDialog = true
          currentOnDenied(true)
        } else {
          currentOnDenied(false)
        }
      }
    }

  if (showRationaleDialog) {
    AlertDialog(
      onDismissRequest = {
        showRationaleDialog = false
        currentOnDenied(false)
      },
      title = { Text(stringResource(R.string.audio_permission_rationale_title)) },
      text = { Text(stringResource(R.string.audio_permission_rationale_body)) },
      confirmButton = {
        Button(
          onClick = {
            showRationaleDialog = false
            launcher.launch(Manifest.permission.RECORD_AUDIO)
          },
          modifier = Modifier.testTag("audio_permission_continue_button"),
        ) {
          Text("Allow Microphone")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showRationaleDialog = false
            currentOnDenied(false)
          },
          modifier = Modifier.testTag("audio_permission_cancel_button"),
        ) {
          Text("Not Now")
        }
      },
    )
  }

  if (showSettingsDialog) {
    AlertDialog(
      onDismissRequest = { showSettingsDialog = false },
      title = { Text(stringResource(R.string.audio_permission_rationale_title)) },
      text = {
        Text(
          "Microphone permission is turned off. Open app settings to allow audio recording on your device."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showSettingsDialog = false
            val intent =
              Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              }
            runCatching { context.startActivity(intent) }
          },
          modifier = Modifier.testTag("audio_permission_settings_button"),
        ) {
          Text("Open Settings")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSettingsDialog = false }) { Text("Cancel") }
      },
    )
  }

  return remember(context, launcher) {
    AudioPermissionRequestController(
      requestAudioPermission = {
        val granted =
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
          currentOnGranted()
        } else if (
          activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(
              activity,
              Manifest.permission.RECORD_AUDIO,
            )
        ) {
          showRationaleDialog = true
        } else {
          launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
      }
    )
  }
}

@Composable
fun AudioRecordingDialog(
  title: String,
  snapshot: RecorderSnapshot,
  onStart: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onStopAndSave: () -> Unit,
  onConfirmCancel: () -> Unit,
) {
  var showDiscardConfirm by remember { mutableStateOf(false) }

  val hasActiveRecording =
    snapshot.state == RecordingState.RECORDING || snapshot.state == RecordingState.PAUSED

  val attemptCancel = {
    if (hasActiveRecording) {
      showDiscardConfirm = true
    } else if (snapshot.state != RecordingState.SAVING) {
      onConfirmCancel()
    }
  }

  if (showDiscardConfirm) {
    AlertDialog(
      onDismissRequest = { showDiscardConfirm = false },
      title = { Text(stringResource(R.string.audio_discard_title)) },
      text = { Text(stringResource(R.string.audio_discard_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            showDiscardConfirm = false
            onConfirmCancel()
          },
          modifier = Modifier.testTag("audio_discard_confirm_button"),
        ) {
          Text("Discard", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        Button(
          onClick = { showDiscardConfirm = false },
          modifier = Modifier.testTag("audio_discard_keep_button"),
        ) {
          Text("Keep Recording")
        }
      },
    )
  }

  val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
  val pulseAlpha by
    pulseTransition.animateFloat(
      initialValue = 1f,
      targetValue = 0.25f,
      animationSpec =
        infiniteRepeatable(animation = tween(650), repeatMode = RepeatMode.Reverse),
      label = "rec_dot_alpha",
    )

  val statusLabel =
    when (snapshot.state) {
      RecordingState.IDLE -> "Ready"
      RecordingState.RECORDING -> "Recording"
      RecordingState.PAUSED -> "Paused"
      RecordingState.SAVING -> "Saving…"
      RecordingState.SAVED -> "Saved"
      RecordingState.ERROR -> "Error"
    }
  val statusColor by
    animateColorAsState(
      targetValue =
        when (snapshot.state) {
          RecordingState.RECORDING -> MaterialTheme.colorScheme.error
          RecordingState.PAUSED -> MaterialTheme.colorScheme.tertiary
          RecordingState.ERROR -> MaterialTheme.colorScheme.error
          else -> MaterialTheme.colorScheme.primary
        },
      label = "rec_status_color",
    )

  AlertDialog(
    onDismissRequest = attemptCancel,
    title = {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
          shape = MaterialTheme.shapes.small,
          color = statusColor.copy(alpha = 0.14f),
          modifier = Modifier.testTag("audio_recorder_status_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(8.dp)
                  .clip(CircleShape)
                  .alpha(if (snapshot.state == RecordingState.RECORDING) pulseAlpha else 1f)
                  .background(statusColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.labelMedium,
              color = statusColor,
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(vertical = 20.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector =
                if (snapshot.state == RecordingState.RECORDING) Icons.Rounded.GraphicEq
                else Icons.Rounded.Mic,
              contentDescription = null,
              tint = statusColor,
              modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = AudioStorageHelper.formatDurationMs(snapshot.elapsedMs),
              style =
                MaterialTheme.typography.headlineMedium.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontFeatureSettings = "tnum",
                ),
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("audio_recorder_timer"),
            )
          }
        }

        if (snapshot.errorMessage != null) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = snapshot.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("audio_recorder_error_text"),
          )
        }

        if (snapshot.state == RecordingState.RECORDING && !snapshot.canPauseResume) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Pause requires Android 7.0 or newer.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (snapshot.state) {
          RecordingState.IDLE,
          RecordingState.ERROR -> {
            Button(
              onClick = onStart,
              modifier =
                Modifier.fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("audio_recorder_start_button"),
            ) {
              Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(if (snapshot.state == RecordingState.ERROR) "Try Again" else "Start Recording")
            }
          }
          RecordingState.RECORDING -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onPause,
                enabled = snapshot.canPauseResume,
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("audio_recorder_pause_button"),
              ) {
                Icon(imageVector = Icons.Rounded.Pause, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pause")
              }
              Button(
                onClick = onStopAndSave,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                  ),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("audio_recorder_stop_save_button"),
              ) {
                Icon(imageVector = Icons.Rounded.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop & Save")
              }
            }
          }
          RecordingState.PAUSED -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onResume,
                enabled = snapshot.canPauseResume,
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("audio_recorder_resume_button"),
              ) {
                Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Resume")
              }
              Button(
                onClick = onStopAndSave,
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("audio_recorder_stop_save_button"),
              ) {
                Icon(imageVector = Icons.Rounded.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop & Save")
              }
            }
          }
          RecordingState.SAVING -> {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
          }
          RecordingState.SAVED -> Unit
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = attemptCancel,
        enabled = snapshot.state != RecordingState.SAVING,
        modifier = Modifier.testTag("audio_recorder_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun AudioAttachmentsSection(
  attachments: List<AudioAttachmentDisplayModel>,
  playbackSnapshot: PlaybackSnapshot,
  onPlayOrTogglePause: (AudioAttachmentDisplayModel) -> Unit,
  onSeekTo: (attachmentId: Long, positionMs: Long) -> Unit,
  onDeleteAttachment: (AudioAttachmentDisplayModel) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (attachments.isEmpty()) return

  var deletingAttachment by remember { mutableStateOf<AudioAttachmentDisplayModel?>(null) }

  deletingAttachment?.let { target ->
    AlertDialog(
      onDismissRequest = { deletingAttachment = null },
      title = { Text(stringResource(R.string.audio_delete_title)) },
      text = { Text(stringResource(R.string.audio_delete_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            deletingAttachment = null
            onDeleteAttachment(target)
          },
          modifier = Modifier.testTag("audio_delete_confirm_button"),
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingAttachment = null }) { Text("Cancel") }
      },
    )
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("audio_attachments_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Rounded.Mic,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "Recordings (${attachments.size})",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    attachments.forEach { attachment ->
      AudioAttachmentCard(
        attachment = attachment,
        playbackSnapshot = playbackSnapshot,
        onPlayOrTogglePause = { onPlayOrTogglePause(attachment) },
        onSeekTo = { positionMs -> onSeekTo(attachment.id, positionMs) },
        onDelete = { deletingAttachment = attachment },
      )
    }
  }
}

@Composable
private fun AudioAttachmentCard(
  attachment: AudioAttachmentDisplayModel,
  playbackSnapshot: PlaybackSnapshot,
  onPlayOrTogglePause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onDelete: () -> Unit,
) {
  val isCurrent = playbackSnapshot.attachmentId == attachment.id
  val isPlaying = isCurrent && playbackSnapshot.state == PlaybackState.PLAYING
  val totalMs =
    if (isCurrent && playbackSnapshot.durationMs > 0L) playbackSnapshot.durationMs
    else attachment.durationMs.coerceAtLeast(1L)
  val currentPosMs =
    if (isCurrent) playbackSnapshot.positionMs.coerceIn(0L, totalMs) else 0L

  var isScrubbing by remember(attachment.id) { mutableStateOf(false) }
  var scrubFraction by remember(attachment.id) { mutableFloatStateOf(0f) }
  val displayFraction =
    if (isScrubbing) scrubFraction
    else if (totalMs > 0L) (currentPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    else 0f

  val displayedPosMs =
    if (isScrubbing) (scrubFraction * totalMs).toLong() else currentPosMs

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = if (isCurrent) 1.5.dp else 1.dp,
        color =
          if (isCurrent) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = Modifier.fillMaxWidth().testTag("audio_attachment_card_${attachment.id}"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onPlayOrTogglePause,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("audio_play_pause_${attachment.id}"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
            tint = MaterialTheme.colorScheme.primary,
          )
        }

        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = attachment.displayName,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (attachment.isProtected) {
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Encrypted recording",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text =
              if (isCurrent) {
                "${AudioStorageHelper.formatDurationMs(displayedPosMs)} / ${AudioStorageHelper.formatDurationMs(totalMs)}"
              } else {
                AudioStorageHelper.formatDurationMs(attachment.durationMs)
              },
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        IconButton(
          onClick = onDelete,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("audio_delete_${attachment.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = "Delete recording",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Slider(
        value = displayFraction,
        onValueChange = { fraction ->
          isScrubbing = true
          scrubFraction = fraction.coerceIn(0f, 1f)
        },
        onValueChangeFinished = {
          val targetMs = (scrubFraction * totalMs).toLong().coerceIn(0L, totalMs)
          isScrubbing = false
          onSeekTo(targetMs)
        },
        enabled = isCurrent && playbackSnapshot.state != PlaybackState.PREPARING,
        modifier = Modifier.fillMaxWidth().testTag("audio_seek_slider_${attachment.id}"),
      )

      if (isCurrent && playbackSnapshot.errorMessage != null) {
        Text(
          text = playbackSnapshot.errorMessage,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
