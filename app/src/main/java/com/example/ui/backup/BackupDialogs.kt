package com.example.ui.backup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.backup.BackupConstants
import com.example.backup.BackupCreateReport
import com.example.backup.BackupPreviewSummary
import com.example.backup.OperationProgress
import com.example.backup.RestoreReport
import com.example.security.BiometricCapability
import com.example.security.ProtectedScope
import com.example.ui.security.SecretCredentialTextField
import java.text.DateFormat
import java.util.Date

@Composable
fun BackupCreatePasswordDialog(
  onConfirmPassword: (CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  val scrollState = rememberScrollState()

  androidx.compose.runtime.LaunchedEffect(errorText) {
    if (!errorText.isNullOrBlank()) {
      scrollState.animateScrollTo(scrollState.maxValue)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Encrypt Device Backup") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text =
            "Choose a strong password (at least ${BackupConstants.MIN_BACKUP_PASSWORD_LENGTH} characters) to encrypt your portable backup with Argon2id and AES-256-GCM.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Rounded.Warning,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                "If you lose or forget this backup password, this backup cannot be recovered. Protected notes and journals also remain locked by their own PIN, Pattern, or Password.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
        SecretCredentialTextField(
          value = password,
          onValueChange = {
            password = it
            errorText = null
          },
          label = "Backup password",
          keyboardType = KeyboardType.Password,
          inputTestTag = "backup_password_input",
          toggleTestTag = "backup_password_visibility_toggle",
          isError = !errorText.isNullOrBlank(),
          showContentDescription = "Show backup password",
          hideContentDescription = "Hide backup password",
        )
        SecretCredentialTextField(
          value = confirm,
          onValueChange = {
            confirm = it
            errorText = null
          },
          label = "Confirm backup password",
          keyboardType = KeyboardType.Password,
          inputTestTag = "backup_password_confirm",
          toggleTestTag = "backup_password_confirm_visibility_toggle",
          isError = !errorText.isNullOrBlank(),
          showContentDescription = "Show confirm backup password",
          hideContentDescription = "Hide confirm backup password",
        )
        if (!errorText.isNullOrBlank()) {
          Text(
            text = errorText!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("backup_password_error"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            password.length < BackupConstants.MIN_BACKUP_PASSWORD_LENGTH ->
              errorText =
                "Backup password must be at least ${BackupConstants.MIN_BACKUP_PASSWORD_LENGTH} characters."
            password != confirm -> errorText = "Backup passwords do not match."
            else -> {
              val chars = password.toCharArray()
              password = ""
              confirm = ""
              onConfirmPassword(chars)
            }
          }
        },
        modifier = Modifier.testTag("backup_password_continue"),
      ) {
        Text("Choose Save Location")
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          password = ""
          confirm = ""
          onDismiss()
        },
        modifier = Modifier.testTag("backup_password_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun RestorePasswordDialog(
  onVerifyPassword: (CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  var password by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Unlock Backup File") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter the backup password used when this archive was created.",
          style = MaterialTheme.typography.bodyMedium,
        )
        SecretCredentialTextField(
          value = password,
          onValueChange = { password = it },
          label = "Backup password",
          keyboardType = KeyboardType.Password,
          inputTestTag = "restore_password_input",
          toggleTestTag = "restore_password_visibility_toggle",
          showContentDescription = "Show backup password",
          hideContentDescription = "Hide backup password",
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val chars = password.toCharArray()
          password = ""
          onVerifyPassword(chars)
        },
        enabled = password.isNotEmpty(),
        modifier = Modifier.testTag("restore_password_verify"),
      ) {
        Text("Verify Backup")
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          password = ""
          onDismiss()
        },
        modifier = Modifier.testTag("restore_password_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun RestorePreviewDialog(
  preview: BackupPreviewSummary,
  onConfirmRestore: () -> Unit,
  onCancel: () -> Unit,
) {
  val dateStr =
    remember(preview.createdAtEpochMs) {
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(preview.createdAtEpochMs))
    }

  AlertDialog(
    onDismissRequest = onCancel,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Warning,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Replace Data With Backup?") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Backup verified (v${preview.formatVersion} • created $dateStr).",
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              "• ${preview.notesCount} notes (${preview.affirmationsCount} affirmations, ${preview.favouritesCount} favourites)",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              "• ${preview.journalsCount} journals (${preview.pagesCount} pages)",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              "• ${preview.coverImagesCount} cover images • ${preview.audioCount} audio files",
              style = MaterialTheme.typography.bodySmall,
            )
            if (preview.protectedItemsCount > 0) {
              Text(
                "• ${preview.protectedItemsCount} protected item(s) (remain encrypted & locked)",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            if (preview.hasWallpaper) {
              Text("• Custom Transparent theme wallpaper", style = MaterialTheme.typography.bodySmall)
            }
            if (preview.skippedMissingMediaInBackup > 0) {
              Text(
                "• ${preview.skippedMissingMediaInBackup} missing media file(s) were unavailable when backed up",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
        Text(
          text =
            "Restoring will replace all notes, journals, audio recordings, covers, and app preferences currently on this device. Fingerprint unlock bindings must be re-enabled manually after restore; your PIN, Pattern, or Password stays active.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmRestore,
        modifier = Modifier.testTag("restore_confirm_replace"),
      ) {
        Text("Restore & Replace")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag("restore_preview_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun OperationProgressDialog(
  progress: OperationProgress,
  onCancel: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = {},
    title = { Text("Working Offline…") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = progress.stageLabel,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.testTag("backup_export_progress_label"),
        )
        if (progress.totalUnits > 0) {
          LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag("backup_export_progress_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun BackupCreateReportDialog(
  report: BackupCreateReport,
  onDismiss: () -> Unit,
) {
  val sizeKb = (report.archiveSizeBytes / 1024L).coerceAtLeast(1L)
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Backup Created & Verified") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Encrypted archive (${sizeKb} KB, format v${report.formatVersion}) passed verification.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          "• ${report.notesCount} notes (${report.affirmationsCount} affirmations)",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          "• ${report.journalsCount} journals (${report.pagesCount} pages)",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          "• ${report.mediaFilesCount} media files backed up",
          style = MaterialTheme.typography.bodySmall,
        )
        if (report.protectedItemsCount > 0) {
          Text(
            "• ${report.protectedItemsCount} protected item(s) preserved encrypted",
            style = MaterialTheme.typography.bodySmall,
          )
        }
        if (report.skippedMissingMediaCount > 0) {
          Text(
            "• ${report.skippedMissingMediaCount} missing media file(s) skipped",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("backup_report_done"),
      ) {
        Text("Done")
      }
    },
  )
}

@Composable
fun RestoreReportDialog(
  report: RestoreReport,
  biometricCapability: BiometricCapability,
  isItemUnlocked: (ProtectedScope, Long) -> Boolean,
  onUnlockRestoredItem: (ProtectedScope, Long, String) -> Unit,
  onEnableBiometricForRestoredItem: (ProtectedScope, Long) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Backup Restored") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "• ${report.notesRestored} notes (${report.affirmationsRestored} affirmations)",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          "• ${report.journalsRestored} journals (${report.pagesRestored} pages)",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          "• ${report.coverImagesRestored} cover images • ${report.audioFilesRestored} audio files",
          style = MaterialTheme.typography.bodySmall,
        )
        if (report.skippedMissingMedia.isNotEmpty()) {
          Text(
            text = "Skipped missing media: ${report.skippedMissingMedia.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        if (report.protectedItemsRestored.isNotEmpty()) {
          Spacer(modifier = Modifier.height(4.dp))
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Restored Protected Items (${report.protectedItemsRestored.size})",
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text =
                  "Your PIN, Pattern, or Password stays active. Device-bound fingerprint unlock was reset on restore; verify an item below if you want to re-enable fingerprint unlock on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              report.protectedItemsRestored.forEach { info ->
                val scope =
                  runCatching { ProtectedScope.valueOf(info.scope) }.getOrNull() ?: return@forEach
                val label =
                  if (scope == ProtectedScope.JOURNAL) "Protected Journal #${info.targetId}"
                  else "Protected Note #${info.targetId}"
                val unlocked = isItemUnlocked(scope, info.targetId)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    Text(
                      text = "${info.authMethod.label} lock" +
                        if (info.hadBiometricBeforeBackup) " • Fingerprint reset" else "",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (!unlocked) {
                    OutlinedButton(
                      onClick = { onUnlockRestoredItem(scope, info.targetId, label) },
                      modifier = Modifier.testTag("restore_verify_lock_${info.scope}_${info.targetId}"),
                    ) {
                      Text("Verify")
                    }
                  } else if (biometricCapability.canAuthenticateStrong) {
                    OutlinedButton(
                      onClick = { onEnableBiometricForRestoredItem(scope, info.targetId) },
                      modifier =
                        Modifier.testTag("restore_enable_bio_${info.scope}_${info.targetId}"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Fingerprint")
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("restore_report_done"),
      ) {
        Text("Done")
      }
    },
  )
}
