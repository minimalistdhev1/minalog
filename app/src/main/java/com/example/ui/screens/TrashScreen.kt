package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.JournalSummaryRow
import com.example.data.local.NoteEntity
import com.example.data.repository.TrashCleanupManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class TrashDisplayItem(
  val key: String,
  val typeLabel: String,
  val deletedAt: Long,
  val isProtected: Boolean,
) {
  data class NoteTrashItem(val note: NoteEntity) :
    TrashDisplayItem(
      key = "note_${note.id}",
      typeLabel = if (note.isDailyAffirmation) "Affirmation" else "Note",
      deletedAt = note.deletedAt ?: System.currentTimeMillis(),
      isProtected = note.isProtected,
    )

  data class JournalTrashItem(val summary: JournalSummaryRow) :
    TrashDisplayItem(
      key = "journal_${summary.journal.id}",
      typeLabel = "Journal",
      deletedAt = summary.journal.deletedAt ?: System.currentTimeMillis(),
      isProtected = summary.journal.isProtected,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
  trashedNotes: List<NoteEntity>,
  trashedJournals: List<JournalSummaryRow>,
  onNavigateBack: () -> Unit,
  onRestoreNote: (NoteEntity) -> Unit,
  onPermanentlyDeleteNote: (NoteEntity) -> Unit,
  onRestoreJournal: (JournalSummaryRow) -> Unit,
  onPermanentlyDeleteJournal: (JournalSummaryRow) -> Unit,
  onEmptyTrash: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)

  var showEmptyConfirm by remember { mutableStateOf(false) }
  var pendingPermanentDelete by remember { mutableStateOf<TrashDisplayItem?>(null) }

  val items =
    remember(trashedNotes, trashedJournals) {
      val combined =
        trashedNotes.map { TrashDisplayItem.NoteTrashItem(it) } +
          trashedJournals.map { TrashDisplayItem.JournalTrashItem(it) }
      combined.sortedByDescending { it.deletedAt }
    }
  val hasProtectedItems = items.any { it.isProtected }

  if (showEmptyConfirm) {
    AlertDialog(
      onDismissRequest = { showEmptyConfirm = false },
      title = { Text("Empty Trash?") },
      text = {
        Text(
          if (hasProtectedItems) {
            "Unprotected items will be permanently removed. Locked items will ask for authentication before permanent removal."
          } else {
            "All items in Trash will be permanently deleted. This cannot be undone."
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showEmptyConfirm = false
            onEmptyTrash()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("empty_trash_confirm_button"),
        ) {
          Text("Empty Trash")
        }
      },
      dismissButton = {
        TextButton(onClick = { showEmptyConfirm = false }) { Text("Cancel") }
      },
    )
  }

  pendingPermanentDelete?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingPermanentDelete = null },
      title = { Text("Delete permanently?") },
      text = {
        Text(
          if (target.isProtected) {
            "This locked item requires authentication before permanent deletion."
          } else {
            "This ${target.typeLabel.lowercase(Locale.ROOT)} will be permanently deleted and cannot be recovered."
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingPermanentDelete = null
            when (target) {
              is TrashDisplayItem.NoteTrashItem -> onPermanentlyDeleteNote(target.note)
              is TrashDisplayItem.JournalTrashItem -> onPermanentlyDeleteJournal(target.summary)
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("trash_permanent_delete_confirm_button"),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingPermanentDelete = null }) { Text("Cancel") }
      },
    )
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Trash") },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("trash_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        actions = {
          if (items.isNotEmpty()) {
            TextButton(
              onClick = { showEmptyConfirm = true },
              modifier = Modifier.testTag("empty_trash_button"),
            ) {
              Text("Empty Trash", color = MaterialTheme.colorScheme.error)
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (items.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Trash is empty",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Deleted items stay here for 30 days before automatic removal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).testTag("trash_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item {
            Text(
              text = "Items are kept for 30 days before automatic permanent removal.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(bottom = 4.dp),
            )
          }
          items(items, key = { it.key }) { item ->
            TrashItemCard(
              item = item,
              onRestore = {
                when (item) {
                  is TrashDisplayItem.NoteTrashItem -> onRestoreNote(item.note)
                  is TrashDisplayItem.JournalTrashItem -> onRestoreJournal(item.summary)
                }
              },
              onDeleteForever = { pendingPermanentDelete = item },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TrashItemCard(
  item: TrashDisplayItem,
  onRestore: () -> Unit,
  onDeleteForever: () -> Unit,
) {
  val remainingDays = remember(item.deletedAt) { TrashCleanupManager.remainingDays(item.deletedAt) }
  val deletedDateText =
    remember(item.deletedAt) {
      SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(item.deletedAt))
    }

  // CRITICAL SECURITY: Never expose protected/locked item title or content in Trash previews!
  val displayTitle =
    when {
      item.isProtected -> "Locked ${item.typeLabel}"
      item is TrashDisplayItem.NoteTrashItem ->
        item.note.title.ifBlank {
          item.note.content.lineSequence().firstOrNull()?.take(48).orEmpty().ifBlank { "Untitled ${item.typeLabel}" }
        }
      item is TrashDisplayItem.JournalTrashItem ->
        item.summary.journal.title.ifBlank { "Untitled Journal" }
      else -> item.typeLabel
    }

  val typeIcon =
    when {
      item.isProtected -> Icons.Filled.Lock
      item.typeLabel == "Journal" -> Icons.Outlined.Book
      item.typeLabel == "Affirmation" -> Icons.Outlined.AutoAwesome
      else -> Icons.Outlined.Description
    }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth().testTag("trash_item_${item.key}"),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color =
            if (item.isProtected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = typeIcon,
              contentDescription = if (item.isProtected) "Locked item" else item.typeLabel,
              tint =
                if (item.isProtected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${item.typeLabel} · Deleted $deletedDateText · $remainingDays day${if (remainingDays == 1) "" else "s"} left",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(
          onClick = onRestore,
          modifier = Modifier.testTag("trash_restore_${item.key}"),
        ) {
          Icon(
            imageVector = Icons.Filled.RestoreFromTrash,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (item.isProtected) "Unlock & Restore" else "Restore")
        }
        Spacer(modifier = Modifier.width(6.dp))
        TextButton(
          onClick = onDeleteForever,
          modifier = Modifier.testTag("trash_delete_forever_${item.key}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteForever,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}
