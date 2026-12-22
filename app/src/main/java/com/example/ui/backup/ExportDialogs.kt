package com.example.ui.backup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.backup.ExportFormat
import com.example.backup.ExportItemKind
import com.example.backup.ExportReport
import com.example.backup.ExportableItem
import com.example.security.ItemSecurityStatus
import com.example.security.ProtectedScope
import com.example.ui.security.SecurityUnlockGate

@Composable
fun ExportToDeviceDialog(
  isLoadingCatalog: Boolean,
  catalog: List<ExportableItem>,
  selectedKeys: Set<String>,
  selectedFormat: ExportFormat,
  includeCoverImages: Boolean,
  includeAudioRecordings: Boolean,
  onSelectFormat: (ExportFormat) -> Unit,
  onToggleCoverImages: (Boolean) -> Unit,
  onToggleAudioRecordings: (Boolean) -> Unit,
  onSelectAllUnlocked: () -> Unit,
  onClearSelection: () -> Unit,
  onItemClick: (ExportableItem) -> Unit,
  onConfirmExport: () -> Unit,
  onDismiss: () -> Unit,
) {
  val selectedItems = catalog.filter { it.selectionKey in selectedKeys }
  val hasSelectedProtectedItem = selectedItems.any { it.isProtected }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Export to Device") },
    text = {
      val bodyScroll = rememberScrollState()
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(bodyScroll),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Format",
          style = MaterialTheme.typography.labelLarge,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ExportFormat.entries.forEach { fmt ->
            FilterChip(
              selected = selectedFormat == fmt,
              onClick = { onSelectFormat(fmt) },
              label = { Text(fmt.label) },
              modifier = Modifier.testTag("export_format_${fmt.name.lowercase()}"),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Include journal cover images",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = includeCoverImages,
            onCheckedChange = onToggleCoverImages,
            modifier = Modifier.testTag("export_toggle_covers"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Include audio recordings (.m4a)",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = includeAudioRecordings,
            onCheckedChange = onToggleAudioRecordings,
            modifier = Modifier.testTag("export_toggle_audio"),
          )
        }

        if (hasSelectedProtectedItem) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth().testTag("export_unprotected_warning"),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.export_unencrypted_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Select items (${selectedItems.size} selected)",
            style = MaterialTheme.typography.labelLarge,
          )
          Row {
            TextButton(
              onClick = onSelectAllUnlocked,
              modifier = Modifier.testTag("export_select_all_button"),
            ) {
              Text("Select All")
            }
            TextButton(
              onClick = onClearSelection,
              modifier = Modifier.testTag("export_clear_selection_button"),
            ) {
              Text("Clear")
            }
          }
        }

        if (isLoadingCatalog) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
          }
        } else if (catalog.isEmpty()) {
          Text(
            text = "No notes, affirmations, or journals available to export yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          LazyColumn(
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp).testTag("export_items_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(items = catalog, key = { it.selectionKey }) { item ->
              val checked = item.selectionKey in selectedKeys
              val isLocked = item.isProtected && !item.isUnlocked
              Surface(
                shape = MaterialTheme.shapes.small,
                color =
                  if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onItemClick(item) }
                    .testTag("export_item_${item.kind.name.lowercase()}_${item.id}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (isLocked) {
                    Icon(
                      imageVector = Icons.Rounded.Lock,
                      contentDescription = "Locked item. Tap to authenticate.",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(10.dp).size(20.dp),
                    )
                  } else {
                    Checkbox(
                      checked = checked,
                      onCheckedChange = { onItemClick(item) },
                    )
                  }
                  Spacer(modifier = Modifier.width(6.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.displayTitle,
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                      append(
                        when (item.kind) {
                          ExportItemKind.NOTE -> "Note"
                          ExportItemKind.AFFIRMATION -> "Affirmation"
                          ExportItemKind.JOURNAL -> "Journal (${item.pageCount} pages)"
                        }
                      )
                      if (isLocked) {
                        append(" • Tap to unlock before exporting")
                      } else {
                        if (item.isProtected) append(" • Unlocked")
                        if (item.hasCoverImage) append(" • Cover")
                        if (item.audioCount > 0) append(" • ${item.audioCount} audio")
                      }
                    }
                    Text(
                      text = subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (item.isProtected && item.isUnlocked) {
                    Icon(
                      imageVector = Icons.Rounded.LockOpen,
                      contentDescription = "Unlocked",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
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
        onClick = onConfirmExport,
        enabled = selectedItems.isNotEmpty() && !isLoadingCatalog,
        modifier = Modifier.testTag("export_choose_destination_button"),
      ) {
        Text("Export (${selectedItems.size})")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("export_dialog_cancel"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ExportReportDialog(
  report: ExportReport,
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
    title = { Text("Export Complete") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Saved ${report.totalFilesCount} file(s) to ${report.destinationLabel}:",
          style = MaterialTheme.typography.bodyMedium,
        )
        report.exportedFiles.forEach { file ->
          val kb = (file.sizeBytes / 1024L).coerceAtLeast(1L)
          Text(
            text = "• ${file.fileName} (${file.kindLabel}, ${kb} KB)",
            style = MaterialTheme.typography.bodySmall,
          )
        }
        if (report.skippedItems.isNotEmpty()) {
          Text(
            text = "Skipped: ${report.skippedItems.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("export_report_done"),
      ) {
        Text("Done")
      }
    },
  )
}

@Composable
fun SettingsSecurityUnlockDialog(
  scope: ProtectedScope,
  status: ItemSecurityStatus,
  biometricAvailableOnDevice: Boolean,
  isBusy: Boolean,
  errorMessage: String?,
  onSubmitCredential: (String) -> Unit,
  onRequestBiometricUnlock: () -> Unit,
  onDismiss: () -> Unit,
  onForgotCredential: (() -> Unit)? = null,
) {
  Dialog(onDismissRequest = onDismiss) {
    SecurityUnlockGate(
      scope = scope,
      status = status,
      biometricAvailableOnDevice = biometricAvailableOnDevice,
      isBusy = isBusy,
      errorMessage = errorMessage,
      onSubmitCredential = onSubmitCredential,
      onRequestBiometricUnlock = onRequestBiometricUnlock,
      onNavigateBack = onDismiss,
      onForgotCredential = onForgotCredential,
    )
  }
}
